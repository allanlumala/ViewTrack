package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AlertEventEntity
import com.example.data.local.AppUpdateState
import com.example.data.local.DeviceEntity
import com.example.data.local.GeofenceEntity
import com.example.data.local.PositionEntity
import com.example.data.local.TraccarConnectionConfig
import com.example.data.local.TraccarMapType
import com.example.data.remote.TraccarStopReport
import com.example.data.remote.TraccarSummaryReport
import com.example.data.remote.TraccarTripReport
import com.example.data.repository.ConnectionStatus
import com.example.data.repository.ViewTrackRepository
import com.example.domain.DriveUpdateParser
import com.example.domain.MapLatLng
import com.example.domain.MovementState
import com.example.domain.TrackingMath
import com.example.domain.VehicleSymbol
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class TrackedVehicleUi(
    val device: DeviceEntity,
    val movementState: MovementState,
    val parkedDurationText: String?,
    val formattedSpeed: String,
    val tailPoints: List<MapLatLng>,
    val hasValidCoordinate: Boolean,
    val driverName: String = "",
    val driverPhone: String = ""
)

enum class ReportRangePreset(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    LAST_7D("7 Days"),
    LAST_30D("30 Days");

    fun toTimeWindow(nowMs: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val tz = TimeZone.getTimeZone("Africa/Nairobi")
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
        return when (this) {
            TODAY -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis to nowMs
            }
            YESTERDAY -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val endMs = cal.timeInMillis - 1L
                cal.add(Calendar.DAY_OF_YEAR, -1)
                cal.timeInMillis to endMs
            }
            LAST_7D -> (nowMs - 7L * 24L * 3600_000L) to nowMs
            LAST_30D -> (nowMs - 30L * 24L * 3600_000L) to nowMs
        }
    }
}

data class ReportsUiState(
    val selectedDeviceId: Long? = null,
    val rangePreset: ReportRangePreset = ReportRangePreset.TODAY,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val summary: TraccarSummaryReport? = null,
    val trips: List<TraccarTripReport> = emptyList(),
    val stops: List<TraccarStopReport> = emptyList(),
    val lastLoadedMs: Long? = null,
    val isOfflineFallback: Boolean = false
)

enum class RouteTimePreset(val label: String, val durationMs: Long) {
    LAST_1H("Last 1h", 3600_000L),
    LAST_6H("Last 6h", 6 * 3600_000L),
    LAST_24H("Last 24h", 24 * 3600_000L),
    LAST_7D("7 Days", 7 * 24 * 3600_000L)
}

data class PlaybackUiState(
    val isActive: Boolean = false,
    val deviceId: Long? = null,
    val preset: RouteTimePreset = RouteTimePreset.LAST_6H,
    val fromMs: Long = System.currentTimeMillis() - 6 * 3600_000L,
    val toMs: Long = System.currentTimeMillis(),
    val points: List<PositionEntity> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val speedMultiplier: Int = 2,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    val currentPoint: PositionEntity?
        get() = points.getOrNull(currentIndex)
}

data class GeofenceDraftUi(
    val isPlacingOnMap: Boolean = false,
    val center: MapLatLng? = null,
    val radiusMeters: Double = 350.0
)

