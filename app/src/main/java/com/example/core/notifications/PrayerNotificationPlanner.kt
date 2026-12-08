package com.example.core.notifications

import com.example.core.common.PrayerFormatter
import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.NotificationPrefs
import com.example.domain.model.NotificationSoundStyle
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import java.time.ZonedDateTime

data class ScheduledPrayerAlarm(
    val requestCode: Int,
    val slug: String,
    val locationName: String,
    val date: String,
    val slot: PrayerSlot,
    val formattedPrayerTime: String,
    val preAlertMinutes: Int,
    val triggerAtEpochMillis: Long,
    val soundStyle: NotificationSoundStyle,
)

class PrayerNotificationPlanner(
    private val timeEngine: ColomboTimeEngine = ColomboTimeEngine(),
    private val formatter: PrayerFormatter = PrayerFormatter(timeEngine),
) {
    /**
     * Generates a deterministic, idempotent rolling schedule for up to [windowDays] (default 10).
     * Guarantees:
     * - Past timestamps are strictly skipped.
     * - Deterministic positive requestCode per (slug, date, slot, preAlertMinutes) prevents duplicates.
     * - Capped safely at [MAX_PENDING_ALARMS].
     */
    fun planRollingAlarms(
        slug: String,
        locationName: String,
        schedules: List<DailyPrayerTimes>,
        prefs: NotificationPrefs,
        timeFormat: TimeFormat,
        now: ZonedDateTime = timeEngine.getSriLankaNow(),
        windowDays: Int = DEFAULT_WINDOW_DAYS,
    ): List<ScheduledPrayerAlarm> {
        if (!prefs.masterEnabled || prefs.activeObligatorySlots.isEmpty()) return emptyList()

        val today = now.toLocalDate()
        val endDate = today.plusDays(windowDays.toLong() - 1L)
        val nowInstant = now.toInstant()

        val planned = mutableListOf<ScheduledPrayerAlarm>()
        val sortedDays = schedules
            .filter { it.slug == slug }
            .distinctBy { it.date }
            .sortedBy { it.date }

        for (day in sortedDays) {
            val localDate = day.localDateOrNull() ?: continue
            if (localDate.isBefore(today) || localDate.isAfter(endDate)) continue

            for (slot in PrayerSlot.obligatoryEntries) {
                if (!prefs.isSlotEnabled(slot)) continue
                val rawTime = day.timeFor(slot)
                val triggerInstant = timeEngine.computeTriggerInstant(
                    date = localDate,
                    rawTime = rawTime,
                    preAlertMinutes = prefs.preAlertMinutes,
                ) ?: continue

                if (!triggerInstant.isAfter(nowInstant)) continue

                planned.add(
                    ScheduledPrayerAlarm(
                        requestCode = computeDeterministicRequestCode(slug, day.date, slot, prefs.preAlertMinutes),
                        slug = slug,
                        locationName = locationName,
                        date = day.date,
                        slot = slot,
                        formattedPrayerTime = formatter.formatTime(rawTime, timeFormat),
                        preAlertMinutes = prefs.preAlertMinutes,
                        triggerAtEpochMillis = triggerInstant.toEpochMilli(),
                        soundStyle = prefs.soundStyle,
                    ),
                )
                if (planned.size >= MAX_PENDING_ALARMS) return planned
            }
        }
        return planned
    }

    fun computeDeterministicRequestCode(
        slug: String,
        date: String,
        slot: PrayerSlot,
        preAlertMinutes: Int,
    ): Int {
        val key = "$slug|$date|${slot.key}|$preAlertMinutes"
        return (key.hashCode() and 0x7FFFFFFF).coerceAtLeast(1000)
    }

    companion object {
        const val DEFAULT_WINDOW_DAYS = 10
        const val MAX_PENDING_ALARMS = 50
    }
}
