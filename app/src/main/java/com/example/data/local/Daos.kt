package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices ORDER BY name COLLATE NOCASE ASC")
    fun observeDevices(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllDevices(): List<DeviceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevices(devices: List<DeviceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: DeviceEntity)

    @Query("DELETE FROM devices WHERE id NOT IN (:activeIds)")
    suspend fun deleteMissingDevices(activeIds: List<Int>)

    @Query("DELETE FROM devices")
    suspend fun clearDevices()

    @Transaction
    suspend fun replaceAll(devices: List<DeviceEntity>) {
        if (devices.isEmpty()) {
            clearDevices()
        } else {
            deleteMissingDevices(devices.map { it.id })
            upsertDevices(devices)
        }
    }
}

@Dao
interface PositionDao {
    @Query("SELECT * FROM positions WHERE fixTimeMs >= :sinceMs ORDER BY fixTimeMs ASC")
    fun observeRecentPositions(sinceMs: Long): Flow<List<PositionEntity>>

    @Query("SELECT * FROM positions WHERE deviceId = :deviceId ORDER BY fixTimeMs DESC LIMIT :limit")
    suspend fun getRecentForDevice(deviceId: Int, limit: Int): List<PositionEntity>

    @Query("SELECT * FROM positions WHERE deviceId = :deviceId AND fixTimeMs >= :fromMs AND fixTimeMs <= :toMs ORDER BY fixTimeMs ASC")
    suspend fun getPositionsInRange(deviceId: Int, fromMs: Long, toMs: Long): List<PositionEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPositionsIgnore(positions: List<PositionEntity>)

    @Query("DELETE FROM positions WHERE isHistoricalCache = 0 AND fixTimeMs < :cutoffMs")
    suspend fun pruneOldLivePositions(cutoffMs: Long)

    @Query("DELETE FROM positions")
    suspend fun clearAllPositions()
}

@Dao
interface GeofenceDao {
    @Query("SELECT * FROM geofences ORDER BY id ASC")
    fun observeGeofences(): Flow<List<GeofenceEntity>>

    @Query("SELECT * FROM geofences ORDER BY id ASC")
    suspend fun getAllGeofences(): List<GeofenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGeofence(geofence: GeofenceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGeofences(geofences: List<GeofenceEntity>)

    @Query("DELETE FROM geofences WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM geofences WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT * FROM geofence_device_states")
    suspend fun getAllStates(): List<GeofenceDeviceStateEntity>

    @Query("SELECT * FROM geofence_device_states WHERE deviceId = :deviceId AND geofenceId = :geofenceId LIMIT 1")
    suspend fun getState(deviceId: Int, geofenceId: Long): GeofenceDeviceStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStates(states: List<GeofenceDeviceStateEntity>)

    @Query("DELETE FROM geofence_device_states WHERE geofenceId = :geofenceId")
    suspend fun deleteStatesForGeofence(geofenceId: Long)

    @Query("DELETE FROM geofence_device_states WHERE geofenceId IN (:geofenceIds)")
    suspend fun deleteStatesForGeofences(geofenceIds: List<Long>)
}

@Dao
interface AlertDao {
    @Query("SELECT * FROM alerts ORDER BY timestampMs DESC LIMIT 500")
    fun observeAlerts(): Flow<List<AlertEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(alert: AlertEventEntity): Long

    @Query("UPDATE alerts SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllRead()

    @Query("DELETE FROM alerts WHERE id NOT IN (SELECT id FROM alerts ORDER BY timestampMs DESC LIMIT 500)")
    suspend fun trimOldAlerts()

    @Query("DELETE FROM alerts")
    suspend fun clearAlerts()
}

@Dao
interface DriverDao {
    @Query("SELECT * FROM driver_assignments")
    fun observeDrivers(): Flow<List<DriverAssignmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDriver(driver: DriverAssignmentEntity)

    @Query("DELETE FROM driver_assignments WHERE deviceId = :deviceId")
    suspend fun deleteByDeviceId(deviceId: Int)
}
