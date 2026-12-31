package com.skybrief.app.ui.map

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.skybrief.app.data.map.MapOverlayFrame
import com.skybrief.app.data.map.MapOverlayLayer
import com.skybrief.app.data.map.RainViewerParser
import com.skybrief.app.data.map.WeatherMapDataSource
import com.skybrief.app.data.map.WebMercatorMath
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class RadarMapUiState(
    val centerLat: Double = WebMercatorMath.DEFAULT_HK_LAT,
    val centerLon: Double = WebMercatorMath.DEFAULT_HK_LON,
    val zoom: Float = 8.6f,
    val userLat: Double? = null,
    val userLon: Double? = null,
    val host: String = "",
    val radarFrames: List<MapOverlayFrame> = emptyList(),
    val satelliteFrames: List<MapOverlayFrame> = emptyList(),
    val activeLayer: MapOverlayLayer = MapOverlayLayer.RADAR,
    val currentFrameIndex: Int = 0,
    val previousFrameIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isPreloading: Boolean = false,
    val overlayOpacity: Float = RadarMapViewModel.DEFAULT_RADAR_OPACITY,
    val isLoadingCatalog: Boolean = true,
    val errorMessage: String? = null,
    val tileRevision: Long = 0L,
) {
    val hasSatellite: Boolean
        get() = satelliteFrames.isNotEmpty()

    val activeFrames: List<MapOverlayFrame>
        get() = if (activeLayer == MapOverlayLayer.SATELLITE && hasSatellite) {
            satelliteFrames
        } else {
            radarFrames
        }

    val currentFrame: MapOverlayFrame?
        get() = activeFrames.getOrNull(currentFrameIndex)

    val previousFrame: MapOverlayFrame?
        get() = activeFrames.getOrNull(previousFrameIndex)

    val latestPastRadarIndex: Int
        get() = radarFrames.indexOfLast { !it.isNowcast }.coerceAtLeast(0)
}

