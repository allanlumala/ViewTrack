package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.AppUpdateState
import com.example.data.local.TraccarConnectionConfig
import com.example.data.local.TraccarMapType
import com.example.data.local.TraccarPreferences
import com.example.data.repository.ConnectionStatus
import com.example.domain.DriveUpdateParser
import com.example.domain.TrackingMath
import com.example.ui.components.SetEnginePinDialog
import com.example.ui.theme.StatusMovingGreen
import com.example.ui.theme.ViewTrackIcons

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDialogContent(
    config: TraccarConnectionConfig,
    connectionStatus: ConnectionStatus,
    lastSyncTimeMs: Long?,
    updateState: AppUpdateState,
    isCheckingUpdates: Boolean,
    onOpenConnectDialog: () -> Unit,
    onDisconnect: () -> Unit,
    onToggleMetricUnits: (Boolean) -> Unit,
    onSelectPollInterval: (Int) -> Unit,
    onSelectMapType: (TraccarMapType) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleEngineLock: (Boolean) -> Unit,
    onSaveEnginePin: (String, (Result<Unit>) -> Unit) -> Unit,
    onClearEnginePin: () -> Unit,
    onSaveDriveUpdateSettings: (folderInput: String, apiKey: String) -> Unit,
    onToggleAutoUpdateCheck: (Boolean) -> Unit,
    onCheckForUpdatesNow: (folderInput: String, apiKey: String) -> Unit,
    onInstallUpdate: (downloadUrl: String) -> Unit,
    onClearLocalCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPinSetupDialog by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Traccar Account", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = when (connectionStatus) {
                            is ConnectionStatus.Connected ->
                                "Signed in as ${connectionStatus.userLabel}"
                            ConnectionStatus.Connecting -> "Signing in..."
                            is ConnectionStatus.Error -> "Error: ${connectionStatus.message}"
                            ConnectionStatus.Disconnected -> "Not signed in"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (lastSyncTimeMs != null) {
                        Text(
                            text = "Last telemetry sync: ${TrackingMath.formatLocalTime(lastSyncTimeMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenConnectDialog,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_connect_button")
                        ) {
                            Text(if (connectionStatus is ConnectionStatus.Connected) "Switch Account" else "Sign In")
                        }
                        if (connectionStatus is ConnectionStatus.Connected) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_disconnect_button")
                            ) {
                                Text("Sign Out")
                            }
                        }
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.testTag("settings_appearance_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (config.darkMode) {
                            "Dark mode active (current default look)"
                        } else {
                            "Light mode active (white background)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = config.darkMode,
                            onClick = { onToggleDarkMode(true) },
                            label = { Text("Dark Mode") },
                            modifier = Modifier.testTag("settings_theme_dark_chip")
                        )
                        FilterChip(
                            selected = !config.darkMode,
                            onClick = { onToggleDarkMode(false) },
                            label = { Text("Light Mode") },
                            modifier = Modifier.testTag("settings_theme_light_chip")
                        )
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Telemetry & Polling", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Metric Speed Units (km/h)", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "Disable for miles per hour (mph)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.useMetricUnits,
                            onCheckedChange = onToggleMetricUnits,
                            modifier = Modifier.testTag("settings_metric_switch")
                        )
                    }

                    Text("Fallback Sync Interval", style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 5, 10, 30).forEach { sec ->
                            FilterChip(
                                selected = config.pollIntervalSeconds == sec,
                                onClick = { onSelectPollInterval(sec) },
                                label = { Text("${sec}s") }
                            )
                        }
                    }

                    Text("Traccar Map Type", style = MaterialTheme.typography.bodyLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TraccarMapType.entries.forEach { mapType ->
                            FilterChip(
                                selected = config.mapType == mapType,
                                onClick = { onSelectMapType(mapType) },
                                label = { Text(mapType.label) }
                            )
                        }
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.testTag("settings_security_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = ViewTrackIcons.Fingerprint,
                            contentDescription = "Security Lock",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Security & Engine Lock", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Lock Engine Cut / Start", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "Require fingerprint, screen lock, or ViewTrack PIN before sending engine commands",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.engineLockEnabled,
                            onCheckedChange = onToggleEngineLock,
                            modifier = Modifier.testTag("settings_engine_lock_switch")
                        )
                    }
                    val hasPin = config.enginePinHash.isNotBlank()
                    OutlinedButton(
                        onClick = { showPinSetupDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_set_engine_pin_button")
                    ) {
                        Text(if (hasPin) "Change / Remove Custom PIN" else "Set Optional 4–6 Digit PIN")
                    }
                }
            }

            AppUpdatesCard(
                updateState = updateState,
                isCheckingUpdates = isCheckingUpdates,
                onSaveDriveUpdateSettings = onSaveDriveUpdateSettings,
                onToggleAutoUpdateCheck = onToggleAutoUpdateCheck,
                onCheckForUpdatesNow = onCheckForUpdatesNow,
                onInstallUpdate = onInstallUpdate
            )

            HelpContactCard()

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("On-Device Storage", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "ViewTrack stores all GPS trails, geofences, alert logs, and account settings locally in Room & DataStore on this device. No cloud database is used.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onClearLocalCache,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_clear_cache_button")
                    ) {
                        Text("Clear Cached Trails & Alerts")
                    }
                }
            }
        }
    }

    if (showPinSetupDialog) {
        SetEnginePinDialog(
            hasExistingPin = config.enginePinHash.isNotBlank(),
            onSavePin = { pin ->
                onSaveEnginePin(pin) { res ->
                    if (res.isSuccess) showPinSetupDialog = false
                }
            },
            onRemovePin = {
                onClearEnginePin()
                showPinSetupDialog = false
            },
            onDismiss = { showPinSetupDialog = false }
        )
    }
}

