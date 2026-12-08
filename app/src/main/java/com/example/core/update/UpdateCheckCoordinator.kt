package com.example.core.update

import com.example.domain.model.AppUpdateStatus
import com.example.domain.model.AppUpdateUiState
import com.example.domain.model.RemoteVersionManifest
import com.example.domain.model.UpdatePrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure JVM single-flight coordinator for update manifest checks.
 * Ensures:
 * - Automatic and manual update checks never run concurrently.
 * - Newer manifests missing a valid 64-char SHA-256 checksum or failing policy checks are rejected
 *   BEFORE recording `lastCheckedAtMs`, showing the update sheet, or posting a system notification.
 * - Invalid mandatory manifests never trap the user behind a non-dismissible sheet.
 * - Network/server errors leave previously validated state intact and never advance throttle time.
 */
class UpdateCheckCoordinator(
    private val installedVersionName: String,
    private val installedVersionCode: Int,
    private val nowMsProvider: () -> Long,
    private val readPrefs: suspend () -> UpdatePrefs,
    private val recordSuccessfulCheck: suspend (checkedAtMs: Long, versionName: String, versionCode: Int) -> Unit,
    private val recordNotifiedVersion: suspend (versionCode: Int) -> Unit,
    private val fetchManifest: suspend () -> Result<RemoteVersionManifest>,
    private val postNotification: (installedVersionName: String, manifest: RemoteVersionManifest, mandatory: Boolean) -> Boolean,
    private val dismissNotification: () -> Unit,
) {
    private val checkInFlight = AtomicBoolean(false)

    val isCheckInFlight: Boolean
        get() = checkInFlight.get()

    suspend fun runCheck(
        manual: Boolean,
        uiState: MutableStateFlow<AppUpdateUiState>,
    ): Boolean {
        val currentStatus = uiState.value.status
        if (currentStatus is AppUpdateStatus.Checking ||
            currentStatus is AppUpdateStatus.Downloading ||
            currentStatus is AppUpdateStatus.Verifying
        ) {
            return false
        }

        if (!checkInFlight.compareAndSet(false, true)) {
            return false
        }

        try {
            val nowMs = nowMsProvider()
            val updatePrefs = readPrefs()
            if (!manual && !UpdatePolicyEvaluator.shouldRunAutoCheck(updatePrefs.lastCheckedAtMs, nowMs)) {
                return false
            }

            if (manual) {
                uiState.update { it.copy(status = AppUpdateStatus.Checking) }
            }

            val result = fetchManifest()
            result.fold(
                onSuccess = { manifest ->
                    val available = UpdatePolicyEvaluator.isUpdateAvailable(installedVersionCode, manifest)
                    if (!available) {
                        recordSuccessfulCheck(nowMs, manifest.latestVersionName, manifest.latestVersionCode)
                        dismissNotification()
                        uiState.update {
                            it.copy(
                                status = AppUpdateStatus.UpToDate,
                                lastCheckedAtMs = nowMs,
                                latestKnownVersionName = manifest.latestVersionName,
                                showUpdateSheet = false,
                            )
                        }
                        return true
                    }

                    val validationError = UpdatePolicyEvaluator.validateInstallableUpdateManifest(
                        manifest = manifest,
                        installedVersionCode = installedVersionCode,
                        requireApprovedApkUrl = true,
                    )
                    if (validationError != null) {
                        // Do NOT update lastCheckedAtMs, do NOT show sheet, do NOT notify.
                        dismissNotification()
                        if (manual) {
                            uiState.update {
                                it.copy(
                                    status = AppUpdateStatus.Error(
                                        message = validationError,
                                        manifest = null,
                                    ),
                                    showUpdateSheet = false,
                                )
                            }
                        }
                        return false
                    }

                    recordSuccessfulCheck(nowMs, manifest.latestVersionName, manifest.latestVersionCode)

                    val mandatory = UpdatePolicyEvaluator.isMandatoryUpdate(installedVersionCode, manifest)
                    val shouldShowSheet = UpdatePolicyEvaluator.shouldShowUpdatePrompt(
                        installedVersionCode = installedVersionCode,
                        manifest = manifest,
                        prefs = updatePrefs,
                        manual = manual,
                    )

                    uiState.update {
                        it.copy(
                            status = AppUpdateStatus.Available(manifest = manifest, mandatory = mandatory),
                            lastCheckedAtMs = nowMs,
                            latestKnownVersionName = manifest.latestVersionName,
                            showUpdateSheet = shouldShowSheet || it.showUpdateSheet,
                        )
                    }

                    if (!manual && UpdatePolicyEvaluator.shouldPostSystemNotification(
                            installedVersionCode = installedVersionCode,
                            manifest = manifest,
                            prefs = updatePrefs,
                        )
                    ) {
                        val posted = postNotification(installedVersionName, manifest, mandatory)
                        if (posted) {
                            recordNotifiedVersion(manifest.latestVersionCode)
                        }
                    }
                    return true
                },
                onFailure = { error ->
                    if (manual) {
                        val existingManifest = uiState.value.activeManifest
                        uiState.update {
                            it.copy(
                                status = AppUpdateStatus.Error(
                                    message = error.message ?: "Unable to check for updates right now.",
                                    manifest = existingManifest,
                                ),
                            )
                        }
                    }
                    return false
                },
            )
        } finally {
            checkInFlight.set(false)
        }
    }
}
