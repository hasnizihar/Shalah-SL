package com.example.feature.widget

import com.example.core.common.PrayerFormatter
import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.NextPrayerStatus
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import com.example.domain.model.UserPrefs
import java.time.ZonedDateTime

data class WidgetSlotItem(
    val slot: PrayerSlot,
    val formattedTime: String,
    val isActive: Boolean,
    val isPassed: Boolean,
)

data class SalahSlWidgetSnapshot(
    val locationLabel: String,
    val dateLabel: String,
    val hijriFooterLabel: String,
    val windowProgressPercent: Int,
    val heroCaption: String,
    val heroPrayerName: String,
    val heroTime: String,
    val heroRemaining: String,
    val slots: List<WidgetSlotItem>,
)

class SalahSlWidgetSnapshotBuilder(
    private val timeEngine: ColomboTimeEngine = ColomboTimeEngine(),
    private val formatter: PrayerFormatter = PrayerFormatter(timeEngine),
) {
    private val fivePrayers = listOf(
        PrayerSlot.FAJR,
        PrayerSlot.DHUHR,
        PrayerSlot.ASR,
        PrayerSlot.MAGHRIB,
        PrayerSlot.ISHA,
    )

    fun build(
        prefs: UserPrefs,
        todaySchedule: DailyPrayerTimes?,
        tomorrowSchedule: DailyPrayerTimes?,
        now: ZonedDateTime = timeEngine.getSriLankaNow(),
    ): SalahSlWidgetSnapshot {
        val dateLabel = formatter.formatShortDate(now.toLocalDate())
        val cleanName = prefs.displayLocationName
        val locationLabel = prefs.resolutionBadge?.let { "$cleanName · $it" } ?: cleanName
        val hijriFooter = if (prefs.showHijriDate) {
            formatter.formatHijriDate(
                date = now.toLocalDate(),
                offsetDays = prefs.hijriOffsetDays,
                includeYear = false,
            ).ifBlank { "ACJU · SLT" }
        } else {
            "ACJU · SLT"
        }

        if (todaySchedule == null) {
            return SalahSlWidgetSnapshot(
                locationLabel = locationLabel,
                dateLabel = dateLabel,
                hijriFooterLabel = hijriFooter,
                windowProgressPercent = 0,
                heroCaption = "OFFLINE CACHE EMPTY",
                heroPrayerName = "Open SalahSL",
                heroTime = "--:--",
                heroRemaining = "Tap to sync",
                slots = fivePrayers.map { slot ->
                    WidgetSlotItem(slot = slot, formattedTime = "--:--", isActive = false, isPassed = false)
                },
            )
        }

        val next = timeEngine.resolveNextPrayer(todaySchedule, tomorrowSchedule, now)
        val windowProgress = timeEngine.computePrayerWindowProgress(todaySchedule, tomorrowSchedule, next, now)
        val progressPercent = ((windowProgress?.progress ?: 0f) * 100f).toInt().coerceIn(0, 100)
        val activeSlot = (next as? NextPrayerStatus.UpcomingToday)?.slot

        val (caption, name, time, remaining) = when (next) {
            is NextPrayerStatus.UpcomingToday -> {
                val cap = if (next.slot == PrayerSlot.SUNRISE) "FAJR ENDS AT" else "UPCOMING"
                Quad(
                    cap,
                    next.slot.label,
                    formatter.formatTime(next.rawTime, prefs.timeFormat),
                    "in ${formatter.formatCountdownHuman(next.remainingSeconds)}",
                )
            }
            is NextPrayerStatus.TomorrowFajr -> Quad(
                "TOMORROW (${formatter.formatShortDate(next.tomorrowDate)})",
                "Fajr",
                formatter.formatTime(next.rawFajrTime, prefs.timeFormat),
                "in ${formatter.formatCountdownHuman(next.remainingSeconds)}",
            )
            is NextPrayerStatus.TomorrowUnavailable, null -> Quad(
                "TODAY'S PRAYERS COMPLETE",
                "Tomorrow",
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
            hijriFooterLabel = hijriFooter,
            windowProgressPercent = progressPercent,
            heroCaption = caption,
            heroPrayerName = name,
            heroTime = time,
            heroRemaining = remaining,
            slots = stripSlots,
        )
    }

    private fun formatCompactStripTime(raw: String, format: TimeFormat): String {
        val full = formatter.formatTime(raw, format)
        // Keep 5-column widget strip ultra-crisp (e.g. "5:02a" / "12:08p" in 12h, "05:02" in 24h)
        return when (format) {
            TimeFormat.H24 -> full
            TimeFormat.H12 -> full.replace(" AM", "a").replace(" PM", "p")
        }
    }

    private data class Quad(
        val caption: String,
        val name: String,
        val time: String,
        val remaining: String,
    )
}
