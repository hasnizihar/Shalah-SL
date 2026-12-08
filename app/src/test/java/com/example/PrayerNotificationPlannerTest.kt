package com.example

import com.example.core.notifications.PrayerNotificationPlanner
import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.NotificationPrefs
import com.example.domain.model.NotificationSoundStyle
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
            soundStyle = NotificationSoundStyle.CHIME,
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
}
