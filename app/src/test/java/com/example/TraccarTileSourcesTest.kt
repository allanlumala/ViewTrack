package com.example

import com.example.data.local.TraccarConnectionConfig
import com.example.data.local.TraccarMapType
import com.example.ui.map.GOOGLE_MAP_ATTRIBUTION
import com.example.ui.map.TraccarTileSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex

class TraccarTileSourcesTest {

    @Test
    fun defaultMapType_isGoogleHybrid() {
        assertEquals(TraccarMapType.GOOGLE_HYBRID, TraccarConnectionConfig().mapType)
        assertTrue(TraccarMapType.entries.contains(TraccarMapType.GOOGLE_STREETS))
        assertTrue(TraccarMapType.entries.contains(TraccarMapType.GOOGLE_SATELLITE))
        assertTrue(TraccarMapType.entries.contains(TraccarMapType.GOOGLE_HYBRID))
        assertTrue(TraccarMapType.entries.contains(TraccarMapType.OSM))
        assertTrue(TraccarMapType.entries.contains(TraccarMapType.HYBRID))
    }

    @Test
    fun googleTileSources_matchExpectedSpecAndUrlFormat() {
        val sources = TraccarTileSources()
        val expectedBases = setOf(
            "https://mt0.google.com/vt/",
            "https://mt1.google.com/vt/",
            "https://mt2.google.com/vt/",
            "https://mt3.google.com/vt/"
        )
        val tileIndex = MapTileIndex.getTileIndex(12, 2415, 2048)

        val cases = listOf(
            TraccarMapType.GOOGLE_STREETS to "m",
            TraccarMapType.GOOGLE_SATELLITE to "s",
            TraccarMapType.GOOGLE_HYBRID to "y"
        )

        cases.forEach { (type, expectedLyrs) ->
            val src = when (type) {
                TraccarMapType.GOOGLE_STREETS -> sources.googleStreets
                TraccarMapType.GOOGLE_SATELLITE -> sources.googleSatellite
                TraccarMapType.GOOGLE_HYBRID -> sources.googleHybrid
                else -> error("Unexpected type")
            }

            assertEquals(src, sources.forType(type))
            assertEquals(0, src.minimumZoomLevel)
            assertEquals(20, src.maximumZoomLevel)
            assertEquals(256, src.tileSizePixels)
            assertEquals(".png", src.imageFilenameEnding())
            assertEquals("Map data © Google", GOOGLE_MAP_ATTRIBUTION)
            assertEquals("Map data © Google", src.copyrightNotice)

            val url = src.getTileURLString(tileIndex)
            val matchedBase = expectedBases.firstOrNull { url.startsWith(it) }
            assertTrue("URL $url did not start with expected mt0-mt3 base", matchedBase != null)
            assertEquals("${matchedBase}lyrs=$expectedLyrs&x=2415&y=2048&z=12", url)
        }

        assertEquals(TileSourceFactory.MAPNIK, sources.forType(TraccarMapType.OSM))
        assertEquals("EsriWorldImagery", sources.forType(TraccarMapType.HYBRID).name())
    }
}
