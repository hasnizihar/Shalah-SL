package com.example.domain.usecase

import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.DerivedPrayerSlotState
import com.example.domain.model.PrayerLogEntry
import com.example.domain.model.PrayerLogStatus
import com.example.domain.model.PrayerSlot
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class MonthlyDayHeatmapState {
    ALL_ON_TIME,
    ALL_PRAYED_WITH_QAZA,
    PARTIAL,
    MISSED_RECORDED,
    UNLOGGED,
    BEFORE_TRACKING,
    FUTURE,
}

data class PrayerSlotBreakdown(
    val slot: PrayerSlot,
    val eligibleCount: Int,
    val onTimeCount: Int,
    val lateCount: Int,
    val missedCount: Int,
    val unloggedCount: Int,
) {
    val prayedCount: Int get() = onTimeCount + lateCount
    val completionRatePercent: Double?
        get() = if (eligibleCount > 0) prayedCount * 100.0 / eligibleCount else null
    val onTimeAmongPrayedPercent: Double?
        get() = if (prayedCount > 0) onTimeCount * 100.0 / prayedCount else null
}

data class PeriodPrayerReport(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val eligibleOpportunities: Int,
    val onTimeCount: Int,
    val lateCount: Int,
    val missedCount: Int,
    val unloggedCount: Int,
    val perfectDays: Int,
    val completedDays: Int,
    val perPrayer: List<PrayerSlotBreakdown>,
) {
    val prayedCount: Int get() = onTimeCount + lateCount
    val loggedCount: Int get() = onTimeCount + lateCount + missedCount

    /** Completion rate = (On Time + Late) / eligible prayer opportunities */
    val completionRatePercent: Double?
        get() = if (eligibleOpportunities > 0) prayedCount * 100.0 / eligibleOpportunities else null

    /** Punctuality rate among prayed = On Time / (On Time + Late) */
    val onTimeRateAmongPrayedPercent: Double?
        get() = if (prayedCount > 0) onTimeCount * 100.0 / prayedCount else null

    /** Logging rate = (On Time + Late + Missed) / eligible prayer opportunities */
    val loggingRatePercent: Double?
        get() = if (eligibleOpportunities > 0) loggedCount * 100.0 / eligibleOpportunities else null

    val hasAnyEligibleData: Boolean get() = eligibleOpportunities > 0
}

data class WeeklyDaySummary(
    val date: LocalDate,
    val dayOfWeek: DayOfWeek,
    val isToday: Boolean,
    val isFuture: Boolean,
    val isBeforeTracking: Boolean,
    val prayedCount: Int,
    val loggedCount: Int,
    val slotStates: Map<PrayerSlot, DerivedPrayerSlotState>,
)

data class WeeklyPrayerReport(
    val weekStart: LocalDate, // Monday
    val weekEnd: LocalDate,   // Sunday
    val days: List<WeeklyDaySummary>,
    val summary: PeriodPrayerReport,
    val canStepNext: Boolean,
)

data class MonthlyCalendarDay(
    val date: LocalDate,
    val dayOfMonth: Int,
    val isToday: Boolean,
    val isFuture: Boolean,
    val isBeforeTracking: Boolean = false,
    val heatmapState: MonthlyDayHeatmapState,
    val prayedCount: Int,
    val loggedCount: Int,
)

data class MonthlyPrayerReport(
    val yearMonth: YearMonth,
    val leadingEmptyCells: Int, // Monday = 0 .. Sunday = 6
    val calendarDays: List<MonthlyCalendarDay>,
    val summary: PeriodPrayerReport,
    val canStepNext: Boolean,
)

data class PrayerStreakSummary(
    val currentStreakDays: Int,
    val bestStreakDays: Int,
    val todayPrayedCount: Int,
    val todayLoggedCount: Int,
    val todayOnTimeCount: Int,
    val todayHasExplicitMissed: Boolean,
    val trackingStartDate: LocalDate?,
) {
    val isTodayAllPrayed: Boolean
        get() = todayPrayedCount >= PrayerSlot.obligatoryEntries.size

    val isTodayAllRecorded: Boolean
        get() = todayLoggedCount >= PrayerSlot.obligatoryEntries.size
}

