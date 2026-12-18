#!/usr/bin/env python3
"""Release identity, APK verification, published-asset verification, and safe manifest updater.

Used by `.github/workflows/release.yml` so every validation check is deterministic, free of shell
interpolation risks, and independently unit-tested.
"""

from __future__ import annotations

import argparse
import datetime
import hashlib
import hmac
import json
import os
import re
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Iterable, Optional

DEFAULT_PACKAGE_ID = "com.aistudio.salahsl.kxmqvr"
MAX_APK_SIZE_BYTES = 150 * 1024 * 1024  # 150 MB
MAX_MANIFEST_SIZE_BYTES = 64 * 1024  # 64 KB
MAX_RELEASE_NOTES_COUNT = 12
WORKFLOW_NOTES_LIMIT = 8
MAX_RELEASE_NOTE_LENGTH = 280
MAX_VERSION_NAME_LENGTH = 32
MAX_REDIRECTS = 5

APPROVED_GITHUB_ASSET_HOSTS = frozenset(
    {
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
    }
)

TAG_RE = re.compile(r"^v[0-9]+\.[0-9]+\.[0-9]+([-.][0-9A-Za-z]+(\.[0-9A-Za-z]+)*)?$")
VERSION_NAME_RE = re.compile(r"^[0-9]+\.[0-9]+\.[0-9]+([-.][0-9A-Za-z]+(\.[0-9A-Za-z]+)*)?$")
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")
APK_FILENAME_RE = re.compile(r"^[0-9A-Za-z][0-9A-Za-z._-]*\.apk$")
POS_INT_RE = re.compile(r"^[1-9][0-9]*$")
REPO_RE = re.compile(r"^[0-9A-Za-z_.-]+/[0-9A-Za-z_.-]+$")
ISO_DATE_RE = re.compile(r"^[0-9]{4}-[0-9]{2}-[0-9]{2}$")

APP_ID_RE = re.compile(r'^\s*applicationId\s*=\s*"([^"]+)"\s*$')
VER_NAME_RE = re.compile(r'^\s*versionName\s*=\s*"([^"]+)"\s*$')
VER_CODE_RE = re.compile(r"^\s*versionCode\s*=\s*([0-9]+)\s*$")
BADGING_PKG_RE = re.compile(
    r"package:\s+name='([^']+)'\s+versionCode='([^']+)'\s+versionName='([^']+)'"
)


class ReleaseGuardError(ValueError):
    """Raised when a release identity, security, or manifest invariant fails."""


class SecurityRedirectError(ReleaseGuardError):
    """Raised on insecure HTTP downgrade or unapproved redirect host (never retried)."""


class ChecksumMismatchError(ReleaseGuardError):
    """Raised when a downloaded release asset's SHA-256 differs from expected (never retried)."""


class SizeLimitError(ReleaseGuardError):
    """Raised when an APK exceeds MAX_APK_SIZE_BYTES (never retried)."""


def write_github_outputs(output_path: Optional[str], values: dict[str, str]) -> None:
    if not output_path:
        return
    with open(output_path, "a", encoding="utf-8") as fh:
        for key, value in values.items():
            if "\n" in value or "\r" in value:
                raise ReleaseGuardError(f"Output value for '{key}' contains illegal newline.")
            fh.write(f"{key}={value}\n")


def parse_gradle_identity(gradle_path: Path) -> tuple[str, str, int]:
    if not gradle_path.is_file():
        raise ReleaseGuardError(f"Gradle build file not found: {gradle_path}")

    app_ids: list[str] = []
    version_names: list[str] = []
    version_codes: list[int] = []

    for raw_line in gradle_path.read_text(encoding="utf-8").splitlines():
        line = raw_line.split("//", 1)[0]
        m = APP_ID_RE.match(line)
        if m:
            app_ids.append(m.group(1).strip())
        m = VER_NAME_RE.match(line)
        if m:
            version_names.append(m.group(1).strip())
        m = VER_CODE_RE.match(line)
        if m:
            version_codes.append(int(m.group(1)))

    if len(set(app_ids)) != 1:
        raise ReleaseGuardError(f"Expected exactly one applicationId in {gradle_path}, found: {app_ids}")
    if len(set(version_names)) != 1:
        raise ReleaseGuardError(f"Expected exactly one versionName in {gradle_path}, found: {version_names}")
    if len(set(version_codes)) != 1:
        raise ReleaseGuardError(f"Expected exactly one versionCode in {gradle_path}, found: {version_codes}")

    return app_ids[0], version_names[0], version_codes[0]


