package com.example

import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.DerivedPrayerSlotState
import com.example.domain.model.PrayerLogEntry
import com.example.domain.model.PrayerLogStatus
import com.example.domain.model.PrayerSlot
import com.example.domain.usecase.MonthlyDayHeatmapState
import com.example.domain.usecase.TrackerAnalyticsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

class TrackerAnalyticsEngineTest {

    private val colomboZone = ZoneId.of("Asia/Colombo")
    private val engine = ColomboTimeEngine()
    private val analytics = TrackerAnalyticsEngine(engine)

    private fun scheduleFor(date: LocalDate): DailyPrayerTimes = DailyPrayerTimes(
        slug = "colombo",
        date = date.toString(),
        year = date.year,
        month = date.monthValue,
        fajr = "05:00",
        sunrise = "06:15",
        dhuhr = "12:10",
        asr = "15:30",
        maghrib = "18:05",
        isha = "19:20",
    )

    private fun fullDayLogs(
        date: LocalDate,
        statusFor: (PrayerSlot) -> PrayerLogStatus = { PrayerLogStatus.ON_TIME },
    ): List<PrayerLogEntry> = PrayerSlot.obligatoryEntries.map { slot ->
        PrayerLogEntry(date = date.toString(), slot = slot, status = statusFor(slot))
    }

    @Test
    fun `future prayers today and future dates resolve to UPCOMING and cannot be logged`() {
        val today = LocalDate.of(2026, 12, 16)
        // 13:00 SLT -> Fajr (05:00) & Dhuhr (12:10) loggable; Asr, Maghrib, Isha upcoming
        val now = ZonedDateTime.of(2026, 12, 16, 13, 0, 0, 0, colomboZone)
        val sched = scheduleFor(today)

        assertTrue(analytics.isSlotLoggable(today, PrayerSlot.FAJR, sched, now))
        assertTrue(analytics.isSlotLoggable(today, PrayerSlot.DHUHR, sched, now))
        assertFalse(analytics.isSlotLoggable(today, PrayerSlot.ASR, sched, now))
        assertFalse(analytics.isSlotLoggable(today, PrayerSlot.MAGHRIB, sched, now))
        assertFalse(analytics.isSlotLoggable(today, PrayerSlot.ISHA, sched, now))
        assertFalse(analytics.isSlotLoggable(today, PrayerSlot.SUNRISE, sched, now))

        // Future calendar date blocked
        assertFalse(analytics.isSlotLoggable(today.plusDays(1), PrayerSlot.FAJR, null, now))
        assertEquals(
            DerivedPrayerSlotState.UPCOMING,
            analytics.resolveDerivedSlotState(today.plusDays(1), PrayerSlot.FAJR, PrayerLogStatus.ON_TIME, null, now),
        )
        // Today's Asr before 15:30 renders UPCOMING even if somehow present
        assertEquals(
            DerivedPrayerSlotState.UPCOMING,
            analytics.resolveDerivedSlotState(today, PrayerSlot.ASR, null, sched, now),
        )
        // Past dates are loggable
        assertTrue(analytics.isSlotLoggable(today.minusDays(3), PrayerSlot.ISHA, null, now))
        assertEquals(
            DerivedPrayerSlotState.UNLOGGED,
            analytics.resolveDerivedSlotState(today, PrayerSlot.DHUHR, null, sched, now),
        )
    }

