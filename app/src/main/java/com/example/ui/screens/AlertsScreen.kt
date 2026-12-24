package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AlertEventEntity
import com.example.data.local.AlertEventType
import com.example.domain.TrackingMath
import com.example.ui.theme.EngineCutRed
import com.example.ui.theme.EngineStartGreen
import com.example.ui.theme.StatusMovingGreen
import com.example.ui.theme.ViewTrackIcons
import com.example.ui.theme.WarningAmber

@Composable
fun AlertsScreen(
    alerts: List<AlertEventEntity>,
    onMarkAllRead: () -> Unit,
    onClearAlerts: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(alerts.size) {
        if (alerts.any { !it.isRead }) {
            onMarkAllRead()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Local Alert History (${alerts.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                if (alerts.isNotEmpty()) {
                    Row {
                        TextButton(onClick = onMarkAllRead) {
                            Icon(ViewTrackIcons.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Read", style = MaterialTheme.typography.labelLarge)
                        }
                        TextButton(
                            onClick = onClearAlerts,
                            modifier = Modifier.testTag("clear_alerts_button")
                        ) {
                            Icon(ViewTrackIcons.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Clear", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (alerts.isEmpty()) {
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = ViewTrackIcons.NotificationsNone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text("No Alerts Recorded", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Geofence enter/exit events and engine cut/start commands are stored locally on your device here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(alerts, key = { it.id }) { alert ->
                        val (icon, tint) = when (alert.eventType) {
                            AlertEventType.GEOFENCE_ENTER -> ViewTrackIcons.Login to StatusMovingGreen
                            AlertEventType.GEOFENCE_EXIT -> ViewTrackIcons.Logout to WarningAmber
                            AlertEventType.ENGINE_CUT -> ViewTrackIcons.StopCircle to EngineCutRed
                            AlertEventType.ENGINE_START -> ViewTrackIcons.PowerSettingsNew to EngineStartGreen
                            AlertEventType.DEVICE_ADDED -> ViewTrackIcons.AddCircleOutline to StatusMovingGreen
                            AlertEventType.DEVICE_REMOVED -> ViewTrackIcons.DeleteOutline to EngineCutRed
                            AlertEventType.DEVICE_UPDATED -> ViewTrackIcons.Sync to MaterialTheme.colorScheme.primary
                            AlertEventType.APP_UPDATE -> ViewTrackIcons.SystemUpdate to MaterialTheme.colorScheme.primary
                            AlertEventType.SERVER_EVENT -> ViewTrackIcons.NotificationsNone to MaterialTheme.colorScheme.primary
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(tint.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(imageVector = icon, contentDescription = alert.eventType.label, tint = tint)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(alert.eventType.label, style = MaterialTheme.typography.titleSmall, color = tint)
                                    Text(alert.message, style = MaterialTheme.typography.bodyMedium)
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = TrackingMath.formatLocalTime(alert.timestampMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
