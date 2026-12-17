package com.example.feature.widget

import com.example.core.common.PrayerFormatter
import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.NextPrayerStatus
import com.example.domain.model.PrayerLogEntry
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import com.example.domain.model.UserPrefs
import com.example.domain.usecase.TrackerAnalyticsEngine
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class WidgetSlotItem(
    val slot: PrayerSlot,
    val formattedTime: String,
    val isActive: Boolean,
    val isPassed: Boolean,
)

data class SalahSlWidgetSnapshot(
    val locationLabel: String,
    val dateLabel: String,
    val windowProgressPercent: Int,
    val heroCaption: String,
    val heroPrayerName: String,
    val heroTime: String,
    val heroRemaining: String,
    val slots: List<WidgetSlotItem>,
    val currentStreakDays: Int,
    val bestStreakDays: Int,
    val monthlyCurrentStreakDays: Int,
    val monthlyBestStreakDays: Int,
    val monthlyCompletedDays: Int,
    val monthlyPerfectDays: Int,
    val daysElapsedInMonth: Int,
    val monthlyPrayedCount: Int,
    val monthlyEligibleCount: Int,
    val monthlyOnTimeCount: Int,
    val monthlyCompletionPercent: Int,
    val monthShortLabel: String,
    val monthYearLabel: String,
    val streakSummaryLabel: String,
    val monthlyProgressLabel: String,
    val streakCardValue: String,
    val streakCardSub: String,
    val monthStreakCaption: String,
    val monthStreakValue: String,
    val monthStreakSub: String,
    val monthlyBreakdownLabel: String,
)