    @Test
    fun `grace window preserves yesterday streak when today has 0 to 4 logs and no Missed`() {
        val today = LocalDate.of(2026, 12, 16)
        val now = ZonedDateTime.of(2026, 12, 16, 14, 0, 0, 0, colomboZone)
        // 6 completed consecutive days ending yesterday (Dec 10..Dec 15)
        val history = (1L..6L).flatMap { offset ->
            fullDayLogs(today.minusDays(offset))
        }

        // 0 logged today -> current streak still 6
        val s0 = analytics.computeStreaks(history, now)
        assertEquals(6, s0.currentStreakDays)
        assertEquals(6, s0.bestStreakDays)

        // 3 logged today (2 on time, 1 late) -> current streak stays 6
        val partialToday = history + listOf(
            PrayerLogEntry(today.toString(), PrayerSlot.FAJR, PrayerLogStatus.ON_TIME),
            PrayerLogEntry(today.toString(), PrayerSlot.DHUHR, PrayerLogStatus.LATE),
            PrayerLogEntry(today.toString(), PrayerSlot.ASR, PrayerLogStatus.ON_TIME),
        )
        val sPartial = analytics.computeStreaks(partialToday, now)
        assertEquals(6, sPartial.currentStreakDays)
        assertEquals(3, sPartial.todayPrayedCount)
        assertEquals(6, sPartial.bestStreakDays)

        // Complete all 5 today (4 On Time + 1 Late) -> increments to 7
        val completedToday = partialToday + listOf(
            PrayerLogEntry(today.toString(), PrayerSlot.MAGHRIB, PrayerLogStatus.ON_TIME),
            PrayerLogEntry(today.toString(), PrayerSlot.ISHA, PrayerLogStatus.ON_TIME),
        )
        val s7 = analytics.computeStreaks(completedToday, now)
        assertEquals(7, s7.currentStreakDays)
        assertEquals(7, s7.bestStreakDays)
    }

    @Test
    fun `explicit Missed today resets active streak to 0 until corrected`() {
        val today = LocalDate.of(2026, 12, 16)
        val now = ZonedDateTime.of(2026, 12, 16, 14, 0, 0, 0, colomboZone)
        val history = (1L..5L).flatMap { offset -> fullDayLogs(today.minusDays(offset)) }

        val withMissedToday = history + listOf(
            PrayerLogEntry(today.toString(), PrayerSlot.FAJR, PrayerLogStatus.MISSED),
            PrayerLogEntry(today.toString(), PrayerSlot.DHUHR, PrayerLogStatus.ON_TIME),
        )
        val missedSummary = analytics.computeStreaks(withMissedToday, now)
        assertEquals(0, missedSummary.currentStreakDays)
        assertEquals(5, missedSummary.bestStreakDays)
        assertTrue(missedSummary.todayHasExplicitMissed)

        // Correcting Missed back to Late restores grace streak of 5
        val corrected = history + listOf(
            PrayerLogEntry(today.toString(), PrayerSlot.FAJR, PrayerLogStatus.LATE),
            PrayerLogEntry(today.toString(), PrayerSlot.DHUHR, PrayerLogStatus.ON_TIME),
        )
        val restored = analytics.computeStreaks(corrected, now)
        assertEquals(5, restored.currentStreakDays)
        assertFalse(restored.todayHasExplicitMissed)
    }

    @Test
    fun `incomplete yesterday breaks streak on new day and retroactive completion restores it`() {
        val today = LocalDate.of(2026, 12, 16)
        val now = ZonedDateTime.of(2026, 12, 16, 9, 0, 0, 0, colomboZone)
        // Dec 12..14 complete (3 days), Dec 15 missing Isha (only 4/5)
        val prior3 = (2L..4L).flatMap { fullDayLogs(today.minusDays(it)) }
        val dec15Partial = PrayerSlot.obligatoryEntries
            .filter { it != PrayerSlot.ISHA }
            .map { PrayerLogEntry(today.minusDays(1).toString(), it, PrayerLogStatus.ON_TIME) }

        val broken = analytics.computeStreaks(prior3 + dec15Partial, now)
        assertEquals(0, broken.currentStreakDays)
        assertEquals(3, broken.bestStreakDays)

        // Retroactively log Dec 15 Isha -> full 4-day streak restores
        val fixed = prior3 + dec15Partial +
            PrayerLogEntry(today.minusDays(1).toString(), PrayerSlot.ISHA, PrayerLogStatus.LATE)
        val restored = analytics.computeStreaks(fixed, now)
        assertEquals(4, restored.currentStreakDays)
        assertEquals(4, restored.bestStreakDays)
    }

