package com.skybrief.app.ui.map

import androidx.compose.ui.graphics.ImageBitmap
import com.skybrief.app.data.map.MapOverlayLayer
import com.skybrief.app.data.map.RainViewerCatalog
import com.skybrief.app.data.map.RainViewerParser
import com.skybrief.app.data.map.WeatherMapDataSource
import com.skybrief.app.data.map.WebMercatorMath
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RadarMapTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val sampleRainViewerJsonNoSat = """
        {
          "version": "2.0",
          "generated": 1700000600,
          "host": "https://tilecache.rainviewer.com",
          "radar": {
            "past": [
              {"time": 1700000000, "path": "/v2/radar/aaa"},
              {"time": 1700000600, "path": "/v2/radar/bbb"}
            ],
            "nowcast": [
              {"time": 1700001200, "path": "/v2/radar/ccc"}
            ]
          },
          "satellite": {
            "infrared": []
          }
        }
    """.trimIndent()

    private val sampleRainViewerJsonWithSat = """
        {
          "version": "2.0",
          "generated": 1700000600,
          "host": "https://tilecache.rainviewer.com",
          "radar": {
            "past": [
              {"time": 1700000000, "path": "/v2/radar/aaa"}
            ],
            "nowcast": []
          },
          "satellite": {
            "infrared": [
              {"time": 1700000000, "path": "/v2/satellite/sat1"}
            ]
          }
        }
    """.trimIndent()

    @Test
    fun `rainviewer parser parses past, nowcast, satellite and builds clamped tile urls`() {
        val catalog = RainViewerParser.parseCatalog(sampleRainViewerJsonNoSat)
        assertNotNull(catalog)
        assertEquals("https://tilecache.rainviewer.com", catalog!!.host)
        assertEquals(3, catalog.radarFrames.size)
        assertFalse(catalog.hasSatellite)
        assertFalse(catalog.radarFrames[0].isNowcast)
        assertTrue(catalog.radarFrames[2].isNowcast)

        // Verify overzoom clamping: zoom 11 clamps to MAX_NATIVE_OVERLAY_ZOOM (7)
        val url = RainViewerParser.buildOverlayTileUrl(
            host = catalog.host,
            frame = catalog.radarFrames[1],
            zoom = 11,
            x = 104,
            y = 55,
        )
        assertEquals(
            "https://tilecache.rainviewer.com/v2/radar/bbb/256/7/104/55/2/1_1.png",
            url,
        )

        // Verify base & top-labels tile URLs use zero-key minimalist light-gray canvas (no CARTO watermark)
        val baseUrl = RainViewerParser.buildBaseTileUrl(zoom = 11, x = 1673, y = 894)
        val labelUrl = RainViewerParser.buildLabelsTileUrl(zoom = 11, x = 1673, y = 894)
        assertEquals(
            "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/11/894/1673",
            baseUrl,
        )
        assertEquals(
            "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Reference/MapServer/tile/11/894/1673",
            labelUrl,
        )
        assertFalse(baseUrl.contains("carto", ignoreCase = true))
        assertEquals(0.85f, RadarMapUiState().overlayOpacity, 0.001f)

        // Verify Hong Kong Time formatting (1700000000 UTC = 2023-11-14 22:13:20 UTC = 2023-11-15 06:13 HKT)
        assertEquals("06:13", RainViewerParser.formatHongKongTime(1700000000L))
    }

    @Test
    fun `web mercator projection round-trips Hong Kong and overzoom scales tiles cleanly`() {
        val (wx, wy) = WebMercatorMath.latLonToWorldPx(22.32, 114.17, zoom = 10.5f, tileSizePx = 256f)
        val (lat, lon) = WebMercatorMath.worldPxToLatLon(wx, wy, zoom = 10.5f, tileSizePx = 256f)
        assertEquals(22.32, lat, 0.0002)
        assertEquals(114.17, lon, 0.0002)

        val (sx, sy) = WebMercatorMath.latLonToScreenOffset(
            lat = 22.32,
            lon = 114.17,
            centerLat = 22.32,
            centerLon = 114.17,
            zoom = 10.5f,
            viewportWidth = 1080f,
            viewportHeight = 1920f,
        )
        assertEquals(540f, sx, 0.5f)
        assertEquals(960f, sy, 0.5f)

        // At zoom 11.5, radar fetch zoom clamps to 7 and tiles overzoom smoothly without gaps
        val overlayZ = WebMercatorMath.selectOverlayFetchZoom(11.5f)
        assertEquals(7, overlayZ)
        val visible = WebMercatorMath.computeVisibleTiles(
            centerLat = 22.32,
            centerLon = 114.17,
            mapZoom = 11.5f,
            fetchZoom = overlayZ,
            viewportWidth = 1080f,
            viewportHeight = 1920f,
            tileSizePx = 256f,
        )
        assertTrue("Overzoom must return covering z=7 tiles", visible.isNotEmpty())
        assertTrue("Overzoom tiles must all be z=7", visible.all { it.coord.z == 7 })
        assertTrue("Overzoom screenSize must scale up (>256px)", visible.first().screenSize > 256f)
    }

    @Test
    fun `viewmodel hides satellite when unavailable, scrubs frames, and recenter respects GPS fallback`() = runTest {
        val catalog = RainViewerParser.parseCatalog(sampleRainViewerJsonNoSat)!!
        val preloadedBatches = mutableListOf<List<String>>()
        val fakeDataSource = object : WeatherMapDataSource {
            override suspend fun fetchCatalog(): RainViewerCatalog = catalog
            override fun getCachedTile(url: String): ImageBitmap? = null
            override suspend fun loadTile(url: String): ImageBitmap? = null
            override suspend fun preloadTiles(urls: List<String>) {
                preloadedBatches.add(urls)
            }
        }

        val vm = RadarMapViewModel(fakeDataSource)
        vm.loadLatestCatalog()

        assertNull(vm.uiState.value.errorMessage)
        assertEquals(3, vm.uiState.value.radarFrames.size)
        assertFalse(vm.uiState.value.hasSatellite)
        // Defaults to latest past radar frame (index 1, before nowcast at index 2)
        assertEquals(1, vm.uiState.value.currentFrameIndex)

        // Attempting to select satellite when empty must keep RADAR active
        vm.selectLayer(MapOverlayLayer.SATELLITE)
        assertEquals(MapOverlayLayer.RADAR, vm.uiState.value.activeLayer)

        // Scrubbing to frame 2 updates previous & current index cleanly
        vm.scrubToFrame(2)
        assertEquals(1, vm.uiState.value.previousFrameIndex)
        assertEquals(2, vm.uiState.value.currentFrameIndex)

        // Recenter without GPS returns Hong Kong center
        vm.updateCamera(35.0, 139.0, 6.0f)
        vm.recenterToUserOrHongKong()
        assertEquals(WebMercatorMath.DEFAULT_HK_LAT, vm.uiState.value.centerLat, 0.001)
        assertEquals(WebMercatorMath.DEFAULT_HK_LON, vm.uiState.value.centerLon, 0.001)

        // Recenter with GPS jumps to user coordinates
        vm.updateUserLocation(22.3077, 114.2597)
        vm.recenterToUserOrHongKong()
        assertEquals(22.3077, vm.uiState.value.centerLat, 0.001)
        assertEquals(114.2597, vm.uiState.value.centerLon, 0.001)
        assertTrue("Expected visible tiles to be preloaded", preloadedBatches.isNotEmpty())
    }

    @Test
    fun `viewmodel switches to satellite when frames exist and handles offline errors gracefully`() = runTest {
        var shouldFail = true
        val catalogWithSat = RainViewerParser.parseCatalog(sampleRainViewerJsonWithSat)!!
        val fakeDataSource = object : WeatherMapDataSource {
            override suspend fun fetchCatalog(): RainViewerCatalog {
                if (shouldFail) throw IOException("Offline")
                return catalogWithSat
            }
            override fun getCachedTile(url: String): ImageBitmap? = null
            override suspend fun loadTile(url: String): ImageBitmap? = null
            override suspend fun preloadTiles(urls: List<String>) = Unit
        }

        val vm = RadarMapViewModel(fakeDataSource)
        vm.loadLatestCatalog()
        assertEquals(RadarMapViewModel.ERROR_LOAD_MAP, vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.activeFrames.isEmpty())
        assertFalse(vm.uiState.value.isPlaying)

        // Retry when network comes back
        shouldFail = false
        vm.loadLatestCatalog()
        assertNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.hasSatellite)
        vm.selectLayer(MapOverlayLayer.SATELLITE)
        assertEquals(MapOverlayLayer.SATELLITE, vm.uiState.value.activeLayer)
        assertEquals(1, vm.uiState.value.activeFrames.size)
    }
}
