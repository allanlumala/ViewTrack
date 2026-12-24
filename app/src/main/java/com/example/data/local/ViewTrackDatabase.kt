package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DeviceEntity::class,
        PositionEntity::class,
        GeofenceEntity::class,
        GeofenceDeviceStateEntity::class,
        AlertEventEntity::class,
        DriverAssignmentEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(ViewTrackConverters::class)
abstract class ViewTrackDatabase : RoomDatabase() {
    abstract fun viewTrackDao(): ViewTrackDao

    companion object {
        @Volatile
        private var INSTANCE: ViewTrackDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `driver_assignments` (
                        `deviceId` INTEGER NOT NULL,
                        `driverName` TEXT NOT NULL,
                        `driverPhone` TEXT NOT NULL,
                        PRIMARY KEY(`deviceId`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): ViewTrackDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ViewTrackDatabase::class.java,
                    "viewtrack_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
