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
import com.example.domain.model.PrayerSlot
import com.example.feature.widget.SalahSlWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val prayerKey = intent.getStringExtra(PrayerNotificationScheduler.EXTRA_PRAYER_KEY)
        val slot = prayerKey?.let { PrayerSlot.fromKey(it) }
        val shouldNotify = slot == null || slot.isObligatory

        val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        if (shouldNotify && hasPermission) {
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

            val athanSoundUri = PrayerNotificationScheduler.resolveAthanSoundUri(context)
            val channelId = PrayerNotificationScheduler.channelForSound(soundStyle)
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification_salahsl)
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

            when (soundStyle) {
                NotificationSoundStyle.ATHAN -> builder.setSound(athanSoundUri)
                NotificationSoundStyle.SILENT -> builder.setSilent(true)
                NotificationSoundStyle.DEFAULT -> Unit
            }
            val notification = builder.build()

            runCatching {
                NotificationManagerCompat.from(context).notify(notificationId, notification)
            }
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                SalahSlWidgetUpdater.updateAllSuspend(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
