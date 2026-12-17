package com.example

import com.example.data.local.dao.SalahSlDao
import com.example.data.local.entities.AcjuLocationEntity
import com.example.data.local.entities.DailyPrayerTimesEntity
import com.example.data.local.entities.MonthSyncMetadataEntity
import com.example.data.local.entities.PrayerLogEntity
import com.example.data.local.entities.TrackerMetadataEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class PrayerTrackerPersistenceTest {

    @Test
    fun `trackingStartDate initializes, moves backward on historical logs, never moves forward on single deletes, and resets on full clear`() = runTest {
        val dao = InMemoryTrackerDao()

        assertNull(dao.getTrackerMetadataOnce())
        assertNull(dao.observeTrackerMetadata().first())

        // 1. First prayer logged on 2026-12-16 initializes trackingStartDate
        dao.upsertPrayerLogAndTrackStartDate("2026-12-16", "fajr", "on_time", 1_000L)
        assertEquals(LocalDate.of(2026, 12, 16), dao.getTrackerMetadataOnce()?.toDomainDate())

        // 2. Subsequent later date keeps trackingStartDate unchanged
        dao.upsertPrayerLogAndTrackStartDate("2026-12-18", "dhuhr", "late", 2_000L)
        assertEquals(LocalDate.of(2026, 12, 16), dao.getTrackerMetadataOnce()?.toDomainDate())

        // 3. Historical backfill on 2026-12-10 adjusts trackingStartDate backward
        dao.upsertPrayerLogAndTrackStartDate("2026-12-10", "isha", "on_time", 3_000L)
        assertEquals(LocalDate.of(2026, 12, 10), dao.getTrackerMetadataOnce()?.toDomainDate())

        // 4. Deleting individual earliest record NEVER moves trackingStartDate forward
        dao.deletePrayerLog("2026-12-10", "isha")
        assertEquals(LocalDate.of(2026, 12, 10), dao.getTrackerMetadataOnce()?.toDomainDate())
        assertEquals(2, dao.getAllPrayerLogsOnce().size)

        // 5. Even deleting all remaining records individually keeps persisted trackingStartDate
        dao.deletePrayerLog("2026-12-16", "fajr")
        dao.deletePrayerLog("2026-12-18", "dhuhr")
        assertEquals(0, dao.getAllPrayerLogsOnce().size)
        assertEquals(LocalDate.of(2026, 12, 10), dao.getTrackerMetadataOnce()?.toDomainDate())

        // 6. Explicitly clearing all prayer history resets trackingStartDate to null
        dao.upsertPrayerLogAndTrackStartDate("2026-12-16", "asr", "missed", 4_000L)
        dao.clearAllPrayerHistory()
        assertEquals(0, dao.getAllPrayerLogsOnce().size)
        assertNull(dao.getTrackerMetadataOnce())
        assertNull(dao.observeTrackerMetadata().first())
    }

    private class InMemoryTrackerDao : SalahSlDao {
        private val logsFlow = MutableStateFlow<List<PrayerLogEntity>>(emptyList())
        private val metadataFlow = MutableStateFlow<TrackerMetadataEntity?>(null)

        override fun observeAllPrayerLogs(): Flow<List<PrayerLogEntity>> = logsFlow

        override fun observePrayerLogsForDate(date: String): Flow<List<PrayerLogEntity>> =
            logsFlow.map { list -> list.filter { it.date == date } }

        override fun observePrayerLogsInRange(fromDate: String, toDate: String): Flow<List<PrayerLogEntity>> =
            logsFlow.map { list -> list.filter { it.date in fromDate..toDate } }

        override fun observeEarliestPrayerLogDate(): Flow<String?> =
            logsFlow.map { list -> list.minOfOrNull { it.date } }

        override suspend fun getAllPrayerLogsOnce(): List<PrayerLogEntity> = logsFlow.value

        override suspend fun getPrayerLogsForDateOnce(date: String): List<PrayerLogEntity> =
            logsFlow.value.filter { it.date == date }

        override suspend fun getLoggedCountForDateOnce(date: String): Int =
            logsFlow.value.count { it.date == date }

        override suspend fun upsertPrayerLog(log: PrayerLogEntity) {
            val filtered = logsFlow.value.filterNot { it.date == log.date && it.prayerKey == log.prayerKey }
            logsFlow.value = (filtered + log).sortedBy { it.date }
        }

        override suspend fun deletePrayerLog(date: String, prayerKey: String) {
            logsFlow.value = logsFlow.value.filterNot { it.date == date && it.prayerKey == prayerKey }
        }

        override suspend fun clearAllPrayerLogs() {
            logsFlow.value = emptyList()
        }

        override fun observeTrackerMetadata(): Flow<TrackerMetadataEntity?> = metadataFlow

        override suspend fun getTrackerMetadataOnce(): TrackerMetadataEntity? = metadataFlow.value

        override suspend fun upsertTrackerMetadata(metadata: TrackerMetadataEntity) {
            metadataFlow.value = metadata
        }

        override suspend fun clearTrackerMetadata() {
            metadataFlow.value = null
        }

        // Unused timetable DAO stubs for pure tracker test
        override fun observeLocations(): Flow<List<AcjuLocationEntity>> = throw UnsupportedOperationException()
        override suspend fun getLocationsOnce(): List<AcjuLocationEntity> = throw UnsupportedOperationException()
        override suspend fun upsertLocations(locations: List<AcjuLocationEntity>) = throw UnsupportedOperationException()
        override suspend fun clearLocations() = throw UnsupportedOperationException()
        override fun observeDay(slug: String, date: String): Flow<DailyPrayerTimesEntity?> = throw UnsupportedOperationException()
        override suspend fun getDayOnce(slug: String, date: String): DailyPrayerTimesEntity? = throw UnsupportedOperationException()
        override fun observeMonth(slug: String, year: Int, month: Int): Flow<List<DailyPrayerTimesEntity>> = throw UnsupportedOperationException()
        override suspend fun getDateRangeOnce(slug: String, fromDate: String, toDate: String): List<DailyPrayerTimesEntity> = throw UnsupportedOperationException()
        override suspend fun upsertDailySchedules(days: List<DailyPrayerTimesEntity>) = throw UnsupportedOperationException()
        override fun observeMonthMetadata(slug: String, year: Int, month: Int): Flow<MonthSyncMetadataEntity?> = throw UnsupportedOperationException()
        override suspend fun getMonthMetadataOnce(slug: String, year: Int, month: Int): MonthSyncMetadataEntity? = throw UnsupportedOperationException()
        override fun observeYearMetadata(slug: String, year: Int): Flow<List<MonthSyncMetadataEntity>> = throw UnsupportedOperationException()
        override fun observeCachedDayCountForYear(slug: String, year: Int): Flow<Int> = throw UnsupportedOperationException()
        override fun observeMonthPerpetual(slug: String, month: Int): Flow<List<DailyPrayerTimesEntity>> = throw UnsupportedOperationException()
        override suspend fun getMonthPerpetualOnce(slug: String, month: Int): List<DailyPrayerTimesEntity> = throw UnsupportedOperationException()
        override fun observeMonthMetadataPerpetual(slug: String, month: Int): Flow<MonthSyncMetadataEntity?> = throw UnsupportedOperationException()
        override suspend fun getMonthMetadataPerpetualOnce(slug: String, month: Int): MonthSyncMetadataEntity? = throw UnsupportedOperationException()
        override fun observeAllMetadataForSlug(slug: String): Flow<List<MonthSyncMetadataEntity>> = throw UnsupportedOperationException()
        override fun observeDistinctCalendarDayCount(slug: String): Flow<Int> = throw UnsupportedOperationException()
        override suspend fun upsertMonthMetadata(metadata: MonthSyncMetadataEntity) = throw UnsupportedOperationException()
        override suspend fun upsertAllMonthMetadata(metadataList: List<MonthSyncMetadataEntity>) = throw UnsupportedOperationException()
    }
}
