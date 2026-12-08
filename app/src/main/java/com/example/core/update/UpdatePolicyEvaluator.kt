package com.example.core.update

import com.example.domain.model.ApkVerificationResult
import com.example.domain.model.RemoteVersionManifest
import com.example.domain.model.UpdatePrefs
import java.io.File
import java.io.InputStream
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Locale

/**
 * Pure JVM policy, URL allowlist, and cryptographic helper for SalahSL's GitHub Releases update pipeline.
 */
object UpdatePolicyEvaluator {
    const val AUTO_CHECK_THROTTLE_MS: Long = 24L * 60L * 60L * 1000L
    const val DEFAULT_MANIFEST_URL: String =
        "https://raw.githubusercontent.com/hasnizihar/Shalah-SL/main/version.json"

    const val APPROVED_REPO_HOST: String = "github.com"
    const val APPROVED_MANIFEST_HOST: String = "raw.githubusercontent.com"
    const val APPROVED_RELEASE_PATH_PREFIX: String = "/hasnizihar/Shalah-SL/releases/download/"
    const val APPROVED_MANIFEST_PATH_PREFIX: String = "/hasnizihar/Shalah-SL/"

    val APPROVED_GITHUB_ASSET_HOSTS: Set<String> = setOf(
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
    )

    const val MAX_APK_SIZE_BYTES: Long = 150L * 1024L * 1024L
    const val MAX_MANIFEST_SIZE_BYTES: Int = 64 * 1024
    const val MAX_RELEASE_NOTES_COUNT: Int = 12
    const val MAX_RELEASE_NOTE_LENGTH: Int = 280
    const val MAX_VERSION_NAME_LENGTH: Int = 32
    const val MAX_REDIRECTS: Int = 5

    private const val SHA256_HEX_LENGTH = 64
    private const val IO_BUFFER_SIZE = 8 * 1024

    private val VERSION_NAME_REGEX =
        Regex("^[0-9]+\\.[0-9]+\\.[0-9]+([-.][0-9A-Za-z]+(\\.[0-9A-Za-z]+)*)?$")
    private val RELEASE_TAG_REGEX =
        Regex("^v[0-9]+\\.[0-9]+\\.[0-9]+([-.][0-9A-Za-z]+(\\.[0-9A-Za-z]+)*)?$")
    private val APK_FILENAME_REGEX =
        Regex("^[0-9A-Za-z][0-9A-Za-z._-]*\\.apk$")
    private val ISO_DATE_REGEX =
        Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    private val UNSAFE_FILENAME_CHARS_REGEX =
        Regex("[^0-9A-Za-z._-]")

    fun isUpdateAvailable(
        installedVersionCode: Int,
        manifest: RemoteVersionManifest,
    ): Boolean = manifest.latestVersionCode > installedVersionCode

    fun isMandatoryUpdate(
        installedVersionCode: Int,
        manifest: RemoteVersionManifest,
    ): Boolean {
        if (!isUpdateAvailable(installedVersionCode, manifest)) return false
        return manifest.mandatory || installedVersionCode < manifest.minSupportedVersionCode
    }

    fun shouldRunAutoCheck(
        lastCheckedAtMs: Long,
        nowMs: Long,
        throttleMs: Long = AUTO_CHECK_THROTTLE_MS,
    ): Boolean {
        if (lastCheckedAtMs <= 0L) return true
        if (nowMs < lastCheckedAtMs) return true
        return (nowMs - lastCheckedAtMs) >= throttleMs
    }

    fun shouldShowUpdatePrompt(
        installedVersionCode: Int,
        manifest: RemoteVersionManifest,
        prefs: UpdatePrefs,
        manual: Boolean,
    ): Boolean {
        if (!isUpdateAvailable(installedVersionCode, manifest)) return false
        if (manual || isMandatoryUpdate(installedVersionCode, manifest)) return true
        return manifest.latestVersionCode > prefs.dismissedVersionCode
    }

    fun shouldPostSystemNotification(
        installedVersionCode: Int,
        manifest: RemoteVersionManifest,
        prefs: UpdatePrefs,
    ): Boolean {
        if (!isUpdateAvailable(installedVersionCode, manifest)) return false
        return manifest.latestVersionCode > prefs.notifiedVersionCode
    }

    fun isValidVersionName(rawVersion: String): Boolean {
        val trimmed = rawVersion.trim()
        return trimmed.length in 1..MAX_VERSION_NAME_LENGTH && VERSION_NAME_REGEX.matches(trimmed)
    }

    fun isValidReleaseTag(rawTag: String): Boolean {
        val trimmed = rawTag.trim()
        return trimmed.length in 2..(MAX_VERSION_NAME_LENGTH + 1) && RELEASE_TAG_REGEX.matches(trimmed)
    }

