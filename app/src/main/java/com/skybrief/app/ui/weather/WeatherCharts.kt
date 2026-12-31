package com.skybrief.app.ui.weather

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.skybrief.app.data.model.HourlyForecast
import com.skybrief.app.data.model.WeatherThemeType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    contentPadding: Dp = 18.dp,
    accentColor: Color = Color.White,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = Color(0xFF0A1224).copy(alpha = 0.28f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.30f),
                    accentColor.copy(alpha = 0.18f),
                ),
            ),
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.12f),
                            Color.White.copy(alpha = 0.04f),
                        ),
                    ),
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content,
            )
        }
    }
}

object TimeScrubberHelper {
    /**
     * Finds the index in [hourly] whose clock hour matches [hhmmLabel] (e.g. "06:58" -> hour 6).
     */
    fun findEventHourIndex(hourly: List<HourlyForecast>, hhmmLabel: String): Int? {
        val mins = SkyAtmosphereResolver.parseMinutesOfDay(hhmmLabel) ?: return null
        val targetHour = mins / 60
        return hourly.indexOfFirst { item ->
            val itemMins = SkyAtmosphereResolver.parseMinutesOfDay(item.timeIso)
            itemMins != null && (itemMins / 60) == targetHour
        }.takeIf { it >= 0 }
    }

    fun isRainyHour(hour: HourlyForecast): Boolean {
        return hour.precipitationProbability >= 40 ||
            hour.condition.themeType == WeatherThemeType.RAIN ||
            hour.condition.themeType == WeatherThemeType.STORM
    }

