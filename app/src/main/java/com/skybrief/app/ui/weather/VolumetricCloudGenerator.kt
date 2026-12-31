package com.skybrief.app.ui.weather

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.skybrief.app.data.model.WeatherThemeType
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal data class CloudDensityMask(
    val width: Int,
    val height: Int,
    val density: FloatArray,
    val light: FloatArray,
)

internal object VolumetricCloudGenerator {
    private const val MASK_WIDTH = 200
    private const val MASK_HEIGHT = 112
    private const val VARIANT_COUNT = 4

    @Volatile
    private var cachedMasks: List<CloudDensityMask>? = null

    private val spriteCache = ConcurrentHashMap<Pair<WeatherThemeType, SkyTimePhase>, List<ImageBitmap>>()

    fun getSpritesForTheme(themeType: WeatherThemeType): List<ImageBitmap> {
        val defaultPhase = if (themeType == WeatherThemeType.CLEAR_NIGHT) SkyTimePhase.NIGHT else SkyTimePhase.DAY
        return getSpritesForAtmosphere(themeType, defaultPhase)
    }

    fun getSpritesForAtmosphere(
        themeType: WeatherThemeType,
        timePhase: SkyTimePhase,
    ): List<ImageBitmap> {
        val key = themeType to timePhase
        spriteCache[key]?.let { return it }

        val masks = cachedMasks ?: synchronized(this) {
            cachedMasks ?: List(VARIANT_COUNT) { idx ->
                generateMask(MASK_WIDTH, MASK_HEIGHT, seed = 17 + idx * 41)
            }.also { cachedMasks = it }
        }

        val style = cloudStyleFor(themeType, timePhase)
        val bitmaps = masks.map { mask ->
            tintMaskToImageBitmap(
                mask = mask,
                topColor = style.topRgb,
                bottomColor = style.bottomRgb,
                opacity = style.opacity,
            )
        }
        spriteCache[key] = bitmaps
        return bitmaps
    }

    internal fun generateMask(width: Int, height: Int, seed: Int): CloudDensityMask {
        val size = width * height
        val density = FloatArray(size)
        val light = FloatArray(size)

        val invW = 1f / (width - 1).coerceAtLeast(1)
        val invH = 1f / (height - 1).coerceAtLeast(1)

        for (py in 0 until height) {
            val ny = py * invH * 2f - 1f // -1 (top) .. +1 (bottom)
            for (px in 0 until width) {
                val nx = px * invW * 2f - 1f // -1 (left) .. +1 (right)
                val idx = py * width + px

                // Strict elliptical edge-fade mask: GUARANTEED 0.0f before hitting any bitmap border!
                val edgeDist = sqrt(nx * nx + ny * ny)
                val edgeFade = smoothstep(0.92f, 0.42f, edgeDist)
                if (edgeFade <= 0.001f) {
                    density[idx] = 0f
                    light[idx] = 0.5f
                    continue
                }

                // Domain-warped 5-octave fBm for realistic billowing cumulus curls & wispy trails
                val fx = px * 0.028f
                val fy = py * 0.036f
                val warpX = (fbm(fx + 5.2f, fy + 1.3f, seed + 71, octaves = 3) - 0.5f) * 1.15f
                val warpY = (fbm(fx + 1.7f, fy + 9.2f, seed + 131, octaves = 3) - 0.5f) * 0.90f

                val wx = fx + warpX
                val wy = fy + warpY
                val mainNoise = fbm(wx, wy, seed, octaves = 5)

                // Soft cumulus dome silhouette: slightly flatter cloud base, billowing tops
                val domeY = (ny - 0.08f) * 1.12f
                val dome = (1f - (nx * nx * 0.85f + domeY * domeY)).coerceIn(0f, 1f)

                val shaped = (dome * 0.78f + (mainNoise - 0.36f) * 0.92f).coerceIn(0f, 1f)
                val feathered = smoothstep(0.18f, 0.88f, shaped) * edgeFade
                density[idx] = feathered

                // Directional sunlight scattering: sample upward to estimate self-shadowing
                val upNoise = fbm(wx, wy - 0.34f, seed, octaves = 3)
                val verticalSun = (0.68f - ny * 0.42f).coerceIn(0f, 1f)
                val shadowPenalty = (upNoise - 0.45f).coerceAtLeast(0f) * 0.48f
                light[idx] = (verticalSun - shadowPenalty + (1f - feathered) * 0.14f).coerceIn(0f, 1f)
            }
        }
        return CloudDensityMask(width = width, height = height, density = density, light = light)
    }

