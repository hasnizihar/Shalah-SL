package com.example.core.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.model.RemoteVersionManifest

/**
 * Posts dedicated system notifications when a newer release of SalahSL is detected.
 * Uses its own low-noise channel separate from obligatory prayer time alerts.
 */
class AppUpdateNotifier(
    private val context: Context,
) {
    fun ensureChannelCreated() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_APP_UPDATES,
            "App Updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Notifies when a newer version of SalahSL is ready to download"
        }
        nm.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyUpdateAvailable(
        installedVersionName: String,
        manifest: RemoteVersionManifest,
        mandatory: Boolean,
    ): Boolean {
        ensureChannelCreated()
        if (!hasNotificationPermission()) return false

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_UPDATE_SHEET, true)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (mandatory) {
            "Important SalahSL update (v${manifest.latestVersionName})"
        } else {
            "SalahSL update available · v${manifest.latestVersionName}"
        }
        val summary = "Installed v$installedVersionName → v${manifest.latestVersionName} available. Tap to review and update."
        val expanded = buildString {
            append("Installed: v").append(installedVersionName)
                .append("  ·  New: v").append(manifest.latestVersionName)
            if (manifest.releaseNotes.isNotEmpty()) {
                append("\n")
                manifest.releaseNotes.take(3).forEachIndexed { idx, line ->
                    if (idx > 0) append("\n")
                    append("• ").append(line)
                }
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_notification_salahsl)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun dismissNotification() {
        runCatching {
            NotificationManagerCompat.from(context).cancel(UPDATE_NOTIFICATION_ID)
        }
    }

    companion object {
        const val CHANNEL_APP_UPDATES = "salahsl_app_updates"
        const val UPDATE_NOTIFICATION_ID = 909_100
        const val EXTRA_OPEN_UPDATE_SHEET = "extra_open_update_sheet"
    }
}
