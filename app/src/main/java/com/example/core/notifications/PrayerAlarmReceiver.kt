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
import java.time.LocalDate

class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val isLogReminder = intent.getBooleanExtra(PrayerNotificationScheduler.EXTRA_IS_LOG_REMINDER, false)
        val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val app = context.applicationContext as? SalahSlApplication
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (isLogReminder) {
                    handlePostIshaReminder(context, intent, app, hasPermission)
                } else {
                    handleRegularPrayerAlert(context, intent, app, hasPermission)
                }
                SalahSlWidgetUpdater.updateAllSuspend(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handlePostIshaReminder(
        context: Context,
        intent: Intent,
        app: SalahSlApplication?,
        hasPermission: Boolean,
    ) {
        if (app == null || !hasPermission) return
        val container = app.container
        val prefs = container.prefsStore.getUserPrefsOnce()
        val now = container.timeEngine.getSriLankaNow()
        val targetDateStr = intent.getStringExtra(PrayerNotificationScheduler.EXTRA_REMINDER_TARGET_DATE)
            ?: container.timeEngine.dateStr(now.toLocalDate())
        val parsedTargetDate = runCatching { LocalDate.parse(targetDateStr) }.getOrNull() ?: return
        val intentDelay = intent.getIntExtra(PrayerNotificationScheduler.EXTRA_REMINDER_DELAY_MIN, -1)
            .takeIf { it > 0 }
        val intentSlug = intent.getStringExtra(PrayerNotificationScheduler.EXTRA_LOCATION_SLUG)

        val lastNotifiedDate = container.prefsStore.getLastPostIshaNotifiedDate()
        val targetSchedule = container.repository.getDayPerpetualOnce(prefs.slug, parsedTargetDate)
        val logsForDate = container.repository.getPrayerLogsForDateOnce(targetDateStr)

        val planner = PrayerNotificationPlanner(container.timeEngine, container.formatter)
        val evaluation = planner.evaluatePostIshaReminder(
            prefs = prefs.notificationPrefs,
            targetDateStr = targetDateStr,
            intentDelayMinutes = intentDelay,
            intentSlug = intentSlug,
            activeSlug = prefs.slug,
            lastNotifiedDateStr = lastNotifiedDate,
            targetDateSchedule = targetSchedule,
            logsForTargetDate = logsForDate,
            now = now,
        )
        if (!evaluation.shouldNotify) return

        val location = prefs.displayLocationName.ifBlank {
            intent.getStringExtra(PrayerNotificationScheduler.EXTRA_LOCATION_NAME) ?: "Sri Lanka"
        }
        val notificationId = intent.getIntExtra(
            PrayerNotificationScheduler.EXTRA_NOTIFICATION_ID,
            planner.computeReminderRequestCode(
                prefs.slug,
                targetDateStr,
                prefs.notificationPrefs.postIshaReminderDelayMinutes,
            ),
        )

        container.notificationScheduler.ensureChannelsCreated()
        val remaining = evaluation.remainingUnmarkedCount
        val dateLabel = if (targetDateStr == container.timeEngine.dateStr(now.toLocalDate())) {
            context.getString(R.string.notif_today_label)
        } else {
            targetDateStr
        }
        val body = if (evaluation.recordedCount == 0) {
            context.getString(R.string.notif_post_isha_private_none_recorded, location)
        } else {
            context.resources.getQuantityString(
                R.plurals.notif_post_isha_unmarked,
                remaining,
                remaining,
                dateLabel,
                location,
            )
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(PrayerNotificationScheduler.EXTRA_OPEN_TRACKER_TAB, true)
            putExtra(PrayerNotificationScheduler.EXTRA_TRACKER_TARGET_DATE, targetDateStr)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // Neutral lock-screen version with zero personal prayer counts or status leakage.
        val publicVersion = NotificationCompat.Builder(
            context,
            PrayerNotificationScheduler.CHANNEL_TRACKER_REMINDER,
        )
            .setSmallIcon(R.drawable.ic_notification_salahsl)
            .setContentTitle(context.getString(R.string.notif_post_isha_public_title))
            .setContentText(context.getString(R.string.notif_post_isha_public_body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        val notification = NotificationCompat.Builder(
            context,
            PrayerNotificationScheduler.CHANNEL_TRACKER_REMINDER,
        )
            .setSmallIcon(R.drawable.ic_notification_salahsl)
            .setContentTitle(context.getString(R.string.notif_post_isha_private_title))
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()

        container.prefsStore.markPostIshaNotifiedDate(targetDateStr)
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    private suspend fun handleRegularPrayerAlert(
        context: Context,
        intent: Intent,
        app: SalahSlApplication?,
        hasPermission: Boolean,
    ) {
        if (!hasPermission) return
        val prayerKey = intent.getStringExtra(PrayerNotificationScheduler.EXTRA_PRAYER_KEY)
        val slot = prayerKey?.let { PrayerSlot.fromKey(it) }
        if (slot != null && !slot.isObligatory) return

        val preAlert = intent.getIntExtra(PrayerNotificationScheduler.EXTRA_PRE_ALERT_MIN, 0)
        val intentSlug = intent.getStringExtra(PrayerNotificationScheduler.EXTRA_LOCATION_SLUG)
        val currentPrefs = app?.container?.prefsStore?.getUserPrefsOnce()
        if (currentPrefs != null) {
            val notifPrefs = currentPrefs.notificationPrefs
            if (!notifPrefs.masterEnabled) return
            if (slot != null && !notifPrefs.isSlotEnabled(slot)) return
            if (preAlert != notifPrefs.preAlertMinutes) return
            if (intentSlug != null && !intentSlug.equals(currentPrefs.slug, ignoreCase = true)) return
        }

        app?.container?.notificationScheduler?.ensureChannelsCreated()

        val label = intent.getStringExtra(PrayerNotificationScheduler.EXTRA_PRAYER_LABEL) ?: "Salah"
        val time = intent.getStringExtra(PrayerNotificationScheduler.EXTRA_PRAYER_TIME) ?: ""
        val location = currentPrefs?.displayLocationName
            ?: intent.getStringExtra(PrayerNotificationScheduler.EXTRA_LOCATION_NAME)
            ?: "Sri Lanka"
        val soundStyle = currentPrefs?.notificationPrefs?.soundStyle
            ?: NotificationSoundStyle.fromWire(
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
}