    @Test
    fun `weekly report uses Mon-Sun window and respects trackingStartDate and future slot exclusion`() {
        // Wednesday 2026-12-16 at 13:00 SLT -> only Fajr + Dhuhr eligible today (2 slots)
        val wed = LocalDate.of(2026, 12, 16)
        val tue = LocalDate.of(2026, 12, 15) // trackingStartDate = Tue Dec 15
        val now = ZonedDateTime.of(2026, 12, 16, 13, 0, 0, 0, colomboZone)
        val todaySched = scheduleFor(wed)

        // Monday Dec 14 intentionally has NO logs (before trackingStartDate = Dec 15)
        val entries = listOf(
            // Tuesday Dec 15 (5 eligible slots): 3 On Time, 1 Late, 1 Missed
            PrayerLogEntry(tue.toString(), PrayerSlot.FAJR, PrayerLogStatus.ON_TIME),
            PrayerLogEntry(tue.toString(), PrayerSlot.DHUHR, PrayerLogStatus.ON_TIME),
            PrayerLogEntry(tue.toString(), PrayerSlot.ASR, PrayerLogStatus.LATE),
            PrayerLogEntry(tue.toString(), PrayerSlot.MAGHRIB, PrayerLogStatus.ON_TIME),
            PrayerLogEntry(tue.toString(), PrayerSlot.ISHA, PrayerLogStatus.MISSED),
            // Wednesday Dec 16 (2 eligible slots up to 13:00): 1 On Time, 1 Unlogged
            PrayerLogEntry(wed.toString(), PrayerSlot.FAJR, PrayerLogStatus.ON_TIME),
        )

        val weekly = analytics.buildWeeklyReport(wed, entries, todaySched, now)
        assertEquals(LocalDate.of(2026, 12, 14), weekly.weekStart) // Monday
        assertEquals(LocalDate.of(2026, 12, 20), weekly.weekEnd)   // Sunday
        assertFalse(weekly.canStepNext)

        val summary = weekly.summary
        // Eligible = 5 (Tue) + 2 (Wed up to 13:00) = 7 (Mon excluded because before trackingStartDate; Thu-Sun future)
        assertEquals(7, summary.eligibleOpportunities)
        assertEquals(4, summary.onTimeCount)
        assertEquals(1, summary.lateCount)
        assertEquals(1, summary.missedCount)
        assertEquals(1, summary.unloggedCount)

        // Completion = 5 / 7 = 71.428%
        assertEquals(71.428, summary.completionRatePercent!!, 0.05)
        // On-Time among prayed = 4 / 5 = 80.0%
        assertEquals(80.0, summary.onTimeRateAmongPrayedPercent!!, 0.05)
        // Logging = 6 / 7 = 85.714%
        assertEquals(85.714, summary.loggingRatePercent!!, 0.05)
        assertEquals("71.4%", TrackerAnalyticsEngine.formatRatePercent(summary.completionRatePercent))
        assertEquals("80%", TrackerAnalyticsEngine.formatRatePercent(summary.onTimeRateAmongPrayedPercent))
        assertEquals("—", TrackerAnalyticsEngine.formatRatePercent(null))
    }

    @Test
    fun `weekly report renders null rates when zero logs or zero prayed`() {
        val wed = LocalDate.of(2026, 12, 16)
        val now = ZonedDateTime.of(2026, 12, 16, 13, 0, 0, 0, colomboZone)
        val emptyReport = analytics.buildWeeklyReport(wed, emptyList(), scheduleFor(wed), now)
        assertEquals(0, emptyReport.summary.eligibleOpportunities)
        assertNull(emptyReport.summary.completionRatePercent)
        assertNull(emptyReport.summary.onTimeRateAmongPrayedPercent)
        assertNull(emptyReport.summary.loggingRatePercent)
        assertEquals("—", TrackerAnalyticsEngine.formatRatePercent(emptyReport.summary.completionRatePercent))

        // 1 Missed only -> eligible=2 (Fajr, Dhuhr), prayed=0 -> onTimeRateAmongPrayedPercent is null
        val missedOnly = listOf(PrayerLogEntry(wed.toString(), PrayerSlot.FAJR, PrayerLogStatus.MISSED))
        val r2 = analytics.buildWeeklyReport(wed, missedOnly, scheduleFor(wed), now)
        assertEquals(2, r2.summary.eligibleOpportunities)
        assertEquals(0.0, r2.summary.completionRatePercent!!, 0.01)
        assertNull(r2.summary.onTimeRateAmongPrayedPercent)
        assertEquals(50.0, r2.summary.loggingRatePercent!!, 0.01)
    }

