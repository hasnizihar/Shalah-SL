package com.example.domain.usecase

import com.example.domain.model.DailyPrayerTimes
import java.time.LocalDate
import java.time.YearMonth

/**
 * Projects ACJU annual prayer schedules perpetually across any calendar year.
 * ACJU Sri Lanka prayer schedules are fixed to calendar month/day (Jan 1 – Dec 31),
 * so once a calendar day is cached for any year, it repeats seamlessly for past and future years.
 */
object PerpetualScheduleProjector {

    fun projectToDate(source: DailyPrayerTimes, targetDate: LocalDate): DailyPrayerTimes {
        return source.copy(
            date = targetDate.toString(),
            year = targetDate.year,
            month = targetDate.monthValue,
        )
    }

    /**
     * Resolves prayer times for [targetDate] from [monthRows] cached for the same calendar month
     * (across any year). Prefers an exact year match, then the newest cached year for that
     * day-of-month, and falls back to Feb 28 for leap-day Feb 29 if day 29 isn't cached.
     */
    fun resolveDayForDate(
        monthRows: List<DailyPrayerTimes>,
        targetDate: LocalDate,
    ): DailyPrayerTimes? {
        if (monthRows.isEmpty()) return null
        val parsed = monthRows.mapNotNull { row ->
            row.localDateOrNull()?.let { date -> date to row }
        }.filter { (date, _) -> date.monthValue == targetDate.monthValue }

        if (parsed.isEmpty()) return null

        val targetDay = targetDate.dayOfMonth
        val exactYearMatch = parsed.firstOrNull { (d, _) ->
            d.year == targetDate.year && d.dayOfMonth == targetDay
        }?.second
        if (exactYearMatch != null) return projectToDate(exactYearMatch, targetDate)

        val sameDayNewestYear = parsed
            .filter { (d, _) -> d.dayOfMonth == targetDay }
            .maxByOrNull { (d, _) -> d.year }
            ?.second
        if (sameDayNewestYear != null) return projectToDate(sameDayNewestYear, targetDate)

        // Leap year Feb 29 fallback -> reuse Feb 28 times projected onto Feb 29
        if (targetDate.monthValue == 2 && targetDay == 29) {
            val feb28 = parsed
                .filter { (d, _) -> d.dayOfMonth == 28 }
                .maxByOrNull { (d, _) -> d.year }
                ?.second
            if (feb28 != null) return projectToDate(feb28, targetDate)
        }

        return null
    }

    /**
     * Projects cached rows for [month] onto every calendar day of [targetYear]/[month].
     * Handles leap-year Feb 29 fallback and trims Feb 29 on non-leap years automatically.
     */
    fun projectMonthForYear(
        monthRows: List<DailyPrayerTimes>,
        targetYear: Int,
        month: Int,
    ): List<DailyPrayerTimes> {
        if (monthRows.isEmpty()) return emptyList()
        val expectedDays = YearMonth.of(targetYear, month).lengthOfMonth()
        val result = ArrayList<DailyPrayerTimes>(expectedDays)
        for (day in 1..expectedDays) {
            val targetDate = LocalDate.of(targetYear, month, day)
            val projected = resolveDayForDate(monthRows, targetDate)
            if (projected != null) {
                result.add(projected)
            }
        }
        return result
    }
}