    fun doesTagMatchVersionName(tag: String, versionName: String): Boolean {
        if (!isValidReleaseTag(tag) || !isValidVersionName(versionName)) return false
        return tag.trim() == "v${versionName.trim()}"
    }

    fun isValidReleaseDate(rawDate: String): Boolean {
        val trimmed = rawDate.trim()
        if (trimmed.isEmpty()) return true
        if (!ISO_DATE_REGEX.matches(trimmed)) return false
        return runCatching { LocalDate.parse(trimmed) }.isSuccess
    }

    fun isValidHttpsUrl(rawUrl: String): Boolean {
        val uri = parseStrictHttpsUri(rawUrl) ?: return false
        return !uri.host.isNullOrBlank()
    }

    fun isValidApprovedReleaseApkUrl(rawUrl: String): Boolean {
        val uri = parseStrictHttpsUri(rawUrl) ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        if (host != APPROVED_REPO_HOST) return false
        if (uri.rawQuery != null || uri.rawFragment != null) return false

        val rawPath = uri.rawPath ?: return false
        if (rawPath.contains("..") || rawPath.contains('\\') || rawPath.contains("//") || rawPath.contains('%')) {
            return false
        }
        if (!rawPath.startsWith(APPROVED_RELEASE_PATH_PREFIX)) return false

        val suffix = rawPath.removePrefix(APPROVED_RELEASE_PATH_PREFIX)
        val segments = suffix.split('/')
        if (segments.size != 2) return false
        val tag = segments[0]
        val filename = segments[1]
        return isValidReleaseTag(tag) &&
            APK_FILENAME_REGEX.matches(filename) &&
            !filename.contains("..")
    }

    fun isValidApprovedAssetRedirectUrl(rawUrl: String): Boolean {
        val uri = parseStrictHttpsUri(rawUrl) ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        if (host == APPROVED_REPO_HOST) {
            return isValidApprovedReleaseApkUrl(rawUrl)
        }
        if (host !in APPROVED_GITHUB_ASSET_HOSTS) return false
        val rawPath = uri.rawPath ?: return false
        return rawPath.startsWith("/") &&
            rawPath.length > 1 &&
            !rawPath.contains("..") &&
            !rawPath.contains('\\')
    }

    fun isValidManifestRedirectUrl(rawUrl: String): Boolean {
        val uri = parseStrictHttpsUri(rawUrl) ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        if (host != APPROVED_MANIFEST_HOST) return false
        val rawPath = uri.rawPath ?: return false
        return rawPath.startsWith(APPROVED_MANIFEST_PATH_PREFIX) &&
            !rawPath.contains("..") &&
            !rawPath.contains('\\') &&
            !rawPath.contains("//")
    }

