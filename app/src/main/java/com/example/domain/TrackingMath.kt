package com.example.domain

import com.example.data.local.GeofenceEntity
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class MapLatLng(val latitude: Double, val longitude: Double)

enum class VehicleSymbol(val label: String, val traccarCategory: String) {
    CAR("Car", "car"),
    MOTORCYCLE("Motorcycle", "motorcycle"),
    MINIVAN("Minivan", "van");

    companion object {
        fun fromCategory(category: String?): VehicleSymbol {
            return when (category?.trim()?.lowercase(Locale.ROOT)) {
                "motorcycle", "scooter", "bicycle", "bike" -> MOTORCYCLE
                "van", "minivan", "bus", "truck", "pickup", "camper" -> MINIVAN
                else -> CAR
            }
        }
    }
}

enum class MovementState(val label: String) {
    MOVING("Moving"),
    PARKED_UNDER_15M("Parked ≤ 15m"),
    PARKED_OVER_15M("Parked > 15m")
}

data class ParsedPolygonPoint(val lat: Double, val lng: Double)

sealed interface ParsedGeofenceArea {
    data class Circle(val centerLat: Double, val centerLng: Double, val radiusMeters: Double) : ParsedGeofenceArea
    data class Polygon(val points: List<ParsedPolygonPoint>) : ParsedGeofenceArea
}

object TrackingMath {
    const val FIFTEEN_MINUTES_MS = 15L * 60L * 1000L
    private const val MOVING_SPEED_KNOTS_THRESHOLD = 1.0
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun knotsToKmh(knots: Double): Double = knots * 1.852

    fun knotsToMph(knots: Double): Double = knots * 1.15078

    fun isMoving(speedKnots: Double, motionAttr: Boolean?): Boolean {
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
        val parkedDuration = (referenceTimeMs - effectiveParkedSince).coerceAtLeast(0L)
        return if (parkedDuration <= FIFTEEN_MINUTES_MS) {
            MovementState.PARKED_UNDER_15M
        } else {
            MovementState.PARKED_OVER_15M
        }
    }

    fun formatDurationShort(durationMs: Long): String {
        val totalMinutes = (durationMs / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            totalMinutes < 1L -> "<1m"
            hours == 0L -> "${minutes}m"
            hours < 24L -> "${hours}h ${minutes}m"
            else -> "${hours / 24L}d ${hours % 24L}h"
        }
    }

    fun haversineDistanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun isPointInsideGeofence(lat: Double, lng: Double, geofence: GeofenceEntity): Boolean {
        val polygonJson = geofence.polygonPointsJson
        if (!polygonJson.isNullOrBlank()) {
            val pts = deserializePolygonPoints(polygonJson)
            if (pts.size >= 3) {
                return isPointInPolygon(lat, lng, pts)
            }
        }
        val dist = haversineDistanceMeters(lat, lng, geofence.centerLat, geofence.centerLng)
        return dist <= geofence.radiusMeters
    }

    fun isPointInPolygon(lat: Double, lng: Double, polygon: List<ParsedPolygonPoint>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val xi = polygon[i].lat
            val yi = polygon[i].lng
            val xj = polygon[j].lat
            val yj = polygon[j].lng
            val intersect = ((yi > lng) != (yj > lng)) &&
                (lat < (xj - xi) * (lng - yi) / ((yj - yi).takeIf { it != 0.0 } ?: 1e-12) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    fun formatCircleWkt(lat: Double, lng: Double, radiusMeters: Double): String {
        return String.format(Locale.US, "CIRCLE (%.6f %.6f, %.1f)", lat, lng, radiusMeters)
    }

    fun parseWktGeofence(wkt: String): ParsedGeofenceArea? {
        val trimmed = wkt.trim()
        if (trimmed.startsWith("CIRCLE", ignoreCase = true)) {
            val inner = trimmed.substringAfter('(', "").substringBeforeLast(')', "")
            val parts = inner.split(',')
            if (parts.size == 2) {
                val coords = parts[0].trim().split(Regex("\\s+"))
                val radius = parts[1].trim().toDoubleOrNull()
                if (coords.size >= 2 && radius != null) {
                    val lat = coords[0].toDoubleOrNull()
                    val lng = coords[1].toDoubleOrNull()
                    if (lat != null && lng != null) {
                        return ParsedGeofenceArea.Circle(lat, lng, radius)
                    }
                }
            }
        } else if (trimmed.startsWith("POLYGON", ignoreCase = true)) {
            val inner = trimmed.substringAfter("((").substringBeforeLast("))")
            val pts = inner.split(',').mapNotNull { pair ->
                val nums = pair.trim().split(Regex("\\s+"))
                if (nums.size >= 2) {
                    val lat = nums[0].toDoubleOrNull()
                    val lng = nums[1].toDoubleOrNull()
                    if (lat != null && lng != null) ParsedPolygonPoint(lat, lng) else null
                } else null
            }
            if (pts.size >= 3) {
                return ParsedGeofenceArea.Polygon(pts)
            }
        }
        return null
    }

    fun serializePolygonPoints(points: List<ParsedPolygonPoint>): String {
        return points.joinToString(";") { "${it.lat},${it.lng}" }
    }

    fun deserializePolygonPoints(raw: String): List<ParsedPolygonPoint> {
        return raw.split(';').mapNotNull { entry ->
            val parts = entry.split(',')
            if (parts.size == 2) {
                val lat = parts[0].toDoubleOrNull()
                val lng = parts[1].toDoubleOrNull()
                if (lat != null && lng != null) ParsedPolygonPoint(lat, lng) else null
            } else null
        }
    }

    fun parseIsoTimestamp(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(iso.trim())
                if (parsed != null) return parsed.time
            } catch (_: ParseException) {
            }
        }
        return null
    }

    fun formatIsoUtc(timestampMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(timestampMs))
    }

    private val eastAfricaTimeZone: TimeZone
        get() = TimeZone.getTimeZone("Africa/Nairobi")

    fun formatLocalTime(timestampMs: Long): String {
        val sdf = SimpleDateFormat("MMM dd, h:mm:ss a 'EAT'", Locale.US).apply {
            timeZone = eastAfricaTimeZone
        }
        return sdf.format(Date(timestampMs))
    }

    fun formatShortClock(timestampMs: Long): String {
        val sdf = SimpleDateFormat("h:mm:ss a 'EAT'", Locale.US).apply {
            timeZone = eastAfricaTimeZone
        }
        return sdf.format(Date(timestampMs))
    }
}
