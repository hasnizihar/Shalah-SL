package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.AcjuLocation
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.MonthSyncMetadata
import com.example.domain.model.PrayerLogEntry
import com.example.domain.model.PrayerLogStatus
import com.example.domain.model.PrayerSlot
import java.time.LocalDate

@Entity(tableName = "acju_locations")
data class AcjuLocationEntity(
    @PrimaryKey val slug: String,
    val name: String,
    val districtsSerialized: String,
    val citiesSerialized: String,
    val fetchedAt: Long,
) {
    fun toDomain(): AcjuLocation = AcjuLocation(
        slug = slug,
        name = name,
        districts = districtsSerialized.split("|").map { it.trim() }.filter { it.isNotEmpty() },
        cities = citiesSerialized.split("|").map { it.trim() }.filter { it.isNotEmpty() },
        fetchedAt = fetchedAt,
    )

    companion object {
        fun fromDomain(loc: AcjuLocation): AcjuLocationEntity = AcjuLocationEntity(
            slug = loc.slug,
            name = loc.name,
            districtsSerialized = loc.districts.joinToString("|"),
            citiesSerialized = loc.cities.joinToString("|"),
            fetchedAt = loc.fetchedAt,
        )
    }
}

@Entity(
    tableName = "daily_prayer_times",
    primaryKeys = ["slug", "date"],
    indices = [Index(value = ["slug", "year", "month"])],
)
data class DailyPrayerTimesEntity(
    val slug: String,
    val date: String,
    val year: Int,
    val month: Int,
    val fajr: String,
    val sunrise: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String,
) {
    fun toDomain(): DailyPrayerTimes = DailyPrayerTimes(
        slug = slug,
        date = date,
        year = year,
        month = month,
        fajr = fajr,
        sunrise = sunrise,
        dhuhr = dhuhr,
        asr = asr,
        maghrib = maghrib,
        isha = isha,
    )

    companion object {
        fun fromDomain(day: DailyPrayerTimes): DailyPrayerTimesEntity = DailyPrayerTimesEntity(
            slug = day.slug,
            date = day.date,
            year = day.year,
            month = day.month,
            fajr = day.fajr,
            sunrise = day.sunrise,
            dhuhr = day.dhuhr,
            asr = day.asr,
            maghrib = day.maghrib,
            isha = day.isha,
        )
    }
}

@Entity(
    tableName = "month_sync_metadata",
    primaryKeys = ["slug", "year", "month"],
)
data class MonthSyncMetadataEntity(
    val slug: String,
    val year: Int,
    val month: Int,
    val sourcePdfUrl: String?,
    val dayCount: Int,
    val expectedDays: Int,
    val isComplete: Boolean,
    val lastSyncedAt: Long,
) {
    fun toDomain(): MonthSyncMetadata = MonthSyncMetadata(
        slug = slug,
        year = year,
        month = month,
        sourcePdfUrl = sourcePdfUrl,
        dayCount = dayCount,
        expectedDays = expectedDays,
        isComplete = isComplete,
        lastSyncedAt = lastSyncedAt,
    )

    companion object {
        fun fromDomain(meta: MonthSyncMetadata): MonthSyncMetadataEntity = MonthSyncMetadataEntity(
            slug = meta.slug,
            year = meta.year,
            month = meta.month,
            sourcePdfUrl = meta.sourcePdfUrl,
            dayCount = meta.dayCount,
            expectedDays = meta.expectedDays,
            isComplete = meta.isComplete,
            lastSyncedAt = meta.lastSyncedAt,
        )
    }
}

@Entity(
    tableName = "prayer_logs",
    primaryKeys = ["date", "prayerKey"],
    indices = [Index(value = ["date"])],
)
data class PrayerLogEntity(
    val date: String,
    val prayerKey: String,
    val status: String,
    val updatedAtEpochMs: Long,
) {
    fun toDomain(): PrayerLogEntry? {
        val slot = PrayerSlot.fromKey(prayerKey)?.takeIf { it.isObligatory } ?: return null
        val parsedStatus = PrayerLogStatus.fromWire(status) ?: return null
        return PrayerLogEntry(
            date = date,
            slot = slot,
            status = parsedStatus,
            updatedAtEpochMs = updatedAtEpochMs,
        )
    }

    companion object {
        fun fromDomain(entry: PrayerLogEntry): PrayerLogEntity = PrayerLogEntity(
            date = entry.date,
            prayerKey = entry.slot.key,
            status = entry.status.wireValue,
            updatedAtEpochMs = entry.updatedAtEpochMs,
        )
    }
}

@Entity(tableName = "tracker_metadata")
data class TrackerMetadataEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val trackingStartDate: String?,
    val updatedAtEpochMs: Long,
) {
    fun toDomainDate(): LocalDate? =
        trackingStartDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    companion object {
        const val SINGLETON_ID = 1
    }
}