def read_current_manifest_version_code(manifest_path: Path, allow_missing: bool = False) -> int:
    if not manifest_path.is_file():
        if allow_missing:
            return 0
        raise ReleaseGuardError(f"Existing version manifest not found: {manifest_path}")
    try:
        data = json.loads(manifest_path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        raise ReleaseGuardError(f"Existing manifest is invalid JSON: {exc}") from exc

    code = data.get("latestVersionCode")
    if isinstance(code, bool) or not isinstance(code, int) or code < 1:
        raise ReleaseGuardError(f"Existing manifest has invalid latestVersionCode: {code!r}")

    # A manifest with a 64-zero placeholder SHA indicates an unreleased draft/manifest
    # that was committed before the release APK was built and signed.
    sha = data.get("apkSha256", "")
    if isinstance(sha, str) and sha.strip() == "0" * 64:
        return max(0, code - 1)

    return code


def validate_release_metadata(
    *,
    tag: str,
    gradle_path: Path,
    manifest_path: Path,
    min_code_raw: str,
    mandatory_raw: str,
    expected_package: str = DEFAULT_PACKAGE_ID,
    allow_missing_manifest: bool = False,
) -> dict[str, str]:
    clean_tag = tag.strip()
    if not clean_tag or len(clean_tag) > MAX_VERSION_NAME_LENGTH + 1 or not TAG_RE.match(clean_tag):
        raise ReleaseGuardError(
            f"Release tag '{clean_tag}' does not match required semver pattern vX.Y.Z."
        )

    app_id, version_name, version_code = parse_gradle_identity(gradle_path)
    if app_id != expected_package:
        raise ReleaseGuardError(
            f"applicationId mismatch: expected '{expected_package}', found '{app_id}'."
        )
    if len(version_name) > MAX_VERSION_NAME_LENGTH or not VERSION_NAME_RE.match(version_name):
        raise ReleaseGuardError(f"Malformed versionName in Gradle file: '{version_name}'.")
    if clean_tag != f"v{version_name}":
        raise ReleaseGuardError(
            f"Git tag '{clean_tag}' does not match Gradle versionName '{version_name}' (expected 'v{version_name}')."
        )
    if version_code < 1:
        raise ReleaseGuardError(f"Gradle versionCode must be positive, got {version_code}.")

    current_code = read_current_manifest_version_code(manifest_path, allow_missing=allow_missing_manifest)
    if version_code <= current_code:
        raise ReleaseGuardError(
            f"Version regression blocked: Gradle versionCode ({version_code}) must be strictly greater than "
            f"published version.json latestVersionCode ({current_code})."
        )

    clean_min = (min_code_raw or "1").strip()
    if not POS_INT_RE.match(clean_min):
        raise ReleaseGuardError(f"Invalid min_supported_version_code: '{clean_min}'. Must be a positive integer.")
    min_code = int(clean_min)
    if min_code < 1 or min_code > version_code:
        raise ReleaseGuardError(
            f"min_supported_version_code ({min_code}) must be between 1 and versionCode ({version_code})."
        )

    clean_mandatory = (mandatory_raw or "false").strip().lower()
    if clean_mandatory not in {"true", "false"}:
        raise ReleaseGuardError(f"Invalid mandatory flag: '{mandatory_raw}'. Must be 'true' or 'false'.")

    return {
        "tag": clean_tag,
        "package_id": app_id,
        "version_name": version_name,
        "version_code": str(version_code),
        "min_supported_version_code": str(min_code),
        "mandatory": clean_mandatory,
        "previous_version_code": str(current_code),
    }


def decide_push_release(
    *,
    gradle_path: Path,
    manifest_path: Path,
    expected_package: str = DEFAULT_PACKAGE_ID,
) -> dict[str, str]:
    """Decides whether a push to `main` should trigger a release.

    - versionCode > live version.json -> should_release='true' with tag='v<versionName>'
    - versionCode == live version.json -> should_release='false' (normal non-release commit)
    - versionCode < live version.json -> raises ReleaseGuardError (blocks version regression)
    """
    app_id, version_name, version_code = parse_gradle_identity(gradle_path)
    if app_id != expected_package:
        raise ReleaseGuardError(
            f"applicationId mismatch: expected '{expected_package}', found '{app_id}'."
        )
    if len(version_name) > MAX_VERSION_NAME_LENGTH or not VERSION_NAME_RE.match(version_name):
        raise ReleaseGuardError(f"Malformed versionName in Gradle file: '{version_name}'.")
    if version_code < 1:
        raise ReleaseGuardError(f"Gradle versionCode must be positive, got {version_code}.")

    current_code = read_current_manifest_version_code(manifest_path, allow_missing=False)
    if version_code < current_code:
        raise ReleaseGuardError(
            f"Version regression blocked: Gradle versionCode ({version_code}) is lower than "
            f"published version.json latestVersionCode ({current_code})."
        )
    if version_code == current_code:
        return {
            "should_release": "false",
            "tag": f"v{version_name}",
            "version_name": version_name,
            "version_code": str(version_code),
            "previous_version_code": str(current_code),
        }

    meta = validate_release_metadata(
        tag=f"v{version_name}",
        gradle_path=gradle_path,
        manifest_path=manifest_path,
        min_code_raw="1",
        mandatory_raw="false",
        expected_package=expected_package,
    )
    meta["should_release"] = "true"
    return meta


def compute_file_sha256(file_path: Path) -> str:
    digest = hashlib.sha256()
    with open(file_path, "rb") as fh:
        while True:
            chunk = fh.read(64 * 1024)
            if not chunk:
                break
            digest.update(chunk)
    return digest.hexdigest().lower()


def parse_aapt2_badging(badging_text: str) -> tuple[str, int, str]:
    match = BADGING_PKG_RE.search(badging_text)
    if not match:
        raise ReleaseGuardError("Unable to locate package metadata line in aapt2 badging output.")
    pkg_name, ver_code_str, ver_name = match.group(1), match.group(2), match.group(3)
    if not POS_INT_RE.match(ver_code_str):
        raise ReleaseGuardError(f"APK has invalid versionCode in badging output: '{ver_code_str}'.")
    return pkg_name, int(ver_code_str), ver_name


def validate_built_apk(
    *,
    apk_path: Path,
    badging_text: str,
    expected_package: str,
    expected_version_name: str,
    expected_version_code: int,
    max_bytes: int = MAX_APK_SIZE_BYTES,
) -> dict[str, str]:
    if not apk_path.is_file():
        raise ReleaseGuardError(f"Built APK not found: {apk_path}")

    size_bytes = apk_path.stat().st_size
    if size_bytes <= 0:
        raise ReleaseGuardError(f"Built APK is empty: {apk_path}")
    if size_bytes > max_bytes:
        raise SizeLimitError(f"Built APK size ({size_bytes} bytes) exceeds safety cap ({max_bytes} bytes).")

    pkg_name, ver_code, ver_name = parse_aapt2_badging(badging_text)
    if pkg_name != expected_package:
        raise ReleaseGuardError(
            f"Built APK package ID mismatch: expected '{expected_package}', got '{pkg_name}'."
        )
    if ver_code != expected_version_code:
        raise ReleaseGuardError(
            f"Built APK versionCode mismatch: expected {expected_version_code}, got {ver_code}."
        )
    if ver_name != expected_version_name:
        raise ReleaseGuardError(
            f"Built APK versionName mismatch: expected '{expected_version_name}', got '{ver_name}'."
        )

    sha256 = compute_file_sha256(apk_path)
    if not SHA256_RE.match(sha256):
        raise ReleaseGuardError(f"Computed SHA-256 is malformed: '{sha256}'.")

    return {
        "apk_sha256": sha256,
        "apk_size_bytes": str(size_bytes),
    }


def is_valid_approved_release_url(url: str, repo: str, expected_tag: Optional[str] = None) -> bool:
    if not REPO_RE.match(repo):
        return False
    if not url or any(ch.isspace() or ord(ch) < 32 for ch in url):
        return False
    parsed = urllib.parse.urlsplit(url)
    if parsed.scheme.lower() != "https":
        return False
    if parsed.username is not None or parsed.password is not None:
        return False
    if parsed.port not in (None, 443):
        return False
    if (parsed.hostname or "").lower() != "github.com":
        return False
    if parsed.query or parsed.fragment:
        return False

    path = parsed.path or ""
    if ".." in path or "\\" in path or "//" in path or "%" in path:
        return False
    prefix = f"/{repo}/releases/download/"
    if not path.startswith(prefix):
        return False
    suffix = path[len(prefix):]
    parts = suffix.split("/")
    if len(parts) != 2:
        return False
    tag_seg, filename = parts
    if not TAG_RE.match(tag_seg):
        return False
    if expected_tag is not None and tag_seg != expected_tag:
        return False
    return bool(APK_FILENAME_RE.match(filename) and ".." not in filename)


def is_valid_asset_redirect_url(
    url: str,
    repo: str,
    allowed_asset_hosts: Iterable[str] = APPROVED_GITHUB_ASSET_HOSTS,
) -> bool:
    if not url or any(ch.isspace() or ord(ch) < 32 for ch in url):
        return False
    parsed = urllib.parse.urlsplit(url)
    if parsed.scheme.lower() != "https":
        return False
    if parsed.username is not None or parsed.password is not None:
        return False
    if parsed.port not in (None, 443):
        return False
    host = (parsed.hostname or "").lower()
    if host == "github.com":
        return is_valid_approved_release_url(url, repo)
    normalized_hosts = {h.lower() for h in allowed_asset_hosts}
    if host not in normalized_hosts:
        return False
    path = parsed.path or ""
    return path.startswith("/") and len(path) > 1 and ".." not in path and "\\" not in path


def _build_safe_opener(
    repo: str,
    allowed_asset_hosts: Iterable[str] = APPROVED_GITHUB_ASSET_HOSTS,
    max_redirects: int = MAX_REDIRECTS,
) -> urllib.request.OpenerDirector:
    state = {"hops": 0}

    class StrictHttpsRedirectHandler(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, req, fp, code, msg, headers, newurl):
            state["hops"] += 1
            if state["hops"] > max_redirects:
                raise SecurityRedirectError(f"Exceeded maximum redirects ({max_redirects}).")
            resolved = urllib.parse.urljoin(req.full_url, newurl.strip())
            parsed = urllib.parse.urlsplit(resolved)
            if parsed.scheme.lower() != "https":
                raise SecurityRedirectError(f"Insecure HTTP redirect blocked: {resolved}")
            if not is_valid_asset_redirect_url(resolved, repo, allowed_asset_hosts):
                raise SecurityRedirectError(f"Unapproved redirect host blocked: {parsed.hostname}")
            next_req = urllib.request.Request(
                resolved,
                headers={"User-Agent": "SalahSL-ReleaseGuard/1.0"},
                method="GET",
            )
            return next_req

    return urllib.request.build_opener(StrictHttpsRedirectHandler())


def verify_published_asset(
    *,
    url: str,
    expected_sha256: str,
    repo: str,
    expected_tag: str,
    max_bytes: int = MAX_APK_SIZE_BYTES,
    attempts: int = 6,
    retry_delay_seconds: float = 5.0,
    allowed_asset_hosts: Iterable[str] = APPROVED_GITHUB_ASSET_HOSTS,
    opener_factory=None,
) -> dict[str, str]:
    clean_sha = expected_sha256.strip().lower()
    if not SHA256_RE.match(clean_sha):
        raise ReleaseGuardError(f"Expected SHA-256 is invalid: '{expected_sha256}'.")

    if opener_factory is None and not is_valid_approved_release_url(url, repo, expected_tag):
        raise SecurityRedirectError(f"Initial release asset URL is not approved: {url}")

    last_error: Optional[Exception] = None
    for attempt in range(1, max(1, attempts) + 1):
        tmp_path: Optional[Path] = None
        try:
            opener = (
                opener_factory()
                if opener_factory is not None
                else _build_safe_opener(repo, allowed_asset_hosts)
            )
            req = urllib.request.Request(
                url,
                headers={"User-Agent": "SalahSL-ReleaseGuard/1.0"},
                method="GET",
            )
            with opener.open(req, timeout=60) as resp:
                status = getattr(resp, "status", resp.getcode())
                if status != 200:
                    raise ReleaseGuardError(f"Published asset returned HTTP {status}.")
                final_url = resp.geturl()
                if opener_factory is None:
                    if not is_valid_asset_redirect_url(final_url, repo, allowed_asset_hosts):
                        raise SecurityRedirectError(f"Final response URL is not approved: {final_url}")

                header_len = resp.headers.get("Content-Length") if resp.headers else None
                declared_len: Optional[int] = None
                if header_len is not None:
                    try:
                        declared_len = int(header_len.strip())
                    except ValueError as exc:
                        raise ReleaseGuardError(f"Malformed Content-Length header: {header_len!r}") from exc
                    if declared_len <= 0:
                        raise ReleaseGuardError(f"Unexpected Content-Length: {declared_len}")
                    if declared_len > max_bytes:
                        raise SizeLimitError(
                            f"Published asset Content-Length ({declared_len}) exceeds limit ({max_bytes})."
                        )

                fd, raw_tmp = tempfile.mkstemp(prefix="salahsl-verify-", suffix=".apk")
                tmp_path = Path(raw_tmp)
                digest = hashlib.sha256()
                total = 0
                with os.fdopen(fd, "wb") as out:
                    while True:
                        chunk = resp.read(64 * 1024)
                        if not chunk:
                            break
                        total += len(chunk)
                        if total > max_bytes:
                            raise SizeLimitError(
                                f"Published asset download exceeded limit ({max_bytes} bytes)."
                            )
                        digest.update(chunk)
                        out.write(chunk)

                if total <= 0:
                    raise ReleaseGuardError("Published release asset was empty.")
                if declared_len is not None and total != declared_len:
                    raise ReleaseGuardError(
                        f"Published asset truncated: expected {declared_len} bytes, got {total}."
                    )

                actual_sha = digest.hexdigest().lower()
                if not hmac.compare_digest(actual_sha, clean_sha):
                    raise ChecksumMismatchError(
                        f"Published asset SHA-256 mismatch: expected {clean_sha}, got {actual_sha}."
                    )
                return {
                    "verified_sha256": actual_sha,
                    "verified_bytes": str(total),
                }
        except (SecurityRedirectError, ChecksumMismatchError, SizeLimitError):
            raise
        except (urllib.error.HTTPError, urllib.error.URLError, ReleaseGuardError, OSError) as exc:
            last_error = exc
            if attempt < attempts and retry_delay_seconds > 0:
                time.sleep(retry_delay_seconds)
        finally:
            if tmp_path is not None and tmp_path.exists():
                tmp_path.unlink(missing_ok=True)

    raise ReleaseGuardError(
        f"Failed to verify published asset after {attempts} attempt(s): {last_error}"
    )


def extract_release_notes(notes_path: Optional[Path]) -> list[str]:
    notes: list[str] = []
    if notes_path and notes_path.is_file():
        for raw in notes_path.read_text(encoding="utf-8").splitlines():
            stripped = raw.strip()
            if not stripped.startswith("- "):
                continue
            clean = re.sub(r"\*\*(.*?)\*\*", r"\1", stripped[2:]).strip()
            clean = re.sub(r"`(.*?)`", r"\1", clean).strip()
            if not clean:
                continue
            if len(clean) > MAX_RELEASE_NOTE_LENGTH:
                clean = clean[: MAX_RELEASE_NOTE_LENGTH - 1].rstrip() + "…"
            notes.append(clean)
            if len(notes) >= WORKFLOW_NOTES_LIMIT:
                break

    if not notes:
        notes = [
            "Improved prayer-time reliability and notification scheduling.",
            "General stability and performance improvements.",
        ]
    return notes


def validate_manifest_dict(manifest: dict, repo: str, expected_tag: Optional[str] = None) -> None:
    if not isinstance(manifest, dict):
        raise ReleaseGuardError("Manifest root must be a JSON object.")

    version_name = manifest.get("latestVersionName")
    if not isinstance(version_name, str) or not VERSION_NAME_RE.match(version_name) or len(version_name) > MAX_VERSION_NAME_LENGTH:
        raise ReleaseGuardError(f"Invalid latestVersionName: {version_name!r}")

    version_code = manifest.get("latestVersionCode")
    if isinstance(version_code, bool) or not isinstance(version_code, int) or version_code < 1:
        raise ReleaseGuardError(f"Invalid latestVersionCode: {version_code!r}")

    release_date = manifest.get("releaseDate")
    if not isinstance(release_date, str) or not ISO_DATE_RE.match(release_date):
        raise ReleaseGuardError(f"Invalid releaseDate: {release_date!r}")
    try:
        datetime.date.fromisoformat(release_date)
    except ValueError as exc:
        raise ReleaseGuardError(f"Invalid calendar releaseDate: {release_date!r}") from exc

    notes = manifest.get("releaseNotes")
    if not isinstance(notes, list) or len(notes) > MAX_RELEASE_NOTES_COUNT:
        raise ReleaseGuardError("releaseNotes must be a list within allowed item count.")
    for item in notes:
        if not isinstance(item, str) or not item.strip() or len(item) > MAX_RELEASE_NOTE_LENGTH:
            raise ReleaseGuardError(f"Invalid releaseNotes entry: {item!r}")

    apk_url = manifest.get("apkUrl")
    if not isinstance(apk_url, str) or not is_valid_approved_release_url(apk_url, repo, expected_tag):
        raise ReleaseGuardError(f"Invalid or unapproved apkUrl: {apk_url!r}")

    apk_sha256 = manifest.get("apkSha256")
    if not isinstance(apk_sha256, str) or not SHA256_RE.match(apk_sha256):
        raise ReleaseGuardError("apkSha256 must be a 64-character lowercase hexadecimal digest.")

    min_code = manifest.get("minSupportedVersionCode")
    if isinstance(min_code, bool) or not isinstance(min_code, int) or not (1 <= min_code <= version_code):
        raise ReleaseGuardError(
            f"minSupportedVersionCode ({min_code!r}) must be between 1 and {version_code}."
        )

    mandatory = manifest.get("mandatory")
    if not isinstance(mandatory, bool):
        raise ReleaseGuardError(f"mandatory must be a boolean, got {mandatory!r}")

    encoded = (json.dumps(manifest, indent=2) + "\n").encode("utf-8")
    if len(encoded) > MAX_MANIFEST_SIZE_BYTES:
        raise ReleaseGuardError(f"Serialized manifest exceeds {MAX_MANIFEST_SIZE_BYTES} bytes.")


def update_manifest_atomically(
    *,
    manifest_path: Path,
    tag: str,
    version_name: str,
    version_code: int,
    apk_sha256: str,
    repo: str,
    mandatory_raw: str,
    min_code_raw: str,
    notes_path: Optional[Path] = None,
    release_date: Optional[str] = None,
) -> dict:
    clean_tag = tag.strip()
    clean_name = version_name.strip()
    clean_sha = apk_sha256.strip().lower()
    clean_repo = repo.strip()

    if not TAG_RE.match(clean_tag) or clean_tag != f"v{clean_name}":
        raise ReleaseGuardError(f"Tag '{clean_tag}' does not match versionName '{clean_name}'.")
    if not REPO_RE.match(clean_repo):
        raise ReleaseGuardError(f"Invalid GitHub repository slug: '{clean_repo}'.")
    if not SHA256_RE.match(clean_sha):
        raise ReleaseGuardError("Refusing to write manifest with missing or invalid SHA-256 checksum.")
    if not POS_INT_RE.match(min_code_raw.strip()):
        raise ReleaseGuardError(f"Invalid minSupportedVersionCode: '{min_code_raw}'.")
    min_code = int(min_code_raw.strip())
    clean_mandatory = mandatory_raw.strip().lower()
    if clean_mandatory not in {"true", "false"}:
        raise ReleaseGuardError(f"Invalid mandatory value: '{mandatory_raw}'.")

    current_code = read_current_manifest_version_code(manifest_path, allow_missing=False)
    if version_code <= current_code:
        raise ReleaseGuardError(
            f"Refusing to overwrite version.json: incoming versionCode ({version_code}) "
            f"is not newer than live versionCode ({current_code})."
        )

    resolved_date = (
        release_date.strip()
        if release_date
        else datetime.datetime.now(datetime.timezone.utc).date().isoformat()
    )
    manifest = {
        "latestVersionName": clean_name,
        "latestVersionCode": version_code,
        "releaseDate": resolved_date,
        "releaseNotes": extract_release_notes(notes_path),
        "apkUrl": f"https://github.com/{clean_repo}/releases/download/{clean_tag}/SalahSL-{clean_tag}.apk",
        "apkSha256": clean_sha,
        "minSupportedVersionCode": min_code,
        "mandatory": clean_mandatory == "true",
    }
    validate_manifest_dict(manifest, clean_repo, expected_tag=clean_tag)

    payload = json.dumps(manifest, indent=2) + "\n"
    fd, tmp_name = tempfile.mkstemp(
        prefix=".version.json.tmp.",
        dir=str(manifest_path.parent),
    )
    tmp_path = Path(tmp_name)
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as fh:
            fh.write(payload)
            fh.flush()
            os.fsync(fh.fileno())
        os.replace(tmp_path, manifest_path)
    except Exception:
        tmp_path.unlink(missing_ok=True)
        raise

    return manifest


def _main(argv: Optional[list[str]] = None) -> int:
    parser = argparse.ArgumentParser(description="SalahSL release validation & manifest guard")
    sub = parser.add_subparsers(dest="cmd", required=True)

    p_meta = sub.add_parser("validate-metadata")
    p_meta.add_argument("--tag", required=True)
    p_meta.add_argument("--gradle", required=True)
    p_meta.add_argument("--manifest", required=True)
    p_meta.add_argument("--min-code", default="1")
    p_meta.add_argument("--mandatory", default="false")
    p_meta.add_argument("--expected-package", default=DEFAULT_PACKAGE_ID)
    p_meta.add_argument("--github-output", default=os.environ.get("GITHUB_OUTPUT"))

    p_push = sub.add_parser("detect-push-release")
    p_push.add_argument("--gradle", required=True)
    p_push.add_argument("--manifest", required=True)
    p_push.add_argument("--expected-package", default=DEFAULT_PACKAGE_ID)
    p_push.add_argument("--github-output", default=os.environ.get("GITHUB_OUTPUT"))

    p_apk = sub.add_parser("validate-apk")
    p_apk.add_argument("--apk", required=True)
    p_apk.add_argument("--badging-file", required=True)
    p_apk.add_argument("--expected-package", default=DEFAULT_PACKAGE_ID)
    p_apk.add_argument("--expected-version-name", required=True)
    p_apk.add_argument("--expected-version-code", type=int, required=True)
    p_apk.add_argument("--github-output", default=os.environ.get("GITHUB_OUTPUT"))

    p_asset = sub.add_parser("verify-published-asset")
    p_asset.add_argument("--url", required=True)
    p_asset.add_argument("--expected-sha256", required=True)
    p_asset.add_argument("--repo", required=True)
    p_asset.add_argument("--expected-tag", required=True)
    p_asset.add_argument("--attempts", type=int, default=6)
    p_asset.add_argument("--retry-delay", type=float, default=5.0)

    p_upd = sub.add_parser("update-manifest")
    p_upd.add_argument("--manifest", required=True)
    p_upd.add_argument("--tag", required=True)
    p_upd.add_argument("--version-name", required=True)
    p_upd.add_argument("--version-code", type=int, required=True)
    p_upd.add_argument("--apk-sha256", required=True)
    p_upd.add_argument("--repo", required=True)
    p_upd.add_argument("--mandatory", default="false")
    p_upd.add_argument("--min-code", default="1")
    p_upd.add_argument("--notes-file", default="")

    args = parser.parse_args(argv)
    try:
        if args.cmd == "validate-metadata":
            out = validate_release_metadata(
                tag=args.tag,
                gradle_path=Path(args.gradle),
                manifest_path=Path(args.manifest),
                min_code_raw=args.min_code,
                mandatory_raw=args.mandatory,
                expected_package=args.expected_package,
            )
            write_github_outputs(args.github_output, out)
            print(
                f"Validated metadata: tag={out['tag']} package={out['package_id']} "
                f"versionCode={out['version_code']} (prev={out['previous_version_code']})"
            )
        elif args.cmd == "detect-push-release":
            out = decide_push_release(
                gradle_path=Path(args.gradle),
                manifest_path=Path(args.manifest),
                expected_package=args.expected_package,
            )
            write_github_outputs(args.github_output, out)
            if out["should_release"] == "true":
                print(
                    f"Version bump detected: releasing {out['tag']} "
                    f"(versionCode {out['previous_version_code']} -> {out['version_code']})"
                )
            else:
                print(
                    f"No version bump: versionCode {out['version_code']} matches live version.json; skipping release."
                )
        elif args.cmd == "validate-apk":
            badging = Path(args.badging_file).read_text(encoding="utf-8")
            out = validate_built_apk(
                apk_path=Path(args.apk),
                badging_text=badging,
                expected_package=args.expected_package,
                expected_version_name=args.expected_version_name,
                expected_version_code=args.expected_version_code,
            )
            write_github_outputs(args.github_output, out)
            print(
                f"Validated APK: sha256={out['apk_sha256']} size={out['apk_size_bytes']} bytes"
            )
        elif args.cmd == "verify-published-asset":
            out = verify_published_asset(
                url=args.url,
                expected_sha256=args.expected_sha256,
                repo=args.repo,
                expected_tag=args.expected_tag,
                attempts=args.attempts,
                retry_delay_seconds=args.retry_delay,
            )
            print(
                f"Verified published asset: sha256={out['verified_sha256']} size={out['verified_bytes']} bytes"
            )
        elif args.cmd == "update-manifest":
            notes_path = Path(args.notes_file) if args.notes_file else None
            manifest = update_manifest_atomically(
                manifest_path=Path(args.manifest),
                tag=args.tag,
                version_name=args.version_name,
                version_code=args.version_code,
                apk_sha256=args.apk_sha256,
                repo=args.repo,
                mandatory_raw=args.mandatory,
                min_code_raw=args.min_code,
                notes_path=notes_path,
            )
            print(
                f"Updated manifest atomically: v{manifest['latestVersionName']} "
                f"(code {manifest['latestVersionCode']})"
            )
        return 0
    except ReleaseGuardError as exc:
        print(f"::error::{exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(_main())
