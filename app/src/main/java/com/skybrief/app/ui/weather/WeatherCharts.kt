package com.skybrief.app.ui.weather

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun HourlyTemperatureCurve(
    temperatures: List<Double>,
    modifier: Modifier = Modifier,
) {
    if (temperatures.size < 2) return
    val sample = temperatures.take(10)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
    ) {
        val min = (sample.minOrNull() ?: 0.0) - 1.0
        val max = (sample.maxOrNull() ?: 1.0) + 1.0
        val span = (max - min).coerceAtLeast(1.0)
        val padX = 14.dp.toPx()
        val padTop = 10.dp.toPx()
        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
        val usableH = (size.height - padTop - 8.dp.toPx()).coerceAtLeast(1f)

        val points = sample.mapIndexed { idx, temp ->
            val x = padX + (idx.toFloat() / (sample.lastIndex).coerceAtLeast(1)) * usableW
            val norm = ((temp - min) / span).toFloat()
            val y = padTop + (1f - norm) * usableH
            Offset(x, y)
        }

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
            lineTo(points.last().x, size.height)
            lineTo(points.first().x, size.height)
            close()
        }

        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
            ),
        )
        drawPath(
            path = linePath,
            color = Color.White.copy(alpha = 0.90f),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
        )
        points.forEachIndexed { idx, pt ->
            drawCircle(
                color = Color.White,
                radius = if (idx == 0) 4.dp.toPx() else 2.5.dp.toPx(),
                center = pt,
            )
        }
    }
}

@Composable
fun SunArcCanvas(
    progress: Float,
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
                color = Color(0xFFFDE047).copy(alpha = 0.90f),
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        // Current sun orb
        val sunPt = quadPoint(clamped, startX, horizonY, ctrlX, ctrlY, endX, horizonY)
        drawCircle(
            color = Color(0xFFFDE047).copy(alpha = 0.30f),
            radius = 12.dp.toPx(),
            center = sunPt,
        )
        drawCircle(
            color = Color(0xFFFEF08A),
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
            color = Color(0xFF7DD3FC),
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
            drawPath(headPath, color = Color(0xFF7DD3FC))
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
