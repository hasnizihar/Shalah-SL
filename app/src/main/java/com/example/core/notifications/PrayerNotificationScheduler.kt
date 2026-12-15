package com.example.core.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.time.ColomboTimeEngine
import com.example.data.local.UserPreferencesStore
import com.example.data.repository.PrayerRepository
import com.example.domain.model.NotificationSoundStyle
import com.example.domain.model.PrayerSlot

class PrayerNotificationScheduler(
    private val context: Context,
    private val repository: PrayerRepository,
    private val prefsStore: UserPreferencesStore,
    private val timeEngine: ColomboTimeEngine = ColomboTimeEngine(),
    private val planner: PrayerNotificationPlanner = PrayerNotificationPlanner(timeEngine),
) {
    private val alarmManager: AlarmManager
        get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun ensureChannelsCreated() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val athanSoundUri = resolveAthanSoundUri(context)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // Remove obsolete Short Chime channel from earlier versions so Settings stays clean.
        runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_PRAYER_CHIME) }

        val defaultChannel = NotificationChannel(
            CHANNEL_PRAYER_ADHAN,
            "Prayer Time Alerts",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts at official ACJU Sri Lanka prayer times"
            setSound(defaultSoundUri, audioAttrs)
            enableVibration(true)
        }

        val silentChannel = NotificationChannel(
            CHANNEL_PRAYER_SILENT,
            "Silent Prayer Reminders",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Quiet visual prayer notifications without sound"
            setSound(null, null)
            enableVibration(false)
        }

        val athanChannel = NotificationChannel(
            CHANNEL_PRAYER_ATHAN,
            "Prayer Athan Alerts",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Bundled Athan call to prayer alerts"
            setSound(athanSoundUri, audioAttrs)
            enableVibration(true)
        }

        nm.createNotificationChannels(listOf(defaultChannel, athanChannel, silentChannel))
    }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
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

    /**
     * Idempotently cancels all previously tracked SalahSL alarms and reschedules the rolling 10-day queue
     * from Room cached timetables.
     */
    suspend fun rescheduleRollingNotifications(): Int {
        ensureChannelsCreated()
        cancelAllTrackedAlarms()
        scheduleNextMidnightRollover()

        val prefs = prefsStore.getUserPrefsOnce()
        if (!prefs.notificationPrefs.masterEnabled) return 0

        val now = timeEngine.getSriLankaNow()
        val schedules = repository.getRollingSchedules(
            slug = prefs.slug,
            startDate = now.toLocalDate(),
            daysCount = PrayerNotificationPlanner.DEFAULT_WINDOW_DAYS,
        )

        val planned = planner.planRollingAlarms(
            slug = prefs.slug,
            locationName = prefs.locationName,
            schedules = schedules,
            prefs = prefs.notificationPrefs,
            timeFormat = prefs.timeFormat,
            now = now,
        )

        val canExact = canScheduleExactAlarms()
        val scheduledCodes = mutableSetOf<Int>()

        for (alarm in planned) {
            val pi = buildAlarmPendingIntent(alarm)
            try {
                if (canExact) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        alarm.triggerAtEpochMillis,
                        pi,
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        alarm.triggerAtEpochMillis,
                        pi,
                    )
                }
                scheduledCodes.add(alarm.requestCode)
            } catch (_: SecurityException) {
                // Graceful fallback if exact alarm permission was revoked mid-call
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    alarm.triggerAtEpochMillis,
                    pi,
                )
                scheduledCodes.add(alarm.requestCode)
            }
        }

        prefsStore.setScheduledAlarmCodes(scheduledCodes)
        return scheduledCodes.size
    }

    suspend fun cancelAllTrackedAlarms() {
        val existingCodes = prefsStore.getScheduledAlarmCodes()
        for (code in existingCodes) {
            val intent = Intent(context, PrayerAlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
        prefsStore.setScheduledAlarmCodes(emptySet())
    }

    /**
     * Schedules a single lightweight daily wakeup shortly after 00:00:10 Asia/Colombo so that
     * both the rolling 10-day notification queue and the Home Screen Widget stay fresh even if
     * the user hasn't opened the app for several days.
     */
    fun scheduleNextMidnightRollover() {
        val nowSlt = timeEngine.getSriLankaNow()
        val nextMidnightSlt = nowSlt.toLocalDate()
            .plusDays(1)
            .atTime(0, 0, 10)
            .atZone(timeEngine.sriLankaZone)
            .toInstant()
            .toEpochMilli()

        val intent = Intent(context, PrayerRescheduleReceiver::class.java).apply {
            action = PrayerRescheduleReceiver.ACTION_DAILY_ROLLOVER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            MIDNIGHT_ROLLOVER_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextMidnightSlt,
                pi,
            )
        }
    }

    fun sendTestNotification(
        locationName: String,
        soundStyle: NotificationSoundStyle,
        preAlertMinutes: Int,
    ): Boolean {
        ensureChannelsCreated()
        if (!hasNotificationPermission()) return false

        val athanSoundUri = resolveAthanSoundUri(context)
        val channelId = channelForSound(soundStyle)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            TEST_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val leadLabel = if (preAlertMinutes > 0) "$preAlertMinutes min pre-alert" else "At prayer time"
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_salahsl)
            .setContentTitle("SalahSL Test Alert · $locationName")
            .setContentText("Prayer alerts active ($leadLabel · ${soundStyle.label}).")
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

        return try {
            NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun buildAlarmPendingIntent(alarm: ScheduledPrayerAlarm): PendingIntent {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_PRAYER_KEY, alarm.slot.key)
            putExtra(EXTRA_PRAYER_LABEL, alarm.slot.label)
            putExtra(EXTRA_PRAYER_TIME, alarm.formattedPrayerTime)
            putExtra(EXTRA_LOCATION_NAME, alarm.locationName)
            putExtra(EXTRA_PRE_ALERT_MIN, alarm.preAlertMinutes)
            putExtra(EXTRA_SOUND_STYLE, alarm.soundStyle.wireValue)
            putExtra(EXTRA_NOTIFICATION_ID, alarm.requestCode)
        }
        return PendingIntent.getBroadcast(
            context,
            alarm.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_PRAYER_ADHAN = "salahsl_prayer_adhan"
        const val CHANNEL_PRAYER_ATHAN = "salahsl_prayer_athan_v1"
        const val LEGACY_CHANNEL_PRAYER_CHIME = "salahsl_prayer_chime"
        const val CHANNEL_PRAYER_SILENT = "salahsl_prayer_silent"
        const val ATHAN_RAW_RES_NAME = "athan_sound"

        const val EXTRA_PRAYER_KEY = "extra_prayer_key"
        const val EXTRA_PRAYER_LABEL = "extra_prayer_label"
        const val EXTRA_PRAYER_TIME = "extra_prayer_time"
        const val EXTRA_LOCATION_NAME = "extra_location_name"
        const val EXTRA_PRE_ALERT_MIN = "extra_pre_alert_min"
        const val EXTRA_SOUND_STYLE = "extra_sound_style"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val TEST_NOTIFICATION_ID = 909_001
        const val MIDNIGHT_ROLLOVER_REQUEST_CODE = 909_002

        fun resolveAthanSoundUri(context: Context): Uri {
            return Uri.parse(
                "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.athan_sound}",
            )
        }

        fun channelForSound(
            style: NotificationSoundStyle,
            hasBundledAthan: Boolean = true,
        ): String = when (style) {
            NotificationSoundStyle.DEFAULT -> CHANNEL_PRAYER_ADHAN
            NotificationSoundStyle.ATHAN -> if (hasBundledAthan) CHANNEL_PRAYER_ATHAN else CHANNEL_PRAYER_ADHAN
            NotificationSoundStyle.SILENT -> CHANNEL_PRAYER_SILENT
        }
    }
}
