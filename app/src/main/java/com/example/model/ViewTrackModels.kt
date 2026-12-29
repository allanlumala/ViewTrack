package com.example.model

import com.example.BuildConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

enum class TraccarAuthMode {
    EMAIL_PASSWORD,
    API_TOKEN
}

enum class TraccarMapType(val label: String, val subtitle: String) {
    GOOGLE_HYBRID("Google Hybrid", "Google satellite imagery with roads & labels"),
    GOOGLE_STREETS("Google Streets", "Google street map & places"),
    GOOGLE_SATELLITE("Google Satellite", "Google aerial satellite imagery"),
    OSM("OpenStreetMap", "Traccar default street map"),
    HYBRID("Satellite Hybrid", "Aerial imagery with roads & place labels")
}

enum class VehicleSymbol(val label: String, val traccarCategory: String) {
    CAR("Car", "car"),
    MOTORCYCLE("Motorcycle", "motorcycle"),
    MINIVAN("Minivan", "van")
}

enum class MovementState(val label: String) {
    MOVING("Moving"),
    PARKED_UNDER_15M("Parked \u2264 15m"),
    PARKED_OVER_15M("Parked > 15m")
}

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

data class MapLatLng(
    val latitude: Double,
    val longitude: Double
)

data class ParsedPolygonPoint(
    val lat: Double,
    val lng: Double
)

sealed interface ParsedGeofenceArea {
    data class Circle(
        val centerLat: Double,
        val centerLng: Double,
        val radiusMeters: Double
    ) : ParsedGeofenceArea

    data class Polygon(
        val points: List<ParsedPolygonPoint>
    ) : ParsedGeofenceArea
}

@Serializable
data class TraccarConnectionConfig(
    val serverUrl: String = BuildConfig.TRACCAR_DEFAULT_URL.ifBlank { "https://demo.traccar.org" },
    val email: String = "",
    val password: String = "",
    val apiToken: String = "",
    val authMode: TraccarAuthMode = TraccarAuthMode.EMAIL_PASSWORD,
    val autoConnect: Boolean = false,
    val useMetricUnits: Boolean = true,
    val pollIntervalSeconds: Int = 5,
    val mapType: TraccarMapType = TraccarMapType.GOOGLE_HYBRID,
    val darkMode: Boolean = true,
    val engineLockEnabled: Boolean = false,
    val enginePinHash: String = ""
)

@Serializable
data class AppUpdateState(
    val driveFolderInput: String = DEFAULT_DRIVE_UPDATE_FOLDER,
    val driveApiKey: String = "",
    val autoUpdateCheckEnabled: Boolean = true,
    val lastUpdateCheckMs: Long? = null,
    val availableVersionNumber: Int? = null,
    val availableVersionName: String? = null,
    val availableFileName: String? = null,
    val availableDownloadUrl: String? = null,
    val lastCheckMessage: String? = null,
    val lastNotifiedVersionNumber: Int? = null
) {
    companion object {
        const val DEFAULT_DRIVE_UPDATE_FOLDER =
            "https://drive.google.com/drive/folders/1OeNWBQzwjBRKCNspqxiIKelrfW0-z7JT?usp=sharing"
    }
}

sealed interface ConnectionStatus {
    data object Disconnected : ConnectionStatus
    data object Connecting : ConnectionStatus
    data class Connected(
        val serverUrl: String,
        val userLabel: String,
        val liveSocket: Boolean
    ) : ConnectionStatus
    data class Error(val message: String) : ConnectionStatus
}

enum class ReportRangePreset(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    LAST_7D("7 Days"),
    LAST_30D("30 Days")
}

enum class RouteTimePreset(val label: String, val durationMs: Long) {
    LAST_1H("Last 1h", 3_600_000L),
    LAST_6H("Last 6h", 6 * 3_600_000L),
    LAST_24H("Last 24h", 24 * 3_600_000L),
    LAST_7D("7 Days", 7 * 24 * 3_600_000L)
}

@Serializable
data class TraccarUser(
    val id: Int? = null,
    val name: String? = null,
    val email: String? = null,
    val login: String? = null,
    val readonly: Boolean? = null,
    val administrator: Boolean? = null
)

