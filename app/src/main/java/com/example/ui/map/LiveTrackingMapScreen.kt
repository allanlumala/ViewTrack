package com.example.ui.map

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Paint
import android.os.Build
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.DeviceEntity
import com.example.data.local.GeofenceEntity
import com.example.data.local.TraccarMapType
import com.example.data.repository.ConnectionStatus
import com.example.domain.MapLatLng
import com.example.domain.MovementState
import com.example.domain.TrackingMath
import com.example.domain.VehicleSymbol
import com.example.ui.GeofenceDraftUi
import com.example.ui.PlaybackUiState
import com.example.ui.RouteTimePreset
import com.example.ui.TrackedVehicleUi
import com.example.ui.components.AssignDriverDialog
import com.example.ui.components.EngineCommandConfirmDialog
import com.example.ui.components.EnginePinVerifyDialog
import com.example.ui.components.MovementStatusPill
import com.example.ui.components.callDriverPhone
import com.example.ui.components.launchEngineBiometricPrompt
import com.example.ui.components.openGoogleMapsDirections
import com.example.ui.components.shareVehicleLocation
import com.example.ui.components.toStatusColor
import com.example.ui.components.toVectorIcon
import com.example.ui.theme.EngineCutRed
import com.example.ui.theme.EngineStartGreen
import com.example.ui.theme.StatusMovingGreen
import com.example.ui.theme.StatusParkedLongRed
import com.example.ui.theme.StatusParkedShortYellow
import com.example.ui.theme.TelemetryCyan
import com.example.ui.theme.ViewTrackIcons
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.util.TileSystem
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.sin