    @Test
    fun `monthly report distinguishes all 6 heatmap states and aligns Monday-first grid`() {
        val ym = YearMonth.of(2026, 12) // Dec 1 2026 is Tuesday -> 1 leading empty cell (Mon)
        val today = LocalDate.of(2026, 12, 10)
        val now = ZonedDateTime.of(2026, 12, 10, 20, 0, 0, 0, colomboZone)

        val entries = buildList {
            // Dec 1: ALL_ON_TIME
            addAll(fullDayLogs(LocalDate.of(2026, 12, 1)) { PrayerLogStatus.ON_TIME })
            // Dec 2: ALL_PRAYED_WITH_QAZA (4 On Time + 1 Late)
            addAll(
                fullDayLogs(LocalDate.of(2026, 12, 2)) { slot ->
                    if (slot == PrayerSlot.FAJR) PrayerLogStatus.LATE else PrayerLogStatus.ON_TIME
                },
            )
            // Dec 3: PARTIAL (2 On Time, no Missed)
            add(PrayerLogEntry("2026-12-03", PrayerSlot.FAJR, PrayerLogStatus.ON_TIME))
            add(PrayerLogEntry("2026-12-03", PrayerSlot.DHUHR, PrayerLogStatus.LATE))
            // Dec 4: MISSED_RECORDED (even if 4 On Time + 1 Missed)
            addAll(
                fullDayLogs(LocalDate.of(2026, 12, 4)) { slot ->
                    if (slot == PrayerSlot.ASR) PrayerLogStatus.MISSED else PrayerLogStatus.ON_TIME
                },
            )
            // Dec 5..10: UNLOGGED (no rows)
            // Dec 11..31: FUTURE
        }

        val monthly = analytics.buildMonthlyReport(ym, entries, scheduleFor(today), now)
        assertEquals(1, monthly.leadingEmptyCells) // Tuesday -> 1 leading empty Mon cell
        assertEquals(31, monthly.calendarDays.size)
        assertFalse(monthly.canStepNext)

        assertEquals(MonthlyDayHeatmapState.ALL_ON_TIME, monthly.calendarDays[0].heatmapState)
        assertEquals(MonthlyDayHeatmapState.ALL_PRAYED_WITH_QAZA, monthly.calendarDays[1].heatmapState)
        assertEquals(MonthlyDayHeatmapState.PARTIAL, monthly.calendarDays[2].heatmapState)
        assertEquals(MonthlyDayHeatmapState.MISSED_RECORDED, monthly.calendarDays[3].heatmapState)
        assertEquals(MonthlyDayHeatmapState.UNLOGGED, monthly.calendarDays[4].heatmapState)
        assertEquals(MonthlyDayHeatmapState.UNLOGGED, monthly.calendarDays[9].heatmapState)
        assertEquals(MonthlyDayHeatmapState.FUTURE, monthly.calendarDays[10].heatmapState)

        // Perfect days = 1 (Dec 1); Completed days = 2 (Dec 1 + Dec 2)
        assertEquals(1, monthly.summary.perfectDays)
        assertEquals(2, monthly.summary.completedDays)
    }

    @Test
    fun `missing today timetable fails closed for new logs while preserving existing logs and past dates`() {
        val today = LocalDate.of(2026, 12, 16)
        val now = ZonedDateTime.of(2026, 12, 16, 13, 0, 0, 0, colomboZone)

        // Today without timetable: cannot log new prayers, allowedStatuses is empty
        assertFalse(analytics.isSlotLoggable(today, PrayerSlot.FAJR, null, now))
        assertTrue(analytics.allowedStatusesForSlot(today, PrayerSlot.FAJR, null, now).isEmpty())
        assertFalse(analytics.isStatusMutationAllowed(today, PrayerSlot.FAJR, PrayerLogStatus.ON_TIME, null, now))

        // Clearing an existing log when schedule is temporarily null remains allowed, and state preserves recorded log
        assertTrue(
            analytics.isStatusMutationAllowed(
                targetDate = today,
                slot = PrayerSlot.FAJR,
                newStatus = null,
                scheduleForDate = null,
                nowColombo = now,
                existingStatus = PrayerLogStatus.ON_TIME,
            ),
        )
        assertEquals(
            DerivedPrayerSlotState.ON_TIME,
            analytics.resolveDerivedSlotState(today, PrayerSlot.FAJR, PrayerLogStatus.ON_TIME, null, now),
        )
        assertEquals(
            DerivedPrayerSlotState.UPCOMING,
            analytics.resolveDerivedSlotState(today, PrayerSlot.DHUHR, null, null, now),
        )

        // Past dates remain loggable even without timetable
        assertTrue(analytics.isSlotLoggable(today.minusDays(1), PrayerSlot.ISHA, null, now))
    }

