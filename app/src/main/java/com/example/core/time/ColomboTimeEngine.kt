package com.example.core.time

import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.NextPrayerStatus
import com.example.domain.model.PrayerSlot
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class ColomboTimeEngine(
    private val clock: Clock = Clock.systemUTC(),
) {
    val sriLankaZone: ZoneId = ZoneId.of("Asia/Colombo")

    fun getSriLankaNow(): ZonedDateTime = Instant.now(clock).atZone(sriLankaZone)

    fun todayDate(): LocalDate = getSriLankaNow().toLocalDate()

    fun tomorrowDate(from: LocalDate = todayDate()): LocalDate = from.plusDays(1)

    fun todayDateStr(): String = todayDate().format(ISO_DATE_FORMATTER)

    fun dateStr(date: LocalDate): String = date.format(ISO_DATE_FORMATTER)

    fun expectedDaysInMonth(year: Int, month: Int): Int = YearMonth.of(year, month).lengthOfMonth()

    fun isWithinLastDaysOfMonth(now: ZonedDateTime = getSriLankaNow(), thresholdDays: Int = 5): Boolean {
        val date = now.toLocalDate()
        val lastDay = date.lengthOfMonth()
        return (lastDay - date.dayOfMonth) < thresholdDays
    }

    /**
     * Parses raw ACJU time strings like "04:52", "04:52:00", "4:52 AM", "18:14", "6:14 PM".
     */
    fun parsePrayerTime(raw: String): LocalTime? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // Try standard 24-hour HH:mm or HH:mm:ss
        runCatching { return LocalTime.parse(trimmed, DateTimeFormatter.ofPattern("H:mm[:ss]")) }

        // Try 12-hour h:mm a / hh:mm a
        val upper = trimmed.uppercase(Locale.US)
        for (pattern in listOf("h:mm a", "h:mma", "h:mm:ss a")) {
            runCatching {
                return LocalTime.parse(upper, DateTimeFormatter.ofPattern(pattern, Locale.US))
            }
        }
        return null
    }

    fun toZonedDateTime(date: LocalDate, rawTime: String): ZonedDateTime? {
        val localTime = parsePrayerTime(rawTime) ?: return null
        return ZonedDateTime.of(date, localTime, sriLankaZone)
    }

    fun computeTriggerInstant(
        date: LocalDate,
        rawTime: String,
        preAlertMinutes: Int,
    ): Instant? {
        val zdt = toZonedDateTime(date, rawTime) ?: return null
        return zdt.minusMinutes(preAlertMinutes.toLong()).toInstant()
    }

    /**
     * Determines the active upcoming prayer for Today, or rolls over to Tomorrow's real Fajr
     * after Isha has started/passed. Never reuses today's Fajr time as tomorrow's.
     */
    fun resolveNextPrayer(
        todaySchedule: DailyPrayerTimes?,
        tomorrowSchedule: DailyPrayerTimes?,
        now: ZonedDateTime = getSriLankaNow(),
    ): NextPrayerStatus? {
        if (todaySchedule == null) return null
        val today = todaySchedule.localDateOrNull() ?: now.toLocalDate()

        for (slot in PrayerSlot.entries) {
            val raw = todaySchedule.timeFor(slot)
            val target = toZonedDateTime(today, raw) ?: continue
            if (target.isAfter(now)) {
                val remaining = Duration.between(now, target).seconds.coerceAtLeast(0L)
                return NextPrayerStatus.UpcomingToday(
                    slot = slot,
                    rawTime = raw,
                    targetDateTime = target,
                    remainingSeconds = remaining,
                )
            }
        }

        // All 6 timings for today have passed (post-Isha) -> resolve tomorrow's real Fajr
        val tomorrow = today.plusDays(1)
        val tomorrowFajrRaw = tomorrowSchedule?.takeIf { it.date == dateStr(tomorrow) }?.fajr
        if (!tomorrowFajrRaw.isNullOrBlank()) {
            val target = toZonedDateTime(tomorrow, tomorrowFajrRaw)
            if (target != null) {
                val remaining = Duration.between(now, target).seconds.coerceAtLeast(0L)
                return NextPrayerStatus.TomorrowFajr(
                    tomorrowDate = tomorrow,
                    rawFajrTime = tomorrowFajrRaw,
                    targetDateTime = target,
                    remainingSeconds = remaining,
                )
            }
        }
        return NextPrayerStatus.TomorrowUnavailable(tomorrowDate = tomorrow)
    }

    fun isSlotPassed(
        schedule: DailyPrayerTimes,
        slot: PrayerSlot,
        now: ZonedDateTime = getSriLankaNow(),
    ): Boolean {
        val date = schedule.localDateOrNull() ?: return false
        val slotTime = toZonedDateTime(date, schedule.timeFor(slot)) ?: return false
        return !slotTime.isAfter(now)
    }

    /**
     * Computes the elapsed fraction (0f..1f) between the immediately preceding prayer/window
     * boundary and the upcoming prayer (e.g., Sunrise -> Dhuhr, or Isha -> Tomorrow Fajr).
     */
    fun computePrayerWindowProgress(
        todaySchedule: DailyPrayerTimes?,
        tomorrowSchedule: DailyPrayerTimes?,
        nextStatus: NextPrayerStatus?,
        now: ZonedDateTime = getSriLankaNow(),
    ): com.example.domain.model.PrayerWindowProgress? {
        if (todaySchedule == null || nextStatus == null) return null
        val today = todaySchedule.localDateOrNull() ?: now.toLocalDate()

        return when (nextStatus) {
            is NextPrayerStatus.UpcomingToday -> {
                val slots = PrayerSlot.entries
                val idx = slots.indexOf(nextStatus.slot)
                val (prevLabel, startZdt) = if (idx > 0) {
                    val prevSlot = slots[idx - 1]
                    val start = toZonedDateTime(today, todaySchedule.timeFor(prevSlot)) ?: return null
                    prevSlot.label to start
                } else {
                    // Before Fajr: approximate window from yesterday's Isha time (same clock time - 1 day)
                    val ishaTime = parsePrayerTime(todaySchedule.isha) ?: LocalTime.of(19, 15)
                    "Isha" to ZonedDateTime.of(today.minusDays(1), ishaTime, sriLankaZone)
                }
                val totalSec = Duration.between(startZdt, nextStatus.targetDateTime).seconds.coerceAtLeast(1L)
                val elapsedSec = Duration.between(startZdt, now).seconds.coerceIn(0L, totalSec)
                com.example.domain.model.PrayerWindowProgress(
                    previousLabel = prevLabel,
                    nextLabel = nextStatus.slot.label,
                    progress = (elapsedSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f),
                )
            }
            is NextPrayerStatus.TomorrowFajr -> {
                val startZdt = toZonedDateTime(today, todaySchedule.isha) ?: return null
                val totalSec = Duration.between(startZdt, nextStatus.targetDateTime).seconds.coerceAtLeast(1L)
                val elapsedSec = Duration.between(startZdt, now).seconds.coerceIn(0L, totalSec)
                com.example.domain.model.PrayerWindowProgress(
                    previousLabel = "Isha",
                    nextLabel = "Fajr",
                    progress = (elapsedSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f),
                )
            }
            is NextPrayerStatus.TomorrowUnavailable -> null
        }
    }

    companion object {
        val ISO_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    }
}
