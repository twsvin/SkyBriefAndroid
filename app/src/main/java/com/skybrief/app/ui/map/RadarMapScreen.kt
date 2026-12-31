package com.skybrief.app.ui.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skybrief.app.data.map.MapOverlayFrame
import com.skybrief.app.data.map.MapOverlayLayer
import com.skybrief.app.data.map.RainViewerParser
import com.skybrief.app.data.map.TileCoord
import com.skybrief.app.data.map.WebMercatorMath
import com.skybrief.app.ui.weather.GlassPanel
import com.skybrief.app.ui.weather.SkyAtmosphere
import com.skybrief.app.ui.weather.rememberReduceMotionEnabled
import kotlin.math.ln
import kotlin.math.roundToInt

@Composable
fun RadarMapScreen(
    viewModel: RadarMapViewModel,
    atmosphere: SkyAtmosphere,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val tileSizePx = with(density) { 196.dp.toPx() }
    val reduceMotion = rememberReduceMotionEnabled()

    // Always fetch latest RainViewer frames on entering the Radar Map tab
    LaunchedEffect(Unit) {
        viewModel.loadLatestCatalog()
    }

    // Pause animation cleanly when leaving the screen
    DisposableEffect(Unit) {
        onDispose { viewModel.pausePlayback() }
    }

    // Smooth crossfade progress whenever currentFrameIndex changes
    val crossfadeProgress = remember { Animatable(1f) }
    LaunchedEffect(state.currentFrameIndex, state.activeLayer) {
        if (reduceMotion || state.previousFrameIndex == state.currentFrameIndex) {
            crossfadeProgress.snapTo(1f)
        } else {
            crossfadeProgress.snapTo(0f)
            crossfadeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 320, easing = LinearEasing),
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFD0D5DA)),
    ) {
        // 1. Full-screen Interactive Slippy Map + RainViewer Crossfade Radar/Satellite Layer
        SlippyMapCanvas(
            state = state,
            tileSizePx = tileSizePx,
            crossfadeProgress = crossfadeProgress.value,
            accentColor = atmosphere.accent,
            getCachedTile = viewModel::getCachedTile,
            onViewportSized = { w, h -> viewModel.updateViewportMetrics(w, h, tileSizePx) },
            onTransformCamera = { lat, lon, zoom -> viewModel.updateCamera(lat, lon, zoom) },
            modifier = Modifier.fillMaxSize(),
        )

        // 2. Top Floating Header: Layer Switcher + Refresh + Attribution
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Layer selector pill (Satellite shown ONLY when RainViewer JSON provides satellite frames)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF0A1224).copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LayerChip(
                            label = "雷達圖",
                            selected = state.activeLayer == MapOverlayLayer.RADAR,
                            accentColor = atmosphere.accent,
                            onAccent = atmosphere.onAccent,
                            onClick = { viewModel.selectLayer(MapOverlayLayer.RADAR) },
                        )
                        if (state.hasSatellite) {
                            LayerChip(
                                label = "衛星雲圖",
                                selected = state.activeLayer == MapOverlayLayer.SATELLITE,
                                accentColor = atmosphere.accent,
                                onAccent = atmosphere.onAccent,
                                onClick = { viewModel.selectLayer(MapOverlayLayer.SATELLITE) },
                            )
                        }
                    }
                }

                // Refresh button
                MapFloatingIconButton(
                    accentColor = atmosphere.accent,
                    onClick = viewModel::loadLatestCatalog,
                ) {
                    if (state.isLoadingCatalog) {
                        CircularProgressIndicator(
                            color = atmosphere.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "重新載入氣象圖",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Always-visible attribution required by RainViewer, OpenStreetMap & Esri
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF0A1224).copy(alpha = 0.66f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            ) {
                Text(
                    text = "RainViewer · © OpenStreetMap contributors · © Esri",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        // 3. Right-side Floating Zoom & "返去我位置" Controls
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 14.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MapFloatingIconButton(
                accentColor = atmosphere.accent,
                onClick = { viewModel.zoomBy(1f) },
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "放大地圖",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            MapFloatingIconButton(
                accentColor = atmosphere.accent,
                onClick = { viewModel.zoomBy(-1f) },
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = "縮小地圖",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            MapFloatingIconButton(
                accentColor = atmosphere.accent,
                onClick = viewModel::recenterToUserOrHongKong,
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "返去我位置",
                    tint = atmosphere.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // 4. Offline / API Error Overlay Card (never crash, never blank!)
        if (state.errorMessage != null && state.activeFrames.isEmpty() && !state.isLoadingCatalog) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp),
            ) {
                GlassPanel(
                    cornerRadius = 24.dp,
                    contentPadding = 20.dp,
                    accentColor = atmosphere.accent,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(text = "🗺️", fontSize = 36.sp)
                        Text(
                            text = state.errorMessage ?: RadarMapViewModel.ERROR_LOAD_MAP,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "請檢查網絡連線後再試",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.80f),
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = viewModel::loadLatestCatalog,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = atmosphere.accent,
                                contentColor = atmosphere.onAccent,
                            ),
                        ) {
                            Text("重試", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 5. Bottom Floating Playback, Timeline & Opacity Panel (positioned cleanly above Bottom Nav Bar)
        if (state.activeFrames.isNotEmpty()) {
            RadarPlaybackControlPanel(
                state = state,
                accentColor = atmosphere.accent,
                onAccent = atmosphere.onAccent,
                onTogglePlay = viewModel::togglePlayPause,
                onScrubFrame = viewModel::scrubToFrame,
                onOpacityChange = viewModel::setOverlayOpacity,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, bottom = 84.dp),
            )
        }
    }
}

@Composable
private fun SlippyMapCanvas(
    state: RadarMapUiState,
    tileSizePx: Float,
    crossfadeProgress: Float,
    accentColor: Color,
    getCachedTile: (String) -> ImageBitmap?,
    onViewportSized: (Float, Float) -> Unit,
    onTransformCamera: (Double, Double, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestState by rememberUpdatedState(state)
    val latestTransform by rememberUpdatedState(onTransformCamera)

    Canvas(
        modifier = modifier
            .onSizeChanged { size ->
                onViewportSized(size.width.toFloat(), size.height.toFloat())
            }
            .pointerInput(tileSizePx) {
                detectTransformGestures { centroid, pan, zoomChange, _ ->
                    val cur = latestState
                    val oldZoom = cur.zoom
                    val zoomDelta = if (zoomChange > 0f && zoomChange != 1f) {
                        (ln(zoomChange.toDouble()) / ln(2.0)).toFloat()
                    } else {
                        0f
                    }
                    val newZoom = (oldZoom + zoomDelta).coerceIn(
                        RadarMapViewModel.MIN_ZOOM,
                        RadarMapViewModel.MAX_ZOOM,
                    )

                    val viewW = size.width.toFloat()
                    val viewH = size.height.toFloat()
                    val (oldCx, oldCy) = WebMercatorMath.latLonToWorldPx(
                        cur.centerLat,
                        cur.centerLon,
                        oldZoom,
                        tileSizePx,
                    )
                    // Keep the geographic point under pinch centroid fixed while zooming & panning
                    val focalOldWorldX = oldCx + (centroid.x - viewW / 2.0)
                    val focalOldWorldY = oldCy + (centroid.y - viewH / 2.0)
                    val (focalLat, focalLon) = WebMercatorMath.worldPxToLatLon(
                        focalOldWorldX,
                        focalOldWorldY,
                        oldZoom,
                        tileSizePx,
                    )
                    val (focalNewWorldX, focalNewWorldY) = WebMercatorMath.latLonToWorldPx(
                        focalLat,
                        focalLon,
                        newZoom,
                        tileSizePx,
                    )
                    val newCenterWorldX = focalNewWorldX - (centroid.x - viewW / 2.0) - pan.x
                    val newCenterWorldY = focalNewWorldY - (centroid.y - viewH / 2.0) - pan.y
                    val (newLat, newLon) = WebMercatorMath.worldPxToLatLon(
                        newCenterWorldX,
                        newCenterWorldY,
                        newZoom,
                        tileSizePx,
                    )
                    latestTransform(newLat, newLon, newZoom)
                }
            },
    ) {
        // Read tileRevision so Canvas redraws as tiles decode into cache
        @Suppress("UNUSED_VARIABLE")
        val rev = state.tileRevision

        // 1. Base Slippy Map Tiles (Minimalist Light Gray, no labels) with parent-tile fallback
        val baseFetchZoom = WebMercatorMath.selectBaseFetchZoom(state.zoom)
        val baseTiles = WebMercatorMath.computeVisibleTiles(
            centerLat = state.centerLat,
            centerLon = state.centerLon,
            mapZoom = state.zoom,
            fetchZoom = baseFetchZoom,
            viewportWidth = size.width,
            viewportHeight = size.height,
            tileSizePx = tileSizePx,
        )
        baseTiles.forEach { tile ->
            val url = RainViewerParser.buildBaseTileUrl(tile.coord.z, tile.coord.x, tile.coord.y)
            val bitmap = getCachedTile(url)
            val dstOffset = IntOffset(tile.screenLeft.roundToInt(), tile.screenTop.roundToInt())
            val dstSize = IntSize(
                (tile.screenSize + 1f).roundToInt().coerceAtLeast(1),
                (tile.screenSize + 1f).roundToInt().coerceAtLeast(1),
            )
            if (bitmap != null) {
                drawImage(
                    image = bitmap,
                    dstOffset = dstOffset,
                    dstSize = dstSize,
                    filterQuality = FilterQuality.Medium,
                )
            } else {
                drawParentFallbackTile(
                    coord = tile.coord,
                    dstOffset = dstOffset,
                    dstSize = dstSize,
                    getCachedTile = getCachedTile,
                )
            }
        }

        // 2. RainViewer Radar / Satellite Overlay Tiles with Overzoom (clamped to z=7) & Crossfade
        if (state.host.isNotBlank()) {
            val overlayFetchZoom = WebMercatorMath.selectOverlayFetchZoom(state.zoom)
            val overlayTiles = WebMercatorMath.computeVisibleTiles(
                centerLat = state.centerLat,
                centerLon = state.centerLon,
                mapZoom = state.zoom,
                fetchZoom = overlayFetchZoom,
                viewportWidth = size.width,
                viewportHeight = size.height,
                tileSizePx = tileSizePx,
            )

            val prevFrame = state.previousFrame
            val currFrame = state.currentFrame
            val opacity = state.overlayOpacity

            if (prevFrame != null && prevFrame != currFrame && crossfadeProgress < 0.99f) {
                drawOverlayFrame(
                    host = state.host,
                    frame = prevFrame,
                    tiles = overlayTiles,
                    alpha = (1f - crossfadeProgress) * opacity,
                    getCachedTile = getCachedTile,
                )
            }
            if (currFrame != null) {
                val currAlpha = if (prevFrame != null && prevFrame != currFrame) {
                    crossfadeProgress * opacity
                } else {
                    opacity
                }
                drawOverlayFrame(
                    host = state.host,
                    frame = currFrame,
                    tiles = overlayTiles,
                    alpha = currAlpha,
                    getCachedTile = getCachedTile,
                )
            }
        }

        // 3. Top Place/Road Labels Overlay rendered ABOVE radar so Hong Kong district & road names stay sharp
        baseTiles.forEach { tile ->
            val labelUrl = RainViewerParser.buildLabelsTileUrl(tile.coord.z, tile.coord.x, tile.coord.y)
            val labelBitmap = getCachedTile(labelUrl) ?: return@forEach
            val dstOffset = IntOffset(tile.screenLeft.roundToInt(), tile.screenTop.roundToInt())
            val dstSize = IntSize(
                (tile.screenSize + 1f).roundToInt().coerceAtLeast(1),
                (tile.screenSize + 1f).roundToInt().coerceAtLeast(1),
            )
            drawImage(
                image = labelBitmap,
                dstOffset = dstOffset,
                dstSize = dstSize,
                filterQuality = FilterQuality.Medium,
            )
        }

        // 4. User GPS Location Marker Dot
        val uLat = state.userLat
        val uLon = state.userLon
        if (uLat != null && uLon != null) {
            val (ux, uy) = WebMercatorMath.latLonToScreenOffset(
                lat = uLat,
                lon = uLon,
                centerLat = state.centerLat,
                centerLon = state.centerLon,
                zoom = state.zoom,
                viewportWidth = size.width,
                viewportHeight = size.height,
                tileSizePx = tileSizePx,
            )
            if (ux in -40f..(size.width + 40f) && uy in -40f..(size.height + 40f)) {
                val pos = Offset(ux, uy)
                drawCircle(color = Color(0xFF2563EB).copy(alpha = 0.24f), radius = 18.dp.toPx(), center = pos)
                drawCircle(color = Color.White, radius = 8.5.dp.toPx(), center = pos)
                drawCircle(color = Color(0xFF2563EB), radius = 5.5.dp.toPx(), center = pos)
                drawCircle(color = accentColor.copy(alpha = 0.45f), radius = 2.5.dp.toPx(), center = pos)
            }
        }
    }
}

private fun DrawScope.drawParentFallbackTile(
    coord: TileCoord,
    dstOffset: IntOffset,
    dstSize: IntSize,
    getCachedTile: (String) -> ImageBitmap?,
) {
    for (levelsUp in 1..3) {
        val parentZ = coord.z - levelsUp
        if (parentZ < 2) break
        val shift = levelsUp
        val parentX = coord.x shr shift
        val parentY = coord.y shr shift
        val parentUrl = RainViewerParser.buildBaseTileUrl(parentZ, parentX, parentY)
        val parentBitmap = getCachedTile(parentUrl) ?: continue

        val subDiv = 1 shl shift
        val subX = coord.x and (subDiv - 1)
        val subY = coord.y and (subDiv - 1)
        val srcW = (parentBitmap.width / subDiv).coerceAtLeast(1)
        val srcH = (parentBitmap.height / subDiv).coerceAtLeast(1)
        drawImage(
            image = parentBitmap,
            srcOffset = IntOffset(subX * srcW, subY * srcH),
            srcSize = IntSize(srcW, srcH),
            dstOffset = dstOffset,
            dstSize = dstSize,
            filterQuality = FilterQuality.Low,
        )
        return
    }
}

private fun DrawScope.drawOverlayFrame(
    host: String,
    frame: MapOverlayFrame,
    tiles: List<com.skybrief.app.data.map.VisibleTile>,
    alpha: Float,
    getCachedTile: (String) -> ImageBitmap?,
) {
    if (alpha <= 0.01f) return
    tiles.forEach { tile ->
        val url = RainViewerParser.buildOverlayTileUrl(host, frame, tile.coord.z, tile.coord.x, tile.coord.y)
        val bitmap = getCachedTile(url) ?: return@forEach
        drawImage(
            image = bitmap,
            dstOffset = IntOffset(tile.screenLeft.roundToInt(), tile.screenTop.roundToInt()),
            dstSize = IntSize(
                (tile.screenSize + 1f).roundToInt().coerceAtLeast(1),
                (tile.screenSize + 1f).roundToInt().coerceAtLeast(1),
            ),
            alpha = alpha.coerceIn(0f, 1f),
            filterQuality = FilterQuality.Medium,
        )
    }
}

@Composable
private fun RadarPlaybackControlPanel(
    state: RadarMapUiState,
    accentColor: Color,
    onAccent: Color,
    onTogglePlay: () -> Unit,
    onScrubFrame: (Int) -> Unit,
    onOpacityChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val frames = state.activeFrames
    val currentFrame = state.currentFrame ?: return
    val isLatestPast = state.activeLayer == MapOverlayLayer.RADAR &&
        state.currentFrameIndex == state.latestPastRadarIndex
    val hkTime = RainViewerParser.formatHongKongTime(currentFrame.timeEpochSec)
    val frameTag = RainViewerParser.formatFrameTag(currentFrame, isLatestPast)
    val firstTime = RainViewerParser.formatHongKongTime(frames.first().timeEpochSec)
    val lastTime = RainViewerParser.formatHongKongTime(frames.last().timeEpochSec)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0A1224).copy(alpha = 0.80f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Row 1: Play/Pause + HK Time + Tag + Opacity indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        onClick = onTogglePlay,
                        shape = CircleShape,
                        color = accentColor,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (state.isPreloading) {
                                CircularProgressIndicator(
                                    color = onAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (state.isPlaying) "暫停播放" else "播放雷達動畫",
                                    tint = onAccent,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "$hkTime HKT",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accentColor.copy(alpha = 0.24f),
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                            ) {
                                Text(
                                    text = frameTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            text = if (state.isPreloading) {
                                "正在預載動畫圖磚..."
                            } else {
                                "第 ${state.currentFrameIndex + 1} / ${frames.size} 格"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                }

                Text(
                    text = "縮放 ${String.format(java.util.Locale.US, "%.1f", state.zoom)}x",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }

            // Row 2: Frame Timeline Scrubber Slider
            if (frames.size > 1) {
                Slider(
                    value = state.currentFrameIndex.toFloat(),
                    onValueChange = { onScrubFrame(it.roundToInt()) },
                    valueRange = 0f..frames.lastIndex.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = accentColor,
                        activeTrackColor = accentColor,
                        inactiveTrackColor = Color.White.copy(alpha = 0.24f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = firstTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.68f),
                    )
                    Text(
                        text = lastTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.68f),
                    )
                }
            }

            // Row 3: Radar Opacity Slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Opacity,
                    contentDescription = "圖層透明度",
                    tint = Color.White.copy(alpha = 0.80f),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "透明度 ${(state.overlayOpacity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.width(74.dp),
                )
                Slider(
                    value = state.overlayOpacity,
                    onValueChange = onOpacityChange,
                    valueRange = 0.15f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White.copy(alpha = 0.80f),
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp),
                )
            }
        }
    }
}

@Composable
private fun LayerChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onAccent: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) accentColor else Color.Transparent,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) onAccent else Color.White.copy(alpha = 0.88f),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun MapFloatingIconButton(
    accentColor: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0xFF0A1224).copy(alpha = 0.76f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
        shadowElevation = 6.dp,
        modifier = Modifier.size(42.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}
