package com.example.domain

import com.example.data.local.GeofenceEntity
import com.example.model.MovementState
import com.example.model.ParsedGeofenceArea
import com.example.model.ParsedPolygonPoint
import com.example.model.ReportRangePreset
import com.example.model.VehicleSymbol
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

object TrackingMath {
    const val FIFTEEN_MINUTES_MS = 15L * 60L * 1000L
    private const val MOVING_SPEED_KNOTS_THRESHOLD = 1.0
    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private val EAT_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Africa/Nairobi")
    private val UTC_TIME_ZONE: TimeZone = TimeZone.getTimeZone("UTC")

    fun vehicleSymbolFromCategory(category: String?): VehicleSymbol {
        val normalized = category?.trim()?.lowercase(Locale.ROOT)
        return when (normalized) {
            "motorcycle", "scooter", "bicycle", "bike" -> VehicleSymbol.MOTORCYCLE
            "van", "minivan", "bus", "truck", "pickup", "camper" -> VehicleSymbol.MINIVAN
            else -> VehicleSymbol.CAR
        }
    }

    fun knotsToKmh(knots: Double): Double = knots * 1.852

    fun knotsToMph(knots: Double): Double = knots * 1.15078

    fun isMoving(speedKnots: Double, motionAttr: Boolean? = null): Boolean {
        return speedKnots > MOVING_SPEED_KNOTS_THRESHOLD || (motionAttr == true && speedKnots > 0.35)
    }

    fun computeMovementState(
        speedKnots: Double,
        motionAttr: Boolean?,
        parkedSinceMs: Long?,
        referenceTimeMs: Long = System.currentTimeMillis()
    ): MovementState {
        if (isMoving(speedKnots, motionAttr)) {
            return MovementState.MOVING
        }
        val effectiveParkedSince = parkedSinceMs ?: referenceTimeMs
        val parkedDuration = max(0L, referenceTimeMs - effectiveParkedSince)
        return if (parkedDuration <= FIFTEEN_MINUTES_MS) {
            MovementState.PARKED_UNDER_15M
        } else {
            MovementState.PARKED_OVER_15M
        }
    }

    fun formatDurationShort(durationMs: Long): String {
        val totalMinutes = max(0L, durationMs / 60_000L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            totalMinutes < 1L -> "<1m"
            hours == 0L -> "${minutes}m"
            hours < 24L -> "${hours}h ${minutes}m"
            else -> "${hours / 24L}d ${hours % 24L}h"
        }
    }

