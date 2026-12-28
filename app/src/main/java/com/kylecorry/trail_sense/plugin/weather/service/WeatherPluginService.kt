package com.kylecorry.trail_sense.plugin.weather.service

import com.kylecorry.andromeda.ipc.server.InterprocessCommunicationRouter
import com.kylecorry.andromeda.ipc.server.InterprocessCommunicationService
import com.kylecorry.andromeda.json.fromJson
import com.kylecorry.trail_sense.plugin.weather.models.MapTileLayerRequest
import com.kylecorry.trail_sense.plugin.weather.models.RegistrationFeaturesResponse
import com.kylecorry.trail_sense.plugin.weather.models.RegistrationMapLayerAttributionResponse
import com.kylecorry.trail_sense.plugin.weather.models.RegistrationMapLayerResponse
import com.kylecorry.trail_sense.plugin.weather.models.RegistrationResponse
import java.io.IOException

class WeatherPluginService : InterprocessCommunicationService() {

    private val nwsTileClient by lazy { NationalWeatherServiceWMSClient(this) }

    override val router: InterprocessCommunicationRouter by lazy {
        InterprocessCommunicationRouter(
            buildMap {
                put("/registration") { _, _ ->
                    success(
                        RegistrationResponse(
                            RegistrationFeaturesResponse(
                                mapLayers = Layers.tiles.map { it.toRegistrationResponse() }
                            )
                        )
                    )
                }

                Layers.tiles.forEach { layer ->
                    put(layer.endpoint) { _, request ->
                        // An uncaught exception here would crash the plugin and leave Trail Sense waiting
                        val tile = runCatching { request.payload?.fromJson<MapTileLayerRequest>() }
                            .getOrNull()
                            ?.let { Tile(it.x, it.y, it.z) }
                            ?.takeIf { it.isValid() }

                        if (tile == null) {
                            badRequest()
                        } else {
                            try {
                                success(nwsTileClient.getTile(layer, tile))
                            } catch (_: IOException) {
                                unavailable()
                            }
                        }
                    }
                }
            }
        )
    }

    private fun WebMapServiceLayer.toRegistrationResponse(): RegistrationMapLayerResponse {
        return RegistrationMapLayerResponse(
            endpoint = endpoint,
            name = name,
            layerType = "tile",
            attribution = RegistrationMapLayerAttributionResponse(
                attribution = attribution
            ),
            description = description,
            minZoomLevel = 0,
            refreshInterval = refreshInterval
        )
    }
}

private object Layers {
    val tiles = listOf(
        WebMapServiceLayer(
            endpoint = "/tiles/nws-radar",
            name = "NWS Weather Radar",
            wmsLayer = "base_reflectivity_mosaic",
            description = "Latest US base reflectivity radar mosaic.",
            cacheDir = "nws-radar",
            refreshInterval = 240_000L,
            baseUrl = "https://nowcoast.noaa.gov/geoserver/observations/weather_radar/ows",
            coverage = listOf(
                // Contiguous US
                GeographicBounds(-130.0, 20.0, -60.0, 55.0),
                // Alaska
                GeographicBounds(-176.0, 50.0, -126.0, 72.0),
                // Hawaii
                GeographicBounds(-164.0, 15.0, -151.0, 26.0),
                // Caribbean
                GeographicBounds(-90.0, 10.0, -60.0, 25.0),
                // Guam
                GeographicBounds(140.0, 9.0, 150.0, 18.0)
            ),
            // ~1 km radar data
            maxSourceZoom = 8
        ),
        WebMapServiceLayer(
            endpoint = "/tiles/lightning-density",
            name = "NWS Lightning Strike Density",
            wmsLayer = "lightning_detection:ldn_lightning_strike_density",
            description = "Latest US lightning strike density.",
            cacheDir = "lightning-density",
            refreshInterval = 900_000L,
            coverage = listOf(GeographicBounds(-180.0, -25.1, 180.0, 80.1)),
            // ~8 km grid
            maxSourceZoom = 6
        ),
        WebMapServiceLayer(
            endpoint = "/tiles/precipitation-amount",
            name = "NWS Precipitation Amounts",
            // QPF_00-06_hr
            wmsLayer = "13",
            description = "US precipitation amount forecast for the next 6 hours.",
            cacheDir = "precipitation-amount",
            refreshInterval = 3_600_000L,
            baseUrl = "https://mapservices.weather.noaa.gov/vector/services/precip/wpc_qpf/MapServer/WMSServer",
            attribution = "NOAA Weather Prediction Center",
            coverage = listOf(GeographicBounds(-132.1, 20.1, -59.0, 57.2))
        ),
        WebMapServiceLayer(
            endpoint = "/tiles/tropical-cyclones",
            name = "NWS Tropical Cyclones",
            wmsLayer = "tropical_cyclones:active_tropical_cyclones",
            description = "Latest US tropical cyclone forecast.",
            cacheDir = "tropical-cyclones",
            refreshInterval = 900_000L
        )
    )
}