@Composable
private fun AppUpdatesCard(
    updateState: AppUpdateState,
    isCheckingUpdates: Boolean,
    onSaveDriveUpdateSettings: (folderInput: String, apiKey: String) -> Unit,
    onToggleAutoUpdateCheck: (Boolean) -> Unit,
    onCheckForUpdatesNow: (folderInput: String, apiKey: String) -> Unit,
    onInstallUpdate: (downloadUrl: String) -> Unit
) {
    val currentReleaseNumber = DriveUpdateParser.parseReleaseNumber(BuildConfig.VERSION_NAME)
        ?: BuildConfig.VERSION_CODE
    val currentVersionLabel = DriveUpdateParser.formatVersionName(currentReleaseNumber)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.testTag("settings_app_updates_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.testTag("settings_app_version_badge")
            ) {
                Text(
                    text = currentVersionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Button(
                onClick = {
                    onCheckForUpdatesNow(updateState.driveFolderInput, updateState.driveApiKey)
                },
                enabled = !isCheckingUpdates && updateState.driveFolderInput.isNotBlank(),
                modifier = Modifier.testTag("settings_check_updates_button")
            ) {
                if (isCheckingUpdates) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.size(8.dp))
                    Text("Checking...")
                } else {
                    Text("Check Now")
                }
            }
        }
    }
}

@Composable
fun HelpContactCard(
    modifier: Modifier = Modifier,
    title: String = "Help & Contact",
    subtitle: String = "Need assistance with your fleet or account? Reach out directly:",
    testTagPrefix: String = "help_contact",
    cardTestTag: String = "settings_help_contact_card"
) {
    val context = LocalContext.current
    val contactName = "Allan Lumala"
    val contactPhone = "+256755595489"
    val contactEmail = "2026.viewtrack@gmail.com"

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.testTag(cardTestTag)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = ViewTrackIcons.HelpOutline,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HelpContactRow(
                icon = Icons.Outlined.Person,
                label = "Name",
                value = contactName,
                testTag = "${testTagPrefix}_name"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            HelpContactRow(
                icon = Icons.Outlined.Phone,
                label = "Contact",
                value = contactPhone,
                testTag = "${testTagPrefix}_phone",
                onClick = {
                    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$contactPhone"))
                    runCatching { context.startActivity(dialIntent) }
                        .onFailure { copyToClipboard(context, "Phone number", contactPhone) }
                },
                onCopy = { copyToClipboard(context, "Phone number", contactPhone) }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            HelpContactRow(
                icon = Icons.Outlined.Email,
                label = "Email",
                value = contactEmail,
                testTag = "${testTagPrefix}_email",
                onClick = {
                    val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("mailto:$contactEmail")
                        putExtra(Intent.EXTRA_SUBJECT, "ViewTrack Account & Support")
                    }
                    runCatching { context.startActivity(emailIntent) }
                        .onFailure { copyToClipboard(context, "Email address", contactEmail) }
                },
                onCopy = { copyToClipboard(context, "Email address", contactEmail) }
            )
        }
    }
}

@Composable
private fun HelpContactRow(
    icon: ImageVector,
    label: String,
    value: String,
    testTag: String,
    onClick: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null
) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(MaterialTheme.shapes.medium)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(vertical = 6.dp, horizontal = 4.dp)
        .testTag(testTag)

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (onCopy != null) {
            IconButton(
                onClick = onCopy,
                modifier = Modifier.testTag("${testTag}_copy")
            ) {
                Icon(
                    imageVector = ViewTrackIcons.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

