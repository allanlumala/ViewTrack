package com.example.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.data.local.DeviceEntity
import com.example.data.local.GeofenceEntity
import com.example.data.local.TrackedVehicleUi
import com.example.domain.TrackingMath
import com.example.model.ConnectionStatus
import com.example.model.GeofenceDraftUi
import com.example.model.MapLatLng
import com.example.model.MovementState
import com.example.model.RouteTimePreset
import com.example.model.TraccarConnectionConfig
import com.example.model.TraccarMapType
import com.example.model.VehicleSymbol
import com.example.ui.PlaybackUiState
import com.example.ui.components.AddDeviceDialog
import com.example.ui.components.AssignDriverDialog
import com.example.ui.components.EngineCommandConfirmDialog
import com.example.ui.components.EnginePinVerifyDialog
import com.example.ui.components.VehicleSymbolIcon
import com.example.ui.components.getStatusColor
import com.example.ui.map.VehicleMarkerBitmaps
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ViewTrackColors
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sin

private data class MapPlacedVehicle(
    val vehicle: TrackedVehicleUi,
    val displayPoint: GeoPoint,
    val truePoint: GeoPoint,
    val isOffsetFromCluster: Boolean
)

private data class PendingMapEngineCommand(
    val device: DeviceEntity,
    val cut: Boolean
)

private val DEFAULT_MAP_CENTER = GeoPoint(0.347596, 32.58252)
private const val DEFAULT_SCREEN_WIDTH_METERS = 500.0

private fun getZoomForScreenWidthMeters(
    mapView: MapView?,
    latitude: Double,
    widthMeters: Double = DEFAULT_SCREEN_WIDTH_METERS
): Double {
    val widthPx = mapView?.width?.takeIf { it > 0 }?.toDouble() ?: 1080.0
    val clampedCos = cos(Math.toRadians(latitude)).coerceAtLeast(0.1)
    val earthCircumferenceMeters = 40_075_016.68557849
    val rawZoom = log2((earthCircumferenceMeters * clampedCos * widthPx) / (256.0 * widthMeters))
    return rawZoom.coerceIn(3.0, 19.0)
}

private fun placeVehiclesWithCoLocationSpread(
    vehicles: List<TrackedVehicleUi>,
    selectedDeviceId: Int?
): List<MapPlacedVehicle> {
    val valid = vehicles.filter { it.hasValidCoordinate }
    if (valid.isEmpty()) return emptyList()

    val clusterRadiusMeters = 20.0
    val clusters = mutableListOf<MutableList<TrackedVehicleUi>>()

    for (v in valid) {
        val match = clusters.firstOrNull { cluster ->
            val anchor = cluster.first()
            TrackingMath.haversineDistanceMeters(
                anchor.device.latitude,
                anchor.device.longitude,
                v.device.latitude,
                v.device.longitude
            ) <= clusterRadiusMeters
        }
        if (match != null) {
            match.add(v)
        } else {
            clusters.add(mutableListOf(v))
        }
    }

    val placed = mutableListOf<MapPlacedVehicle>()
    for (cluster in clusters) {
        if (cluster.size == 1) {
            val v = cluster.first()
            val pt = GeoPoint(v.device.latitude, v.device.longitude)
            placed.add(MapPlacedVehicle(v, pt, pt, false))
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
            val sel = ordered.first()
            val selPt = GeoPoint(sel.device.latitude, sel.device.longitude)
            placed.add(MapPlacedVehicle(sel, selPt, selPt, false))

            val others = ordered.drop(1)
            val radiusMeters = 28.0
            others.forEachIndexed { idx, other ->
                val theta = (2.0 * Math.PI * idx) / others.size
                val dLat = (radiusMeters * cos(theta)) / 111_320.0
                val dLng = (radiusMeters * sin(theta)) / (111_320.0 * cosLat)
                placed.add(
                    MapPlacedVehicle(
                        vehicle = other,
                        displayPoint = GeoPoint(anchorLat + dLat, anchorLng + dLng),
                        truePoint = GeoPoint(other.device.latitude, other.device.longitude),
                        isOffsetFromCluster = true
                    )
                )
            }
        } else {
            val radiusMeters = 22.0
            ordered.forEachIndexed { idx, item ->
                val theta = (2.0 * Math.PI * idx) / ordered.size
                val dLat = (radiusMeters * cos(theta)) / 111_320.0
                val dLng = (radiusMeters * sin(theta)) / (111_320.0 * cosLat)
                placed.add(
                    MapPlacedVehicle(
                        vehicle = item,
                        displayPoint = GeoPoint(anchorLat + dLat, anchorLng + dLng),
                        truePoint = GeoPoint(item.device.latitude, item.device.longitude),
                        isOffsetFromCluster = true
                    )
                )
            }
        }
    }

    return placed.sortedBy { if (it.vehicle.device.id == selectedDeviceId) 1 else 0 }
}

