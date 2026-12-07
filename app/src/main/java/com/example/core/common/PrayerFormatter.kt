package com.example.core.common

import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class PrayerFormatter(
    private val timeEngine: ColomboTimeEngine = ColomboTimeEngine(),
) {
    private val format12h = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val format24h = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val clock12h = DateTimeFormatter.ofPattern("h:mm:ss a", Locale.US)
    private val clock24h = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
    private val fullDateFmt = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.US)
    private val shortDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
    private val monthYearFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
    private val weekdayShortFmt = DateTimeFormatter.ofPattern("EEE", Locale.US)

    fun formatTime(rawTime: String, format: TimeFormat): String {
        val parsed = timeEngine.parsePrayerTime(rawTime) ?: return rawTime
        return when (format) {
            TimeFormat.H12 -> parsed.format(format12h)
            TimeFormat.H24 -> parsed.format(format24h)
        }
    }

    fun formatCompactTableTime(rawTime: String, format: TimeFormat): String {
        val parsed = timeEngine.parsePrayerTime(rawTime) ?: return rawTime
        return when (format) {
            TimeFormat.H12 -> parsed.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
            TimeFormat.H24 -> parsed.format(format24h)
        }
    }

    fun formatLiveClock(now: ZonedDateTime, format: TimeFormat): String {
        return when (format) {
            TimeFormat.H12 -> now.format(clock12h)
            TimeFormat.H24 -> now.format(clock24h)
        }
    }

    fun formatFullDate(date: LocalDate): String = date.format(fullDateFmt)

    fun formatShortDate(date: LocalDate): String = date.format(shortDateFmt)

    fun formatMonthYear(year: Int, month: Int): String =
        LocalDate.of(year, month, 1).format(monthYearFmt)

    fun formatWeekdayShort(date: LocalDate): String = date.format(weekdayShortFmt)

    fun formatCountdown(remainingSeconds: Long): String {
        val safe = remainingSeconds.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun formatCountdownHuman(remainingSeconds: Long): String {
        val safe = remainingSeconds.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    fun formatDailyPrayerTimesText(
        locationName: String,
        districtBadge: String?,
        schedule: DailyPrayerTimes,
        format: TimeFormat,
    ): String {
        val dateObj = schedule.localDateOrNull()
        val dateLabel = dateObj?.let { formatFullDate(it) } ?: schedule.date
        val headerLocation = if (!districtBadge.isNullOrBlank()) {
            "$locationName ($districtBadge)"
        } else {
            locationName
        }

        val lines = buildList {
            add("SalahSL · $headerLocation")
            add(dateLabel)
            add("")
            for (slot in PrayerSlot.entries) {
                val paddedLabel = slot.label.padEnd(8, ' ')
                add("$paddedLabel ${formatTime(schedule.timeFor(slot), format)}")
            }
            add("")
            add("Source: All Ceylon Jamiyyathul Ulama (ACJU)")
        }
        return lines.joinToString("\n")
    }

    fun formatRelativeSyncAge(lastSyncedAtMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
        if (lastSyncedAtMs == null || lastSyncedAtMs <= 0L) return "Not synced yet"
        val diffMs = (nowMs - lastSyncedAtMs).coerceAtLeast(0L)
        val minutes = diffMs / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L
        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days == 1L -> "Yesterday"
            else -> "${days}d ago"
        }
    }
}
