package com.example.domain.model

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

enum class PrayerSlot(
    val key: String,
    val label: String,
    val isObligatory: Boolean = true,
) {
    FAJR("fajr", "Fajr", true),
    SUNRISE("sunrise", "Sunrise", false),
    DHUHR("dhuhr", "Dhuhr", true),
    ASR("asr", "Asr", true),
    MAGHRIB("maghrib", "Maghrib", true),
    ISHA("isha", "Isha", true);

    companion object {
        val obligatoryEntries: List<PrayerSlot> = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)

        fun fromKey(key: String): PrayerSlot? = entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
    }
}

enum class TimeFormat(val wireValue: String, val label: String) {
    H12("12h", "12h"),
    H24("24h", "24h");

    companion object {
        fun fromWire(value: String?): TimeFormat = if (value == "24h") H24 else H12
    }
}

enum class ThemeMode(val wireValue: String, val label: String) {
    DARK("dark", "Dark"),
    SYSTEM("system", "System"),
    LIGHT("light", "Light");

    companion object {
        fun fromWire(value: String?): ThemeMode = entries.firstOrNull { it.wireValue == value } ?: DARK
    }
}

enum class NotificationSoundStyle(val wireValue: String, val label: String) {
    DEFAULT("default", "Default Tone"),
    ATHAN("athan", "Adhan"),
    SILENT("silent", "Silent");

    companion object {
        fun fromWire(value: String?): NotificationSoundStyle =
            entries.firstOrNull { it.wireValue == value } ?: DEFAULT
    }
}

enum class PrayerLogStatus(
    val wireValue: String,
    val label: String,
    val shortLabel: String,
) {
    ON_TIME("on_time", "On Time (Jamath)", "Jamath"),
    LATE("late", "Late (Qaza)", "Qaza"),
    MISSED("missed", "Missed", "Missed");

    val isPrayed: Boolean
        get() = this == ON_TIME || this == LATE

    companion object {
        fun fromWire(value: String?): PrayerLogStatus? =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) }
    }
}

enum class DerivedPrayerSlotState {
    UPCOMING,
    UNLOGGED,
    ON_TIME,
    LATE,
    MISSED,
}

data class PrayerLogEntry(
    val date: String, // YYYY-MM-DD
    val slot: PrayerSlot,
    val status: PrayerLogStatus,
    val updatedAtEpochMs: Long = 0L,
)

data class DailyPrayerTimes(
    val slug: String,
    val date: String, // YYYY-MM-DD
    val year: Int,
    val month: Int,
    val fajr: String,
    val sunrise: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String,
) {
    fun timeFor(slot: PrayerSlot): String = when (slot) {
        PrayerSlot.FAJR -> fajr
        PrayerSlot.SUNRISE -> sunrise
        PrayerSlot.DHUHR -> dhuhr
        PrayerSlot.ASR -> asr
        PrayerSlot.MAGHRIB -> maghrib
        PrayerSlot.ISHA -> isha
    }

    fun localDateOrNull(): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()
}

data class AcjuLocation(
    val slug: String,
    val name: String,
    val districts: List<String>,
    val cities: List<String> = emptyList(),
    val fetchedAt: Long = 0L,
) {
    val displayName: String
        get() = normalizeLocationTitle(name)

    val subtitle: String
        get() = districts.map { normalizeLocationTitle(it) }.joinToString(" · ").ifBlank { normalizeLocationTitle(slug) }

    fun matchesQuery(rawQuery: String): Boolean {
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) return true
        return name.lowercase().contains(q) ||
            displayName.lowercase().contains(q) ||
            slug.lowercase().contains(q) ||
            districts.any { it.lowercase().contains(q) } ||
            cities.any { it.lowercase().contains(q) }
    }
}

data class LocationResolution(
    val slug: String,
    val locationName: String,
    val district: String?,
    val dsDivision: String?,
) {
    val displayLocationName: String
        get() = normalizeLocationTitle(locationName)

    val badgeLabel: String?
        get() = listOfNotNull(
            dsDivision?.takeIf { it.isNotBlank() }?.let(::normalizeLocationTitle),
            district?.takeIf { it.isNotBlank() && !it.equals(dsDivision, ignoreCase = true) }?.let(::normalizeLocationTitle),
        ).joinToString(", ").takeIf { it.isNotBlank() }
}

/**
 * Normalizes API/slug district strings like "Batticaloa-ampara" or "nuwara-eliya" into
 * crisp Title Case with proper en-dashes for compound ACJU zones (e.g. "Batticaloa–Ampara").
 */
