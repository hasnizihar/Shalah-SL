package com.example.domain.model

data class RemoteVersionManifest(
    val latestVersionName: String,
    val latestVersionCode: Int,
    val releaseDate: String,
    val releaseNotes: List<String>,
    val apkUrl: String,
    val apkSha256: String,
    val minSupportedVersionCode: Int,
    val mandatory: Boolean,
)

data class UpdatePrefs(
    val lastCheckedAtMs: Long = 0L,
    val dismissedVersionCode: Int = 0,
    val notifiedVersionCode: Int = 0,
    val cachedLatestVersionName: String? = null,
    val cachedLatestVersionCode: Int = 0,
)

sealed class ApkVerificationResult {
    data object Valid : ApkVerificationResult()
    data object InvalidChecksum : ApkVerificationResult()
    data object PackageMismatch : ApkVerificationResult()
    data object VersionDowngrade : ApkVerificationResult()
    data object VersionMismatch : ApkVerificationResult()
    data object SignatureMismatch : ApkVerificationResult()
    data class CorruptApk(val reason: String) : ApkVerificationResult()
}

sealed class AppUpdateStatus {
    data object Idle : AppUpdateStatus()
    data object Checking : AppUpdateStatus()
    data object UpToDate : AppUpdateStatus()
    data class Available(
        val manifest: RemoteVersionManifest,
        val mandatory: Boolean,
    ) : AppUpdateStatus()

    data class Downloading(
        val manifest: RemoteVersionManifest,
        val progress: Float?,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateStatus()

    data class Verifying(
        val manifest: RemoteVersionManifest,
    ) : AppUpdateStatus()

    data class PermissionRequired(
        val manifest: RemoteVersionManifest,
        val apkPath: String,
    ) : AppUpdateStatus()

    data class ReadyToInstall(
        val manifest: RemoteVersionManifest,
        val apkPath: String,
    ) : AppUpdateStatus()

    data class Error(
        val message: String,
        val manifest: RemoteVersionManifest? = null,
    ) : AppUpdateStatus()
}

data class AppUpdateUiState(
    val installedVersionName: String,
    val installedVersionCode: Int,
    val status: AppUpdateStatus = AppUpdateStatus.Idle,
    val lastCheckedAtMs: Long = 0L,
    val latestKnownVersionName: String? = null,
    val showUpdateSheet: Boolean = false,
) {
    val activeManifest: RemoteVersionManifest?
        get() = when (val s = status) {
            is AppUpdateStatus.Available -> s.manifest
            is AppUpdateStatus.Downloading -> s.manifest
            is AppUpdateStatus.Verifying -> s.manifest
            is AppUpdateStatus.PermissionRequired -> s.manifest
            is AppUpdateStatus.ReadyToInstall -> s.manifest
            is AppUpdateStatus.Error -> s.manifest
            AppUpdateStatus.Idle, AppUpdateStatus.Checking, AppUpdateStatus.UpToDate -> null
        }

    val isMandatory: Boolean
        get() = when (val s = status) {
            is AppUpdateStatus.Available -> s.mandatory
            else -> activeManifest?.let {
                it.mandatory || installedVersionCode < it.minSupportedVersionCode
            } ?: false
        }

    val canDismissSheet: Boolean
        get() = status !is AppUpdateStatus.Downloading &&
            status !is AppUpdateStatus.Verifying &&
            (!isMandatory || status is AppUpdateStatus.Error)
}
