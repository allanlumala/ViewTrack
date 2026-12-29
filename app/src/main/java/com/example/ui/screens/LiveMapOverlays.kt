package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.local.TrackedVehicleUi
import com.example.domain.TrackingMath
import com.example.model.MapLatLng
import com.example.model.RouteTimePreset
import com.example.ui.PlaybackUiState
import com.example.ui.components.MovementStatusText
import com.example.ui.components.VehicleSymbolIcon
import com.example.ui.components.getStatusColor
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ViewTrackColors
import com.example.ui.theme.rememberCmToDp
import com.example.util.AndroidIntents
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun SelectedVehicleCard(
    vehicle: TrackedVehicleUi,
    isCommandBusy: Boolean,
    isFollowing: Boolean,
    onToggleFollow: () -> Unit,
    onEditDriver: () -> Unit,
    onClose: () -> Unit,
    onEngineCutClick: () -> Unit,
    onEngineStartClick: () -> Unit,
    onPlaybackClick: () -> Unit,
    onAddGeofenceHere: () -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dev = vehicle.device
    val statusColor = getStatusColor(vehicle.movementState)
    val hasDriver = vehicle.driverName.trim().isNotEmpty() || vehicle.driverPhone.trim().isNotEmpty()
    val maxThreeCmDp = rememberCmToDp(3.0f).coerceIn(136.dp, 189.dp)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 8.dp,
        modifier = modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .heightIn(max = maxThreeCmDp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(statusColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        VehicleSymbolIcon(symbol = dev.vehicleSymbol, tint = statusColor, size = 15.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dev.name,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 13.sp,
                                lineHeight = 15.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = String.format(Locale.US, "%.5f, %.5f", dev.latitude, dev.longitude),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontSize = 9.5.sp,
                                lineHeight = 11.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (vehicle.hasValidCoordinate) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClickLabel = "Share live location") {
                                    AndroidIntents.shareVehicleLocation(
                                        context = context,
                                        vehicleName = dev.name,
                                        latitude = dev.latitude,
                                        longitude = dev.longitude,
                                        formattedSpeed = vehicle.formattedSpeed,
                                        statusLabel = vehicle.parkedDurationText ?: vehicle.movementState.label,
                                        lastUpdateMs = dev.lastUpdateMs
                                    )
                                }
                                .testTag("selected_vehicle_share")
                        ) {
                            Icon(
                                Icons.Filled.Share,
                                contentDescription = "Share live location",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClickLabel = "Close vehicle panel", onClick = onClose)
                            .testTag("selected_vehicle_close")
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close vehicle panel",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Status + Follow + Speed
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
            ) {
                MovementStatusText(
                    movementState = vehicle.movementState,
                    parkedText = vehicle.parkedDurationText,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isFollowing) MaterialTheme.colorScheme.primary else Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (isFollowing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .height(24.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleFollow)
                            .testTag("selected_vehicle_follow_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Text(
                                text = if (isFollowing) "Following" else "Follow",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (isFollowing) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    Text(
                        text = vehicle.formattedSpeed,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Driver bar
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .clickable(onClick = onEditDriver)
                            .testTag("selected_vehicle_driver_row")
                    ) {
                        Icon(
                            imageVector = if (hasDriver) Icons.Filled.Person else Icons.Filled.PersonAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (hasDriver) {
                                listOf(vehicle.driverName, vehicle.driverPhone)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" \u00b7 ")
                            } else {
                                "Tap to assign driver contact"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontSize = 10.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (vehicle.driverPhone.trim().isNotEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClickLabel = "Call driver") {
                                    if (!AndroidIntents.callPhone(context, vehicle.driverPhone)) {
                                        onFeedback("Could not open dialer")
                                    }
                                }
                                .testTag("selected_vehicle_call_driver")
                        ) {
                            Icon(
                                Icons.Filled.Phone,
                                contentDescription = "Call driver",
                                tint = ViewTrackColors.EngineStartEmerald,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            // Engine Controls
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onEngineCutClick,
                    enabled = !isCommandBusy,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ViewTrackColors.EngineCutRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .testTag("selected_vehicle_cut_engine")
                ) {
                    Icon(Icons.Filled.StopCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Cut Engine", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), maxLines = 1)
                }
                Button(
                    onClick = onEngineStartClick,
                    enabled = !isCommandBusy,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ViewTrackColors.EngineStartEmerald,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .testTag("selected_vehicle_start_engine")
                ) {
                    Icon(Icons.Filled.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Start Engine", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), maxLines = 1)
                }
            }

            // Secondary Actions
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onPlaybackClick,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .testTag("selected_vehicle_playback")
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Playback", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onAddGeofenceHere,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .testTag("selected_vehicle_zone")
                ) {
                    Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Zone", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), maxLines = 1)
                }
                Button(
                    onClick = { AndroidIntents.openGoogleMapsDirections(context, dev.latitude, dev.longitude) },
                    enabled = vehicle.hasValidCoordinate,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .testTag("selected_vehicle_find")
                ) {
                    Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Find", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun HistoricalPlaybackCard(
    vehicles: List<TrackedVehicleUi>,
    playbackState: PlaybackUiState,
    useMetricUnits: Boolean,
    onSelectVehicleAndLoad: (Int, RouteTimePreset) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Int) -> Unit,
    onCycleSpeed: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    var vehicleMenuOpen by remember { mutableStateOf(false) }
    var presetMenuOpen by remember { mutableStateOf(false) }

    val activeDeviceId = playbackState.deviceId ?: vehicles.firstOrNull()?.device?.id
    val activeDeviceName = vehicles.firstOrNull { it.device.id == activeDeviceId }?.device?.name ?: "Select Vehicle"
    val currentPt = playbackState.points.getOrNull(playbackState.currentIndex)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
        tonalElevation = 8.dp,
        modifier = modifier.widthIn(max = 560.dp).fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )

                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = vehicles.isNotEmpty()) { vehicleMenuOpen = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = activeDeviceName,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                        DropdownMenu(
                            expanded = vehicleMenuOpen,
                            onDismissRequest = { vehicleMenuOpen = false }
                        ) {
                            vehicles.forEach { v ->
                                DropdownMenuItem(
                                    text = { Text(v.device.name) },
                                    trailingIcon = {
                                        if (v.device.id == activeDeviceId) {
                                            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    },
                                    onClick = {
                                        vehicleMenuOpen = false
                                        onSelectVehicleAndLoad(v.device.id, playbackState.preset)
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = activeDeviceId != null) { presetMenuOpen = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = playbackState.preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Icon(
                                    Icons.Filled.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = presetMenuOpen,
                            onDismissRequest = { presetMenuOpen = false }
                        ) {
                            RouteTimePreset.entries.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(preset.label) },
                                    onClick = {
                                        presetMenuOpen = false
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
                    modifier = Modifier.testTag("playback_exit_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Exit Playback")
                }
            }

            when {
                playbackState.isLoading -> {
                    Text(
                        text = "Loading route...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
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
                        onValueChange = { onSeek(it.roundToInt()) },
                        valueRange = 0f..maxIdx.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onTogglePlayPause,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier.height(48.dp).testTag("playback_play_pause_button")
                        ) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (playbackState.isPlaying) "Pause" else "Play")
                        }

                        if (currentPt != null) {
                            val spd = floor(
                                if (useMetricUnits) TrackingMath.knotsToKmh(currentPt.speedKnots)
                                else TrackingMath.knotsToMph(currentPt.speedKnots)
                            ).toInt()
                            val unit = if (useMetricUnits) "km/h" else "mph"
                            Text(
                                text = "${TrackingMath.formatShortClock(currentPt.fixTimeMs)} \u00b7 $spd $unit \u00b7 ${playbackState.currentIndex + 1}/${playbackState.points.size}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                            )
                        }

                        OutlinedButton(
                            onClick = onCycleSpeed,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier.height(48.dp).testTag("playback_speed_button")
                        ) {
                            Text("${playbackState.speedMultiplier}x", fontFamily = MonoFontFamily)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SaveGeofenceModal(
    center: MapLatLng,
    radiusMeters: Double,
    vehicles: List<TrackedVehicleUi>,
    onSave: (
        name: String,
        description: String,
        alertOnEnter: Boolean,
        alertOnExit: Boolean,
        assignedDeviceId: Int?,
        syncToServer: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var alertOnEnter by remember { mutableStateOf(true) }
    var alertOnExit by remember { mutableStateOf(true) }
    var assignedDeviceId by remember { mutableStateOf<Int?>(null) }
    var syncToServer by remember { mutableStateOf(true) }
    var vehicleDropdownOpen by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onSave(name.trim(), description.trim(), alertOnEnter, alertOnExit, assignedDeviceId, syncToServer)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text("Save Geofence Zone", style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = String.format(
                        Locale.US,
                        "%.5f, %.5f \u00b7 Radius %d m",
                        center.latitude,
                        center.longitude,
                        radiusMeters.roundToInt()
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Zone Name") },
                    placeholder = { Text("e.g. Main Warehouse") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("save_geofence_name_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("save_geofence_notes_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().height(48.dp).clickable { alertOnEnter = !alertOnEnter }
                ) {
                    Checkbox(checked = alertOnEnter, onCheckedChange = { alertOnEnter = it })
                    Text("Notify on Enter", style = MaterialTheme.typography.bodyMedium)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().height(48.dp).clickable { alertOnExit = !alertOnExit }
                ) {
                    Checkbox(checked = alertOnExit, onCheckedChange = { alertOnExit = it })
                    Text("Notify on Exit", style = MaterialTheme.typography.bodyMedium)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().height(48.dp).clickable { syncToServer = !syncToServer }
                ) {
                    Checkbox(checked = syncToServer, onCheckedChange = { syncToServer = it })
                    Text("Also sync to Traccar", style = MaterialTheme.typography.bodyMedium)
                }

                if (vehicles.isNotEmpty()) {
                    val assignedLabel = vehicles.firstOrNull { it.device.id == assignedDeviceId }?.device?.name
                        ?: "All Vehicles"
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { vehicleDropdownOpen = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text("Monitor: $assignedLabel", style = MaterialTheme.typography.bodyMedium)
                                Icon(Icons.Filled.ExpandMore, contentDescription = null)
                            }
                        }
                        DropdownMenu(
                            expanded = vehicleDropdownOpen,
                            onDismissRequest = { vehicleDropdownOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Vehicles") },
                                onClick = {
                                    assignedDeviceId = null
                                    vehicleDropdownOpen = false
                                }
                            )
                            vehicles.forEach { v ->
                                DropdownMenuItem(
                                    text = { Text(v.device.name) },
                                    onClick = {
                                        assignedDeviceId = v.device.id
                                        vehicleDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val needsPermission = (alertOnEnter || alertOnExit) &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    if (needsPermission) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onSave(
                            name.trim(),
                            description.trim(),
                            alertOnEnter,
                            alertOnExit,
                            assignedDeviceId,
                            syncToServer
                        )
                    }
                },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("save_geofence_confirm_button")
            ) {
                Text("Save Zone")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