class SalahSlWidgetSnapshotBuilder(
    private val timeEngine: ColomboTimeEngine = ColomboTimeEngine(),
    private val formatter: PrayerFormatter = PrayerFormatter(timeEngine),
    private val analyticsEngine: TrackerAnalyticsEngine = TrackerAnalyticsEngine(timeEngine),
) {
    private val fivePrayers = listOf(
        PrayerSlot.FAJR,
        PrayerSlot.DHUHR,
        PrayerSlot.ASR,
        PrayerSlot.MAGHRIB,
        PrayerSlot.ISHA,
    )

    private val shortMonthFmt = DateTimeFormatter.ofPattern("MMM", Locale.US)

    fun build(
        prefs: UserPrefs,
        todaySchedule: DailyPrayerTimes?,
        tomorrowSchedule: DailyPrayerTimes?,
        now: ZonedDateTime = timeEngine.getSriLankaNow(),
        isTodayAllPrayed: Boolean = false,
        allPrayerLogs: List<PrayerLogEntry> = emptyList(),
        trackingStartDate: LocalDate? = null,
    ): SalahSlWidgetSnapshot {
        val today = now.toLocalDate()
        val dateLabel = formatter.formatShortDate(today)
        val cleanName = prefs.displayLocationName
        val locationLabel = prefs.resolutionBadge?.let { "$cleanName · $it" } ?: cleanName

        val monthlySummary = analyticsEngine.computeMonthlyStreakSummary(
            entries = allPrayerLogs,
            todaySchedule = todaySchedule,
            nowColombo = now,
            persistedTrackingStartDate = trackingStartDate,
        )
        val monthShortLabel = today.format(shortMonthFmt)
        val monthYearLabel = formatter.formatMonthYear(today.year, today.monthValue)
        val monthUpper = monthShortLabel.uppercase(Locale.US)

        val streakSummaryLabel = when {
            monthlySummary.monthlyCurrentStreakDays > 0 ->
                "Streak ${monthlySummary.currentStreakDays}d · $monthShortLabel ${monthlySummary.monthlyCurrentStreakDays}d"
            monthlySummary.monthlyBestStreakDays > 0 ->
                "Streak 0d · $monthShortLabel best ${monthlySummary.monthlyBestStreakDays}d"
            else ->
                "Streak 0d · $monthShortLabel 0d"
        }
        val monthlyProgressLabel = if (monthlySummary.monthlyEligibleCount > 0) {
            "${monthlySummary.monthlyPrayedCount}/${monthlySummary.monthlyEligibleCount} · ${monthlySummary.monthlyCompletionPercent}%"
        } else {
            "0/0 · 0%"
        }
        val streakCardValue = formatDays(monthlySummary.currentStreakDays)
        val streakCardSub = "Best ${monthlySummary.bestStreakDays}d"
        val (monthStreakCaption, monthStreakValue, monthStreakSub) = if (
            monthlySummary.monthlyCurrentStreakDays == 0 && monthlySummary.monthlyBestStreakDays > 0
        ) {
            Triple(
                "$monthUpper BEST",
                formatDays(monthlySummary.monthlyBestStreakDays),
                "${monthlySummary.monthlyCompletedDays}/${monthlySummary.daysElapsedInMonth}d completed",
            )
        } else {
            Triple(
                "$monthUpper STREAK",
                formatDays(monthlySummary.monthlyCurrentStreakDays),
                "Best ${monthlySummary.monthlyBestStreakDays}d · ${monthlySummary.monthlyCompletedDays}/${monthlySummary.daysElapsedInMonth}d",
            )
        }
        val monthlyBreakdownLabel = if (monthlySummary.monthlyPrayedCount > 0) {
            val qaza = (monthlySummary.monthlyPrayedCount - monthlySummary.monthlyOnTimeCount).coerceAtLeast(0)
            "${monthlySummary.monthlyOnTimeCount} On Time · $qaza Qaza · ${monthlySummary.monthlyCompletedDays}/${monthlySummary.daysElapsedInMonth}d"
        } else {
            "Tap to open Daily Muhasabah"
        }

        if (todaySchedule == null) {
            return SalahSlWidgetSnapshot(
                locationLabel = locationLabel,
                dateLabel = dateLabel,
                windowProgressPercent = 0,
                heroCaption = "OFFLINE CACHE EMPTY",
                heroPrayerName = "Open SalahSL",
                heroTime = "--:--",
                heroRemaining = "Tap to sync",
                slots = fivePrayers.map { slot ->
                    WidgetSlotItem(slot = slot, formattedTime = "--:--", isActive = false, isPassed = false)
                },
                currentStreakDays = monthlySummary.currentStreakDays,
                bestStreakDays = monthlySummary.bestStreakDays,
                monthlyCurrentStreakDays = monthlySummary.monthlyCurrentStreakDays,
                monthlyBestStreakDays = monthlySummary.monthlyBestStreakDays,
                monthlyCompletedDays = monthlySummary.monthlyCompletedDays,
                monthlyPerfectDays = monthlySummary.monthlyPerfectDays,
                daysElapsedInMonth = monthlySummary.daysElapsedInMonth,
                monthlyPrayedCount = monthlySummary.monthlyPrayedCount,
                monthlyEligibleCount = monthlySummary.monthlyEligibleCount,
                monthlyOnTimeCount = monthlySummary.monthlyOnTimeCount,
                monthlyCompletionPercent = monthlySummary.monthlyCompletionPercent,
                monthShortLabel = monthShortLabel,
                monthYearLabel = monthYearLabel,
                streakSummaryLabel = streakSummaryLabel,
                monthlyProgressLabel = monthlyProgressLabel,
                streakCardValue = streakCardValue,
                streakCardSub = streakCardSub,
                monthStreakCaption = monthStreakCaption,
                monthStreakValue = monthStreakValue,
                monthStreakSub = monthStreakSub,
                monthlyBreakdownLabel = monthlyBreakdownLabel,
            )
        }

        val next = timeEngine.resolveNextPrayer(todaySchedule, tomorrowSchedule, now)
        val windowProgress = timeEngine.computePrayerWindowProgress(todaySchedule, tomorrowSchedule, next, now)
        val progressPercent = ((windowProgress?.progress ?: 0f) * 100f).toInt().coerceIn(0, 100)
        val activeSlot = (next as? NextPrayerStatus.UpcomingToday)?.slot

        val todayLogsAllPrayed = isTodayAllPrayed || (
            allPrayerLogs.isNotEmpty() && PrayerSlot.obligatoryEntries.all { slot ->
                val dateKey = timeEngine.dateStr(today)
                allPrayerLogs.any { it.date == dateKey && it.slot == slot && it.status.isPrayed }
            }
        )

        val (caption, name, time, remaining) = when (next) {
            is NextPrayerStatus.UpcomingToday -> Quad(
                "NEXT SALAH",
                next.slot.label,
                formatter.formatTime(next.rawTime, prefs.timeFormat),
                "in ${formatter.formatCountdownHuman(next.remainingSeconds)}",
            )
            is NextPrayerStatus.TomorrowFajr -> Quad(
                "TOMORROW (${formatter.formatShortDate(next.tomorrowDate)})",
                "Fajr",
                formatter.formatTime(next.rawFajrTime, prefs.timeFormat),
                "in ${formatter.formatCountdownHuman(next.remainingSeconds)}",
            )
            is NextPrayerStatus.TomorrowUnavailable, null -> Quad(
                if (todayLogsAllPrayed) "ALHAMDULILLAH · COMPLETE" else "ISHA · CHECK MUHASABAH",
                if (todayLogsAllPrayed) "All 5 Prayed" else "Tomorrow's Fajr",
                "--:--",
                "Open to sync",
            )
        }

        val stripFormat = prefs.timeFormat
        val stripSlots = fivePrayers.map { slot ->
            val raw = todaySchedule.timeFor(slot)
            val compactTime = formatCompactStripTime(raw, stripFormat)
            WidgetSlotItem(
                slot = slot,
                formattedTime = compactTime,
                isActive = slot == activeSlot,
                isPassed = timeEngine.isSlotPassed(todaySchedule, slot, now),
            )
        }

        return SalahSlWidgetSnapshot(
            locationLabel = locationLabel,
            dateLabel = dateLabel,
            windowProgressPercent = progressPercent,
            heroCaption = caption,
            heroPrayerName = name,
            heroTime = time,
            heroRemaining = remaining,
            slots = stripSlots,
            currentStreakDays = monthlySummary.currentStreakDays,
            bestStreakDays = monthlySummary.bestStreakDays,
            monthlyCurrentStreakDays = monthlySummary.monthlyCurrentStreakDays,
            monthlyBestStreakDays = monthlySummary.monthlyBestStreakDays,
            monthlyCompletedDays = monthlySummary.monthlyCompletedDays,
            monthlyPerfectDays = monthlySummary.monthlyPerfectDays,
            daysElapsedInMonth = monthlySummary.daysElapsedInMonth,
            monthlyPrayedCount = monthlySummary.monthlyPrayedCount,
            monthlyEligibleCount = monthlySummary.monthlyEligibleCount,
            monthlyOnTimeCount = monthlySummary.monthlyOnTimeCount,
            monthlyCompletionPercent = monthlySummary.monthlyCompletionPercent,
            monthShortLabel = monthShortLabel,
            monthYearLabel = monthYearLabel,
            streakSummaryLabel = streakSummaryLabel,
            monthlyProgressLabel = monthlyProgressLabel,
            streakCardValue = streakCardValue,
            streakCardSub = streakCardSub,
            monthStreakCaption = monthStreakCaption,
            monthStreakValue = monthStreakValue,
            monthStreakSub = monthStreakSub,
            monthlyBreakdownLabel = monthlyBreakdownLabel,
        )
    }

    private fun formatDays(count: Int): String = if (count == 1) "1 day" else "$count days"

    private fun formatCompactStripTime(raw: String, format: TimeFormat): String {
        val full = formatter.formatTime(raw, format)
        // Keep 5-column widget strip crisp and legible (e.g. "5:02 am" / "12:08 pm" in 12h, "05:02" in 24h)
        return when (format) {
            TimeFormat.H24 -> full
            TimeFormat.H12 -> full.replace(" AM", " am").replace(" PM", " pm")
        }
    }

    private data class Quad(
        val caption: String,
        val name: String,
        val time: String,
        val remaining: String,
    )
}