data class SelectedDayStreakSummary(
    val date: LocalDate,
    val isToday: Boolean,
    val streakDays: Int,
    val bestStreakDays: Int,
    val prayedCount: Int,
    val loggedCount: Int,
    val onTimeCount: Int,
    val hasExplicitMissed: Boolean,
) {
    val isAllPrayed: Boolean
        get() = prayedCount >= PrayerSlot.obligatoryEntries.size

    val isAllRecorded: Boolean
        get() = loggedCount >= PrayerSlot.obligatoryEntries.size
}

data class MonthlyStreakSummary(
    val yearMonth: YearMonth,
    val currentStreakDays: Int,
    val bestStreakDays: Int,
    val monthlyCurrentStreakDays: Int,
    val monthlyBestStreakDays: Int,
    val monthlyCompletedDays: Int,
    val monthlyPerfectDays: Int,
    val monthlyPrayedCount: Int,
    val monthlyEligibleCount: Int,
    val monthlyOnTimeCount: Int,
    val monthlyCompletionPercent: Int,
    val daysElapsedInMonth: Int,
)

/**
 * Pure JVM deterministic engine for prayer tracking state derivation, streak computation,
 * Monday–Sunday weekly analytics, and 6-state monthly calendar heatmaps.
 */
class TrackerAnalyticsEngine(
    private val timeEngine: ColomboTimeEngine = ColomboTimeEngine(),
) {

    fun isSlotLoggable(
        targetDate: LocalDate,
        slot: PrayerSlot,
        scheduleForDate: DailyPrayerTimes?,
        nowColombo: ZonedDateTime = timeEngine.getSriLankaNow(),
    ): Boolean {
        if (!slot.isObligatory) return false
        val today = nowColombo.toLocalDate()
        if (targetDate.isAfter(today)) return false
        if (targetDate.isBefore(today)) return true

        // Missing timetable data on Today fails closed so unscheduled prayers cannot be logged prematurely.
        val sched = scheduleForDate?.takeIf { it.date == timeEngine.dateStr(targetDate) }
            ?: return false
        val startZdt = timeEngine.toZonedDateTime(targetDate, sched.timeFor(slot)) ?: return false
        return !nowColombo.isBefore(startZdt)
    }

    /**
     * Checks whether the obligatory prayer's active window has ended.
     * Matches [ColomboTimeEngine.resolveCurrentPrayer]: Fajr ends at Sunrise (Shuruq),
     * while Isha continues until tomorrow's Fajr and therefore has not ended on the same day.
     */
    fun hasSlotWindowEnded(
        targetDate: LocalDate,
        slot: PrayerSlot,
        scheduleForDate: DailyPrayerTimes?,
        nowColombo: ZonedDateTime = timeEngine.getSriLankaNow(),
    ): Boolean {
        if (!slot.isObligatory) return false
        val today = nowColombo.toLocalDate()
        if (targetDate.isAfter(today)) return false
        if (targetDate.isBefore(today)) return true

        val sched = scheduleForDate?.takeIf { it.date == timeEngine.dateStr(targetDate) }
            ?: return false
        val endRaw = when (slot) {
            PrayerSlot.FAJR -> sched.sunrise
            PrayerSlot.DHUHR -> sched.asr
            PrayerSlot.ASR -> sched.maghrib
            PrayerSlot.MAGHRIB -> sched.isha
            PrayerSlot.ISHA -> return false
            PrayerSlot.SUNRISE -> return false
        }
        val endZdt = timeEngine.toZonedDateTime(targetDate, endRaw) ?: return false
        return !nowColombo.isBefore(endZdt)
    }

    fun allowedStatusesForSlot(
        targetDate: LocalDate,
        slot: PrayerSlot,
        scheduleForDate: DailyPrayerTimes?,
        nowColombo: ZonedDateTime = timeEngine.getSriLankaNow(),
    ): Set<PrayerLogStatus> {
        if (!isSlotLoggable(targetDate, slot, scheduleForDate, nowColombo)) {
            return emptySet()
        }
        return if (hasSlotWindowEnded(targetDate, slot, scheduleForDate, nowColombo)) {
            setOf(PrayerLogStatus.ON_TIME, PrayerLogStatus.LATE, PrayerLogStatus.MISSED)
        } else {
            setOf(PrayerLogStatus.ON_TIME)
        }
    }

    fun isStatusMutationAllowed(
        targetDate: LocalDate,
        slot: PrayerSlot,
        newStatus: PrayerLogStatus?,
        scheduleForDate: DailyPrayerTimes?,
        nowColombo: ZonedDateTime = timeEngine.getSriLankaNow(),
        existingStatus: PrayerLogStatus? = null,
    ): Boolean {
        if (!slot.isObligatory) return false
        val today = nowColombo.toLocalDate()
        if (targetDate.isAfter(today)) return false
        if (newStatus == null) {
            return existingStatus != null || isSlotLoggable(targetDate, slot, scheduleForDate, nowColombo)
        }
        return newStatus in allowedStatusesForSlot(targetDate, slot, scheduleForDate, nowColombo)
    }

    fun resolveDerivedSlotState(
        targetDate: LocalDate,
        slot: PrayerSlot,
        loggedStatus: PrayerLogStatus?,
        scheduleForDate: DailyPrayerTimes?,
        nowColombo: ZonedDateTime = timeEngine.getSriLankaNow(),
    ): DerivedPrayerSlotState {
        val today = nowColombo.toLocalDate()
        if (!slot.isObligatory || targetDate.isAfter(today)) {
            return DerivedPrayerSlotState.UPCOMING
        }
        if (targetDate == today) {
            val sched = scheduleForDate?.takeIf { it.date == timeEngine.dateStr(targetDate) }
            if (sched == null) {
                return when (loggedStatus) {
                    PrayerLogStatus.ON_TIME -> DerivedPrayerSlotState.ON_TIME
                    PrayerLogStatus.LATE -> DerivedPrayerSlotState.LATE
                    PrayerLogStatus.MISSED -> DerivedPrayerSlotState.MISSED
                    null -> DerivedPrayerSlotState.UPCOMING
                }
            }
            val startZdt = timeEngine.toZonedDateTime(targetDate, sched.timeFor(slot))
            if (startZdt == null || nowColombo.isBefore(startZdt)) {
                return DerivedPrayerSlotState.UPCOMING
            }
        }
        return when (loggedStatus) {
            PrayerLogStatus.ON_TIME -> DerivedPrayerSlotState.ON_TIME
            PrayerLogStatus.LATE -> DerivedPrayerSlotState.LATE
            PrayerLogStatus.MISSED -> DerivedPrayerSlotState.MISSED
            null -> DerivedPrayerSlotState.UNLOGGED
        }
    }

    fun groupLogsByDate(entries: List<PrayerLogEntry>): Map<LocalDate, Map<PrayerSlot, PrayerLogStatus>> {
        if (entries.isEmpty()) return emptyMap()
        val result = linkedMapOf<LocalDate, MutableMap<PrayerSlot, PrayerLogStatus>>()
        for (entry in entries) {
            if (!entry.slot.isObligatory) continue
            val parsedDate = runCatching { LocalDate.parse(entry.date) }.getOrNull() ?: continue
            result.getOrPut(parsedDate) { linkedMapOf() }[entry.slot] = entry.status
        }
        return result
    }

    fun computeStreaks(
        entries: List<PrayerLogEntry>,
        nowColombo: ZonedDateTime = timeEngine.getSriLankaNow(),
        persistedTrackingStartDate: LocalDate? = null,
    ): PrayerStreakSummary {
        val today = nowColombo.toLocalDate()
        val byDate = groupLogsByDate(entries)
            .filterKeys { !it.isAfter(today) }

        val trackingStart = resolveEffectiveTrackingStart(byDate, persistedTrackingStartDate, today)
        val todayLogs = byDate[today].orEmpty()
        val todayPrayed = PrayerSlot.obligatoryEntries.count { todayLogs[it]?.isPrayed == true }
        val todayLogged = PrayerSlot.obligatoryEntries.count { todayLogs[it] != null }
        val todayOnTime = PrayerSlot.obligatoryEntries.count { todayLogs[it] == PrayerLogStatus.ON_TIME }
        val todayMissed = PrayerSlot.obligatoryEntries.any { todayLogs[it] == PrayerLogStatus.MISSED }

        val currentStreak = when {
            // Explicit Missed today breaks today's active streak immediately until corrected
            todayMissed -> 0
            isCompletedDay(todayLogs) -> countBackwardStreak(today, byDate)
            // Grace period while today has 0..4 prayers and no Missed: keep streak through yesterday
            else -> countBackwardStreak(today.minusDays(1), byDate)
        }

        val bestCompletedRun = computeBestCompletedRun(byDate)
        return PrayerStreakSummary(
            currentStreakDays = currentStreak,
            bestStreakDays = maxOf(currentStreak, bestCompletedRun),
            todayPrayedCount = todayPrayed,
            todayLoggedCount = todayLogged,
            todayOnTimeCount = todayOnTime,
            todayHasExplicitMissed = todayMissed,
            trackingStartDate = trackingStart,
        )
    }

    fun computeSelectedDaySummary(
        selectedDate: LocalDate,
        entries: List<PrayerLogEntry>,
        nowColombo: ZonedDateTime = timeEngine.getSriLankaNow(),
        persistedTrackingStartDate: LocalDate? = null,
    ): SelectedDayStreakSummary {
        val today = nowColombo.toLocalDate()
        val effectiveDate = if (selectedDate.isAfter(today)) today else selectedDate
        val overallStreaks = computeStreaks(entries, nowColombo, persistedTrackingStartDate)

        if (effectiveDate == today) {
            return SelectedDayStreakSummary(
                date = today,
                isToday = true,
                streakDays = overallStreaks.currentStreakDays,
                bestStreakDays = overallStreaks.bestStreakDays,
                prayedCount = overallStreaks.todayPrayedCount,
                loggedCount = overallStreaks.todayLoggedCount,
                onTimeCount = overallStreaks.todayOnTimeCount,
                hasExplicitMissed = overallStreaks.todayHasExplicitMissed,
            )
        }

        val byDate = groupLogsByDate(entries)
            .filterKeys { !it.isAfter(today) }
        val dayLogs = byDate[effectiveDate].orEmpty()
        val prayed = PrayerSlot.obligatoryEntries.count { dayLogs[it]?.isPrayed == true }
        val logged = PrayerSlot.obligatoryEntries.count { dayLogs[it] != null }
        val onTime = PrayerSlot.obligatoryEntries.count { dayLogs[it] == PrayerLogStatus.ON_TIME }
        val hasMissed = PrayerSlot.obligatoryEntries.any { dayLogs[it] == PrayerLogStatus.MISSED }
        val streakAsOfSelected = if (isCompletedDay(dayLogs)) {
            countBackwardStreak(effectiveDate, byDate)
        } else {
            0
        }

        return SelectedDayStreakSummary(
            date = effectiveDate,
            isToday = false,
            streakDays = streakAsOfSelected,
            bestStreakDays = overallStreaks.bestStreakDays,
            prayedCount = prayed,
            loggedCount = logged,
            onTimeCount = onTime,
            hasExplicitMissed = hasMissed,
        )
    }

    fun computeMonthlyStreakSummary(
        entries: List<PrayerLogEntry>,
        todaySchedule: DailyPrayerTimes? = null,
        nowColombo: ZonedDateTime = timeEngine.getSriLankaNow(),
        persistedTrackingStartDate: LocalDate? = null,
    ): MonthlyStreakSummary {
        val today = nowColombo.toLocalDate()
        val currentMonth = YearMonth.from(today)
        val monthFirst = currentMonth.atDay(1)
        val overallStreaks = computeStreaks(entries, nowColombo, persistedTrackingStartDate)
        val monthlyReport = buildMonthlyReport(
            yearMonth = currentMonth,
            entries = entries,
            todaySchedule = todaySchedule,
            nowColombo = nowColombo,
            persistedTrackingStartDate = persistedTrackingStartDate,
        )

        val byDateMonth = groupLogsByDate(entries)
            .filterKeys { !it.isAfter(today) && !it.isBefore(monthFirst) }
        val todayLogs = byDateMonth[today].orEmpty()
        val todayMissed = PrayerSlot.obligatoryEntries.any { todayLogs[it] == PrayerLogStatus.MISSED }
        val monthlyCurrentStreak = when {
            todayMissed -> 0
            isCompletedDay(todayLogs) -> countBackwardStreak(today, byDateMonth)
            else -> countBackwardStreak(today.minusDays(1), byDateMonth)
        }
        val monthlyBestRun = computeBestCompletedRun(byDateMonth)
        val monthlyBestStreak = maxOf(monthlyCurrentStreak, monthlyBestRun)
        val summary = monthlyReport.summary
        val completionPct = (summary.completionRatePercent ?: 0.0)
            .roundToInt()
            .coerceIn(0, 100)

        return MonthlyStreakSummary(
            yearMonth = currentMonth,
            currentStreakDays = overallStreaks.currentStreakDays,
            bestStreakDays = overallStreaks.bestStreakDays,
            monthlyCurrentStreakDays = monthlyCurrentStreak,
            monthlyBestStreakDays = monthlyBestStreak,
            monthlyCompletedDays = summary.completedDays,
            monthlyPerfectDays = summary.perfectDays,
            monthlyPrayedCount = summary.prayedCount,
            monthlyEligibleCount = summary.eligibleOpportunities,
            monthlyOnTimeCount = summary.onTimeCount,
            monthlyCompletionPercent = completionPct,
            daysElapsedInMonth = today.dayOfMonth,
        )
    }

    fun buildWeeklyReport(
        weekAnchorDate: LocalDate,
        entries: List<PrayerLogEntry>,
        todaySchedule: DailyPrayerTimes?,
        nowColombo: ZonedDateTime = timeEngine.getSriLankaNow(),
        persistedTrackingStartDate: LocalDate? = null,
    ): WeeklyPrayerReport {
        val today = nowColombo.toLocalDate()
        val weekStart = weekAnchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)
        val byDate = groupLogsByDate(entries).filterKeys { !it.isAfter(today) }
        val trackingStart = resolveEffectiveTrackingStart(byDate, persistedTrackingStartDate, today)

        val daySummaries = (0..6).map { offset ->
            val date = weekStart.plusDays(offset.toLong())
            val logs = byDate[date].orEmpty()
            val slotStates = PrayerSlot.obligatoryEntries.associateWith { slot ->
                val sched = if (date == today) todaySchedule else null
                resolveDerivedSlotState(date, slot, logs[slot], sched, nowColombo)
            }
            WeeklyDaySummary(
                date = date,
                dayOfWeek = date.dayOfWeek,
                isToday = date == today,
                isFuture = date.isAfter(today),
                isBeforeTracking = trackingStart == null || date.isBefore(trackingStart),
                prayedCount = PrayerSlot.obligatoryEntries.count { logs[it]?.isPrayed == true },
                loggedCount = PrayerSlot.obligatoryEntries.count { logs[it] != null },
                slotStates = slotStates,
            )
        }

        val summary = computePeriodReport(
            startDate = weekStart,
            endDate = weekEnd,
            byDate = byDate,
            trackingStart = trackingStart,
            todaySchedule = todaySchedule,
            nowColombo = nowColombo,
        )

        return WeeklyPrayerReport(
            weekStart = weekStart,
            weekEnd = weekEnd,
            days = daySummaries,
            summary = summary,
            canStepNext = !weekStart.plusWeeks(1).isAfter(today),
        )
    }

    fun buildMonthlyReport(
        yearMonth: YearMonth,
        entries: List<PrayerLogEntry>,
        todaySchedule: DailyPrayerTimes?,
        nowColombo: ZonedDateTime = timeEngine.getSriLankaNow(),
        persistedTrackingStartDate: LocalDate? = null,
    ): MonthlyPrayerReport {
        val today = nowColombo.toLocalDate()
        val byDate = groupLogsByDate(entries).filterKeys { !it.isAfter(today) }
        val trackingStart = resolveEffectiveTrackingStart(byDate, persistedTrackingStartDate, today)

        val firstOfMonth = yearMonth.atDay(1)
        val leadingEmptyCells = firstOfMonth.dayOfWeek.value - 1 // Mon=0 .. Sun=6
        val daysInMonth = yearMonth.lengthOfMonth()

        val calendarDays = (1..daysInMonth).map { dayNum ->
            val date = yearMonth.atDay(dayNum)
            val logs = byDate[date].orEmpty()
            val heatmapState = resolveHeatmapState(date, today, logs, trackingStart)
            MonthlyCalendarDay(
                date = date,
                dayOfMonth = dayNum,
                isToday = date == today,
                isFuture = date.isAfter(today),
                isBeforeTracking = heatmapState == MonthlyDayHeatmapState.BEFORE_TRACKING,
                heatmapState = heatmapState,
                prayedCount = PrayerSlot.obligatoryEntries.count { logs[it]?.isPrayed == true },
                loggedCount = PrayerSlot.obligatoryEntries.count { logs[it] != null },
            )
        }

        val summary = computePeriodReport(
            startDate = yearMonth.atDay(1),
            endDate = yearMonth.atEndOfMonth(),
            byDate = byDate,
            trackingStart = trackingStart,
            todaySchedule = todaySchedule,
            nowColombo = nowColombo,
        )

        val currentMonth = YearMonth.from(today)
        return MonthlyPrayerReport(
            yearMonth = yearMonth,
            leadingEmptyCells = leadingEmptyCells,
            calendarDays = calendarDays,
            summary = summary,
            canStepNext = yearMonth.isBefore(currentMonth),
        )
    }

    fun resolveHeatmapState(
        date: LocalDate,
        today: LocalDate,
        dayLogs: Map<PrayerSlot, PrayerLogStatus>,
        trackingStart: LocalDate? = null,
    ): MonthlyDayHeatmapState {
        if (date.isAfter(today)) return MonthlyDayHeatmapState.FUTURE
        val statuses = PrayerSlot.obligatoryEntries.mapNotNull { dayLogs[it] }
        if (statuses.isEmpty()) {
            return if (trackingStart == null || date.isBefore(trackingStart)) {
                MonthlyDayHeatmapState.BEFORE_TRACKING
            } else {
                MonthlyDayHeatmapState.UNLOGGED
            }
        }
        if (statuses.any { it == PrayerLogStatus.MISSED }) return MonthlyDayHeatmapState.MISSED_RECORDED
        if (statuses.size == PrayerSlot.obligatoryEntries.size) {
            return if (statuses.all { it == PrayerLogStatus.ON_TIME }) {
                MonthlyDayHeatmapState.ALL_ON_TIME
            } else {
                MonthlyDayHeatmapState.ALL_PRAYED_WITH_QAZA
            }
        }
        return MonthlyDayHeatmapState.PARTIAL
    }

    private fun resolveEffectiveTrackingStart(
        byDate: Map<LocalDate, Map<PrayerSlot, PrayerLogStatus>>,
        persistedTrackingStartDate: LocalDate?,
        today: LocalDate,
    ): LocalDate? {
        val persisted = persistedTrackingStartDate?.takeIf { !it.isAfter(today) }
        val earliestLog = byDate.keys.minOrNull()
        return listOfNotNull(persisted, earliestLog).minOrNull()
    }

    private fun computePeriodReport(
        startDate: LocalDate,
        endDate: LocalDate,
        byDate: Map<LocalDate, Map<PrayerSlot, PrayerLogStatus>>,
        trackingStart: LocalDate?,
        todaySchedule: DailyPrayerTimes?,
        nowColombo: ZonedDateTime,
    ): PeriodPrayerReport {
        val today = nowColombo.toLocalDate()
        var eligible = 0
        var onTime = 0
        var late = 0
        var missed = 0
        var unlogged = 0
        var perfectDays = 0
        var completedDays = 0

        val slotEligible = mutableMapOf<PrayerSlot, Int>()
        val slotOnTime = mutableMapOf<PrayerSlot, Int>()
        val slotLate = mutableMapOf<PrayerSlot, Int>()
        val slotMissed = mutableMapOf<PrayerSlot, Int>()
        val slotUnlogged = mutableMapOf<PrayerSlot, Int>()

        if (trackingStart != null && !endDate.isBefore(trackingStart)) {
            val effectiveStart = maxOf(startDate, trackingStart)
            val effectiveEnd = minOf(endDate, today)
            var cursor = effectiveStart
            while (!cursor.isAfter(effectiveEnd)) {
                val logs = byDate[cursor].orEmpty()
                if (isCompletedDay(logs)) {
                    completedDays++
                    if (isPerfectOnTimeDay(logs)) perfectDays++
                }

                for (slot in PrayerSlot.obligatoryEntries) {
                    val slotEligibleToday = if (cursor == today) {
                        val sched = todaySchedule?.takeIf { it.date == timeEngine.dateStr(today) }
                        if (sched != null) {
                            isSlotLoggable(today, slot, sched, nowColombo)
                        } else {
                            // If today's timetable hasn't synced yet, count logged entries safely
                            logs[slot] != null
                        }
                    } else {
                        true
                    }

                    if (!slotEligibleToday) continue

                    eligible++
                    slotEligible[slot] = (slotEligible[slot] ?: 0) + 1
                    when (logs[slot]) {
                        PrayerLogStatus.ON_TIME -> {
                            onTime++
                            slotOnTime[slot] = (slotOnTime[slot] ?: 0) + 1
                        }
                        PrayerLogStatus.LATE -> {
                            late++
                            slotLate[slot] = (slotLate[slot] ?: 0) + 1
                        }
                        PrayerLogStatus.MISSED -> {
                            missed++
                            slotMissed[slot] = (slotMissed[slot] ?: 0) + 1
                        }
                        null -> {
                            unlogged++
                            slotUnlogged[slot] = (slotUnlogged[slot] ?: 0) + 1
                        }
                    }
                }
                cursor = cursor.plusDays(1)
            }
        }

        val perPrayer = PrayerSlot.obligatoryEntries.map { slot ->
            PrayerSlotBreakdown(
                slot = slot,
                eligibleCount = slotEligible[slot] ?: 0,
                onTimeCount = slotOnTime[slot] ?: 0,
                lateCount = slotLate[slot] ?: 0,
                missedCount = slotMissed[slot] ?: 0,
                unloggedCount = slotUnlogged[slot] ?: 0,
            )
        }

        return PeriodPrayerReport(
            startDate = startDate,
            endDate = endDate,
            eligibleOpportunities = eligible,
            onTimeCount = onTime,
            lateCount = late,
            missedCount = missed,
            unloggedCount = unlogged,
            perfectDays = perfectDays,
            completedDays = completedDays,
            perPrayer = perPrayer,
        )
    }

    private fun countBackwardStreak(
        startFrom: LocalDate,
        byDate: Map<LocalDate, Map<PrayerSlot, PrayerLogStatus>>,
    ): Int {
        var count = 0
        var cursor = startFrom
        while (true) {
            val dayLogs = byDate[cursor] ?: break
            if (!isCompletedDay(dayLogs)) break
            count++
            cursor = cursor.minusDays(1)
        }
        return count
    }

    private fun computeBestCompletedRun(
        byDate: Map<LocalDate, Map<PrayerSlot, PrayerLogStatus>>,
    ): Int {
        if (byDate.isEmpty()) return 0
        val completedDates = byDate.entries
            .filter { isCompletedDay(it.value) }
            .map { it.key }
            .sorted()
        if (completedDates.isEmpty()) return 0

        var best = 1
        var currentRun = 1
        for (i in 1 until completedDates.size) {
            if (completedDates[i] == completedDates[i - 1].plusDays(1)) {
                currentRun++
                if (currentRun > best) best = currentRun
            } else {
                currentRun = 1
            }
        }
        return best
    }

    private fun isCompletedDay(logs: Map<PrayerSlot, PrayerLogStatus>): Boolean =
        PrayerSlot.obligatoryEntries.all { logs[it]?.isPrayed == true }

    private fun isPerfectOnTimeDay(logs: Map<PrayerSlot, PrayerLogStatus>): Boolean =
        PrayerSlot.obligatoryEntries.all { logs[it] == PrayerLogStatus.ON_TIME }

    companion object {
        fun formatRatePercent(percent: Double?): String {
            if (percent == null || percent.isNaN() || percent.isInfinite()) return "—"
            val clamped = percent.coerceIn(0.0, 100.0)
            val roundedTenth = (clamped * 10.0).roundToInt() / 10.0
            return if (abs(roundedTenth - roundedTenth.toInt().toDouble()) < 0.05) {
                "${roundedTenth.toInt()}%"
            } else {
                String.format(Locale.US, "%.1f%%", roundedTenth)
            }
        }
    }
}
