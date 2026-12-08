package com.example.domain.usecase

import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.MonthSyncMetadata

data class YearCoverageReport(
    val monthMetadata: List<MonthSyncMetadata>,
    val completeMonths: List<Int>,
    val incompleteMonths: List<Int>,
    val missingPdfMonths: List<Int>,
    val totalUniqueDays: Int,
)

class YearSyncValidator(
    private val timeEngine: ColomboTimeEngine = ColomboTimeEngine(),
    private val scheduleValidator: DailyScheduleValidator = DailyScheduleValidator(timeEngine),
) {
    /**
     * Validates a full-year or multi-month API response per calendar month.
     * Never assumes HTTP 200 returned every requested date, valid times, or a verified PDF URL.
     */
    fun validateYearPayload(
        slug: String,
        year: Int,
        days: List<DailyPrayerTimes>,
        sourcePdfUrl: String?,
        syncedAtMs: Long,
        existingMetadataByMonth: Map<Int, MonthSyncMetadata> = emptyMap(),
    ): YearCoverageReport {
        val validYearDays = scheduleValidator.filterValid(days)
            .filter { it.year == year && it.month in 1..12 }
            .distinctBy { it.date }

        val grouped = validYearDays.groupBy { it.month }
        val metadataList = mutableListOf<MonthSyncMetadata>()
        val complete = mutableListOf<Int>()
        val incomplete = mutableListOf<Int>()
        val missingPdf = mutableListOf<Int>()

        for (month in 1..12) {
            val monthDays = grouped[month].orEmpty()
            val expected = timeEngine.expectedDaysInMonth(year, month)
            val isComplete = monthDays.size >= expected
            val existingPdf = existingMetadataByMonth[month]?.sourcePdfUrl
            val resolvedPdf = sourcePdfUrl ?: existingPdf

            if (monthDays.isNotEmpty()) {
                metadataList.add(
                    MonthSyncMetadata(
                        slug = slug,
                        year = year,
                        month = month,
                        sourcePdfUrl = resolvedPdf,
                        dayCount = monthDays.size,
                        expectedDays = expected,
                        isComplete = isComplete,
                        lastSyncedAt = syncedAtMs,
                    ),
                )
            }
            if (isComplete) {
                complete.add(month)
            } else {
                incomplete.add(month)
            }
            if (resolvedPdf.isNullOrBlank()) {
                missingPdf.add(month)
            }
        }

        return YearCoverageReport(
            monthMetadata = metadataList,
            completeMonths = complete,
            incompleteMonths = incomplete,
            missingPdfMonths = missingPdf,
            totalUniqueDays = validYearDays.size,
        )
    }
}
