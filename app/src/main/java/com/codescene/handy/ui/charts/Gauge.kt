package com.codescene.handy.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codescene.handy.data.Benchmark
import com.codescene.handy.ui.theme.Cs
import com.codescene.handy.ui.theme.healthColor
import kotlin.math.cos
import kotlin.math.sin

val EaseOutExpo = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private const val START_ANGLE = 150f
private const val SWEEP = 240f

private fun angleFor(score: Double): Float =
    START_ANGLE + SWEEP * ((score.coerceIn(1.0, 10.0) - 1.0) / 9.0).toFloat()

/**
 * A 240° Code Health gauge (1..10). The track is drawn as a continuous health gradient,
 * dimmed; the value arc animates in at full color. Benchmark ticks sit on the outside.
 */
@Composable
fun HealthGauge(
    value: Double,
    title: String,
    modifier: Modifier = Modifier,
    benchmarks: List<Benchmark> = emptyList(),
) {
    val anim = remember { Animatable(1f) }
    LaunchedEffect(value) {
        anim.animateTo(value.toFloat(), tween(1400, easing = EaseOutExpo))
    }
    val current = anim.value.toDouble()

    Box(modifier.aspectRatio(1.3f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val stroke = size.minDimension * 0.085f
            // The 240° arc only spans 1.5 radii vertically, so size and center it on that extent.
            val diameter = minOf(size.width - stroke * 2.6f, (size.height - stroke * 2.4f) / 0.75f)
            val cy = size.height / 2 + diameter * 0.125f
            val topLeft = Offset((size.width - diameter) / 2, cy - diameter / 2)
            val arcSize = Size(diameter, diameter)
            val center = Offset(topLeft.x + diameter / 2, topLeft.y + diameter / 2)
            val radius = diameter / 2

            // Dim gradient track in small segments so the color follows the health scale.
            val steps = 90
            for (i in 0 until steps) {
                val s = 1.0 + 9.0 * i / steps
                drawArc(
                    color = healthColor(s).copy(alpha = 0.18f),
                    startAngle = START_ANGLE + SWEEP * i / steps,
                    sweepAngle = SWEEP / steps + 0.6f,
                    useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Butt),
                )
            }
            // Value arc, segment-colored as well.
            val filled = ((current - 1.0) / 9.0 * steps).toInt().coerceIn(0, steps)
            for (i in 0 until filled) {
                val s = 1.0 + 9.0 * i / steps
                drawArc(
                    color = healthColor(s),
                    startAngle = START_ANGLE + SWEEP * i / steps,
                    sweepAngle = SWEEP / steps + 0.6f,
                    useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Butt),
                )
            }
            // Glowing end cap
            val endAngle = Math.toRadians(angleFor(current).toDouble())
            val cap = Offset(center.x + radius * cos(endAngle).toFloat(), center.y + radius * sin(endAngle).toFloat())
            drawCircle(healthColor(current).copy(alpha = 0.25f), stroke * 1.1f, cap)
            drawCircle(healthColor(current), stroke * 0.62f, cap)
            drawCircle(Cs.Bg, stroke * 0.25f, cap)

            // Benchmark ticks outside the arc
            benchmarks.forEach { b ->
                val a = Math.toRadians(angleFor(b.value).toDouble())
                val r1 = radius + stroke * 0.75f
                val r2 = radius + stroke * 1.25f
                drawLine(
                    color = if (b.type == "ai-readiness") Cs.Aqua else Cs.TextSecondary,
                    start = Offset(center.x + r1 * cos(a).toFloat(), center.y + r1 * sin(a).toFloat()),
                    end = Offset(center.x + r2 * cos(a).toFloat(), center.y + r2 * sin(a).toFloat()),
                    strokeWidth = 2.5f, cap = StrokeCap.Round,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 20.dp)) {
            Text(
                text = "%.1f".format(current),
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                color = Cs.TextPrimary,
            )
            Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Cs.TextSecondary)
        }
    }
}