fun normalizeLocationTitle(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return trimmed
    // Split on hyphen/en-dash/em-dash while preserving compound zone en-dash
    val dashParts = trimmed.split(Regex("\\s*[–—-]\\s*"))
    val normalizedParts = dashParts.map { part ->
        part.split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" ") { word ->
            word.lowercase().replaceFirstChar { ch -> ch.titlecase() }
        }
    }.filter { it.isNotBlank() }
    return normalizedParts.joinToString("–")
}

data class MonthSyncMetadata(
    val slug: String,
    val year: Int,
    val month: Int,
    val sourcePdfUrl: String?,
    val dayCount: Int,
    val expectedDays: Int,
    val isComplete: Boolean,
    val lastSyncedAt: Long,
)

data class NotificationPrefs(
    val masterEnabled: Boolean = false,
    val enabledSlots: Set<PrayerSlot> = setOf(
        PrayerSlot.FAJR,
        PrayerSlot.DHUHR,
        PrayerSlot.ASR,
        PrayerSlot.MAGHRIB,
        PrayerSlot.ISHA,
    ),
    val preAlertMinutes: Int = 0, // 0, 5, 15, 30
    val soundStyle: NotificationSoundStyle = NotificationSoundStyle.DEFAULT,
    val postIshaReminderEnabled: Boolean = false,
    val postIshaReminderDelayMinutes: Int = DEFAULT_POST_ISHA_DELAY_MINUTES,
) {
    val activeObligatorySlots: Set<PrayerSlot>
        get() = enabledSlots.filterTo(mutableSetOf()) { it.isObligatory }

    val hasAnyAlarmFeatureEnabled: Boolean
        get() = (masterEnabled && activeObligatorySlots.isNotEmpty()) || postIshaReminderEnabled

    fun isSlotEnabled(slot: PrayerSlot): Boolean = masterEnabled && slot.isObligatory && slot in enabledSlots

    companion object {
        const val DEFAULT_POST_ISHA_DELAY_MINUTES = 30
        val SUPPORTED_POST_ISHA_DELAYS = listOf(15, 30, 45, 60)

        fun normalizePostIshaDelay(minutes: Int): Int =
            if (minutes in SUPPORTED_POST_ISHA_DELAYS) minutes else DEFAULT_POST_ISHA_DELAY_MINUTES
    }
}

data class UserPrefs(
    val slug: String = DEFAULT_LOCATION_SLUG,
    val locationName: String = DEFAULT_LOCATION_NAME,
    val resolvedDistrict: String? = null,
    val resolvedDsDivision: String? = null,
    val isGpsResolved: Boolean = false,
    val timeFormat: TimeFormat = TimeFormat.H12,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val hasPromptedInitialGps: Boolean = false,
    val notificationPrefs: NotificationPrefs = NotificationPrefs(),
    val rateLimitBackoffUntilMs: Long = 0L,
) {
    val displayLocationName: String
        get() = normalizeLocationTitle(locationName)

    val resolutionBadge: String?
        get() = listOfNotNull(
            resolvedDsDivision?.takeIf { it.isNotBlank() }?.let(::normalizeLocationTitle),
            resolvedDistrict?.takeIf { it.isNotBlank() && !it.equals(resolvedDsDivision, ignoreCase = true) }?.let(::normalizeLocationTitle),
        ).joinToString(", ").takeIf { it.isNotBlank() }

    companion object {
        const val DEFAULT_LOCATION_SLUG = "colombo"
        const val DEFAULT_LOCATION_NAME = "Colombo"
    }
}

data class PrayerWindowProgress(
    val previousLabel: String,
    val nextLabel: String,
    val progress: Float, // 0f..1f
)

sealed class NextPrayerStatus {
    data class UpcomingToday(
        val slot: PrayerSlot,
        val rawTime: String,
        val targetDateTime: ZonedDateTime,
        val remainingSeconds: Long,
    ) : NextPrayerStatus()

    data class TomorrowFajr(
        val tomorrowDate: LocalDate,
        val rawFajrTime: String,
        val targetDateTime: ZonedDateTime,
        val remainingSeconds: Long,
    ) : NextPrayerStatus()

    data class TomorrowUnavailable(
        val tomorrowDate: LocalDate,
    ) : NextPrayerStatus()
}

sealed class GpsFailure(
    val title: String,
    val message: String,
) {
    data object PermissionDenied : GpsFailure(
        title = "Location permission denied",
        message = "Choose your Sri Lankan ACJU zone manually or enable location access in settings.",
    )

    data object LocationServicesDisabled : GpsFailure(
        title = "Location services turned off",
        message = "Turn on device location to auto-detect your district, or select a zone manually.",
    )

    data object LocationUnavailable : GpsFailure(
        title = "Could not obtain GPS fix",
        message = "Your device couldn't determine coordinates right now. Try again or pick your region.",
    )

    data object OutsideSriLanka : GpsFailure(
        title = "Outside Sri Lanka detected",
        message = "Your GPS is outside Sri Lanka. Your selected Sri Lankan ACJU timetable remains ready to use.",
    )

    data object AcjuZoneUnresolved : GpsFailure(
        title = "ACJU zone unresolved",
        message = "Coordinates fell on a coastal or boundary area. Please select your nearest district below.",
    )

    data object NetworkUnavailable : GpsFailure(
        title = "Offline — GPS lookup unavailable",
        message = "Cannot resolve coordinates without internet. Cached Sri Lankan schedules remain active.",
    )

    data class ServiceError(val detail: String) : GpsFailure(
        title = "Location lookup failed",
        message = detail.ifBlank { "Unable to verify your district right now. Try again or select a region manually." },
    )
}