    @Test
    fun `prayer window validation restricts Qaza and Missed until slot window ends including Fajr at Sunrise`() {
        val today = LocalDate.of(2026, 12, 16)
        val sched = scheduleFor(today) // Fajr 05:00, Sunrise 06:15, Dhuhr 12:10, Asr 15:30, Maghrib 18:05, Isha 19:20

        // 05:30 SLT -> Inside Fajr window [05:00, 06:15): only ON_TIME allowed
        val duringFajr = ZonedDateTime.of(2026, 12, 16, 5, 30, 0, 0, colomboZone)
        assertFalse(analytics.hasSlotWindowEnded(today, PrayerSlot.FAJR, sched, duringFajr))
        assertEquals(
            setOf(PrayerLogStatus.ON_TIME),
            analytics.allowedStatusesForSlot(today, PrayerSlot.FAJR, sched, duringFajr),
        )
        assertTrue(analytics.isStatusMutationAllowed(today, PrayerSlot.FAJR, PrayerLogStatus.ON_TIME, sched, duringFajr))
        assertFalse(analytics.isStatusMutationAllowed(today, PrayerSlot.FAJR, PrayerLogStatus.LATE, sched, duringFajr))
        assertFalse(analytics.isStatusMutationAllowed(today, PrayerSlot.FAJR, PrayerLogStatus.MISSED, sched, duringFajr))

        // 06:16 SLT -> Past Sunrise (Duha gap, before Dhuhr): Fajr window HAS ended -> ON_TIME, LATE, MISSED all allowed
        val afterSunrise = ZonedDateTime.of(2026, 12, 16, 6, 16, 0, 0, colomboZone)
        assertTrue(analytics.hasSlotWindowEnded(today, PrayerSlot.FAJR, sched, afterSunrise))
        assertEquals(
            setOf(PrayerLogStatus.ON_TIME, PrayerLogStatus.LATE, PrayerLogStatus.MISSED),
            analytics.allowedStatusesForSlot(today, PrayerSlot.FAJR, sched, afterSunrise),
        )
        assertTrue(analytics.isStatusMutationAllowed(today, PrayerSlot.FAJR, PrayerLogStatus.LATE, sched, afterSunrise))
        assertTrue(analytics.isStatusMutationAllowed(today, PrayerSlot.FAJR, PrayerLogStatus.MISSED, sched, afterSunrise))

        // 21:00 SLT -> During Isha today: Isha is ON_TIME only today, whereas yesterday's Isha allows all statuses
        val duringIsha = ZonedDateTime.of(2026, 12, 16, 21, 0, 0, 0, colomboZone)
        assertFalse(analytics.hasSlotWindowEnded(today, PrayerSlot.ISHA, sched, duringIsha))
        assertEquals(
            setOf(PrayerLogStatus.ON_TIME),
            analytics.allowedStatusesForSlot(today, PrayerSlot.ISHA, sched, duringIsha),
        )
        assertEquals(
            setOf(PrayerLogStatus.ON_TIME, PrayerLogStatus.LATE, PrayerLogStatus.MISSED),
            analytics.allowedStatusesForSlot(today.minusDays(1), PrayerSlot.ISHA, null, duringIsha),
        )
    }