    private fun tintMaskToImageBitmap(
        mask: CloudDensityMask,
        topColor: Triple<Int, Int, Int>,
        bottomColor: Triple<Int, Int, Int>,
        opacity: Float,
    ): ImageBitmap {
        val pixels = IntArray(mask.width * mask.height)
        val (tr, tg, tb) = topColor
        val (br, bg, bb) = bottomColor

        for (i in pixels.indices) {
            val a = mask.density[i]
            if (a <= 0.003f) {
                pixels[i] = 0
                continue
            }
            val l = mask.light[i]
            val r = (br + (tr - br) * l).toInt().coerceIn(0, 255)
            val g = (bg + (tg - bg) * l).toInt().coerceIn(0, 255)
            val b = (bb + (tb - bb) * l).toInt().coerceIn(0, 255)
            val alpha = (a * 255f * opacity).toInt().coerceIn(0, 255)
            pixels[i] = AndroidColor.argb(alpha, r, g, b)
        }

        val bitmap = Bitmap.createBitmap(mask.width, mask.height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, mask.width, 0, 0, mask.width, mask.height)
        return bitmap.asImageBitmap()
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun fbm(x: Float, y: Float, seed: Int, octaves: Int = 4): Float {
        var value = 0f
        var amp = 0.50f
        var freq = 1f
        var norm = 0f
        for (octave in 0 until octaves) {
            value += amp * valueNoise(x * freq, y * freq, seed + octave * 23)
            norm += amp
            freq *= 2.04f
            amp *= 0.5f
        }
        return if (norm > 0f) value / norm else 0f
    }

    private fun valueNoise(x: Float, y: Float, seed: Int): Float {
        val ix = floor(x.toDouble()).toInt()
        val iy = floor(y.toDouble()).toInt()
        val fx = x - ix
        val fy = y - iy
        val ux = fx * fx * (3f - 2f * fx)
        val uy = fy * fy * (3f - 2f * fy)

        val a = hash2(ix, iy, seed)
        val b = hash2(ix + 1, iy, seed)
        val c = hash2(ix, iy + 1, seed)
        val d = hash2(ix + 1, iy + 1, seed)
        return a + (b - a) * ux + (c - a) * uy + (a - b - c + d) * ux * uy
    }

    private fun hash2(x: Int, y: Int, seed: Int): Float {
        val n = sin(x * 127.1 + y * 311.7 + seed * 74.7) * 43758.5453123
        return (n - floor(n)).toFloat()
    }

    private data class CloudTintStyle(
        val topRgb: Triple<Int, Int, Int>,
        val bottomRgb: Triple<Int, Int, Int>,
        val opacity: Float,
    )

    private fun cloudStyleFor(
        themeType: WeatherThemeType,
        timePhase: SkyTimePhase,
    ): CloudTintStyle {
        if (timePhase == SkyTimePhase.NIGHT) {
            return when (themeType) {
                WeatherThemeType.STORM -> CloudTintStyle(
                    topRgb = Triple(138, 132, 186),
                    bottomRgb = Triple(20, 16, 46),
                    opacity = 0.86f,
                )
                WeatherThemeType.RAIN -> CloudTintStyle(
                    topRgb = Triple(130, 152, 180),
                    bottomRgb = Triple(24, 38, 60),
                    opacity = 0.80f,
                )
                else -> CloudTintStyle(
                    topRgb = Triple(168, 196, 232),
                    bottomRgb = Triple(24, 42, 82),
                    opacity = if (themeType == WeatherThemeType.CLEAR_NIGHT) 0.34f else 0.56f,
                )
            }
        }
        if (timePhase == SkyTimePhase.DAWN || timePhase == SkyTimePhase.DUSK) {
            val isRainy = themeType == WeatherThemeType.RAIN || themeType == WeatherThemeType.STORM
            return if (isRainy) {
                CloudTintStyle(
                    topRgb = Triple(214, 174, 168),
                    bottomRgb = Triple(52, 54, 82),
                    opacity = 0.84f,
                )
            } else {
                CloudTintStyle(
                    topRgb = Triple(255, 224, 194),
                    bottomRgb = Triple(170, 118, 138),
                    opacity = if (themeType == WeatherThemeType.CLEAR_DAY) 0.66f else 0.82f,
                )
            }
        }
        return when (themeType) {
            WeatherThemeType.CLEAR_DAY -> CloudTintStyle(
                topRgb = Triple(255, 252, 246),
                bottomRgb = Triple(192, 222, 248),
                opacity = 0.65f,
            )
            WeatherThemeType.CLEAR_NIGHT -> CloudTintStyle(
                topRgb = Triple(168, 196, 232),
                bottomRgb = Triple(24, 42, 82),
                opacity = 0.34f,
            )
            WeatherThemeType.CLOUDY -> CloudTintStyle(
                topRgb = Triple(255, 255, 255),
                bottomRgb = Triple(148, 172, 202),
                opacity = 0.88f,
            )
            WeatherThemeType.RAIN -> CloudTintStyle(
                topRgb = Triple(188, 202, 218),
                bottomRgb = Triple(44, 62, 84),
                opacity = 0.86f,
            )
            WeatherThemeType.STORM -> CloudTintStyle(
                topRgb = Triple(160, 160, 200),
                bottomRgb = Triple(28, 22, 54),
                opacity = 0.90f,
            )
            WeatherThemeType.FOG -> CloudTintStyle(
                topRgb = Triple(236, 243, 249),
                bottomRgb = Triple(148, 164, 180),
                opacity = 0.76f,
            )
            WeatherThemeType.SNOW -> CloudTintStyle(
                topRgb = Triple(248, 252, 255),
                bottomRgb = Triple(150, 180, 212),
                opacity = 0.78f,
            )
        }
    }
}
