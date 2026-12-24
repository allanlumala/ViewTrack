package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.VehicleSymbol

enum class AlertEventType(val label: String) {
    GEOFENCE_ENTER("Entered Geofence"),
    GEOFENCE_EXIT("Exited Geofence"),
    ENGINE_CUT("Engine Cut Sent"),
    ENGINE_START("Engine Start Sent"),
    DEVICE_ADDED("Device Added"),
    DEVICE_REMOVED("Device Deleted"),
    DEVICE_UPDATED("Device Updated"),
    APP_UPDATE("App Update"),
    SERVER_EVENT("Traccar Event")
}

@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val id: Long,
    val name: String,
    val uniqueId: String,
    val status: String,
    val category: String?,
    val vehicleSymbol: VehicleSymbol,
    val lastUpdateMs: Long,
    val latitude: Double,
    val longitude: Double,
    val speedKnots: Double,
    val course: Double,
    val altitude: Double,
    val motion: Boolean,
    val parkedSinceMs: Long?,
    val engineCut: Boolean,
    val ignition: Boolean?,
    val batteryLevel: Double?,
    val address: String?
)

@Entity(
    tableName = "positions",
    indices = [
        Index(value = ["deviceId", "fixTimeMs"], unique = true),
        Index(value = ["deviceId"])
    ]
)
data class PositionEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    val traccarId: Long,
    val deviceId: Long,
    val latitude: Double,
    val longitude: Double,
    val speedKnots: Double,
    val course: Double,
    val altitude: Double,
    val fixTimeMs: Long,
    val motion: Boolean,
    val ignition: Boolean?,
    val isHistoricalCache: Boolean = false
)

@Entity(tableName = "geofences")
data class GeofenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val remoteId: Long? = null,
    val name: String,
    val description: String = "",
    val areaWkt: String,
    val centerLat: Double,
    val centerLng: Double,
    val radiusMeters: Double,
    val polygonPointsJson: String? = null,
    val alertOnEnter: Boolean = true,
    val alertOnExit: Boolean = true,
    val isEnabled: Boolean = true,
    val assignedDeviceId: Long? = null
)

@Entity(
    tableName = "geofence_device_states",
    primaryKeys = ["deviceId", "geofenceId"]
)
data class GeofenceDeviceStateEntity(
    val deviceId: Long,
    val geofenceId: Long,
    val isInside: Boolean,
    val lastTransitionMs: Long
)

@Entity(tableName = "alert_events")
data class AlertEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: Long,
    val deviceName: String,
    val geofenceId: Long?,
    val geofenceName: String?,
    val eventType: AlertEventType,
    val message: String,
    val latitude: Double?,
    val longitude: Double?,
    val timestampMs: Long,
    val isRead: Boolean = false
)

@Entity(tableName = "driver_assignments")
data class DriverAssignmentEntity(
    @PrimaryKey val deviceId: Long,
    val driverName: String,
    val driverPhone: String
)
