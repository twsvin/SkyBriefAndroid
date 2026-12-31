package com.skybrief.app.ui.weather

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
fun rememberReduceMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val animScale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        val transitionScale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f)
        }.getOrDefault(1f)
        animScale <= 0.01f || transitionScale <= 0.01f
    }
}

@Composable
private fun rememberSkyMotionActive(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reduceMotion = rememberReduceMotionEnabled()

    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var isPowerSave by remember {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        mutableStateOf(pm?.isPowerSaveMode == true)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                isPowerSave = pm?.isPowerSaveMode == true
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        runCatching { context.registerReceiver(receiver, filter) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    return isResumed && !isPowerSave && !reduceMotion
}

@Composable
fun AnimatedWeatherBackground(
    atmosphere: SkyAtmosphere,
    scrollOffsetProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    val themeType = atmosphere.themeType
    val timePhase = atmosphere.timePhase
    val reduceMotion = rememberReduceMotionEnabled()
    val motionActive = rememberSkyMotionActive()
    val transitionDuration = if (reduceMotion) 0 else 750

    val topColor by animateColorAsState(atmosphere.skyTop, tween(transitionDuration), label = "skyTop")
    val midColor by animateColorAsState(atmosphere.skyMid, tween(transitionDuration), label = "skyMid")
    val bottomColor by animateColorAsState(atmosphere.skyBottom, tween(transitionDuration), label = "skyBottom")

    val scrimTopAlpha by animateFloatAsState(atmosphere.scrimTopAlpha, tween(transitionDuration), label = "scrimTop")
    val scrimMidAlpha by animateFloatAsState(atmosphere.scrimMidAlpha, tween(transitionDuration), label = "scrimMid")
    val scrimBottomAlpha by animateFloatAsState(atmosphere.scrimBottomAlpha, tween(transitionDuration), label = "scrimBottom")

    // Generate procedural fBm volumetric cloud sprites off the main thread and cache per (theme, timePhase)
    var cloudSprites by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    LaunchedEffect(themeType, timePhase) {
        cloudSprites = withContext(Dispatchers.Default) {
            VolumetricCloudGenerator.getSpritesForAtmosphere(themeType, timePhase)
        }
    }

    // Pause continuous infinite animations in background, power-save mode, or when reduce-motion is enabled
    val phaseFast: Float
    val phaseMedium: Float
    val phaseSlow: Float
    val pulse: Float
    if (motionActive) {
        val infiniteTransition = rememberInfiniteTransition(label = "weatherSkyAnim")
        val f by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "fastPhase",
        )
        val m by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Restart),
            label = "mediumPhase",
        )
        val s by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(52000, easing = LinearEasing), RepeatMode.Restart),
            label = "slowPhase",
        )
        val p by infiniteTransition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Reverse),
            label = "sunPulse",
        )
        phaseFast = f
        phaseMedium = m
        phaseSlow = s
        pulse = p
    } else {
        phaseFast = 0.25f
        phaseMedium = 0.15f
        phaseSlow = 0.10f
        pulse = 1.0f
    }

    val stars = remember {
        val rng = Random(42)
        List(72) {
            StarSeed(
                x = rng.nextFloat(),
                y = rng.nextFloat() * 0.62f,
                radius = 1.4f + rng.nextFloat() * 2.6f,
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
        List(78) {
            DropSeed(
                x = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                length = 28f + rng.nextFloat() * 34f,
                speed = 0.85f + rng.nextFloat() * 0.6f,
                alpha = 0.24f + rng.nextFloat() * 0.34f,
            )
        }
    }
    val flakes = remember {
        val rng = Random(512)
        List(54) {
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
            val scrollPx = if (reduceMotion) 0f else scrollOffsetProvider().coerceIn(0f, 1600f)

            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to topColor,
                        0.50f to midColor,
                        1.0f to bottomColor,
                    ),
                ),
            )

            // Celestial layer (Sun / Dawn-Dusk Horizon Glow / Moon + Starfield) with subtle scroll parallax
            val celestialShiftY = -scrollPx * 0.04f
            when (timePhase) {
                SkyTimePhase.NIGHT -> {
                    val starVisibility = when (themeType) {
                        WeatherThemeType.CLEAR_NIGHT -> 1.0f
                        WeatherThemeType.CLOUDY -> 0.45f
                        WeatherThemeType.SNOW -> 0.35f
                        else -> 0.15f
                    }
                    val moonCenter = Offset(size.width * 0.79f, size.height * 0.14f + celestialShiftY)
                    val moonGlow = size.minDimension * 0.34f * pulse
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0xFFE0E7FF).copy(alpha = 0.72f * starVisibility),
                                0.30f to Color(0xFFA78BFA).copy(alpha = 0.24f * starVisibility),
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
                        val alpha = (0.25f + 0.68f * (0.5f + 0.5f * sin(angle))) * starVisibility
                        if (alpha > 0.05f) {
                            drawCircle(
                                color = Color.White.copy(alpha = alpha),
                                radius = star.radius,
                                center = Offset(star.x * size.width, star.y * size.height + celestialShiftY * 0.6f),
                            )
                        }
                    }
                }

                SkyTimePhase.DAWN, SkyTimePhase.DUSK -> {
                    val isDawn = timePhase == SkyTimePhase.DAWN
                    val horizonCenter = Offset(
                        x = size.width * if (isDawn) 0.25f else 0.78f,
                        y = size.height * 0.36f + celestialShiftY,
                    )
                    val radius = size.minDimension * 0.72f * pulse
                    val intensity = when (themeType) {
                        WeatherThemeType.RAIN, WeatherThemeType.STORM -> 0.40f
                        WeatherThemeType.CLOUDY, WeatherThemeType.FOG -> 0.68f
                        else -> 0.94f
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0xFFFFF3C4).copy(alpha = intensity),
                                0.28f to Color(0xFFFFB26B).copy(alpha = intensity * 0.55f),
                                0.62f to Color(0xFFFB7185).copy(alpha = intensity * 0.18f),
                                1.0f to Color.Transparent,
                            ),
                            center = horizonCenter,
                            radius = radius,
                        ),
                        radius = radius,
                        center = horizonCenter,
                    )
                }

                SkyTimePhase.DAY -> {
                    if (themeType == WeatherThemeType.CLEAR_DAY || themeType == WeatherThemeType.CLOUDY) {
                        val sunCenter = Offset(size.width * 0.83f, size.height * 0.13f + celestialShiftY)
                        val radius = size.minDimension * 0.50f * pulse
                        val intensity = if (themeType == WeatherThemeType.CLEAR_DAY) 0.92f else 0.46f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0xFFFFF8D6).copy(alpha = intensity),
                                    0.24f to Color(0xFFFFE082).copy(alpha = intensity * 0.46f),
                                    0.60f to Color(0xFFFFD54F).copy(alpha = intensity * 0.14f),
                                    1.0f to Color.Transparent,
                                ),
                                center = sunCenter,
                                radius = radius,
                            ),
                            radius = radius,
                            center = sunCenter,
                        )
                    }
                }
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
                    val scrollParallaxFactor = when (layer) {
                        0 -> 0.05f
                        1 -> 0.11f
                        else -> 0.18f
                    }
                    val parallaxOffsetY = -scrollPx * scrollParallaxFactor
                    visibleClouds.forEach { cloud ->
                        if (cloud.layer != layer) return@forEach
                        val sprite = cloudSprites[cloud.spriteIndex % cloudSprites.size]
                        val dstW = (cloud.widthFrac * size.width).roundToInt().coerceAtLeast(1)
                        val dstH = (dstW * cloud.aspectRatio).roundToInt().coerceAtLeast(1)
                        val travel = size.width + dstW.toFloat() * 1.35f
                        val progress = (cloud.baseXFrac + phaseSlow * cloud.speedMult * weatherWindFactor) % 1f
                        val x = (progress * travel - dstW * 1.15f).roundToInt()
                        val verticalFloat = sin((phaseMedium * 2f * PI + cloud.spriteIndex).toDouble()).toFloat() * 6f
                        val y = (cloud.yFrac * size.height + verticalFloat + parallaxOffsetY).roundToInt()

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
                                0.42f to Color.White.copy(alpha = 0.12f),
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
                    if (themeType == WeatherThemeType.STORM && motionActive) {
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

        // Adaptive luminance-based legibility scrim: automatically deepens over bright daytime/dawn/snow skies
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xFF060B18).copy(alpha = scrimTopAlpha),
                            0.32f to Color(0xFF060B18).copy(alpha = scrimMidAlpha),
                            0.72f to Color(0xFF060B18).copy(alpha = scrimBottomAlpha * 0.65f),
                            1.0f to Color(0xFF060B18).copy(alpha = scrimBottomAlpha),
                        ),
                    ),
                ),
        )
    }
}