class ViewTrackViewModel(
    private val repository: ViewTrackRepository
) : ViewModel() {

    private val tickerNowMs = MutableStateFlow(System.currentTimeMillis())

    private val _selectedDeviceId = MutableStateFlow<Long?>(null)
    val selectedDeviceId: StateFlow<Long?> = _selectedDeviceId.asStateFlow()

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private val _geofenceDraft = MutableStateFlow(GeofenceDraftUi())
    val geofenceDraft: StateFlow<GeofenceDraftUi> = _geofenceDraft.asStateFlow()

    private val _feedbackBanner = MutableStateFlow<String?>(null)
    val feedbackBanner: StateFlow<String?> = _feedbackBanner.asStateFlow()

    private val _commandBusyDeviceId = MutableStateFlow<Long?>(null)
    val commandBusyDeviceId: StateFlow<Long?> = _commandBusyDeviceId.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _shouldPromptSignIn = MutableStateFlow(false)
    val shouldPromptSignIn: StateFlow<Boolean> = _shouldPromptSignIn.asStateFlow()

    private val _showLoginPage = MutableStateFlow(true)
    val showLoginPage: StateFlow<Boolean> = _showLoginPage.asStateFlow()

    private val _isCheckingAutoLogin = MutableStateFlow(false)
    val isCheckingAutoLogin: StateFlow<Boolean> = _isCheckingAutoLogin.asStateFlow()

    private val _cameraFocusEvent = MutableStateFlow<MapLatLng?>(null)
    val cameraFocusEvent: StateFlow<MapLatLng?> = _cameraFocusEvent.asStateFlow()

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    private val _reportsState = MutableStateFlow(ReportsUiState())
    val reportsState: StateFlow<ReportsUiState> = _reportsState.asStateFlow()

    private val _sessionMapType = MutableStateFlow(TraccarMapType.GOOGLE_HYBRID)

    val config: StateFlow<TraccarConnectionConfig> = combine(
        repository.configFlow,
        _sessionMapType
    ) { cfg, activeMapType ->
        cfg.copy(mapType = activeMapType)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        TraccarConnectionConfig(mapType = TraccarMapType.GOOGLE_HYBRID)
    )

    val updateState: StateFlow<AppUpdateState> = repository.updateStateFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppUpdateState())

    val connectionStatus: StateFlow<ConnectionStatus> = repository.connectionStatus
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ConnectionStatus.Disconnected)

    val lastSyncTimeMs: StateFlow<Long?> = repository.lastSyncTimeMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val geofences: StateFlow<List<GeofenceEntity>> = repository.geofencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val alerts: StateFlow<List<AlertEventEntity>> = repository.alertsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadAlertCount: StateFlow<Int> = repository.unreadAlertCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val vehicles: StateFlow<List<TrackedVehicleUi>> = combine(
        repository.devicesFlow,
        repository.observeRecentTailPositions(6L),
        repository.configFlow,
        repository.driverAssignmentsFlow,
        tickerNowMs
    ) { devices, positions, cfg, drivers, nowMs ->
        val grouped = positions.groupBy { it.deviceId }
        val driverMap = drivers.associateBy { it.deviceId }
        devices.map { dev ->
            val state = TrackingMath.computeMovementState(
                speedKnots = dev.speedKnots,
                motionAttr = dev.motion,
                parkedSinceMs = dev.parkedSinceMs,
                referenceTimeMs = nowMs
            )
            val parkedText = if (state != MovementState.MOVING) {
                val since = dev.parkedSinceMs ?: dev.lastUpdateMs
                "Parked ${TrackingMath.formatDurationShort(nowMs - since)}"
            } else {
                null
            }
            val speedValue = if (cfg.useMetricUnits) {
                TrackingMath.knotsToKmh(dev.speedKnots)
            } else {
                TrackingMath.knotsToMph(dev.speedKnots)
            }
            val unitLabel = if (cfg.useMetricUnits) "km/h" else "mph"
            val formattedSpeed = "${speedValue.toInt()} $unitLabel"

            val rawTail = grouped[dev.id].orEmpty()
                .filter { it.latitude != 0.0 || it.longitude != 0.0 }
                .takeLast(60)
                .map { MapLatLng(it.latitude, it.longitude) }
                .toMutableList()
            if ((dev.latitude != 0.0 || dev.longitude != 0.0)) {
                val currentLatLng = MapLatLng(dev.latitude, dev.longitude)
                if (rawTail.lastOrNull() != currentLatLng) {
                    rawTail.add(currentLatLng)
                }
            }

            val driver = driverMap[dev.id]
            TrackedVehicleUi(
                device = dev,
                movementState = state,
                parkedDurationText = parkedText,
                formattedSpeed = formattedSpeed,
                tailPoints = rawTail,
                hasValidCoordinate = dev.latitude != 0.0 || dev.longitude != 0.0,
                driverName = driver?.driverName.orEmpty(),
                driverPhone = driver?.driverPhone.orEmpty()
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var playbackJob: Job? = null

    init {
        viewModelScope.launch {
            val savedCfg = repository.configFlow.first()
            if (savedCfg.autoConnect && savedCfg.hasCredentials) {
                _isCheckingAutoLogin.value = true
                val autoConnected = repository.autoConnectIfConfigured()
                _isCheckingAutoLogin.value = false
                if (autoConnected) {
                    _showLoginPage.value = false
                    _shouldPromptSignIn.value = false
                } else {
                    _showLoginPage.value = true
                }
            } else {
                _showLoginPage.value = true
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                tickerNowMs.value = System.currentTimeMillis()
            }
        }
        viewModelScope.launch {
            repository.liveAlerts.collect { alert ->
                _feedbackBanner.value = "${alert.eventType.label}: ${alert.message}"
            }
        }
        viewModelScope.launch {
            repository.devicesFlow.collect { devices ->
                val activeIds = devices.map { it.id }.toSet()
                val selected = _selectedDeviceId.value
                if (selected != null && selected !in activeIds) {
                    _selectedDeviceId.value = null
                }
                val playback = _playbackState.value
                if (playback.isActive && playback.deviceId != null && playback.deviceId !in activeIds) {
                    exitPlaybackMode()
                }
            }
        }
        viewModelScope.launch {
            repository.ensureUpdateScheduleAndCheckIfDue()
        }
    }

    fun dismissSignInPrompt() {
        _shouldPromptSignIn.value = false
    }

    fun clearFeedbackBanner() {
        _feedbackBanner.value = null
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun selectDevice(deviceId: Long?) {
        _selectedDeviceId.value = deviceId
        if (deviceId != null) {
            val found = vehicles.value.firstOrNull { it.device.id == deviceId }
            if (found != null && found.hasValidCoordinate) {
                _cameraFocusEvent.value = MapLatLng(found.device.latitude, found.device.longitude)
            }
        }
    }

    fun consumeCameraFocus() {
        _cameraFocusEvent.value = null
    }

    fun focusOnLatLng(latLng: MapLatLng) {
        _cameraFocusEvent.value = latLng
    }

    fun connect(newConfig: TraccarConnectionConfig) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            val result = repository.connectAndSync(newConfig)
            _isAuthBusy.value = false
            result.onSuccess { msg ->
                _shouldPromptSignIn.value = false
                _showLoginPage.value = false
                _feedbackBanner.value = msg
            }.onFailure { err ->
                _authError.value = err.message ?: "Failed to connect"
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            _selectedDeviceId.value = null
            exitPlaybackMode()
            cancelGeofencePlacement()
            _authError.value = null
            repository.disconnect()
            _showLoginPage.value = true
            _feedbackBanner.value = "Signed out of Traccar"
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            val res = repository.syncNow()
            res.onFailure {
                _feedbackBanner.value = it.message ?: "Sync failed"
            }
        }
    }

    fun addDevice(name: String, uniqueId: String, symbol: VehicleSymbol) {
        viewModelScope.launch {
            val res = repository.addDeviceToTraccar(name, uniqueId, symbol)
            res.onSuccess { dev ->
                _feedbackBanner.value = "Registered ${dev.name} on Traccar"
                _selectedDeviceId.value = dev.id
            }.onFailure { err ->
                _feedbackBanner.value = err.message ?: "Could not register device"
            }
        }
    }

    fun sendEngineCommand(device: DeviceEntity, cutEngine: Boolean) {
        viewModelScope.launch {
            _commandBusyDeviceId.value = device.id
            val res = repository.sendEngineCommand(device, cutEngine)
            _commandBusyDeviceId.value = null
            res.onSuccess { msg ->
                _feedbackBanner.value = msg
            }.onFailure { err ->
                _feedbackBanner.value = err.message ?: "Engine command failed"
            }
        }
    }

    fun startGeofencePlacement(initialCenter: MapLatLng?) {
        _geofenceDraft.value = GeofenceDraftUi(
            isPlacingOnMap = true,
            center = initialCenter,
            radiusMeters = 350.0
        )
    }

    fun updateGeofenceDraftCenter(center: MapLatLng) {
        _geofenceDraft.update { it.copy(center = center) }
    }

    fun updateGeofenceDraftRadius(radiusMeters: Double) {
        _geofenceDraft.update { it.copy(radiusMeters = radiusMeters.coerceIn(50.0, 10_000.0)) }
    }

    fun cancelGeofencePlacement() {
        _geofenceDraft.value = GeofenceDraftUi()
    }

    fun saveGeofence(
        name: String,
        description: String,
        lat: Double,
        lng: Double,
        radiusMeters: Double,
        alertOnEnter: Boolean,
        alertOnExit: Boolean,
        assignedDeviceId: Long?,
        syncToServer: Boolean
    ) {
        viewModelScope.launch {
            val res = repository.createGeofence(
                name = name,
                description = description,
                centerLat = lat,
                centerLng = lng,
                radiusMeters = radiusMeters,
                alertOnEnter = alertOnEnter,
                alertOnExit = alertOnExit,
                assignedDeviceId = assignedDeviceId,
                syncToServer = syncToServer
            )
            _geofenceDraft.value = GeofenceDraftUi()
            res.onSuccess { zone ->
                _feedbackBanner.value = "Geofence '${zone.name}' active (${zone.radiusMeters.toInt()}m)"
                _cameraFocusEvent.value = MapLatLng(zone.centerLat, zone.centerLng)
            }.onFailure { err ->
                _feedbackBanner.value = err.message ?: "Could not save geofence"
            }
        }
    }

    fun toggleGeofence(geofence: GeofenceEntity) {
        viewModelScope.launch {
            repository.toggleGeofence(geofence)
        }
    }

    fun deleteGeofence(geofence: GeofenceEntity) {
        viewModelScope.launch {
            repository.deleteGeofence(geofence)
            _feedbackBanner.value = "Deleted geofence '${geofence.name}'"
        }
    }

    fun openPlaybackForDevice(deviceId: Long?, preset: RouteTimePreset = RouteTimePreset.LAST_6H) {
        val targetId = deviceId ?: vehicles.value.firstOrNull()?.device?.id
        val now = System.currentTimeMillis()
        val from = now - preset.durationMs
        _playbackState.value = PlaybackUiState(
            isActive = true,
            deviceId = targetId,
            preset = preset,
            fromMs = from,
            toMs = now,
            isLoading = targetId != null
        )
        if (targetId != null) {
            loadPlaybackRoute(targetId, from, now, preset)
        }
    }

    fun loadPlaybackRoute(
        deviceId: Long,
        fromMs: Long,
        toMs: Long,
        preset: RouteTimePreset = _playbackState.value.preset
    ) {
        stopPlaybackLoop()
        viewModelScope.launch {
            _playbackState.update {
                it.copy(
                    isActive = true,
                    deviceId = deviceId,
                    preset = preset,
                    fromMs = fromMs,
                    toMs = toMs,
                    isLoading = true,
                    isPlaying = false,
                    errorMessage = null
                )
            }
            val result = repository.fetchHistoricalRoute(deviceId, fromMs, toMs)
            result.onSuccess { pts ->
                _playbackState.update {
                    it.copy(
                        points = pts,
                        currentIndex = 0,
                        isLoading = false,
                        errorMessage = if (pts.isEmpty()) "No GPS points recorded in this time window." else null
                    )
                }
                pts.firstOrNull()?.let { first ->
                    _cameraFocusEvent.value = MapLatLng(first.latitude, first.longitude)
                }
            }.onFailure { err ->
                _playbackState.update {
                    it.copy(
                        points = emptyList(),
                        currentIndex = 0,
                        isLoading = false,
                        errorMessage = err.message ?: "Unable to load historical route"
                    )
                }
            }
        }
    }

    fun togglePlaybackPlayPause() {
        val current = _playbackState.value
        if (current.points.isEmpty()) return
        if (current.isPlaying) {
            stopPlaybackLoop()
        } else {
            val startIdx = if (current.currentIndex >= current.points.lastIndex) 0 else current.currentIndex
            _playbackState.update { it.copy(currentIndex = startIdx, isPlaying = true) }
            playbackJob = viewModelScope.launch {
                while (isActive) {
                    val state = _playbackState.value
                    if (!state.isPlaying || state.points.isEmpty()) break
                    val stepDelayMs = (600L / state.speedMultiplier.coerceAtLeast(1)).coerceAtLeast(60L)
                    delay(stepDelayMs)
                    val next = _playbackState.value.currentIndex + 1
                    if (next >= _playbackState.value.points.size) {
                        _playbackState.update { it.copy(isPlaying = false) }
                        break
                    } else {
                        _playbackState.update { it.copy(currentIndex = next) }
                    }
                }
            }
        }
    }

    fun seekPlayback(index: Int) {
        val maxIdx = (_playbackState.value.points.size - 1).coerceAtLeast(0)
        _playbackState.update { it.copy(currentIndex = index.coerceIn(0, maxIdx)) }
    }

    fun cyclePlaybackSpeed() {
        val speeds = listOf(1, 2, 5, 10)
        val current = _playbackState.value.speedMultiplier
        val next = speeds[(speeds.indexOf(current) + 1) % speeds.size]
        _playbackState.update { it.copy(speedMultiplier = next) }
    }

    fun exitPlaybackMode() {
        stopPlaybackLoop()
        _playbackState.value = PlaybackUiState(isActive = false)
    }

    private fun stopPlaybackLoop() {
        playbackJob?.cancel()
        playbackJob = null
        _playbackState.update { it.copy(isPlaying = false) }
    }

    fun markAlertsRead() {
        viewModelScope.launch { repository.markAllAlertsRead() }
    }

    fun clearAlerts() {
        viewModelScope.launch { repository.clearAlerts() }
    }

    fun setUseMetricUnits(metric: Boolean) {
        viewModelScope.launch { repository.setUseMetricUnits(metric) }
    }

    fun setPollIntervalSeconds(seconds: Int) {
        viewModelScope.launch { repository.setPollIntervalSeconds(seconds) }
    }

    fun setMapType(mapType: TraccarMapType) {
        _sessionMapType.value = mapType
        viewModelScope.launch { repository.setMapType(mapType) }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { repository.setDarkMode(enabled) }
    }

    fun setEngineLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setEngineLockEnabled(enabled)
            _feedbackBanner.value = if (enabled) {
                "Security lock enabled for engine commands"
            } else {
                "Security lock disabled for engine commands"
            }
        }
    }

    fun saveEnginePin(pin: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = repository.saveEnginePin(pin)
            if (res.isSuccess) {
                _feedbackBanner.value = "Engine control PIN saved"
            }
            onResult(res)
        }
    }

    fun clearEnginePin() {
        viewModelScope.launch {
            repository.clearEnginePin()
            _feedbackBanner.value = "Custom engine PIN removed"
        }
    }

    fun verifyEnginePin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            onResult(repository.verifyEnginePin(pin))
        }
    }

    fun saveDriverAssignment(deviceId: Long, name: String, phone: String) {
        viewModelScope.launch {
            repository.saveDriverAssignment(deviceId, name, phone)
            _feedbackBanner.value = if (name.isBlank() && phone.isBlank()) {
                "Driver unassigned"
            } else {
                "Driver details saved"
            }
        }
    }

    fun removeDriverAssignment(deviceId: Long) {
        viewModelScope.launch {
            repository.removeDriverAssignment(deviceId)
            _feedbackBanner.value = "Driver removed from vehicle"
        }
    }

    fun loadReportsForDevice(
        deviceId: Long? = _reportsState.value.selectedDeviceId ?: vehicles.value.firstOrNull()?.device?.id,
        preset: ReportRangePreset = _reportsState.value.rangePreset
    ) {
        if (deviceId == null) {
            _reportsState.update { it.copy(selectedDeviceId = null, rangePreset = preset, isLoading = false) }
            return
        }
        val (fromMs, toMs) = preset.toTimeWindow()
        viewModelScope.launch {
            _reportsState.update {
                it.copy(
                    selectedDeviceId = deviceId,
                    rangePreset = preset,
                    isLoading = true,
                    errorMessage = null
                )
            }
            val result = repository.fetchDeviceReports(deviceId, fromMs, toMs)
            result.onSuccess { bundle ->
                _reportsState.update {
                    it.copy(
                        isLoading = false,
                        summary = bundle.summary,
                        trips = bundle.trips,
                        stops = bundle.stops,
                        lastLoadedMs = System.currentTimeMillis(),
                        isOfflineFallback = bundle.isOfflineFallback,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _reportsState.update {
                    it.copy(
                        isLoading = false,
                        summary = null,
                        trips = emptyList(),
                        stops = emptyList(),
                        errorMessage = err.message ?: "Unable to load reports"
                    )
                }
            }
        }
    }

    fun openTripPlayback(deviceId: Long, startTimeIso: String?, endTimeIso: String?) {
        val fromMs = TrackingMath.parseIsoTimestamp(startTimeIso)
            ?: (System.currentTimeMillis() - 6 * 3600_000L)
        val toMs = TrackingMath.parseIsoTimestamp(endTimeIso)
            ?: (fromMs + 3600_000L)
        loadPlaybackRoute(deviceId, fromMs, toMs, RouteTimePreset.LAST_24H)
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            repository.clearLocalCache()
            _feedbackBanner.value = "Local position and alert cache cleared"
        }
    }

    fun saveDriveUpdateSettings(folderInput: String, apiKey: String) {
        viewModelScope.launch {
            val res = repository.saveDriveUpdateSettings(folderInput, apiKey)
            res.onSuccess { msg ->
                _feedbackBanner.value = msg
            }.onFailure { err ->
                _feedbackBanner.value = err.message ?: "Invalid Google Drive folder link"
            }
        }
    }

    fun saveAndCheckForUpdates(folderInput: String, apiKey: String) {
        if (_isCheckingUpdates.value) return
        viewModelScope.launch {
            val saveRes = repository.saveDriveUpdateSettings(folderInput, apiKey)
            if (saveRes.isFailure) {
                _feedbackBanner.value = saveRes.exceptionOrNull()?.message ?: "Invalid Google Drive folder link"
                return@launch
            }
            checkForUpdatesNow()
        }
    }

    fun setAutoUpdateCheckEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoUpdateCheckEnabled(enabled)
            _feedbackBanner.value = if (enabled) {
                "30-day automatic Drive update checks enabled"
            } else {
                "Automatic Drive update checks paused"
            }
        }
    }

    fun checkForUpdatesNow() {
        if (_isCheckingUpdates.value) return
        viewModelScope.launch {
            _isCheckingUpdates.value = true
            val res = repository.checkForAppUpdatesNow(notifyIfUpdateFound = true)
            _isCheckingUpdates.value = false
            res.onSuccess { check ->
                val highest = check.highestRelease
                _feedbackBanner.value = when {
                    check.isUpdateAvailable && highest != null ->
                        "New version ${highest.versionName} found on Google Drive"
                    highest != null ->
                        "Up to date on ${check.currentVersionName} (Drive latest: ${highest.versionName})"
                    else ->
                        "No VT<N> updates found in Google Drive folder"
                }
            }.onFailure { err ->
                _feedbackBanner.value = err.message ?: "Could not check Google Drive for updates"
            }
        }
    }

    fun currentReleaseNumber(versionName: String, versionCode: Int): Int {
        return DriveUpdateParser.parseReleaseNumber(versionName) ?: versionCode.coerceAtLeast(1)
    }

    class Factory(private val repository: ViewTrackRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ViewTrackViewModel(repository) as T
        }
    }
}
