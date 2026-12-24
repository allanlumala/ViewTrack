package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.MovementState
import com.example.domain.TrackingMath
import com.example.domain.VehicleSymbol
import com.example.ui.theme.EngineCutRed
import com.example.ui.theme.EngineStartGreen
import com.example.ui.theme.StatusMovingGreen
import com.example.ui.theme.StatusParkedLongRed
import com.example.ui.theme.StatusParkedShortYellow
import com.example.ui.theme.ViewTrackIcons
import java.util.Locale

fun openGoogleMapsDirections(
    context: Context,
    latitude: Double,
    longitude: Double,
    label: String
) {
    val coords = String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
    val webDirUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$coords")
    val mapsAppIntent = Intent(Intent.ACTION_VIEW, webDirUri).apply {
        setPackage("com.google.android.apps.maps")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallbackBrowserIntent = Intent(Intent.ACTION_VIEW, webDirUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val geoFallbackIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("geo:$coords?q=$coords(${Uri.encode(label)})")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    val opened = runCatching { context.startActivity(mapsAppIntent) }.isSuccess ||
        runCatching { context.startActivity(fallbackBrowserIntent) }.isSuccess ||
        runCatching { context.startActivity(geoFallbackIntent) }.isSuccess

    if (!opened) {
        Toast.makeText(context, "Unable to open Google Maps for directions", Toast.LENGTH_SHORT).show()
    }
}

fun shareVehicleLocation(
    context: Context,
    vehicleName: String,
    latitude: Double,
    longitude: Double,
    formattedSpeed: String,
    statusLabel: String,
    lastUpdateMs: Long
) {
    val coords = String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
    val mapsUrl = "https://maps.google.com/?q=$coords"
    val timeText = TrackingMath.formatLocalTime(lastUpdateMs)
    val message = buildString {
        appendLine("ViewTrack Live Location: $vehicleName")
        appendLine("Status: $statusLabel • $formattedSpeed")
        appendLine("Updated: $timeText")
        appendLine("Map: $mapsUrl")
    }.trim()

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Live location: $vehicleName")
        putExtra(Intent.EXTRA_TEXT, message)
    }
    val chooser = Intent.createChooser(sendIntent, "Share $vehicleName location").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }
        .onFailure {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Vehicle Location", message))
            Toast.makeText(context, "Location link copied", Toast.LENGTH_SHORT).show()
        }
}

fun callDriverPhone(context: Context, driverName: String, phone: String) {
    val sanitized = phone.trim()
    if (sanitized.isBlank()) return
    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$sanitized")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(dialIntent) }
        .onFailure {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(driverName.ifBlank { "Driver" }, sanitized))
            Toast.makeText(context, "Driver phone copied", Toast.LENGTH_SHORT).show()
        }
}

fun MovementState.toStatusColor(): Color = when (this) {
    MovementState.MOVING -> StatusMovingGreen
    MovementState.PARKED_UNDER_15M -> StatusParkedShortYellow
    MovementState.PARKED_OVER_15M -> StatusParkedLongRed
}

fun VehicleSymbol.toVectorIcon(): ImageVector = when (this) {
    VehicleSymbol.CAR -> ViewTrackIcons.DirectionsCar
    VehicleSymbol.MOTORCYCLE -> ViewTrackIcons.TwoWheeler
    VehicleSymbol.MINIVAN -> ViewTrackIcons.AirportShuttle
}

@Composable
fun MovementStatusPill(
    movementState: MovementState,
    parkedText: String?,
    modifier: Modifier = Modifier
) {
    val color = movementState.toStatusColor()
    val text = parkedText ?: movementState.label
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun EngineCommandConfirmDialog(
    deviceName: String,
    isCutCommand: Boolean,
    requireLockNotice: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = if (isCutCommand) EngineCutRed else EngineStartGreen
    val title = if (isCutCommand) "Cut Vehicle Engine?" else "Start / Resume Engine?"
    val baseBody = if (isCutCommand) {
        "This sends an immediate 'engineStop' immobilizer command to $deviceName via Traccar. Only trigger when the vehicle is safe to stop."
    } else {
        "This sends an 'engineResume' command to $deviceName via Traccar to re-enable ignition."
    }
    val body = if (requireLockNotice) {
        "$baseBody\n\nBiometric or PIN confirmation will be required next."
    } else {
        baseBody
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (isCutCommand) Icons.Filled.Warning else ViewTrackIcons.PowerSettingsNew,
                contentDescription = title,
                tint = accent
            )
        },
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Text(text = body, style = MaterialTheme.typography.bodyMedium)
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                modifier = Modifier.testTag("confirm_engine_command_button")
            ) {
                Text(if (isCutCommand) "Send Engine Cut" else "Send Engine Start")
            }
        },
        dismissButton = {
            TextButton(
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Register Traccar Device", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_device_id_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, uniqueId, VehicleSymbol.CAR) },
                enabled = name.isNotBlank() && uniqueId.isNotBlank(),
                modifier = Modifier.testTag("submit_add_device_button")
            ) {
                Text("Register")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Driver for $vehicleName", style = MaterialTheme.typography.titleLarge) },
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("driver_phone_input")
                )
                if (currentName.isNotBlank() || currentPhone.isNotBlank()) {
                    TextButton(
                        onClick = onRemove,
                        modifier = Modifier.testTag("driver_remove_button")
                    ) {
                        Text("Remove Driver", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), phone.trim()) },
                enabled = name.isNotBlank() || phone.isNotBlank(),
                modifier = Modifier.testTag("driver_save_button")
            ) {
                Text("Save Driver")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