class RadarMapViewModel(
    private val dataSource: WeatherMapDataSource,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RadarMapUiState())
    val uiState: StateFlow<RadarMapUiState> = _uiState.asStateFlow()

    private var catalogJob: Job? = null
    private var playbackJob: Job? = null
    private var tileLoadJob: Job? = null
    private var viewportWidthPx: Float = 1080f
    private var viewportHeightPx: Float = 1600f
    private var tileSizePx: Float = 440f

    fun updateUserLocation(lat: Double?, lon: Double?) {
        _uiState.update { it.copy(userLat = lat, userLon = lon) }
    }

    fun updateViewportMetrics(widthPx: Float, heightPx: Float, tilePx: Float) {
        if (widthPx <= 0f || heightPx <= 0f) return
        val changed = kotlin.math.abs(widthPx - viewportWidthPx) > 4f ||
            kotlin.math.abs(heightPx - viewportHeightPx) > 4f ||
            kotlin.math.abs(tilePx - tileSizePx) > 2f
        viewportWidthPx = widthPx
        viewportHeightPx = heightPx
        tileSizePx = tilePx
        if (changed) {
            requestVisibleTiles()
        }
    }

    fun loadLatestCatalog() {
        catalogJob?.cancel()
        playbackJob?.cancel()
        catalogJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingCatalog = true,
                    isPlaying = false,
                    errorMessage = null,
                )
            }
            runCatching { dataSource.fetchCatalog() }
                .onSuccess { catalog ->
                    val currentLayer = _uiState.value.activeLayer
                    val resolvedLayer = if (currentLayer == MapOverlayLayer.SATELLITE && !catalog.hasSatellite) {
                        MapOverlayLayer.RADAR
                    } else {
                        currentLayer
                    }
                    val frames = if (resolvedLayer == MapOverlayLayer.SATELLITE) {
                        catalog.satelliteFrames
                    } else {
                        catalog.radarFrames
                    }
                    val initialIndex = frames.indexOfLast { !it.isNowcast }
                        .takeIf { it >= 0 }
                        ?: frames.lastIndex.coerceAtLeast(0)

                    _uiState.update {
                        it.copy(
                            host = catalog.host,
                            radarFrames = catalog.radarFrames,
                            satelliteFrames = catalog.satelliteFrames,
                            activeLayer = resolvedLayer,
                            currentFrameIndex = initialIndex,
                            previousFrameIndex = initialIndex,
                            isLoadingCatalog = false,
                            errorMessage = null,
                        )
                    }
                    requestVisibleTiles()
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            isLoadingCatalog = false,
                            isPlaying = false,
                            errorMessage = ERROR_LOAD_MAP,
                        )
                    }
                }
        }
    }

    fun selectLayer(layer: MapOverlayLayer) {
        val state = _uiState.value
        if (layer == MapOverlayLayer.SATELLITE && !state.hasSatellite) return
        if (layer == state.activeLayer) return
        playbackJob?.cancel()

        val nextFrames = if (layer == MapOverlayLayer.SATELLITE) state.satelliteFrames else state.radarFrames
        val targetIdx = nextFrames.indexOfLast { !it.isNowcast }
            .takeIf { it >= 0 }
            ?: nextFrames.lastIndex.coerceAtLeast(0)

        _uiState.update {
            it.copy(
                activeLayer = layer,
                currentFrameIndex = targetIdx,
                previousFrameIndex = targetIdx,
                isPlaying = false,
                isPreloading = false,
            )
        }
        requestVisibleTiles()
    }

    fun scrubToFrame(index: Int) {
        val frames = _uiState.value.activeFrames
        if (frames.isEmpty()) return
        val clamped = index.coerceIn(0, frames.lastIndex)
        if (clamped == _uiState.value.currentFrameIndex) return
        playbackJob?.cancel()
        _uiState.update {
            it.copy(
                previousFrameIndex = it.currentFrameIndex,
                currentFrameIndex = clamped,
                isPlaying = false,
                isPreloading = false,
            )
        }
        requestVisibleTiles()
    }

    fun setOverlayOpacity(opacity: Float) {
        _uiState.update { it.copy(overlayOpacity = opacity.coerceIn(0.10f, 1.0f)) }
    }

    fun updateCamera(centerLat: Double, centerLon: Double, zoom: Float) {
        val clampedLat = WebMercatorMath.clampLat(centerLat)
        val normLon = WebMercatorMath.normalizeLon(centerLon)
        val clampedZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        _uiState.update {
            it.copy(
                centerLat = clampedLat,
                centerLon = normLon,
                zoom = clampedZoom,
            )
        }
        requestVisibleTiles()
    }

    fun zoomBy(delta: Float) {
        val state = _uiState.value
        updateCamera(state.centerLat, state.centerLon, state.zoom + delta)
    }

    fun recenterToUserOrHongKong() {
        val state = _uiState.value
        val targetLat = state.userLat ?: WebMercatorMath.DEFAULT_HK_LAT
        val targetLon = state.userLon ?: WebMercatorMath.DEFAULT_HK_LON
        val targetZoom = if (state.userLat != null) 10.2f else 9.0f
        updateCamera(targetLat, targetLon, targetZoom)
    }

    fun togglePlayPause() {
        if (_uiState.value.isPlaying || _uiState.value.isPreloading) {
            pausePlayback()
            return
        }
        val state = _uiState.value
        val frames = state.activeFrames
        if (frames.size < 2 || state.host.isBlank()) return

        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            _uiState.update { it.copy(isPreloading = true) }

            // Preload visible overlay tiles across all animation frames before playback starts
            // so animation never stalls mid-loop waiting for network!
            val preloadUrls = buildAllFrameOverlayUrls(_uiState.value)
            dataSource.preloadTiles(preloadUrls)
            _uiState.update {
                it.copy(
                    isPreloading = false,
                    isPlaying = true,
                    tileRevision = it.tileRevision + 1L,
                )
            }

            while (isActive && _uiState.value.isPlaying) {
                val cur = _uiState.value
                val activeFrames = cur.activeFrames
                if (activeFrames.size < 2) break

                val nextIdx = (cur.currentFrameIndex + 1) % activeFrames.size
                // Ensure the upcoming frame + following frame are cached if camera moved during playback
                val lookaheadUrls = buildFrameOverlayUrls(cur, nextIdx) +
                    buildFrameOverlayUrls(cur, (nextIdx + 1) % activeFrames.size)
                dataSource.preloadTiles(lookaheadUrls)

                _uiState.update {
                    it.copy(
                        previousFrameIndex = it.currentFrameIndex,
                        currentFrameIndex = nextIdx,
                        tileRevision = it.tileRevision + 1L,
                    )
                }

                // Pause slightly longer on the last frame so loop feels natural
                delay(if (nextIdx == activeFrames.lastIndex) 1200L else FRAME_INTERVAL_MS)
            }
        }
    }

    fun pausePlayback() {
        playbackJob?.cancel()
        _uiState.update { it.copy(isPlaying = false, isPreloading = false) }
    }

    fun getCachedTile(url: String): ImageBitmap? = dataSource.getCachedTile(url)

    fun requestVisibleTiles() {
        val state = _uiState.value
        tileLoadJob?.cancel()
        tileLoadJob = viewModelScope.launch {
            val baseFetchZoom = WebMercatorMath.selectBaseFetchZoom(state.zoom)
            val baseTiles = WebMercatorMath.computeVisibleTiles(
                centerLat = state.centerLat,
                centerLon = state.centerLon,
                mapZoom = state.zoom,
                fetchZoom = baseFetchZoom,
                viewportWidth = viewportWidthPx,
                viewportHeight = viewportHeightPx,
                tileSizePx = tileSizePx,
            )
            val baseUrls = baseTiles.map { RainViewerParser.buildBaseTileUrl(it.coord.z, it.coord.x, it.coord.y) }
            val labelUrls = baseTiles.map { RainViewerParser.buildLabelsTileUrl(it.coord.z, it.coord.x, it.coord.y) }

            val curOverlayUrls = buildFrameOverlayUrls(state, state.currentFrameIndex)
            val adjacentIndices = buildList {
                val frames = state.activeFrames
                if (frames.size > 1) {
                    add((state.currentFrameIndex - 1 + frames.size) % frames.size)
                    add((state.currentFrameIndex + 1) % frames.size)
                    add((state.currentFrameIndex + 2) % frames.size)
                }
            }
            val adjacentUrls = adjacentIndices.flatMap { buildFrameOverlayUrls(state, it) }

            // Priority 1: visible base map + top place labels + current radar frame
            dataSource.preloadTiles(baseUrls + curOverlayUrls + labelUrls)
            _uiState.update { it.copy(tileRevision = it.tileRevision + 1L) }

            // Priority 2: pre-warm adjacent frames in background for instant scrubbing & smooth play
            if (adjacentUrls.isNotEmpty()) {
                dataSource.preloadTiles(adjacentUrls)
                _uiState.update { it.copy(tileRevision = it.tileRevision + 1L) }
            }
        }
    }

    private fun buildFrameOverlayUrls(state: RadarMapUiState, frameIndex: Int): List<String> {
        val frame = state.activeFrames.getOrNull(frameIndex) ?: return emptyList()
        if (state.host.isBlank()) return emptyList()
        val overlayZoom = WebMercatorMath.selectOverlayFetchZoom(state.zoom)
        val tiles = WebMercatorMath.computeVisibleTiles(
            centerLat = state.centerLat,
            centerLon = state.centerLon,
            mapZoom = state.zoom,
            fetchZoom = overlayZoom,
            viewportWidth = viewportWidthPx,
            viewportHeight = viewportHeightPx,
            tileSizePx = tileSizePx,
        )
        return tiles.map {
            RainViewerParser.buildOverlayTileUrl(state.host, frame, it.coord.z, it.coord.x, it.coord.y)
        }
    }

    private fun buildAllFrameOverlayUrls(state: RadarMapUiState): List<String> {
        if (state.host.isBlank() || state.activeFrames.isEmpty()) return emptyList()
        val overlayZoom = WebMercatorMath.selectOverlayFetchZoom(state.zoom)
        val tiles = WebMercatorMath.computeVisibleTiles(
            centerLat = state.centerLat,
            centerLon = state.centerLon,
            mapZoom = state.zoom,
            fetchZoom = overlayZoom,
            viewportWidth = viewportWidthPx,
            viewportHeight = viewportHeightPx,
            tileSizePx = tileSizePx,
        )
        return state.activeFrames.flatMap { frame ->
            tiles.map { tile ->
                RainViewerParser.buildOverlayTileUrl(state.host, frame, tile.coord.z, tile.coord.x, tile.coord.y)
            }
        }
    }

    companion object {
        const val MIN_ZOOM = 4.0f
        const val MAX_ZOOM = 14.0f
        const val DEFAULT_RADAR_OPACITY = 0.85f
        const val FRAME_INTERVAL_MS = 750L
        const val ERROR_LOAD_MAP = "暫時載入唔到氣象圖"

        fun factory(dataSource: WeatherMapDataSource): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RadarMapViewModel(dataSource) as T
                }
            }
    }
}
