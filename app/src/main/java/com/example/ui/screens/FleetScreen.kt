package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.local.DeviceEntity
import com.example.data.repository.ConnectionStatus
import com.example.domain.MovementState
import com.example.domain.TrackingMath
import com.example.domain.VehicleSymbol
import com.example.ui.TrackedVehicleUi
import com.example.ui.components.AddDeviceDialog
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
import com.example.ui.theme.ViewTrackIcons
import java.util.Locale

private enum class FleetStatusFilter(val label: String) {
    ALL("All"),
    MOVING("Moving"),
    PARKED("Parked"),
    ENGINE_CUT("Engine Cut"),
    OFFLINE("Offline")
}

@Composable
fun FleetScreen(
    vehicles: List<TrackedVehicleUi>,
    connectionStatus: ConnectionStatus,
    commandBusyDeviceId: Long?,
    engineLockEnabled: Boolean,
    hasCustomEnginePin: Boolean,
    onVerifyEnginePin: (String, (Boolean) -> Unit) -> Unit,
    onLocateOnMap: (Long) -> Unit,
    onOpenPlayback: (Long) -> Unit,
    onSendEngineCommand: (DeviceEntity, Boolean) -> Unit,
    onSaveDriver: (deviceId: Long, name: String, phone: String) -> Unit,
    onRemoveDriver: (deviceId: Long) -> Unit,
    onAddDevice: (String, String, VehicleSymbol) -> Unit,
    onOpenConnectDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAddDeviceDialog by remember { mutableStateOf(false) }
    var pendingEngineDialog by remember { mutableStateOf<Pair<DeviceEntity, Boolean>?>(null) }
    var pendingPinChallenge by remember { mutableStateOf<Pair<DeviceEntity, Boolean>?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var editingDriverVehicle by remember { mutableStateOf<TrackedVehicleUi?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(FleetStatusFilter.ALL) }

    val movingCount = vehicles.count { it.movementState == MovementState.MOVING }
    val parkedShortCount = vehicles.count { it.movementState == MovementState.PARKED_UNDER_15M }
    val parkedLongCount = vehicles.count { it.movementState == MovementState.PARKED_OVER_15M }
    val engineCutCount = vehicles.count { it.device.engineCut }
    val offlineCount = vehicles.count { it.device.status.equals("offline", ignoreCase = true) }

    val filteredVehicles = remember(vehicles, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        vehicles.filter { v ->
            val matchesFilter = when (activeFilter) {
                FleetStatusFilter.ALL -> true
                FleetStatusFilter.MOVING -> v.movementState == MovementState.MOVING
                FleetStatusFilter.PARKED -> v.movementState != MovementState.MOVING
                FleetStatusFilter.ENGINE_CUT -> v.device.engineCut
                FleetStatusFilter.OFFLINE -> v.device.status.equals("offline", ignoreCase = true)
            }
            val matchesQuery = q.isEmpty() ||
                v.device.name.lowercase(Locale.ROOT).contains(q) ||
                v.device.uniqueId.lowercase(Locale.ROOT).contains(q) ||
                v.driverName.lowercase(Locale.ROOT).contains(q) ||
                v.driverPhone.lowercase(Locale.ROOT).contains(q)
            matchesFilter && matchesQuery
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxVehicleCardHeight = (maxHeight * 0.20f).coerceAtLeast(108.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FleetStatTile("Moving", movingCount, StatusMovingGreen, Modifier.weight(1f))
                FleetStatTile("≤ 15m", parkedShortCount, StatusParkedShortYellow, Modifier.weight(1f))
                FleetStatTile("> 15m", parkedLongCount, StatusParkedLongRed, Modifier.weight(1f))
            }

            if (vehicles.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search vehicle, ID, or driver") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("fleet_search_clear")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fleet_search_input")
                )

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FleetStatusFilter.entries.forEach { filter ->
                        val count = when (filter) {
                            FleetStatusFilter.ALL -> vehicles.size
                            FleetStatusFilter.MOVING -> movingCount
                            FleetStatusFilter.PARKED -> parkedShortCount + parkedLongCount
                            FleetStatusFilter.ENGINE_CUT -> engineCutCount
                            FleetStatusFilter.OFFLINE -> offlineCount
                        }
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text("${filter.label} ($count)") },
                            modifier = Modifier.testTag("fleet_filter_${filter.name.lowercase(Locale.ROOT)}")
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (vehicles.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = ViewTrackIcons.DirectionsCar,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (connectionStatus is ConnectionStatus.Connected) {
                                "No Traccar Vehicles Registered"
                            } else {
                                "Connect Your Traccar Account"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = if (connectionStatus is ConnectionStatus.Connected) {
                                "Tap the + button to register a new tracker IMEI on your Traccar account."
                            } else {
                                "Sign in with your Traccar username and password to sync your fleet and store telemetry locally on this device."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (connectionStatus !is ConnectionStatus.Connected) {
                            Button(
                                onClick = onOpenConnectDialog,
                                modifier = Modifier.testTag("fleet_connect_button")
                            ) {
                                Text("Sign In")
                            }
                        } else {
                            Button(
                                onClick = { showAddDeviceDialog = true },
                                modifier = Modifier.testTag("fleet_empty_add_button")
                            ) {
                                Text("Add Vehicle")
                            }
                        }
                    }
                }
            } else if (filteredVehicles.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("No matching vehicles", style = MaterialTheme.typography.titleMedium)
                        TextButton(
                            onClick = {
                                searchQuery = ""
                                activeFilter = FleetStatusFilter.ALL
                            }
                        ) {
                            Text("Reset Search & Filters")
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredVehicles, key = { it.device.id }) { vehicle ->
                        FleetVehicleCard(
                            vehicle = vehicle,
                            isCommandBusy = commandBusyDeviceId == vehicle.device.id,
                            maxCardHeight = maxVehicleCardHeight,
                            onLocate = { onLocateOnMap(vehicle.device.id) },
                            onPlayback = { onOpenPlayback(vehicle.device.id) },
                            onEditDriver = { editingDriverVehicle = vehicle },
                            onCutEngine = { pendingEngineDialog = vehicle.device to true },
                            onStartEngine = { pendingEngineDialog = vehicle.device to false }
                        )
                    }
                }
            }
        }

        if (connectionStatus is ConnectionStatus.Connected) {
            FloatingActionButton(
                onClick = { showAddDeviceDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("fleet_add_device_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Register Device")
            }
        }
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
}

@Composable
private fun FleetStatTile(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FleetVehicleCard(
    vehicle: TrackedVehicleUi,
    isCommandBusy: Boolean,
    maxCardHeight: androidx.compose.ui.unit.Dp,
    onLocate: () -> Unit,
    onPlayback: () -> Unit,
    onEditDriver: () -> Unit,
    onCutEngine: () -> Unit,
    onStartEngine: () -> Unit
) {
    val dev = vehicle.device
    val statusColor = vehicle.movementState.toStatusColor()
    val cardContext = LocalContext.current
    val hasDriver = vehicle.driverName.isNotBlank() || vehicle.driverPhone.isNotBlank()
    var menuExpanded by remember { mutableStateOf(false) }

    val statusLabel = vehicle.parkedDurationText ?: vehicle.movementState.label
    val metaLine = buildString {
        append(statusLabel)
        if (vehicle.driverName.isNotBlank()) {
            append(" • ")
            append(vehicle.driverName)
        } else {
            append(" • ")
            append(dev.uniqueId)
        }
        append(" • ")
        append(TrackingMath.formatLocalTime(dev.lastUpdateMs))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxCardHeight)
            .testTag("fleet_vehicle_card_${dev.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // Row 1: Compact vehicle header, status/driver metadata, speed, and quick call/driver button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(enabled = vehicle.hasValidCoordinate, onClick = onLocate)
                    .padding(start = 4.dp, end = 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = dev.vehicleSymbol.toVectorIcon(),
                        contentDescription = dev.vehicleSymbol.label,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = dev.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                    }
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = vehicle.formattedSpeed,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                if (vehicle.driverPhone.isNotBlank()) {
                    IconButton(
                        onClick = {
                            callDriverPhone(cardContext, vehicle.driverName, vehicle.driverPhone)
                        },
                        modifier = Modifier.testTag("fleet_call_driver_${dev.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Phone,
                            contentDescription = "Call driver",
                            tint = StatusMovingGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onEditDriver,
                        modifier = Modifier.testTag("fleet_edit_driver_${dev.id}")
                    ) {
                        Icon(
                            imageVector = ViewTrackIcons.PersonAdd,
                            contentDescription = "Assign driver",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Row 2: Compact one-tap action bar (48dp touch targets preserved)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onLocate,
                    enabled = vehicle.hasValidCoordinate,
                    modifier = Modifier.testTag("fleet_map_button_${dev.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = "Show on map",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onPlayback,
                    modifier = Modifier.testTag("fleet_route_button_${dev.id}")
                ) {
                    Icon(
                        imageVector = ViewTrackIcons.History,
                        contentDescription = "Route playback",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        openGoogleMapsDirections(
                            context = cardContext,
                            latitude = dev.latitude,
                            longitude = dev.longitude,
                            label = dev.name
                        )
                    },
                    enabled = vehicle.hasValidCoordinate,
                    modifier = Modifier.testTag("fleet_find_button_${dev.id}")
                ) {
                    Icon(
                        imageVector = ViewTrackIcons.Directions,
                        contentDescription = "Find in Google Maps",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        shareVehicleLocation(
                            context = cardContext,
                            vehicleName = dev.name,
                            latitude = dev.latitude,
                            longitude = dev.longitude,
                            formattedSpeed = vehicle.formattedSpeed,
                            statusLabel = statusLabel,
                            lastUpdateMs = dev.lastUpdateMs
                        )
                    },
                    enabled = vehicle.hasValidCoordinate,
                    modifier = Modifier.testTag("fleet_share_button_${dev.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share live location",
                        tint = if (vehicle.hasValidCoordinate) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = if (dev.engineCut) onStartEngine else onCutEngine,
                    enabled = !isCommandBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (dev.engineCut) EngineStartGreen else EngineCutRed,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("fleet_engine_toggle_${dev.id}")
                ) {
                    Icon(
                        imageVector = if (dev.engineCut) {
                            ViewTrackIcons.PowerSettingsNew
                        } else {
                            ViewTrackIcons.StopCircle
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (dev.engineCut) "Start" else "Cut",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("fleet_more_button_${dev.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "More vehicle actions",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (hasDriver) "Edit Driver" else "Assign Driver") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (hasDriver) Icons.Outlined.Edit else ViewTrackIcons.PersonAdd,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onEditDriver()
                            },
                            modifier = Modifier.testTag("fleet_menu_driver_${dev.id}")
                        )
                        DropdownMenuItem(
                            text = { Text("Cut Engine") },
                            leadingIcon = {
                                Icon(
                                    imageVector = ViewTrackIcons.StopCircle,
                                    contentDescription = null,
                                    tint = EngineCutRed
                                )
                            },
                            enabled = !isCommandBusy,
                            onClick = {
                                menuExpanded = false
                                onCutEngine()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Start Engine") },
                            leadingIcon = {
                                Icon(
                                    imageVector = ViewTrackIcons.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = EngineStartGreen
                                )
                            },
                            enabled = !isCommandBusy,
                            onClick = {
                                menuExpanded = false
                                onStartEngine()
                            }
                        )
                    }
                }
            }
        }
    }
}
