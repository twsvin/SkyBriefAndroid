package com.skybrief.app.ui.weather

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.skybrief.app.data.model.WeatherThemeType
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class StarSeed(val x: Float, val y: Float, val radius: Float, val phase: Float, val speed: Float)
private data class VolumetricCloudInstance(
    val spriteIndex: Int,
    val layer: Int, // 0=far, 1=mid, 2=near
    val baseXFrac: Float,
    val yFrac: Float,
    val widthFrac: Float,
    val aspectRatio: Float,
    val speedMult: Float,
    val alpha: Float,
)
private data class DropSeed(val x: Float, val yOffset: Float, val length: Float, val speed: Float, val alpha: Float)
private data class FlakeSeed(val x: Float, val yOffset: Float, val radius: Float, val speed: Float, val swayPhase: Float, val alpha: Float)

@Composable
fun AnimatedWeatherBackground(
    themeType: WeatherThemeType,
    modifier: Modifier = Modifier,
) {
    val targetPalette = remember(themeType) { skyPaletteFor(themeType) }
    val topColor by animateColorAsState(targetPalette[0], tween(900), label = "skyTop")
    val midColor by animateColorAsState(targetPalette[1], tween(900), label = "skyMid")
    val bottomColor by animateColorAsState(targetPalette[2], tween(900), label = "skyBottom")

    // Generate procedural fBm volumetric cloud sprites off the main thread and cache per weather theme
    var cloudSprites by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    LaunchedEffect(themeType) {
        cloudSprites = withContext(Dispatchers.Default) {
            VolumetricCloudGenerator.getSpritesForTheme(themeType)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "weatherSkyAnim")
    val phaseFast by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "fastPhase",
    )
    val phaseMedium by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Restart),
        label = "mediumPhase",
    )
    val phaseSlow by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(52000, easing = LinearEasing), RepeatMode.Restart),
        label = "slowPhase",
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Reverse),
        label = "sunPulse",
    )

    val stars = remember {
        val rng = Random(42)
        List(60) {
            StarSeed(
                x = rng.nextFloat(),
                y = rng.nextFloat() * 0.58f,
                radius = 1.6f + rng.nextFloat() * 2.8f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                speed = 1f + rng.nextFloat() * 2.5f,
            )
        }
    }

    // 13 volumetric cloud instances distributed across 3 parallax depth layers
    val cloudInstances = remember {
        List(13) { i ->
            val layer = i % 3
            val widthFrac = when (layer) {
                0 -> 0.58f + (i % 2) * 0.14f
                1 -> 0.82f + (i % 3) * 0.12f
                else -> 1.12f + (i % 2) * 0.18f
            }
            val yFrac = when (layer) {
                0 -> 0.04f + (i % 4) * 0.055f
                1 -> 0.10f + (i % 4) * 0.085f
                else -> 0.16f + (i % 3) * 0.12f
            }
            VolumetricCloudInstance(
                spriteIndex = i % 4,
                layer = layer,
                baseXFrac = ((i * 0.29f) % 1f),
                yFrac = yFrac,
                widthFrac = widthFrac,
                aspectRatio = 0.52f,
                speedMult = when (layer) {
                    0 -> 0.45f
                    1 -> 1.0f
                    else -> 1.65f
                },
                alpha = when (layer) {
                    0 -> 0.52f
                    1 -> 0.78f
                    else -> 0.62f
                },
            )
        }
    }

    val drops = remember {
        val rng = Random(256)
        List(70) {
            DropSeed(
                x = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                length = 28f + rng.nextFloat() * 34f,
                speed = 0.85f + rng.nextFloat() * 0.6f,
                alpha = 0.22f + rng.nextFloat() * 0.32f,
            )
        }
    }
    val flakes = remember {
        val rng = Random(512)
        List(50) {
            FlakeSeed(
                x = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                radius = 3f + rng.nextFloat() * 5f,
                speed = 0.7f + rng.nextFloat() * 0.6f,
                swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.45f + rng.nextFloat() * 0.45f,
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to topColor,
                        0.52f to midColor,
                        1.0f to bottomColor,
                    ),
                ),
            )

            // Sun or Moon celestial layer (behind clouds!)
            when (themeType) {
                WeatherThemeType.CLEAR_DAY, WeatherThemeType.CLOUDY -> {
                    val sunCenter = Offset(size.width * 0.83f, size.height * 0.13f)
                    val radius = size.minDimension * 0.48f * pulse
                    val intensity = if (themeType == WeatherThemeType.CLEAR_DAY) 0.92f else 0.44f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0xFFFFF8D6).copy(alpha = intensity),
                                0.24f to Color(0xFFFFE082).copy(alpha = intensity * 0.44f),
                                0.60f to Color(0xFFFFD54F).copy(alpha = intensity * 0.12f),
                                1.0f to Color.Transparent,
                            ),
                            center = sunCenter,
                            radius = radius,
                        ),
                        radius = radius,
                        center = sunCenter,
                    )
                }

                WeatherThemeType.CLEAR_NIGHT -> {
                    val moonCenter = Offset(size.width * 0.79f, size.height * 0.14f)
                    val moonGlow = size.minDimension * 0.32f * pulse
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0xFFE0F2FE).copy(alpha = 0.75f),
                                0.28f to Color(0xFF93C5FD).copy(alpha = 0.22f),
                                1.0f to Color.Transparent,
                            ),
                            center = moonCenter,
                            radius = moonGlow,
                        ),
                        radius = moonGlow,
                        center = moonCenter,
                    )
                    stars.forEach { star ->
                        val angle = phaseMedium * 2f * PI.toFloat() * star.speed + star.phase
                        val alpha = 0.25f + 0.65f * (0.5f + 0.5f * sin(angle))
                        drawCircle(
                            color = Color.White.copy(alpha = alpha),
                            radius = star.radius,
                            center = Offset(star.x * size.width, star.y * size.height),
                        )
                    }
                }

                else -> Unit
            }

            // Procedural fBm Volumetric Clouds rendered in 3 parallax depth layers (far -> mid -> near)
            if (cloudSprites.isNotEmpty()) {
                val activeCount = when (themeType) {
                    WeatherThemeType.CLEAR_DAY -> 5
                    WeatherThemeType.CLEAR_NIGHT -> 4
                    WeatherThemeType.CLOUDY -> 11
                    WeatherThemeType.FOG -> 10
                    WeatherThemeType.SNOW -> 9
                    WeatherThemeType.RAIN -> 12
                    WeatherThemeType.STORM -> 13
                }
                val weatherWindFactor = when (themeType) {
                    WeatherThemeType.STORM -> 2.0f
                    WeatherThemeType.RAIN -> 1.45f
                    WeatherThemeType.FOG -> 0.55f
                    else -> 1.0f
                }
                val visibleClouds = cloudInstances.take(activeCount)

                for (layer in 0..2) {
                    visibleClouds.forEach { cloud ->
                        if (cloud.layer != layer) return@forEach
                        val sprite = cloudSprites[cloud.spriteIndex % cloudSprites.size]
                        val dstW = (cloud.widthFrac * size.width).roundToInt().coerceAtLeast(1)
                        val dstH = (dstW * cloud.aspectRatio).roundToInt().coerceAtLeast(1)
                        val travel = size.width + dstW.toFloat() * 1.35f
                        val progress = (cloud.baseXFrac + phaseSlow * cloud.speedMult * weatherWindFactor) % 1f
                        val x = (progress * travel - dstW * 1.15f).roundToInt()
                        val verticalFloat = sin((phaseMedium * 2f * PI + cloud.spriteIndex).toDouble()).toFloat() * 6f
                        val y = (cloud.yFrac * size.height + verticalFloat).roundToInt()

                        drawImage(
                            image = sprite,
                            dstOffset = IntOffset(x, y),
                            dstSize = IntSize(dstW, dstH),
                            alpha = cloud.alpha,
                            filterQuality = FilterQuality.High,
                        )
                    }
                }
            }

            // Atmospheric overlays (fog mist, rain streaks, lightning, snow)
            when (themeType) {
                WeatherThemeType.FOG -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.42f to Color.White.copy(alpha = 0.11f),
                                0.78f to Color.White.copy(alpha = 0.22f),
                                1.0f to Color.White.copy(alpha = 0.08f),
                            ),
                        ),
                    )
                }

                WeatherThemeType.RAIN, WeatherThemeType.STORM -> {
                    val slant = if (themeType == WeatherThemeType.STORM) 18f else 10f
                    drops.forEach { drop ->
                        val yFrac = (drop.yOffset + phaseFast * drop.speed) % 1f
                        val startY = yFrac * (size.height + drop.length) - drop.length
                        val startX = ((drop.x * size.width - yFrac * slant * 6f) % size.width + size.width) % size.width
                        drawLine(
                            color = Color(0xFFDBEAFE).copy(alpha = drop.alpha),
                            start = Offset(startX, startY),
                            end = Offset(startX - slant, startY + drop.length),
                            strokeWidth = 2.4f,
                            cap = StrokeCap.Round,
                        )
                    }
                    if (themeType == WeatherThemeType.STORM) {
                        val flashWindow = phaseMedium
                        val flashAlpha = when {
                            flashWindow in 0.18f..0.195f -> 0.28f
                            flashWindow in 0.205f..0.215f -> 0.16f
                            flashWindow in 0.72f..0.735f -> 0.24f
                            else -> 0f
                        }
                        if (flashAlpha > 0f) {
                            drawRect(Color(0xFFE0E7FF).copy(alpha = flashAlpha))
                        }
                    }
                }

                WeatherThemeType.SNOW -> {
                    flakes.forEach { flake ->
                        val yFrac = (flake.yOffset + phaseMedium * flake.speed * 2f) % 1f
                        val sway = sin(phaseMedium * 4f * PI.toFloat() + flake.swayPhase) * 24f
                        val x = ((flake.x * size.width + sway) % size.width + size.width) % size.width
                        val y = yFrac * size.height
                        drawCircle(
                            color = Color.White.copy(alpha = flake.alpha),
                            radius = flake.radius,
                            center = Offset(x, y),
                        )
                    }
                }

                else -> Unit
            }
        }

        // Subtle legibility gradient so text remains sharp over bright clouds
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.12f),
                            0.30f to Color.Transparent,
                            0.74f to Color.Black.copy(alpha = 0.22f),
                            1.0f to Color.Black.copy(alpha = 0.46f),
                        ),
                    ),
                ),
        )
    }
}

private fun skyPaletteFor(themeType: WeatherThemeType): List<Color> = when (themeType) {
    WeatherThemeType.CLEAR_DAY -> listOf(Color(0xFF0A56C2), Color(0xFF2684E6), Color(0xFF6EC5F7))
    WeatherThemeType.CLEAR_NIGHT -> listOf(Color(0xFF050A1B), Color(0xFF0E1F47), Color(0xFF1B3668))
    WeatherThemeType.CLOUDY -> listOf(Color(0xFF274B7A), Color(0xFF4D74A1), Color(0xFF88ABC8))
    WeatherThemeType.RAIN -> listOf(Color(0xFF142438), Color(0xFF223E5C), Color(0xFF3F607D))
    WeatherThemeType.SNOW -> listOf(Color(0xFF294978), Color(0xFF4E76A8), Color(0xFF8BB0D8))
    WeatherThemeType.STORM -> listOf(Color(0xFF100F26), Color(0xFF211B4A), Color(0xFF3B2866))
    WeatherThemeType.FOG -> listOf(Color(0xFF445364), Color(0xFF697A8D), Color(0xFF95A5B6))
}
