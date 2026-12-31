package com.skybrief.app.data.map

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class RainViewerMapsDto(
    val version: String = "",
    val generated: Long = 0L,
    val host: String = "",
    val radar: RainViewerRadarDto? = null,
    val satellite: RainViewerSatelliteDto? = null,
)

@Serializable
data class RainViewerRadarDto(
    val past: List<RainViewerFrameDto> = emptyList(),
    val nowcast: List<RainViewerFrameDto> = emptyList(),
)

@Serializable
data class RainViewerSatelliteDto(
    val infrared: List<RainViewerFrameDto> = emptyList(),
)

@Serializable
data class RainViewerFrameDto(
    val time: Long = 0L,
    val path: String = "",
)

enum class MapOverlayLayer {
    RADAR,
    SATELLITE,
}

data class MapOverlayFrame(
    val timeEpochSec: Long,
    val path: String,
    val isNowcast: Boolean,
    val layer: MapOverlayLayer,
)

data class RainViewerCatalog(
    val host: String,
    val radarFrames: List<MapOverlayFrame>,
    val satelliteFrames: List<MapOverlayFrame>,
    val generatedEpochSec: Long,
) {
    val hasSatellite: Boolean
        get() = satelliteFrames.isNotEmpty()
}

object RainViewerParser {
    const val WEATHER_MAPS_API_URL = "https://api.rainviewer.com/public/weather-maps.json"
    const val MAX_NATIVE_OVERLAY_ZOOM = 7

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val hkZone: ZoneId = ZoneId.of("Asia/Hong_Kong")
    private val hkTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun parseCatalog(jsonBody: String): RainViewerCatalog? {
        val dto = runCatching { json.decodeFromString<RainViewerMapsDto>(jsonBody) }.getOrNull()
            ?: return null
        val host = dto.host.trim().trimEnd('/')
        if (host.isEmpty()) return null

        val pastRadar = dto.radar?.past.orEmpty()
            .filter { it.path.isNotBlank() && it.time > 0L }
            .map {
                MapOverlayFrame(
                    timeEpochSec = it.time,
                    path = it.path.trim(),
                    isNowcast = false,
                    layer = MapOverlayLayer.RADAR,
                )
            }
        val nowcastRadar = dto.radar?.nowcast.orEmpty()
            .filter { it.path.isNotBlank() && it.time > 0L }
            .map {
                MapOverlayFrame(
                    timeEpochSec = it.time,
                    path = it.path.trim(),
                    isNowcast = true,
                    layer = MapOverlayLayer.RADAR,
                )
            }
        val radarFrames = (pastRadar + nowcastRadar).sortedBy { it.timeEpochSec }

        val satelliteFrames = dto.satellite?.infrared.orEmpty()
            .filter { it.path.isNotBlank() && it.time > 0L }
            .map {
                MapOverlayFrame(
                    timeEpochSec = it.time,
                    path = it.path.trim(),
                    isNowcast = false,
                    layer = MapOverlayLayer.SATELLITE,
                )
            }
            .sortedBy { it.timeEpochSec }

        if (radarFrames.isEmpty() && satelliteFrames.isEmpty()) return null

        return RainViewerCatalog(
            host = host,
            radarFrames = radarFrames,
            satelliteFrames = satelliteFrames,
            generatedEpochSec = dto.generated,
        )
    }

    /**
     * Builds RainViewer tile URL using host + path + /256/{z}/{x}/{y}/{color}/{options}.png.
     * Zoom is automatically clamped to [MAX_NATIVE_OVERLAY_ZOOM] for overzoom support.
     */
    fun buildOverlayTileUrl(
        host: String,
        frame: MapOverlayFrame,
        zoom: Int,
        x: Int,
        y: Int,
    ): String {
        val cleanHost = host.trimEnd('/')
        val cleanPath = if (frame.path.startsWith("/")) frame.path else "/${frame.path}"
        val clampedZoom = zoom.coerceIn(0, MAX_NATIVE_OVERLAY_ZOOM)
        val colorScheme = if (frame.layer == MapOverlayLayer.RADAR) 2 else 0
        val options = if (frame.layer == MapOverlayLayer.RADAR) "1_1" else "0_0"
        return "$cleanHost$cleanPath/256/$clampedZoom/$x/$y/$colorScheme/$options.png"
    }

    /**
     * Builds minimalist light-gray base map tile URL (no labels, no API key required).
     * Uses Esri World Light Gray Base so radar echoes stand out clearly without visual clutter.
     */
    fun buildBaseTileUrl(zoom: Int, x: Int, y: Int): String {
        val clampedZoom = zoom.coerceIn(0, 16)
        return "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/$clampedZoom/$y/$x"
    }

    /**
     * Builds transparent top-layer place/road labels tile URL rendered ABOVE the radar overlay
     * so district and street names stay crisp even over heavy precipitation echoes.
     */
    fun buildLabelsTileUrl(zoom: Int, x: Int, y: Int): String {
        val clampedZoom = zoom.coerceIn(0, 16)
        return "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Reference/MapServer/tile/$clampedZoom/$y/$x"
    }

    fun formatHongKongTime(epochSec: Long): String {
        val zdt = Instant.ofEpochSecond(epochSec).atZone(hkZone)
        return zdt.format(hkTimeFormatter)
    }

    fun formatFrameTag(frame: MapOverlayFrame, isLatestPast: Boolean): String = when {
        frame.layer == MapOverlayLayer.SATELLITE -> "衛星"
        frame.isNowcast -> "預測"
        isLatestPast -> "實況"
        else -> "過去"
    }
}

