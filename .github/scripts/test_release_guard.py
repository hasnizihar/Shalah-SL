#!/usr/bin/env python3
"""Unit tests for .github/scripts/release_guard.py and .github/workflows/release.yml invariants."""

from __future__ import annotations

import hashlib
import io
import json
import re
import sys
import tempfile
import unittest
import urllib.error
import urllib.request
from pathlib import Path

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent.parent
sys.path.insert(0, str(SCRIPT_DIR))

import release_guard as rg  # noqa: E402

SAMPLE_SHA = hashlib.sha256(b"salahsl-release-apk-payload").hexdigest()
OTHER_SHA = "f" * 64
SAMPLE_REPO = "hasnizihar/Shalah-SL"


class FakeResponse:
    def __init__(
        self,
        data: bytes,
        *,
        status: int = 200,
        url: str = f"https://objects.githubusercontent.com/asset/SalahSL-v1.1.0.apk",
        headers: dict[str, str] | None = None,
    ):
        self._buf = io.BytesIO(data)
        self.status = status
        self._url = url
        self.headers = headers if headers is not None else {"Content-Length": str(len(data))}

    def getcode(self) -> int:
        return self.status

    def geturl(self) -> str:
        return self._url

    def read(self, size: int = -1) -> bytes:
        return self._buf.read(size)

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc, tb):
        return False


class FakeOpener:
    def __init__(self, handler):
        self._handler = handler

    def open(self, req, timeout=60):
        return self._handler(req)


class ReleaseGuardTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.gradle = self.root / "build.gradle.kts"
        self.gradle.write_text(
            'android {\n'
            '  defaultConfig {\n'
            '    applicationId = "com.aistudio.salahsl.kxmqvr"\n'
            '    versionCode = 2\n'
            '    versionName = "1.1.0"\n'
            '  }\n'
            '}\n',
            encoding="utf-8",
        )
        self.manifest = self.root / "version.json"
        self.initial_manifest = {
            "latestVersionName": "1.0.0",
            "latestVersionCode": 1,
            "releaseDate": "2026-12-07",
            "releaseNotes": ["Initial release."],
            "apkUrl": f"https://github.com/{SAMPLE_REPO}/releases/download/v1.0.0/SalahSL-v1.0.0.apk",
            "apkSha256": "",
            "minSupportedVersionCode": 1,
            "mandatory": False,
        }
        self.manifest.write_text(json.dumps(self.initial_manifest, indent=2) + "\n", encoding="utf-8")

    def tearDown(self) -> None:
        self.tmp.cleanup()

    def test_validate_metadata_accepts_valid_release(self) -> None:
        out = rg.validate_release_metadata(
            tag="v1.1.0",
            gradle_path=self.gradle,
            manifest_path=self.manifest,
            min_code_raw="1",
            mandatory_raw="false",
        )
        self.assertEqual(out["tag"], "v1.1.0")
        self.assertEqual(out["version_name"], "1.1.0")
        self.assertEqual(out["version_code"], "2")
        self.assertEqual(out["package_id"], "com.aistudio.salahsl.kxmqvr")

    def test_validate_metadata_rejects_tag_mismatch_and_shell_injection(self) -> None:
        with self.assertRaises(rg.ReleaseGuardError):
            rg.validate_release_metadata(
                tag="v1.2.0",
                gradle_path=self.gradle,
                manifest_path=self.manifest,
                min_code_raw="1",
                mandatory_raw="false",
            )
        for bad_tag in ("1.1.0", "v1.1.0; id", "v1.1.0$(whoami)", "v1.1", ""):
            with self.assertRaises(rg.ReleaseGuardError):
                rg.validate_release_metadata(
                    tag=bad_tag,
                    gradle_path=self.gradle,
                    manifest_path=self.manifest,
                    min_code_raw="1",
                    mandatory_raw="false",
                )

    def test_validate_metadata_rejects_version_regression_and_bad_min_code(self) -> None:
        self.initial_manifest["latestVersionCode"] = 2
        self.manifest.write_text(json.dumps(self.initial_manifest), encoding="utf-8")
        with self.assertRaises(rg.ReleaseGuardError):
            rg.validate_release_metadata(
                tag="v1.1.0",
                gradle_path=self.gradle,
                manifest_path=self.manifest,
                min_code_raw="1",
                mandatory_raw="false",
            )

        self.initial_manifest["latestVersionCode"] = 1
        self.manifest.write_text(json.dumps(self.initial_manifest), encoding="utf-8")
        for bad_min in ("0", "-1", "3", "1;echo"):
            with self.assertRaises(rg.ReleaseGuardError):
                rg.validate_release_metadata(
                    tag="v1.1.0",
                    gradle_path=self.gradle,
                    manifest_path=self.manifest,
                    min_code_raw=bad_min,
                    mandatory_raw="false",
                )

    def test_decide_push_release_triggers_only_on_version_bump(self) -> None:
        # Gradle versionCode=2 > manifest versionCode=1 -> release v1.1.0
        bump = rg.decide_push_release(gradle_path=self.gradle, manifest_path=self.manifest)
        self.assertEqual(bump["should_release"], "true")
        self.assertEqual(bump["tag"], "v1.1.0")
        self.assertEqual(bump["version_code"], "2")

        # Same versionCode -> skip cleanly (no spurious failure on regular pushes)
        self.initial_manifest["latestVersionCode"] = 2
        self.manifest.write_text(json.dumps(self.initial_manifest), encoding="utf-8")
        same = rg.decide_push_release(gradle_path=self.gradle, manifest_path=self.manifest)
        self.assertEqual(same["should_release"], "false")

        # Lower versionCode -> block regression
        self.initial_manifest["latestVersionCode"] = 3
        self.manifest.write_text(json.dumps(self.initial_manifest), encoding="utf-8")
        with self.assertRaises(rg.ReleaseGuardError):
            rg.decide_push_release(gradle_path=self.gradle, manifest_path=self.manifest)

        # Placeholder 64-zero SHA manifest treated as prior unreleased code -> allows release
        self.initial_manifest["latestVersionCode"] = 2
        self.initial_manifest["apkSha256"] = "0" * 64
        self.manifest.write_text(json.dumps(self.initial_manifest), encoding="utf-8")
        placeholder_bump = rg.decide_push_release(gradle_path=self.gradle, manifest_path=self.manifest)
        self.assertEqual(placeholder_bump["should_release"], "true")
        self.assertEqual(placeholder_bump["version_code"], "2")

    def test_validate_built_apk_checks_package_version_and_size(self) -> None:
        apk = self.root / "SalahSL-v1.1.0.apk"
        apk.write_bytes(b"salahsl-release-apk-payload")
        good_badging = "package: name='com.aistudio.salahsl.kxmqvr' versionCode='2' versionName='1.1.0' platformBuildVersionName='16'\n"

        out = rg.validate_built_apk(
            apk_path=apk,
            badging_text=good_badging,
            expected_package="com.aistudio.salahsl.kxmqvr",
            expected_version_name="1.1.0",
            expected_version_code=2,
        )
        self.assertEqual(out["apk_sha256"], SAMPLE_SHA)

        # Incorrect package ID
        with self.assertRaises(rg.ReleaseGuardError):
            rg.validate_built_apk(
                apk_path=apk,
                badging_text=good_badging.replace("com.aistudio.salahsl.kxmqvr", "com.wrong.pkg"),
                expected_package="com.aistudio.salahsl.kxmqvr",
                expected_version_name="1.1.0",
                expected_version_code=2,
            )

        # Incorrect versionCode
        with self.assertRaises(rg.ReleaseGuardError):
            rg.validate_built_apk(
                apk_path=apk,
                badging_text=good_badging.replace("versionCode='2'", "versionCode='1'"),
                expected_package="com.aistudio.salahsl.kxmqvr",
                expected_version_name="1.1.0",
                expected_version_code=2,
            )

        # Incorrect versionName
        with self.assertRaises(rg.ReleaseGuardError):
            rg.validate_built_apk(
                apk_path=apk,
                badging_text=good_badging.replace("versionName='1.1.0'", "versionName='1.0.9'"),
                expected_package="com.aistudio.salahsl.kxmqvr",
                expected_version_name="1.1.0",
                expected_version_code=2,
            )

        # Exceeds size limit
        with self.assertRaises(rg.SizeLimitError):
            rg.validate_built_apk(
                apk_path=apk,
                badging_text=good_badging,
                expected_package="com.aistudio.salahsl.kxmqvr",
                expected_version_name="1.1.0",
                expected_version_code=2,
                max_bytes=4,
            )

    def test_redirect_and_url_allowlists_block_downgrade_and_foreign_hosts(self) -> None:
        good_url = f"https://github.com/{SAMPLE_REPO}/releases/download/v1.1.0/SalahSL-v1.1.0.apk"
        self.assertTrue(rg.is_valid_approved_release_url(good_url, SAMPLE_REPO, "v1.1.0"))
        self.assertFalse(rg.is_valid_approved_release_url(good_url.replace("https://", "http://"), SAMPLE_REPO, "v1.1.0"))
        self.assertFalse(rg.is_valid_approved_release_url(good_url, SAMPLE_REPO, "v1.2.0"))
        self.assertTrue(
            rg.is_valid_asset_redirect_url("https://objects.githubusercontent.com/abc/file.apk", SAMPLE_REPO)
        )
        self.assertTrue(
            rg.is_valid_asset_redirect_url("https://release-assets.githubusercontent.com/abc/file.apk", SAMPLE_REPO)
        )
        self.assertFalse(
            rg.is_valid_asset_redirect_url("http://objects.githubusercontent.com/abc/file.apk", SAMPLE_REPO)
        )
        self.assertFalse(
            rg.is_valid_asset_redirect_url("https://evil.example.com/file.apk", SAMPLE_REPO)
        )

        # Exercise StrictHttpsRedirectHandler directly
        opener = rg._build_safe_opener(SAMPLE_REPO)
        handler = next(h for h in opener.handlers if isinstance(h, urllib.request.HTTPRedirectHandler))
        req = urllib.request.Request(good_url)
        with self.assertRaises(rg.SecurityRedirectError):
            handler.redirect_request(req, None, 302, "Found", {}, "http://objects.githubusercontent.com/x")
        with self.assertRaises(rg.SecurityRedirectError):
            handler.redirect_request(req, None, 302, "Found", {}, "https://evil.example.com/x")
        next_req = handler.redirect_request(
            req, None, 302, "Found", {}, "https://objects.githubusercontent.com/bucket/asset.apk?sig=ok"
        )
        self.assertTrue(next_req.full_url.startswith("https://objects.githubusercontent.com/"))

    def test_verify_published_asset_checks_reachability_checksum_truncation_and_size(self) -> None:
        payload = b"salahsl-release-apk-payload"
        url = f"https://github.com/{SAMPLE_REPO}/releases/download/v1.1.0/SalahSL-v1.1.0.apk"

        # Succeeds after 1 transient 404 retry
        calls = {"n": 0}
        def flaky_handler(req):
            calls["n"] += 1
            if calls["n"] == 1:
                raise urllib.error.HTTPError(req.full_url, 404, "Not Found", {}, None)
            return FakeResponse(payload)

        res = rg.verify_published_asset(
            url=url,
            expected_sha256=SAMPLE_SHA,
            repo=SAMPLE_REPO,
            expected_tag="v1.1.0",
            attempts=2,
            retry_delay_seconds=0,
            opener_factory=lambda: FakeOpener(flaky_handler),
        )
        self.assertEqual(res["verified_sha256"], SAMPLE_SHA)
        self.assertEqual(calls["n"], 2)

        # Checksum mismatch fails immediately without retrying
        mismatch_calls = {"n": 0}
        def mismatch_handler(req):
            mismatch_calls["n"] += 1
            return FakeResponse(b"tampered-payload")

        with self.assertRaises(rg.ChecksumMismatchError):
            rg.verify_published_asset(
                url=url,
                expected_sha256=SAMPLE_SHA,
                repo=SAMPLE_REPO,
                expected_tag="v1.1.0",
                attempts=3,
                retry_delay_seconds=0,
                opener_factory=lambda: FakeOpener(mismatch_handler),
            )
        self.assertEqual(mismatch_calls["n"], 1)

        # Chunked download exceeding max_bytes fails immediately
        with self.assertRaises(rg.SizeLimitError):
            rg.verify_published_asset(
                url=url,
                expected_sha256=SAMPLE_SHA,
                repo=SAMPLE_REPO,
                expected_tag="v1.1.0",
                max_bytes=8,
                attempts=2,
                retry_delay_seconds=0,
                opener_factory=lambda: FakeOpener(lambda req: FakeResponse(payload, headers={})),
            )

        # Truncated download fails
        with self.assertRaises(rg.ReleaseGuardError):
            rg.verify_published_asset(
                url=url,
                expected_sha256=SAMPLE_SHA,
                repo=SAMPLE_REPO,
                expected_tag="v1.1.0",
                attempts=1,
                retry_delay_seconds=0,
                opener_factory=lambda: FakeOpener(
                    lambda req: FakeResponse(payload[:5], headers={"Content-Length": str(len(payload))})
                ),
            )

    def test_update_manifest_atomically_leaves_live_manifest_untouched_on_failure(self) -> None:
        original_bytes = self.manifest.read_bytes()

        # Blank checksum
        with self.assertRaises(rg.ReleaseGuardError):
            rg.update_manifest_atomically(
                manifest_path=self.manifest,
                tag="v1.1.0",
                version_name="1.1.0",
                version_code=2,
                apk_sha256="",
                repo=SAMPLE_REPO,
                mandatory_raw="false",
                min_code_raw="1",
            )
        self.assertEqual(self.manifest.read_bytes(), original_bytes)

        # Version regression (trying to publish code 1 over code 1)
        with self.assertRaises(rg.ReleaseGuardError):
            rg.update_manifest_atomically(
                manifest_path=self.manifest,
                tag="v1.0.0",
                version_name="1.0.0",
                version_code=1,
                apk_sha256=SAMPLE_SHA,
                repo=SAMPLE_REPO,
                mandatory_raw="false",
                min_code_raw="1",
            )
        self.assertEqual(self.manifest.read_bytes(), original_bytes)

        # Valid update writes cleanly and leaves no temp files
        updated = rg.update_manifest_atomically(
            manifest_path=self.manifest,
            tag="v1.1.0",
            version_name="1.1.0",
            version_code=2,
            apk_sha256=SAMPLE_SHA,
            repo=SAMPLE_REPO,
            mandatory_raw="false",
            min_code_raw="1",
            notes_path=REPO_ROOT / "docs" / "RELEASE_NOTES_v1.1.0.md",
            release_date="2026-12-08",
        )
        self.assertEqual(updated["latestVersionCode"], 2)
        self.assertEqual(updated["apkSha256"], SAMPLE_SHA)
        self.assertLessEqual(len(updated["releaseNotes"]), rg.WORKFLOW_NOTES_LIMIT)
        for line in updated["releaseNotes"]:
            self.assertLessEqual(len(line), rg.MAX_RELEASE_NOTE_LENGTH)
        leftovers = [p for p in self.root.iterdir() if p.name.startswith(".version.json.tmp.")]
        self.assertEqual(leftovers, [])

    def test_release_workflow_static_security_invariants(self) -> None:
        workflow = (REPO_ROOT / ".github" / "workflows" / "release.yml").read_text(encoding="utf-8")
        self.assertIn("concurrency:", workflow)
        self.assertIn("cancel-in-progress: false", workflow)
        self.assertIn("environment: release", workflow)

        # Ordering: apksigner & validate-apk -> action-gh-release -> verify-published-asset -> update-manifest
        pos_signer = workflow.index("apksigner")
        pos_val_apk = workflow.index("validate-apk")
        pos_publish = workflow.index("softprops/action-gh-release@v2")
        pos_verify_asset = workflow.index("verify-published-asset")
        pos_update_manifest = workflow.index("update-manifest")
        self.assertLess(pos_signer, pos_publish)
        self.assertLess(pos_val_apk, pos_publish)
        self.assertLess(pos_publish, pos_verify_asset)
        self.assertLess(pos_verify_asset, pos_update_manifest)

        # Ensure zero `${{ ... }}` direct interpolations inside `run:` shell blocks
        in_run_block = False
        run_indent = 0
        for lineno, line in enumerate(workflow.splitlines(), start=1):
            stripped = line.lstrip(" ")
            indent = len(line) - len(stripped)
            if in_run_block:
                if stripped and indent <= run_indent:
                    in_run_block = False
                else:
                    self.assertNotIn(
                        "${{",
                        line,
                        f"Unsafe direct expression interpolation inside run block at line {lineno}: {line}",
                    )
            if re.match(r"^\s*run:\s*\|", line):
                in_run_block = True
                run_indent = indent
            elif re.match(r"^\s*run:\s+\S+", line):
                self.assertNotIn(
                    "${{",
                    line,
                    f"Unsafe direct expression interpolation in single-line run at line {lineno}: {line}",
                )


if __name__ == "__main__":
    unittest.main()
