package com.example

import com.example.core.notifications.PrayerNotificationPlanner
import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.NotificationPrefs
import com.example.domain.model.NotificationSoundStyle
import com.example.domain.model.PrayerLogEntry
import com.example.domain.model.PrayerLogStatus
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class PrayerNotificationPlannerTest {

    private val colomboZone = ZoneId.of("Asia/Colombo")
    private val engine = ColomboTimeEngine()
    private val planner = PrayerNotificationPlanner(engine)

    private fun buildScheduleRange(start: LocalDate, count: Int): List<DailyPrayerTimes> {
        return (0 until count).map { offset ->
            val d = start.plusDays(offset.toLong())
            DailyPrayerTimes(
                slug = "colombo",
                date = d.toString(),
                year = d.year,
                month = d.monthValue,
                fajr = "05:00",
                sunrise = "06:15",
                dhuhr = "12:10",
                asr = "15:30",
                maghrib = "18:05",
                isha = "19:20",
            )
        }
    }

    @Test
    fun `rolling planner is idempotent skips past alerts and enforces 10-day window`() {
        val now = ZonedDateTime.of(2026, 12, 6, 13, 0, 0, 0, colomboZone)
        val schedules = buildScheduleRange(LocalDate.of(2026, 12, 5), 15)
        val prefs = NotificationPrefs(
            masterEnabled = true,
            enabledSlots = setOf(
                PrayerSlot.FAJR,
                PrayerSlot.DHUHR,
                PrayerSlot.ASR,
                PrayerSlot.MAGHRIB,
                PrayerSlot.ISHA,
            ),
            preAlertMinutes = 15,
            soundStyle = NotificationSoundStyle.DEFAULT,
        )

        val run1 = planner.planRollingAlarms("colombo", "Colombo", schedules, prefs, TimeFormat.H12, now)
        val run2 = planner.planRollingAlarms("colombo", "Colombo", schedules, prefs, TimeFormat.H12, now)

        // Idempotent: identical request codes & trigger times
        assertEquals(run1, run2)

        // Today (Dec 6 at 13:00): Asr (15:15), Maghrib (17:50), Isha (19:05) = 3 alarms
        // Next 9 days (Dec 7..Dec 15): 9 * 5 = 45 alarms -> total 48 alarms
        assertEquals(48, run1.size)
        assertTrue(run1.all { it.triggerAtEpochMillis > now.toInstant().toEpochMilli() })
        assertEquals(run1.size, run1.map { it.requestCode }.distinct().size)

        // Verify 15-minute pre-alert offset on first alarm (Asr 15:30 -> 15:15 SLT)
        val firstAlarm = run1.first()
        assertEquals(PrayerSlot.ASR, firstAlarm.slot)
        val expectedAsrTrigger = ZonedDateTime.of(2026, 12, 6, 15, 15, 0, 0, colomboZone).toInstant().toEpochMilli()
        assertEquals(expectedAsrTrigger, firstAlarm.triggerAtEpochMillis)
    }

    @Test
    fun `master disabled produces zero alarms`() {
        val now = ZonedDateTime.of(2026, 12, 6, 8, 0, 0, 0, colomboZone)
        val schedules = buildScheduleRange(LocalDate.of(2026, 12, 6), 5)
        val prefs = NotificationPrefs(masterEnabled = false)

        val alarms = planner.planRollingAlarms("colombo", "Colombo", schedules, prefs, TimeFormat.H24, now)
        assertTrue(alarms.isEmpty())
    }

    @Test
    fun `sunrise slot is strictly excluded and pending alarms cap at 50 for 10 obligatory days`() {
        val now = ZonedDateTime.of(2026, 12, 6, 0, 1, 0, 0, colomboZone)
        val schedules = buildScheduleRange(LocalDate.of(2026, 12, 6), 15)
        val prefsWithLegacySunrise = NotificationPrefs(
            masterEnabled = true,
            enabledSlots = PrayerSlot.entries.toSet(), // includes SUNRISE
            preAlertMinutes = 0,
            soundStyle = NotificationSoundStyle.ATHAN,
        )

        assertFalse(prefsWithLegacySunrise.isSlotEnabled(PrayerSlot.SUNRISE))
        assertEquals(5, prefsWithLegacySunrise.activeObligatorySlots.size)

        val alarms = planner.planRollingAlarms(
            slug = "colombo",
            locationName = "Colombo",
            schedules = schedules,
            prefs = prefsWithLegacySunrise,
            timeFormat = TimeFormat.H12,
            now = now,
        )

        assertEquals(50, alarms.size)
        assertTrue(alarms.none { it.slot == PrayerSlot.SUNRISE })

        val onlySunrisePrefs = NotificationPrefs(
            masterEnabled = true,
            enabledSlots = setOf(PrayerSlot.SUNRISE),
        )
        assertTrue(
            planner.planRollingAlarms("colombo", "Colombo", schedules, onlySunrisePrefs, TimeFormat.H24, now).isEmpty(),
        )
    }

    @Test
    fun `request codes are distinct across ACJU zones for identical date and slot`() {
        val colomboCode = planner.computeDeterministicRequestCode("colombo", "2026-12-06", PrayerSlot.FAJR, 0)
        val kandyCode = planner.computeDeterministicRequestCode("kandy", "2026-12-06", PrayerSlot.FAJR, 0)
        assertNotEquals(colomboCode, kandyCode)
    }

    @Test
    fun `post-Isha reminder plans independently of Athan masterEnabled and preserves targetDate past midnight`() {
        // Test late Isha (23:45) + 30m delay -> triggers next day 00:15 while retaining Dec 6 targetDate
        val dec6 = LocalDate.of(2026, 12, 6)
        val lateIshaSchedule = listOf(
            DailyPrayerTimes(
                slug = "colombo",
                date = "2026-12-06",
                year = 2026,
                month = 12,
                fajr = "05:00",
                sunrise = "06:15",
                dhuhr = "12:10",
                asr = "15:30",
                maghrib = "18:05",
                isha = "23:45",
            ),
            DailyPrayerTimes(
                slug = "colombo",
                date = "2026-12-07",
                year = 2026,
                month = 12,
                fajr = "05:00",
                sunrise = "06:15",
                dhuhr = "12:10",
                asr = "15:30",
                maghrib = "18:05",
                isha = "19:20",
            ),
        )
        val now = ZonedDateTime.of(2026, 12, 6, 20, 0, 0, 0, colomboZone)
        val prefs = NotificationPrefs(
            masterEnabled = false, // Athan alerts OFF
            postIshaReminderEnabled = true,
            postIshaReminderDelayMinutes = 30,
        )

        assertTrue(prefs.hasAnyAlarmFeatureEnabled)
        assertTrue(planner.planRollingAlarms("colombo", "Colombo", lateIshaSchedule, prefs, TimeFormat.H12, now).isEmpty())

        val reminders = planner.planPostIshaReminders(
            slug = "colombo",
            locationName = "Colombo",
            schedules = lateIshaSchedule,
            prefs = prefs,
            timeFormat = TimeFormat.H12,
            now = now,
        )
        assertEquals(2, reminders.size)
        val first = reminders[0]
        assertEquals("2026-12-06", first.targetDate)
        assertEquals(30, first.delayMinutes)
        val expectedMidnightCrossing = ZonedDateTime.of(2026, 12, 7, 0, 15, 0, 0, colomboZone)
            .toInstant()
            .toEpochMilli()
        assertEquals(expectedMidnightCrossing, first.triggerAtEpochMillis)

        // Request codes never collide with Athan Isha alarm request code
        val ishaAlarmCode = planner.computeDeterministicRequestCode("colombo", "2026-12-06", PrayerSlot.ISHA, 0)
        assertNotEquals(ishaAlarmCode, first.requestCode)
        // Normalizing unsupported delay falls back cleanly to 30m
        assertEquals(30, NotificationPrefs.normalizePostIshaDelay(99))
        assertEquals(dec6.toString(), first.targetDate)
    }

    @Test
    fun `evaluatePostIshaReminder guards against disabled pref delay mismatch zone change duplicates and stale alarms`() {
        val dec6 = LocalDate.of(2026, 12, 6)
        val dec6Schedule = buildScheduleRange(dec6, 1).first() // Isha 19:20
        val validNow = ZonedDateTime.of(2026, 12, 6, 19, 51, 0, 0, colomboZone)
        val enabledPrefs = NotificationPrefs(
            masterEnabled = false,
            postIshaReminderEnabled = true,
            postIshaReminderDelayMinutes = 30,
        )

        // 1. Disabled preference -> never notify
        val disabledEval = planner.evaluatePostIshaReminder(
            prefs = enabledPrefs.copy(postIshaReminderEnabled = false),
            targetDateStr = "2026-12-06",
            intentDelayMinutes = 30,
            intentSlug = "colombo",
            activeSlug = "colombo",
            lastNotifiedDateStr = null,
            targetDateSchedule = dec6Schedule,
            logsForTargetDate = emptyList(),
            now = validNow,
        )
        assertFalse(disabledEval.shouldNotify)
        assertEquals("disabled", disabledEval.reason)

        // 2. Changed delay mismatch -> reject stale alarm
        val delayMismatch = planner.evaluatePostIshaReminder(
            prefs = enabledPrefs,
            targetDateStr = "2026-12-06",
            intentDelayMinutes = 15,
            intentSlug = "colombo",
            activeSlug = "colombo",
            lastNotifiedDateStr = null,
            targetDateSchedule = dec6Schedule,
            logsForTargetDate = emptyList(),
            now = validNow,
        )
        assertFalse(delayMismatch.shouldNotify)
        assertEquals("delay_mismatch", delayMismatch.reason)

        // 3. Switched ACJU zone -> reject previous zone alarm
        val slugMismatch = planner.evaluatePostIshaReminder(
            prefs = enabledPrefs,
            targetDateStr = "2026-12-06",
            intentDelayMinutes = 30,
            intentSlug = "kandy",
            activeSlug = "colombo",
            lastNotifiedDateStr = null,
            targetDateSchedule = dec6Schedule,
            logsForTargetDate = emptyList(),
            now = validNow,
        )
        assertFalse(slugMismatch.shouldNotify)
        assertEquals("slug_mismatch", slugMismatch.reason)

        // 4. Duplicate alarm on same date -> reject
        val alreadyNotified = planner.evaluatePostIshaReminder(
            prefs = enabledPrefs,
            targetDateStr = "2026-12-06",
            intentDelayMinutes = 30,
            intentSlug = "colombo",
            activeSlug = "colombo",
            lastNotifiedDateStr = "2026-12-06",
            targetDateSchedule = dec6Schedule,
            logsForTargetDate = emptyList(),
            now = validNow,
        )
        assertFalse(alreadyNotified.shouldNotify)
        assertEquals("already_notified", alreadyNotified.reason)

        // 5. Premature after schedule shifted later -> reject
        val premature = planner.evaluatePostIshaReminder(
            prefs = enabledPrefs,
            targetDateStr = "2026-12-06",
            intentDelayMinutes = 30,
            intentSlug = "colombo",
            activeSlug = "colombo",
            lastNotifiedDateStr = null,
            targetDateSchedule = dec6Schedule,
            logsForTargetDate = emptyList(),
            now = ZonedDateTime.of(2026, 12, 6, 19, 40, 0, 0, colomboZone),
        )
        assertFalse(premature.shouldNotify)
        assertEquals("before_scheduled_window", premature.reason)

        // 6. Stale >1 day old date -> reject
        val staleDate = planner.evaluatePostIshaReminder(
            prefs = enabledPrefs,
            targetDateStr = "2026-12-04",
            intentDelayMinutes = 30,
            intentSlug = "colombo",
            activeSlug = "colombo",
            lastNotifiedDateStr = null,
            targetDateSchedule = null,
            logsForTargetDate = emptyList(),
            now = validNow,
        )
        assertFalse(staleDate.shouldNotify)
        assertEquals("stale_date", staleDate.reason)

        // 7. All 5 slots recorded (even with Missed) -> skip silently
        val allRecordedLogs = PrayerSlot.obligatoryEntries.mapIndexed { idx, slot ->
            PrayerLogEntry(
                date = "2026-12-06",
                slot = slot,
                status = if (idx == 4) PrayerLogStatus.MISSED else PrayerLogStatus.ON_TIME,
            )
        }
        val allRecordedEval = planner.evaluatePostIshaReminder(
            prefs = enabledPrefs,
            targetDateStr = "2026-12-06",
            intentDelayMinutes = 30,
            intentSlug = "colombo",
            activeSlug = "colombo",
            lastNotifiedDateStr = null,
            targetDateSchedule = dec6Schedule,
            logsForTargetDate = allRecordedLogs,
            now = validNow,
        )
        assertFalse(allRecordedEval.shouldNotify)
        assertEquals("all_recorded", allRecordedEval.reason)

        // 8. Partial unmarked slots -> notifies with accurate remaining count
        val partialEval = planner.evaluatePostIshaReminder(
            prefs = enabledPrefs,
            targetDateStr = "2026-12-06",
            intentDelayMinutes = 30,
            intentSlug = "colombo",
            activeSlug = "colombo",
            lastNotifiedDateStr = "2026-12-05",
            targetDateSchedule = dec6Schedule,
            logsForTargetDate = allRecordedLogs.take(3),
            now = validNow,
        )
        assertTrue(partialEval.shouldNotify)
        assertEquals(3, partialEval.recordedCount)
        assertEquals(2, partialEval.remainingUnmarkedCount)
    }

    @Test
    fun `evaluatePostIshaReminder allows valid past-midnight delivery for late Isha targetDate`() {
        val lateIshaDay = DailyPrayerTimes(
            slug = "colombo",
            date = "2026-12-06",
            year = 2026,
            month = 12,
            fajr = "05:00",
            sunrise = "06:15",
            dhuhr = "12:10",
            asr = "15:30",
            maghrib = "18:05",
            isha = "23:45",
        )
        val afterMidnightNow = ZonedDateTime.of(2026, 12, 7, 0, 15, 0, 0, colomboZone)
        val eval = planner.evaluatePostIshaReminder(
            prefs = NotificationPrefs(
                postIshaReminderEnabled = true,
                postIshaReminderDelayMinutes = 30,
            ),
            targetDateStr = "2026-12-06",
            intentDelayMinutes = 30,
            intentSlug = "colombo",
            activeSlug = "colombo",
            lastNotifiedDateStr = null,
            targetDateSchedule = lateIshaDay,
            logsForTargetDate = emptyList(),
            now = afterMidnightNow,
        )
        assertTrue(eval.shouldNotify)
        assertEquals(5, eval.remainingUnmarkedCount)
    }
}
