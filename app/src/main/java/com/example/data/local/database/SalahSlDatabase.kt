package com.example.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.dao.SalahSlDao
import com.example.data.local.entities.AcjuLocationEntity
import com.example.data.local.entities.DailyPrayerTimesEntity
import com.example.data.local.entities.MonthSyncMetadataEntity

/**
 * Local offline cache database for public ACJU Sri Lanka prayer timetables.
 *
 * Schema migration policy:
 * Version 1 stores locations, daily schedules, and per-month sync completeness metadata.
 * Future schema changes must register explicit `Migration(from, to)` objects in `build()`
 * instead of silently wiping cached schedules with destructive migrations.
 */
@Database(
    entities = [
        AcjuLocationEntity::class,
        DailyPrayerTimesEntity::class,
        MonthSyncMetadataEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class SalahSlDatabase : RoomDatabase() {
    abstract fun salahSlDao(): SalahSlDao

    companion object {
        private const val DB_NAME = "salahsl_offline_cache.db"

        @Volatile
        private var instance: SalahSlDatabase? = null

        fun getInstance(context: Context): SalahSlDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SalahSlDatabase::class.java,
                    DB_NAME,
                ).build().also { instance = it }
            }
        }
    }
}
