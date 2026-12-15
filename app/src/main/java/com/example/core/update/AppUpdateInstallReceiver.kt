package com.example.core.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed class AppUpdateInstallEvent {
    data object Succeeded : AppUpdateInstallEvent()
    data object Cancelled : AppUpdateInstallEvent()
    data class Failed(val message: String) : AppUpdateInstallEvent()
}

object AppUpdateInstallEventBus {
    private val _events = MutableSharedFlow<AppUpdateInstallEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<AppUpdateInstallEvent> = _events.asSharedFlow()

    fun emit(event: AppUpdateInstallEvent) {
        _events.tryEmit(event)
    }
}

/**
 * Receives status callbacks from Android's [PackageInstaller] session commit flow.
 *
 * When [PackageInstaller.STATUS_PENDING_USER_ACTION] is received, launches Android's genuine
 * system package-installer confirmation intent directly so third-party apps (such as SHAREit
 * or file browsers claiming generic ACTION_VIEW intents) can never hijack the APK install.
 */
class AppUpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return

        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE,
        )
        val rawMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_INTENT,
                    Intent::class.java,
                )
                if (confirmIntent == null) {
                    AppUpdateInstallEventBus.emit(
                        AppUpdateInstallEvent.Failed(
                            "Android did not provide a system installer confirmation dialog.",
                        ),
                    )
                    return
                }
                confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val launched = runCatching { context.startActivity(confirmIntent) }.isSuccess
                if (!launched) {
                    AppUpdateInstallEventBus.emit(
                        AppUpdateInstallEvent.Failed(
                            "Could not open Android's system package installer dialog.",
                        ),
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                AppUpdateInstallEventBus.emit(AppUpdateInstallEvent.Succeeded)
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AppUpdateInstallEventBus.emit(AppUpdateInstallEvent.Cancelled)
            }

            else -> {
                AppUpdateInstallEventBus.emit(
                    AppUpdateInstallEvent.Failed(
                        mapFailureStatusMessage(status, rawMessage),
                    ),
                )
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.example.action.APP_UPDATE_INSTALL_STATUS"

        fun mapFailureStatusMessage(status: Int, rawMessage: String?): String = when (status) {
            PackageInstaller.STATUS_FAILURE_STORAGE ->
                "Not enough storage space to install the update. Free some space and try again."
            PackageInstaller.STATUS_FAILURE_CONFLICT ->
                "Update conflicts with the installed app signature. Install the release APK manually."
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                "This update package is not compatible with your Android device."
            PackageInstaller.STATUS_FAILURE_INVALID ->
                "The downloaded update package was rejected as invalid. Please retry download."
            PackageInstaller.STATUS_FAILURE_BLOCKED ->
                "Installation was blocked by device security settings. Allow app installs for SalahSL and retry."
            else -> rawMessage?.takeIf { it.isNotBlank() }
                ?.let { "Installation failed: $it" }
                ?: "Installation could not be completed. Please try again."
        }
    }
}