@Serializable
data class TraccarDevice(
    val id: Int,
    val name: String? = null,
    val uniqueId: String? = null,
    val status: String? = null,
    val disabled: Boolean? = null,
    val lastUpdate: String? = null,
    val positionId: Int? = null,
    val category: String? = null,
    val attributes: JsonObject? = null
)

@Serializable
data class TraccarPosition(
    val id: Int? = null,
    val deviceId: Int,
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
    val attributes: JsonObject? = null
)

@Serializable
data class TraccarGeofence(
    val id: Int,
    val name: String? = null,
    val description: String? = null,
    val area: String? = null,
    val attributes: JsonObject? = null
)

@Serializable
data class TraccarEvent(
    val id: Int? = null,
    val type: String? = null,
    val eventTime: String? = null,
    val deviceId: Int? = null,
    val positionId: Int? = null,
    val geofenceId: Int? = null,
    val attributes: JsonObject? = null
)

@Serializable
data class TraccarSocketPayload(
    val devices: List<TraccarDevice>? = null,
    val positions: List<TraccarPosition>? = null,
    val events: List<TraccarEvent>? = null
)

@Serializable
data class TraccarSummaryReport(
    val deviceId: Int = 0,
    val deviceName: String? = null,
    val distance: Double? = null,
    val averageSpeed: Double? = null,
    val maxSpeed: Double? = null,
    val engineHours: Double? = null,
    val spentFuel: Double? = null,
    val startOdometer: Double? = null,
    val endOdometer: Double? = null
)

@Serializable
data class TraccarTripReport(
    val deviceId: Int = 0,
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

@Serializable
data class TraccarStopReport(
    val deviceId: Int = 0,
    val deviceName: String? = null,
    val duration: Long? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val address: String? = null,
    val engineHours: Double? = null,
    val spentFuel: Double? = null
)

data class ReportsUiState(
    val selectedDeviceId: Int? = null,
    val rangePreset: ReportRangePreset = ReportRangePreset.TODAY,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val summary: TraccarSummaryReport? = null,
    val trips: List<TraccarTripReport> = emptyList(),
    val stops: List<TraccarStopReport> = emptyList(),
    val lastLoadedMs: Long? = null,
    val isOfflineFallback: Boolean = false
)

data class GeofenceDraftUi(
    val isPlacingOnMap: Boolean = false,
    val center: MapLatLng? = null,
    val radiusMeters: Double = 350.0
)

data class DriveReleaseFile(
    val id: String,
    val name: String,
    val downloadUrl: String,
    val viewUrl: String
)

data class DriveReleaseCandidate(
    val file: DriveReleaseFile,
    val versionNumber: Int,
    val versionName: String
)

data class DriveUpdateCheckResult(
    val currentVersionName: String,
    val currentVersionNumber: Int,
    val checkedAtMs: Long,
    val totalFilesFound: Int,
    val versionedReleasesCount: Int,
    val highestRelease: DriveReleaseCandidate?,
    val isUpdateAvailable: Boolean
)

enum class AppRoute(val title: String) {
    MAP("ViewTrack"),
    FLEET("Fleet Vehicles"),
    REPORTS("Reports"),
    GEOFENCES("Geofence Zones"),
    ALERTS("Alerts & Events"),
    SETTINGS("Settings")
}

@Serializable
data class SubscriptionApiResponse(
    val status: String,
    val plan: String,
    val exp: Long,
    val now: Long,
    val admin: Boolean = false
)

@Serializable
data class StoredSubscriptionData(
    val accountEmail: String,
    val status: String,
    val plan: String,
    val exp: Long,
    val admin: Boolean,
    val lastCheckLocalMs: Long,
    val clockOffsetMs: Long,
    val basicAuth: String? = null
)

enum class SubscriptionGatePhase {
    NONE,
    VERIFYING,
    ALLOWED,
    BLOCKED_EXPIRED,
    BLOCKED_NETWORK
}

data class SubscriptionUiState(
    val phase: SubscriptionGatePhase = SubscriptionGatePhase.NONE,
    val data: StoredSubscriptionData? = null,
    val remainingMs: Long? = null,
    val isChecking: Boolean = false,
    val clockUntrustworthy: Boolean = false
)
