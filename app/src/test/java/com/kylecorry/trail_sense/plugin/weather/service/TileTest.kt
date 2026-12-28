package com.kylecorry.trail_sense.plugin.weather.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TileTest {

    @Test
    fun getsMercatorBoundingBox() {
        assertEquals(
            "-2.0037508342789244E7,-2.0037508342789244E7,2.0037508342789244E7,2.0037508342789244E7",
            Tile(0, 0, 0).getMercatorBoundingBox()
        )
        assertEquals("0.0,-2.0037508342789244E7,2.0037508342789244E7,0.0", Tile(1, 1, 1).getMercatorBoundingBox())
    }

    @Test
    fun getsAncestor() {
        assertEquals(Tile(75, 96, 8), Tile(300, 385, 10).getAncestor(8))
        assertEquals(Tile(3, 2, 4), Tile(3, 2, 4).getAncestor(8))
    }

    @Test
    fun checksIntersection() {
        val unitedStates = GeographicBounds(-130.0, 20.0, -60.0, 55.0)
        assertTrue(Tile(0, 0, 0).intersects(unitedStates))
        // New York
        assertTrue(Tile(75, 96, 8).intersects(unitedStates))
        // London
        assertFalse(Tile(127, 85, 8).intersects(unitedStates))
    }

    @Test
    fun checksValidity() {
        assertTrue(Tile(3, 3, 2).isValid())
        assertFalse(Tile(4, 0, 2).isValid())
        assertFalse(Tile(0, -1, 2).isValid())
        assertFalse(Tile(0, 0, 21).isValid())
    }
}
