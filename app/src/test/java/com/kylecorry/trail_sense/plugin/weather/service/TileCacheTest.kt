package com.kylecorry.trail_sense.plugin.weather.service

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.Duration

class TileCacheTest {

    @TempDir
    lateinit var folder: File

    private var time = 1_000_000L

    private fun cache(maxEntries: Int = 10): TileCache {
        return TileCache(folder, Duration.ofSeconds(60), maxEntries) { time }
    }

    @Test
    fun readingDoesNotExtendExpiration() {
        val cache = cache()
        cache.put("a", byteArrayOf(1))

        time += 40_000
        assertArrayEquals(byteArrayOf(1), cache.get("a"))

        time += 40_000
        assertNull(cache.get("a"))
    }

    @Test
    fun removesOldestEntries() {
        val cache = cache(maxEntries = 2)
        listOf("a", "b", "c").forEach {
            cache.put(it, byteArrayOf(1))
            time += 1000
        }

        assertNull(cache.get("a"))
        assertArrayEquals(byteArrayOf(1), cache.get("b"))
        assertArrayEquals(byteArrayOf(1), cache.get("c"))
    }
}
