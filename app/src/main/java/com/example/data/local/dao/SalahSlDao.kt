package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entities.AcjuLocationEntity
import com.example.data.local.entities.DailyPrayerTimesEntity
import com.example.data.local.entities.MonthSyncMetadataEntity
import com.example.data.local.entities.PrayerLogEntity
import com.example.data.local.entities.TrackerMetadataEntity
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface SalahSlDao {

    @Query("SELECT * FROM acju_locations ORDER BY name ASC")
    fun observeLocations(): Flow<List<AcjuLocationEntity>>

    @Query("SELECT * FROM acju_locations ORDER BY name ASC")
    suspend fun getLocationsOnce(): List<AcjuLocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocations(locations: List<AcjuLocationEntity>)

    @Query("DELETE FROM acju_locations")
    suspend fun clearLocations()

    @Transaction
    suspend fun replaceAllLocations(locations: List<AcjuLocationEntity>) {
        clearLocations()
        upsertLocations(locations)
    }

    @Query("SELECT * FROM daily_prayer_times WHERE slug = :slug AND date = :date LIMIT 1")
    fun observeDay(slug: String, date: String): Flow<DailyPrayerTimesEntity?>

    @Query("SELECT * FROM daily_prayer_times WHERE slug = :slug AND date = :date LIMIT 1")
    suspend fun getDayOnce(slug: String, date: String): DailyPrayerTimesEntity?

    @Query(
        "SELECT * FROM daily_prayer_times WHERE slug = :slug AND year = :year AND month = :month ORDER BY date ASC",
    )
    fun observeMonth(slug: String, year: Int, month: Int): Flow<List<DailyPrayerTimesEntity>>

    @Query(
        "SELECT * FROM daily_prayer_times WHERE slug = :slug AND date >= :fromDate AND date <= :toDate ORDER BY date ASC",
    )
    suspend fun getDateRangeOnce(slug: String, fromDate: String, toDate: String): List<DailyPrayerTimesEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailySchedules(days: List<DailyPrayerTimesEntity>)

    @Query(
        "SELECT * FROM month_sync_metadata WHERE slug = :slug AND year = :year AND month = :month LIMIT 1",
    )
    fun observeMonthMetadata(slug: String, year: Int, month: Int): Flow<MonthSyncMetadataEntity?>

    @Query(
        "SELECT * FROM month_sync_metadata WHERE slug = :slug AND year = :year AND month = :month LIMIT 1",
    )
    suspend fun getMonthMetadataOnce(slug: String, year: Int, month: Int): MonthSyncMetadataEntity?

    @Query(
        "SELECT * FROM month_sync_metadata WHERE slug = :slug AND year = :year ORDER BY month ASC",
    )
    fun observeYearMetadata(slug: String, year: Int): Flow<List<MonthSyncMetadataEntity>>

    @Query("SELECT COUNT(*) FROM daily_prayer_times WHERE slug = :slug AND year = :year")
    fun observeCachedDayCountForYear(slug: String, year: Int): Flow<Int>

    @Query(
        "SELECT * FROM daily_prayer_times WHERE slug = :slug AND month = :month ORDER BY year DESC, date ASC",
    )
    fun observeMonthPerpetual(slug: String, month: Int): Flow<List<DailyPrayerTimesEntity>>

    @Query(
        "SELECT * FROM daily_prayer_times WHERE slug = :slug AND month = :month ORDER BY year DESC, date ASC",
    )
    suspend fun getMonthPerpetualOnce(slug: String, month: Int): List<DailyPrayerTimesEntity>

    @Query(
        "SELECT * FROM month_sync_metadata WHERE slug = :slug AND month = :month ORDER BY isComplete DESC, lastSyncedAt DESC LIMIT 1",
    )
    fun observeMonthMetadataPerpetual(slug: String, month: Int): Flow<MonthSyncMetadataEntity?>

    @Query(
        "SELECT * FROM month_sync_metadata WHERE slug = :slug AND month = :month ORDER BY isComplete DESC, lastSyncedAt DESC LIMIT 1",
    )
    suspend fun getMonthMetadataPerpetualOnce(slug: String, month: Int): MonthSyncMetadataEntity?

    @Query(
        "SELECT * FROM month_sync_metadata WHERE slug = :slug ORDER BY month ASC, lastSyncedAt DESC",
    )
    fun observeAllMetadataForSlug(slug: String): Flow<List<MonthSyncMetadataEntity>>

    @Query("SELECT COUNT(DISTINCT substr(date, 6, 5)) FROM daily_prayer_times WHERE slug = :slug")
    fun observeDistinctCalendarDayCount(slug: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMonthMetadata(metadata: MonthSyncMetadataEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllMonthMetadata(metadataList: List<MonthSyncMetadataEntity>)

    // Private on-device prayer tracker queries
    @Query("SELECT * FROM prayer_logs ORDER BY date DESC, prayerKey ASC")
    fun observeAllPrayerLogs(): Flow<List<PrayerLogEntity>>

    @Query("SELECT * FROM prayer_logs WHERE date = :date")
    fun observePrayerLogsForDate(date: String): Flow<List<PrayerLogEntity>>

    @Query("SELECT * FROM prayer_logs WHERE date >= :fromDate AND date <= :toDate ORDER BY date ASC")
    fun observePrayerLogsInRange(fromDate: String, toDate: String): Flow<List<PrayerLogEntity>>

    @Query("SELECT MIN(date) FROM prayer_logs")
    fun observeEarliestPrayerLogDate(): Flow<String?>

    @Query("SELECT * FROM prayer_logs ORDER BY date ASC")
    suspend fun getAllPrayerLogsOnce(): List<PrayerLogEntity>

    @Query("SELECT * FROM prayer_logs WHERE date = :date")
    suspend fun getPrayerLogsForDateOnce(date: String): List<PrayerLogEntity>

    @Query("SELECT COUNT(*) FROM prayer_logs WHERE date = :date")
    suspend fun getLoggedCountForDateOnce(date: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrayerLog(log: PrayerLogEntity)

    @Query("DELETE FROM prayer_logs WHERE date = :date AND prayerKey = :prayerKey")
    suspend fun deletePrayerLog(date: String, prayerKey: String)

    @Query("DELETE FROM prayer_logs")
    suspend fun clearAllPrayerLogs()

    // Independent persisted trackingStartDate metadata
    @Query("SELECT * FROM tracker_metadata WHERE id = 1 LIMIT 1")
    fun observeTrackerMetadata(): Flow<TrackerMetadataEntity?>

    @Query("SELECT * FROM tracker_metadata WHERE id = 1 LIMIT 1")
    suspend fun getTrackerMetadataOnce(): TrackerMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrackerMetadata(metadata: TrackerMetadataEntity)

    @Query("DELETE FROM tracker_metadata")
    suspend fun clearTrackerMetadata()

    @Transaction
    suspend fun upsertPrayerLogAndTrackStartDate(
        date: String,
        prayerKey: String,
        status: String,
        nowEpochMs: Long,
    ) {
        upsertPrayerLog(
            PrayerLogEntity(
                date = date,
                prayerKey = prayerKey,
                status = status,
                updatedAtEpochMs = nowEpochMs,
            ),
        )
        val incomingDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: return
        val currentStart = getTrackerMetadataOnce()?.toDomainDate()
        if (currentStart == null || incomingDate.isBefore(currentStart)) {
            upsertTrackerMetadata(
                TrackerMetadataEntity(
                    id = TrackerMetadataEntity.SINGLETON_ID,
                    trackingStartDate = date,
                    updatedAtEpochMs = nowEpochMs,
                ),
            )
        }
    }

    @Transaction
    suspend fun clearAllPrayerHistory() {
        clearAllPrayerLogs()
        clearTrackerMetadata()
    }
}
