package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.TraccarStopReport
import com.example.data.remote.TraccarTripReport
import com.example.domain.TrackingMath
import com.example.ui.ReportRangePreset
import com.example.ui.ReportsUiState
import com.example.ui.TrackedVehicleUi
import com.example.ui.components.openGoogleMapsDirections
import com.example.ui.theme.StatusMovingGreen
import com.example.ui.theme.ViewTrackIcons
import com.example.ui.theme.WarningAmber
import java.util.Locale

private enum class ReportsSection(val label: String) {
    TRIPS("Trips"),
    STOPS("Stops")
}

@Composable
fun ReportsScreen(
    vehicles: List<TrackedVehicleUi>,
    selectedDeviceIdHint: Long?,
    reportsState: ReportsUiState,
    useMetricUnits: Boolean,
    onLoadReports: (deviceId: Long?, preset: ReportRangePreset) -> Unit,
    onPlayTripOnMap: (deviceId: Long, startIso: String?, endIso: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSection by remember { mutableStateOf(ReportsSection.TRIPS) }
    var deviceMenuExpanded by remember { mutableStateOf(false) }

    val effectiveDeviceId = reportsState.selectedDeviceId
        ?: selectedDeviceIdHint
        ?: vehicles.firstOrNull()?.device?.id
    val selectedVehicle = vehicles.firstOrNull { it.device.id == effectiveDeviceId }

    LaunchedEffect(effectiveDeviceId, vehicles.size) {
        if (effectiveDeviceId != null &&
            reportsState.selectedDeviceId != effectiveDeviceId &&
            !reportsState.isLoading
        ) {
            onLoadReports(effectiveDeviceId, reportsState.rangePreset)
        }
    }

    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(10.dp))

        // Vehicle Picker & Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(enabled = vehicles.isNotEmpty()) { deviceMenuExpanded = true }
                        .testTag("reports_vehicle_selector")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ViewTrackIcons.DirectionsCar,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = selectedVehicle?.device?.name ?: "No vehicle selected",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ArrowDropDown,
                            contentDescription = "Choose vehicle",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                DropdownMenu(
                    expanded = deviceMenuExpanded,
                    onDismissRequest = { deviceMenuExpanded = false }
                ) {
                    vehicles.forEach { v ->
                        val isSelected = v.device.id == effectiveDeviceId
                        DropdownMenuItem(
                            text = { Text(v.device.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = if (isSelected) {
                                { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            onClick = {
                                deviceMenuExpanded = false
                                onLoadReports(v.device.id, reportsState.rangePreset)
                            }
                        )
                    }
                }
            }

            IconButton(
                onClick = { onLoadReports(effectiveDeviceId, reportsState.rangePreset) },
                enabled = !reportsState.isLoading && effectiveDeviceId != null,
                modifier = Modifier.testTag("reports_refresh_button")
            ) {
                if (reportsState.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh reports")
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Date Range Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReportRangePreset.entries.forEach { preset ->
                FilterChip(
                    selected = reportsState.rangePreset == preset,
                    onClick = { onLoadReports(effectiveDeviceId, preset) },
                    label = { Text(preset.label) },
                    modifier = Modifier.testTag("reports_range_${preset.name.lowercase(Locale.ROOT)}")
                )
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = ViewTrackIcons.Assessment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text("No Vehicles Available", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Sign in and sync a vehicle to view daily summaries, trips, and stop durations.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    SummaryMetricsCard(
                        reportsState = reportsState,
                        useMetricUnits = useMetricUnits
                    )
                }

                if (reportsState.isOfflineFallback) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = WarningAmber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Showing offline cached summary only. Connect to Traccar for full trip and stop lists.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                reportsState.errorMessage?.let { err ->
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReportsSection.entries.forEach { sec ->
                            val count = if (sec == ReportsSection.TRIPS) {
                                reportsState.trips.size
                            } else {
                                reportsState.stops.size
                            }
                            FilterChip(
                                selected = activeSection == sec,
                                onClick = { activeSection = sec },
                                label = { Text("${sec.label} ($count)") },
                                modifier = Modifier.testTag("reports_tab_${sec.name.lowercase(Locale.ROOT)}")
                            )
                        }
                    }
                }

                if (reportsState.isLoading && reportsState.trips.isEmpty() && reportsState.stops.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (activeSection == ReportsSection.TRIPS) {
                    if (reportsState.trips.isEmpty()) {
                        item {
                            EmptyReportSectionCard(
                                title = "No Trips Recorded",
                                message = "No completed trips were returned for ${reportsState.rangePreset.label.lowercase(Locale.ROOT)}."
                            )
                        }
                    } else {
                        items(reportsState.trips) { trip ->
                            TripReportCard(
                                trip = trip,
                                useMetricUnits = useMetricUnits,
                                onPlayRoute = {
                                    if (effectiveDeviceId != null) {
                                        onPlayTripOnMap(effectiveDeviceId, trip.startTime, trip.endTime)
                                    }
                                }
                            )
                        }
                    }
                } else {
                    if (reportsState.stops.isEmpty()) {
                        item {
                            EmptyReportSectionCard(
                                title = "No Stops Recorded",
                                message = "No stops were returned for ${reportsState.rangePreset.label.lowercase(Locale.ROOT)}."
                            )
                        }
                    } else {
                        items(reportsState.stops) { stop ->
                            StopReportCard(
                                stop = stop,
                                onFindOnMaps = {
                                    val lat = stop.latitude
                                    val lng = stop.longitude
                                    if (lat != null && lng != null) {
                                        openGoogleMapsDirections(
                                            context = context,
                                            latitude = lat,
                                            longitude = lng,
                                            label = stop.deviceName ?: "Vehicle Stop"
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricsCard(
    reportsState: ReportsUiState,
    useMetricUnits: Boolean
) {
    val summary = reportsState.summary
    val totalDistanceMeters = summary?.distance ?: reportsState.trips.sumOf { it.distance ?: 0.0 }
    val distanceLabel = if (useMetricUnits) {
        String.format(Locale.US, "%.1f km", totalDistanceMeters / 1000.0)
    } else {
        String.format(Locale.US, "%.1f mi", totalDistanceMeters / 1609.344)
    }

    val maxSpeedKnots = summary?.maxSpeed ?: reportsState.trips.maxOfOrNull { it.maxSpeed ?: 0.0 } ?: 0.0
    val avgSpeedKnots = summary?.averageSpeed
        ?: reportsState.trips.mapNotNull { it.averageSpeed }.takeIf { it.isNotEmpty() }?.average()
        ?: 0.0
    val speedUnit = if (useMetricUnits) "km/h" else "mph"
    val maxSpeedVal = if (useMetricUnits) TrackingMath.knotsToKmh(maxSpeedKnots) else TrackingMath.knotsToMph(maxSpeedKnots)
    val avgSpeedVal = if (useMetricUnits) TrackingMath.knotsToKmh(avgSpeedKnots) else TrackingMath.knotsToMph(avgSpeedKnots)

    val drivingMs = reportsState.trips.sumOf { it.duration ?: 0L }
        .takeIf { it > 0L }
        ?: (summary?.engineHours ?: 0L)
    val parkedMs = reportsState.stops.sumOf { it.duration ?: 0L }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reports_summary_card")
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
                Text("Summary • ${reportsState.rangePreset.label}", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = distanceLabel,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportMetricTile(
                    label = "Top Speed",
                    value = String.format(Locale.US, "%.0f %s", maxSpeedVal, speedUnit),
                    modifier = Modifier.weight(1f)
                )
                ReportMetricTile(
                    label = "Avg Speed",
                    value = String.format(Locale.US, "%.0f %s", avgSpeedVal, speedUnit),
                    modifier = Modifier.weight(1f)
                )
                ReportMetricTile(
                    label = "Driving",
                    value = TrackingMath.formatDurationShort(drivingMs),
                    modifier = Modifier.weight(1f)
                )
                ReportMetricTile(
                    label = "Parked",
                    value = TrackingMath.formatDurationShort(parkedMs),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ReportMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TripReportCard(
    trip: TraccarTripReport,
    useMetricUnits: Boolean,
    onPlayRoute: () -> Unit
) {
    val startMs = TrackingMath.parseIsoTimestamp(trip.startTime)
    val endMs = TrackingMath.parseIsoTimestamp(trip.endTime)
    val distanceMeters = trip.distance ?: 0.0
    val distanceStr = if (useMetricUnits) {
        String.format(Locale.US, "%.2f km", distanceMeters / 1000.0)
    } else {
        String.format(Locale.US, "%.2f mi", distanceMeters / 1609.344)
    }
    val maxKnots = trip.maxSpeed ?: 0.0
    val maxSpeedVal = if (useMetricUnits) TrackingMath.knotsToKmh(maxKnots) else TrackingMath.knotsToMph(maxKnots)
    val speedUnit = if (useMetricUnits) "km/h" else "mph"

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${startMs?.let { TrackingMath.formatShortClock(it) } ?: "--"} → ${endMs?.let { TrackingMath.formatShortClock(it) } ?: "--"}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = distanceStr,
                    style = MaterialTheme.typography.titleSmall,
                    color = StatusMovingGreen,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Duration: ${TrackingMath.formatDurationShort(trip.duration ?: 0L)} • Top: ${maxSpeedVal.toInt()} $speedUnit",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!trip.startAddress.isNullOrBlank() || !trip.endAddress.isNullOrBlank()) {
                Text(
                    text = "From: ${trip.startAddress?.ifBlank { "Unknown" } ?: "Unknown"}\nTo: ${trip.endAddress?.ifBlank { "Unknown" } ?: "Unknown"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onPlayRoute,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(ViewTrackIcons.History, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Play Route on Map")
            }
        }
    }
}

@Composable
private fun StopReportCard(
    stop: TraccarStopReport,
    onFindOnMaps: () -> Unit
) {
    val startMs = TrackingMath.parseIsoTimestamp(stop.startTime)
    val endMs = TrackingMath.parseIsoTimestamp(stop.endTime)
    val hasCoords = stop.latitude != null && stop.longitude != null

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${startMs?.let { TrackingMath.formatShortClock(it) } ?: "--"} → ${endMs?.let { TrackingMath.formatShortClock(it) } ?: "--"}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = TrackingMath.formatDurationShort(stop.duration ?: 0L),
                    style = MaterialTheme.typography.titleSmall,
                    color = WarningAmber,
                    fontWeight = FontWeight.Bold
                )
            }
            val locationLabel = stop.address?.takeIf { it.isNotBlank() }
                ?: if (hasCoords) {
                    String.format(Locale.US, "GPS: %.5f, %.5f", stop.latitude, stop.longitude)
                } else {
                    "Unknown location"
                }
            Text(
                text = locationLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (hasCoords) {
                FilledTonalButton(
                    onClick = onFindOnMaps,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(ViewTrackIcons.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Find Stop")
                }
            }
        }
    }
}

@Composable
private fun EmptyReportSectionCard(
    title: String,
    message: String
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = ViewTrackIcons.Assessment,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
