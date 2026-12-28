package com.kylecorry.trail_sense.plugin.weather.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import com.kylecorry.andromeda.net.HttpClient
import com.kylecorry.trail_sense.plugin.weather.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

class NationalWeatherServiceWMSClient(context: Context) {

    private val client = HttpClient()
    private val cacheDirectory = context.applicationContext.cacheDir
    private val caches = ConcurrentHashMap<WebMapServiceLayer, TileCache>()
    private val retryTimes = ConcurrentHashMap<String, Long>()

    /**
     * Gets the PNG for a tile, or null if there's nothing to show there
     * @throws IOException if the tile could not be retrieved
     */
    suspend fun getTile(layer: WebMapServiceLayer, tile: Tile): ByteArray? =
        withContext(Dispatchers.IO) {
            if (layer.coverage?.none { tile.intersects(it) } == true) {
                return@withContext null
            }

            val source = tile.getAncestor(layer.maxSourceZoom ?: tile.z)
            val bytes = getSourceTile(layer, source)
            when {
                bytes.isEmpty() -> null
                source == tile -> bytes
                else -> upscale(bytes, source, tile)
            }
        }

    /** An empty array means the tile is completely transparent */
    private suspend fun getSourceTile(layer: WebMapServiceLayer, tile: Tile): ByteArray {
        val cache = caches.getOrPut(layer) {
            TileCache(
                File(cacheDirectory, layer.cacheDir),
                // Expire early so the tile is stale by the time Trail Sense refreshes it
                Duration.ofMillis(layer.refreshInterval) - EXPIRATION_MARGIN,
                MAX_CACHE_SIZE
            )
        }
        val key = "${tile.z}-${tile.x}-${tile.y}.png"
        cache.get(key)?.let { return it }

        val bytes = fetch(layer, tile)
        val payload = if (isTransparent(bytes)) ByteArray(0) else bytes
        cache.put(key, payload)
        return payload
    }

    private suspend fun fetch(layer: WebMapServiceLayer, tile: Tile): ByteArray {
        // Give a struggling server (or a phone without a connection) a break
        if (SystemClock.elapsedRealtime() < (retryTimes[layer.baseUrl] ?: 0)) {
            throw IOException("Waiting before trying ${layer.baseUrl} again")
        }

        try {
            val response = client.send(
                buildUrl(layer, tile),
                headers = mapOf("User-Agent" to USER_AGENT),
                readTimeout = TIMEOUT,
                connectTimeout = TIMEOUT
            )

            // WMS errors are returned as XML with a successful status code
            val isImage = response.headers.any { (name, values) ->
                name.equals("Content-Type", ignoreCase = true) &&
                        values.any { it.startsWith("image/") }
            }
            if (!response.isSuccessful() || !isImage) {
                throw IOException("Invalid response from ${layer.baseUrl}")
            }
            return response.content ?: throw IOException("Empty response from ${layer.baseUrl}")
        } catch (e: IOException) {
            retryTimes[layer.baseUrl] = SystemClock.elapsedRealtime() + RETRY_DELAY.toMillis()
            Log.w(TAG, "Unable to load tile for ${layer.wmsLayer}", e)
            throw e
        }
    }

    private fun buildUrl(layer: WebMapServiceLayer, tile: Tile): String {
        val params = mapOf(
            "service" to "WMS",
            "version" to "1.1.1",
            "request" to "GetMap",
            "layers" to layer.wmsLayer,
            "styles" to "",
            "format" to "image/png",
            "transparent" to "true",
            "srs" to "EPSG:3857",
            "width" to TILE_SIZE.toString(),
            "height" to TILE_SIZE.toString(),
            "bbox" to tile.getMercatorBoundingBox()
        )

        return layer.baseUrl + "?" + params.entries.joinToString("&") { (key, value) ->
            "$key=${URLEncoder.encode(value, Charsets.UTF_8.name())}"
        }
    }

    private fun upscale(bytes: ByteArray, source: Tile, tile: Tile): ByteArray? {
        val sourceBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val scale = 1 shl (tile.z - source.z)
        val matrix = Matrix().apply {
            setTranslate(
                -(tile.x - source.x * scale) * TILE_SIZE / scale.toFloat(),
                -(tile.y - source.y * scale) * TILE_SIZE / scale.toFloat()
            )
            postScale(scale.toFloat(), scale.toFloat())
        }
        val bitmap = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
        try {
            // No paint, so pixels are not blended and the data keeps its original colors
            Canvas(bitmap).drawBitmap(sourceBitmap, matrix, null)
            if (bitmap.isTransparent()) {
                return null
            }
            return ByteArrayOutputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                it.toByteArray()
            }
        } finally {
            bitmap.recycle()
            sourceBitmap.recycle()
        }
    }

    private fun isTransparent(bytes: ByteArray): Boolean {
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IOException("Response is not a valid image")
        return try {
            bitmap.isTransparent()
        } finally {
            bitmap.recycle()
        }
    }

    private fun Bitmap.isTransparent(): Boolean {
        if (!hasAlpha()) {
            return false
        }
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        return pixels.all { it ushr 24 == 0 }
    }

    private companion object {
        const val TAG = "WMSClient"
        const val TILE_SIZE = 256
        const val MAX_CACHE_SIZE = 512
        const val USER_AGENT = "TrailSenseWeatherPlugin/${BuildConfig.VERSION_NAME}"
        val TIMEOUT: Duration = Duration.ofSeconds(10)
        val RETRY_DELAY: Duration = Duration.ofSeconds(10)
        val EXPIRATION_MARGIN: Duration = Duration.ofSeconds(30)
    }
}
