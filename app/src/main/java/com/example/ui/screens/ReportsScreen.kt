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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TrackedVehicleUi
import com.example.domain.TrackingMath
import com.example.model.ReportRangePreset
import com.example.model.ReportsUiState
import com.example.model.TraccarStopReport
import com.example.model.TraccarSummaryReport
import com.example.model.TraccarTripReport
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ViewTrackColors
import com.example.util.AndroidIntents
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

private enum class ReportsSection {
    TRIPS,
    STOPS
}

@Composable
fun ReportsScreen(
    vehicles: List<TrackedVehicleUi>,
    selectedDeviceId: Int?,
    reportsState: ReportsUiState,
    useMetricUnits: Boolean,
    onLoadReports: (Int?, ReportRangePreset) -> Unit,
    onSelectDevice: (Int) -> Unit,
    onOpenTripPlayback: (Int, String?, String?) -> Unit,
    onNavigateToMap: () -> Unit
) {
    val context = LocalContext.current
    var activeSection by remember { mutableStateOf(ReportsSection.TRIPS) }
    var deviceMenuOpen by remember { mutableStateOf(false) }

    val effectiveDeviceId = reportsState.selectedDeviceId ?: selectedDeviceId ?: vehicles.firstOrNull()?.device?.id
    val selectedVehicle = vehicles.firstOrNull { it.device.id == effectiveDeviceId }

    LaunchedEffect(effectiveDeviceId, reportsState.selectedDeviceId, reportsState.isLoading) {
        if (effectiveDeviceId != null && reportsState.selectedDeviceId != effectiveDeviceId && !reportsState.isLoading) {
            onLoadReports(effectiveDeviceId, reportsState.rangePreset)
        }
    }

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
            Spacer(Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = vehicles.isNotEmpty()) { deviceMenuOpen = true }
                            .testTag("reports_vehicle_picker")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Filled.DirectionsCar,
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
                                Icons.Filled.ExpandMore,
                                contentDescription = "Select vehicle",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = deviceMenuOpen,
                        onDismissRequest = { deviceMenuOpen = false }
                    ) {
                        vehicles.forEach { v ->
                            val isSel = v.device.id == effectiveDeviceId
                            DropdownMenuItem(
                                text = { Text(v.device.name) },
                                trailingIcon = {
                                    if (isSel) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                                onClick = {
                                    deviceMenuOpen = false
                                    onLoadReports(v.device.id, reportsState.rangePreset)
                                }
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = !reportsState.isLoading && effectiveDeviceId != null) {
                            onLoadReports(effectiveDeviceId, reportsState.rangePreset)
                        }
                        .testTag("reports_refresh_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (reportsState.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh reports")
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 8.dp)
            ) {
                ReportRangePreset.entries.forEach { preset ->
                    val active = reportsState.rangePreset == preset
                    FilterChip(
                        selected = active,
                        onClick = { onLoadReports(effectiveDeviceId, preset) },
                        label = { Text(preset.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("reports_range_${preset.name.lowercase()}")
                    )
                }
            }

            if (vehicles.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            Icons.Filled.BarChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text("No vehicles yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Add a device in Fleet or sign in to view daily trip summaries and stops.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        SummaryMetricsCard(
                            rangeLabel = reportsState.rangePreset.label,
                            summary = reportsState.summary,
                            trips = reportsState.trips,
                            stops = reportsState.stops,
                            useMetricUnits = useMetricUnits
                        )
                    }

                    if (reportsState.isOfflineFallback) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ViewTrackColors.WarningAmber.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, ViewTrackColors.WarningAmber.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Showing offline cached summary only. Connect to Traccar for full trip and stop lists.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    reportsState.errorMessage?.let { errMsg ->
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = activeSection == ReportsSection.TRIPS,
                                onClick = { activeSection = ReportsSection.TRIPS },
                                label = { Text("Trips (${reportsState.trips.size})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("reports_tab_trips")
                            )
                            FilterChip(
                                selected = activeSection == ReportsSection.STOPS,
                                onClick = { activeSection = ReportsSection.STOPS },
                                label = { Text("Stops (${reportsState.stops.size})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("reports_tab_stops")
                            )
                        }
                    }

                    if (reportsState.isLoading && reportsState.trips.isEmpty() && reportsState.stops.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(32.dp),
                                        strokeWidth = 3.dp
                                    )
                                    Text("Loading reports...", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Fetching trip and stop activity for ${selectedVehicle?.device?.name ?: "this vehicle"}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else if (activeSection == ReportsSection.TRIPS) {
                        if (reportsState.trips.isEmpty()) {
                            item {
                                EmptyReportSectionCard(
                                    title = "No trips yet",
                                    message = "No completed trips were recorded for ${reportsState.rangePreset.label.lowercase()}."
                                )
                            }
                        } else {
                            items(reportsState.trips) { trip ->
                                TripReportCard(
                                    trip = trip,
                                    useMetricUnits = useMetricUnits,
                                    onPlayRoute = {
                                        if (effectiveDeviceId != null) {
                                            onSelectDevice(effectiveDeviceId)
                                            onOpenTripPlayback(effectiveDeviceId, trip.startTime, trip.endTime)
                                            onNavigateToMap()
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        if (reportsState.stops.isEmpty()) {
                            item {
                                EmptyReportSectionCard(
                                    title = "No stops yet",
                                    message = "No stops were recorded for ${reportsState.rangePreset.label.lowercase()}."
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
                                            AndroidIntents.openGoogleMapsDirections(context, lat, lng)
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
}

@Composable
private fun SummaryMetricsCard(
    rangeLabel: String,
    summary: TraccarSummaryReport?,
    trips: List<TraccarTripReport>,
    stops: List<TraccarStopReport>,
    useMetricUnits: Boolean
) {
    val totalDistanceMeters = summary?.distance ?: trips.sumOf { it.distance ?: 0.0 }
    val distanceLabel = if (useMetricUnits) {
        String.format(Locale.US, "%.1f km", totalDistanceMeters / 1000.0)
    } else {
        String.format(Locale.US, "%.1f mi", totalDistanceMeters / 1609.344)
    }
    val maxTripSpeed = trips.maxOfOrNull { it.maxSpeed ?: 0.0 } ?: 0.0
    val maxSpeedKnots = summary?.maxSpeed ?: maxTripSpeed
    val tripAvgs = trips.mapNotNull { it.averageSpeed }
    val avgSpeedKnots = summary?.averageSpeed
        ?: if (tripAvgs.isNotEmpty()) tripAvgs.average() else 0.0

    val speedUnit = if (useMetricUnits) "km/h" else "mph"
    val maxSpeedVal = if (useMetricUnits) TrackingMath.knotsToKmh(maxSpeedKnots) else TrackingMath.knotsToMph(maxSpeedKnots)
    val avgSpeedVal = if (useMetricUnits) TrackingMath.knotsToKmh(avgSpeedKnots) else TrackingMath.knotsToMph(avgSpeedKnots)
    val tripDriving = trips.sumOf { it.duration ?: 0L }
    val drivingMs = if (tripDriving > 0L) tripDriving else (summary?.engineHours?.toLong() ?: 0L)
    val parkedMs = stops.sumOf { it.duration ?: 0L }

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
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Summary \u2022 $rangeLabel",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = distanceLabel,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ReportMetricTile(
                    label = "Top Speed",
                    value = "${maxSpeedVal.roundToInt()} $speedUnit",
                    modifier = Modifier.weight(1f)
                )
                ReportMetricTile(
                    label = "Avg Speed",
                    value = "${avgSpeedVal.roundToInt()} $speedUnit",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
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
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
private fun TripReportCard(
    trip: TraccarTripReport,
    useMetricUnits: Boolean,
    onPlayRoute: () -> Unit
) {
    val startMs = TrackingMath.parseIsoTimestamp(trip.startTime)
    val endMs = TrackingMath.parseIsoTimestamp(trip.endTime)
    val distMeters = trip.distance ?: 0.0
    val distStr = if (useMetricUnits) {
        String.format(Locale.US, "%.2f km", distMeters / 1000.0)
    } else {
        String.format(Locale.US, "%.2f mi", distMeters / 1609.344)
    }
    val maxKnots = trip.maxSpeed ?: 0.0
    val maxSpeed = floor(if (useMetricUnits) TrackingMath.knotsToKmh(maxKnots) else TrackingMath.knotsToMph(maxKnots)).toInt()
    val speedUnit = if (useMetricUnits) "km/h" else "mph"

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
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
                Text(
                    text = "${startMs?.let { TrackingMath.formatShortClock(it) } ?: "--"} \u2192 ${endMs?.let { TrackingMath.formatShortClock(it) } ?: "--"}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = distStr,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = ViewTrackColors.MovingGreen
                )
            }
            Text(
                text = "Duration: ${TrackingMath.formatDurationShort(max(0L, trip.duration ?: 0L))} \u2022 Top: $maxSpeed $speedUnit",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!trip.startAddress.isNullOrBlank() || !trip.endAddress.isNullOrBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "From: ${trip.startAddress?.trim()?.ifEmpty { "Unknown" } ?: "Unknown"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "To: ${trip.endAddress?.trim()?.ifEmpty { "Unknown" } ?: "Unknown"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedButton(
                onClick = onPlayRoute,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(
                    Icons.Filled.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Play Route on Map", style = MaterialTheme.typography.labelMedium)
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
    val lat = stop.latitude
    val lng = stop.longitude
    val hasCoords = lat != null && lng != null
    val locationLabel = stop.address?.trim()?.takeIf { it.isNotEmpty() }
        ?: if (hasCoords) String.format(Locale.US, "GPS: %.5f, %.5f", lat, lng) else "Unknown location"

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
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
                Text(
                    text = "${startMs?.let { TrackingMath.formatShortClock(it) } ?: "--"} \u2192 ${endMs?.let { TrackingMath.formatShortClock(it) } ?: "--"}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = TrackingMath.formatDurationShort(max(0L, stop.duration ?: 0L)),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = ViewTrackColors.WarningAmber
                )
            }
            Text(
                text = locationLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (hasCoords) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onFindOnMaps)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        Icon(
                            Icons.Filled.Navigation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Find Stop",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyReportSectionCard(title: String, message: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                Icons.Filled.BarChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
