package com.example.data.remote

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class TraccarServerInfo(
    val id: Long? = null,
    val registration: Boolean? = null,
    val readonly: Boolean? = null,
    val map: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val zoom: Int? = null,
    val version: String? = null
)

@JsonClass(generateAdapter = true)
data class TraccarUser(
    val id: Long? = 0,
    val name: String? = null,
    val email: String? = null,
    val login: String? = null,
    val readonly: Boolean? = null,
    val administrator: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class TraccarRegisterRequest(
    val name: String,
    val email: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class TraccarDevice(
    val id: Long,
    val name: String? = null,
    val uniqueId: String? = null,
    val status: String? = null,
    val disabled: Boolean? = null,
    val lastUpdate: String? = null,
    val positionId: Long? = null,
    val category: String? = null,
    val attributes: Map<String, Any?>? = null
)

@JsonClass(generateAdapter = true)
data class TraccarCreateDeviceRequest(
    val name: String,
    val uniqueId: String,
    val category: String = "car"
)

@JsonClass(generateAdapter = true)
data class TraccarPosition(
    val id: Long? = 0,
    val deviceId: Long,
    val protocol: String? = null,
    val deviceTime: String? = null,
    val fixTime: String? = null,
    val serverTime: String? = null,
    val valid: Boolean? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitude: Double? = null,
    val speed: Double? = null,
    val course: Double? = null,
    val address: String? = null,
    val attributes: Map<String, Any?>? = null
)

@JsonClass(generateAdapter = true)
data class TraccarGeofence(
    val id: Long,
    val name: String? = null,
    val description: String? = null,
    val area: String? = null,
    val attributes: Map<String, Any?>? = null
)

@JsonClass(generateAdapter = true)
data class TraccarCreateGeofenceRequest(
    val name: String,
    val description: String = "",
    val area: String
)

@JsonClass(generateAdapter = true)
data class TraccarPermissionRequest(
    val deviceId: Long,
    val geofenceId: Long
)

@JsonClass(generateAdapter = true)
data class TraccarCommandRequest(
    val deviceId: Long,
    val type: String,
    val attributes: Map<String, Any?> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class TraccarCommandResponse(
    val id: Long? = null,
    val deviceId: Long? = null,
    val type: String? = null
)

@JsonClass(generateAdapter = true)
data class TraccarEvent(
    val id: Long? = 0,
    val type: String? = null,
    val eventTime: String? = null,
    val deviceId: Long? = 0,
    val positionId: Long? = null,
    val geofenceId: Long? = null,
    val attributes: Map<String, Any?>? = null
)

@JsonClass(generateAdapter = true)
data class TraccarSocketPayload(
    val devices: List<TraccarDevice>? = null,
    val positions: List<TraccarPosition>? = null,
    val events: List<TraccarEvent>? = null
)

@JsonClass(generateAdapter = true)
data class TraccarSummaryReport(
    val deviceId: Long = 0,
    val deviceName: String? = null,
    val distance: Double? = null,
    val averageSpeed: Double? = null,
    val maxSpeed: Double? = null,
    val engineHours: Long? = null,
    val spentFuel: Double? = null,
    val startOdometer: Double? = null,
    val endOdometer: Double? = null
)

@JsonClass(generateAdapter = true)
data class TraccarTripReport(
    val deviceId: Long = 0,
    val deviceName: String? = null,
    val distance: Double? = null,
    val averageSpeed: Double? = null,
    val maxSpeed: Double? = null,
    val duration: Long? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val startLat: Double? = null,
    val startLon: Double? = null,
    val endLat: Double? = null,
    val endLon: Double? = null,
    val startAddress: String? = null,
    val endAddress: String? = null,
    val driverName: String? = null
)

@JsonClass(generateAdapter = true)
data class TraccarStopReport(
    val deviceId: Long = 0,
    val deviceName: String? = null,
    val duration: Long? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val address: String? = null,
    val engineHours: Long? = null,
    val spentFuel: Double? = null
)
