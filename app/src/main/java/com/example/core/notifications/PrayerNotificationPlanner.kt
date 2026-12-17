package com.example.core.notifications

import com.example.core.common.PrayerFormatter
import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.NotificationPrefs
import com.example.domain.model.NotificationSoundStyle
import com.example.domain.model.PrayerLogEntry
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import java.time.LocalDate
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

data class ScheduledPostIshaReminder(
    val requestCode: Int,
    val slug: String,
    val locationName: String,
    val targetDate: String, // YYYY-MM-DD (original prayer day even if delay crosses midnight)
    val formattedIshaTime: String,
    val delayMinutes: Int,
    val triggerAtEpochMillis: Long,
)

data class PostIshaReminderEvaluation(
    val shouldNotify: Boolean,
    val recordedCount: Int = 0,
    val remainingUnmarkedCount: Int = 0,
    val reason: String? = null,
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

    /**
     * Generates deterministic, date-anchored post-Isha daily prayer log reminders independent of
     * [NotificationPrefs.masterEnabled]. Each alarm retains the original ACJU [targetDate] so delayed
     * fires near/past midnight still evaluate completion against the intended day.
     */
    fun planPostIshaReminders(
        slug: String,
        locationName: String,
        schedules: List<DailyPrayerTimes>,
        prefs: NotificationPrefs,
        timeFormat: TimeFormat,
        now: ZonedDateTime = timeEngine.getSriLankaNow(),
        windowDays: Int = DEFAULT_WINDOW_DAYS,
    ): List<ScheduledPostIshaReminder> {
        if (!prefs.postIshaReminderEnabled) return emptyList()
        val delayMinutes = NotificationPrefs.normalizePostIshaDelay(prefs.postIshaReminderDelayMinutes)
        val today = now.toLocalDate()
        val endDate = today.plusDays(windowDays.toLong() - 1L)
        val nowInstant = now.toInstant()

        val planned = mutableListOf<ScheduledPostIshaReminder>()
        val sortedDays = schedules
            .filter { it.slug == slug }
            .distinctBy { it.date }
            .sortedBy { it.date }

        for (day in sortedDays) {
            val localDate = day.localDateOrNull() ?: continue
            if (localDate.isBefore(today) || localDate.isAfter(endDate)) continue

            val ishaZdt = timeEngine.toZonedDateTime(localDate, day.isha) ?: continue
            val triggerInstant = ishaZdt.plusMinutes(delayMinutes.toLong()).toInstant()
            if (!triggerInstant.isAfter(nowInstant)) continue

            planned.add(
                ScheduledPostIshaReminder(
                    requestCode = computeReminderRequestCode(slug, day.date, delayMinutes),
                    slug = slug,
                    locationName = locationName,
                    targetDate = day.date,
                    formattedIshaTime = formatter.formatTime(day.isha, timeFormat),
                    delayMinutes = delayMinutes,
                    triggerAtEpochMillis = triggerInstant.toEpochMilli(),
                ),
            )
            if (planned.size >= DEFAULT_WINDOW_DAYS) return planned
        }
        return planned
    }

    fun evaluatePostIshaReminder(
        prefs: NotificationPrefs,
        targetDateStr: String?,
        intentDelayMinutes: Int?,
        intentSlug: String?,
        activeSlug: String,
        lastNotifiedDateStr: String?,
        targetDateSchedule: DailyPrayerTimes?,
        logsForTargetDate: List<PrayerLogEntry>,
        now: ZonedDateTime = timeEngine.getSriLankaNow(),
    ): PostIshaReminderEvaluation {
        if (!prefs.postIshaReminderEnabled) {
            return PostIshaReminderEvaluation(shouldNotify = false, reason = "disabled")
        }
        val cleanDate = targetDateStr?.takeIf { it.isNotBlank() }
            ?: return PostIshaReminderEvaluation(shouldNotify = false, reason = "missing_date")
        val targetDate = runCatching { LocalDate.parse(cleanDate) }.getOrNull()
            ?: return PostIshaReminderEvaluation(shouldNotify = false, reason = "invalid_date")

        if (intentSlug != null && !intentSlug.equals(activeSlug, ignoreCase = true)) {
            return PostIshaReminderEvaluation(shouldNotify = false, reason = "slug_mismatch")
        }
        val normalizedDelay = NotificationPrefs.normalizePostIshaDelay(prefs.postIshaReminderDelayMinutes)
        if (intentDelayMinutes != null && intentDelayMinutes > 0 && intentDelayMinutes != normalizedDelay) {
            return PostIshaReminderEvaluation(shouldNotify = false, reason = "delay_mismatch")
        }

        val today = now.toLocalDate()
        if (targetDate.isAfter(today)) {
            return PostIshaReminderEvaluation(shouldNotify = false, reason = "future_date")
        }
        if (targetDate.isBefore(today.minusDays(1))) {
            return PostIshaReminderEvaluation(shouldNotify = false, reason = "stale_date")
        }
        if (lastNotifiedDateStr == cleanDate) {
            return PostIshaReminderEvaluation(shouldNotify = false, reason = "already_notified")
        }

        if (targetDateSchedule != null) {
            val ishaZdt = timeEngine.toZonedDateTime(targetDate, targetDateSchedule.isha)
            if (ishaZdt != null) {
                val expectedTriggerInstant = ishaZdt.plusMinutes(normalizedDelay.toLong()).toInstant()
                val nowInstant = now.toInstant()
                // Allow a small 2-minute AlarmManager jitter margin, but reject premature or >12h stale alarms.
                if (nowInstant.isBefore(expectedTriggerInstant.minusSeconds(120))) {
                    return PostIshaReminderEvaluation(shouldNotify = false, reason = "before_scheduled_window")
                }
                if (nowInstant.isAfter(expectedTriggerInstant.plusSeconds(MAX_POST_ISHA_STALENESS_SECONDS))) {
                    return PostIshaReminderEvaluation(shouldNotify = false, reason = "stale_window")
                }
            }
        }

        val recordedCount = logsForTargetDate
            .filter { it.slot.isObligatory && it.date == cleanDate }
            .map { it.slot }
            .distinct()
            .size
        val remaining = (PrayerSlot.obligatoryEntries.size - recordedCount).coerceAtLeast(0)
        if (remaining == 0) {
            return PostIshaReminderEvaluation(
                shouldNotify = false,
                recordedCount = recordedCount,
                remainingUnmarkedCount = 0,
                reason = "all_recorded",
            )
        }

        return PostIshaReminderEvaluation(
            shouldNotify = true,
            recordedCount = recordedCount,
            remainingUnmarkedCount = remaining,
        )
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

    fun computeReminderRequestCode(
        slug: String,
        date: String,
        delayMinutes: Int,
    ): Int {
        val key = "post_isha_log|$slug|$date|$delayMinutes"
        return ((key.hashCode() and 0x7FFFFFFF) or 0x20000000).coerceAtLeast(1000)
    }

    companion object {
        const val DEFAULT_WINDOW_DAYS = 10
        const val MAX_PENDING_ALARMS = 50
        const val MAX_POST_ISHA_STALENESS_SECONDS = 12L * 3600L
    }
}
