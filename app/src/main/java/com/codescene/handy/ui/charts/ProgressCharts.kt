package com.codescene.handy.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codescene.handy.ui.theme.Cs

/**
 * Donut of the code's Code Health mix, healthy share first (clockwise from 12 o'clock),
 * so the green arc is the campaign's progress.
 */
@Composable
fun ProgressRing(parts: List<Pair<Color, Double>>, modifier: Modifier = Modifier, diameter: Dp = 150.dp, stroke: Dp = 16.dp) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(parts) { t.snapTo(0f); t.animateTo(1f, tween(1400, easing = EaseOutExpo)) }
    Canvas(modifier.size(diameter)) {
        val sw = stroke.toPx()
        val inset = sw / 2
        val arcSize = Size(size.width - sw, size.height - sw)
        drawArc(Cs.Navy, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(sw))
        val total = parts.sumOf { it.second }.takeIf { it > 0 } ?: return@Canvas
        val gap = 2.5f
        var start = -90f
        parts.forEach { (color, v) ->
            val sweep = (360f * (v / total).toFloat()) * t.value
            if (sweep > gap) drawArc(color, start + gap / 2, sweep - gap, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Butt))
            start += sweep
        }
    }
}

/** Thin progress bar with an optional tick marking where the value stood earlier. */
@Composable
fun ProgressBar(fraction: Double, color: Color, modifier: Modifier = Modifier, earlier: Double? = null) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(fraction) { t.snapTo(0f); t.animateTo(1f, tween(1100, easing = EaseOutExpo)) }
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Cs.Navy, size = size, cornerRadius = r)
        val w = size.width * fraction.coerceIn(0.0, 1.0).toFloat() * t.value
        if (w > 0f) drawRoundRect(color, size = Size(w.coerceAtLeast(size.height), size.height), cornerRadius = r)
        earlier?.let {
            val x = size.width * it.coerceIn(0.0, 1.0).toFloat()
            drawLine(Cs.TextPrimary.copy(alpha = 0.8f), Offset(x, -2f), Offset(x, size.height + 2f), strokeWidth = 2.dp.toPx())
        }
    }
}

/** Stacked bar for one area: healthy, problematic and unhealthy lines, scaled to the largest area. */
@Composable
fun AreaBar(healthy: Int, problematic: Int, unhealthy: Int, scaleMax: Int, modifier: Modifier = Modifier) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(scaleMax) { t.snapTo(0f); t.animateTo(1f, tween(1000, easing = EaseOutExpo)) }
    Canvas(modifier.fillMaxWidth().height(12.dp)) {
        if (scaleMax <= 0) return@Canvas
        val gap = 2.dp.toPx()
        var x = 0f
        listOf(Cs.Green to healthy, Cs.Yellow to problematic, Cs.Red to unhealthy).forEach { (c, v) ->
            val w = size.width * (v.toFloat() / scaleMax) * t.value
            if (w > gap) drawRoundRect(c, Offset(x, 0f), Size(w - gap, size.height), CornerRadius(3.dp.toPx()))
            x += w
        }
    }
}