private fun makeTileSource(
    name: String,
    maxZoom: Int,
    urlBuilder: (z: Int, x: Int, y: Int) -> String
): OnlineTileSourceBase {
    return object : OnlineTileSourceBase(name, 0, maxZoom, 256, ".png", arrayOf("")) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return urlBuilder(z, x, y)
        }
    }
}

private fun applyMapType(mapView: MapView, mapType: TraccarMapType, refOverlays: MutableList<TilesOverlay>) {
    val context = mapView.context
    refOverlays.forEach { mapView.overlays.remove(it) }
    refOverlays.clear()

    when (mapType) {
        TraccarMapType.GOOGLE_HYBRID -> {
            mapView.setTileSource(
                makeTileSource("GoogleHybrid", 20) { z, x, y ->
                    "https://mt${(x + y) % 4}.google.com/vt/lyrs=y&x=$x&y=$y&z=$z"
                }
            )
        }
        TraccarMapType.GOOGLE_STREETS -> {
            mapView.setTileSource(
                makeTileSource("GoogleStreets", 20) { z, x, y ->
                    "https://mt${(x + y) % 4}.google.com/vt/lyrs=m&x=$x&y=$y&z=$z"
                }
            )
        }
        TraccarMapType.GOOGLE_SATELLITE -> {
            mapView.setTileSource(
                makeTileSource("GoogleSatellite", 20) { z, x, y ->
                    "https://mt${(x + y) % 4}.google.com/vt/lyrs=s&x=$x&y=$y&z=$z"
                }
            )
        }
        TraccarMapType.OSM -> {
            mapView.setTileSource(
                makeTileSource("OSMStandard", 19) { z, x, y ->
                    "https://tile.openstreetmap.org/$z/$x/$y.png"
                }
            )
        }
        TraccarMapType.HYBRID -> {
            mapView.setTileSource(
                makeTileSource("EsriWorldImagery", 19) { z, x, y ->
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
                }
            )
            val roadsSource = makeTileSource("EsriTransport", 19) { z, x, y ->
                "https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/$z/$y/$x"
            }
            val labelsSource = makeTileSource("EsriPlaces", 19) { z, x, y ->
                "https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_And_Places/MapServer/tile/$z/$y/$x"
            }
            val roadsOverlay = TilesOverlay(MapTileProviderBasic(context, roadsSource), context).apply {
                loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            }
            val labelsOverlay = TilesOverlay(MapTileProviderBasic(context, labelsSource), context).apply {
                loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            }
            refOverlays.add(roadsOverlay)
            refOverlays.add(labelsOverlay)
            mapView.overlays.add(0, labelsOverlay)
            mapView.overlays.add(0, roadsOverlay)
        }
    }
    mapView.invalidate()
}

