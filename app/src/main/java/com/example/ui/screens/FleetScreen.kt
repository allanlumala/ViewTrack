package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DeviceEntity
import com.example.data.local.TrackedVehicleUi
import com.example.domain.TrackingMath
import com.example.model.ConnectionStatus
import com.example.model.MovementState
import com.example.model.TraccarConnectionConfig
import com.example.model.VehicleSymbol
import com.example.ui.components.AddDeviceDialog
import com.example.ui.components.AssignDriverDialog
import com.example.ui.components.EngineCommandConfirmDialog
import com.example.ui.components.EnginePinVerifyDialog
import com.example.ui.components.VehicleSymbolIcon
import com.example.ui.components.getStatusColor
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ViewTrackColors
import com.example.util.AndroidIntents

private enum class FleetStatusFilter(val label: String) {
    ALL("All"),
    MOVING("Moving"),
    PARKED("Parked"),
    ENGINE_CUT("Engine Cut"),
    OFFLINE("Offline")
}

private data class PendingEngineCommand(
    val device: DeviceEntity,
    val cut: Boolean
)

@Composable
fun FleetScreen(
    vehicles: List<TrackedVehicleUi>,
    connectionStatus: ConnectionStatus,
    commandBusyDeviceId: Int?,
    config: TraccarConnectionConfig,
    verifyEnginePin: (String) -> Boolean,
    onSendEngineCommand: (DeviceEntity, Boolean) -> Unit,
    onSaveDriverAssignment: (Int, String, String) -> Unit,
    onRemoveDriverAssignment: (Int) -> Unit,
    onAddDevice: (String, String, VehicleSymbol) -> Unit,
    onLocateOnMap: (Int) -> Unit,
    onOpenPlayback: (Int) -> Unit,
    onOpenConnectDialog: () -> Unit,
    onFeedback: (String) -> Unit
) {
    var showAddDeviceDialog by remember { mutableStateOf(false) }
    var pendingEngineDialog by remember { mutableStateOf<PendingEngineCommand?>(null) }
    var pendingPinChallenge by remember { mutableStateOf<PendingEngineCommand?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var editingDriverVehicle by remember { mutableStateOf<TrackedVehicleUi?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(FleetStatusFilter.ALL) }

    val isConnected = connectionStatus is ConnectionStatus.Connected
    val hasCustomEnginePin = config.enginePinHash.trim().isNotEmpty()

    val counts = remember(vehicles) {
        val moving = vehicles.count { it.movementState == MovementState.MOVING }
        val parked = vehicles.count { it.movementState != MovementState.MOVING }
        val engineCut = vehicles.count { it.device.engineCut }
        val offline = vehicles.count { it.device.status.equals("offline", ignoreCase = true) }
        mapOf(
            FleetStatusFilter.ALL to vehicles.size,
            FleetStatusFilter.MOVING to moving,
            FleetStatusFilter.PARKED to parked,
            FleetStatusFilter.ENGINE_CUT to engineCut,
            FleetStatusFilter.OFFLINE to offline
        )
    }

    val filteredVehicles = remember(vehicles, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase()
        vehicles.filter { v ->
            val matchesFilter = when (activeFilter) {
                FleetStatusFilter.ALL -> true
                FleetStatusFilter.MOVING -> v.movementState == MovementState.MOVING
                FleetStatusFilter.PARKED -> v.movementState != MovementState.MOVING
                FleetStatusFilter.ENGINE_CUT -> v.device.engineCut
                FleetStatusFilter.OFFLINE -> v.device.status.equals("offline", ignoreCase = true)
            }
            val matchesQuery = q.isEmpty() ||
                v.device.name.lowercase().contains(q) ||
                v.device.uniqueId.lowercase().contains(q) ||
                v.driverName.lowercase().contains(q) ||
                v.driverPhone.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 768.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                if (vehicles.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search vehicle, ID, or driver") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.testTag("fleet_clear_search_button")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fleet_search_input")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 8.dp)
                    ) {
                        FleetStatusFilter.entries.forEach { filter ->
                            val selected = activeFilter == filter
                            val count = counts[filter] ?: 0
                            FilterChip(
                                selected = selected,
                                onClick = { activeFilter = filter },
                                label = { Text("${filter.label} ($count)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("fleet_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                when {
                    vehicles.isEmpty() && connectionStatus is ConnectionStatus.Connecting -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(36.dp),
                                    strokeWidth = 3.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Loading vehicles...",
                                    style = MaterialTheme.typography.titleMedium,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Syncing live vehicle locations and telemetry.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    vehicles.isEmpty() -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DirectionsCar,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = if (isConnected) "No vehicles yet" else "Connect your account",
                                    style = MaterialTheme.typography.titleMedium,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (isConnected) {
                                        "Add your first tracker device to monitor live location, speed, and routes."
                                    } else {
                                        "Sign in to sync your fleet and track devices in real time."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (!isConnected) {
                                    Button(
                                        onClick = onOpenConnectDialog,
                                        modifier = Modifier.height(48.dp).testTag("fleet_signin_button")
                                    ) {
                                        Text("Sign In")
                                    }
                                } else {
                                    Button(
                                        onClick = { showAddDeviceDialog = true },
                                        modifier = Modifier.height(48.dp).testTag("fleet_empty_add_button")
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Add device")
                                    }
                                }
                            }
                        }
                    }

                    filteredVehicles.isEmpty() -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text("No matching vehicles", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Try adjusting your search or status filter.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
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
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredVehicles, key = { it.device.id }) { vehicle ->
                                FleetVehicleCard(
                                    vehicle = vehicle,
                                    isCommandBusy = commandBusyDeviceId == vehicle.device.id,
                                    onLocate = { onLocateOnMap(vehicle.device.id) },
                                    onPlayback = { onOpenPlayback(vehicle.device.id) },
                                    onEditDriver = { editingDriverVehicle = vehicle },
                                    onCutEngine = {
                                        pendingEngineDialog = PendingEngineCommand(vehicle.device, true)
                                    },
                                    onStartEngine = {
                                        pendingEngineDialog = PendingEngineCommand(vehicle.device, false)
                                    },
                                    onFeedback = onFeedback
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isConnected) {
            ExtendedFloatingActionButton(
                onClick = { showAddDeviceDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Filled.Add, contentDescription = "Register Device") },
                text = { Text("Add Vehicle") },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("fleet_add_vehicle_fab")
            )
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
            requireLockNotice = config.engineLockEnabled && hasCustomEnginePin,
            onConfirm = {
                pendingEngineDialog = null
                if (config.engineLockEnabled && hasCustomEnginePin) {
                    pinError = null
                    pendingPinChallenge = pending
                } else {
                    onSendEngineCommand(pending.device, pending.cut)
                }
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
}

@Composable
private fun FleetVehicleCard(
    vehicle: TrackedVehicleUi,
    isCommandBusy: Boolean,
    onLocate: () -> Unit,
    onPlayback: () -> Unit,
    onEditDriver: () -> Unit,
    onCutEngine: () -> Unit,
    onStartEngine: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val dev = vehicle.device
    val statusColor = getStatusColor(vehicle.movementState)
    val hasDriver = vehicle.driverName.trim().isNotEmpty() || vehicle.driverPhone.trim().isNotEmpty()
    val statusLabel = vehicle.parkedDurationText ?: vehicle.movementState.label
    val subStatusText = listOf(
        statusLabel,
        vehicle.driverName.trim().ifEmpty { dev.uniqueId }
    ).joinToString(" \u2022 ")
    val lastUpdatedLabel = TrackingMath.formatLocalTime(dev.lastUpdateMs)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fleet_vehicle_card_${dev.id}")
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = vehicle.hasValidCoordinate, onClick = onLocate)
                        .padding(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(statusColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        VehicleSymbolIcon(
                            symbol = dev.vehicleSymbol,
                            tint = statusColor,
                            size = 20.dp
                        )
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = dev.name,
                                style = MaterialTheme.typography.titleLarge,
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = vehicle.formattedSpeed,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "\u2022",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = lastUpdatedLabel,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = subStatusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (vehicle.driverPhone.trim().isNotEmpty()) {
                    IconButton(
                        onClick = {
                            if (!AndroidIntents.callPhone(context, vehicle.driverPhone)) {
                                onFeedback("Could not open dialer")
                            }
                        },
                        modifier = Modifier.testTag("fleet_call_driver_${dev.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Phone,
                            contentDescription = "Call driver",
                            tint = ViewTrackColors.EngineStartEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onEditDriver,
                        modifier = Modifier.testTag("fleet_assign_driver_${dev.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PersonAdd,
                            contentDescription = "Assign driver",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                modifier = Modifier.padding(vertical = 6.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onLocate,
                    enabled = vehicle.hasValidCoordinate,
                    modifier = Modifier.testTag("fleet_locate_${dev.id}")
                ) {
                    Icon(Icons.Filled.LocationOn, contentDescription = "Show on map", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onPlayback,
                    modifier = Modifier.testTag("fleet_playback_${dev.id}")
                ) {
                    Icon(Icons.Filled.History, contentDescription = "Route playback", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        AndroidIntents.openGoogleMapsDirections(context, dev.latitude, dev.longitude)
                    },
                    enabled = vehicle.hasValidCoordinate,
                    modifier = Modifier.testTag("fleet_directions_${dev.id}")
                ) {
                    Icon(Icons.Filled.Navigation, contentDescription = "Find in Google Maps", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        AndroidIntents.shareVehicleLocation(
                            context = context,
                            vehicleName = dev.name,
                            latitude = dev.latitude,
                            longitude = dev.longitude,
                            formattedSpeed = vehicle.formattedSpeed,
                            statusLabel = statusLabel,
                            lastUpdateMs = dev.lastUpdateMs
                        )
                    },
                    enabled = vehicle.hasValidCoordinate,
                    modifier = Modifier.testTag("fleet_share_${dev.id}")
                ) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = "Share live location",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(Modifier.weight(1f))

                Button(
                    onClick = if (dev.engineCut) onStartEngine else onCutEngine,
                    enabled = !isCommandBusy,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (dev.engineCut) ViewTrackColors.EngineStartEmerald else ViewTrackColors.EngineCutRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.height(48.dp).testTag("fleet_engine_action_${dev.id}")
                ) {
                    Icon(
                        imageVector = if (dev.engineCut) Icons.Filled.PowerSettingsNew else Icons.Filled.StopCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (dev.engineCut) "Start" else "Cut",
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.testTag("fleet_more_actions_${dev.id}")
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More vehicle actions", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (hasDriver) "Edit Driver" else "Assign Driver") },
                            leadingIcon = {
                                Icon(
                                    if (hasDriver) Icons.Filled.Edit else Icons.Filled.PersonAdd,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onEditDriver()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Cut Engine", color = ViewTrackColors.EngineCutRed) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.StopCircle,
                                    contentDescription = null,
                                    tint = ViewTrackColors.EngineCutRed
                                )
                            },
                            enabled = !isCommandBusy,
                            onClick = {
                                menuOpen = false
                                onCutEngine()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Start Engine", color = ViewTrackColors.EngineStartEmerald) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = ViewTrackColors.EngineStartEmerald
                                )
                            },
                            enabled = !isCommandBusy,
                            onClick = {
                                menuOpen = false
                                onStartEngine()
                            }
                        )
                    }
                }
            }
        }
    }
}
