package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ViewTrackDao {
    // Devices
    @Query("SELECT * FROM devices ORDER BY name ASC")
    fun observeDevices(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices")
    suspend fun getDevicesOnce(): List<DeviceEntity>

    @Query("SELECT * FROM devices WHERE id = :deviceId")
    suspend fun getDeviceById(deviceId: Long): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevices(devices: List<DeviceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: DeviceEntity)

    @Query("UPDATE devices SET vehicleSymbol = :symbol WHERE id = :deviceId")
    suspend fun updateVehicleSymbol(deviceId: Long, symbol: com.example.domain.VehicleSymbol)

    @Query("UPDATE devices SET engineCut = :engineCut WHERE id = :deviceId")
    suspend fun updateEngineCutState(deviceId: Long, engineCut: Boolean)

    @Query("DELETE FROM devices WHERE id NOT IN (:activeIds)")
    suspend fun deleteDevicesNotIn(activeIds: List<Long>)

    // Positions
    @Query(
        """
        SELECT * FROM positions
        WHERE deviceId = :deviceId AND fixTimeMs >= :sinceMs
        ORDER BY fixTimeMs ASC
        """
    )
    suspend fun getRecentPositionsForDevice(deviceId: Long, sinceMs: Long): List<PositionEntity>

    @Query(
        """
        SELECT * FROM positions
        WHERE fixTimeMs >= :sinceMs
        ORDER BY fixTimeMs ASC
        """
    )
    fun observeRecentPositions(sinceMs: Long): Flow<List<PositionEntity>>

    @Query(
        """
        SELECT * FROM positions
        WHERE deviceId = :deviceId AND fixTimeMs BETWEEN :fromMs AND :toMs
        ORDER BY fixTimeMs ASC
        """
    )
    suspend fun getPositionsInRange(deviceId: Long, fromMs: Long, toMs: Long): List<PositionEntity>

    @Query("SELECT * FROM positions WHERE deviceId = :deviceId ORDER BY fixTimeMs DESC LIMIT :limit")
    suspend fun getLatestPositionsForDevice(deviceId: Long, limit: Int): List<PositionEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPositionsIgnore(positions: List<PositionEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPositionIgnore(position: PositionEntity)

    @Query("DELETE FROM positions WHERE isHistoricalCache = 0 AND fixTimeMs < :olderThanMs")
    suspend fun pruneOldLivePositions(olderThanMs: Long)

    @Query("DELETE FROM positions WHERE deviceId NOT IN (:activeIds)")
    suspend fun deletePositionsNotIn(activeIds: List<Long>)

    // Geofences
    @Query("SELECT * FROM geofences ORDER BY id DESC")
    fun observeGeofences(): Flow<List<GeofenceEntity>>

    @Query("SELECT * FROM geofences WHERE isEnabled = 1")
    suspend fun getEnabledGeofencesOnce(): List<GeofenceEntity>

    @Query("SELECT * FROM geofences")
    suspend fun getAllGeofencesOnce(): List<GeofenceEntity>

    @Query("SELECT * FROM geofences WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getGeofenceByRemoteId(remoteId: Long): GeofenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGeofence(geofence: GeofenceEntity): Long

    @Update
    suspend fun updateGeofence(geofence: GeofenceEntity)

    @Query("DELETE FROM geofences WHERE id = :id")
    suspend fun deleteGeofenceById(id: Long)

    // Geofence inside/outside state
    @Query("SELECT * FROM geofence_device_states WHERE deviceId = :deviceId AND geofenceId = :geofenceId")
    suspend fun getGeofenceDeviceState(deviceId: Long, geofenceId: Long): GeofenceDeviceStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGeofenceDeviceState(state: GeofenceDeviceStateEntity)

    @Query("DELETE FROM geofence_device_states WHERE geofenceId = :geofenceId")
    suspend fun deleteGeofenceStates(geofenceId: Long)

    @Query("DELETE FROM geofence_device_states WHERE deviceId NOT IN (:activeIds)")
    suspend fun deleteGeofenceStatesNotIn(activeIds: List<Long>)

    @Query("DELETE FROM geofence_device_states")
    suspend fun clearGeofenceStates()

    // Alerts
    @Query("SELECT * FROM alert_events ORDER BY timestampMs DESC LIMIT 200")
    fun observeAlerts(): Flow<List<AlertEventEntity>>

    @Query("SELECT COUNT(*) FROM alert_events WHERE isRead = 0")
    fun observeUnreadAlertCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(alert: AlertEventEntity)

    @Query("UPDATE alert_events SET isRead = 1")
    suspend fun markAllAlertsRead()

    @Query("DELETE FROM alert_events")
    suspend fun clearAlerts()

    @Query("DELETE FROM devices")
    suspend fun clearDevices()

    @Query("DELETE FROM positions")
    suspend fun clearPositions()

    // Driver assignments
    @Query("SELECT * FROM driver_assignments")
    fun observeDriverAssignments(): Flow<List<DriverAssignmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDriverAssignment(assignment: DriverAssignmentEntity)

    @Query("DELETE FROM driver_assignments WHERE deviceId = :deviceId")
    suspend fun deleteDriverAssignment(deviceId: Long)
}