    @Test
    fun `persistedTrackingStartDate distinguishes BEFORE_TRACKING from UNLOGGED and survives individual deletes`() {
        val ym = YearMonth.of(2026, 12)
        val today = LocalDate.of(2026, 12, 10)
        val now = ZonedDateTime.of(2026, 12, 10, 20, 0, 0, 0, colomboZone)
        val persistedStart = LocalDate.of(2026, 12, 5)

        // All logs on Dec 5 were individually deleted -> entries is empty, but persistedTrackingStartDate stays Dec 5
        val streaks = analytics.computeStreaks(emptyList(), now, persistedStart)
        assertEquals(persistedStart, streaks.trackingStartDate)

        val monthly = analytics.buildMonthlyReport(ym, emptyList(), scheduleFor(today), now, persistedStart)
        // Dec 1..4 (indices 0..3) are BEFORE_TRACKING
        assertEquals(MonthlyDayHeatmapState.BEFORE_TRACKING, monthly.calendarDays[0].heatmapState)
        assertTrue(monthly.calendarDays[0].isBeforeTracking)
        assertEquals(MonthlyDayHeatmapState.BEFORE_TRACKING, monthly.calendarDays[3].heatmapState)
        // Dec 5..10 (indices 4..9) are eligible UNLOGGED (even after deleting Dec 5 records)
        assertEquals(MonthlyDayHeatmapState.UNLOGGED, monthly.calendarDays[4].heatmapState)
        assertFalse(monthly.calendarDays[4].isBeforeTracking)
        assertEquals(MonthlyDayHeatmapState.UNLOGGED, monthly.calendarDays[9].heatmapState)
        // Dec 11..31 (index 10+) are FUTURE
        assertEquals(MonthlyDayHeatmapState.FUTURE, monthly.calendarDays[10].heatmapState)
        // Eligible opportunities: Dec 5..10 = 6 days * 5 = 30
        assertEquals(30, monthly.summary.eligibleOpportunities)
        assertEquals(30, monthly.summary.unloggedCount)
    }

    @Test
    fun `streak summary distinguishes all 5 prayed from all 5 recorded with Missed`() {
        val today = LocalDate.of(2026, 12, 16)
        val now = ZonedDateTime.of(2026, 12, 16, 22, 0, 0, 0, colomboZone)
        val fourOnTimeOneMissed = PrayerSlot.obligatoryEntries.map { slot ->
            PrayerLogEntry(
                date = today.toString(),
                slot = slot,
                status = if (slot == PrayerSlot.FAJR) PrayerLogStatus.MISSED else PrayerLogStatus.ON_TIME,
            )
        }
        val recordedWithMissed = analytics.computeStreaks(fourOnTimeOneMissed, now)
        assertEquals(4, recordedWithMissed.todayPrayedCount)
        assertEquals(5, recordedWithMissed.todayLoggedCount)
        assertTrue(recordedWithMissed.isTodayAllRecorded)
        assertFalse(recordedWithMissed.isTodayAllPrayed)

        val allPrayedWithQaza = PrayerSlot.obligatoryEntries.map { slot ->
            PrayerLogEntry(
                date = today.toString(),
                slot = slot,
                status = if (slot == PrayerSlot.FAJR) PrayerLogStatus.LATE else PrayerLogStatus.ON_TIME,
            )
        }
        val completed = analytics.computeStreaks(allPrayedWithQaza, now)
        assertEquals(5, completed.todayPrayedCount)
        assertEquals(5, completed.todayLoggedCount)
        assertTrue(completed.isTodayAllRecorded)
        assertTrue(completed.isTodayAllPrayed)
    }

