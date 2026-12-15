package com.example.core.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.domain.model.ApkVerificationResult
import com.example.domain.model.RemoteVersionManifest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

sealed class ApkDownloadOutcome {
    data class Verified(val apkFile: File) : ApkDownloadOutcome()
    data class Failed(val userMessage: String) : ApkDownloadOutcome()
}

/**
 * Coordinates fetching the remote `version.json` manifest, streaming the release APK with
 * HTTPS-only allowlisted redirects, free-storage and 150 MB size checks, canonical cache path
 * confinement, dual SHA-256 + signing-certificate verification, and FileProvider installer handoff.
 */
class AppUpdateManager(
    private val context: Context,
    private val verifier: ApkSignatureVerifier = ApkSignatureVerifier(context),
    private val manifestUrl: String = UpdatePolicyEvaluator.DEFAULT_MANIFEST_URL,
    private val maxApkSizeBytes: Long = UpdatePolicyEvaluator.MAX_APK_SIZE_BYTES,
) {
    private val manifestClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private fun updatesDirectory(): File =
        File(context.cacheDir, UPDATES_SUBDIR).apply { if (!exists()) mkdirs() }

    suspend fun fetchManifest(): Result<RemoteVersionManifest> = withContext(Dispatchers.IO) {
        try {
            if (!UpdatePolicyEvaluator.isValidManifestRedirectUrl(manifestUrl)) {
                return@withContext Result.failure(
                    IllegalStateException("Update manifest URL is not approved."),
                )
            }
            val request = Request.Builder()
                .url(manifestUrl)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "SalahSL-Android/${BuildConfig.VERSION_NAME}")
                .build()

            UpdateHttpExecutor.executeWithValidatedRedirects(
                client = manifestClient,
                initialRequest = request,
                isAllowedRedirect = UpdatePolicyEvaluator::isValidManifestRedirectUrl,
            ).use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Update server returned HTTP ${response.code}."),
                    )
                }
                val body = response.body
                    ?: return@withContext Result.failure(IOException("Empty update manifest response."))
                val rawJson = UpdateHttpExecutor.readBoundedUtf8Body(body)
                // Baseline same-version manifest may carry an empty checksum while newer versions
                // are strictly rejected in UpdateCheckCoordinator and downloadAndVerifyApk.
                VersionManifestParser.parse(
                    rawJson = rawJson,
                    requireChecksum = false,
                    restrictToApprovedRepoUrl = true,
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (se: UpdateSecurityException) {
            Result.failure(IOException(se.message ?: "Insecure update server response blocked."))
        } catch (_: IOException) {
            Result.failure(IOException("Unable to reach update server. Check your internet connection."))
        } catch (_: Exception) {
            Result.failure(IOException("Could not read update information right now."))
        }
    }

    suspend fun verifyCachedApk(
        apkFile: File,
        manifest: RemoteVersionManifest,
    ): ApkDownloadOutcome = withContext(Dispatchers.IO) {
        val dir = updatesDirectory()
        if (!UpdatePolicyEvaluator.isSafeFileInsideDirectory(dir, apkFile)) {
            return@withContext ApkDownloadOutcome.Failed("Update file path is outside the safe cache folder.")
        }
        val verification = verifier.verify(
            apkFile = apkFile,
            expectedSha256 = manifest.apkSha256,
            expectedVersionCode = manifest.latestVersionCode,
        )
        mapVerificationOutcome(apkFile, verification)
    }

    suspend fun downloadAndVerifyApk(
        manifest: RemoteVersionManifest,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        onVerifying: () -> Unit,
    ): ApkDownloadOutcome = withContext(Dispatchers.IO) {
        if (!UpdatePolicyEvaluator.isValidApprovedReleaseApkUrl(manifest.apkUrl)) {
            return@withContext ApkDownloadOutcome.Failed(
                "Update link is not an approved SalahSL release URL. Download blocked.",
            )
        }
        if (!UpdatePolicyEvaluator.isValidSha256Hex(manifest.apkSha256)) {
            return@withContext ApkDownloadOutcome.Failed(
                "This release is missing a valid SHA-256 checksum. Download blocked.",
            )
        }

        val dir = updatesDirectory()
        val safeVersion = UpdatePolicyEvaluator.sanitizeVersionForFilename(manifest.latestVersionName)
        val finalFile = File(dir, "salahsl-v$safeVersion.apk")
        val tempFile = File(dir, "salahsl-v$safeVersion.apk.tmp")

        if (!UpdatePolicyEvaluator.isSafeFileInsideDirectory(dir, finalFile) ||
            !UpdatePolicyEvaluator.isSafeFileInsideDirectory(dir, tempFile)
        ) {
            return@withContext ApkDownloadOutcome.Failed(
                "Update filename failed safety checks. Download blocked.",
            )
        }

        // Reuse an already-downloaded file only if it passes full cryptographic verification right now.
        if (finalFile.exists() && finalFile.length() > 0L) {
            onVerifying()
            val cachedResult = verifier.verify(
                apkFile = finalFile,
                expectedSha256 = manifest.apkSha256,
                expectedVersionCode = manifest.latestVersionCode,
            )
            if (cachedResult is ApkVerificationResult.Valid) {
                return@withContext ApkDownloadOutcome.Verified(finalFile)
            }
            finalFile.delete()
        }

        cleanupOldApks()
        tempFile.delete()

        val request = Request.Builder()
            .url(manifest.apkUrl)
            .header("User-Agent", "SalahSL-Android/${BuildConfig.VERSION_NAME}")
            .build()

        val activeCall = AtomicReference<Call?>(null)
        val coroutineContext = currentCoroutineContext()
        try {
            UpdateHttpExecutor.executeWithValidatedRedirects(
                client = downloadClient,
                initialRequest = request,
                isAllowedRedirect = UpdatePolicyEvaluator::isValidApprovedAssetRedirectUrl,
                onCallCreated = { activeCall.set(it) },
            ).use { response ->
                if (!response.isSuccessful) {
                    return@withContext ApkDownloadOutcome.Failed(
                        "Download failed (HTTP ${response.code}). Please try again later.",
                    )
                }
                val body = response.body
                    ?: return@withContext ApkDownloadOutcome.Failed("Empty download response.")

                val contentLength = body.contentLength()
                if (!UpdatePolicyEvaluator.isValidContentLength(contentLength, maxApkSizeBytes)) {
                    val message = if (contentLength > maxApkSizeBytes) {
                        val limitMb = (maxApkSizeBytes / (1024L * 1024L)).coerceAtLeast(1L)
                        "Update APK exceeds the ${limitMb} MB safety limit. Download blocked."
                    } else {
                        "Update server returned an unexpected file size."
                    }
                    return@withContext ApkDownloadOutcome.Failed(message)
                }

                val requiredBytes = if (contentLength > 0L) {
                    contentLength + STORAGE_HEADROOM_BYTES
                } else {
                    DEFAULT_MIN_FREE_BYTES
                }
                val availableBytes = runCatching { StatFs(dir.absolutePath).availableBytes }
                    .getOrDefault(Long.MAX_VALUE)
                if (availableBytes < requiredBytes) {
                    val neededMb = (requiredBytes / (1024L * 1024L)).coerceAtLeast(1L)
                    return@withContext ApkDownloadOutcome.Failed(
                        "Not enough storage space. Free at least ${neededMb} MB and try again.",
                    )
                }

                UpdateHttpExecutor.streamResponseToFile(
                    body = body,
                    tempFile = tempFile,
                    maxApkBytes = maxApkSizeBytes,
                    checkActive = { coroutineContext.ensureActive() },
                    onProgress = onProgress,
                )
            }

            coroutineContext.ensureActive()
            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            onVerifying()
            val verification = verifier.verify(
                apkFile = finalFile,
                expectedSha256 = manifest.apkSha256,
                expectedVersionCode = manifest.latestVersionCode,
            )
            mapVerificationOutcome(finalFile, verification)
        } catch (ce: CancellationException) {
            activeCall.get()?.cancel()
            tempFile.delete()
            throw ce
        } catch (se: UpdateSecurityException) {
            tempFile.delete()
            ApkDownloadOutcome.Failed(se.message ?: "Download blocked by security policy.")
        } catch (le: ApkSizeLimitException) {
            tempFile.delete()
            ApkDownloadOutcome.Failed(le.message ?: "Update file exceeds the maximum allowed size.")
        } catch (ie: InterruptedDownloadException) {
            tempFile.delete()
            ApkDownloadOutcome.Failed(ie.message ?: "Download was interrupted. Please try again.")
        } catch (_: IOException) {
            tempFile.delete()
            ApkDownloadOutcome.Failed("Download interrupted. Check your connection and try again.")
        } catch (_: Exception) {
            tempFile.delete()
            ApkDownloadOutcome.Failed("Update download failed. Please try again.")
        }
    }

    private fun mapVerificationOutcome(
        apkFile: File,
        verification: ApkVerificationResult,
    ): ApkDownloadOutcome {
        return when (verification) {
            ApkVerificationResult.Valid -> ApkDownloadOutcome.Verified(apkFile)
            ApkVerificationResult.InvalidChecksum -> {
                apkFile.delete()
                ApkDownloadOutcome.Failed(
                    "Checksum mismatch: downloaded APK was corrupted or altered and has been deleted.",
                )
            }
            ApkVerificationResult.PackageMismatch -> {
                apkFile.delete()
                ApkDownloadOutcome.Failed(
                    "Package ID mismatch: downloaded APK is not SalahSL and has been deleted.",
                )
            }
            ApkVerificationResult.VersionDowngrade -> {
                apkFile.delete()
                ApkDownloadOutcome.Failed(
                    "Downloaded APK version is older than expected and has been deleted.",
                )
            }
            ApkVerificationResult.VersionMismatch -> {
                apkFile.delete()
                ApkDownloadOutcome.Failed(
                    "Downloaded APK version does not match the release manifest and has been deleted.",
                )
            }
            ApkVerificationResult.SignatureMismatch -> {
                apkFile.delete()
                ApkDownloadOutcome.Failed(
                    "Signing certificate mismatch: downloaded APK is not signed by the installed SalahSL key.",
                )
            }
            is ApkVerificationResult.CorruptApk -> {
                apkFile.delete()
                ApkDownloadOutcome.Failed(verification.reason)
            }
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    /**
     * Installs a verified update APK using Android's official [PackageInstaller] Session API.
     *
     * Streaming the APK into a system [PackageInstaller.Session] invokes Android's genuine system
     * package installer directly, completely preventing third-party apps (such as SHAREit or file
     * browsers registered for generic `ACTION_VIEW` intents) from hijacking the APK file.
     */
    suspend fun installApkViaPackageInstaller(apkFile: File): Result<Unit> = withContext(Dispatchers.IO) {
        val dir = updatesDirectory()
        if (!UpdatePolicyEvaluator.isSafeFileInsideDirectory(dir, apkFile)) {
            return@withContext Result.failure(
                SecurityException("Refusing to install APK outside the app updates cache directory."),
            )
        }
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return@withContext Result.failure(
                IOException("Verified APK file is missing or empty. Please retry download."),
            )
        }

        val packageInstaller = context.packageManager.packageInstaller
        // Abandon any stale uncommitted sessions created by previous interrupted attempts.
        runCatching {
            packageInstaller.mySessions.forEach { info ->
                runCatching { packageInstaller.abandonSession(info.sessionId) }
            }
        }

        var sessionId = -1
        var session: PackageInstaller.Session? = null
        try {
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL,
            ).apply {
                setAppPackageName(context.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
                }
            }
            sessionId = packageInstaller.createSession(params)
            session = packageInstaller.openSession(sessionId)

            apkFile.inputStream().use { input ->
                session.openWrite("salahsl_update.apk", 0L, apkFile.length()).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read > 0) output.write(buffer, 0, read)
                    }
                    session.fsync(output)
                }
            }

            val callbackIntent = Intent(context, AppUpdateInstallReceiver::class.java).apply {
                action = AppUpdateInstallReceiver.ACTION_INSTALL_STATUS
                setPackage(context.packageName)
            }
            val mutabilityFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
            val statusPendingIntent = PendingIntent.getBroadcast(
                context,
                INSTALL_SESSION_REQUEST_CODE,
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or mutabilityFlag,
            )

            session.commit(statusPendingIntent.intentSender)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            if (sessionId >= 0) runCatching { packageInstaller.abandonSession(sessionId) }
            throw ce
        } catch (e: Exception) {
            if (sessionId >= 0) runCatching { packageInstaller.abandonSession(sessionId) }
            Result.failure(e)
        } finally {
            runCatching { session?.close() }
        }
    }

    @Suppress("DEPRECATION")
    fun buildInstallIntent(apkFile: File): Intent {
        val dir = updatesDirectory()
        require(UpdatePolicyEvaluator.isSafeFileInsideDirectory(dir, apkFile)) {
            "Refusing to expose APK outside the app updates cache directory."
        }
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            putExtra(Intent.EXTRA_RETURN_RESULT, false)
        }
        val systemPackage = resolveSystemInstallerPackage(installIntent)
        if (systemPackage != null) {
            installIntent.setPackage(systemPackage)
            return installIntent
        }

        // Last-resort ACTION_VIEW fallback, still pinned to a system installer if available
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        resolveSystemInstallerPackage(viewIntent)?.let { viewIntent.setPackage(it) }
        return viewIntent
    }

    private fun resolveSystemInstallerPackage(intent: Intent): String? {
        return runCatching {
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryIntentActivities(
                    intent,
                    PackageManager.MATCH_DEFAULT_ONLY,
                )
            }
            val systemCandidates = resolved
                .mapNotNull { info ->
                    val appInfo = info.activityInfo?.applicationInfo ?: return@mapNotNull null
                    val pkg = info.activityInfo.packageName ?: return@mapNotNull null
                    val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                        (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                    if (isSystem) pkg else null
                }
            selectPreferredSystemInstallerPackage(systemCandidates)
        }.getOrNull()
    }

    fun buildUnknownSourcesIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun cleanupOldApks(keepFileName: String? = null) {
        runCatching {
            val dir = File(context.cacheDir, UPDATES_SUBDIR)
            if (!dir.exists() || !dir.isDirectory) return
            dir.listFiles()?.forEach { file ->
                if (keepFileName == null || file.name != keepFileName) {
                    file.delete()
                }
            }
        }
    }

    companion object {
        private const val UPDATES_SUBDIR = "updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val INSTALL_SESSION_REQUEST_CODE = 909_401
        private const val STORAGE_HEADROOM_BYTES = 25L * 1024L * 1024L
        private const val DEFAULT_MIN_FREE_BYTES = 40L * 1024L * 1024L

        private val KNOWN_SYSTEM_INSTALLER_PACKAGES = listOf(
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.miui.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.oplus.appdetail",
            "com.coloros.appdetail",
            "com.vivo.appinstaller",
        )

        fun selectPreferredSystemInstallerPackage(systemPackages: List<String>): String? {
            if (systemPackages.isEmpty()) return null
            for (preferred in KNOWN_SYSTEM_INSTALLER_PACKAGES) {
                systemPackages.firstOrNull { it.equals(preferred, ignoreCase = true) }?.let { return it }
            }
            return systemPackages.firstOrNull { it.contains("packageinstaller", ignoreCase = true) }
                ?: systemPackages.firstOrNull()
        }
    }
}
