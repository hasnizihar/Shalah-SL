package com.example.domain.usecase

import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes

/**
 * Validates downloaded ACJU daily prayer schedule rows before saving them to Room.
 * Rejects blank slugs, malformed dates, unparseable prayer timestamps, or out-of-order times.
 */
class DailyScheduleValidator(
    private val timeEngine: ColomboTimeEngine = ColomboTimeEngine(),
) {
    fun isValid(day: DailyPrayerTimes): Boolean {
        if (day.slug.isBlank()) return false
        val parsedDate = day.localDateOrNull() ?: return false
        if (parsedDate.year != day.year || parsedDate.monthValue != day.month) return false

        val fajr = timeEngine.parsePrayerTime(day.fajr) ?: return false
        val sunrise = timeEngine.parsePrayerTime(day.sunrise) ?: return false
        val dhuhr = timeEngine.parsePrayerTime(day.dhuhr) ?: return false
        val asr = timeEngine.parsePrayerTime(day.asr) ?: return false
        val maghrib = timeEngine.parsePrayerTime(day.maghrib) ?: return false
        val isha = timeEngine.parsePrayerTime(day.isha) ?: return false

        return fajr.isBefore(sunrise) &&
            sunrise.isBefore(dhuhr) &&
            dhuhr.isBefore(asr) &&
            asr.isBefore(maghrib) &&
            maghrib.isBefore(isha)
    }

    fun filterValid(days: List<DailyPrayerTimes>): List<DailyPrayerTimes> =
        days.filter(::isValid).distinctBy { "${it.slug}|${it.date}" }
}
