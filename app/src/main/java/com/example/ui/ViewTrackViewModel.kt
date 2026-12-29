package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ViewTrackApplication
import com.example.data.local.AlertEventEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.GeofenceDeviceStateEntity
import com.example.data.local.GeofenceEntity
import com.example.data.local.PositionEntity
import com.example.data.local.PreferencesStore
import com.example.data.local.TrackedVehicleUi
import com.example.data.remote.TraccarHttpError
import com.example.domain.DriveUpdateParser
import com.example.domain.SecurityPin
import com.example.domain.TrackingMath
import com.example.model.AlertEventType
import com.example.model.AppUpdateState
import com.example.model.ConnectionStatus
import com.example.model.GeofenceDraftUi
import com.example.model.MapLatLng
import com.example.model.MovementState
import com.example.model.ReportRangePreset
import com.example.model.ReportsUiState
import com.example.model.RouteTimePreset
import com.example.model.SubscriptionGatePhase
import com.example.model.SubscriptionUiState
import com.example.model.TraccarAuthMode
import com.example.model.TraccarConnectionConfig
import com.example.model.TraccarMapType
import com.example.model.TraccarSummaryReport
import com.example.model.VehicleSymbol
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.WebSocket
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class PlaybackUiState(
    val isActive: Boolean = false,
    val deviceId: Int? = null,
    val preset: RouteTimePreset = RouteTimePreset.LAST_6H,
    val fromMs: Long = System.currentTimeMillis() - RouteTimePreset.LAST_6H.durationMs,
    val toMs: Long = System.currentTimeMillis(),
    val points: List<PositionEntity> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val speedMultiplier: Int = 2,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class ViewTrackViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as ViewTrackApplication).container
    private val repository = container.repository
    private val prefs = container.preferencesStore
    private val traccarApi = container.traccarApi

    val config: StateFlow<TraccarConnectionConfig> = prefs.config
    val updateState: StateFlow<AppUpdateState> = prefs.updateState

    private val _tickerNowMs = MutableStateFlow(System.currentTimeMillis())
    private val _connectionStatus = MutableStateFlow<ConnectionStatus>(ConnectionStatus.Disconnected)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _lastSyncTimeMs = MutableStateFlow<Long?>(null)
    val lastSyncTimeMs: StateFlow<Long?> = _lastSyncTimeMs.asStateFlow()

    private val _selectedDeviceId = MutableStateFlow<Int?>(null)
    val selectedDeviceId: StateFlow<Int?> = _selectedDeviceId.asStateFlow()

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private val _geofenceDraft = MutableStateFlow(GeofenceDraftUi())
    val geofenceDraft: StateFlow<GeofenceDraftUi> = _geofenceDraft.asStateFlow()

    private val _feedbackBanner = MutableStateFlow<String?>(null)
    val feedbackBanner: StateFlow<String?> = _feedbackBanner.asStateFlow()

    private val _commandBusyDeviceId = MutableStateFlow<Int?>(null)
    val commandBusyDeviceId: StateFlow<Int?> = _commandBusyDeviceId.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    private val _isCheckingAutoLogin = MutableStateFlow(false)
    val isCheckingAutoLogin: StateFlow<Boolean> = _isCheckingAutoLogin.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _showLoginPage = MutableStateFlow(true)
    val showLoginPage: StateFlow<Boolean> = _showLoginPage.asStateFlow()

    private val _cameraFocusEvent = MutableStateFlow<MapLatLng?>(null)
    val cameraFocusEvent: StateFlow<MapLatLng?> = _cameraFocusEvent.asStateFlow()

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    private val _reportsState = MutableStateFlow(ReportsUiState())
    val reportsState: StateFlow<ReportsUiState> = _reportsState.asStateFlow()

    val currentReleaseNumber: Int =
        DriveUpdateParser.parseReleaseNumber(PreferencesStore.CURRENT_VERSION_NAME)
            ?: PreferencesStore.CURRENT_VERSION_CODE

    private val syncEngine = TelemetrySyncEngine(
        context = application,
        repository = repository,
        traccarApi = traccarApi,
        onFeedback = { msg -> _feedbackBanner.value = msg }
    )

    private val subscriptionController = SubscriptionController(
        storage = container.subscriptionStorage,
        scope = viewModelScope,
        onStopStreams = { stopBackgroundStreams() },
        onForceSignOut = { msg -> signOutInternal(msg) }
    )

    val subscriptionUi: StateFlow<SubscriptionUiState> = subscriptionController.state

    private val _showTopWarningBanner = MutableStateFlow(false)
    val showTopWarningBanner: StateFlow<Boolean> = _showTopWarningBanner.asStateFlow()

    private var basicAuth: String? = null
    private var userLabel: String = ""
    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var pollJob: Job? = null
    private var playbackJob: Job? = null
    private var warningBannerTimerJob: Job? = null
    private var warningBannerStartedForSession: Boolean = false

    val geofences: StateFlow<List<GeofenceEntity>> = repository.observeGeofences()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val alerts: StateFlow<List<AlertEventEntity>> = repository.observeAlerts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadAlertCount: StateFlow<Int> = alerts
        .map { list -> list.count { !it.isRead } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val vehicles: StateFlow<List<TrackedVehicleUi>> = combine(
        repository.observeDevices(),
        repository.observeRecentPositions(System.currentTimeMillis() - 6L * 3_600_000L),
        repository.observeDrivers(),
        config.map { it.useMetricUnits }.distinctUntilChanged(),
        _tickerNowMs
    ) { devices, recentPositions, drivers, useMetric, nowMs ->
        val grouped = recentPositions.groupBy { it.deviceId }
        val driverMap = drivers.associateBy { it.deviceId }

        devices.map { dev ->
            val state = TrackingMath.computeMovementState(
                dev.speedKnots,
                dev.motion,
                dev.parkedSinceMs,
                nowMs
            )
            val parkedText = if (state != MovementState.MOVING) {
                "Parked ${TrackingMath.formatDurationShort(nowMs - (dev.parkedSinceMs ?: dev.lastUpdateMs))}"
            } else {
                null
            }
            val speedVal = if (useMetric) {
                TrackingMath.knotsToKmh(dev.speedKnots)
            } else {
                TrackingMath.knotsToMph(dev.speedKnots)
            }
            val unitLabel = if (useMetric) "km/h" else "mph"
            val formattedSpeed = "${floor(speedVal).toInt()} $unitLabel"

            val rawTail = grouped[dev.id].orEmpty()
                .filter { it.latitude != 0.0 || it.longitude != 0.0 }
                .takeLast(60)
                .map { MapLatLng(it.latitude, it.longitude) }
                .toMutableList()

            if (dev.latitude != 0.0 || dev.longitude != 0.0) {
                val last = rawTail.lastOrNull()
                if (last == null || last.latitude != dev.latitude || last.longitude != dev.longitude) {
                    rawTail.add(MapLatLng(dev.latitude, dev.longitude))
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

    init {
        // 15-second movement-duration ticker
        viewModelScope.launch {
            while (true) {
                delay(15_000L)
                _tickerNowMs.value = System.currentTimeMillis()
            }
        }

        // 60-second subscription re-evaluation ticker
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                if (!_showLoginPage.value) {
                    subscriptionController.evaluatePeriodicOrForeground(trigger7DayCheck = false) {
                        if (!syncEngine.hasInitialSync) {
                            runCatching {
                                syncEngine.syncOnce(prefs.defaultTraccarUrl, basicAuth, true)
                                _lastSyncTimeMs.value = System.currentTimeMillis()
                            }
                            startBackgroundStreams()
                        }
                    }
                }
            }
        }

        // Show top-bar expiry warning banner for the first 1 minute after logging in
        viewModelScope.launch {
            combine(_showLoginPage, subscriptionUi) { loginVisible, sub ->
                !loginVisible && sub.phase == SubscriptionGatePhase.ALLOWED
            }.distinctUntilChanged().collect { isAllowedSession ->
                if (isAllowedSession && !warningBannerStartedForSession) {
                    warningBannerStartedForSession = true
                    warningBannerTimerJob?.cancel()
                    _showTopWarningBanner.value = true
                    warningBannerTimerJob = viewModelScope.launch {
                        delay(60_000L)
                        _showTopWarningBanner.value = false
                    }
                } else if (!isAllowedSession) {
                    warningBannerTimerJob?.cancel()
                    _showTopWarningBanner.value = false
                }
            }
        }

        // Clear stale selected/playback device if removed
        viewModelScope.launch {
            vehicles.collect { list ->
                val activeIds = list.map { it.device.id }.toSet()
                val sel = _selectedDeviceId.value
                if (sel != null && sel !in activeIds) {
                    _selectedDeviceId.value = null
                }
                val pb = _playbackState.value
                if (pb.isActive && pb.deviceId != null && pb.deviceId !in activeIds) {
                    playbackJob?.cancel()
                    _playbackState.value = pb.copy(isActive = false, isPlaying = false)
                }
            }
        }

        // Auto-login on launch if saved credentials exist
        val saved = prefs.getConfig()
        if (saved.autoConnect && saved.email.trim().isNotEmpty() && saved.password.isNotEmpty()) {
            _isCheckingAutoLogin.value = true
            viewModelScope.launch {
                try {
                    performConnect(saved, isAutoLoginMount = true)
                } finally {
                    _isCheckingAutoLogin.value = false
                }
            }
        }

        // Scheduled 7-day update check on startup
        checkUpdatesIfDue()
    }

    private fun checkUpdatesIfDue() {
        val up = prefs.getUpdateState()
        val hasFolder = DriveUpdateParser.extractDriveFolderId(up.driveFolderInput) != null
        val isDue = up.lastUpdateCheckMs == null ||
            System.currentTimeMillis() - up.lastUpdateCheckMs >= PreferencesStore.UPDATE_CHECK_INTERVAL_MS
        if (up.autoUpdateCheckEnabled && hasFolder && isDue) {
            checkForUpdatesNow(manual = false)
        }
    }

    fun onAppForeground() {
        // Also re-check Google Drive updates every 7 days when returning to the app
        checkUpdatesIfDue()
        if (_showLoginPage.value) return
        viewModelScope.launch {
            subscriptionController.evaluatePeriodicOrForeground(trigger7DayCheck = true) {
                if (!syncEngine.hasInitialSync) {
                    runCatching {
                        syncEngine.syncOnce(prefs.defaultTraccarUrl, basicAuth, true)
                        _lastSyncTimeMs.value = System.currentTimeMillis()
                    }
                    startBackgroundStreams()
                }
            }
        }
    }

    fun clearFeedbackBanner() {
        _feedbackBanner.value = null
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun selectDevice(deviceId: Int?) {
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
            performConnect(newConfig, isAutoLoginMount = false)
        }
    }

    private suspend fun performConnect(
        newConfig: TraccarConnectionConfig,
        isAutoLoginMount: Boolean
    ): Boolean {
        _isAuthBusy.value = true
        _authError.value = null
        _connectionStatus.value = ConnectionStatus.Connecting
        stopBackgroundStreams()
        subscriptionController.isConnected = false
        syncEngine.reset()
        basicAuth = null

        return try {
            val baseUrl = prefs.defaultTraccarUrl
            val email = newConfig.email.trim()
            val emailLower = email.lowercase()
            val subBasicAuth = traccarApi.buildBasicAuth(email, newConfig.password)
            var resolvedLabel = email.ifEmpty { "User" }

            try {
                val user = traccarApi.createSession(baseUrl, email, newConfig.password)
                resolvedLabel = user.name?.trim()?.takeIf { it.isNotEmpty() }
                    ?: user.email?.trim()?.takeIf { it.isNotEmpty() }
                    ?: email
            } catch (err: Exception) {
                if (err is TraccarHttpError && err.status == 401) throw err
                try {
                    traccarApi.getDevices(baseUrl, subBasicAuth)
                    basicAuth = subBasicAuth
                } catch (fallbackErr: Exception) {
                    if (fallbackErr is TraccarHttpError && fallbackErr.status == 401) throw fallbackErr
                    if (!isAutoLoginMount) throw fallbackErr
                    val offlineSub = container.subscriptionStorage.load()
                    if (offlineSub == null || offlineSub.accountEmail != emailLower) throw fallbackErr
                    val offlineEv = subscriptionController.evaluateStoredSubscription(offlineSub)
                    if (offlineEv.clockUntrustworthy || offlineEv.expiredByTimer) throw fallbackErr
                    basicAuth = subBasicAuth
                }
            }

            if (newConfig.autoConnect) {
                prefs.saveConfig(
                    newConfig.copy(
                        serverUrl = baseUrl,
                        email = email,
                        authMode = TraccarAuthMode.EMAIL_PASSWORD
                    )
                )
            } else {
                prefs.clearSessionCredentials()
            }

            userLabel = resolvedLabel
            subscriptionController.isConnected = true
            subscriptionController.subscriptionBasicAuth = subBasicAuth
            subscriptionController.activeAccountEmail = emailLower

            _connectionStatus.value = ConnectionStatus.Connected(
                serverUrl = baseUrl,
                userLabel = resolvedLabel,
                liveSocket = false
            )
            _showLoginPage.value = false
            _isAuthBusy.value = false

            val (allowedNow, runQuiet7DayCheck) = subscriptionController.evaluateOnConnect(
                emailLower = emailLower,
                subBasicAuth = subBasicAuth,
                isAutoLoginMount = isAutoLoginMount
            )

            if (allowedNow && subscriptionController.isConnected) {
                runCatching {
                    syncEngine.syncOnce(baseUrl, basicAuth, true)
                    _lastSyncTimeMs.value = System.currentTimeMillis()
                }
                startBackgroundStreams()
                _feedbackBanner.value = "Signed in as $resolvedLabel"

                if (runQuiet7DayCheck) {
                    viewModelScope.launch {
                        subscriptionController.runOnlineCheck(
                            basicAuth = subBasicAuth,
                            accountEmail = emailLower,
                            isBackground = true,
                            blockingOnUnreachable = false
                        )
                    }
                }
            }
            true
        } catch (err: Exception) {
            val msg = err.message ?: "Failed to connect to Traccar"
            _connectionStatus.value = ConnectionStatus.Error(msg)
            _authError.value = msg
            _isAuthBusy.value = false
            false
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            signOutInternal()
        }
    }

    private suspend fun signOutInternal(signOutMessage: String? = null) {
        stopBackgroundStreams()
        subscriptionController.clearAll()
        basicAuth = null
        syncEngine.reset()
        traccarApi.deleteSession(prefs.defaultTraccarUrl)
        _selectedDeviceId.value = null
        playbackJob?.cancel()
        _playbackState.value = PlaybackUiState()
        _geofenceDraft.value = GeofenceDraftUi()
        _authError.value = signOutMessage
        prefs.clearSessionCredentials()
        _connectionStatus.value = ConnectionStatus.Disconnected
        warningBannerTimerJob?.cancel()
        warningBannerStartedForSession = false
        _showTopWarningBanner.value = false
        _showLoginPage.value = true
        _feedbackBanner.value = signOutMessage ?: "Signed out of Traccar"
    }

    fun recheckSubscription() {
        viewModelScope.launch {
            val cfg = config.value
            val email = subscriptionController.activeAccountEmail.ifEmpty {
                subscriptionController.cachedData?.accountEmail ?: cfg.email.trim().lowercase()
            }
            val auth = subscriptionController.subscriptionBasicAuth
                ?: subscriptionController.cachedData?.basicAuth
                ?: if (cfg.email.trim().isNotEmpty() && cfg.password.isNotEmpty()) {
                    traccarApi.buildBasicAuth(cfg.email.trim(), cfg.password)
                } else {
                    null
                }

            if (email.isEmpty() || auth.isNullOrEmpty()) {
                signOutInternal("Please sign in again.")
                return@launch
            }

            val ok = subscriptionController.runOnlineCheck(
                basicAuth = auth,
                accountEmail = email,
                isBackground = false,
                blockingOnUnreachable = true
            )
            if (ok && subscriptionController.isConnected && !syncEngine.hasInitialSync) {
                runCatching {
                    syncEngine.syncOnce(prefs.defaultTraccarUrl, basicAuth, true)
                    _lastSyncTimeMs.value = System.currentTimeMillis()
                }
                startBackgroundStreams()
            }
        }
    }

    private fun stopBackgroundStreams() {
        reconnectJob?.cancel()
        reconnectJob = null
        pollJob?.cancel()
        pollJob = null
        webSocket?.close(1000, "Client closed")
        webSocket = null
    }

    private fun startBackgroundStreams() {
        stopBackgroundStreams()
        connectSocket()
        startPollingLoop()
    }

    private fun connectSocket() {
        if (!subscriptionController.isConnected) return
        val baseUrl = prefs.defaultTraccarUrl
        runCatching {
            webSocket = traccarApi.openWebSocket(
                baseUrl = baseUrl,
                basicAuth = basicAuth,
                onConnected = {
                    _connectionStatus.value = ConnectionStatus.Connected(
                        serverUrl = baseUrl,
                        userLabel = userLabel,
                        liveSocket = true
                    )
                },
                onPayload = { payload ->
                    viewModelScope.launch {
                        if (!payload.devices.isNullOrEmpty() || !payload.positions.isNullOrEmpty()) {
                            syncEngine.mergeDevicesAndPositions(
                                payload.devices.orEmpty(),
                                payload.positions.orEmpty(),
                                reportLiveChanges = true
                            )
                            _lastSyncTimeMs.value = System.currentTimeMillis()
                        }
                        if (!payload.events.isNullOrEmpty()) {
                            syncEngine.handleSocketEvents(payload.events)
                        }
                    }
                },
                onClosed = {
                    if (!subscriptionController.isConnected) return@openWebSocket
                    val current = _connectionStatus.value
                    if (current is ConnectionStatus.Connected) {
                        _connectionStatus.value = current.copy(liveSocket = false)
                    }
                    reconnectJob?.cancel()
                    reconnectJob = viewModelScope.launch {
                        delay(6_000L)
                        connectSocket()
                    }
                }
            )
        }.onFailure {
            if (subscriptionController.isConnected) {
                reconnectJob?.cancel()
                reconnectJob = viewModelScope.launch {
                    delay(6_000L)
                    connectSocket()
                }
            }
        }
    }

    private fun startPollingLoop() {
        pollJob?.cancel()
        val intervalMs = config.value.pollIntervalSeconds.coerceIn(3, 60) * 1000L
        pollJob = viewModelScope.launch {
            while (subscriptionController.isConnected) {
                delay(intervalMs)
                if (subscriptionController.isConnected) {
                    runCatching {
                        syncEngine.syncOnce(prefs.defaultTraccarUrl, basicAuth, true)
                        _lastSyncTimeMs.value = System.currentTimeMillis()
                    }
                }
            }
        }
    }

    fun syncNow() {
        if (!subscriptionController.isConnected) {
            _feedbackBanner.value = "Not connected to Traccar"
            return
        }
        viewModelScope.launch {
            runCatching {
                syncEngine.syncOnce(prefs.defaultTraccarUrl, basicAuth, true)
                _lastSyncTimeMs.value = System.currentTimeMillis()
            }.onFailure { err ->
                _feedbackBanner.value = err.message ?: "Sync failed"
            }
        }
    }

    fun addDevice(name: String, uniqueId: String, symbol: VehicleSymbol) {
        if (!subscriptionController.isConnected) {
            _feedbackBanner.value = "Connect to a Traccar server first to register devices."
            return
        }
        viewModelScope.launch {
            runCatching {
                val created = traccarApi.createDevice(
                    baseUrl = prefs.defaultTraccarUrl,
                    name = name,
                    uniqueId = uniqueId,
                    symbol = symbol,
                    basicAuth = basicAuth
                )
                val entity = DeviceEntity(
                    id = created.id,
                    name = created.name?.takeIf { it.isNotBlank() } ?: name.trim(),
                    uniqueId = created.uniqueId?.takeIf { it.isNotBlank() } ?: uniqueId.trim(),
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
                repository.upsertDevice(entity)
                _selectedDeviceId.value = entity.id
                _feedbackBanner.value = "Registered ${entity.name} on Traccar"
            }.onFailure { err ->
                _feedbackBanner.value = err.message ?: "Could not register device"
            }
        }
    }

    fun sendEngineCommand(device: DeviceEntity, cutEngine: Boolean) {
        if (!subscriptionController.isConnected) {
            _feedbackBanner.value = "Connect to Traccar server to dispatch engine commands."
            return
        }
        val commandType = if (cutEngine) "engineStop" else "engineResume"
        val label = if (cutEngine) "Engine Cut" else "Engine Start"
        viewModelScope.launch {
            _commandBusyDeviceId.value = device.id
            try {
                traccarApi.sendCommand(prefs.defaultTraccarUrl, device.id, commandType, basicAuth)
                syncEngine.markDedupe("engine:${device.id}:$cutEngine")
                repository.upsertDevice(device.copy(engineCut = cutEngine))
                repository.insertAlert(
                    AlertEventEntity(
                        deviceId = device.id,
                        deviceName = device.name,
                        geofenceId = null,
                        geofenceName = null,
                        eventType = if (cutEngine) AlertEventType.ENGINE_CUT else AlertEventType.ENGINE_START,
                        message = "$label ($commandType) dispatched to ${device.name}",
                        latitude = device.latitude,
                        longitude = device.longitude,
                        timestampMs = System.currentTimeMillis(),
                        isRead = false
                    )
                )
                _feedbackBanner.value = "$label command sent to ${device.name}"
            } catch (err: Exception) {
                _feedbackBanner.value = err.message ?: "Engine command failed"
            } finally {
                _commandBusyDeviceId.value = null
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
        _geofenceDraft.value = _geofenceDraft.value.copy(center = center)
    }

    fun updateGeofenceDraftRadius(radiusMeters: Double) {
        _geofenceDraft.value = _geofenceDraft.value.copy(
            radiusMeters = radiusMeters.coerceIn(50.0, 10_000.0)
        )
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
        assignedDeviceId: Int?,
        syncToServer: Boolean
    ) {
        viewModelScope.launch {
            val wkt = TrackingMath.formatCircleWkt(lat, lng, radiusMeters)
            var remoteId: Int? = null
            if (syncToServer && subscriptionController.isConnected) {
                runCatching {
                    val created = traccarApi.createGeofence(
                        baseUrl = prefs.defaultTraccarUrl,
                        name = name.trim(),
                        description = description.trim(),
                        area = wkt,
                        basicAuth = basicAuth
                    )
                    remoteId = created.id
                    val devicesToLink = if (assignedDeviceId != null) {
                        listOf(assignedDeviceId)
                    } else {
                        repository.getAllDevices().map { it.id }
                    }
                    for (devId in devicesToLink) {
                        runCatching {
                            traccarApi.linkPermission(prefs.defaultTraccarUrl, devId, created.id, basicAuth)
                        }
                    }
                }
            }

            val entity = GeofenceEntity(
                remoteId = remoteId,
                name = name.trim(),
                description = description.trim(),
                areaWkt = wkt,
                centerLat = lat,
                centerLng = lng,
                radiusMeters = radiusMeters,
                polygonPointsJson = null,
                alertOnEnter = alertOnEnter,
                alertOnExit = alertOnExit,
                isEnabled = true,
                assignedDeviceId = assignedDeviceId
            )
            val newId = repository.upsertGeofence(entity)
            val savedEntity = entity.copy(id = newId)

            val now = System.currentTimeMillis()
            val states = repository.getAllDevices().mapNotNull { dev ->
                if (assignedDeviceId != null && assignedDeviceId != dev.id) return@mapNotNull null
                if (dev.latitude == 0.0 && dev.longitude == 0.0) return@mapNotNull null
                GeofenceDeviceStateEntity(
                    deviceId = dev.id,
                    geofenceId = newId,
                    isInside = TrackingMath.isPointInsideGeofence(dev.latitude, dev.longitude, savedEntity),
                    lastTransitionMs = now
                )
            }
            repository.upsertGeofenceStates(states)

            _geofenceDraft.value = GeofenceDraftUi()
            _feedbackBanner.value = "Geofence '${savedEntity.name}' active (${savedEntity.radiusMeters.toInt()}m)"
            _cameraFocusEvent.value = MapLatLng(savedEntity.centerLat, savedEntity.centerLng)
        }
    }

    fun toggleGeofence(geofence: GeofenceEntity) {
        viewModelScope.launch {
            repository.upsertGeofence(geofence.copy(isEnabled = !geofence.isEnabled))
        }
    }

    fun deleteGeofence(geofence: GeofenceEntity) {
        viewModelScope.launch {
            if (subscriptionController.isConnected && geofence.remoteId != null) {
                runCatching {
                    traccarApi.deleteGeofence(prefs.defaultTraccarUrl, geofence.remoteId, basicAuth)
                }
            }
            repository.deleteGeofenceById(geofence.id)
            _feedbackBanner.value = "Deleted geofence '${geofence.name}'"
        }
    }

    fun openPlaybackForDevice(deviceId: Int?, preset: RouteTimePreset = RouteTimePreset.LAST_6H) {
        val targetId = deviceId ?: vehicles.value.firstOrNull()?.device?.id
        val now = System.currentTimeMillis()
        val from = now - preset.durationMs
        playbackJob?.cancel()
        _playbackState.value = PlaybackUiState(
            isActive = true,
            deviceId = targetId,
            preset = preset,
            fromMs = from,
            toMs = now,
            points = emptyList(),
            currentIndex = 0,
            isPlaying = false,
            speedMultiplier = 2,
            isLoading = targetId != null,
            errorMessage = null
        )
        if (targetId != null) {
            loadPlaybackRoute(targetId, from, now, preset)
        }
    }

    fun loadPlaybackRoute(
        deviceId: Int,
        fromMs: Long,
        toMs: Long,
        preset: RouteTimePreset = RouteTimePreset.LAST_6H
    ) {
        playbackJob?.cancel()
        _playbackState.value = _playbackState.value.copy(
            isActive = true,
            deviceId = deviceId,
            preset = preset,
            fromMs = fromMs,
            toMs = toMs,
            isLoading = true,
            isPlaying = false,
            errorMessage = null
        )

        viewModelScope.launch {
            try {
                var pts: List<PositionEntity> = emptyList()
                if (subscriptionController.isConnected) {
                    val fromIso = TrackingMath.formatIsoUtc(fromMs)
                    val toIso = TrackingMath.formatIsoUtc(toMs)
                    val remote = runCatching {
                        traccarApi.getRouteReport(prefs.defaultTraccarUrl, deviceId, fromIso, toIso, basicAuth)
                    }.getOrElse {
                        traccarApi.getHistoricalPositions(prefs.defaultTraccarUrl, deviceId, fromIso, toIso, basicAuth)
                    }

                    pts = remote.map { pos ->
                        val fixMs = TrackingMath.parseIsoTimestamp(pos.fixTime)
                            ?: TrackingMath.parseIsoTimestamp(pos.deviceTime)
                            ?: TrackingMath.parseIsoTimestamp(pos.serverTime)
                            ?: fromMs
                        val motionAttr = (pos.speed ?: 0.0) > 1.0
                        PositionEntity(
                            traccarId = pos.id ?: 0,
                            deviceId = pos.deviceId,
                            latitude = pos.latitude,
                            longitude = pos.longitude,
                            speedKnots = pos.speed ?: 0.0,
                            course = pos.course ?: 0.0,
                            altitude = pos.altitude ?: 0.0,
                            fixTimeMs = fixMs,
                            motion = motionAttr,
                            ignition = null,
                            isHistoricalCache = true
                        )
                    }.sortedBy { it.fixTimeMs }

                    if (pts.isNotEmpty()) {
                        repository.insertPositionsIgnore(pts)
                    }
                }

                if (pts.isEmpty()) {
                    val cached = repository.getPositionsInRange(deviceId, fromMs, toMs)
                    if (cached.isNotEmpty()) {
                        pts = cached
                    } else if (!subscriptionController.isConnected) {
                        throw IllegalStateException(
                            "No offline cached route found for this period. Connect to Traccar to download history."
                        )
                    }
                }

                _playbackState.value = _playbackState.value.copy(
                    points = pts,
                    currentIndex = 0,
                    isLoading = false,
                    errorMessage = if (pts.isEmpty()) "No GPS points recorded in this time window." else null
                )
                pts.firstOrNull()?.let {
                    _cameraFocusEvent.value = MapLatLng(it.latitude, it.longitude)
                }
            } catch (err: Exception) {
                _playbackState.value = _playbackState.value.copy(
                    points = emptyList(),
                    currentIndex = 0,
                    isLoading = false,
                    errorMessage = err.message ?: "Unable to load historical route"
                )
            }
        }
    }

    fun togglePlaybackPlayPause() {
        val current = _playbackState.value
        if (current.points.isEmpty()) return
        if (current.isPlaying) {
            playbackJob?.cancel()
            _playbackState.value = current.copy(isPlaying = false)
            return
        }
        val startIdx = if (current.currentIndex >= current.points.size - 1) 0 else current.currentIndex
        _playbackState.value = current.copy(currentIndex = startIdx, isPlaying = true)
        startPlaybackTicker()
    }

    private fun startPlaybackTicker() {
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            while (_playbackState.value.isActive && _playbackState.value.isPlaying) {
                val curr = _playbackState.value
                val stepDelayMs = max(60L, (600L / max(1, curr.speedMultiplier)))
                delay(stepDelayMs)
                val latest = _playbackState.value
                if (!latest.isPlaying || latest.points.isEmpty()) break
                val next = latest.currentIndex + 1
                if (next >= latest.points.size) {
                    _playbackState.value = latest.copy(isPlaying = false)
                    break
                } else {
                    _playbackState.value = latest.copy(currentIndex = next)
                }
            }
        }
    }

    fun seekPlayback(index: Int) {
        val current = _playbackState.value
        val maxIdx = max(0, current.points.size - 1)
        _playbackState.value = current.copy(currentIndex = index.coerceIn(0, maxIdx))
    }

    fun cyclePlaybackSpeed() {
        val speeds = listOf(1, 2, 5, 10)
        val current = _playbackState.value
        val idx = speeds.indexOf(current.speedMultiplier)
        val next = speeds[(idx + 1) % speeds.size]
        _playbackState.value = current.copy(speedMultiplier = next)
    }

    fun exitPlaybackMode() {
        playbackJob?.cancel()
        _playbackState.value = _playbackState.value.copy(isActive = false, isPlaying = false)
    }

    fun openTripPlayback(deviceId: Int, startTimeIso: String?, endTimeIso: String?) {
        val fromMs = TrackingMath.parseIsoTimestamp(startTimeIso) ?: (System.currentTimeMillis() - 6L * 3_600_000L)
        val toMs = TrackingMath.parseIsoTimestamp(endTimeIso) ?: (fromMs + 3_600_000L)
        loadPlaybackRoute(deviceId, fromMs, toMs, RouteTimePreset.LAST_24H)
    }

    fun markAlertsRead() {
        viewModelScope.launch { repository.markAllAlertsRead() }
    }

    fun clearAlerts() {
        viewModelScope.launch { repository.clearAlerts() }
    }

    fun setUseMetricUnits(metric: Boolean) {
        prefs.saveConfig(config.value.copy(useMetricUnits = metric))
    }

    fun setPollIntervalSeconds(seconds: Int) {
        prefs.saveConfig(config.value.copy(pollIntervalSeconds = seconds))
        if (subscriptionController.isConnected) {
            startPollingLoop()
        }
    }

    fun setMapType(mapType: TraccarMapType) {
        prefs.saveConfig(config.value.copy(mapType = mapType))
    }

    fun setDarkMode(enabled: Boolean) {
        prefs.saveConfig(config.value.copy(darkMode = enabled))
    }

    fun setEngineLockEnabled(enabled: Boolean) {
        prefs.saveConfig(config.value.copy(engineLockEnabled = enabled))
        _feedbackBanner.value = if (enabled) {
            "Security lock enabled for engine commands"
        } else {
            "Security lock disabled for engine commands"
        }
    }

    fun saveEnginePin(pin: String): Pair<Boolean, String?> {
        val clean = pin.trim()
        if (!SecurityPin.isValidPinFormat(clean)) {
            return false to "PIN must be 4 to 6 digits."
        }
        val hashed = SecurityPin.hashPin(clean)
        prefs.saveConfig(config.value.copy(enginePinHash = hashed, engineLockEnabled = true))
        _feedbackBanner.value = "Engine control PIN saved"
        return true to null
    }

    fun clearEnginePin() {
        prefs.saveConfig(config.value.copy(enginePinHash = ""))
        _feedbackBanner.value = "Custom engine PIN removed"
    }

    fun verifyEnginePin(pin: String): Boolean {
        val hash = config.value.enginePinHash
        if (hash.isEmpty()) return false
        return SecurityPin.verifyPin(pin.trim(), hash)
    }

    fun saveDriverAssignment(deviceId: Int, name: String, phone: String) {
        viewModelScope.launch {
            repository.saveDriverAssignment(deviceId, name, phone)
            val empty = name.trim().isEmpty() && phone.trim().isEmpty()
            _feedbackBanner.value = if (empty) "Driver unassigned" else "Driver details saved"
        }
    }

    fun removeDriverAssignment(deviceId: Int) {
        viewModelScope.launch {
            repository.removeDriverAssignment(deviceId)
            _feedbackBanner.value = "Driver removed from vehicle"
        }
    }

    fun loadReportsForDevice(
        deviceIdArg: Int? = _reportsState.value.selectedDeviceId,
        presetArg: ReportRangePreset = _reportsState.value.rangePreset
    ) {
        val targetDeviceId = deviceIdArg ?: vehicles.value.firstOrNull()?.device?.id
        if (targetDeviceId == null) {
            _reportsState.value = _reportsState.value.copy(
                selectedDeviceId = null,
                rangePreset = presetArg,
                isLoading = false
            )
            return
        }

        val (fromMs, toMs) = TrackingMath.reportRangeToTimeWindow(presetArg)
        _reportsState.value = _reportsState.value.copy(
            selectedDeviceId = targetDeviceId,
            rangePreset = presetArg,
            isLoading = true,
            errorMessage = null
        )

        viewModelScope.launch {
            if (subscriptionController.isConnected) {
                val fromIso = TrackingMath.formatIsoUtc(fromMs)
                val toIso = TrackingMath.formatIsoUtc(toMs)
                val baseUrl = prefs.defaultTraccarUrl
                val result = runCatching {
                    val summaryDef = async {
                        runCatching { traccarApi.getSummaryReport(baseUrl, targetDeviceId, fromIso, toIso, basicAuth) }
                            .getOrDefault(emptyList())
                    }
                    val tripsDef = async {
                        runCatching { traccarApi.getTripsReport(baseUrl, targetDeviceId, fromIso, toIso, basicAuth) }
                            .getOrDefault(emptyList())
                    }
                    val stopsDef = async {
                        runCatching { traccarApi.getStopsReport(baseUrl, targetDeviceId, fromIso, toIso, basicAuth) }
                            .getOrDefault(emptyList())
                    }
                    val summaryArr = summaryDef.await()
                    val sortedTrips = tripsDef.await()
                        .sortedByDescending { TrackingMath.parseIsoTimestamp(it.startTime) ?: 0L }
                    val sortedStops = stopsDef.await()
                        .sortedByDescending { TrackingMath.parseIsoTimestamp(it.startTime) ?: 0L }

                    _reportsState.value = ReportsUiState(
                        selectedDeviceId = targetDeviceId,
                        rangePreset = presetArg,
                        isLoading = false,
                        summary = summaryArr.firstOrNull(),
                        trips = sortedTrips,
                        stops = sortedStops,
                        lastLoadedMs = System.currentTimeMillis(),
                        isOfflineFallback = false,
                        errorMessage = null
                    )
                }
                if (result.isSuccess) return@launch
            }

            val cached = repository.getPositionsInRange(targetDeviceId, fromMs, toMs)
            if (cached.size >= 2) {
                var totalDist = 0.0
                var maxSpeedKnots = 0.0
                var movingMs = 0L
                for (i in 1 until cached.size) {
                    val prev = cached[i - 1]
                    val curr = cached[i]
                    totalDist += TrackingMath.haversineDistanceMeters(
                        prev.latitude,
                        prev.longitude,
                        curr.latitude,
                        curr.longitude
                    )
                    if (curr.speedKnots > maxSpeedKnots) maxSpeedKnots = curr.speedKnots
                    val dt = min(10L * 60_000L, max(0L, curr.fixTimeMs - prev.fixTimeMs))
                    if (TrackingMath.isMoving(curr.speedKnots, curr.motion)) movingMs += dt
                }
                val avgSpeedKnots = if (movingMs > 0L) (totalDist / (movingMs / 1000.0)) / 0.514444 else 0.0
                _reportsState.value = ReportsUiState(
                    selectedDeviceId = targetDeviceId,
                    rangePreset = presetArg,
                    isLoading = false,
                    summary = TraccarSummaryReport(
                        deviceId = targetDeviceId,
                        distance = totalDist,
                        averageSpeed = avgSpeedKnots,
                        maxSpeed = maxSpeedKnots,
                        engineHours = movingMs.toDouble()
                    ),
                    trips = emptyList(),
                    stops = emptyList(),
                    lastLoadedMs = System.currentTimeMillis(),
                    isOfflineFallback = true,
                    errorMessage = null
                )
            } else if (!subscriptionController.isConnected) {
                _reportsState.value = _reportsState.value.copy(
                    isLoading = false,
                    summary = null,
                    trips = emptyList(),
                    stops = emptyList(),
                    errorMessage = "Connect to Traccar to load trip, stop & summary reports."
                )
            } else {
                _reportsState.value = _reportsState.value.copy(
                    isLoading = false,
                    summary = null,
                    trips = emptyList(),
                    stops = emptyList(),
                    lastLoadedMs = System.currentTimeMillis(),
                    isOfflineFallback = false,
                    errorMessage = null
                )
            }
        }
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            repository.clearAllPositions()
            repository.clearAlerts()
            _feedbackBanner.value = "Local position and alert cache cleared"
        }
    }

    fun checkForUpdatesNow(manual: Boolean = true) {
        if (_isCheckingUpdates.value) return
        viewModelScope.launch {
            _isCheckingUpdates.value = true
            try {
                val currentUpdate = prefs.getUpdateState()
                val check = traccarApi.checkDriveUpdates(
                    folderInput = currentUpdate.driveFolderInput,
                    apiKey = currentUpdate.driveApiKey
                )
                val highest = check.highestRelease
                val isNewerRelease = highest != null &&
                    highest.versionNumber > check.currentVersionNumber
                val statusMsg = when {
                    isNewerRelease && highest != null ->
                        "Update ${highest.versionName} available (${highest.file.name})"
                    highest != null ->
                        "Up to date (${check.currentVersionName}; latest on Drive is ${highest.versionName})"
                    check.totalFilesFound == 0 ->
                        "No files found in the Google Drive folder"
                    else ->
                        "No ViewTrack VTn release files found (${check.totalFilesFound} files scanned)"
                }

                val shouldNotify = isNewerRelease && highest != null &&
                    (manual || currentUpdate.lastNotifiedVersionNumber != highest.versionNumber)

                prefs.saveUpdateState(
                    currentUpdate.copy(
                        lastUpdateCheckMs = check.checkedAtMs,
                        lastCheckMessage = statusMsg,
                        availableVersionNumber = if (isNewerRelease) highest?.versionNumber else null,
                        availableVersionName = if (isNewerRelease) highest?.versionName else null,
                        availableFileName = if (isNewerRelease) highest?.file?.name else null,
                        availableDownloadUrl = if (isNewerRelease) highest?.file?.downloadUrl else null,
                        lastNotifiedVersionNumber = when {
                            isNewerRelease && highest != null ->
                                if (shouldNotify) highest.versionNumber else currentUpdate.lastNotifiedVersionNumber
                            else -> null
                        }
                    )
                )

                // Only alert/notify when Drive has a strictly newer version number than this app
                if (shouldNotify && highest != null) {
                    syncEngine.emitRealtimeAlert(
                        alert = AlertEventEntity(
                            deviceId = 0,
                            deviceName = highest.versionName,
                            geofenceId = null,
                            geofenceName = null,
                            eventType = AlertEventType.APP_UPDATE,
                            message = "New release ${highest.versionName} (${highest.file.name}) found on Google Drive. Open Settings or install from prompt.",
                            latitude = null,
                            longitude = null,
                            timestampMs = check.checkedAtMs,
                            isRead = false
                        ),
                        notifyTitle = "${highest.versionName} Available"
                    )
                }

                if (manual || shouldNotify) {
                    _feedbackBanner.value = when {
                        isNewerRelease && highest != null ->
                            "New version ${highest.versionName} found on Google Drive"
                        highest != null ->
                            "Up to date on ${check.currentVersionName} (Drive latest: ${highest.versionName})"
                        else ->
                            "No ViewTrack VTn updates found in Google Drive folder"
                    }
                }
            } catch (err: Exception) {
                val msg = err.message ?: "Could not check Google Drive for updates"
                // Only push forward lastUpdateCheckMs on manual checks so failed auto-checks retry next open
                prefs.saveUpdateState(
                    prefs.getUpdateState().copy(
                        lastUpdateCheckMs = if (manual) System.currentTimeMillis() else prefs.getUpdateState().lastUpdateCheckMs,
                        lastCheckMessage = msg
                    )
                )
                if (manual) {
                    _feedbackBanner.value = msg
                }
            } finally {
                _isCheckingUpdates.value = false
            }
        }
    }

    fun saveAndCheckForUpdates(folderInput: String, apiKey: String) {
        val trimmed = folderInput.trim()
        if (trimmed.isNotEmpty() && DriveUpdateParser.extractDriveFolderId(trimmed) == null) {
            _feedbackBanner.value = "Could not find a Google Drive folder ID in that link."
            return
        }
        prefs.saveUpdateState(
            prefs.getUpdateState().copy(
                driveFolderInput = trimmed,
                driveApiKey = apiKey.trim()
            )
        )
        checkForUpdatesNow(manual = true)
    }

    override fun onCleared() {
        super.onCleared()
        stopBackgroundStreams()
        playbackJob?.cancel()
    }
}
