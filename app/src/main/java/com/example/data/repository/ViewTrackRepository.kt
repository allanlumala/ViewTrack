package com.example.data.repository

import android.content.Context
import com.example.BuildConfig
import com.example.data.local.AlertEventEntity
import com.example.data.local.AlertEventType
import com.example.data.local.AppUpdateState
import com.example.data.local.DeviceEntity
import com.example.data.local.DriverAssignmentEntity
import com.example.data.local.GeofenceDeviceStateEntity
import com.example.data.local.GeofenceEntity
import com.example.data.local.PositionEntity
import com.example.data.local.TraccarAuthMode
import com.example.data.local.TraccarConnectionConfig
import com.example.data.local.TraccarPreferences
import com.example.data.local.ViewTrackDao
import com.example.data.remote.DriveUpdateCheckResult
import com.example.data.remote.DriveUpdateService
import com.example.data.remote.TraccarApiService
import com.example.data.remote.TraccarClientManager
import com.example.data.remote.TraccarCommandRequest
import com.example.data.remote.TraccarCreateDeviceRequest
import com.example.data.remote.TraccarCreateGeofenceRequest
import com.example.data.remote.TraccarDevice
import com.example.data.remote.TraccarEvent
import com.example.data.remote.TraccarGeofence
import com.example.data.remote.TraccarPermissionRequest
import com.example.data.remote.TraccarPosition
import com.example.data.remote.TraccarSocketEvent
import com.example.data.remote.TraccarStopReport
import com.example.data.remote.TraccarSummaryReport
import com.example.data.remote.TraccarTripReport
import com.example.domain.AppUpdateScheduler
import com.example.domain.DriveUpdateParser
import com.example.domain.GeofenceNotificationHelper
import com.example.domain.ParsedGeofenceArea
import com.example.domain.SecurityPinHelper
import com.example.domain.TrackingMath
import com.example.domain.VehicleSymbol
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

sealed interface ConnectionStatus {
    data object Disconnected : ConnectionStatus
    data object Connecting : ConnectionStatus
    data class Connected(val serverUrl: String, val userLabel: String, val liveSocket: Boolean) : ConnectionStatus
    data class Error(val message: String) : ConnectionStatus
}

data class DeviceReportsBundle(
    val summary: TraccarSummaryReport?,
    val trips: List<TraccarTripReport>,
    val stops: List<TraccarStopReport>,
    val isOfflineFallback: Boolean = false
)

