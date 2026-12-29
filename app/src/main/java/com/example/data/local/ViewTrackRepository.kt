package com.example.data.local

import kotlinx.coroutines.flow.Flow

class ViewTrackRepository(private val db: ViewTrackDatabase) {
    private val deviceDao = db.deviceDao()
    private val positionDao = db.positionDao()
    private val geofenceDao = db.geofenceDao()
    private val alertDao = db.alertDao()
    private val driverDao = db.driverDao()

    fun observeDevices(): Flow<List<DeviceEntity>> = deviceDao.observeDevices()
    suspend fun getAllDevices(): List<DeviceEntity> = deviceDao.getAllDevices()
    suspend fun upsertDevice(device: DeviceEntity) = deviceDao.upsertDevice(device)
    suspend fun replaceAllDevices(devices: List<DeviceEntity>) = deviceDao.replaceAll(devices)

    fun observeRecentPositions(sinceMs: Long): Flow<List<PositionEntity>> =
        positionDao.observeRecentPositions(sinceMs)

    suspend fun getRecentForDevice(deviceId: Int, limit: Int = 40): List<PositionEntity> =
        positionDao.getRecentForDevice(deviceId, limit)

    suspend fun getPositionsInRange(deviceId: Int, fromMs: Long, toMs: Long): List<PositionEntity> =
        positionDao.getPositionsInRange(deviceId, fromMs, toMs)

    suspend fun insertPositionsIgnore(positions: List<PositionEntity>) {
        if (positions.isNotEmpty()) {
            positionDao.insertPositionsIgnore(positions)
        }
    }

    suspend fun pruneOldLivePositions(cutoffMs: Long) = positionDao.pruneOldLivePositions(cutoffMs)
    suspend fun clearAllPositions() = positionDao.clearAllPositions()

    fun observeGeofences(): Flow<List<GeofenceEntity>> = geofenceDao.observeGeofences()
    suspend fun getAllGeofences(): List<GeofenceEntity> = geofenceDao.getAllGeofences()
    suspend fun upsertGeofence(geofence: GeofenceEntity): Long = geofenceDao.upsertGeofence(geofence)
    suspend fun upsertGeofences(geofences: List<GeofenceEntity>) = geofenceDao.upsertGeofences(geofences)
    suspend fun deleteGeofenceById(id: Long) {
        geofenceDao.deleteById(id)
        geofenceDao.deleteStatesForGeofence(id)
    }

    suspend fun deleteGeofencesByIds(ids: List<Long>) {
        if (ids.isEmpty()) return
        geofenceDao.deleteByIds(ids)
        geofenceDao.deleteStatesForGeofences(ids)
    }

    suspend fun getGeofenceState(deviceId: Int, geofenceId: Long): GeofenceDeviceStateEntity? =
        geofenceDao.getState(deviceId, geofenceId)

    suspend fun upsertGeofenceStates(states: List<GeofenceDeviceStateEntity>) {
        if (states.isNotEmpty()) {
            geofenceDao.upsertStates(states)
        }
    }

    fun observeAlerts(): Flow<List<AlertEventEntity>> = alertDao.observeAlerts()
    suspend fun insertAlert(alert: AlertEventEntity): Long {
        val id = alertDao.insertAlert(alert)
        alertDao.trimOldAlerts()
        return id
    }

    suspend fun markAllAlertsRead() = alertDao.markAllRead()
    suspend fun clearAlerts() = alertDao.clearAlerts()

    fun observeDrivers(): Flow<List<DriverAssignmentEntity>> = driverDao.observeDrivers()
    suspend fun saveDriverAssignment(deviceId: Int, name: String, phone: String) {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        if (cleanName.isEmpty() && cleanPhone.isEmpty()) {
            driverDao.deleteByDeviceId(deviceId)
        } else {
            driverDao.upsertDriver(
                DriverAssignmentEntity(
                    deviceId = deviceId,
                    driverName = cleanName,
                    driverPhone = cleanPhone
                )
            )
        }
    }

    suspend fun removeDriverAssignment(deviceId: Int) = driverDao.deleteByDeviceId(deviceId)
}