@Composable
fun LiveTrackingMapScreen(
    vehicles: List<TrackedVehicleUi>,
    geofences: List<GeofenceEntity>,
    selectedDeviceId: Long?,
    connectionStatus: ConnectionStatus,
    playbackState: PlaybackUiState,
    geofenceDraft: GeofenceDraftUi,
    cameraFocusEvent: MapLatLng?,
    commandBusyDeviceId: Long?,
    useMetricUnits: Boolean,
    mapType: TraccarMapType,
    engineLockEnabled: Boolean,
    hasCustomEnginePin: Boolean,
    onVerifyEnginePin: (String, (Boolean) -> Unit) -> Unit,
    onSaveDriver: (deviceId: Long, name: String, phone: String) -> Unit,
    onRemoveDriver: (deviceId: Long) -> Unit,
    onSelectMapType: (TraccarMapType) -> Unit,
    onConsumeCameraFocus: () -> Unit,
    onSelectDevice: (Long?) -> Unit,
    onOpenConnectDialog: () -> Unit,
    onSyncNow: () -> Unit,
    onSendEngineCommand: (DeviceEntity, Boolean) -> Unit,
    onOpenPlayback: (Long?) -> Unit,
    onLoadPlaybackRoute: (Long, Long, Long, RouteTimePreset) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekPlayback: (Int) -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onExitPlayback: () -> Unit,
    onStartGeofencePlacement: (MapLatLng?) -> Unit,
    onUpdateDraftCenter: (MapLatLng) -> Unit,
    onUpdateDraftRadius: (Double) -> Unit,
    onCancelGeofencePlacement: () -> Unit,
    onSaveGeofence: (
        name: String,
        description: String,
        lat: Double,
        lng: Double,
        radiusMeters: Double,
        alertOnEnter: Boolean,
        alertOnExit: Boolean,
        assignedDeviceId: Long?,
        syncToServer: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val tileSources = remember { TraccarTileSources() }
    val hybridTransportOverlay = remember {
        TilesOverlay(
            MapTileProviderBasic(context, tileSources.esriTransportation),
            context
        ).apply {
            loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            loadingLineColor = android.graphics.Color.TRANSPARENT
        }
    }
    val hybridLabelsOverlay = remember {
        TilesOverlay(
            MapTileProviderBasic(context, tileSources.esriBoundariesAndPlaces),
            context
        ).apply {
            loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            loadingLineColor = android.graphics.Color.TRANSPARENT
        }
    }

    val mapView = remember {
        val initialTileSource = tileSources.forType(mapType)
        val initialProvider = MapTileProviderBasic(context, initialTileSource)
        MapView(context, initialProvider).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setTileSource(initialTileSource)
            setMultiTouchControls(true)
            setMaxZoomLevel(20.5)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(3.5)
            controller.setCenter(GeoPoint(20.0, 0.0))
        }
    }

    LaunchedEffect(mapType) {
        val targetSource = tileSources.forType(mapType)
        if (mapView.tileProvider.tileSource.name() != targetSource.name()) {
            mapView.setTileSource(targetSource)
        }
        mapView.invalidate()
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    var hasInitialCentered by remember { mutableStateOf(false) }
    LaunchedEffect(vehicles) {
        if (!hasInitialCentered) {
            val firstValid = vehicles.firstOrNull { it.hasValidCoordinate }
            if (firstValid != null) {
                hasInitialCentered = true
                mapView.controller.animateTo(
                    GeoPoint(firstValid.device.latitude, firstValid.device.longitude),
                    computeZoomForSpanMeters(mapView, firstValid.device.latitude, 500.0),
                    700L
                )
            }
        }
    }

    LaunchedEffect(cameraFocusEvent) {
        if (cameraFocusEvent != null) {
            mapView.controller.animateTo(
                GeoPoint(cameraFocusEvent.latitude, cameraFocusEvent.longitude),
                computeZoomForSpanMeters(mapView, cameraFocusEvent.latitude, 500.0),
                600L
            )
            onConsumeCameraFocus()
        }
    }

    LaunchedEffect(playbackState.isActive, playbackState.currentIndex, playbackState.isPlaying) {
        if (playbackState.isActive && playbackState.isPlaying) {
            playbackState.currentPoint?.let { pt ->
                mapView.controller.animateTo(GeoPoint(pt.latitude, pt.longitude))
            }
        }
    }

    val latestGeofenceDraft by rememberUpdatedState(geofenceDraft)
    val latestPlaybackActive by rememberUpdatedState(playbackState.isActive)

    var pendingEngineDialog by remember { mutableStateOf<Pair<DeviceEntity, Boolean>?>(null) }
    var pendingPinChallenge by remember { mutableStateOf<Pair<DeviceEntity, Boolean>?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var editingDriverVehicle by remember { mutableStateOf<TrackedVehicleUi?>(null) }
    var showSaveGeofenceDialog by remember { mutableStateOf(false) }
    var followSelected by remember { mutableStateOf(false) }

    val selectedVehicle = vehicles.firstOrNull { it.device.id == selectedDeviceId }

    LaunchedEffect(selectedDeviceId) {
        if (selectedDeviceId == null) {
            followSelected = false
        }
    }

    LaunchedEffect(
        followSelected,
        selectedVehicle?.device?.id,
        selectedVehicle?.device?.latitude,
        selectedVehicle?.device?.longitude
    ) {
        val v = selectedVehicle
        if (followSelected && v != null && v.hasValidCoordinate && !playbackState.isActive && !geofenceDraft.isPlacingOnMap) {
            mapView.controller.animateTo(GeoPoint(v.device.latitude, v.device.longitude))
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            update = { mv ->
                mv.overlays.clear()

                if (mapType == TraccarMapType.HYBRID) {
                    mv.overlays.add(hybridTransportOverlay)
                    mv.overlays.add(hybridLabelsOverlay)
                }

                // Tap receiver for placing geofences or clearing vehicle selection
                mv.overlays.add(
                    MapEventsOverlay(
                        object : MapEventsReceiver {
                            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                                if (latestGeofenceDraft.isPlacingOnMap) {
                                    onUpdateDraftCenter(MapLatLng(p.latitude, p.longitude))
                                    return true
                                } else if (!latestPlaybackActive) {
                                    onSelectDevice(null)
                                    return true
                                }
                                return false
                            }

                            override fun longPressHelper(p: GeoPoint): Boolean = false
                        }
                    )
                )

                // Saved Geofences
                geofences.filter { it.isEnabled }.forEach { zone ->
                    val polygon = Polygon(mv).apply {
                        val polyJson = zone.polygonPointsJson
                        points = if (!polyJson.isNullOrBlank()) {
                            TrackingMath.deserializePolygonPoints(polyJson)
                                .map { GeoPoint(it.lat, it.lng) }
                        } else {
                            Polygon.pointsAsCircle(
                                GeoPoint(zone.centerLat, zone.centerLng),
                                zone.radiusMeters
                            )
                        }
                        fillPaint.color = android.graphics.Color.argb(48, 6, 182, 212)
                        outlinePaint.color = android.graphics.Color.parseColor("#22D3EE")
                        outlinePaint.strokeWidth = 4f
                        title = zone.name
                    }
                    mv.overlays.add(polygon)
                }

                // Draft Geofence while placing
                if (geofenceDraft.isPlacingOnMap && geofenceDraft.center != null) {
                    val centerGeo = GeoPoint(geofenceDraft.center.latitude, geofenceDraft.center.longitude)
                    val draftCircle = Polygon(mv).apply {
                        points = Polygon.pointsAsCircle(centerGeo, geofenceDraft.radiusMeters)
                        fillPaint.color = android.graphics.Color.argb(72, 34, 211, 238)
                        outlinePaint.color = TelemetryCyan.toArgb()
                        outlinePaint.strokeWidth = 6f
                    }
                    mv.overlays.add(draftCircle)

                    val draftPin = Marker(mv).apply {
                        position = centerGeo
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = VehicleMarkerIcons.getPinDrawable(context, "#06B6D4")
                        title = "Geofence Center (${geofenceDraft.radiusMeters.toInt()} m)"
                    }
                    mv.overlays.add(draftPin)
                }

                if (playbackState.isActive) {
                    val pts = playbackState.points
                    if (pts.size >= 2) {
                        val fullGeoPoints = pts.map { GeoPoint(it.latitude, it.longitude) }
                        val routeLine = Polyline(mv).apply {
                            setPoints(fullGeoPoints)
                            outlinePaint.color = TelemetryCyan.toArgb()
                            outlinePaint.strokeWidth = 10f
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                        }
                        mv.overlays.add(routeLine)

                        val traversed = fullGeoPoints.take((playbackState.currentIndex + 1).coerceAtLeast(1))
                        if (traversed.size >= 2) {
                            val traversedLine = Polyline(mv).apply {
                                setPoints(traversed)
                                outlinePaint.color = StatusMovingGreen.toArgb()
                                outlinePaint.strokeWidth = 12f
                                outlinePaint.strokeCap = Paint.Cap.ROUND
                            }
                            mv.overlays.add(traversedLine)
                        }

                        mv.overlays.add(
                            Marker(mv).apply {
                                position = fullGeoPoints.first()
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                icon = VehicleMarkerIcons.getPinDrawable(context, "#22C55E")
                                title = "Route Start"
                            }
                        )
                        mv.overlays.add(
                            Marker(mv).apply {
                                position = fullGeoPoints.last()
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                icon = VehicleMarkerIcons.getPinDrawable(context, "#EF4444")
                                title = "Route End"
                            }
                        )
                    }

                    playbackState.currentPoint?.let { currentPt ->
                        val targetDevice = vehicles.firstOrNull { it.device.id == playbackState.deviceId }?.device
                        val symbol = targetDevice?.vehicleSymbol ?: VehicleSymbol.CAR
                        val ptState = if (TrackingMath.isMoving(currentPt.speedKnots, currentPt.motion)) {
                            MovementState.MOVING
                        } else {
                            MovementState.PARKED_UNDER_15M
                        }
                        val playbackMarker = Marker(mv).apply {
                            position = GeoPoint(currentPt.latitude, currentPt.longitude)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            rotation = currentPt.course.toFloat()
                            icon = VehicleMarkerIcons.getVehicleMarkerDrawable(
                                context = context,
                                symbol = symbol,
                                movementState = ptState,
                                isSelected = true,
                                engineCut = targetDevice?.engineCut == true
                            )
                            title = targetDevice?.name ?: "Playback"
                        }
                        mv.overlays.add(playbackMarker)
                    }
                } else {
                    // Live Vehicles & Movement Tails (spread co-located devices visually while preserving selection)
                    val placedVehicles = placeVehiclesWithCoLocationSpread(vehicles, selectedDeviceId)
                    placedVehicles.forEach { placed ->
                        val vehicle = placed.vehicle
                        if (vehicle.movementState == MovementState.MOVING && vehicle.tailPoints.size >= 2) {
                            val tailLine = Polyline(mv).apply {
                                val pts = vehicle.tailPoints.map { GeoPoint(it.latitude, it.longitude) }.toMutableList()
                                if (placed.isOffsetFromCluster && pts.isNotEmpty()) {
                                    pts[pts.lastIndex] = placed.displayPoint
                                }
                                setPoints(pts)
                                outlinePaint.color = vehicle.movementState.toStatusColor().toArgb()
                                outlinePaint.strokeWidth = 10f
                                outlinePaint.strokeCap = Paint.Cap.ROUND
                            }
                            mv.overlays.add(tailLine)
                        }

                        if (placed.isOffsetFromCluster) {
                            val tether = Polyline(mv).apply {
                                setPoints(listOf(placed.truePoint, placed.displayPoint))
                                outlinePaint.color = android.graphics.Color.argb(140, 148, 163, 184)
                                outlinePaint.strokeWidth = 3f
                            }
                            mv.overlays.add(tether)
                        }

                        val isSelected = vehicle.device.id == selectedDeviceId
                        val vehicleMarker = Marker(mv).apply {
                            position = placed.displayPoint
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            rotation = vehicle.device.course.toFloat()
                            icon = VehicleMarkerIcons.getVehicleMarkerDrawable(
                                context = context,
                                symbol = vehicle.device.vehicleSymbol,
                                movementState = vehicle.movementState,
                                isSelected = isSelected,
                                engineCut = vehicle.device.engineCut
                            )
                            title = vehicle.device.name
                            snippet = "${vehicle.formattedSpeed} • ${vehicle.parkedDurationText ?: "Moving"}"
                            setOnMarkerClickListener { _, _ ->
                                onSelectDevice(vehicle.device.id)
                                true
                            }
                        }
                        mv.overlays.add(vehicleMarker)
                    }
                }

                mv.invalidate()
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("osm_traccar_map")
        )

        // Top Floating Command Header (hidden during Route Playback so map stays wide open)
        if (!playbackState.isActive) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ConnectionStatusPill(
                        connectionStatus = connectionStatus,
                        vehicleCount = vehicles.size,
                        onClick = onOpenConnectDialog
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!geofenceDraft.isPlacingOnMap) {
                            SmallFloatingActionButton(
                                onClick = {
                                    val center = mapView.mapCenter
                                    val target = selectedVehicle?.takeIf { it.hasValidCoordinate }?.let {
                                        MapLatLng(it.device.latitude, it.device.longitude)
                                    } ?: MapLatLng(center.latitude, center.longitude)
                                    onStartGeofencePlacement(target)
                                },
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                contentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("map_add_geofence_button")
                            ) {
                                Icon(ViewTrackIcons.AddLocationAlt, contentDescription = "Create Geofence")
                            }
                            MapTypeLayersButton(
                                currentMapType = mapType,
                                onSelectMapType = onSelectMapType
                            )
                            SmallFloatingActionButton(
                                onClick = onSyncNow,
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("map_sync_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Sync Traccar Now")
                            }
                        }
                        if (!geofenceDraft.isPlacingOnMap && vehicles.count { it.hasValidCoordinate } > 1) {
                            SmallFloatingActionButton(
                                onClick = {
                                    followSelected = false
                                    val points = vehicles
                                        .filter { it.hasValidCoordinate }
                                        .map { GeoPoint(it.device.latitude, it.device.longitude) }
                                    if (points.size >= 2) {
                                        val bbox = BoundingBox.fromGeoPoints(points)
                                        mapView.zoomToBoundingBox(bbox, true, 140)
                                    } else if (points.size == 1) {
                                        mapView.controller.animateTo(
                                            points.first(),
                                            computeZoomForSpanMeters(mapView, points.first().latitude, 500.0),
                                            600L
                                        )
                                    }
                                },
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("map_fit_all_button")
                            ) {
                                Icon(ViewTrackIcons.ZoomOutMap, contentDescription = "Fit All Vehicles")
                            }
                        }
                        SmallFloatingActionButton(
                            onClick = {
                                val target = selectedVehicle?.takeIf { it.hasValidCoordinate }
                                    ?: vehicles.firstOrNull { it.hasValidCoordinate }
                                if (target != null) {
                                    if (selectedVehicle != null) {
                                        followSelected = !followSelected
                                    }
                                    mapView.controller.animateTo(
                                        GeoPoint(target.device.latitude, target.device.longitude),
                                        computeZoomForSpanMeters(mapView, target.device.latitude, 500.0),
                                        600L
                                    )
                                }
                            },
                            containerColor = if (followSelected && selectedVehicle != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                            },
                            contentColor = if (followSelected && selectedVehicle != null) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.testTag("map_recenter_button")
                        ) {
                            Icon(
                                ViewTrackIcons.MyLocation,
                                contentDescription = if (followSelected) "Following Vehicle" else "Center & Follow Vehicle"
                            )
                        }
                    }
                }

                if (vehicles.isNotEmpty() && !geofenceDraft.isPlacingOnMap) {
                    DeviceSelectorDropdownPill(
                        vehicles = vehicles,
                        selectedDeviceId = selectedDeviceId,
                        onSelectDevice = { devId ->
                            onSelectDevice(devId)
                            if (devId == null) followSelected = false
                        }
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                MapTypeLayersButton(
                    currentMapType = mapType,
                    onSelectMapType = onSelectMapType
                )
            }
        }

        if (mapType.isGoogleLayer &&
            vehicles.isNotEmpty() &&
            selectedVehicle == null &&
            !playbackState.isActive &&
            !geofenceDraft.isPlacingOnMap
        ) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("map_attribution_badge"),
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
            ) {
                Text(
                    text = GOOGLE_MAP_ATTRIBUTION,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        if (vehicles.isEmpty() && !playbackState.isActive && !geofenceDraft.isPlacingOnMap) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (connectionStatus is ConnectionStatus.Connected) {
                            "No Vehicles on This Account Yet"
                        } else {
                            "Sign in to ViewTrack"
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (connectionStatus is ConnectionStatus.Connected) {
                            "Signed in as ${connectionStatus.userLabel}. Add a tracker device in the Fleet tab or send positions to see live vehicle markers and movement tails."
                        } else {
                            "Sign in with your Traccar username and password to stream real-time GPS vehicle positions, movement tails, geofence alerts, and engine commands."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onOpenConnectDialog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("empty_connect_traccar_button")
                    ) {
                        Text(
                            if (connectionStatus is ConnectionStatus.Connected) {
                                "Switch Account"
                            } else {
                                "Sign In"
                            }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = geofenceDraft.isPlacingOnMap,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            GeofencePlacementCard(
                draft = geofenceDraft,
                onRadiusChange = onUpdateDraftRadius,
                onCancel = onCancelGeofencePlacement,
                onConfirmLocation = { showSaveGeofenceDialog = true }
            )
        }

        AnimatedVisibility(
            visible = playbackState.isActive && !geofenceDraft.isPlacingOnMap,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            HistoricalPlaybackCard(
                vehicles = vehicles,
                playbackState = playbackState,
                useMetricUnits = useMetricUnits,
                onSelectVehicleAndLoad = { devId, preset ->
                    val now = System.currentTimeMillis()
                    onLoadPlaybackRoute(devId, now - preset.durationMs, now, preset)
                },
                onTogglePlayPause = onTogglePlayPause,
                onSeek = onSeekPlayback,
                onCycleSpeed = onCyclePlaybackSpeed,
                onExit = onExitPlayback
            )
        }

        AnimatedVisibility(
            visible = selectedVehicle != null && !playbackState.isActive && !geofenceDraft.isPlacingOnMap,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            selectedVehicle?.let { v ->
                SelectedVehicleBottomCard(
                    vehicle = v,
                    isCommandBusy = commandBusyDeviceId == v.device.id,
                    isFollowing = followSelected,
                    onToggleFollow = { followSelected = !followSelected },
                    onEditDriver = { editingDriverVehicle = v },
                    onClose = {
                        followSelected = false
                        onSelectDevice(null)
                    },
                    onEngineCutClick = { pendingEngineDialog = v.device to true },
                    onEngineStartClick = { pendingEngineDialog = v.device to false },
                    onPlaybackClick = { onOpenPlayback(v.device.id) },
                    onAddGeofenceHere = {
                        onStartGeofencePlacement(MapLatLng(v.device.latitude, v.device.longitude))
                    }
                )
            }
        }
    }

    editingDriverVehicle?.let { target ->
        AssignDriverDialog(
            vehicleName = target.device.name,
            currentName = target.driverName,
            currentPhone = target.driverPhone,
            onSave = { name, phone ->
                editingDriverVehicle = null
                onSaveDriver(target.device.id, name, phone)
            },
            onRemove = {
                editingDriverVehicle = null
                onRemoveDriver(target.device.id)
            },
            onDismiss = { editingDriverVehicle = null }
        )
    }

    pendingEngineDialog?.let { (device, cut) ->
        EngineCommandConfirmDialog(
            deviceName = device.name,
            isCutCommand = cut,
            requireLockNotice = engineLockEnabled,
            onConfirm = {
                pendingEngineDialog = null
                if (!engineLockEnabled) {
                    onSendEngineCommand(device, cut)
                } else {
                    launchEngineBiometricPrompt(
                        context = context,
                        title = if (cut) "Confirm Engine Cut" else "Confirm Engine Start",
                        subtitle = "Authenticate to control ${device.name}",
                        hasCustomPinFallback = hasCustomEnginePin,
                        onAuthenticated = { onSendEngineCommand(device, cut) },
                        onFallbackToPin = {
                            pinError = null
                            pendingPinChallenge = device to cut
                        },
                        onError = { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    )
                }
            },
            onDismiss = { pendingEngineDialog = null }
        )
    }

    pendingPinChallenge?.let { (device, cut) ->
        EnginePinVerifyDialog(
            title = if (cut) "PIN to Cut Engine" else "PIN to Start Engine",
            subtitle = "Enter your ViewTrack security PIN for ${device.name}.",
            errorMessage = pinError,
            onSubmitPin = { entered ->
                onVerifyEnginePin(entered) { ok ->
                    if (ok) {
                        pendingPinChallenge = null
                        pinError = null
                        onSendEngineCommand(device, cut)
                    } else {
                        pinError = "Incorrect PIN. Try again."
                    }
                }
            },
            onDismiss = {
                pendingPinChallenge = null
                pinError = null
            }
        )
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    if (showSaveGeofenceDialog && geofenceDraft.center != null) {
        SaveGeofenceDialog(
            center = geofenceDraft.center,
            radiusMeters = geofenceDraft.radiusMeters,
            vehicles = vehicles,
            onSave = { name, desc, alertEnter, alertExit, deviceId, syncRemote ->
                showSaveGeofenceDialog = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    (alertEnter || alertExit) &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onSaveGeofence(
                    name,
                    desc,
                    geofenceDraft.center.latitude,
                    geofenceDraft.center.longitude,
                    geofenceDraft.radiusMeters,
                    alertEnter,
                    alertExit,
                    deviceId,
                    syncRemote
                )
            },
            onDismiss = { showSaveGeofenceDialog = false }
        )
    }
}

@Composable
private fun ConnectionStatusPill(
    connectionStatus: ConnectionStatus,
    vehicleCount: Int,
    onClick: () -> Unit
) {
    val (label, dotColor, icon) = when (connectionStatus) {
        is ConnectionStatus.Connected -> Triple(
            if (connectionStatus.liveSocket) "LIVE • $vehicleCount" else "SYNC • $vehicleCount",
            StatusMovingGreen,
            ViewTrackIcons.Wifi
        )
        ConnectionStatus.Connecting -> Triple("SIGNING IN...", StatusParkedShortYellow, ViewTrackIcons.Wifi)
        is ConnectionStatus.Error -> Triple("RETRY SIGN IN", StatusParkedLongRed, ViewTrackIcons.CloudOff)
        ConnectionStatus.Disconnected -> Triple("SIGN IN", MaterialTheme.colorScheme.primary, ViewTrackIcons.CloudOff)
    }

    Surface(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("connection_status_pill"),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = dotColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SelectedVehicleBottomCard(
    vehicle: TrackedVehicleUi,
    isCommandBusy: Boolean,
    isFollowing: Boolean,
    onToggleFollow: () -> Unit,
    onEditDriver: () -> Unit,
    onClose: () -> Unit,
    onEngineCutClick: () -> Unit,
    onEngineStartClick: () -> Unit,
    onPlaybackClick: () -> Unit,
    onAddGeofenceHere: () -> Unit
) {
    val dev = vehicle.device
    val cardContext = LocalContext.current
    val hasDriver = vehicle.driverName.isNotBlank() || vehicle.driverPhone.isNotBlank()
    Surface(
        modifier = Modifier
            .padding(12.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("selected_vehicle_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(vehicle.movementState.toStatusColor().copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = dev.vehicleSymbol.toVectorIcon(),
                            contentDescription = dev.vehicleSymbol.label,
                            tint = vehicle.movementState.toStatusColor()
                        )
                    }
                    Column {
                        Text(
                            text = dev.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = String.format(Locale.US, "%.5f, %.5f", dev.latitude, dev.longitude),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (vehicle.hasValidCoordinate) {
                        IconButton(
                            onClick = {
                                shareVehicleLocation(
                                    context = cardContext,
                                    vehicleName = dev.name,
                                    latitude = dev.latitude,
                                    longitude = dev.longitude,
                                    formattedSpeed = vehicle.formattedSpeed,
                                    statusLabel = vehicle.parkedDurationText ?: vehicle.movementState.label,
                                    lastUpdateMs = dev.lastUpdateMs
                                )
                            },
                            modifier = Modifier.testTag("map_share_vehicle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share live location",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onClose, modifier = Modifier.testTag("close_vehicle_card_button")) {
                        Icon(Icons.Filled.Close, contentDescription = "Close vehicle panel")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MovementStatusPill(
                    movementState = vehicle.movementState,
                    parkedText = vehicle.parkedDurationText
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = isFollowing,
                        onClick = onToggleFollow,
                        label = { Text(if (isFollowing) "Following" else "Follow", maxLines = 1) },
                        modifier = Modifier.testTag("vehicle_follow_chip")
                    )
                    Text(
                        text = vehicle.formattedSpeed,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Driver quick bar
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onEditDriver)
                    .testTag("map_driver_row")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (hasDriver) Icons.Filled.Person else ViewTrackIcons.PersonAdd,
                            contentDescription = "Driver",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (hasDriver) {
                                listOf(vehicle.driverName, vehicle.driverPhone)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • ")
                            } else {
                                "Tap to assign driver contact"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (vehicle.driverPhone.isNotBlank()) {
                        IconButton(
                            onClick = {
                                callDriverPhone(cardContext, vehicle.driverName, vehicle.driverPhone)
                            },
                            modifier = Modifier.testTag("map_call_driver_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Phone,
                                contentDescription = "Call driver",
                                tint = StatusMovingGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onEngineCutClick,
                    enabled = !isCommandBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EngineCutRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cut_engine_button")
                ) {
                    if (isCommandBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(ViewTrackIcons.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cut Engine", maxLines = 1)
                    }
                }
                Button(
                    onClick = onEngineStartClick,
                    enabled = !isCommandBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EngineStartGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("start_engine_button")
                ) {
                    Icon(ViewTrackIcons.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Start Engine", maxLines = 1)
                }
            }

            val cardContext = LocalContext.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPlaybackClick,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vehicle_playback_button")
                ) {
                    Icon(ViewTrackIcons.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Playback", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onAddGeofenceHere,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vehicle_add_zone_button")
                ) {
                    Icon(ViewTrackIcons.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Zone", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = {
                        openGoogleMapsDirections(
                            context = cardContext,
                            latitude = dev.latitude,
                            longitude = dev.longitude,
                            label = dev.name
                        )
                    },
                    enabled = vehicle.hasValidCoordinate,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vehicle_find_button")
                ) {
                    Icon(ViewTrackIcons.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Find", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun GeofencePlacementCard(
    draft: GeofenceDraftUi,
    onRadiusChange: (Double) -> Unit,
    onCancel: () -> Unit,
    onConfirmLocation: () -> Unit
) {
    Surface(
        modifier = Modifier
            .padding(12.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("geofence_placement_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Place Geofence Zone", style = MaterialTheme.typography.titleLarge)
            Text(
                text = if (draft.center == null) {
                    "Tap anywhere on the map to position the zone center."
                } else {
                    String.format(
                        Locale.US,
                        "Center: %.5f, %.5f • Radius: %d m (tap map to move)",
                        draft.center.latitude,
                        draft.center.longitude,
                        draft.radiusMeters.toInt()
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = draft.radiusMeters.toFloat(),
                onValueChange = { onRadiusChange(it.toDouble()) },
                valueRange = 50f..3000f
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = onConfirmLocation,
                    enabled = draft.center != null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("geofence_confirm_placement_button")
                ) {
                    Text("Name & Save Zone")
                }
            }
        }
    }
}

@Composable
private fun HistoricalPlaybackCard(
    vehicles: List<TrackedVehicleUi>,
    playbackState: PlaybackUiState,
    useMetricUnits: Boolean,
    onSelectVehicleAndLoad: (Long, RouteTimePreset) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Int) -> Unit,
    onCycleSpeed: () -> Unit,
    onExit: () -> Unit
) {
    val activeDeviceId = playbackState.deviceId ?: vehicles.firstOrNull()?.device?.id
    val activeVehicleName = vehicles.firstOrNull { it.device.id == activeDeviceId }?.device?.name ?: "Vehicle"
    val currentPt = playbackState.currentPoint

    var showVehicleMenu by remember { mutableStateOf(false) }
    var showPresetMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("historical_playback_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Compact single header row: Vehicle dropdown + Time preset dropdown + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = ViewTrackIcons.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Box {
                        Surface(
                            modifier = Modifier.clickable(enabled = vehicles.isNotEmpty()) { showVehicleMenu = true },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = activeVehicleName,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 140.dp)
                                )
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Select vehicle", modifier = Modifier.size(16.dp))
                            }
                        }
                        DropdownMenu(
                            expanded = showVehicleMenu,
                            onDismissRequest = { showVehicleMenu = false }
                        ) {
                            vehicles.forEach { v ->
                                DropdownMenuItem(
                                    text = { Text(v.device.name) },
                                    onClick = {
                                        showVehicleMenu = false
                                        onSelectVehicleAndLoad(v.device.id, playbackState.preset)
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        Surface(
                            modifier = Modifier.clickable { showPresetMenu = true },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = playbackState.preset.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Select time range", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                            }
                        }
                        DropdownMenu(
                            expanded = showPresetMenu,
                            onDismissRequest = { showPresetMenu = false }
                        ) {
                            RouteTimePreset.entries.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(preset.label) },
                                    onClick = {
                                        showPresetMenu = false
                                        if (activeDeviceId != null) {
                                            onSelectVehicleAndLoad(activeDeviceId, preset)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onExit,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("exit_playback_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Exit Playback", modifier = Modifier.size(18.dp))
                }
            }

            when {
                playbackState.isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Loading route...", style = MaterialTheme.typography.bodySmall)
                    }
                }
                playbackState.errorMessage != null -> {
                    Text(
                        text = playbackState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                playbackState.points.isNotEmpty() -> {
                    val maxIdx = (playbackState.points.size - 1).coerceAtLeast(1)
                    Slider(
                        value = playbackState.currentIndex.toFloat(),
                        onValueChange = { onSeek(it.toInt()) },
                        valueRange = 0f..maxIdx.toFloat(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .testTag("playback_timeline_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = onTogglePlayPause,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("playback_play_pause_button")
                        ) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) ViewTrackIcons.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (playbackState.isPlaying) "Pause" else "Play", style = MaterialTheme.typography.labelMedium)
                        }

                        if (currentPt != null) {
                            val speedVal = if (useMetricUnits) {
                                "${TrackingMath.knotsToKmh(currentPt.speedKnots).toInt()} km/h"
                            } else {
                                "${TrackingMath.knotsToMph(currentPt.speedKnots).toInt()} mph"
                            }
                            Text(
                                text = "${TrackingMath.formatShortClock(currentPt.fixTimeMs)} • $speedVal • ${playbackState.currentIndex + 1}/${playbackState.points.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                            )
                        }

                        OutlinedButton(
                            onClick = onCycleSpeed,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("playback_speed_button")
                        ) {
                            Text("${playbackState.speedMultiplier}x", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveGeofenceDialog(
    center: MapLatLng,
    radiusMeters: Double,
    vehicles: List<TrackedVehicleUi>,
    onSave: (
        name: String,
        description: String,
        alertEnter: Boolean,
        alertExit: Boolean,
        deviceId: Long?,
        syncRemote: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var alertEnter by remember { mutableStateOf(true) }
    var alertExit by remember { mutableStateOf(true) }
    var selectedDeviceId by remember { mutableStateOf<Long?>(null) }
    var syncRemote by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Geofence Zone", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = String.format(
                        Locale.US,
                        "%.5f, %.5f • Radius %d m",
                        center.latitude,
                        center.longitude,
                        radiusMeters.toInt()
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Zone Name") },
                    placeholder = { Text("e.g. Main Warehouse") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("geofence_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = alertEnter, onCheckedChange = { alertEnter = it })
                    Text("Notify on Enter", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = alertExit, onCheckedChange = { alertExit = it })
                    Text("Notify on Exit", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = syncRemote, onCheckedChange = { syncRemote = it })
                    Text("Also sync to Traccar", style = MaterialTheme.typography.bodyMedium)
                }
                if (vehicles.isNotEmpty()) {
                    Text("Monitor Vehicle", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedDeviceId == null,
                            onClick = { selectedDeviceId = null },
                            label = { Text("All Vehicles") }
                        )
                        vehicles.forEach { v ->
                            FilterChip(
                                selected = selectedDeviceId == v.device.id,
                                onClick = { selectedDeviceId = v.device.id },
                                label = { Text(v.device.name) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, description, alertEnter, alertExit, selectedDeviceId, syncRemote) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_geofence_confirm_button")
            ) {
                Text("Save Zone")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun computeZoomForSpanMeters(
    mapView: MapView,
    latitude: Double,
    targetSpanMeters: Double = 500.0
): Double {
    val viewportPx = mapView.height.takeIf { it > 0 }
        ?: (mapView.context.resources.displayMetrics.heightPixels * 0.80).toInt().coerceAtLeast(800)
    val cosLat = cos(Math.toRadians(latitude)).coerceAtLeast(0.1)
    val tileSizePx = TileSystem.getTileSize().toDouble().coerceAtLeast(256.0)
    val desiredMetersPerPx = targetSpanMeters / viewportPx.toDouble()
    val rawZoom = log2((cosLat * 40075016.686) / (tileSizePx * desiredMetersPerPx))
    return rawZoom.coerceIn(15.0, mapView.maxZoomLevel.coerceAtLeast(20.5))
}

@Composable
private fun DeviceSelectorDropdownPill(
    vehicles: List<TrackedVehicleUi>,
    selectedDeviceId: Long?,
    onSelectDevice: (Long?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedVehicle = vehicles.firstOrNull { it.device.id == selectedDeviceId }
    val borderColor = selectedVehicle?.movementState?.toStatusColor() ?: MaterialTheme.colorScheme.primary

    Box {
        Surface(
            modifier = Modifier
                .clickable { expanded = true }
                .testTag("map_device_dropdown_pill"),
            shape = RoundedCornerShape(50),
            color = if (selectedVehicle != null) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
            },
            border = BorderStroke(1.dp, if (selectedVehicle != null) MaterialTheme.colorScheme.primary else borderColor.copy(alpha = 0.65f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = selectedVehicle?.device?.vehicleSymbol?.toVectorIcon() ?: ViewTrackIcons.DirectionsCar,
                    contentDescription = selectedVehicle?.device?.name ?: "All Devices",
                    tint = borderColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = selectedVehicle?.device?.name ?: "All Devices (${vehicles.size})",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 180.dp)
                )
                if (selectedVehicle != null) {
                    Text(
                        text = selectedVehicle.formattedSpeed,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = "Choose device",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 220.dp, max = 320.dp)
        ) {
            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = ViewTrackIcons.DirectionsCar,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "All Devices (${vehicles.size})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                },
                trailingIcon = if (selectedDeviceId == null) {
                    { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                } else null,
                onClick = {
                    expanded = false
                    onSelectDevice(null)
                },
                modifier = Modifier.testTag("dropdown_all_devices")
            )

            vehicles.forEach { v ->
                val isSelected = v.device.id == selectedDeviceId
                val statusColor = v.movementState.toStatusColor()
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = v.device.vehicleSymbol.toVectorIcon(),
                                contentDescription = v.device.vehicleSymbol.label,
                                tint = statusColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = v.device.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${v.formattedSpeed} • ${v.parkedDurationText ?: v.movementState.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    trailingIcon = if (isSelected) {
                        { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelectDevice(v.device.id)
                    },
                    modifier = Modifier.testTag("dropdown_device_${v.device.id}")
                )
            }
        }
    }
}

internal data class MapPlacedVehicle(
    val vehicle: TrackedVehicleUi,
    val displayPoint: GeoPoint,
    val truePoint: GeoPoint,
    val isOffsetFromCluster: Boolean
)

internal fun placeVehiclesWithCoLocationSpread(
    vehicles: List<TrackedVehicleUi>,
    selectedDeviceId: Long?
): List<MapPlacedVehicle> {
    val valid = vehicles.filter { it.hasValidCoordinate }
    if (valid.isEmpty()) return emptyList()

    val clusterRadiusMeters = 20.0
    val clusters = mutableListOf<MutableList<TrackedVehicleUi>>()
    for (v in valid) {
        val matchingCluster = clusters.firstOrNull { cluster ->
            val anchor = cluster.first()
            TrackingMath.haversineDistanceMeters(
                anchor.device.latitude,
                anchor.device.longitude,
                v.device.latitude,
                v.device.longitude
            ) <= clusterRadiusMeters
        }
        if (matchingCluster != null) {
            matchingCluster.add(v)
        } else {
            clusters.add(mutableListOf(v))
        }
    }

    val placed = mutableListOf<MapPlacedVehicle>()
    for (cluster in clusters) {
        if (cluster.size == 1) {
            val v = cluster.first()
            val pt = GeoPoint(v.device.latitude, v.device.longitude)
            placed.add(MapPlacedVehicle(v, pt, pt, isOffsetFromCluster = false))
            continue
        }

        val ordered = cluster.sortedWith(
            compareBy<TrackedVehicleUi> { if (it.device.id == selectedDeviceId) 0 else 1 }
                .thenBy { it.device.id }
        )
        val hasSelected = ordered.first().device.id == selectedDeviceId
        val anchorLat = ordered.first().device.latitude
        val anchorLng = ordered.first().device.longitude
        val cosLat = cos(Math.toRadians(anchorLat)).coerceAtLeast(0.1)

        if (hasSelected) {
            val selected = ordered.first()
            val selectedPt = GeoPoint(selected.device.latitude, selected.device.longitude)
            placed.add(MapPlacedVehicle(selected, selectedPt, selectedPt, isOffsetFromCluster = false))

            val others = ordered.drop(1)
            val radiusMeters = 28.0
            others.forEachIndexed { idx, other ->
                val theta = (2.0 * PI * idx) / others.size
                val dLat = (radiusMeters * cos(theta)) / 111_320.0
                val dLng = (radiusMeters * sin(theta)) / (111_320.0 * cosLat)
                val truePt = GeoPoint(other.device.latitude, other.device.longitude)
                val offsetPt = GeoPoint(anchorLat + dLat, anchorLng + dLng)
                placed.add(MapPlacedVehicle(other, offsetPt, truePt, isOffsetFromCluster = true))
            }
        } else {
            val radiusMeters = 22.0
            ordered.forEachIndexed { idx, item ->
                val theta = (2.0 * PI * idx) / ordered.size
                val dLat = (radiusMeters * cos(theta)) / 111_320.0
                val dLng = (radiusMeters * sin(theta)) / (111_320.0 * cosLat)
                val truePt = GeoPoint(item.device.latitude, item.device.longitude)
                val offsetPt = GeoPoint(anchorLat + dLat, anchorLng + dLng)
                placed.add(MapPlacedVehicle(item, offsetPt, truePt, isOffsetFromCluster = true))
            }
        }
    }

    return placed.sortedBy { if (it.vehicle.device.id == selectedDeviceId) 1 else 0 }
}

@Composable
private fun MapTypeLayersButton(
    currentMapType: TraccarMapType,
    onSelectMapType: (TraccarMapType) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        SmallFloatingActionButton(
            onClick = { expanded = true },
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("map_layers_button")
        ) {
            Icon(ViewTrackIcons.Layers, contentDescription = "Select Map Type")
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 220.dp, max = 300.dp)
        ) {
            TraccarMapType.entries.forEach { type ->
                val isSelected = type == currentMapType
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                            Text(
                                text = type.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    trailingIcon = if (isSelected) {
                        { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelectMapType(type)
                    },
                    modifier = Modifier.testTag("map_type_option_${type.name.lowercase()}")
                )
            }
        }
    }
}

internal const val GOOGLE_MAP_ATTRIBUTION = "Map data © Google"

private val TraccarMapType.isGoogleLayer: Boolean
    get() = this == TraccarMapType.GOOGLE_STREETS ||
        this == TraccarMapType.GOOGLE_SATELLITE ||
        this == TraccarMapType.GOOGLE_HYBRID

internal class TraccarTileSources {
    private val googleBaseUrls = arrayOf(
        "https://mt0.google.com/vt/",
        "https://mt1.google.com/vt/",
        "https://mt2.google.com/vt/",
        "https://mt3.google.com/vt/"
    )

    private fun googleSource(name: String, lyrs: String): OnlineTileSourceBase {
        return object : OnlineTileSourceBase(
            name,
            0,
            20,
            256,
            ".png",
            googleBaseUrls,
            GOOGLE_MAP_ATTRIBUTION
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
                val z = MapTileIndex.getZoom(pMapTileIndex)
                return "${baseUrl}lyrs=$lyrs&x=$x&y=$y&z=$z"
            }
        }
    }

    val googleStreets: OnlineTileSourceBase = googleSource(
        name = "GoogleStreets",
        lyrs = "m"
    )

    val googleSatellite: OnlineTileSourceBase = googleSource(
        name = "GoogleSatellite",
        lyrs = "s"
    )

    val googleHybrid: OnlineTileSourceBase = googleSource(
        name = "GoogleHybrid",
        lyrs = "y"
    )

    private fun arcGisSource(name: String, url: String, extension: String = ""): ITileSource {
        return object : OnlineTileSourceBase(
            name,
            0,
            19,
            256,
            extension,
            arrayOf(url)
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                return "${baseUrl}${MapTileIndex.getZoom(pMapTileIndex)}/${MapTileIndex.getY(pMapTileIndex)}/${MapTileIndex.getX(pMapTileIndex)}"
            }
        }
    }

    private val esriSatellite: ITileSource = arcGisSource(
        name = "EsriWorldImagery",
        url = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"
    )

    val esriTransportation: ITileSource = arcGisSource(
        name = "EsriWorldTransportation",
        url = "https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/"
    )

    val esriBoundariesAndPlaces: ITileSource = arcGisSource(
        name = "EsriWorldBoundariesAndPlaces",
        url = "https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/"
    )

    fun forType(mapType: TraccarMapType): ITileSource = when (mapType) {
        TraccarMapType.GOOGLE_STREETS -> googleStreets
        TraccarMapType.GOOGLE_SATELLITE -> googleSatellite
        TraccarMapType.GOOGLE_HYBRID -> googleHybrid
        TraccarMapType.OSM -> TileSourceFactory.MAPNIK
        TraccarMapType.HYBRID -> esriSatellite
    }
}
