package com.kylecorry.trail_sense.plugin.weather.service

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh

/**
 * A Web Mercator (XYZ) map tile
 */
data class Tile(val x: Int, val y: Int, val z: Int) {

    private val tilesPerSide get() = 1 shl z

    fun isValid(): Boolean {
        return z in 0..MAX_ZOOM && x in 0 until tilesPerSide && y in 0 until tilesPerSide
    }

    fun getAncestor(zoom: Int): Tile {
        val levels = (z - zoom).coerceAtLeast(0)
        return Tile(x shr levels, y shr levels, z - levels)
    }

    /**
     * The bounds in EPSG:3857, formatted as a WMS bbox
     */
    fun getMercatorBoundingBox(): String {
        val size = 2 * MERCATOR_EXTENT / tilesPerSide
        val west = -MERCATOR_EXTENT + x * size
        val north = MERCATOR_EXTENT - y * size
        return "$west,${north - size},${west + size},$north"
    }

    fun intersects(area: GeographicBounds): Boolean {
        return getLongitude(x) < area.east &&
                getLongitude(x + 1) > area.west &&
                getLatitude(y + 1) < area.north &&
                getLatitude(y) > area.south
    }

    private fun getLongitude(column: Int): Double {
        return column / tilesPerSide.toDouble() * 360.0 - 180.0
    }

    private fun getLatitude(row: Int): Double {
        return Math.toDegrees(atan(sinh(PI * (1 - 2.0 * row / tilesPerSide))))
    }

    private companion object {
        const val MAX_ZOOM = 20
        const val MERCATOR_EXTENT = 20037508.342789244
    }
}

data class GeographicBounds(
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double
)
