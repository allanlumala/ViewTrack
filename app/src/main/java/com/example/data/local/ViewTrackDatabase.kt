package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        DeviceEntity::class,
        PositionEntity::class,
        GeofenceEntity::class,
        GeofenceDeviceStateEntity::class,
        AlertEventEntity::class,
        DriverAssignmentEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(ViewTrackTypeConverters::class)
abstract class ViewTrackDatabase : RoomDatabase() {
    abstract fun deviceDao(): DeviceDao
    abstract fun positionDao(): PositionDao
    abstract fun geofenceDao(): GeofenceDao
    abstract fun alertDao(): AlertDao
    abstract fun driverDao(): DriverDao

    companion object {
        @Volatile
        private var instance: ViewTrackDatabase? = null

        fun getInstance(context: Context): ViewTrackDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ViewTrackDatabase::class.java,
                    "viewtrack.db"
                ).build().also { instance = it }
            }
        }
    }
}