@Composable
fun LiveTrackingMapScreen(
    vehicles: List<TrackedVehicleUi>,
    geofences: List<GeofenceEntity>,
    selectedDeviceId: Int?,
    connectionStatus: ConnectionStatus,
    playbackState: PlaybackUiState,
    geofenceDraft: GeofenceDraftUi,
    cameraFocusEvent: MapLatLng?,
    commandBusyDeviceId: Int?,
    config: TraccarConnectionConfig,
    onSelectDevice: (Int?) -> Unit,
    onConsumeCameraFocus: () -> Unit,
    onSyncNow: () -> Unit,
    onSendEngineCommand: (DeviceEntity, Boolean) -> Unit,
    verifyEnginePin: (String) -> Boolean,
    onSaveDriverAssignment: (Int, String, String) -> Unit,
    onRemoveDriverAssignment: (Int) -> Unit,
    onSetMapType: (TraccarMapType) -> Unit,
    onOpenPlayback: (Int?) -> Unit,
    onLoadPlaybackRoute: (Int, Long, Long, RouteTimePreset) -> Unit,
    onTogglePlaybackPlayPause: () -> Unit,
    onSeekPlayback: (Int) -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onExitPlaybackMode: () -> Unit,
    onStartGeofencePlacement: (MapLatLng?) -> Unit,
    onUpdateGeofenceDraftCenter: (MapLatLng) -> Unit,
    onUpdateGeofenceDraftRadius: (Double) -> Unit,
    onCancelGeofencePlacement: () -> Unit,
    onSaveGeofence: (
        name: String,
        description: String,
        lat: Double,
        lng: Double,
        radiusMeters: Double,
        alertOnEnter: Boolean,
        alertOnExit: Boolean,
        assignedDeviceId: Int?,
        syncToServer: Boolean
    ) -> Unit,
    onOpenConnectDialog: () -> Unit,
    onAddDevice: (String, String, VehicleSymbol) -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var followSelected by remember { mutableStateOf(true) }
    var showVehicleDetails by remember { mutableStateOf(false) }
    var showAddDeviceDialog by remember { mutableStateOf(false) }
    var showLayersMenu by remember { mutableStateOf(false) }
    var showDeviceMenu by remember { mutableStateOf(false) }
    var showSaveGeofenceModal by remember { mutableStateOf(false) }
    var pendingEngineDialog by remember { mutableStateOf<PendingMapEngineCommand?>(null) }
    var pendingPinChallenge by remember { mutableStateOf<PendingMapEngineCommand?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var editingDriverVehicle by remember { mutableStateOf<TrackedVehicleUi?>(null) }

    val selectedVehicle = remember(vehicles, selectedDeviceId) {
        vehicles.firstOrNull { it.device.id == selectedDeviceId }
    }
    LaunchedEffect(selectedDeviceId) {
        if (selectedDeviceId == null) {
            showVehicleDetails = false
        }
    }
    val centeredLiveVehicle = remember(selectedVehicle, vehicles) {
        selectedVehicle?.takeIf { it.hasValidCoordinate } ?: vehicles.firstOrNull { it.hasValidCoordinate }
    }

    val latestGeofenceDraft by rememberUpdatedState(geofenceDraft)
    val latestPlaybackState by rememberUpdatedState(playbackState)
    val latestFollowSelected by rememberUpdatedState(followSelected)
    val latestCenteredVehicle by rememberUpdatedState(centeredLiveVehicle)

    val refTileOverlays = remember { mutableListOf<TilesOverlay>() }
    val dynamicOverlays = remember { mutableListOf<org.osmdroid.views.overlay.Overlay>() }
    var hasInitialCentered by remember { mutableStateOf(false) }

    val mapView = remember {
        MapView(context).apply {
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            val initialVehicle = vehicles.firstOrNull { it.hasValidCoordinate }
            val startPoint = initialVehicle?.let { GeoPoint(it.device.latitude, it.device.longitude) }
                ?: DEFAULT_MAP_CENTER
            if (initialVehicle != null) {
                hasInitialCentered = true
            }
            controller.setZoom(getZoomForScreenWidthMeters(null, startPoint.latitude))
            controller.setCenter(startPoint)

            overlays.add(
                MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                        if (latestGeofenceDraft.isPlacingOnMap) {
                            onUpdateGeofenceDraftCenter(MapLatLng(p.latitude, p.longitude))
                        } else if (!latestPlaybackState.isActive) {
                            showVehicleDetails = false
                            onSelectDevice(null)
                        }
                        return true
                    }

                    override fun longPressHelper(p: GeoPoint): Boolean = false
                })
            )

            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean = false
                override fun onZoom(event: ZoomEvent?): Boolean = false
            })
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    // Apply tile source on mapType change
    LaunchedEffect(config.mapType) {
        applyMapType(mapView, config.mapType, refTileOverlays)
    }

    // Initial auto-center on first valid vehicle
    LaunchedEffect(vehicles) {
        if (!hasInitialCentered) {
            val firstValid = vehicles.firstOrNull { it.hasValidCoordinate }
            if (firstValid != null) {
                hasInitialCentered = true
                val zoom = getZoomForScreenWidthMeters(mapView, firstValid.device.latitude)
                mapView.controller.animateTo(
                    GeoPoint(firstValid.device.latitude, firstValid.device.longitude),
                    zoom,
                    650L
                )
            }
        }
    }

    // Explicit camera focus events
    LaunchedEffect(cameraFocusEvent) {
        val focus = cameraFocusEvent ?: return@LaunchedEffect
        val zoom = getZoomForScreenWidthMeters(mapView, focus.latitude)
        mapView.controller.animateTo(GeoPoint(focus.latitude, focus.longitude), zoom, 600L)
        onConsumeCameraFocus()
    }

    // Keep followed vehicle centered
    LaunchedEffect(
        followSelected,
        centeredLiveVehicle?.device?.latitude,
        centeredLiveVehicle?.device?.longitude,
        playbackState.isActive,
        geofenceDraft.isPlacingOnMap,
        cameraFocusEvent
    ) {
        val target = centeredLiveVehicle
        if (!followSelected || target == null || !target.hasValidCoordinate ||
            playbackState.isActive || geofenceDraft.isPlacingOnMap || cameraFocusEvent != null
        ) {
            return@LaunchedEffect
        }
        val curr = mapView.mapCenter
        val dist = TrackingMath.haversineDistanceMeters(
            curr.latitude,
            curr.longitude,
            target.device.latitude,
            target.device.longitude
        )
        if (dist >= 1.0) {
            mapView.controller.animateTo(GeoPoint(target.device.latitude, target.device.longitude))
        }
    }

    // Follow active point during playback
    LaunchedEffect(
        playbackState.isActive,
        playbackState.currentIndex,
        playbackState.points,
        cameraFocusEvent
    ) {
        if (!playbackState.isActive || cameraFocusEvent != null) return@LaunchedEffect
        val pt = playbackState.points.getOrNull(playbackState.currentIndex) ?: return@LaunchedEffect
        if (pt.latitude != 0.0 || pt.longitude != 0.0) {
            mapView.controller.animateTo(GeoPoint(pt.latitude, pt.longitude))
        }
    }

    // Render overlays: geofences, draft geofence, playback or live vehicles
    LaunchedEffect(vehicles, geofences, selectedDeviceId, playbackState, geofenceDraft) {
        dynamicOverlays.forEach { mapView.overlays.remove(it) }
        dynamicOverlays.clear()

        // Enabled geofences
        for (zone in geofences.filter { it.isEnabled }) {
            val pts = if (!zone.polygonPointsJson.isNullOrBlank()) {
                TrackingMath.deserializePolygonPoints(zone.polygonPointsJson)
                    .map { GeoPoint(it.lat, it.lng) }
            } else {
                Polygon.pointsAsCircle(GeoPoint(zone.centerLat, zone.centerLng), zone.radiusMeters)
            }
            if (pts.size >= 3) {
                val poly = Polygon(mapView).apply {
                    points = pts
                    title = zone.name
                    fillPaint.color = android.graphics.Color.argb(48, 6, 182, 212)
                    outlinePaint.color = android.graphics.Color.parseColor("#22D3EE")
                    outlinePaint.strokeWidth = 4f
                }
                dynamicOverlays.add(poly)
                mapView.overlays.add(poly)
            }
        }

        // Draft geofence preview
        if (geofenceDraft.isPlacingOnMap && geofenceDraft.center != null) {
            val cPt = GeoPoint(geofenceDraft.center.latitude, geofenceDraft.center.longitude)
            val draftCircle = Polygon(mapView).apply {
                points = Polygon.pointsAsCircle(cPt, geofenceDraft.radiusMeters)
                fillPaint.color = android.graphics.Color.argb(72, 34, 211, 238)
                outlinePaint.color = android.graphics.Color.parseColor("#06B6D4")
                outlinePaint.strokeWidth = 6f
            }
            dynamicOverlays.add(draftCircle)
            mapView.overlays.add(draftCircle)

            val pinMarker = Marker(mapView).apply {
                position = cPt
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = VehicleMarkerBitmaps.buildPinDrawable(context, "#06B6D4")
                title = "Geofence Center (${geofenceDraft.radiusMeters.roundToInt()} m)"
            }
            dynamicOverlays.add(pinMarker)
            mapView.overlays.add(pinMarker)
        }

        if (playbackState.isActive) {
            val pts = playbackState.points
            if (pts.size >= 2) {
                val fullCoords = pts.map { GeoPoint(it.latitude, it.longitude) }
                val baseLine = Polyline(mapView).apply {
                    setPoints(fullCoords)
                    outlinePaint.color = android.graphics.Color.argb(204, 6, 182, 212)
                    outlinePaint.strokeWidth = 10f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                }
                dynamicOverlays.add(baseLine)
                mapView.overlays.add(baseLine)

                val traversed = fullCoords.take((playbackState.currentIndex + 1).coerceAtLeast(1))
                if (traversed.size >= 2) {
                    val traversedLine = Polyline(mapView).apply {
                        setPoints(traversed)
                        outlinePaint.color = android.graphics.Color.parseColor("#22C55E")
                        outlinePaint.strokeWidth = 12f
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                    }
                    dynamicOverlays.add(traversedLine)
                    mapView.overlays.add(traversedLine)
                }

                val startMarker = Marker(mapView).apply {
                    position = fullCoords.first()
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = VehicleMarkerBitmaps.buildPinDrawable(context, "#22C55E")
                    title = "Route Start"
                }
                val endMarker = Marker(mapView).apply {
                    position = fullCoords.last()
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = VehicleMarkerBitmaps.buildPinDrawable(context, "#EF4444")
                    title = "Route End"
                }
                dynamicOverlays.add(startMarker)
                dynamicOverlays.add(endMarker)
                mapView.overlays.add(startMarker)
                mapView.overlays.add(endMarker)
            }

            val currentPt = pts.getOrNull(playbackState.currentIndex)
            if (currentPt != null) {
                val targetDevice = vehicles.firstOrNull { it.device.id == playbackState.deviceId }?.device
                val ptState = if (TrackingMath.isMoving(currentPt.speedKnots, currentPt.motion)) {
                    MovementState.MOVING
                } else {
                    MovementState.PARKED_UNDER_15M
                }
                val pbMarker = Marker(mapView).apply {
                    position = GeoPoint(currentPt.latitude, currentPt.longitude)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = VehicleMarkerBitmaps.buildVehicleMarkerDrawable(
                        context = context,
                        symbol = targetDevice?.vehicleSymbol ?: VehicleSymbol.CAR,
                        movementState = ptState,
                        isSelected = true,
                        engineCut = targetDevice?.engineCut == true,
                        course = currentPt.course.toFloat()
                    )
                    title = targetDevice?.name ?: "Playback"
                }
                dynamicOverlays.add(pbMarker)
                mapView.overlays.add(pbMarker)
            }
        } else {
            val placedList = placeVehiclesWithCoLocationSpread(vehicles, selectedDeviceId)
            for (placed in placedList) {
                val v = placed.vehicle
                val statusInt = when (v.movementState) {
                    MovementState.MOVING -> android.graphics.Color.parseColor("#22C55E")
                    MovementState.PARKED_UNDER_15M -> android.graphics.Color.parseColor("#FACC15")
                    MovementState.PARKED_OVER_15M -> android.graphics.Color.parseColor("#EF4444")
                }

                if (v.movementState == MovementState.MOVING && v.tailPoints.size >= 2) {
                    val tailCoords = v.tailPoints.map { GeoPoint(it.latitude, it.longitude) }.toMutableList()
                    if (placed.isOffsetFromCluster && tailCoords.isNotEmpty()) {
                        tailCoords[tailCoords.lastIndex] = placed.displayPoint
                    }
                    val tailLine = Polyline(mapView).apply {
                        setPoints(tailCoords)
                        outlinePaint.color = statusInt
                        outlinePaint.alpha = 230
                        outlinePaint.strokeWidth = 10f
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                    }
                    dynamicOverlays.add(tailLine)
                    mapView.overlays.add(tailLine)
                }

                if (placed.isOffsetFromCluster) {
                    val tether = Polyline(mapView).apply {
                        setPoints(listOf(placed.truePoint, placed.displayPoint))
                        outlinePaint.color = android.graphics.Color.argb(166, 148, 163, 184)
                        outlinePaint.strokeWidth = 4f
                    }
                    dynamicOverlays.add(tether)
                    mapView.overlays.add(tether)
                }

                val isSel = v.device.id == selectedDeviceId
                val marker = Marker(mapView).apply {
                    position = placed.displayPoint
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = VehicleMarkerBitmaps.buildVehicleMarkerDrawable(
                        context = context,
                        symbol = v.device.vehicleSymbol,
                        movementState = v.movementState,
                        isSelected = isSel,
                        engineCut = v.device.engineCut,
                        course = v.device.course.toFloat()
                    )
                    title = "${v.device.name} \u00b7 ${v.formattedSpeed}"
                    setOnMarkerClickListener { _, _ ->
                        followSelected = true
                        showVehicleDetails = true
                        onSelectDevice(v.device.id)
                        true
                    }
                }
                dynamicOverlays.add(marker)
                mapView.overlays.add(marker)
            }
        }

        mapView.invalidate()
    }

    val (connLabel, connColor, connIsLive) = when (connectionStatus) {
        is ConnectionStatus.Connected -> Triple(
            if (connectionStatus.liveSocket) "LIVE \u00b7 ${vehicles.size}" else "SYNC \u00b7 ${vehicles.size}",
            ViewTrackColors.MovingGreen,
            true
        )
        is ConnectionStatus.Connecting -> Triple("SIGNING IN...", ViewTrackColors.ParkedAmber, false)
        is ConnectionStatus.Error -> Triple("RETRY SIGN IN", ViewTrackColors.ParkedRed, false)
        is ConnectionStatus.Disconnected -> Triple("SIGN IN", ViewTrackColors.GeofenceCyan, false)
    }

    val fitAll: () -> Unit = {
        followSelected = false
        val pts = vehicles.filter { it.hasValidCoordinate }
            .map { GeoPoint(it.device.latitude, it.device.longitude) }
        if (pts.size >= 2) {
            val bbox = BoundingBox.fromGeoPoints(pts)
            mapView.zoomToBoundingBox(bbox, true, 120)
        } else if (pts.size == 1) {
            val zoom = getZoomForScreenWidthMeters(mapView, pts.first().latitude)
            mapView.controller.animateTo(pts.first(), zoom, 600L)
        }
    }

    val recenter: () -> Unit = {
        val target = latestCenteredVehicle
        if (target != null) {
            followSelected = true
            val zoom = getZoomForScreenWidthMeters(mapView, target.device.latitude)
            mapView.controller.animateTo(
                GeoPoint(target.device.latitude, target.device.longitude),
                zoom,
                600L
            )
        }
    }

    val triggerEngineWithSecurity: (DeviceEntity, Boolean) -> Unit = { device, cut ->
        if (!config.engineLockEnabled) {
            onSendEngineCommand(device, cut)
        } else if (config.enginePinHash.isNotEmpty()) {
            pinError = null
            pendingPinChallenge = PendingMapEngineCommand(device, cut)
        } else {
            onFeedback("Set up a 4\u20136 digit Engine Control PIN in Settings to unlock engine lock.")
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize()
        )

        // Top Floating Controls — single line, < 20mm from top of screen
        if (!playbackState.isActive) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, connColor.copy(alpha = 0.65f)),
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenConnectDialog)
                        .testTag("map_connection_badge")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (connIsLive || connectionStatus is ConnectionStatus.Connecting) {
                                Icons.Filled.Wifi
                            } else {
                                Icons.Filled.CloudOff
                            },
                            contentDescription = null,
                            tint = connColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = connLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                lineHeight = 12.sp
                            ),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Device Selector Dropdown
                if (vehicles.isNotEmpty() && !geofenceDraft.isPlacingOnMap) {
                    Box(modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selectedVehicle != null) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selectedVehicle != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            tonalElevation = 4.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showDeviceMenu = true }
                                .testTag("map_device_selector")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 6.dp)
                            ) {
                                VehicleSymbolIcon(
                                    symbol = selectedVehicle?.device?.vehicleSymbol ?: VehicleSymbol.CAR,
                                    tint = selectedVehicle?.let { getStatusColor(it.movementState) }
                                        ?: MaterialTheme.colorScheme.primary,
                                    size = 14.dp
                                )
                                Text(
                                    text = selectedVehicle?.device?.name ?: "All (${vehicles.size})",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 11.sp,
                                        lineHeight = 13.sp
                                    ),
                                    color = if (selectedVehicle != null) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selectedVehicle != null) {
                                    Text(
                                        text = selectedVehicle.formattedSpeed,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        }

                        DropdownMenu(
                            expanded = showDeviceMenu,
                            onDismissRequest = { showDeviceMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Devices (${vehicles.size})", fontWeight = FontWeight.SemiBold) },
                                trailingIcon = {
                                    if (selectedDeviceId == null) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                },
                                onClick = {
                                    showDeviceMenu = false
                                    onSelectDevice(null)
                                    followSelected = true
                                }
                            )
                            vehicles.forEach { v ->
                                DropdownMenuItem(
                                    leadingIcon = {
                                        VehicleSymbolIcon(
                                            symbol = v.device.vehicleSymbol,
                                            tint = getStatusColor(v.movementState),
                                            size = 18.dp
                                        )
                                    },
                                    text = {
                                        Column {
                                            Text(v.device.name, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                text = "${v.formattedSpeed} \u00b7 ${v.parkedDurationText ?: v.movementState.label}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    trailingIcon = {
                                        if (v.device.id == selectedDeviceId) {
                                            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    },
                                    onClick = {
                                        showDeviceMenu = false
                                        followSelected = true
                                        onSelectDevice(v.device.id)
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                if (!geofenceDraft.isPlacingOnMap) {
                    MapIconSurfaceButton(
                        onClick = {
                            val center = mapView.mapCenter
                            val target = selectedVehicle?.takeIf { it.hasValidCoordinate }?.let {
                                MapLatLng(it.device.latitude, it.device.longitude)
                            } ?: MapLatLng(center.latitude, center.longitude)
                            onStartGeofencePlacement(target)
                        },
                        tint = MaterialTheme.colorScheme.primary,
                        contentDescription = "Create Geofence",
                        testTag = "map_create_geofence_button"
                    ) {
                        Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    }

                    Box {
                        MapIconSurfaceButton(
                            onClick = { showLayersMenu = true },
                            tint = MaterialTheme.colorScheme.primary,
                            contentDescription = "Select Map Type",
                            testTag = "map_layers_button"
                        ) {
                            Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        MapLayersDropdown(
                            expanded = showLayersMenu,
                            currentMapType = config.mapType,
                            onSelect = {
                                showLayersMenu = false
                                onSetMapType(it)
                            },
                            onDismiss = { showLayersMenu = false }
                        )
                    }

                    MapIconSurfaceButton(
                        onClick = onSyncNow,
                        tint = MaterialTheme.colorScheme.onSurface,
                        contentDescription = "Sync Now",
                        testTag = "map_sync_button"
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }

                    if (vehicles.count { it.hasValidCoordinate } > 1) {
                        MapIconSurfaceButton(
                            onClick = fitAll,
                            tint = MaterialTheme.colorScheme.onSurface,
                            contentDescription = "Fit All Vehicles",
                            testTag = "map_fit_all_button"
                        ) {
                            Icon(Icons.Filled.ZoomOutMap, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                val activeFollow = followSelected && selectedVehicle != null
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (activeFollow) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (activeFollow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = recenter)
                        .testTag("map_recenter_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.MyLocation,
                            contentDescription = if (followSelected) "Following Vehicle" else "Center & Follow Vehicle",
                            tint = if (activeFollow) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                MapIconSurfaceButton(
                    onClick = { showLayersMenu = true },
                    tint = MaterialTheme.colorScheme.primary,
                    contentDescription = "Select Map Type",
                    testTag = "map_playback_layers_button"
                ) {
                    Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                MapLayersDropdown(
                    expanded = showLayersMenu,
                    currentMapType = config.mapType,
                    onSelect = {
                        showLayersMenu = false
                        onSetMapType(it)
                    },
                    onDismiss = { showLayersMenu = false }
                )
            }
        }

        // Bottom Overlay Region
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            when {
                geofenceDraft.isPlacingOnMap -> {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        tonalElevation = 8.dp,
                        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text("Place Geofence Zone", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = geofenceDraft.center?.let {
                                    String.format(
                                        Locale.US,
                                        "Center: %.5f, %.5f \u00b7 Radius: %d m (tap map to move)",
                                        it.latitude,
                                        it.longitude,
                                        geofenceDraft.radiusMeters.roundToInt()
                                    )
                                } ?: "Tap anywhere on the map to position the zone center.",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = geofenceDraft.radiusMeters.toFloat(),
                                onValueChange = { onUpdateGeofenceDraftRadius(it.toDouble()) },
                                valueRange = 50f..3000f,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = onCancelGeofencePlacement,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("geofence_draft_cancel")
                                ) {
                                    Text("Cancel")
                                }
                                Button(
                                    onClick = { showSaveGeofenceModal = true },
                                    enabled = geofenceDraft.center != null,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("geofence_draft_save")
                                ) {
                                    Text("Name & Save Zone")
                                }
                            }
                        }
                    }
                }

                playbackState.isActive -> {
                    HistoricalPlaybackCard(
                        vehicles = vehicles,
                        playbackState = playbackState,
                        useMetricUnits = config.useMetricUnits,
                        onSelectVehicleAndLoad = { devId, preset ->
                            val now = System.currentTimeMillis()
                            onLoadPlaybackRoute(devId, now - preset.durationMs, now, preset)
                        },
                        onTogglePlayPause = onTogglePlaybackPlayPause,
                        onSeek = onSeekPlayback,
                        onCycleSpeed = onCyclePlaybackSpeed,
                        onExit = onExitPlaybackMode
                    )
                }

                vehicles.isEmpty() && connectionStatus is ConnectionStatus.Connecting -> {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        tonalElevation = 8.dp,
                        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(20.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(32.dp),
                                strokeWidth = 3.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Loading vehicles...",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Syncing live vehicle locations from your fleet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                vehicles.isEmpty() -> {
                    val isConn = connectionStatus is ConnectionStatus.Connected
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        tonalElevation = 8.dp,
                        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DirectionsCar,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = if (isConn) "No vehicles yet" else "Sign in to ViewTrack",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (isConn) {
                                    "Add a tracker device to see live positions, movement tails, and alerts on the map."
                                } else {
                                    "Sign in to stream real-time GPS vehicle positions, geofence alerts, and engine commands."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    if (isConn) showAddDeviceDialog = true else onOpenConnectDialog()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("map_empty_primary_button")
                            ) {
                                if (isConn) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add device")
                                } else {
                                    Text("Sign In")
                                }
                            }
                        }
                    }
                }

                selectedVehicle != null && showVehicleDetails -> {
                    SelectedVehicleCard(
                        vehicle = selectedVehicle,
                        isCommandBusy = commandBusyDeviceId == selectedVehicle.device.id,
                        isFollowing = followSelected,
                        onToggleFollow = { followSelected = !followSelected },
                        onEditDriver = { editingDriverVehicle = selectedVehicle },
                        onClose = {
                            showVehicleDetails = false
                            onSelectDevice(null)
                        },
                        onEngineCutClick = {
                            pendingEngineDialog = PendingMapEngineCommand(selectedVehicle.device, true)
                        },
                        onEngineStartClick = {
                            pendingEngineDialog = PendingMapEngineCommand(selectedVehicle.device, false)
                        },
                        onPlaybackClick = {
                            showVehicleDetails = false
                            onOpenPlayback(selectedVehicle.device.id)
                        },
                        onAddGeofenceHere = {
                            showVehicleDetails = false
                            onStartGeofencePlacement(
                                MapLatLng(selectedVehicle.device.latitude, selectedVehicle.device.longitude)
                            )
                        },
                        onFeedback = onFeedback
                    )
                }
            }
        }
    }

    editingDriverVehicle?.let { target ->
        AssignDriverDialog(
            vehicleName = target.device.name,
            currentName = target.driverName,
            currentPhone = target.driverPhone,
            onSave = { name, phone ->
                val id = target.device.id
                editingDriverVehicle = null
                onSaveDriverAssignment(id, name, phone)
            },
            onRemove = {
                val id = target.device.id
                editingDriverVehicle = null
                onRemoveDriverAssignment(id)
            },
            onDismiss = { editingDriverVehicle = null }
        )
    }

    pendingEngineDialog?.let { pending ->
        EngineCommandConfirmDialog(
            deviceName = pending.device.name,
            isCutCommand = pending.cut,
            requireLockNotice = config.engineLockEnabled,
            onConfirm = {
                pendingEngineDialog = null
                triggerEngineWithSecurity(pending.device, pending.cut)
            },
            onDismiss = { pendingEngineDialog = null }
        )
    }

    pendingPinChallenge?.let { challenge ->
        EnginePinVerifyDialog(
            title = if (challenge.cut) "PIN to Cut Engine" else "PIN to Start Engine",
            subtitle = "Enter your ViewTrack security PIN for ${challenge.device.name}.",
            errorMessage = pinError,
            onSubmitPin = { entered ->
                if (verifyEnginePin(entered)) {
                    pendingPinChallenge = null
                    pinError = null
                    onSendEngineCommand(challenge.device, challenge.cut)
                } else {
                    pinError = "Incorrect PIN. Try again."
                }
            },
            onDismiss = {
                pendingPinChallenge = null
                pinError = null
            }
        )
    }

    if (showAddDeviceDialog) {
        AddDeviceDialog(
            onAdd = { name, uniqueId, symbol ->
                showAddDeviceDialog = false
                onAddDevice(name, uniqueId, symbol)
            },
            onDismiss = { showAddDeviceDialog = false }
        )
    }

    if (showSaveGeofenceModal && geofenceDraft.center != null) {
        val draftCenter = geofenceDraft.center
        SaveGeofenceModal(
            center = draftCenter,
            radiusMeters = geofenceDraft.radiusMeters,
            vehicles = vehicles,
            onSave = { name, description, onEnter, onExit, devId, sync ->
                showSaveGeofenceModal = false
                onSaveGeofence(
                    name,
                    description,
                    draftCenter.latitude,
                    draftCenter.longitude,
                    geofenceDraft.radiusMeters,
                    onEnter,
                    onExit,
                    devId,
                    sync
                )
            },
            onDismiss = { showSaveGeofenceModal = false }
        )
    }
}

@Composable
private fun MapIconSurfaceButton(
    onClick: () -> Unit,
    tint: Color,
    contentDescription: String,
    testTag: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 4.dp,
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClickLabel = contentDescription, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides tint
            ) {
                content()
            }
        }
    }
}

@Composable
private fun MapLayersDropdown(
    expanded: Boolean,
    currentMapType: TraccarMapType,
    onSelect: (TraccarMapType) -> Unit,
    onDismiss: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        TraccarMapType.entries.forEach { type ->
            val selected = type == currentMapType
            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = type.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                        Text(
                            text = type.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                trailingIcon = {
                    if (selected) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                },
                onClick = { onSelect(type) }
            )
        }
    }
}
