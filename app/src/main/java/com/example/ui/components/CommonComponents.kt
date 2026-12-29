package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.MovementState
import com.example.model.VehicleSymbol
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ViewTrackColors

@Composable
fun getStatusColor(state: MovementState): Color {
    val dark = LocalIsDarkTheme.current
    return when (state) {
        MovementState.MOVING -> if (dark) ViewTrackColors.MovingGreen else ViewTrackColors.LightMovingGreen
        MovementState.PARKED_UNDER_15M -> if (dark) ViewTrackColors.ParkedAmber else ViewTrackColors.LightParkedAmber
        MovementState.PARKED_OVER_15M -> if (dark) ViewTrackColors.ParkedRed else ViewTrackColors.LightParkedRed
    }
}

fun getVehicleVector(symbol: VehicleSymbol): ImageVector {
    return when (symbol) {
        VehicleSymbol.CAR -> Icons.Filled.DirectionsCar
        VehicleSymbol.MOTORCYCLE -> Icons.Filled.TwoWheeler
        VehicleSymbol.MINIVAN -> Icons.Filled.DirectionsBus
    }
}

@Composable
fun VehicleSymbolIcon(
    symbol: VehicleSymbol,
    tint: Color,
    size: Dp = 20.dp,
    contentDescription: String? = null
) {
    Icon(
        imageVector = getVehicleVector(symbol),
        contentDescription = contentDescription,
        tint = tint,
        modifier = Modifier.size(size)
    )
}

@Composable
fun MovementStatusText(
    movementState: MovementState,
    parkedText: String?,
    modifier: Modifier = Modifier
) {
    val color = getStatusColor(movementState)
    val label = parkedText ?: movementState.label
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EngineCommandConfirmDialog(
    deviceName: String,
    isCutCommand: Boolean,
    requireLockNotice: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = if (isCutCommand) ViewTrackColors.EngineCutRed else ViewTrackColors.EngineStartEmerald
    val title = if (isCutCommand) "Cut Vehicle Engine?" else "Start / Resume Engine?"
    val body = if (isCutCommand) {
        "This sends an immediate 'engineStop' immobilizer command to $deviceName via Traccar. Only trigger when the vehicle is safe to stop."
    } else {
        "This sends an 'engineResume' command to $deviceName via Traccar to re-enable ignition."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isCutCommand) Icons.Filled.WarningAmber else Icons.Filled.PowerSettingsNew,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (requireLockNotice) {
                    Text(
                        text = "Security PIN confirmation will be required next.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = ViewTrackColors.WarningAmber
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("confirm_engine_command_button")
            ) {
                Icon(
                    imageVector = if (isCutCommand) Icons.Filled.StopCircle else Icons.Filled.PowerSettingsNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isCutCommand) "Send Engine Cut" else "Send Engine Start")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_engine_command_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun AddDeviceDialog(
    onAdd: (name: String, uniqueId: String, symbol: VehicleSymbol) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var uniqueId by remember { mutableStateOf("") }
    var symbol by remember { mutableStateOf(VehicleSymbol.CAR) }
    val canSubmit = name.trim().isNotEmpty() && uniqueId.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text("Register Traccar Device", style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Vehicle Name") },
                    placeholder = { Text("e.g. Delivery Van 04") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_device_name_input")
                )
                OutlinedTextField(
                    value = uniqueId,
                    onValueChange = { uniqueId = it },
                    label = { Text("Device Identifier (IMEI / ID)") },
                    placeholder = { Text("e.g. 864291048291044") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_device_imei_input")
                )
                Text(
                    text = "Vehicle Type",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    VehicleSymbol.entries.forEach { opt ->
                        val active = symbol == opt
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.background
                            },
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { symbol = opt }
                                .testTag("vehicle_symbol_${opt.name.lowercase()}")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                VehicleSymbolIcon(
                                    symbol = opt,
                                    tint = if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    size = 18.dp
                                )
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (canSubmit) onAdd(name.trim(), uniqueId.trim(), symbol) },
                enabled = canSubmit,
                modifier = Modifier.testTag("register_device_submit_button")
            ) {
                Text("Register")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun AssignDriverDialog(
    vehicleName: String,
    currentName: String,
    currentPhone: String,
    onSave: (name: String, phone: String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(currentName) { mutableStateOf(currentName) }
    var phone by remember(currentPhone) { mutableStateOf(currentPhone) }
    val hasExisting = currentName.trim().isNotEmpty() || currentPhone.trim().isNotEmpty()
    val canSave = name.trim().isNotEmpty() || phone.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Driver for $vehicleName",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Saved locally on this device for quick calling and fleet search.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Driver Name") },
                    placeholder = { Text("e.g. Samuel Kato") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("driver_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number") },
                    placeholder = { Text("e.g. +256700123456") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("driver_phone_input")
                )
                if (hasExisting) {
                    TextButton(
                        onClick = onRemove,
                        modifier = Modifier.testTag("remove_driver_button")
                    ) {
                        Text(
                            text = "Remove Driver",
                            color = ViewTrackColors.EngineCutRed,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (canSave) onSave(name.trim(), phone.trim()) },
                enabled = canSave,
                modifier = Modifier.testTag("save_driver_button")
            ) {
                Text("Save Driver")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