    @Test
    fun `computeSelectedDaySummary reflects streak and counts when moving to past days`() {
        val today = LocalDate.of(2026, 12, 17)
        val now = ZonedDateTime.of(2026, 12, 17, 20, 30, 0, 0, colomboZone)
        val entries = buildList {
            // Dec 13 & Dec 14: 2-day completed streak
            addAll(fullDayLogs(LocalDate.of(2026, 12, 13)) { PrayerLogStatus.ON_TIME })
            addAll(
                fullDayLogs(LocalDate.of(2026, 12, 14)) { slot ->
                    if (slot == PrayerSlot.FAJR) PrayerLogStatus.LATE else PrayerLogStatus.ON_TIME
                },
            )
            // Dec 15: 4 prayed + 1 Missed (breaks streak)
            addAll(
                fullDayLogs(LocalDate.of(2026, 12, 15)) { slot ->
                    if (slot == PrayerSlot.ISHA) PrayerLogStatus.MISSED else PrayerLogStatus.ON_TIME
                },
            )
            // Dec 16: unlogged gap (0/5)
            // Dec 17 (Today): all 5 prayed (2 on time, 3 late) -> today's streak is 1
            addAll(
                fullDayLogs(today) { slot ->
                    if (slot == PrayerSlot.FAJR || slot == PrayerSlot.DHUHR) PrayerLogStatus.ON_TIME else PrayerLogStatus.LATE
                },
            )
        }

        val todaySummary = analytics.computeSelectedDaySummary(today, entries, now)
        assertTrue(todaySummary.isToday)
        assertEquals(1, todaySummary.streakDays)
        assertEquals(2, todaySummary.bestStreakDays)
        assertEquals(5, todaySummary.prayedCount)
        assertEquals(2, todaySummary.onTimeCount)

        // Moving back to Dec 16 (unlogged gap) reflects 0 days & 0/5 instead of today's 1 day & 5/5
        val dec16Summary = analytics.computeSelectedDaySummary(LocalDate.of(2026, 12, 16), entries, now)
        assertFalse(dec16Summary.isToday)
        assertEquals(0, dec16Summary.streakDays)
        assertEquals(2, dec16Summary.bestStreakDays)
        assertEquals(0, dec16Summary.prayedCount)
        assertFalse(dec16Summary.isAllPrayed)

        // Moving back to Dec 15 (4 on time + 1 Missed) keeps Alhamdulillah off
        val dec15Summary = analytics.computeSelectedDaySummary(LocalDate.of(2026, 12, 15), entries, now)
        assertEquals(0, dec15Summary.streakDays)
        assertEquals(4, dec15Summary.prayedCount)
        assertEquals(5, dec15Summary.loggedCount)
        assertTrue(dec15Summary.hasExplicitMissed)
        assertTrue(dec15Summary.isAllRecorded)
        assertFalse(dec15Summary.isAllPrayed)

        // Moving back to Dec 14 (end of 2-day run) shows 2 days, 4 on time, 5/5 prayed
        val dec14Summary = analytics.computeSelectedDaySummary(LocalDate.of(2026, 12, 14), entries, now)
        assertEquals(2, dec14Summary.streakDays)
        assertEquals(2, dec14Summary.bestStreakDays)
        assertEquals(5, dec14Summary.prayedCount)
        assertEquals(4, dec14Summary.onTimeCount)
        assertTrue(dec14Summary.isAllPrayed)
    }

    @Test
    fun `computeMonthlyStreakSummary computes monthly streak count separately from cross-month streak`() {
        val today = LocalDate.of(2026, 12, 4)
        val now = ZonedDateTime.of(2026, 12, 4, 13, 0, 0, 0, colomboZone)
        val entries = buildList {
            // Cross-month continuous streak: Nov 28..30 (3 days) + Dec 1..3 (3 days); Dec 4 in progress (Fajr+Dhuhr)
            listOf(
                LocalDate.of(2026, 11, 28),
                LocalDate.of(2026, 11, 29),
                LocalDate.of(2026, 11, 30),
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 2),
                LocalDate.of(2026, 12, 3),
            ).forEach { d ->
                addAll(fullDayLogs(d) { PrayerLogStatus.ON_TIME })
            }
            add(PrayerLogEntry(today.toString(), PrayerSlot.FAJR, PrayerLogStatus.ON_TIME))
            add(PrayerLogEntry(today.toString(), PrayerSlot.DHUHR, PrayerLogStatus.LATE))
        }

        val summary = analytics.computeMonthlyStreakSummary(
            entries = entries,
            todaySchedule = scheduleFor(today),
            nowColombo = now,
        )

        assertEquals(YearMonth.of(2026, 12), summary.yearMonth)
        assertEquals(6, summary.currentStreakDays)
        assertEquals(6, summary.bestStreakDays)
        // Monthly streak stays scoped to December (Dec 1..3 = 3 days during Dec 4 grace period)
        assertEquals(3, summary.monthlyCurrentStreakDays)
        assertEquals(3, summary.monthlyBestStreakDays)
        assertEquals(3, summary.monthlyCompletedDays)
        // Eligible in Dec at 13:00 on Dec 4: Dec 1..3 (15) + Dec 4 Fajr & Dhuhr (2) = 17
        assertEquals(17, summary.monthlyPrayedCount)
        assertEquals(17, summary.monthlyEligibleCount)
        assertEquals(16, summary.monthlyOnTimeCount)
        assertEquals(100, summary.monthlyCompletionPercent)
        assertEquals(4, summary.daysElapsedInMonth)
    }
}
