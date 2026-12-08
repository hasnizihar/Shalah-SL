package com.example.core.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.example.domain.model.ApkVerificationResult
import java.io.File

data class ApkSigningInfoMetadata(
    val sha256Digests: Set<String>,
    val hasMultipleSigners: Boolean,
)

/**
 * Verifies a downloaded APK before handing it to Android's package installer:
 * 1. SHA-256 checksum matches the remote manifest's `apkSha256` (constant-time).
 * 2. Archive parses cleanly and matches the installed `packageName`.
 * 3. Archive `longVersionCode` matches the expected manifest versionCode and never downgrades.
 * 4. Archive signing certificates match the installed app:
 *    - Exact signer-set equality when either APK has multiple signers.
 *    - Certificate history overlap for single-signer APKs (preserves Android v3 key rotation).
 */
class ApkSignatureVerifier(
    private val context: Context,
) {
    fun verify(
        apkFile: File,
        expectedSha256: String,
        expectedVersionCode: Int,
        expectedPackageName: String = context.packageName,
    ): ApkVerificationResult {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) {
            return ApkVerificationResult.CorruptApk("Downloaded update file is missing or empty.")
        }
        if (apkFile.length() > UpdatePolicyEvaluator.MAX_APK_SIZE_BYTES) {
            return ApkVerificationResult.CorruptApk("Downloaded update file exceeds the maximum allowed size.")
        }

        if (!UpdatePolicyEvaluator.isValidSha256Hex(expectedSha256)) {
            return ApkVerificationResult.InvalidChecksum
        }

        val actualSha256 = runCatching { UpdatePolicyEvaluator.computeSha256Hex(apkFile) }
            .getOrElse {
                return ApkVerificationResult.CorruptApk("Unable to compute APK checksum.")
            }
        if (!UpdatePolicyEvaluator.verifyChecksum(actualSha256, expectedSha256)) {
            return ApkVerificationResult.InvalidChecksum
        }

        val pm = context.packageManager
        val archiveInfo = readArchivePackageInfo(pm, apkFile.absolutePath)
            ?: return ApkVerificationResult.CorruptApk("Downloaded file is not a valid Android package.")

        val installedInfo = readInstalledPackageInfo(pm, expectedPackageName)
            ?: return ApkVerificationResult.CorruptApk("Could not inspect installed app signature.")

        val installedSigning = extractSigningMetadata(installedInfo)
        val archiveSigning = extractSigningMetadata(archiveInfo)
        val archiveVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
        val installedVersionCode = PackageInfoCompat.getLongVersionCode(installedInfo)

        return UpdatePolicyEvaluator.verifyArchiveMetadata(
            archivePackageName = archiveInfo.packageName,
            expectedPackageName = expectedPackageName,
            archiveVersionCode = archiveVersionCode,
            expectedVersionCode = expectedVersionCode,
            installedDigests = installedSigning.sha256Digests,
            archiveDigests = archiveSigning.sha256Digests,
            requireExactSignerSet = installedSigning.hasMultipleSigners || archiveSigning.hasMultipleSigners,
            installedVersionCode = installedVersionCode,
        )
    }

    private fun readArchivePackageInfo(pm: PackageManager, archivePath: String): PackageInfo? {
        return runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    pm.getPackageArchiveInfo(
                        archivePath,
                        PackageManager.PackageInfoFlags.of(
                            PackageManager.GET_SIGNING_CERTIFICATES.toLong(),
                        ),
                    )
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(archivePath, PackageManager.GET_SIGNING_CERTIFICATES)
                }
                else -> {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(archivePath, PackageManager.GET_SIGNATURES)
                }
            }
        }.getOrNull()
    }

    private fun readInstalledPackageInfo(pm: PackageManager, packageName: String): PackageInfo? {
        return runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    pm.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(
                            PackageManager.GET_SIGNING_CERTIFICATES.toLong(),
                        ),
                    )
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                }
                else -> {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                }
            }
        }.getOrNull()
    }

    private fun extractSigningMetadata(info: PackageInfo): ApkSigningInfoMetadata {
        val (signatures: Array<out Signature>, hasMultipleSigners: Boolean) =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = info.signingInfo
                    ?: return ApkSigningInfoMetadata(emptySet(), hasMultipleSigners = false)
                if (signingInfo.hasMultipleSigners()) {
                    val signers = signingInfo.apkContentsSigners
                        ?: return ApkSigningInfoMetadata(emptySet(), hasMultipleSigners = true)
                    signers to true
                } else {
                    val history = signingInfo.signingCertificateHistory
                        ?: return ApkSigningInfoMetadata(emptySet(), hasMultipleSigners = false)
                    history to false
                }
            } else {
                @Suppress("DEPRECATION")
                val legacy = info.signatures
                    ?: return ApkSigningInfoMetadata(emptySet(), hasMultipleSigners = false)
                legacy to (legacy.size > 1)
            }

        val digests = signatures
            .map { signature -> UpdatePolicyEvaluator.computeSha256Hex(signature.toByteArray()) }
            .toSet()
        return ApkSigningInfoMetadata(
            sha256Digests = digests,
            hasMultipleSigners = hasMultipleSigners,
        )
    }
}