data class ApiHealthStatus(
    val isOperational: Boolean,
    val availableYears: List<Int> = emptyList(),
    val checkedAtMs: Long = 0L,
    val detail: String = "",
)

data class OfflineStorageSummary(
    val slug: String,
    val year: Int,
    val completeMonthsCount: Int,
    val totalCachedDays: Int,
    val lastSyncedAtMs: Long?,
)

data class YearSyncResult(
    val year: Int,
    val totalDaysSaved: Int,
    val completeMonths: Int,
    val incompleteMonths: List<Int>,
    val usedMonthlyBackfill: Boolean,
    val rateLimited: Boolean,
    val errorMessage: String? = null,
)

object DefaultAcjuRegions {
    val all: List<AcjuLocation> = listOf(
        AcjuLocation(
            slug = "colombo",
            name = "Colombo",
            districts = listOf("Colombo", "Gampaha", "Kalutara"),
            cities = listOf("Dehiwala", "Mount Lavinia", "Negombo", "Panadura", "Beruwala", "Maharagama"),
        ),
        AcjuLocation(
            slug = "kandy",
            name = "Kandy",
            districts = listOf("Kandy", "Matale", "Nuwara Eliya"),
            cities = listOf("Peradeniya", "Akurana", "Gampola", "Mawanella", "Dambulla", "Hatton"),
        ),
        AcjuLocation(
            slug = "galle",
            name = "Galle",
            districts = listOf("Galle", "Matara"),
            cities = listOf("Weligama", "Gintota", "Ambalangoda", "Hikkaduwa"),
        ),
        AcjuLocation(
            slug = "hambantota",
            name = "Hambantota",
            districts = listOf("Hambantota"),
            cities = listOf("Tangalle", "Tissamaharama", "Ambalantota"),
        ),
        AcjuLocation(
            slug = "jaffna",
            name = "Jaffna",
            districts = listOf("Jaffna", "Kilinochchi"),
            cities = listOf("Chavakachcheri", "Point Pedro", "Nallur"),
        ),
        AcjuLocation(
            slug = "mannar",
            name = "Mannar",
            districts = listOf("Mannar", "Vavuniya", "Mullaitivu"),
            cities = listOf("Erukkalampiddy", "Pesalai", "Vavuniya Town"),
        ),
        AcjuLocation(
            slug = "anuradhapura",
            name = "Anuradhapura",
            districts = listOf("Anuradhapura", "Polonnaruwa"),
            cities = listOf("Kekirawa", "Kaduruwela", "Hingurakgoda", "Medawachchiya"),
        ),
        AcjuLocation(
            slug = "kurunegala",
            name = "Kurunegala",
            districts = listOf("Kurunegala"),
            cities = listOf("Kuliyapitiya", "Narammala", "Mawathagama", "Wariyapola"),
        ),
        AcjuLocation(
            slug = "puttalam",
            name = "Puttalam",
            districts = listOf("Puttalam"),
            cities = listOf("Chilaw", "Kalpitiya", "Marawila", "Wennappuwa", "Norochcholai"),
        ),
        AcjuLocation(
            slug = "ratnapura",
            name = "Ratnapura",
            districts = listOf("Ratnapura", "Kegalle"),
            cities = listOf("Balangoda", "Embilipitiya", "Mawanella", "Warakapola"),
        ),
        AcjuLocation(
            slug = "badulla",
            name = "Badulla",
            districts = listOf("Badulla", "Monaragala"),
            cities = listOf("Bandarawela", "Welimada", "Mahiyanganaya", "Bibile"),
        ),
        AcjuLocation(
            slug = "batticaloa",
            name = "Batticaloa",
            districts = listOf("Batticaloa", "Ampara"),
            cities = listOf("Kattankudy", "Kalmunai", "Sainthamaruthu", "Akkaraipattu", "Eravur", "Sammanthurai"),
        ),
        AcjuLocation(
            slug = "trincomalee",
            name = "Trincomalee",
            districts = listOf("Trincomalee"),
            cities = listOf("Kinniya", "Mutur", "Kantale", "Pulmoddai"),
        ),
    )
}
