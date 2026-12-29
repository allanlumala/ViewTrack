package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PreferencesStore
import com.example.domain.DriveUpdateParser
import com.example.model.AppUpdateState
import com.example.model.ConnectionStatus
import com.example.model.SubscriptionGatePhase
import com.example.model.SubscriptionUiState
import com.example.model.TraccarConnectionConfig
import com.example.model.TraccarMapType
import com.example.ui.components.SetEnginePinDialog
import com.example.ui.components.SubscriptionSupport
import com.example.ui.components.SubscriptionWarningBanner
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ViewTrackColors
import com.example.util.AndroidIntents
import com.example.domain.TrackingMath

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    config: TraccarConnectionConfig,
    connectionStatus: ConnectionStatus,
    lastSyncTimeMs: Long?,
    subscriptionUi: SubscriptionUiState,
    updateState: AppUpdateState,
    isCheckingUpdates: Boolean,
    onDisconnect: () -> Unit,
    onOpenConnectDialog: () -> Unit,
    onSetDarkMode: (Boolean) -> Unit,
    onSetUseMetricUnits: (Boolean) -> Unit,
    onSetPollIntervalSeconds: (Int) -> Unit,
    onSetMapType: (TraccarMapType) -> Unit,
    onSetEngineLockEnabled: (Boolean) -> Unit,
    onSaveEnginePin: (String) -> Pair<Boolean, String?>,
    onClearEnginePin: () -> Unit,
    onCheckUpdates: (String, String) -> Unit,
    onClearLocalCache: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    var showPinSetupDialog by remember { mutableStateOf(false) }

    val currentReleaseNum = DriveUpdateParser.parseReleaseNumber(PreferencesStore.CURRENT_VERSION_NAME)
        ?: PreferencesStore.CURRENT_VERSION_CODE
    val currentVersionLabel = DriveUpdateParser.formatVersionName(currentReleaseNum)
    val hasPin = config.enginePinHash.trim().isNotEmpty()
    val subData = subscriptionUi.data
    val showAccessUntil = subData != null && !subData.admin && subData.exp > 0L
    val remMs = subscriptionUi.remainingMs
    val showExpiryWarning = subscriptionUi.phase == SubscriptionGatePhase.ALLOWED &&
        subData != null &&
        !subData.admin &&
        remMs != null &&
        remMs in 1L..SubscriptionSupport.WARNING_THRESHOLD_MS

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
        ) {
            // Account
            SettingsCard(title = "Account") {
                val accountLine = when (connectionStatus) {
                    is ConnectionStatus.Connected -> "Signed in as ${connectionStatus.userLabel}"
                    is ConnectionStatus.Connecting -> "Signing in..."
                    is ConnectionStatus.Error -> "Error: ${connectionStatus.message}"
                    is ConnectionStatus.Disconnected -> "Not signed in"
                }
                Text(
                    text = accountLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (showAccessUntil && subData != null) {
                    Text(
                        text = "Access until ${SubscriptionSupport.formatAccessUntilDate(subData.exp)}",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (showExpiryWarning && subData != null && remMs != null) {
                    SubscriptionWarningBanner(
                        plan = subData.plan,
                        remainingMs = remMs,
                        inlineCard = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (lastSyncTimeMs != null) {
                    Text(
                        text = "Last telemetry sync: ${TrackingMath.formatLocalTime(lastSyncTimeMs)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (connectionStatus is ConnectionStatus.Connected) {
                    OutlinedButton(
                        onClick = onDisconnect,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_signout_button")
                    ) {
                        Text("Sign Out")
                    }
                } else {
                    Button(
                        onClick = onOpenConnectDialog,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_signin_button")
                    ) {
                        Text("Sign In")
                    }
                }
            }

            // Appearance
            SettingsCard(title = "Appearance") {
                Text(
                    text = if (config.darkMode) "Deep maritime navy theme active" else "Crisp cool slate theme active",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = config.darkMode,
                        onClick = { onSetDarkMode(true) },
                        label = { Text("Dark Mode") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("settings_dark_mode_chip")
                    )
                    FilterChip(
                        selected = !config.darkMode,
                        onClick = { onSetDarkMode(false) },
                        label = { Text("Light Mode") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("settings_light_mode_chip")
                    )
                }
            }

            // Telemetry & Polling
            SettingsCard(title = "Telemetry & Polling") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Metric Speed Units (km/h)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "Disable for miles per hour (mph)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.useMetricUnits,
                        onCheckedChange = onSetUseMetricUnits,
                        modifier = Modifier.testTag("settings_metric_switch")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Fallback Sync Interval", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(3, 5, 10, 30).forEach { sec ->
                            FilterChip(
                                selected = config.pollIntervalSeconds == sec,
                                onClick = { onSetPollIntervalSeconds(sec) },
                                label = { Text("${sec}s", fontFamily = MonoFontFamily) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("settings_poll_${sec}s")
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Traccar Map Type", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TraccarMapType.entries.forEach { mt ->
                            FilterChip(
                                selected = config.mapType == mt,
                                onClick = { onSetMapType(mt) },
                                label = { Text(mt.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("settings_maptype_${mt.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Security & Engine Lock
            SettingsCard(
                title = "Security & Engine Lock",
                icon = Icons.Filled.Fingerprint
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lock Engine Cut / Start", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "Require ViewTrack PIN confirmation before sending engine commands",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.engineLockEnabled,
                        onCheckedChange = { next ->
                            if (next && !hasPin) {
                                showPinSetupDialog = true
                            }
                            onSetEngineLockEnabled(next)
                        },
                        modifier = Modifier.testTag("settings_engine_lock_switch")
                    )
                }

                OutlinedButton(
                    onClick = { showPinSetupDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_pin_setup_button")
                ) {
                    Text(if (hasPin) "Change / Remove Custom PIN" else "Set Optional 4\u20136 Digit PIN")
                }
            }

            // App Updates
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = currentVersionLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = updateState.lastCheckMessage ?: "Auto-checks Google Drive every 7 days",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val availableVer = updateState.availableVersionNumber
                        val availableUrl = updateState.availableDownloadUrl
                        if (availableVer != null && availableVer > currentReleaseNum && !availableUrl.isNullOrBlank()) {
                            TextButton(
                                onClick = {
                                    AndroidIntents.openExternalUrl(context, availableUrl)
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier.testTag("settings_install_update_button")
                            ) {
                                Text("Install ${updateState.availableVersionName ?: "Update"}")
                            }
                        }
                    }

                    Button(
                        onClick = { onCheckUpdates(updateState.driveFolderInput, updateState.driveApiKey) },
                        enabled = !isCheckingUpdates && updateState.driveFolderInput.trim().isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("settings_check_updates_button")
                    ) {
                        if (isCheckingUpdates) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Checking...")
                        } else {
                            Text("Check Now")
                        }
                    }
                }
            }

            // Help & Contact
            SettingsCard(
                title = "Help & Contact",
                icon = Icons.AutoMirrored.Filled.HelpOutline
            ) {
                Text(
                    text = "Need assistance with your fleet or account? Reach out directly:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Name", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Allan Lumala", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { AndroidIntents.callPhone(context, "+256755595489") }
                            .padding(vertical = 6.dp)
                    ) {
                        Text("Contact", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("+256755595489", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily))
                    }
                    IconButton(
                        onClick = {
                            AndroidIntents.copyToClipboard(context, "Phone", "+256755595489")
                            onFeedback("Phone number copied")
                        },
                        modifier = Modifier.testTag("settings_copy_phone")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy phone number", modifier = Modifier.size(18.dp))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                AndroidIntents.sendEmail(
                                    context,
                                    "2026.viewtrack@gmail.com",
                                    "ViewTrack Account & Support"
                                )
                            }
                            .padding(vertical = 6.dp)
                    ) {
                        Text("Email", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "2026.viewtrack@gmail.com",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            AndroidIntents.copyToClipboard(context, "Email", "2026.viewtrack@gmail.com")
                            onFeedback("Email address copied")
                        },
                        modifier = Modifier.testTag("settings_copy_email")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy email address", modifier = Modifier.size(18.dp))
                    }
                }
            }

            // On-Device Storage
            SettingsCard(title = "On-Device Storage") {
                Text(
                    text = "ViewTrack stores all GPS trails, geofences, alert logs, and account settings locally in Room database storage on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onClearLocalCache,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ViewTrackColors.EngineCutRed.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_clear_cache_button")
                ) {
                    Text("Clear Cached Trails & Alerts", color = ViewTrackColors.EngineCutRed)
                }
            }
        }
    }

    if (showPinSetupDialog) {
        SetEnginePinDialog(
            hasExistingPin = hasPin,
            onSavePin = { pin ->
                val res = onSaveEnginePin(pin)
                if (res.first) showPinSetupDialog = false
                res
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
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}
