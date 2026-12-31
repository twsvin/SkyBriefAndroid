package com.skybrief.app.data.map

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request

interface WeatherMapDataSource {
    suspend fun fetchCatalog(): RainViewerCatalog
    fun getCachedTile(url: String): ImageBitmap?
    suspend fun loadTile(url: String): ImageBitmap?
    suspend fun preloadTiles(urls: List<String>)
}

class MapTileRepository(
    context: Context,
) : WeatherMapDataSource {

    private val cacheDir = File(context.applicationContext.cacheDir, "weather_map_tiles_cache")
    private val diskCache = Cache(cacheDir, DISK_CACHE_MAX_BYTES)

    // Ensures minimalist light-gray base/label tiles and RainViewer radar tiles persist in disk cache
    private val cacheControlInterceptor = Interceptor { chain ->
        val response = chain.proceed(chain.request())
        val urlStr = chain.request().url.toString()
        val isMapTile = urlStr.endsWith(".png") || urlStr.contains("/MapServer/tile/")
        if (response.isSuccessful && isMapTile) {
            val maxAgeSec = if (urlStr.contains("rainviewer.com")) 7_200 else 604_800
            response.newBuilder()
                .removeHeader("Pragma")
                .header("Cache-Control", "public, max-age=$maxAgeSec")
                .build()
        } else {
            response
        }
    }

    private val tileHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(diskCache)
        .addNetworkInterceptor(cacheControlInterceptor)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    // Separate uncached client for RainViewer weather-maps.json so frame list is always fresh
    private val catalogHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val memoryCache = object : LruCache<String, ImageBitmap>(MEMORY_CACHE_MAX_TILES) {}
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()
    private val preloadSemaphore = Semaphore(6)

    override suspend fun fetchCatalog(): RainViewerCatalog = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(RainViewerParser.WEATHER_MAPS_API_URL)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()

        catalogHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("RainViewer API error HTTP ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            RainViewerParser.parseCatalog(body)
                ?: throw IOException("RainViewer returned no available frames")
        }
    }

    override fun getCachedTile(url: String): ImageBitmap? = memoryCache.get(url)

    override suspend fun loadTile(url: String): ImageBitmap? {
        memoryCache.get(url)?.let { return it }

        val newDeferred = CompletableDeferred<ImageBitmap?>()
        val existing = inFlight.putIfAbsent(url, newDeferred)
        if (existing != null) {
            return existing.await()
        }

        return try {
            val decoded = withContext(Dispatchers.IO) {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .build()

                runCatching {
                    tileHttpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@use null
                        val bytes = response.body?.bytes() ?: return@use null
                        if (bytes.isEmpty()) return@use null
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }
                }.getOrNull()
            }
            if (decoded != null) {
                memoryCache.put(url, decoded)
            }
            newDeferred.complete(decoded)
            decoded
        } catch (t: Throwable) {
            newDeferred.complete(null)
            null
        } finally {
            inFlight.remove(url)
        }
    }

    override suspend fun preloadTiles(urls: List<String>) = coroutineScope {
        val missing = urls.distinct().filter { memoryCache.get(it) == null }
        if (missing.isEmpty()) return@coroutineScope
        missing.map { url ->
            async(Dispatchers.IO) {
                preloadSemaphore.withPermit {
                    loadTile(url)
                }
            }
        }.awaitAll()
        Unit
    }

    companion object {
        private const val DISK_CACHE_MAX_BYTES = 64L * 1024L * 1024L // 64 MB disk cache
        private const val MEMORY_CACHE_MAX_TILES = 360
        private const val USER_AGENT = "WeatherAndroid/1.51 (+https://github.com/twsvin/SkyBriefAndroid)"
    }
}
