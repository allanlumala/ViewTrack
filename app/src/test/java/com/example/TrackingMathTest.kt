package com.example

import com.example.data.local.GeofenceEntity
import com.example.domain.MovementState
import com.example.domain.ParsedGeofenceArea
import com.example.domain.TrackingMath
import com.example.domain.VehicleSymbol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingMathTest {

    @Test
    fun movementState_greenWhenMoving() {
        val state = TrackingMath.computeMovementState(
            speedKnots = 12.5,
            motionAttr = true,
            parkedSinceMs = null,
            referenceTimeMs = 1_000_000L
        )
        assertEquals(MovementState.MOVING, state)
    }

    @Test
    fun movementState_yellowWhenParkedUpTo15Minutes() {
        val now = 2_000_000L
        val tenMinutesAgo = now - 10L * 60_000L
        val exactFifteenMinutesAgo = now - 15L * 60_000L

        assertEquals(
            MovementState.PARKED_UNDER_15M,
            TrackingMath.computeMovementState(0.0, false, tenMinutesAgo, now)
        )
        assertEquals(
            MovementState.PARKED_UNDER_15M,
            TrackingMath.computeMovementState(0.0, false, exactFifteenMinutesAgo, now)
        )
    }

    @Test
    fun movementState_redWhenParkedOver15Minutes() {
        val now = 3_000_000L
        val sixteenMinutesAgo = now - 16L * 60_000L

        assertEquals(
            MovementState.PARKED_OVER_15M,
            TrackingMath.computeMovementState(0.0, false, sixteenMinutesAgo, now)
        )
    }

    @Test
    fun vehicleSymbol_mapsCarMotorcycleMinivan() {
        assertEquals(VehicleSymbol.CAR, VehicleSymbol.fromCategory("car"))
        assertEquals(VehicleSymbol.MOTORCYCLE, VehicleSymbol.fromCategory("motorcycle"))
        assertEquals(VehicleSymbol.MINIVAN, VehicleSymbol.fromCategory("van"))
        assertEquals(VehicleSymbol.MINIVAN, VehicleSymbol.fromCategory("minivan"))
    }

    @Test
    fun geofenceWkt_parsesCircleAndEvaluatesContainment() {
        val wkt = TrackingMath.formatCircleWkt(37.7749, -122.4194, 500.0)
        val parsed = TrackingMath.parseWktGeofence(wkt) as ParsedGeofenceArea.Circle
        assertEquals(37.7749, parsed.centerLat, 0.0001)
        assertEquals(-122.4194, parsed.centerLng, 0.0001)
        assertEquals(500.0, parsed.radiusMeters, 0.1)

        val zone = GeofenceEntity(
            name = "SF Hub",
            areaWkt = wkt,
            centerLat = parsed.centerLat,
            centerLng = parsed.centerLng,
            radiusMeters = parsed.radiusMeters
        )
        assertTrue(TrackingMath.isPointInsideGeofence(37.7755, -122.4190, zone))
        assertFalse(TrackingMath.isPointInsideGeofence(37.8000, -122.4500, zone))
    }

    @Test
    fun isoTimestamp_parsesUtcFormats() {
        val parsed = TrackingMath.parseIsoTimestamp("2026-12-10T15:30:00Z")
        assertTrue(parsed != null && parsed > 0L)
    }

    @Test
    fun formatTime_uses12HourEastAfricaTime() {
        val utcMorningMs = TrackingMath.parseIsoTimestamp("2026-12-10T10:30:05Z")!!
        assertEquals("1:30:05 PM EAT", TrackingMath.formatShortClock(utcMorningMs))
        assertEquals("Dec 10, 1:30:05 PM EAT", TrackingMath.formatLocalTime(utcMorningMs))
    }
}