    private fun parseStrictHttpsUri(rawUrl: String): URI? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.isISOControl() }) return null
        return runCatching {
            val uri = URI(trimmed)
            val isHttps = uri.scheme?.equals("https", ignoreCase = true) == true
            val validPort = uri.port == -1 || uri.port == 443
            val hasNoUserInfo = uri.rawUserInfo == null
            val hasHost = !uri.host.isNullOrBlank()
            if (isHttps && validPort && hasNoUserInfo && hasHost) uri else null
        }.getOrNull()
    }

    fun isValidSha256Hex(rawHash: String): Boolean {
        val trimmed = rawHash.trim()
        if (trimmed.length != SHA256_HEX_LENGTH) return false
        return trimmed.all { ch ->
            ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'
        }
    }

    fun isValidContentLength(
        contentLength: Long,
        maxBytes: Long = MAX_APK_SIZE_BYTES,
    ): Boolean {
        if (maxBytes <= 0L) return false
        return contentLength == -1L || contentLength in 1L..maxBytes
    }

    fun sanitizeVersionForFilename(versionName: String): String {
        val replaced = versionName.trim()
            .replace(UNSAFE_FILENAME_CHARS_REGEX, "_")
            .replace(Regex("\\.{2,}"), "_")
            .trim('.', '_', '-')
        return replaced.ifEmpty { "update" }.take(MAX_VERSION_NAME_LENGTH)
    }

    fun isSafeFileInsideDirectory(baseDir: File, candidate: File): Boolean {
        return runCatching {
            val canonicalBase = baseDir.canonicalFile
            val canonicalCandidate = candidate.canonicalFile
            canonicalCandidate.parentFile == canonicalBase
        }.getOrDefault(false)
    }

    /**
     * Validates that a newer-version manifest is complete and safe before exposing an update prompt,
     * posting a system notification, recording a check timestamp, or starting a download.
     * Returns a user-facing error message if invalid, or `null` when valid.
     */
    fun validateInstallableUpdateManifest(
        manifest: RemoteVersionManifest,
        installedVersionCode: Int,
        requireApprovedApkUrl: Boolean = true,
    ): String? {
        if (manifest.latestVersionCode <= 0) {
            return "Update information has an invalid version code."
        }
        if (manifest.latestVersionCode <= installedVersionCode) {
            return "Update version is not newer than the installed app."
        }
        if (!isValidVersionName(manifest.latestVersionName)) {
            return "Update information has an invalid version label."
        }
        if (manifest.minSupportedVersionCode !in 1..manifest.latestVersionCode) {
            return "Update information has an invalid minimum supported version."
        }
        if (!isValidReleaseDate(manifest.releaseDate)) {
            return "Update information has an invalid release date."
        }
        if (manifest.releaseNotes.size > MAX_RELEASE_NOTES_COUNT ||
            manifest.releaseNotes.any { it.length > MAX_RELEASE_NOTE_LENGTH }
        ) {
            return "Update release notes exceed safety limits."
        }
        val urlValid = if (requireApprovedApkUrl) {
            isValidApprovedReleaseApkUrl(manifest.apkUrl)
        } else {
            isValidHttpsUrl(manifest.apkUrl)
        }
        if (!urlValid) {
            return "Update link is not an approved SalahSL release URL."
        }
        if (!isValidSha256Hex(manifest.apkSha256)) {
            return "This release is missing a valid SHA-256 checksum and cannot be offered."
        }
        return null
    }

    fun verifyArchiveMetadata(
        archivePackageName: String?,
        expectedPackageName: String,
        archiveVersionCode: Long,
        expectedVersionCode: Int,
        installedDigests: Set<String>,
        archiveDigests: Set<String>,
        requireExactSignerSet: Boolean,
        installedVersionCode: Long = 0L,
    ): ApkVerificationResult {
        if (archivePackageName.isNullOrBlank() || archivePackageName != expectedPackageName) {
            return ApkVerificationResult.PackageMismatch
        }
        if (archiveVersionCode <= 0L ||
            archiveVersionCode < expectedVersionCode.toLong() ||
            (installedVersionCode > 0L && archiveVersionCode < installedVersionCode)
        ) {
            return ApkVerificationResult.VersionDowngrade
        }
        if (archiveVersionCode != expectedVersionCode.toLong()) {
            return ApkVerificationResult.VersionMismatch
        }
        if (!verifyCertificateDigests(installedDigests, archiveDigests, requireExactSignerSet)) {
            return ApkVerificationResult.SignatureMismatch
        }
        return ApkVerificationResult.Valid
    }

    fun computeSha256Hex(file: File): String =
        file.inputStream().buffered(IO_BUFFER_SIZE).use(::computeSha256Hex)

    fun computeSha256Hex(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(IO_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            if (read == 0) continue
            digest.update(buffer, 0, read)
        }
        return digest.digest().toLowerHex()
    }

    fun computeSha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(bytes).toLowerHex()
    }

    fun verifyChecksum(actualHex: String, expectedHex: String): Boolean {
        val a = actualHex.trim().lowercase(Locale.ROOT)
        val b = expectedHex.trim().lowercase(Locale.ROOT)
        if (!isValidSha256Hex(a) || !isValidSha256Hex(b)) return false
        return MessageDigest.isEqual(
            a.toByteArray(StandardCharsets.US_ASCII),
            b.toByteArray(StandardCharsets.US_ASCII),
        )
    }

    /**
     * Compares installed and archive signing certificate SHA-256 digests.
     * - When [requireExactSetMatch] is true (e.g., multi-signer APKs), every signer must match exactly.
     * - When false (single-signer / Android v3 signing lineage), allows certificate rotation overlap.
     */
    fun verifyCertificateDigests(
        installedDigests: Set<String>,
        archiveDigests: Set<String>,
        requireExactSetMatch: Boolean = false,
    ): Boolean {
        if (installedDigests.isEmpty() || archiveDigests.isEmpty()) return false
        val normalizedInstalled = installedDigests.map { it.trim().lowercase(Locale.ROOT) }
        val normalizedArchive = archiveDigests.map { it.trim().lowercase(Locale.ROOT) }
        if (normalizedInstalled.any { !isValidSha256Hex(it) } ||
            normalizedArchive.any { !isValidSha256Hex(it) }
        ) {
            return false
        }
        val installedSet = normalizedInstalled.toSet()
        val archiveSet = normalizedArchive.toSet()

        if (requireExactSetMatch) {
            if (installedSet.size != archiveSet.size) return false
            return installedSet.all { installed ->
                archiveSet.any { archive -> verifyChecksum(installed, archive) }
            }
        }
        return installedSet.any { installed ->
            archiveSet.any { archive -> verifyChecksum(installed, archive) }
        }
    }

    private fun ByteArray.toLowerHex(): String {
        val hexChars = "0123456789abcdef"
        val out = CharArray(size * 2)
        for (i in indices) {
            val value = this[i].toInt() and 0xFF
            out[i * 2] = hexChars[value ushr 4]
            out[i * 2 + 1] = hexChars[value and 0x0F]
        }
        return String(out)
    }
}