    fun xToIndex(x: Float, width: Float, padX: Float, count: Int): Int {
        if (count <= 1) return 0
        val usable = (width - padX * 2f).coerceAtLeast(1f)
        val frac = ((x - padX) / usable).coerceIn(0f, 1f)
        return (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
    }
}

@Composable
fun HourlyTimeScrubberCanvas(
    hourly: List<HourlyForecast>,
    selectedIndex: Int,
    sunriseIndex: Int?,
    sunsetIndex: Int?,
    accentColor: Color,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (hourly.size < 2) return
    val currentHourly by rememberUpdatedState(hourly)
    val currentOnSelect by rememberUpdatedState(onSelectIndex)
    val safeIndex = selectedIndex.coerceIn(0, hourly.lastIndex)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(98.dp)
            .pointerInput(hourly.size) {
                val padX = 16.dp.toPx()
                detectTapGestures { offset ->
                    val idx = TimeScrubberHelper.xToIndex(offset.x, size.width.toFloat(), padX, currentHourly.size)
                    currentOnSelect(idx)
                }
            }
            .pointerInput(hourly.size) {
                val padX = 16.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val idx = TimeScrubberHelper.xToIndex(offset.x, size.width.toFloat(), padX, currentHourly.size)
                        currentOnSelect(idx)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val idx = TimeScrubberHelper.xToIndex(
                            change.position.x,
                            size.width.toFloat(),
                            padX,
                            currentHourly.size,
                        )
                        currentOnSelect(idx)
                    },
                )
            },
    ) {
        val padX = 16.dp.toPx()
        val curveTop = 14.dp.toPx()
        val trackY = size.height - 16.dp.toPx()
        val curveBottom = trackY - 16.dp.toPx()
        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
        val usableH = (curveBottom - curveTop).coerceAtLeast(1f)

        val temps = hourly.map { it.temperatureC }
        val minT = (temps.minOrNull() ?: 0.0) - 1.0
        val maxT = (temps.maxOrNull() ?: 1.0) + 1.0
        val span = (maxT - minT).coerceAtLeast(1.0)
        val stepW = usableW / hourly.lastIndex.coerceAtLeast(1)

        val points = hourly.mapIndexed { idx, item ->
            val x = padX + idx * stepW
            val norm = ((item.temperatureC - minT) / span).toFloat()
            val y = curveTop + (1f - norm) * usableH
            Offset(x, y)
        }

        // 1. Shaded Rain Period Bands across the 24h timeline
        hourly.forEachIndexed { idx, item ->
            if (TimeScrubberHelper.isRainyHour(item)) {
                val centerX = points[idx].x
                val bandLeft = (centerX - stepW * 0.5f).coerceAtLeast(padX)
                val bandRight = (centerX + stepW * 0.5f).coerceAtMost(size.width - padX)
                val alpha = (0.14f + (item.precipitationProbability / 100f) * 0.24f).coerceIn(0.14f, 0.38f)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF38BDF8).copy(alpha = alpha * 0.35f),
                            Color(0xFF38BDF8).copy(alpha = alpha),
                        ),
                        startY = curveTop,
                        endY = trackY,
                    ),
                    topLeft = Offset(bandLeft, curveTop),
                    size = Size((bandRight - bandLeft).coerceAtLeast(2f), trackY - curveTop),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
            }
        }

        // 2. Smooth Temperature Area + Sparkline
        val linePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val cx = (p0.x + p1.x) / 2f
                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
            }
        }
        val areaPath = Path().apply {
            addPath(linePath)
            lineTo(points.last().x, trackY)
            lineTo(points.first().x, trackY)
            close()
        }
        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.28f),
                    Color.Transparent,
                ),
                startY = curveTop,
                endY = trackY,
            ),
        )
        drawPath(
            path = linePath,
            color = Color.White.copy(alpha = 0.90f),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
        )

        // 3. Base Scrubber Track
        drawLine(
            color = Color.White.copy(alpha = 0.26f),
            start = Offset(padX, trackY),
            end = Offset(size.width - padX, trackY),
            strokeWidth = 5.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Highlight rain segments right on the track rail
        hourly.forEachIndexed { idx, item ->
            if (TimeScrubberHelper.isRainyHour(item)) {
                val segStart = (points[idx].x - stepW * 0.45f).coerceAtLeast(padX)
                val segEnd = (points[idx].x + stepW * 0.45f).coerceAtMost(size.width - padX)
                drawLine(
                    color = Color(0xFF38BDF8).copy(alpha = 0.85f),
                    start = Offset(segStart, trackY),
                    end = Offset(segEnd, trackY),
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        // Elapsed scrubbed portion of the track
        val activePoint = points[safeIndex]
        if (safeIndex > 0) {
            drawLine(
                color = accentColor,
                start = Offset(padX, trackY),
                end = Offset(activePoint.x, trackY),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Subtle 6-hour tick marks
        hourly.indices.forEach { idx ->
            if (idx % 6 == 0) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.55f),
                    radius = 2.dp.toPx(),
                    center = Offset(points[idx].x, trackY),
                )
            }
        }

        // 4. Sunrise & Sunset Markers on Timeline
        sunriseIndex?.let { sIdx ->
            if (sIdx in points.indices) {
                val sx = points[sIdx].x
                drawLine(
                    color = Color(0xFFFDE047).copy(alpha = 0.70f),
                    start = Offset(sx, curveTop),
                    end = Offset(sx, trackY - 6.dp.toPx()),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                )
                drawCircle(
                    color = Color(0xFFFBBF24),
                    radius = 5.dp.toPx(),
                    center = Offset(sx, trackY),
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.2.dp.toPx(),
                    center = Offset(sx, trackY),
                )
            }
        }
        sunsetIndex?.let { ssIdx ->
            if (ssIdx in points.indices) {
                val sx = points[ssIdx].x
                drawLine(
                    color = Color(0xFFFB923C).copy(alpha = 0.75f),
                    start = Offset(sx, curveTop),
                    end = Offset(sx, trackY - 6.dp.toPx()),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                )
                drawCircle(
                    color = Color(0xFFF97316),
                    radius = 5.dp.toPx(),
                    center = Offset(sx, trackY),
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.2.dp.toPx(),
                    center = Offset(sx, trackY),
                )
            }
        }

        // 5. Active Vertical Guide & Glowing Scrubber Thumb
        drawLine(
            color = accentColor.copy(alpha = 0.85f),
            start = Offset(activePoint.x, activePoint.y),
            end = Offset(activePoint.x, trackY),
            strokeWidth = 1.8.dp.toPx(),
        )
        drawCircle(
            color = accentColor.copy(alpha = 0.35f),
            radius = 8.dp.toPx(),
            center = activePoint,
        )
        drawCircle(
            color = Color.White,
            radius = 4.2.dp.toPx(),
            center = activePoint,
        )

        // Draggable thumb on track
        val thumbCenter = Offset(activePoint.x, trackY)
        drawCircle(
            color = accentColor.copy(alpha = 0.34f),
            radius = 13.dp.toPx(),
            center = thumbCenter,
        )
        drawCircle(
            color = accentColor,
            radius = 8.dp.toPx(),
            center = thumbCenter,
        )
        drawCircle(
            color = Color.White,
            radius = 4.dp.toPx(),
            center = thumbCenter,
        )
    }
}

@Composable
fun SunArcCanvas(
    progress: Float,
    accentColor: Color = Color(0xFFFDE047),
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp),
    ) {
        val horizonY = size.height - 14.dp.toPx()
        val startX = 20.dp.toPx()
        val endX = size.width - 20.dp.toPx()
        val ctrlX = size.width / 2f
        val ctrlY = -12.dp.toPx()

        // Horizon line
        drawLine(
            color = Color.White.copy(alpha = 0.24f),
            start = Offset(8.dp.toPx(), horizonY),
            end = Offset(size.width - 8.dp.toPx(), horizonY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
        )

        // Full dashed solar path
        val fullArc = Path().apply {
            moveTo(startX, horizonY)
            quadraticTo(ctrlX, ctrlY, endX, horizonY)
        }
        drawPath(
            path = fullArc,
            color = Color.White.copy(alpha = 0.26f),
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
            ),
        )

        // Highlighted elapsed solar arc
        if (clamped > 0.01f) {
            val elapsedPath = Path().apply {
                moveTo(startX, horizonY)
                val steps = 32
                for (i in 1..steps) {
                    val t = clamped * (i.toFloat() / steps)
                    val pt = quadPoint(t, startX, horizonY, ctrlX, ctrlY, endX, horizonY)
                    lineTo(pt.x, pt.y)
                }
            }
            drawPath(
                path = elapsedPath,
                color = accentColor.copy(alpha = 0.92f),
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        // Current sun orb
        val sunPt = quadPoint(clamped, startX, horizonY, ctrlX, ctrlY, endX, horizonY)
        drawCircle(
            color = accentColor.copy(alpha = 0.34f),
            radius = 12.dp.toPx(),
            center = sunPt,
        )
        drawCircle(
            color = accentColor,
            radius = 5.5.dp.toPx(),
            center = sunPt,
        )
        drawCircle(
            color = Color.White,
            radius = 5.5.dp.toPx(),
            center = sunPt,
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
}

private fun quadPoint(
    t: Float,
    x0: Float,
    y0: Float,
    cx: Float,
    cy: Float,
    x1: Float,
    y1: Float,
): Offset {
    val inv = 1f - t
    val x = inv * inv * x0 + 2f * inv * t * cx + t * t * x1
    val y = inv * inv * y0 + 2f * inv * t * cy + t * t * y1
    return Offset(x, y)
}

@Composable
fun BarometerGaugeCanvas(
    pressureHpa: Double,
    accentColor: Color = Color(0xFF7DD3FC),
    modifier: Modifier = Modifier,
) {
    val norm = ((pressureHpa - 980.0) / 60.0).toFloat().coerceIn(0f, 1f)

    Canvas(modifier = modifier.size(84.dp)) {
        val stroke = 5.dp.toPx()
        val inset = stroke + 4.dp.toPx()
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val topLeft = Offset(inset, inset)
        val startAngle = 140f
        val maxSweep = 260f

        drawArc(
            color = Color.White.copy(alpha = 0.22f),
            startAngle = startAngle,
            sweepAngle = maxSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color = accentColor,
            startAngle = startAngle,
            sweepAngle = maxSweep * norm,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )

        val center = Offset(size.width / 2f, size.height / 2f)
        val needleAngleRad = ((startAngle + maxSweep * norm) * PI / 180.0).toFloat()
        val needleLen = size.minDimension * 0.30f
        drawLine(
            color = Color.White,
            start = center,
            end = Offset(
                center.x + cos(needleAngleRad) * needleLen,
                center.y + sin(needleAngleRad) * needleLen,
            ),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(color = Color.White, radius = 3.8.dp.toPx(), center = center)
    }
}

@Composable
fun WindCompassCanvas(
    degrees: Int,
    accentColor: Color = Color(0xFF7DD3FC),
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(82.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f - 4.dp.toPx()

        drawCircle(
            color = Color.White.copy(alpha = 0.24f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.5.dp.toPx()),
        )

        // 8 cardinal ticks
        for (i in 0 until 8) {
            val angleRad = (i * 45.0 * PI / 180.0).toFloat()
            val inner = if (i % 2 == 0) radius - 6.dp.toPx() else radius - 3.5.dp.toPx()
            drawLine(
                color = Color.White.copy(alpha = if (i == 0) 0.9f else 0.4f),
                start = Offset(center.x + cos(angleRad) * inner, center.y + sin(angleRad) * inner),
                end = Offset(center.x + cos(angleRad) * radius, center.y + sin(angleRad) * radius),
                strokeWidth = if (i % 2 == 0) 2.dp.toPx() else 1.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Rotating directional arrow
        rotate(degrees = degrees.toFloat(), pivot = center) {
            val tip = Offset(center.x, center.y - radius * 0.62f)
            val tail = Offset(center.x, center.y + radius * 0.54f)
            val halfW = 5.dp.toPx()

            val headPath = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(center.x - halfW, center.y)
                lineTo(center.x + halfW, center.y)
                close()
            }
            val tailPath = Path().apply {
                moveTo(tail.x, tail.y)
                lineTo(center.x - halfW * 0.7f, center.y)
                lineTo(center.x + halfW * 0.7f, center.y)
                close()
            }
            drawPath(headPath, color = accentColor)
            drawPath(tailPath, color = Color.White.copy(alpha = 0.38f))
            drawCircle(color = Color.White, radius = 3.dp.toPx(), center = center)
        }
    }
}

@Composable
fun GradientScaleBar(
    fraction: Float,
    colors: List<Color>,
    modifier: Modifier = Modifier,
) {
    val clamped = fraction.coerceIn(0.03f, 0.97f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(colors)),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val x = size.width * clamped
            val y = size.height / 2f
            drawCircle(color = Color(0xFF0F172A), radius = 6.dp.toPx(), center = Offset(x, y))
            drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = Offset(x, y))
        }
    }
}
