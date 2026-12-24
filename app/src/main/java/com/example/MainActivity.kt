package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.repository.ConnectionStatus
import com.example.domain.MapLatLng
import com.example.ui.ViewTrackViewModel
import com.example.ui.components.ConnectTraccarDialog
import com.example.ui.map.LiveTrackingMapScreen
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.FleetScreen
import com.example.ui.screens.GeofencesScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsDialogContent
import com.example.ui.theme.ViewTrackIcons
import com.example.ui.theme.ViewTrackTheme

object ViewTrackRoutes {
    const val MAP = "map"
    const val FLEET = "fleet"
    const val REPORTS = "reports"
    const val GEOFENCES = "geofences"
    const val ALERTS = "alerts"
    const val SETTINGS = "settings"
}

private data class TopTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TOP_TABS = listOf(
    TopTab(ViewTrackRoutes.MAP, "Live Map", ViewTrackIcons.Map, ViewTrackIcons.Map),
    TopTab(ViewTrackRoutes.FLEET, "Fleet", ViewTrackIcons.DirectionsCar, ViewTrackIcons.DirectionsCar),
    TopTab(ViewTrackRoutes.REPORTS, "Reports", ViewTrackIcons.Assessment, ViewTrackIcons.Assessment),
    TopTab(ViewTrackRoutes.GEOFENCES, "Geofences", ViewTrackIcons.LocationSearching, ViewTrackIcons.LocationSearching),
    TopTab(ViewTrackRoutes.ALERTS, "Alerts", Icons.Filled.Notifications, Icons.Outlined.Notifications)
)

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val app = application as ViewTrackApplication
        setContent {
            val vm: ViewTrackViewModel = viewModel(
                factory = ViewTrackViewModel.Factory(app.repository)
            )
            val appConfig by vm.config.collectAsStateWithLifecycle()
            SideEffect {
                val barStyle = if (appConfig.darkMode) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }
            ViewTrackTheme(darkTheme = appConfig.darkMode) {
                ViewTrackAppRoot(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewTrackAppRoot(viewModel: ViewTrackViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ViewTrackRoutes.MAP

    val config by viewModel.config.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val isCheckingUpdates by viewModel.isCheckingUpdates.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val lastSyncTimeMs by viewModel.lastSyncTimeMs.collectAsStateWithLifecycle()
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val geofences by viewModel.geofences.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadAlertCount.collectAsStateWithLifecycle()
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
    val reportsState by viewModel.reportsState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val currentReleaseNumber = remember {
        viewModel.currentReleaseNumber(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
    }
    var dismissedUpdateVersion by remember { mutableStateOf<Int?>(null) }

    var showConnectDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedbackBanner) {
        feedbackBanner?.let { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            viewModel.clearFeedbackBanner()
        }
    }

    LaunchedEffect(showLoginPage) {
        if (showLoginPage) {
            showConnectDialog = false
            if (navController.currentDestination != null) {
                navController.popBackStack(ViewTrackRoutes.MAP, inclusive = false)
            }
        }
    }

    val navigateTab: (String) -> Unit = { route ->
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(ViewTrackRoutes.MAP) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    if (showLoginPage) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { _ ->
            LoginScreen(
                currentConfig = config,
                isBusy = isAuthBusy,
                isCheckingAutoLogin = isCheckingAutoLogin,
                errorMessage = authError,
                onConnect = { newCfg -> viewModel.connect(newCfg) }
            )
        }
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 720.dp

            Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
            ),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        val titleText = when (currentRoute) {
                            ViewTrackRoutes.FLEET -> "Fleet Vehicles"
                            ViewTrackRoutes.REPORTS -> "Reports"
                            ViewTrackRoutes.GEOFENCES -> "Geofence Zones"
                            ViewTrackRoutes.ALERTS -> "Alerts & Events"
                            ViewTrackRoutes.SETTINGS -> "Settings"
                            else -> "ViewTrack"
                        }
                        Text(titleText, style = MaterialTheme.typography.titleLarge)
                    },
                    navigationIcon = {
                        if (currentRoute == ViewTrackRoutes.SETTINGS) {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    actions = {
                        if (currentRoute == ViewTrackRoutes.MAP) {
                            IconButton(
                                onClick = {
                                    if (playbackState.isActive) {
                                        viewModel.exitPlaybackMode()
                                    } else {
                                        viewModel.openPlaybackForDevice(selectedDeviceId)
                                    }
                                },
                                modifier = Modifier.testTag("topbar_playback_button")
                            ) {
                                Icon(
                                    imageVector = ViewTrackIcons.History,
                                    contentDescription = "Historical Route Playback",
                                    tint = if (playbackState.isActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                        if (currentRoute != ViewTrackRoutes.SETTINGS) {
                            IconButton(
                                onClick = { navController.navigate(ViewTrackRoutes.SETTINGS) },
                                modifier = Modifier.testTag("topbar_settings_button")
                            ) {
                                Icon(Icons.Filled.Settings, contentDescription = "Settings")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail && currentRoute != ViewTrackRoutes.SETTINGS) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        TOP_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
                                    if (tab.route == ViewTrackRoutes.ALERTS && unreadCount > 0) {
                                        BadgedBox(badge = { Badge { Text(unreadCount.toString()) } }) {
                                            Icon(icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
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
                if (useNavigationRail && currentRoute != ViewTrackRoutes.SETTINGS) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        TOP_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
                                    if (tab.route == ViewTrackRoutes.ALERTS && unreadCount > 0) {
                                        BadgedBox(badge = { Badge { Text(unreadCount.toString()) } }) {
                                            Icon(icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ViewTrackRoutes.MAP,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ViewTrackRoutes.MAP) {
                        BackHandler(enabled = playbackState.isActive || geofenceDraft.isPlacingOnMap) {
                            if (geofenceDraft.isPlacingOnMap) {
                                viewModel.cancelGeofencePlacement()
                            } else if (playbackState.isActive) {
                                viewModel.exitPlaybackMode()
                            }
                        }
                        LiveTrackingMapScreen(
                            vehicles = vehicles,
                            geofences = geofences,
                            selectedDeviceId = selectedDeviceId,
                            connectionStatus = connectionStatus,
                            playbackState = playbackState,
                            geofenceDraft = geofenceDraft,
                            cameraFocusEvent = cameraFocusEvent,
                            commandBusyDeviceId = commandBusyDeviceId,
                            useMetricUnits = config.useMetricUnits,
                            mapType = config.mapType,
                            engineLockEnabled = config.engineLockEnabled,
                            hasCustomEnginePin = config.enginePinHash.isNotBlank(),
                            onVerifyEnginePin = viewModel::verifyEnginePin,
                            onSaveDriver = viewModel::saveDriverAssignment,
                            onRemoveDriver = viewModel::removeDriverAssignment,
                            onSelectMapType = viewModel::setMapType,
                            onConsumeCameraFocus = viewModel::consumeCameraFocus,
                            onSelectDevice = viewModel::selectDevice,
                            onOpenConnectDialog = {
                                viewModel.clearAuthError()
                                showConnectDialog = true
                            },
                            onSyncNow = viewModel::syncNow,
                            onSendEngineCommand = viewModel::sendEngineCommand,
                            onOpenPlayback = { devId -> viewModel.openPlaybackForDevice(devId) },
                            onLoadPlaybackRoute = viewModel::loadPlaybackRoute,
                            onTogglePlayPause = viewModel::togglePlaybackPlayPause,
                            onSeekPlayback = viewModel::seekPlayback,
                            onCyclePlaybackSpeed = viewModel::cyclePlaybackSpeed,
                            onExitPlayback = viewModel::exitPlaybackMode,
                            onStartGeofencePlacement = viewModel::startGeofencePlacement,
                            onUpdateDraftCenter = viewModel::updateGeofenceDraftCenter,
                            onUpdateDraftRadius = viewModel::updateGeofenceDraftRadius,
                            onCancelGeofencePlacement = viewModel::cancelGeofencePlacement,
                            onSaveGeofence = viewModel::saveGeofence
                        )
                    }

                    composable(ViewTrackRoutes.FLEET) {
                        FleetScreen(
                            vehicles = vehicles,
                            connectionStatus = connectionStatus,
                            commandBusyDeviceId = commandBusyDeviceId,
                            engineLockEnabled = config.engineLockEnabled,
                            hasCustomEnginePin = config.enginePinHash.isNotBlank(),
                            onVerifyEnginePin = viewModel::verifyEnginePin,
                            onLocateOnMap = { devId ->
                                viewModel.exitPlaybackMode()
                                viewModel.selectDevice(devId)
                                navigateTab(ViewTrackRoutes.MAP)
                            },
                            onOpenPlayback = { devId ->
                                viewModel.openPlaybackForDevice(devId)
                                navigateTab(ViewTrackRoutes.MAP)
                            },
                            onSendEngineCommand = viewModel::sendEngineCommand,
                            onSaveDriver = viewModel::saveDriverAssignment,
                            onRemoveDriver = viewModel::removeDriverAssignment,
                            onAddDevice = viewModel::addDevice,
                            onOpenConnectDialog = {
                                viewModel.clearAuthError()
                                showConnectDialog = true
                            }
                        )
                    }

                    composable(ViewTrackRoutes.REPORTS) {
                        ReportsScreen(
                            vehicles = vehicles,
                            selectedDeviceIdHint = selectedDeviceId,
                            reportsState = reportsState,
                            useMetricUnits = config.useMetricUnits,
                            onLoadReports = viewModel::loadReportsForDevice,
                            onPlayTripOnMap = { devId, startIso, endIso ->
                                viewModel.selectDevice(devId)
                                viewModel.openTripPlayback(devId, startIso, endIso)
                                navigateTab(ViewTrackRoutes.MAP)
                            }
                        )
                    }

                    composable(ViewTrackRoutes.GEOFENCES) {
                        GeofencesScreen(
                            geofences = geofences,
                            vehicles = vehicles,
                            onPlaceZoneOnMap = {
                                val fallbackCenter = vehicles.firstOrNull { it.hasValidCoordinate }?.let {
                                    MapLatLng(it.device.latitude, it.device.longitude)
                                }
                                viewModel.startGeofencePlacement(fallbackCenter)
                                navigateTab(ViewTrackRoutes.MAP)
                            },
                            onFocusZoneOnMap = { zone ->
                                viewModel.focusOnLatLng(MapLatLng(zone.centerLat, zone.centerLng))
                                navigateTab(ViewTrackRoutes.MAP)
                            },
                            onToggleGeofence = viewModel::toggleGeofence,
                            onDeleteGeofence = viewModel::deleteGeofence
                        )
                    }

                    composable(ViewTrackRoutes.ALERTS) {
                        AlertsScreen(
                            alerts = alerts,
                            onMarkAllRead = viewModel::markAlertsRead,
                            onClearAlerts = viewModel::clearAlerts
                        )
                    }

                    composable(ViewTrackRoutes.SETTINGS) {
                        SettingsDialogContent(
                            config = config,
                            connectionStatus = connectionStatus,
                            lastSyncTimeMs = lastSyncTimeMs,
                            updateState = updateState,
                            isCheckingUpdates = isCheckingUpdates,
                            onOpenConnectDialog = {
                                viewModel.clearAuthError()
                                showConnectDialog = true
                            },
                            onDisconnect = {
                                viewModel.disconnect()
                            },
                            onToggleMetricUnits = viewModel::setUseMetricUnits,
                            onSelectPollInterval = viewModel::setPollIntervalSeconds,
                            onSelectMapType = viewModel::setMapType,
                            onToggleDarkMode = viewModel::setDarkMode,
                            onToggleEngineLock = viewModel::setEngineLockEnabled,
                            onSaveEnginePin = viewModel::saveEnginePin,
                            onClearEnginePin = viewModel::clearEnginePin,
                            onSaveDriveUpdateSettings = viewModel::saveDriveUpdateSettings,
                            onToggleAutoUpdateCheck = viewModel::setAutoUpdateCheckEnabled,
                            onCheckForUpdatesNow = viewModel::saveAndCheckForUpdates,
                            onInstallUpdate = { downloadUrl ->
                                openDriveUpdateLink(context, downloadUrl)
                            },
                            onClearLocalCache = viewModel::clearLocalCache
                        )
                    }
                }
            }
        }
    }
    }

    if (showConnectDialog) {
        ConnectTraccarDialog(
            currentConfig = config,
            isBusy = isAuthBusy,
            errorMessage = authError,
            onConnect = { newCfg ->
                viewModel.connect(newCfg)
            },
            onDismiss = {
                showConnectDialog = false
                viewModel.dismissSignInPrompt()
            }
        )

        LaunchedEffect(connectionStatus) {
            if (connectionStatus is ConnectionStatus.Connected && !isAuthBusy) {
                showConnectDialog = false
                viewModel.dismissSignInPrompt()
            }
        }
    }

    val pendingVersionNumber = updateState.availableVersionNumber
    val pendingDownloadUrl = updateState.availableDownloadUrl
    if (!showConnectDialog &&
        pendingVersionNumber != null &&
        pendingVersionNumber > currentReleaseNumber &&
        !pendingDownloadUrl.isNullOrBlank() &&
        dismissedUpdateVersion != pendingVersionNumber
    ) {
        val targetVersionLabel = updateState.availableVersionName ?: "VT$pendingVersionNumber"
        AlertDialog(
            onDismissRequest = { dismissedUpdateVersion = pendingVersionNumber },
            title = { Text("Update $targetVersionLabel Available") },
            text = {
                Text(
                    "A newer release ($targetVersionLabel — ${updateState.availableFileName ?: "$targetVersionLabel.apk"}) was found on Google Drive. Current installed version is VT$currentReleaseNumber."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        dismissedUpdateVersion = pendingVersionNumber
                        openDriveUpdateLink(context, pendingDownloadUrl)
                    },
                    modifier = Modifier.testTag("update_dialog_install_button")
                ) {
                    Text("Download & Install")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { dismissedUpdateVersion = pendingVersionNumber },
                    modifier = Modifier.testTag("update_dialog_later_button")
                ) {
                    Text("Later")
                }
            }
        )
    }
}

private fun openDriveUpdateLink(context: Context, downloadUrl: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Unable to open Google Drive download link", Toast.LENGTH_SHORT).show()
    }
}
