package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.database.SalahSlDatabase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SalahSlDatabaseMigrationTest {

    @Test
    fun `migration 1 to 2 preserves cached timetables and enforces trackingStartDate rules`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.currentTimeMillis()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create v1 SQLite database matching exact v1 schema with pre-existing ACJU schedule & metadata
        val v1Db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        v1Db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `acju_locations` (
                `slug` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `districtsSerialized` TEXT NOT NULL,
                `citiesSerialized` TEXT NOT NULL,
                `fetchedAt` INTEGER NOT NULL,
                PRIMARY KEY(`slug`)
            )
            """.trimIndent(),
        )
        v1Db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `daily_prayer_times` (
                `slug` TEXT NOT NULL,
                `date` TEXT NOT NULL,
                `year` INTEGER NOT NULL,
                `month` INTEGER NOT NULL,
                `fajr` TEXT NOT NULL,
                `sunrise` TEXT NOT NULL,
                `dhuhr` TEXT NOT NULL,
                `asr` TEXT NOT NULL,
                `maghrib` TEXT NOT NULL,
                `isha` TEXT NOT NULL,
                PRIMARY KEY(`slug`, `date`)
            )
            """.trimIndent(),
        )
        v1Db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_daily_prayer_times_slug_year_month` ON `daily_prayer_times` (`slug`, `year`, `month`)",
        )
        v1Db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `month_sync_metadata` (
                `slug` TEXT NOT NULL,
                `year` INTEGER NOT NULL,
                `month` INTEGER NOT NULL,
                `sourcePdfUrl` TEXT,
                `dayCount` INTEGER NOT NULL,
                `expectedDays` INTEGER NOT NULL,
                `isComplete` INTEGER NOT NULL,
                `lastSyncedAt` INTEGER NOT NULL,
                PRIMARY KEY(`slug`, `year`, `month`)
            )
            """.trimIndent(),
        )
        v1Db.execSQL(
            """
            INSERT INTO `acju_locations` (`slug`, `name`, `districtsSerialized`, `citiesSerialized`, `fetchedAt`)
            VALUES ('colombo', 'Colombo', 'Colombo', 'Colombo', 1000)
            """.trimIndent(),
        )
        v1Db.execSQL(
            """
            INSERT INTO `daily_prayer_times` (`slug`, `date`, `year`, `month`, `fajr`, `sunrise`, `dhuhr`, `asr`, `maghrib`, `isha`)
            VALUES ('colombo', '2026-12-16', 2026, 12, '04:55', '06:10', '12:04', '15:23', '17:58', '19:11')
            """.trimIndent(),
        )
        v1Db.execSQL(
            """
            INSERT INTO `month_sync_metadata` (`slug`, `year`, `month`, `sourcePdfUrl`, `dayCount`, `expectedDays`, `isComplete`, `lastSyncedAt`)
            VALUES ('colombo', 2026, 12, NULL, 31, 31, 1, 1000)
            """.trimIndent(),
        )
        v1Db.version = 1
        v1Db.close()

        // Open with Room v2 + MIGRATION_1_2
        val roomDb = Room.databaseBuilder(context, SalahSlDatabase::class.java, dbName)
            .addMigrations(SalahSlDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = roomDb.salahSlDao()
            val cached = dao.getDayOnce("colombo", "2026-12-16")
            assertNotNull(cached)
            assertEquals("04:55", cached?.fajr)
            assertEquals(1, dao.getLocationsOnce().size)
            assertNotNull(dao.getMonthMetadataOnce("colombo", 2026, 12))

            // Initially no trackingStartDate
            assertNull(dao.getTrackerMetadataOnce())

            // Logging Dec 16 initializes trackingStartDate to 2026-12-16
            dao.upsertPrayerLogAndTrackStartDate("2026-12-16", "fajr", "on_time", 100L)
            assertEquals("2026-12-16", dao.getTrackerMetadataOnce()?.trackingStartDate)

            // Historical backfill to Dec 10 adjusts trackingStartDate backward
            dao.upsertPrayerLogAndTrackStartDate("2026-12-10", "isha", "late", 200L)
            assertEquals("2026-12-10", dao.getTrackerMetadataOnce()?.trackingStartDate)

            // Deleting the individual Dec 10 log NEVER moves trackingStartDate forward
            dao.deletePrayerLog("2026-12-10", "isha")
            assertEquals("2026-12-10", dao.getTrackerMetadataOnce()?.trackingStartDate)

            // Clearing all history removes logs AND resets trackingStartDate to null
            dao.clearAllPrayerHistory()
            assertEquals(0, dao.getAllPrayerLogsOnce().size)
            assertNull(dao.getTrackerMetadataOnce())
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
