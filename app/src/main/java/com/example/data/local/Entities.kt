package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.model.AlertEventType
import com.example.model.MapLatLng
import com.example.model.MovementState
import com.example.model.VehicleSymbol

@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val id: Int,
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
        Index(value = ["fixTimeMs"])
    ]
)
data class PositionEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val traccarId: Int,
    val deviceId: Int,
    val latitude: Double,
    val longitude: Double,
    val speedKnots: Double,
    val course: Double,
    val altitude: Double,
    val fixTimeMs: Long,
    val motion: Boolean,
    val ignition: Boolean?,
    val isHistoricalCache: Boolean
)

@Entity(tableName = "geofences")
data class GeofenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val remoteId: Int?,
    val name: String,
    val description: String,
    val areaWkt: String,
    val centerLat: Double,
    val centerLng: Double,
    val radiusMeters: Double,
    val polygonPointsJson: String?,
    val alertOnEnter: Boolean,
    val alertOnExit: Boolean,
    val isEnabled: Boolean,
    val assignedDeviceId: Int?
)

@Entity(
    tableName = "geofence_device_states",
    primaryKeys = ["deviceId", "geofenceId"]
)
data class GeofenceDeviceStateEntity(
    val deviceId: Int,
    val geofenceId: Long,
    val isInside: Boolean,
    val lastTransitionMs: Long
)

@Entity(
    tableName = "alerts",
    indices = [Index(value = ["timestampMs"])]
)
data class AlertEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val deviceId: Int,
    val deviceName: String,
    val geofenceId: Long?,
    val geofenceName: String?,
    val eventType: AlertEventType,
    val message: String,
    val latitude: Double?,
    val longitude: Double?,
    val timestampMs: Long,
    val isRead: Boolean
)

@Entity(tableName = "driver_assignments")
data class DriverAssignmentEntity(
    @PrimaryKey val deviceId: Int,
    val driverName: String,
    val driverPhone: String
)

data class TrackedVehicleUi(
    val device: DeviceEntity,
    val movementState: MovementState,
    val parkedDurationText: String?,
    val formattedSpeed: String,
    val tailPoints: List<MapLatLng>,
    val hasValidCoordinate: Boolean,
    val driverName: String,
    val driverPhone: String
)

class ViewTrackTypeConverters {
    @TypeConverter
    fun fromVehicleSymbol(value: VehicleSymbol): String = value.name

    @TypeConverter
    fun toVehicleSymbol(raw: String): VehicleSymbol =
        VehicleSymbol.entries.firstOrNull { it.name == raw } ?: VehicleSymbol.CAR

    @TypeConverter
    fun fromAlertEventType(value: AlertEventType): String = value.name

    @TypeConverter
    fun toAlertEventType(raw: String): AlertEventType =
        AlertEventType.entries.firstOrNull { it.name == raw } ?: AlertEventType.SERVER_EVENT
}