class ViewTrackRepository(
    private val appContext: Context,
    private val dao: ViewTrackDao,
    private val prefs: TraccarPreferences,
    private val clientManager: TraccarClientManager,
    private val driveUpdateService: DriveUpdateService,
    private val notificationHelper: GeofenceNotificationHelper
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var activeApi: TraccarApiService? = null
    private var activeConfig: TraccarConnectionConfig? = null
    private var socketJob: Job? = null
    private var pollingJob: Job? = null
    private var hasCompletedInitialSyncInSession = false
    private val recentEventDedupe = ConcurrentHashMap<String, Long>()

    private val _connectionStatus = MutableStateFlow<ConnectionStatus>(ConnectionStatus.Disconnected)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _lastSyncTimeMs = MutableStateFlow<Long?>(null)
    val lastSyncTimeMs: StateFlow<Long?> = _lastSyncTimeMs.asStateFlow()

    private val _liveAlerts = MutableSharedFlow<AlertEventEntity>(extraBufferCapacity = 16)
    val liveAlerts: SharedFlow<AlertEventEntity> = _liveAlerts.asSharedFlow()

    val configFlow: Flow<TraccarConnectionConfig> = prefs.configFlow
    val updateStateFlow: Flow<AppUpdateState> = prefs.updateStateFlow
    val devicesFlow: Flow<List<DeviceEntity>> = dao.observeDevices()
    val geofencesFlow: Flow<List<GeofenceEntity>> = dao.observeGeofences()
    val alertsFlow: Flow<List<AlertEventEntity>> = dao.observeAlerts()
    val unreadAlertCountFlow: Flow<Int> = dao.observeUnreadAlertCount()
    val driverAssignmentsFlow: Flow<List<DriverAssignmentEntity>> = dao.observeDriverAssignments()

    fun observeRecentTailPositions(hoursBack: Long = 6L): Flow<List<PositionEntity>> {
        val sinceMs = System.currentTimeMillis() - hoursBack * 3600_000L
        return dao.observeRecentPositions(sinceMs)
    }

    suspend fun autoConnectIfConfigured(): Boolean {
        val cfg = prefs.configFlow.first()
        return if (cfg.autoConnect && cfg.hasCredentials) {
            connectAndSync(cfg).isSuccess
        } else {
            false
        }
    }

    suspend fun connectAndSync(config: TraccarConnectionConfig): Result<String> = withContext(Dispatchers.IO) {
        try {
            _connectionStatus.value = ConnectionStatus.Connecting
            stopBackgroundStreams()
            hasCompletedInitialSyncInSession = false
            recentEventDedupe.clear()
            clientManager.clearCookies()

            val normalizedUrl = TraccarPreferences.DEFAULT_TRACCAR_URL
            val normalizedConfig = config.copy(
                serverUrl = normalizedUrl,
                email = config.email.trim(),
                apiToken = "",
                authMode = TraccarAuthMode.EMAIL_PASSWORD
            )
            var api = clientManager.createApiService(normalizedConfig)

            val user = when (normalizedConfig.authMode) {
                TraccarAuthMode.EMAIL_PASSWORD -> {
                    try {
                        api.createSession(normalizedConfig.email, normalizedConfig.password)
                    } catch (sessionErr: HttpException) {
                        if (sessionErr.code() == 401) {
                            throw sessionErr
                        }
                        // Fallback to Basic Auth verification on /api/devices if /api/session form login isn't accepted
                        val basicApi = clientManager.createApiService(normalizedConfig, forceBasicAuth = true)
                        basicApi.getDevices()
                        api = basicApi
                        null
                    }
                }
                TraccarAuthMode.API_TOKEN -> {
                    api.getSessionWithToken(normalizedConfig.apiToken)
                }
            }

            activeApi = api
            activeConfig = normalizedConfig
            if (normalizedConfig.autoConnect) {
                prefs.saveConnectionConfig(normalizedConfig)
            } else {
                prefs.clearSessionCredentials()
            }

            val label = user?.name?.takeIf { it.isNotBlank() }
                ?: user?.email?.takeIf { it.isNotBlank() }
                ?: normalizedConfig.email.ifBlank { "Token User" }

            _connectionStatus.value = ConnectionStatus.Connected(
                serverUrl = normalizedConfig.serverUrl,
                userLabel = label,
                liveSocket = false
            )

            syncOnceInternal(api, syncGeofences = true)
            startBackgroundStreams(normalizedConfig, api, label)

            Result.success("Signed in as $label")
        } catch (e: Exception) {
            val msg = formatNetworkError(e)
            _connectionStatus.value = ConnectionStatus.Error(msg)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        stopBackgroundStreams()
        try {
            activeApi?.deleteSession()
        } catch (_: Exception) {
        }
        activeApi = null
        activeConfig = null
        hasCompletedInitialSyncInSession = false
        recentEventDedupe.clear()
        clientManager.clearCookies()
        prefs.clearSessionCredentials()
        _connectionStatus.value = ConnectionStatus.Disconnected
    }

    suspend fun syncNow(): Result<Unit> = withContext(Dispatchers.IO) {
        val api = activeApi ?: return@withContext Result.failure(IllegalStateException("Not connected to Traccar"))
        try {
            syncOnceInternal(api, syncGeofences = true)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatNetworkError(e), e))
        }
    }

    private fun startBackgroundStreams(
        config: TraccarConnectionConfig,
        api: TraccarApiService,
        userLabel: String
    ) {
        socketJob = repoScope.launch {
            while (isActive) {
                try {
                    clientManager.openSocketFlow(config).collect { event ->
                        when (event) {
                            TraccarSocketEvent.Connected -> {
                                _connectionStatus.value = ConnectionStatus.Connected(
                                    serverUrl = config.serverUrl,
                                    userLabel = userLabel,
                                    liveSocket = true
                                )
                            }
                            is TraccarSocketEvent.Message -> {
                                handleSocketPayload(
                                    devices = event.payload.devices.orEmpty(),
                                    positions = event.payload.positions.orEmpty(),
                                    events = event.payload.events.orEmpty()
                                )
                            }
                            is TraccarSocketEvent.Disconnected -> {
                                val current = _connectionStatus.value
                                if (current is ConnectionStatus.Connected) {
                                    _connectionStatus.value = current.copy(liveSocket = false)
                                }
                            }
                        }
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Exception) {
                }
                delay(6_000L)
            }
        }

        pollingJob = repoScope.launch {
            while (isActive) {
                val intervalSec = prefs.configFlow.first().pollIntervalSeconds.coerceIn(3, 60)
                delay(intervalSec * 1000L)
                try {
                    syncOnceInternal(api, syncGeofences = true)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun stopBackgroundStreams() {
        socketJob?.cancel()
        socketJob = null
        pollingJob?.cancel()
        pollingJob = null
    }

    private suspend fun syncOnceInternal(api: TraccarApiService, syncGeofences: Boolean) {
        val devices = api.getDevices()
        val positions = api.getLatestPositions()
        val remoteIds = devices.map { it.id }
        val remoteIdSet = remoteIds.toSet()

        val existingBeforeSync = dao.getDevicesOnce()
        val removedDevices = existingBeforeSync.filter { it.id !in remoteIdSet }
        if (removedDevices.isNotEmpty()) {
            if (remoteIds.isEmpty()) {
                dao.clearDevices()
                dao.clearPositions()
                dao.clearGeofenceStates()
            } else {
                dao.deleteDevicesNotIn(remoteIds)
                dao.deletePositionsNotIn(remoteIds)
                dao.deleteGeofenceStatesNotIn(remoteIds)
            }
            val now = System.currentTimeMillis()
            for (removed in removedDevices) {
                emitRealtimeAlert(
                    AlertEventEntity(
                        deviceId = removed.id,
                        deviceName = removed.name,
                        geofenceId = null,
                        geofenceName = null,
                        eventType = AlertEventType.DEVICE_REMOVED,
                        message = "${removed.name} was deleted from Traccar",
                        latitude = removed.latitude.takeIf { it != 0.0 },
                        longitude = removed.longitude.takeIf { it != 0.0 },
                        timestampMs = now
                    ),
                    notifyTitle = "${AlertEventType.DEVICE_REMOVED.label}: ${removed.name}"
                )
            }
        }

        val reportDiffs = hasCompletedInitialSyncInSession
        if (syncGeofences) {
            runCatching { api.getGeofences() }.onSuccess { remoteGeofences ->
                mergeRemoteGeofences(remoteGeofences, reportLiveChanges = reportDiffs)
            }
        }
        val activePositions = positions.filter { it.deviceId in remoteIdSet }
        mergeDevicesAndPositions(devices, activePositions, reportLiveChanges = reportDiffs)
        hasCompletedInitialSyncInSession = true
        _lastSyncTimeMs.value = System.currentTimeMillis()
        val oneDayAgo = System.currentTimeMillis() - 24L * 3600_000L
        dao.pruneOldLivePositions(oneDayAgo)
    }

    private suspend fun handleSocketPayload(
        devices: List<TraccarDevice>,
        positions: List<TraccarPosition>,
        events: List<TraccarEvent>
    ) {
        if (devices.isNotEmpty() || positions.isNotEmpty()) {
            mergeDevicesAndPositions(devices, positions, reportLiveChanges = true)
            _lastSyncTimeMs.value = System.currentTimeMillis()
        }
        for (ev in events) {
            val evId = ev.id ?: 0L
            if (evId > 0L && !shouldEmitEvent("ws_ev:$evId", cooldownMs = 60_000L)) {
                continue
            }
            val evType = ev.type.orEmpty().trim()
            if (evType.isEmpty()) continue
            val evDeviceId = ev.deviceId ?: 0L
            val device = evDeviceId.takeIf { it > 0L }?.let { dao.getDeviceById(it) }
            val devName = device?.name ?: if (evDeviceId > 0L) "Vehicle #$evDeviceId" else "Traccar"
            val ts = TrackingMath.parseIsoTimestamp(ev.eventTime) ?: System.currentTimeMillis()

            if (evType.equals("geofenceEnter", ignoreCase = true) ||
                evType.equals("geofenceExit", ignoreCase = true)
            ) {
                val geofence = ev.geofenceId?.let { dao.getGeofenceByRemoteId(it) }
                val isEnter = evType.equals("geofenceEnter", ignoreCase = true)
                val alertType = if (isEnter) AlertEventType.GEOFENCE_ENTER else AlertEventType.GEOFENCE_EXIT
                val zoneName = geofence?.name ?: "Zone #${ev.geofenceId ?: 0}"
                val msg = if (isEnter) "$devName entered $zoneName" else "$devName exited $zoneName"
                emitRealtimeAlert(
                    AlertEventEntity(
                        deviceId = evDeviceId,
                        deviceName = devName,
                        geofenceId = geofence?.id,
                        geofenceName = zoneName,
                        eventType = alertType,
                        message = msg,
                        latitude = device?.latitude,
                        longitude = device?.longitude,
                        timestampMs = ts
                    ),
                    notifyTitle = alertType.label,
                    notificationId = (evDeviceId * 1000 + (ev.geofenceId ?: 0L)).toInt()
                )
                continue
            }

            if (evType.equals("deviceOnline", ignoreCase = true) ||
                evType.equals("deviceOffline", ignoreCase = true)
            ) {
                continue
            }

            var notifyTitle: String? = null
            val message = when {
                evType.equals("deviceUnknown", ignoreCase = true) -> {
                    markDedupe("status:$evDeviceId:unknown")
                    "$devName connection status is unknown"
                }
                evType.equals("deviceMoving", ignoreCase = true) -> "$devName started moving"
                evType.equals("deviceStopped", ignoreCase = true) -> "$devName stopped"
                evType.equals("ignitionOn", ignoreCase = true) -> "$devName ignition turned ON"
                evType.equals("ignitionOff", ignoreCase = true) -> "$devName ignition turned OFF"
                evType.equals("alarm", ignoreCase = true) -> {
                    val alarmName = ev.attributes?.get("alarm")?.toString()?.takeIf { it.isNotBlank() } ?: "general"
                    notifyTitle = "Alarm: $devName"
                    "$devName triggered $alarmName alarm"
                }
                evType.equals("deviceOverspeed", ignoreCase = true) -> {
                    notifyTitle = "Overspeed: $devName"
                    "$devName exceeded speed limit"
                }
                evType.equals("commandResult", ignoreCase = true) -> {
                    val resultText = ev.attributes?.get("result")?.toString()?.takeIf { it.isNotBlank() }
                    notifyTitle = "Command Update: $devName"
                    if (resultText != null) "$devName command result: $resultText" else "$devName command acknowledged"
                }
                evType.equals("maintenance", ignoreCase = true) -> "$devName maintenance alert"
                evType.equals("driverChanged", ignoreCase = true) -> "$devName driver changed"
                else -> "$devName: ${humanizeEventType(evType)}"
            }

            emitRealtimeAlert(
                AlertEventEntity(
                    deviceId = evDeviceId,
                    deviceName = devName,
                    geofenceId = null,
                    geofenceName = null,
                    eventType = AlertEventType.SERVER_EVENT,
                    message = message,
                    latitude = device?.latitude?.takeIf { it != 0.0 },
                    longitude = device?.longitude?.takeIf { it != 0.0 },
                    timestampMs = ts
                ),
                notifyTitle = notifyTitle,
                notificationId = (evDeviceId * 31L + evType.hashCode()).toInt()
            )
        }
    }

    private suspend fun mergeDevicesAndPositions(
        remoteDevices: List<TraccarDevice>,
        remotePositions: List<TraccarPosition>,
        reportLiveChanges: Boolean
    ) {
        val existingMap = dao.getDevicesOnce().associateBy { it.id }.toMutableMap()
        val posByDevice = remotePositions.associateBy { it.deviceId }

        val newPositions = mutableListOf<PositionEntity>()
        for (pos in remotePositions) {
            val fixMs = TrackingMath.parseIsoTimestamp(pos.fixTime)
                ?: TrackingMath.parseIsoTimestamp(pos.deviceTime)
                ?: TrackingMath.parseIsoTimestamp(pos.serverTime)
                ?: System.currentTimeMillis()
            val motionAttr = (pos.attributes?.get("motion") as? Boolean) ?: false
            val ignitionAttr = pos.attributes?.get("ignition") as? Boolean
            newPositions.add(
                PositionEntity(
                    traccarId = pos.id ?: 0L,
                    deviceId = pos.deviceId,
                    latitude = pos.latitude,
                    longitude = pos.longitude,
                    speedKnots = pos.speed ?: 0.0,
                    course = pos.course ?: 0.0,
                    altitude = pos.altitude ?: 0.0,
                    fixTimeMs = fixMs,
                    motion = motionAttr,
                    ignition = ignitionAttr,
                    isHistoricalCache = false
                )
            )
        }
        if (newPositions.isNotEmpty()) {
            dao.insertPositionsIgnore(newPositions)
        }

        val updatedDevices = mutableListOf<DeviceEntity>()
        val targetDeviceIds = (remoteDevices.map { it.id } + posByDevice.keys).distinct()
        val remoteDeviceMap = remoteDevices.associateBy { it.id }
        val now = System.currentTimeMillis()

        for (deviceId in targetDeviceIds) {
            val existing = existingMap[deviceId]
            val remote = remoteDeviceMap[deviceId]
            val pos = posByDevice[deviceId]

            val name = remote?.name?.takeIf { it.isNotBlank() } ?: existing?.name ?: "Device #$deviceId"
            val uniqueId = remote?.uniqueId?.takeIf { it.isNotBlank() } ?: existing?.uniqueId ?: deviceId.toString()
            val status = remote?.status ?: existing?.status ?: "online"
            val category = remote?.category ?: existing?.category
            val symbol = VehicleSymbol.fromCategory(category)

            val lat = pos?.latitude ?: existing?.latitude ?: 0.0
            val lng = pos?.longitude ?: existing?.longitude ?: 0.0
            val speedKnots = pos?.speed ?: existing?.speedKnots ?: 0.0
            val course = pos?.course ?: existing?.course ?: 0.0
            val altitude = pos?.altitude ?: existing?.altitude ?: 0.0
            val motionAttr = pos?.attributes?.get("motion") as? Boolean
            val ignitionAttr = (pos?.attributes?.get("ignition") as? Boolean) ?: existing?.ignition
            val batteryAttr = (pos?.attributes?.get("batteryLevel") as? Number)?.toDouble()
                ?: existing?.batteryLevel
            val blockedAttr = pos?.attributes?.get("blocked") as? Boolean
            val address = pos?.address ?: existing?.address

            val fixMs = pos?.let {
                TrackingMath.parseIsoTimestamp(it.fixTime)
                    ?: TrackingMath.parseIsoTimestamp(it.deviceTime)
                    ?: TrackingMath.parseIsoTimestamp(it.serverTime)
            } ?: remote?.lastUpdate?.let { TrackingMath.parseIsoTimestamp(it) }
                ?: existing?.lastUpdateMs
                ?: now

            val currentlyMoving = TrackingMath.isMoving(speedKnots, motionAttr)
            val parkedSinceMs = if (currentlyMoving) {
                null
            } else {
                existing?.parkedSinceMs ?: computeParkedSinceFromHistory(deviceId, fixMs)
            }

            val updated = DeviceEntity(
                id = deviceId,
                name = name,
                uniqueId = uniqueId,
                status = status,
                category = category,
                vehicleSymbol = symbol,
                lastUpdateMs = fixMs,
                latitude = lat,
                longitude = lng,
                speedKnots = speedKnots,
                course = course,
                altitude = altitude,
                motion = currentlyMoving,
                parkedSinceMs = parkedSinceMs,
                engineCut = blockedAttr ?: existing?.engineCut ?: false,
                ignition = ignitionAttr,
                batteryLevel = batteryAttr,
                address = address
            )
            updatedDevices.add(updated)

            if (reportLiveChanges) {
                if (existing == null && remote != null) {
                    emitRealtimeAlert(
                        AlertEventEntity(
                            deviceId = deviceId,
                            deviceName = name,
                            geofenceId = null,
                            geofenceName = null,
                            eventType = AlertEventType.DEVICE_ADDED,
                            message = "$name was added on Traccar",
                            latitude = lat.takeIf { it != 0.0 },
                            longitude = lng.takeIf { it != 0.0 },
                            timestampMs = now
                        )
                    )
                } else if (existing != null) {
                    if (remote != null && remote.name?.takeIf { it.isNotBlank() } != null && name != existing.name) {
                        emitRealtimeAlert(
                            AlertEventEntity(
                                deviceId = deviceId,
                                deviceName = name,
                                geofenceId = null,
                                geofenceName = null,
                                eventType = AlertEventType.DEVICE_UPDATED,
                                message = "${existing.name} was renamed to $name",
                                latitude = lat.takeIf { it != 0.0 },
                                longitude = lng.takeIf { it != 0.0 },
                                timestampMs = now
                            )
                        )
                    }
                    if (remote != null && updated.vehicleSymbol != existing.vehicleSymbol) {
                        emitRealtimeAlert(
                            AlertEventEntity(
                                deviceId = deviceId,
                                deviceName = name,
                                geofenceId = null,
                                geofenceName = null,
                                eventType = AlertEventType.DEVICE_UPDATED,
                                message = "$name vehicle type updated to ${updated.vehicleSymbol.label}",
                                latitude = lat.takeIf { it != 0.0 },
                                longitude = lng.takeIf { it != 0.0 },
                                timestampMs = now
                            )
                        )
                    }
                    if (remote != null &&
                        !status.equals(existing.status, ignoreCase = true) &&
                        !status.equals("online", ignoreCase = true) &&
                        !status.equals("offline", ignoreCase = true)
                    ) {
                        val statusKey = "status:$deviceId:${status.lowercase()}"
                        if (shouldEmitEvent(statusKey, cooldownMs = 15_000L)) {
                            emitRealtimeAlert(
                                AlertEventEntity(
                                    deviceId = deviceId,
                                    deviceName = name,
                                    geofenceId = null,
                                    geofenceName = null,
                                    eventType = AlertEventType.SERVER_EVENT,
                                    message = "$name status changed to $status",
                                    latitude = lat.takeIf { it != 0.0 },
                                    longitude = lng.takeIf { it != 0.0 },
                                    timestampMs = now
                                )
                            )
                        }
                    }
                    if (blockedAttr != null && blockedAttr != existing.engineCut) {
                        val engineKey = "engine:$deviceId:$blockedAttr"
                        if (shouldEmitEvent(engineKey, cooldownMs = 15_000L)) {
                            emitRealtimeAlert(
                                AlertEventEntity(
                                    deviceId = deviceId,
                                    deviceName = name,
                                    geofenceId = null,
                                    geofenceName = null,
                                    eventType = if (blockedAttr) AlertEventType.ENGINE_CUT else AlertEventType.ENGINE_START,
                                    message = if (blockedAttr) "$name engine cut active on Traccar" else "$name engine restored on Traccar",
                                    latitude = lat.takeIf { it != 0.0 },
                                    longitude = lng.takeIf { it != 0.0 },
                                    timestampMs = now
                                )
                            )
                        }
                    }
                }
            }

            if (pos != null && (lat != 0.0 || lng != 0.0)) {
                evaluateLocalGeofences(updated)
            }
        }

        if (updatedDevices.isNotEmpty()) {
            dao.upsertDevices(updatedDevices)
        }
    }

    private suspend fun computeParkedSinceFromHistory(deviceId: Long, fallbackFixMs: Long): Long {
        val recent = dao.getLatestPositionsForDevice(deviceId, 40)
        for (item in recent) {
            if (TrackingMath.isMoving(item.speedKnots, item.motion)) {
                return item.fixTimeMs
            }
        }
        return recent.lastOrNull()?.fixTimeMs ?: fallbackFixMs
    }

    private suspend fun evaluateLocalGeofences(device: DeviceEntity) {
        val geofences = dao.getEnabledGeofencesOnce()
        val now = System.currentTimeMillis()
        for (zone in geofences) {
            if (zone.assignedDeviceId != null && zone.assignedDeviceId != device.id) continue

            val isInsideNow = TrackingMath.isPointInsideGeofence(device.latitude, device.longitude, zone)
            val prevState = dao.getGeofenceDeviceState(device.id, zone.id)

            if (prevState == null) {
                dao.upsertGeofenceDeviceState(
                    GeofenceDeviceStateEntity(
                        deviceId = device.id,
                        geofenceId = zone.id,
                        isInside = isInsideNow,
                        lastTransitionMs = now
                    )
                )
            } else if (prevState.isInside != isInsideNow) {
                dao.upsertGeofenceDeviceState(
                    GeofenceDeviceStateEntity(
                        deviceId = device.id,
                        geofenceId = zone.id,
                        isInside = isInsideNow,
                        lastTransitionMs = now
                    )
                )
                val shouldNotify = (isInsideNow && zone.alertOnEnter) || (!isInsideNow && zone.alertOnExit)
                if (shouldNotify) {
                    val eventType = if (isInsideNow) AlertEventType.GEOFENCE_ENTER else AlertEventType.GEOFENCE_EXIT
                    val msg = if (isInsideNow) {
                        "${device.name} entered ${zone.name}"
                    } else {
                        "${device.name} left ${zone.name}"
                    }
                    val alert = AlertEventEntity(
                        deviceId = device.id,
                        deviceName = device.name,
                        geofenceId = zone.id,
                        geofenceName = zone.name,
                        eventType = eventType,
                        message = msg,
                        latitude = device.latitude,
                        longitude = device.longitude,
                        timestampMs = now
                    )
                    dao.insertAlert(alert)
                    _liveAlerts.tryEmit(alert)
                    notificationHelper.showGeofenceAlert(
                        notificationId = ((device.id * 1000L + zone.id) % Int.MAX_VALUE).toInt(),
                        title = "${eventType.label}: ${zone.name}",
                        body = msg
                    )
                }
            }
        }
    }

    private suspend fun mergeRemoteGeofences(
        remoteList: List<TraccarGeofence>,
        reportLiveChanges: Boolean
    ) {
        val now = System.currentTimeMillis()
        val remoteIds = remoteList.map { it.id }.toSet()
        val localRemoteGeofences = dao.getAllGeofencesOnce().filter { it.remoteId != null }
        for (local in localRemoteGeofences) {
            if (local.remoteId !in remoteIds) {
                dao.deleteGeofenceStates(local.id)
                dao.deleteGeofenceById(local.id)
                if (reportLiveChanges) {
                    emitRealtimeAlert(
                        AlertEventEntity(
                            deviceId = local.assignedDeviceId ?: 0L,
                            deviceName = "Traccar Geofences",
                            geofenceId = local.id,
                            geofenceName = local.name,
                            eventType = AlertEventType.SERVER_EVENT,
                            message = "Geofence '${local.name}' was deleted on Traccar",
                            latitude = local.centerLat,
                            longitude = local.centerLng,
                            timestampMs = now
                        )
                    )
                }
            }
        }

        for (remote in remoteList) {
            val existing = dao.getGeofenceByRemoteId(remote.id)
            val area = remote.area ?: continue
            val parsed = TrackingMath.parseWktGeofence(area) ?: continue
            val (centerLat, centerLng, radius, polyJson) = when (parsed) {
                is ParsedGeofenceArea.Circle -> Quadruple(parsed.centerLat, parsed.centerLng, parsed.radiusMeters, null)
                is ParsedGeofenceArea.Polygon -> {
                    val avgLat = parsed.points.map { it.lat }.average()
                    val avgLng = parsed.points.map { it.lng }.average()
                    Quadruple(avgLat, avgLng, 200.0, TrackingMath.serializePolygonPoints(parsed.points))
                }
            }
            val zoneName = remote.name ?: "Zone #${remote.id}"
            val entity = GeofenceEntity(
                id = existing?.id ?: 0,
                remoteId = remote.id,
                name = zoneName,
                description = remote.description ?: "",
                areaWkt = area,
                centerLat = centerLat,
                centerLng = centerLng,
                radiusMeters = radius,
                polygonPointsJson = polyJson,
                alertOnEnter = existing?.alertOnEnter ?: true,
                alertOnExit = existing?.alertOnExit ?: true,
                isEnabled = existing?.isEnabled ?: true,
                assignedDeviceId = existing?.assignedDeviceId
            )
            dao.upsertGeofence(entity)

            if (reportLiveChanges) {
                if (existing == null) {
                    emitRealtimeAlert(
                        AlertEventEntity(
                            deviceId = 0L,
                            deviceName = "Traccar Geofences",
                            geofenceId = null,
                            geofenceName = zoneName,
                            eventType = AlertEventType.SERVER_EVENT,
                            message = "Geofence '$zoneName' was added on Traccar",
                            latitude = centerLat,
                            longitude = centerLng,
                            timestampMs = now
                        )
                    )
                } else if (existing.name != zoneName || existing.areaWkt != area) {
                    emitRealtimeAlert(
                        AlertEventEntity(
                            deviceId = existing.assignedDeviceId ?: 0L,
                            deviceName = "Traccar Geofences",
                            geofenceId = existing.id,
                            geofenceName = zoneName,
                            eventType = AlertEventType.SERVER_EVENT,
                            message = "Geofence '$zoneName' was updated on Traccar",
                            latitude = centerLat,
                            longitude = centerLng,
                            timestampMs = now
                        )
                    )
                }
            }
        }
    }

    suspend fun createGeofence(
        name: String,
        description: String,
        centerLat: Double,
        centerLng: Double,
        radiusMeters: Double,
        alertOnEnter: Boolean,
        alertOnExit: Boolean,
        assignedDeviceId: Long?,
        syncToServer: Boolean
    ): Result<GeofenceEntity> = withContext(Dispatchers.IO) {
        val wkt = TrackingMath.formatCircleWkt(centerLat, centerLng, radiusMeters)
        var remoteId: Long? = null
        val api = activeApi
        if (syncToServer && api != null) {
            runCatching {
                val created = api.createGeofence(
                    TraccarCreateGeofenceRequest(
                        name = name.trim(),
                        description = description.trim(),
                        area = wkt
                    )
                )
                remoteId = created.id
                val devicesToLink = if (assignedDeviceId != null) {
                    listOf(assignedDeviceId)
                } else {
                    dao.getDevicesOnce().map { it.id }
                }
                for (devId in devicesToLink) {
                    runCatching {
                        api.linkPermission(TraccarPermissionRequest(deviceId = devId, geofenceId = created.id))
                    }
                }
            }
        }
        val entity = GeofenceEntity(
            remoteId = remoteId,
            name = name.trim(),
            description = description.trim(),
            areaWkt = wkt,
            centerLat = centerLat,
            centerLng = centerLng,
            radiusMeters = radiusMeters,
            alertOnEnter = alertOnEnter,
            alertOnExit = alertOnExit,
            isEnabled = true,
            assignedDeviceId = assignedDeviceId
        )
        val newId = dao.upsertGeofence(entity)
        val saved = entity.copy(id = newId)

        val now = System.currentTimeMillis()
        for (dev in dao.getDevicesOnce()) {
            if (assignedDeviceId != null && assignedDeviceId != dev.id) continue
            if (dev.latitude == 0.0 && dev.longitude == 0.0) continue
            val inside = TrackingMath.isPointInsideGeofence(dev.latitude, dev.longitude, saved)
            dao.upsertGeofenceDeviceState(
                GeofenceDeviceStateEntity(
                    deviceId = dev.id,
                    geofenceId = saved.id,
                    isInside = inside,
                    lastTransitionMs = now
                )
            )
        }
        Result.success(saved)
    }

    suspend fun toggleGeofence(geofence: GeofenceEntity) = withContext(Dispatchers.IO) {
        dao.updateGeofence(geofence.copy(isEnabled = !geofence.isEnabled))
    }

    suspend fun deleteGeofence(geofence: GeofenceEntity) = withContext(Dispatchers.IO) {
        val api = activeApi
        if (api != null && geofence.remoteId != null) {
            runCatching { api.deleteGeofence(geofence.remoteId) }
        }
        dao.deleteGeofenceStates(geofence.id)
        dao.deleteGeofenceById(geofence.id)
    }

    suspend fun addDeviceToTraccar(
        name: String,
        uniqueId: String,
        symbol: VehicleSymbol
    ): Result<DeviceEntity> = withContext(Dispatchers.IO) {
        val api = activeApi ?: return@withContext Result.failure(
            IllegalStateException("Connect to a Traccar server first to register devices.")
        )
        try {
            val created = api.createDevice(
                TraccarCreateDeviceRequest(
                    name = name.trim(),
                    uniqueId = uniqueId.trim(),
                    category = symbol.traccarCategory
                )
            )
            val entity = DeviceEntity(
                id = created.id,
                name = created.name ?: name.trim(),
                uniqueId = created.uniqueId ?: uniqueId.trim(),
                status = created.status ?: "offline",
                category = created.category,
                vehicleSymbol = symbol,
                lastUpdateMs = System.currentTimeMillis(),
                latitude = 0.0,
                longitude = 0.0,
                speedKnots = 0.0,
                course = 0.0,
                altitude = 0.0,
                motion = false,
                parkedSinceMs = System.currentTimeMillis(),
                engineCut = false,
                ignition = null,
                batteryLevel = null,
                address = null
            )
            dao.upsertDevice(entity)
            Result.success(entity)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatNetworkError(e), e))
        }
    }

    suspend fun sendEngineCommand(device: DeviceEntity, cutEngine: Boolean): Result<String> = withContext(Dispatchers.IO) {
        val api = activeApi ?: return@withContext Result.failure(
            IllegalStateException("Connect to Traccar server to dispatch engine commands.")
        )
        val commandType = if (cutEngine) "engineStop" else "engineResume"
        val label = if (cutEngine) "Engine Cut" else "Engine Start"
        try {
            val response = api.sendCommand(
                TraccarCommandRequest(
                    deviceId = device.id,
                    type = commandType
                )
            )
            if (response.isSuccessful) {
                markDedupe("engine:${device.id}:$cutEngine")
                dao.updateEngineCutState(device.id, cutEngine)
                val alert = AlertEventEntity(
                    deviceId = device.id,
                    deviceName = device.name,
                    geofenceId = null,
                    geofenceName = null,
                    eventType = if (cutEngine) AlertEventType.ENGINE_CUT else AlertEventType.ENGINE_START,
                    message = "$label ($commandType) dispatched to ${device.name}",
                    latitude = device.latitude,
                    longitude = device.longitude,
                    timestampMs = System.currentTimeMillis()
                )
                dao.insertAlert(alert)
                Result.success("$label command sent to ${device.name}")
            } else {
                val errBody = response.errorBody()?.string()?.takeIf { it.isNotBlank() }
                Result.failure(
                    IllegalStateException(
                        "Server rejected $label (${response.code()}): ${errBody ?: response.message()}"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatNetworkError(e), e))
        }
    }

    suspend fun fetchHistoricalRoute(
        deviceId: Long,
        fromMs: Long,
        toMs: Long
    ): Result<List<PositionEntity>> = withContext(Dispatchers.IO) {
        val api = activeApi
        if (api != null) {
            try {
                val fromIso = TrackingMath.formatIsoUtc(fromMs)
                val toIso = TrackingMath.formatIsoUtc(toMs)
                val remote = runCatching {
                    api.getRouteReport(deviceId, fromIso, toIso)
                }.getOrElse {
                    api.getHistoricalPositions(deviceId, fromIso, toIso)
                }

                val entities = remote.map { pos ->
                    val fixMs = TrackingMath.parseIsoTimestamp(pos.fixTime)
                        ?: TrackingMath.parseIsoTimestamp(pos.deviceTime)
                        ?: TrackingMath.parseIsoTimestamp(pos.serverTime)
                        ?: fromMs
                    val motionAttr = (pos.attributes?.get("motion") as? Boolean)
                        ?: ((pos.speed ?: 0.0) > 1.0)
                    val ignitionAttr = pos.attributes?.get("ignition") as? Boolean
                    PositionEntity(
                        traccarId = pos.id ?: 0L,
                        deviceId = pos.deviceId,
                        latitude = pos.latitude,
                        longitude = pos.longitude,
                        speedKnots = pos.speed ?: 0.0,
                        course = pos.course ?: 0.0,
                        altitude = pos.altitude ?: 0.0,
                        fixTimeMs = fixMs,
                        motion = motionAttr,
                        ignition = ignitionAttr,
                        isHistoricalCache = true
                    )
                }.sortedBy { it.fixTimeMs }

                if (entities.isNotEmpty()) {
                    dao.insertPositionsIgnore(entities)
                    return@withContext Result.success(entities)
                }
            } catch (_: Exception) {
            }
        }

        val cached = dao.getPositionsInRange(deviceId, fromMs, toMs)
        if (cached.isNotEmpty()) {
            Result.success(cached)
        } else if (api == null) {
            Result.failure(IllegalStateException("No offline cached route found for this period. Connect to Traccar to download history."))
        } else {
            Result.success(emptyList())
        }
    }

    suspend fun markAllAlertsRead() = withContext(Dispatchers.IO) {
        dao.markAllAlertsRead()
    }

    suspend fun clearAlerts() = withContext(Dispatchers.IO) {
        dao.clearAlerts()
    }

    suspend fun setUseMetricUnits(metric: Boolean) = withContext(Dispatchers.IO) {
        prefs.setUseMetricUnits(metric)
    }

    suspend fun setPollIntervalSeconds(seconds: Int) = withContext(Dispatchers.IO) {
        prefs.setPollIntervalSeconds(seconds)
    }

    suspend fun setMapType(mapType: com.example.data.local.TraccarMapType) = withContext(Dispatchers.IO) {
        prefs.setMapType(mapType)
    }

    suspend fun setDarkMode(enabled: Boolean) = withContext(Dispatchers.IO) {
        prefs.setDarkMode(enabled)
    }

    suspend fun setEngineLockEnabled(enabled: Boolean) = withContext(Dispatchers.IO) {
        prefs.setEngineLockEnabled(enabled)
    }

    suspend fun saveEnginePin(pin: String): Result<Unit> = withContext(Dispatchers.IO) {
        val clean = pin.trim()
        if (!SecurityPinHelper.isValidPinFormat(clean)) {
            return@withContext Result.failure(IllegalArgumentException("PIN must be 4 to 6 digits."))
        }
        val hash = SecurityPinHelper.hashPin(clean)
        prefs.setEnginePinHash(hash)
        prefs.setEngineLockEnabled(true)
        Result.success(Unit)
    }

    suspend fun clearEnginePin() = withContext(Dispatchers.IO) {
        prefs.setEnginePinHash("")
    }

    suspend fun verifyEnginePin(pin: String): Boolean = withContext(Dispatchers.IO) {
        val hash = prefs.configFlow.first().enginePinHash
        if (hash.isBlank()) return@withContext false
        SecurityPinHelper.verifyPin(pin.trim(), hash)
    }

    suspend fun saveDriverAssignment(deviceId: Long, name: String, phone: String) = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        if (cleanName.isBlank() && cleanPhone.isBlank()) {
            dao.deleteDriverAssignment(deviceId)
        } else {
            dao.upsertDriverAssignment(
                DriverAssignmentEntity(
                    deviceId = deviceId,
                    driverName = cleanName,
                    driverPhone = cleanPhone
                )
            )
        }
    }

    suspend fun removeDriverAssignment(deviceId: Long) = withContext(Dispatchers.IO) {
        dao.deleteDriverAssignment(deviceId)
    }

    suspend fun fetchDeviceReports(
        deviceId: Long,
        fromMs: Long,
        toMs: Long
    ): Result<DeviceReportsBundle> = withContext(Dispatchers.IO) {
        val api = activeApi
        if (api != null) {
            try {
                val fromIso = TrackingMath.formatIsoUtc(fromMs)
                val toIso = TrackingMath.formatIsoUtc(toMs)
                val bundle = coroutineScope {
                    val summaryDef = async {
                        runCatching { api.getSummaryReport(deviceId, fromIso, toIso).firstOrNull() }.getOrNull()
                    }
                    val tripsDef = async {
                        runCatching { api.getTripsReport(deviceId, fromIso, toIso) }.getOrDefault(emptyList())
                    }
                    val stopsDef = async {
                        runCatching { api.getStopsReport(deviceId, fromIso, toIso) }.getOrDefault(emptyList())
                    }
                    DeviceReportsBundle(
                        summary = summaryDef.await(),
                        trips = tripsDef.await().sortedByDescending {
                            TrackingMath.parseIsoTimestamp(it.startTime) ?: 0L
                        },
                        stops = stopsDef.await().sortedByDescending {
                            TrackingMath.parseIsoTimestamp(it.startTime) ?: 0L
                        },
                        isOfflineFallback = false
                    )
                }
                if (bundle.summary != null || bundle.trips.isNotEmpty() || bundle.stops.isNotEmpty()) {
                    return@withContext Result.success(bundle)
                }
                // Fall through to local summary check if server returned empty arrays
                return@withContext Result.success(bundle)
            } catch (_: Exception) {
                // Fall through to offline cached calculation
            }
        }

        val cached = dao.getPositionsInRange(deviceId, fromMs, toMs).sortedBy { it.fixTimeMs }
        if (cached.size >= 2) {
            var totalDist = 0.0
            var maxSpeedKnots = 0.0
            var movingMs = 0L
            for (i in 1 until cached.size) {
                val prev = cached[i - 1]
                val curr = cached[i]
                totalDist += TrackingMath.haversineDistanceMeters(
                    prev.latitude, prev.longitude, curr.latitude, curr.longitude
                )
                if (curr.speedKnots > maxSpeedKnots) maxSpeedKnots = curr.speedKnots
                val dt = (curr.fixTimeMs - prev.fixTimeMs).coerceIn(0L, 10 * 60_000L)
                if (TrackingMath.isMoving(curr.speedKnots, curr.motion)) {
                    movingMs += dt
                }
            }
            val avgSpeedKnots = if (movingMs > 0L) {
                (totalDist / (movingMs / 1000.0)) / 0.514444
            } else 0.0
            return@withContext Result.success(
                DeviceReportsBundle(
                    summary = TraccarSummaryReport(
                        deviceId = deviceId,
                        distance = totalDist,
                        averageSpeed = avgSpeedKnots,
                        maxSpeed = maxSpeedKnots,
                        engineHours = movingMs
                    ),
                    trips = emptyList(),
                    stops = emptyList(),
                    isOfflineFallback = true
                )
            )
        }

        if (api == null) {
            Result.failure(IllegalStateException("Connect to Traccar to load trip, stop & summary reports."))
        } else {
            Result.success(DeviceReportsBundle(summary = null, trips = emptyList(), stops = emptyList()))
        }
    }

    suspend fun clearLocalCache() = withContext(Dispatchers.IO) {
        dao.clearPositions()
        dao.clearAlerts()
    }

    suspend fun saveDriveUpdateSettings(folderInput: String, apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val trimmedFolder = folderInput.trim()
        if (trimmedFolder.isNotEmpty() && DriveUpdateParser.extractDriveFolderId(trimmedFolder) == null) {
            return@withContext Result.failure(
                IllegalArgumentException("Could not find a Google Drive folder ID in that link.")
            )
        }
        prefs.saveDriveUpdateSettings(trimmedFolder, apiKey)
        val state = prefs.updateStateFlow.first()
        AppUpdateScheduler.syncSchedule(
            context = appContext,
            enabled = state.autoUpdateCheckEnabled,
            hasDriveFolder = DriveUpdateParser.extractDriveFolderId(state.driveFolderInput) != null
        )
        Result.success(
            if (trimmedFolder.isEmpty()) "Google Drive update folder cleared"
            else "Google Drive update folder saved"
        )
    }

    suspend fun setAutoUpdateCheckEnabled(enabled: Boolean) = withContext(Dispatchers.IO) {
        prefs.setAutoUpdateCheckEnabled(enabled)
        val state = prefs.updateStateFlow.first()
        AppUpdateScheduler.syncSchedule(
            context = appContext,
            enabled = enabled,
            hasDriveFolder = DriveUpdateParser.extractDriveFolderId(state.driveFolderInput) != null
        )
    }

    suspend fun ensureUpdateScheduleAndCheckIfDue() = withContext(Dispatchers.IO) {
        val state = prefs.updateStateFlow.first()
        val hasFolder = DriveUpdateParser.extractDriveFolderId(state.driveFolderInput) != null
        AppUpdateScheduler.syncSchedule(
            context = appContext,
            enabled = state.autoUpdateCheckEnabled,
            hasDriveFolder = hasFolder
        )
        if (!state.autoUpdateCheckEnabled || !hasFolder) return@withContext
        val lastCheck = state.lastUpdateCheckMs
        val isDue = lastCheck == null ||
            (System.currentTimeMillis() - lastCheck) >= TraccarPreferences.UPDATE_CHECK_INTERVAL_MS
        if (isDue) {
            checkForAppUpdatesNow(notifyIfUpdateFound = true)
        }
    }

    suspend fun runScheduledDriveUpdateCheck(): Result<DriveUpdateCheckResult> {
        val state = prefs.updateStateFlow.first()
        if (!state.autoUpdateCheckEnabled || DriveUpdateParser.extractDriveFolderId(state.driveFolderInput) == null) {
            return Result.success(
                DriveUpdateCheckResult(
                    currentVersionName = BuildConfig.VERSION_NAME,
                    currentVersionNumber = DriveUpdateParser.parseReleaseNumber(BuildConfig.VERSION_NAME)
                        ?: BuildConfig.VERSION_CODE,
                    checkedAtMs = System.currentTimeMillis(),
                    totalFilesFound = 0,
                    versionedReleasesCount = 0,
                    highestRelease = null,
                    isUpdateAvailable = false
                )
            )
        }
        return checkForAppUpdatesNow(notifyIfUpdateFound = true)
    }

    suspend fun checkForAppUpdatesNow(notifyIfUpdateFound: Boolean = true): Result<DriveUpdateCheckResult> =
        withContext(Dispatchers.IO) {
            val state = prefs.updateStateFlow.first()
            val result = driveUpdateService.checkForUpdate(
                folderInput = state.driveFolderInput,
                apiKey = state.driveApiKey,
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE
            )
            result.onSuccess { check ->
                val highest = check.highestRelease
                val statusMsg = when {
                    check.isUpdateAvailable && highest != null ->
                        "Update ${highest.versionName} available (${highest.file.name})"
                    highest != null ->
                        "Up to date (${check.currentVersionName}; latest on Drive is ${highest.versionName})"
                    check.totalFilesFound == 0 ->
                        "No files found in the Google Drive folder"
                    else ->
                        "No VT<N> release files found (${check.totalFilesFound} files scanned)"
                }

                prefs.saveUpdateCheckResult(
                    checkedAtMs = check.checkedAtMs,
                    statusMessage = statusMsg,
                    availableVersionNumber = if (check.isUpdateAvailable) highest?.versionNumber else null,
                    availableVersionName = if (check.isUpdateAvailable) highest?.versionName else null,
                    availableFileName = if (check.isUpdateAvailable) highest?.file?.name else null,
                    availableDownloadUrl = if (check.isUpdateAvailable) highest?.file?.downloadUrl else null
                )

                if (check.isUpdateAvailable && highest != null && notifyIfUpdateFound) {
                    val alert = AlertEventEntity(
                        deviceId = 0L,
                        deviceName = "ViewTrack ${highest.versionName}",
                        geofenceId = null,
                        geofenceName = null,
                        eventType = AlertEventType.APP_UPDATE,
                        message = "New release ${highest.versionName} (${highest.file.name}) found on Google Drive. Open Settings or tap notification to install.",
                        latitude = null,
                        longitude = null,
                        timestampMs = check.checkedAtMs
                    )
                    dao.insertAlert(alert)
                    _liveAlerts.tryEmit(alert)
                    notificationHelper.showUpdateAvailableAlert(
                        versionName = highest.versionName,
                        fileName = highest.file.name,
                        downloadUrl = highest.file.downloadUrl
                    )
                }
            }.onFailure { err ->
                prefs.saveUpdateCheckResult(
                    checkedAtMs = System.currentTimeMillis(),
                    statusMessage = err.message ?: "Google Drive check failed",
                    availableVersionNumber = state.availableVersionNumber,
                    availableVersionName = state.availableVersionName,
                    availableFileName = state.availableFileName,
                    availableDownloadUrl = state.availableDownloadUrl
                )
            }
            result
        }

    private fun formatNetworkError(e: Exception): String {
        return when (e) {
            is HttpException -> {
                val rawBody = runCatching { e.response()?.errorBody()?.string() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() && !it.trimStart().startsWith("<") }
                    ?.take(180)
                when (e.code()) {
                    401 -> "Invalid username or password (401). Please check your credentials and try again."
                    403 -> "Access denied (403)${rawBody?.let { ": $it" } ?: ""}"
                    404 -> "Traccar API not found at this URL (404). Check the server address."
                    else -> "Traccar server error (${e.code()})${rawBody?.let { ": $it" } ?: ": ${e.message()}"}"
                }
            }
            is IOException -> "Cannot reach Traccar server: ${e.localizedMessage ?: "check internet connection and URL"}"
            else -> e.localizedMessage ?: "Unexpected connection error"
        }
    }

    private suspend fun emitRealtimeAlert(
        alert: AlertEventEntity,
        notifyTitle: String? = null,
        notificationId: Int = (alert.deviceId * 31L + alert.eventType.ordinal).toInt()
    ) {
        dao.insertAlert(alert)
        _liveAlerts.tryEmit(alert)
        if (notifyTitle != null) {
            notificationHelper.showGeofenceAlert(
                notificationId = notificationId,
                title = notifyTitle,
                body = alert.message
            )
        }
    }

    private fun markDedupe(key: String) {
        recentEventDedupe[key] = System.currentTimeMillis()
    }

    private fun shouldEmitEvent(key: String, cooldownMs: Long): Boolean {
        val now = System.currentTimeMillis()
        val prev = recentEventDedupe[key]
        if (prev != null && now - prev < cooldownMs) {
            return false
        }
        recentEventDedupe[key] = now
        if (recentEventDedupe.size > 300) {
            val cutoff = now - 120_000L
            recentEventDedupe.entries.removeIf { it.value < cutoff }
        }
        return true
    }

    private fun humanizeEventType(raw: String): String {
        val spaced = raw.replace(Regex("([a-z])([A-Z])"), "$1 $2").trim()
        return spaced.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
