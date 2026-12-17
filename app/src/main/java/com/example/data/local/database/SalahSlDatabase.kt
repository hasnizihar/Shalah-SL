package com.example.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.SalahSlDao
import com.example.data.local.entities.AcjuLocationEntity
import com.example.data.local.entities.DailyPrayerTimesEntity
import com.example.data.local.entities.MonthSyncMetadataEntity
import com.example.data.local.entities.PrayerLogEntity
import com.example.data.local.entities.TrackerMetadataEntity

/**
 * Local offline database for public ACJU Sri Lanka prayer timetables and private prayer logs.
 *
 * Schema migration policy:
 * Version 1 stores locations, daily schedules, and per-month sync completeness metadata.
 * Version 2 adds `prayer_logs` and `tracker_metadata` via non-destructive [MIGRATION_1_2]
 * so all cached timetables remain intact.
 */
@Database(
    entities = [
        AcjuLocationEntity::class,
        DailyPrayerTimesEntity::class,
        MonthSyncMetadataEntity::class,
        PrayerLogEntity::class,
        TrackerMetadataEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class SalahSlDatabase : RoomDatabase() {
    abstract fun salahSlDao(): SalahSlDao

    companion object {
        const val DB_NAME = "salahsl_offline_cache.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `prayer_logs` (
                        `date` TEXT NOT NULL,
                        `prayerKey` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`date`, `prayerKey`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_prayer_logs_date` ON `prayer_logs` (`date`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tracker_metadata` (
                        `id` INTEGER NOT NULL,
                        `trackingStartDate` TEXT,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        @Volatile
        private var instance: SalahSlDatabase? = null

        fun getInstance(context: Context): SalahSlDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SalahSlDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
