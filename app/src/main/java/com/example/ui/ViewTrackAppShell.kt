package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.DriveUpdateParser
import com.example.model.AppRoute
import com.example.model.ConnectionStatus
import com.example.model.SubscriptionGatePhase
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.rememberMmToDp
import com.example.ui.components.ConnectTraccarDialog
import com.example.ui.components.SubscriptionBlockedScreen
import com.example.ui.components.SubscriptionSupport
import com.example.ui.components.SubscriptionVerifyingScreen
import com.example.ui.components.SubscriptionWarningBanner
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.FleetScreen
import com.example.ui.screens.GeofencesScreen
import com.example.ui.screens.LiveTrackingMapScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.util.AndroidIntents

private data class NavTabItem(
    val route: AppRoute,
    val label: String,
    val icon: ImageVector
)

private val PRIMARY_TABS = listOf(
    NavTabItem(AppRoute.MAP, "Live Map", Icons.Filled.Map),
    NavTabItem(AppRoute.FLEET, "Fleet", Icons.Filled.DirectionsCar),
    NavTabItem(AppRoute.REPORTS, "Reports", Icons.Filled.BarChart),
    NavTabItem(AppRoute.GEOFENCES, "Geofences", Icons.Filled.MyLocation),
    NavTabItem(AppRoute.ALERTS, "Alerts", Icons.Filled.Notifications),
    NavTabItem(AppRoute.SETTINGS, "Settings", Icons.Filled.Settings)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewTrackAppShell(
    viewModel: ViewTrackViewModel,
    widthSizeClass: WindowWidthSizeClass
) {
    val context = LocalContext.current

    val config by viewModel.config.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val lastSyncTimeMs by viewModel.lastSyncTimeMs.collectAsStateWithLifecycle()
    val selectedDeviceId by viewModel.selectedDeviceId.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val geofenceDraft by viewModel.geofenceDraft.collectAsStateWithLifecycle()
    val feedbackBanner by viewModel.feedbackBanner.collectAsStateWithLifecycle()
    val commandBusyDeviceId by viewModel.commandBusyDeviceId.collectAsStateWithLifecycle()
    val isAuthBusy by viewModel.isAuthBusy.collectAsStateWithLifecycle()
    val isCheckingAutoLogin by viewModel.isCheckingAutoLogin.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val showLoginPage by viewModel.showLoginPage.collectAsStateWithLifecycle()
    val cameraFocusEvent by viewModel.cameraFocusEvent.collectAsStateWithLifecycle()
    val isCheckingUpdates by viewModel.isCheckingUpdates.collectAsStateWithLifecycle()
    val reportsState by viewModel.reportsState.collectAsStateWithLifecycle()
    val subscriptionUi by viewModel.subscriptionUi.collectAsStateWithLifecycle()
    val showTopWarningBanner by viewModel.showTopWarningBanner.collectAsStateWithLifecycle()

    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val geofences by viewModel.geofences.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val unreadAlertCount by viewModel.unreadAlertCount.collectAsStateWithLifecycle()

    var currentRoute by remember { mutableStateOf(AppRoute.MAP) }
    var previousRoute by remember { mutableStateOf(AppRoute.MAP) }
    var showConnectDialog by remember { mutableStateOf(false) }
    var dismissedUpdateVersion by remember { mutableStateOf<Int?>(null) }
    var localToastMessage by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedbackBanner, localToastMessage) {
        val msg = localToastMessage ?: feedbackBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            if (localToastMessage != null) localToastMessage = null
            if (feedbackBanner != null) viewModel.clearFeedbackBanner()
        }
    }

    LaunchedEffect(showLoginPage) {
        if (showLoginPage) {
            showConnectDialog = false
            currentRoute = AppRoute.MAP
        }
    }

    LaunchedEffect(showConnectDialog, connectionStatus, isAuthBusy) {
        if (showConnectDialog && connectionStatus is ConnectionStatus.Connected && !isAuthBusy) {
            showConnectDialog = false
            viewModel.clearAuthError()
        }
    }

    val navigateTab: (AppRoute) -> Unit = { route ->
        if (route != AppRoute.SETTINGS) {
            previousRoute = route
        }
        currentRoute = route
    }

    val openConnect: () -> Unit = {
        viewModel.clearAuthError()
        showConnectDialog = true
    }

    if (showLoginPage) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                LoginScreen(
                    currentConfig = config,
                    isBusy = isAuthBusy,
                    isCheckingAutoLogin = isCheckingAutoLogin,
                    errorMessage = authError,
                    onConnect = { cfg -> viewModel.connect(cfg) },
                    onFeedback = { msg -> localToastMessage = msg }
                )
            }
        }
        return
    }

    when (subscriptionUi.phase) {
        SubscriptionGatePhase.VERIFYING -> {
            SubscriptionVerifyingScreen()
            return
        }
        SubscriptionGatePhase.BLOCKED_EXPIRED,
        SubscriptionGatePhase.BLOCKED_NETWORK -> {
            SubscriptionBlockedScreen(
                isNetworkBlocked = subscriptionUi.phase == SubscriptionGatePhase.BLOCKED_NETWORK,
                isChecking = subscriptionUi.isChecking,
                onRetry = { viewModel.recheckSubscription() },
                onSignOut = { viewModel.disconnect() }
            )
            return
        }
        else -> {}
    }

    // Handle Android Back button for Settings / Playback / Geofence Draft / Secondary tabs
    BackHandler(enabled = currentRoute != AppRoute.MAP || playbackState.isActive || geofenceDraft.isPlacingOnMap) {
        when {
            currentRoute == AppRoute.SETTINGS -> currentRoute = previousRoute
            geofenceDraft.isPlacingOnMap -> viewModel.cancelGeofencePlacement()
            playbackState.isActive -> viewModel.exitPlaybackMode()
            else -> navigateTab(AppRoute.MAP)
        }
    }

    val showExpiryWarningBanner = showTopWarningBanner &&
        subscriptionUi.phase == SubscriptionGatePhase.ALLOWED &&
        subscriptionUi.data != null &&
        subscriptionUi.data?.admin == false &&
        (subscriptionUi.remainingMs ?: 0L) in 1L..SubscriptionSupport.WARNING_THRESHOLD_MS

    val useNavigationRail = widthSizeClass != WindowWidthSizeClass.Compact

    val bannerHeightDp = rememberMmToDp(10.4f).coerceIn(56.dp, 72.dp)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bannerHeightDp)
                            .padding(horizontal = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                val isDark = LocalIsDarkTheme.current
                                Image(
                                    painter = painterResource(
                                        id = if (isDark) R.drawable.viewtrack_logo_dark else R.drawable.viewtrack_logo_light
                                    ),
                                    contentDescription = "ViewTrack",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                )

                                Text(
                                    text = currentRoute.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 18.sp,
                                        lineHeight = 22.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (currentRoute == AppRoute.MAP) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(
                                                role = Role.Button,
                                                onClickLabel = "Historical Route Playback",
                                                onClick = {
                                                    if (playbackState.isActive) {
                                                        viewModel.exitPlaybackMode()
                                                    } else {
                                                        viewModel.openPlaybackForDevice(selectedDeviceId)
                                                    }
                                                }
                                            )
                                            .testTag("topbar_playback_button")
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (playbackState.isActive) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                Color.Transparent
                                            }
                                        ) {
                                            Box(modifier = Modifier.padding(6.dp)) {
                                                Icon(
                                                    Icons.Filled.History,
                                                    contentDescription = "Historical Route Playback",
                                                    tint = if (playbackState.isActive) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (showExpiryWarningBanner) {
                            val subData = subscriptionUi.data
                            val rem = subscriptionUi.remainingMs
                            if (subData != null && rem != null) {
                                SubscriptionWarningBanner(
                                    plan = subData.plan,
                                    remainingMs = rem,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(start = 32.dp, end = 36.dp)
                                        .widthIn(max = 280.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }
        },
        bottomBar = {
            if (!useNavigationRail) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    PRIMARY_TABS.forEach { tab ->
                        val active = currentRoute == tab.route
                        NavigationBarItem(
                            selected = active,
                            onClick = { navigateTab(tab.route) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (tab.route == AppRoute.ALERTS && unreadAlertCount > 0) {
                                            Badge {
                                                Text(if (unreadAlertCount > 99) "99+" else unreadAlertCount.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(20.dp))
                                }
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 0.sp
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("nav_bottom_${tab.route.name.lowercase()}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useNavigationRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    PRIMARY_TABS.forEach { tab ->
                        val active = currentRoute == tab.route
                        NavigationRailItem(
                            selected = active,
                            onClick = { navigateTab(tab.route) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (tab.route == AppRoute.ALERTS && unreadAlertCount > 0) {
                                            Badge {
                                                Text(if (unreadAlertCount > 99) "99+" else unreadAlertCount.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            },
                            label = { Text(tab.label, maxLines = 1) },
                            modifier = Modifier.testTag("nav_rail_${tab.route.name.lowercase()}")
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.fillMaxHeight().size(width = 1.dp, height = 10000.dp)
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                when (currentRoute) {
                    AppRoute.MAP -> LiveTrackingMapScreen(
                        vehicles = vehicles,
                        geofences = geofences,
                        selectedDeviceId = selectedDeviceId,
                        connectionStatus = connectionStatus,
                        playbackState = playbackState,
                        geofenceDraft = geofenceDraft,
                        cameraFocusEvent = cameraFocusEvent,
                        commandBusyDeviceId = commandBusyDeviceId,
                        config = config,
                        onSelectDevice = viewModel::selectDevice,
                        onConsumeCameraFocus = viewModel::consumeCameraFocus,
                        onSyncNow = viewModel::syncNow,
                        onSendEngineCommand = viewModel::sendEngineCommand,
                        verifyEnginePin = viewModel::verifyEnginePin,
                        onSaveDriverAssignment = viewModel::saveDriverAssignment,
                        onRemoveDriverAssignment = viewModel::removeDriverAssignment,
                        onSetMapType = viewModel::setMapType,
                        onOpenPlayback = { devId -> viewModel.openPlaybackForDevice(devId) },
                        onLoadPlaybackRoute = viewModel::loadPlaybackRoute,
                        onTogglePlaybackPlayPause = viewModel::togglePlaybackPlayPause,
                        onSeekPlayback = viewModel::seekPlayback,
                        onCyclePlaybackSpeed = viewModel::cyclePlaybackSpeed,
                        onExitPlaybackMode = viewModel::exitPlaybackMode,
                        onStartGeofencePlacement = viewModel::startGeofencePlacement,
                        onUpdateGeofenceDraftCenter = viewModel::updateGeofenceDraftCenter,
                        onUpdateGeofenceDraftRadius = viewModel::updateGeofenceDraftRadius,
                        onCancelGeofencePlacement = viewModel::cancelGeofencePlacement,
                        onSaveGeofence = viewModel::saveGeofence,
                        onOpenConnectDialog = openConnect,
                        onAddDevice = viewModel::addDevice,
                        onFeedback = { msg -> localToastMessage = msg }
                    )

                    AppRoute.FLEET -> FleetScreen(
                        vehicles = vehicles,
                        connectionStatus = connectionStatus,
                        commandBusyDeviceId = commandBusyDeviceId,
                        config = config,
                        verifyEnginePin = viewModel::verifyEnginePin,
                        onSendEngineCommand = viewModel::sendEngineCommand,
                        onSaveDriverAssignment = viewModel::saveDriverAssignment,
                        onRemoveDriverAssignment = viewModel::removeDriverAssignment,
                        onAddDevice = viewModel::addDevice,
                        onLocateOnMap = { devId ->
                            viewModel.exitPlaybackMode()
                            viewModel.selectDevice(devId)
                            navigateTab(AppRoute.MAP)
                        },
                        onOpenPlayback = { devId ->
                            viewModel.openPlaybackForDevice(devId)
                            navigateTab(AppRoute.MAP)
                        },
                        onOpenConnectDialog = openConnect,
                        onFeedback = { msg -> localToastMessage = msg }
                    )

                    AppRoute.REPORTS -> ReportsScreen(
                        vehicles = vehicles,
                        selectedDeviceId = selectedDeviceId,
                        reportsState = reportsState,
                        useMetricUnits = config.useMetricUnits,
                        onLoadReports = viewModel::loadReportsForDevice,
                        onSelectDevice = { id -> viewModel.selectDevice(id) },
                        onOpenTripPlayback = viewModel::openTripPlayback,
                        onNavigateToMap = { navigateTab(AppRoute.MAP) }
                    )

                    AppRoute.GEOFENCES -> GeofencesScreen(
                        geofences = geofences,
                        vehicles = vehicles,
                        onStartPlacement = viewModel::startGeofencePlacement,
                        onFocusOnLatLng = viewModel::focusOnLatLng,
                        onToggleGeofence = viewModel::toggleGeofence,
                        onDeleteGeofence = viewModel::deleteGeofence,
                        onNavigateToMap = { navigateTab(AppRoute.MAP) }
                    )

                    AppRoute.ALERTS -> AlertsScreen(
                        alerts = alerts,
                        onMarkRead = viewModel::markAlertsRead,
                        onClearAlerts = viewModel::clearAlerts
                    )

                    AppRoute.SETTINGS -> SettingsScreen(
                        config = config,
                        connectionStatus = connectionStatus,
                        lastSyncTimeMs = lastSyncTimeMs,
                        subscriptionUi = subscriptionUi,
                        updateState = updateState,
                        isCheckingUpdates = isCheckingUpdates,
                        onDisconnect = viewModel::disconnect,
                        onOpenConnectDialog = openConnect,
                        onSetDarkMode = viewModel::setDarkMode,
                        onSetUseMetricUnits = viewModel::setUseMetricUnits,
                        onSetPollIntervalSeconds = viewModel::setPollIntervalSeconds,
                        onSetMapType = viewModel::setMapType,
                        onSetEngineLockEnabled = viewModel::setEngineLockEnabled,
                        onSaveEnginePin = viewModel::saveEnginePin,
                        onClearEnginePin = viewModel::clearEnginePin,
                        onCheckUpdates = viewModel::saveAndCheckForUpdates,
                        onClearLocalCache = viewModel::clearLocalCache,
                        onFeedback = { msg -> localToastMessage = msg }
                    )
                }
            }
        }
    }

    if (showConnectDialog) {
        ConnectTraccarDialog(
            currentConfig = config,
            isBusy = isAuthBusy,
            errorMessage = authError,
            onConnect = { cfg -> viewModel.connect(cfg) },
            onDismiss = {
                showConnectDialog = false
                viewModel.clearAuthError()
            }
        )
    }

    val pendingVersion = updateState.availableVersionNumber
    val pendingUrl = updateState.availableDownloadUrl
    if (!showConnectDialog &&
        pendingVersion != null &&
        pendingVersion > viewModel.currentReleaseNumber &&
        !pendingUrl.isNullOrBlank() &&
        dismissedUpdateVersion != pendingVersion
    ) {
        val versionTitle = updateState.availableVersionName ?: DriveUpdateParser.formatVersionName(pendingVersion)
        AlertDialog(
            onDismissRequest = { dismissedUpdateVersion = pendingVersion },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text("Install $versionTitle?", style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Text(
                    text = "A newer version ($versionTitle \u2014 ${updateState.availableFileName ?: "ViewTrack_VT$pendingVersion.apk"}) was found on Google Drive. You are currently on ${DriveUpdateParser.formatVersionName(viewModel.currentReleaseNumber)}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        dismissedUpdateVersion = pendingVersion
                        AndroidIntents.openExternalUrl(context, pendingUrl)
                    },
                    modifier = Modifier.testTag("update_install_button")
                ) {
                    Text("Install")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { dismissedUpdateVersion = pendingVersion },
                    modifier = Modifier.testTag("update_later_button")
                ) {
                    Text("Later")
                }
            }
        )
    }
}