    fun haversineDistanceMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2.0) * sin(dLng / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun isPointInPolygon(lat: Double, lng: Double, polygon: List<ParsedPolygonPoint>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val xi = polygon[i].lat
            val yi = polygon[i].lng
            val xj = polygon[j].lat
            val yj = polygon[j].lng
            val denom = if (yj - yi != 0.0) yj - yi else 1e-12
            val intersect = ((yi > lng) != (yj > lng)) && (lat < ((xj - xi) * (lng - yi)) / denom + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    fun deserializePolygonPoints(raw: String): List<ParsedPolygonPoint> {
        return raw.split(";").mapNotNull { entry ->
            val parts = entry.split(",")
            if (parts.size != 2) return@mapNotNull null
            val lat = parts[0].toDoubleOrNull()
            val lng = parts[1].toDoubleOrNull()
            if (lat == null || lng == null || !lat.isFinite() || !lng.isFinite()) null
            else ParsedPolygonPoint(lat, lng)
        }
    }

    fun serializePolygonPoints(points: List<ParsedPolygonPoint>): String {
        return points.joinToString(";") { "${it.lat},${it.lng}" }
    }

    fun isPointInsideGeofence(lat: Double, lng: Double, geofence: GeofenceEntity): Boolean {
        if (!geofence.polygonPointsJson.isNullOrBlank()) {
            val pts = deserializePolygonPoints(geofence.polygonPointsJson)
            if (pts.size >= 3) {
                return isPointInPolygon(lat, lng, pts)
            }
        }
        val dist = haversineDistanceMeters(lat, lng, geofence.centerLat, geofence.centerLng)
        return dist <= geofence.radiusMeters
    }

    fun formatCircleWkt(lat: Double, lng: Double, radiusMeters: Double): String {
        return String.format(Locale.US, "CIRCLE (%.6f %.6f, %.1f)", lat, lng, radiusMeters)
    }

    fun parseWktGeofence(wkt: String): ParsedGeofenceArea? {
        val trimmed = wkt.trim()
        if (trimmed.startsWith("CIRCLE", ignoreCase = true)) {
            val open = trimmed.indexOf('(')
            val close = trimmed.lastIndexOf(')')
            if (open < 0 || close <= open) return null
            val inner = trimmed.substring(open + 1, close)
            val parts = inner.split(',')
            if (parts.size != 2) return null
            val coords = parts[0].trim().split(Regex("\\s+"))
            val radius = parts[1].trim().toDoubleOrNull() ?: return null
            if (coords.size >= 2 && radius.isFinite()) {
                val lat = coords[0].toDoubleOrNull()
                val lng = coords[1].toDoubleOrNull()
                if (lat != null && lng != null && lat.isFinite() && lng.isFinite()) {
                    return ParsedGeofenceArea.Circle(lat, lng, radius)
                }
            }
        } else if (trimmed.startsWith("POLYGON", ignoreCase = true)) {
            val open = trimmed.indexOf("((")
            val close = trimmed.lastIndexOf("))")
            if (open < 0 || close <= open) return null
            val inner = trimmed.substring(open + 2, close)
            val pts = mutableListOf<ParsedPolygonPoint>()
            for (pair in inner.split(',')) {
                val nums = pair.trim().split(Regex("\\s+"))
                if (nums.size >= 2) {
                    val lat = nums[0].toDoubleOrNull()
                    val lng = nums[1].toDoubleOrNull()
                    if (lat != null && lng != null && lat.isFinite() && lng.isFinite()) {
                        pts.add(ParsedPolygonPoint(lat, lng))
                    }
                }
            }
            if (pts.size >= 3) {
                return ParsedGeofenceArea.Polygon(pts)
            }
        }
        return null
    }

    fun parseIsoTimestamp(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val trimmed = iso.trim()
        val normalized = if (trimmed.contains('T')) trimmed else trimmed.replace(' ', 'T') + "Z"
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = UTC_TIME_ZONE
                }
                val date = sdf.parse(normalized)
                if (date != null) return date.time
            } catch (_: Exception) {
                // Try next pattern
            }
        }
        return null
    }

    fun formatIsoUtc(timestampMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = UTC_TIME_ZONE
        }
        return sdf.format(Date(timestampMs))
    }

    fun formatLocalTime(timestampMs: Long): String {
        val sdf = SimpleDateFormat("MMM dd, h:mm:ss a", Locale.US).apply {
            timeZone = EAT_TIME_ZONE
        }
        return "${sdf.format(Date(timestampMs))} EAT"
    }

    fun formatShortClock(timestampMs: Long): String {
        val sdf = SimpleDateFormat("h:mm:ss a", Locale.US).apply {
            timeZone = EAT_TIME_ZONE
        }
        return "${sdf.format(Date(timestampMs))} EAT"
    }

    fun reportRangeToTimeWindow(
        preset: ReportRangePreset,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Long, Long> {
        val cal = Calendar.getInstance(EAT_TIME_ZONE, Locale.US).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfTodayEatUtcMs = cal.timeInMillis
        return when (preset) {
            ReportRangePreset.TODAY -> startOfTodayEatUtcMs to nowMs
            ReportRangePreset.YESTERDAY ->
                (startOfTodayEatUtcMs - 24L * 3_600_000L) to (startOfTodayEatUtcMs - 1L)
            ReportRangePreset.LAST_7D -> (nowMs - 7L * 24L * 3_600_000L) to nowMs
            ReportRangePreset.LAST_30D -> (nowMs - 30L * 24L * 3_600_000L) to nowMs
        }
    }
}
