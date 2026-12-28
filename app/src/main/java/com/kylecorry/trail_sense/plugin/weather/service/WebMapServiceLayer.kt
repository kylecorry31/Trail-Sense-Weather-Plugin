package com.kylecorry.trail_sense.plugin.weather.service

data class WebMapServiceLayer(
    val endpoint: String,
    val name: String,
    val wmsLayer: String,
    val description: String,
    val cacheDir: String,
    val refreshInterval: Long,
    val baseUrl: String = "https://nowcoast.noaa.gov/geoserver/wms",
    val attribution: String = "NOAA nowCOAST",
    /** The areas the layer has data for, or null if it is global */
    val coverage: List<GeographicBounds>? = null,
    /** The zoom level past which the source data has no more detail, so tiles are upscaled locally */
    val maxSourceZoom: Int? = null
)