data class TileCoord(
    val z: Int,
    val x: Int,
    val y: Int,
)

data class VisibleTile(
    val coord: TileCoord,
    val screenLeft: Float,
    val screenTop: Float,
    val screenSize: Float,
)

/**
 * Pure Web Mercator projection utilities supporting continuous floating-point zoom
 * and seamless overzoom when an overlay layer's max native zoom is lower than the map zoom.
 */
object WebMercatorMath {
    const val DEFAULT_HK_LAT = 22.32
    const val DEFAULT_HK_LON = 114.17
    const val MIN_LAT = -85.05112878
    const val MAX_LAT = 85.05112878

    fun clampLat(lat: Double): Double = lat.coerceIn(MIN_LAT, MAX_LAT)

    fun normalizeLon(lon: Double): Double {
        var normalized = ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
        if (normalized == -180.0 && lon > 0) normalized = 180.0
        return normalized
    }

    fun worldSizePx(zoom: Float, tileSizePx: Float = 256f): Double {
        return tileSizePx.toDouble() * 2.0.pow(zoom.toDouble())
    }

    fun latLonToWorldPx(
        lat: Double,
        lon: Double,
        zoom: Float,
        tileSizePx: Float = 256f,
    ): Pair<Double, Double> {
        val clampedLat = clampLat(lat)
        val normLon = normalizeLon(lon)
        val world = worldSizePx(zoom, tileSizePx)
        val x = (normLon + 180.0) / 360.0 * world
        val latRad = Math.toRadians(clampedLat)
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * world
        return x to y
    }

    fun worldPxToLatLon(
        worldX: Double,
        worldY: Double,
        zoom: Float,
        tileSizePx: Float = 256f,
    ): Pair<Double, Double> {
        val world = worldSizePx(zoom, tileSizePx)
        val lon = normalizeLon(worldX / world * 360.0 - 180.0)
        val n = PI - 2.0 * PI * (worldY / world).coerceIn(0.0, 1.0)
        val lat = clampLat(Math.toDegrees(atan(sinh(n))))
        return lat to lon
    }

    fun latLonToScreenOffset(
        lat: Double,
        lon: Double,
        centerLat: Double,
        centerLon: Double,
        zoom: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        tileSizePx: Float = 256f,
    ): Pair<Float, Float> {
        val (cx, cy) = latLonToWorldPx(centerLat, centerLon, zoom, tileSizePx)
        val (px, py) = latLonToWorldPx(lat, lon, zoom, tileSizePx)
        val world = worldSizePx(zoom, tileSizePx)
        var dx = px - cx
        if (dx > world / 2.0) dx -= world
        if (dx < -world / 2.0) dx += world
        val sx = (viewportWidth / 2f + dx).toFloat()
        val sy = (viewportHeight / 2f + (py - cy)).toFloat()
        return sx to sy
    }

    /**
     * Computes every tile at [fetchZoom] intersecting the viewport at continuous [mapZoom].
     * When [mapZoom] > [fetchZoom], each tile's [VisibleTile.screenSize] scales up by
     * 2^(mapZoom - fetchZoom), achieving crisp seamless overzoom with zero blank tiles.
     */
    fun computeVisibleTiles(
        centerLat: Double,
        centerLon: Double,
        mapZoom: Float,
        fetchZoom: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        tileSizePx: Float = 256f,
    ): List<VisibleTile> {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return emptyList()
        val safeFetchZoom = fetchZoom.coerceIn(0, 18)
        val tileCount = 1 shl safeFetchZoom
        val tileScreenSize = (tileSizePx.toDouble() * 2.0.pow((mapZoom - safeFetchZoom).toDouble())).toFloat()
        if (tileScreenSize <= 1f) return emptyList()

        val (cx, cy) = latLonToWorldPx(centerLat, centerLon, mapZoom, tileSizePx)
        val leftWorld = cx - viewportWidth / 2.0
        val rightWorld = cx + viewportWidth / 2.0
        val topWorld = cy - viewportHeight / 2.0
        val bottomWorld = cy + viewportHeight / 2.0

        val minTileX = floor(leftWorld / tileScreenSize).toInt()
        val maxTileX = floor(rightWorld / tileScreenSize).toInt()
        val minTileY = floor(topWorld / tileScreenSize).toInt().coerceIn(0, tileCount - 1)
        val maxTileY = floor(bottomWorld / tileScreenSize).toInt().coerceIn(0, tileCount - 1)

        val result = ArrayList<VisibleTile>((maxTileX - minTileX + 1) * (maxTileY - minTileY + 1))
        for (ty in minTileY..maxTileY) {
            val screenTop = (ty * tileScreenSize.toDouble() - topWorld).toFloat()
            for (rawTx in minTileX..maxTileX) {
                val wrappedTx = ((rawTx % tileCount) + tileCount) % tileCount
                val screenLeft = (rawTx * tileScreenSize.toDouble() - leftWorld).toFloat()
                result.add(
                    VisibleTile(
                        coord = TileCoord(z = safeFetchZoom, x = wrappedTx, y = ty),
                        screenLeft = screenLeft,
                        screenTop = screenTop,
                        screenSize = tileScreenSize,
                    )
                )
            }
        }
        return result
    }

    fun selectOverlayFetchZoom(mapZoom: Float): Int {
        return floor(mapZoom.toDouble()).toInt().coerceIn(2, RainViewerParser.MAX_NATIVE_OVERLAY_ZOOM)
    }

    fun selectBaseFetchZoom(mapZoom: Float): Int {
        return floor(mapZoom.toDouble()).toInt().coerceIn(2, 16)
    }
}
