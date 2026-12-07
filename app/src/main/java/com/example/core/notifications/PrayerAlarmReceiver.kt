package com.example.core.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.SalahSlApplication
import com.example.domain.model.NotificationSoundStyle

class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val app = context.applicationContext as? SalahSlApplication
        app?.container?.notificationScheduler?.ensureChannelsCreated()

        val label = intent.getStringExtra(PrayerNotificationScheduler.EXTRA_PRAYER_LABEL) ?: "Prayer"
        val time = intent.getStringExtra(PrayerNotificationScheduler.EXTRA_PRAYER_TIME) ?: ""
        val location = intent.getStringExtra(PrayerNotificationScheduler.EXTRA_LOCATION_NAME) ?: "Sri Lanka"
        val preAlert = intent.getIntExtra(PrayerNotificationScheduler.EXTRA_PRE_ALERT_MIN, 0)
        val soundStyle = NotificationSoundStyle.fromWire(
            intent.getStringExtra(PrayerNotificationScheduler.EXTRA_SOUND_STYLE),
        )
        val notificationId = intent.getIntExtra(
            PrayerNotificationScheduler.EXTRA_NOTIFICATION_ID,
            System.currentTimeMillis().toInt(),
        )

        val title = if (preAlert > 0) {
            "$label in $preAlert min · $location"
        } else {
            "$label time · $location"
        }
        val body = if (time.isNotBlank()) {
            "$label starts at $time (ACJU Sri Lanka)"
        } else {
            "Official ACJU Sri Lanka schedule"
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val channelId = PrayerNotificationScheduler.channelForSound(soundStyle)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(
                if (soundStyle == NotificationSoundStyle.SILENT) {
                    NotificationCompat.PRIORITY_LOW
                } else {
                    NotificationCompat.PRIORITY_HIGH
                },
            )
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
        com.example.feature.widget.SalahSlWidgetUpdater.updateAllAsync(context)
    }
}
