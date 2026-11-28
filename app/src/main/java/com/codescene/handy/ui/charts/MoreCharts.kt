package com.codescene.handy.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codescene.handy.data.PrOutcome
import com.codescene.handy.ui.theme.Cs
import com.codescene.handy.ui.theme.healthColor
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.sqrt

data class Slope(val name: String, val before: Double, val after: Double)

/**
 * Before → after slope chart. Each line is one file; the right ends animate up (or down)
 * from their old score to today's, which makes an uplift visible at a glance.
 */
@Composable
fun UpliftSlopeChart(
    slopes: List<Slope>,
    beforeLabel: String,
    afterLabel: String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val t = remember { Animatable(0f) }
    LaunchedEffect(slopes) { t.snapTo(0f); t.animateTo(1f, tween(1800, easing = EaseOutExpo)) }

    Canvas(modifier.fillMaxWidth().height(280.dp)) {
        val left = 56.dp.toPx(); val right = size.width - 56.dp.toPx()
        val top = 22.dp.toPx(); val bottom = size.height - 10.dp.toPx()
        fun y(v: Double) = bottom - (bottom - top) * ((v - 1.0) / 9.0).toFloat()

        val labelStyle = TextStyle(color = Cs.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
        listOf(beforeLabel to left, afterLabel to right).forEach { (txt, x) ->
            val m = measurer.measure(txt.uppercase(), labelStyle)
            drawText(m, topLeft = Offset(x - m.size.width / 2, 0f))
            drawLine(Cs.CardBorder, Offset(x, top), Offset(x, bottom), 2f)
        }
        listOf(1, 4, 9).forEach { v ->
            val yy = y(v.toDouble())
            val m = measurer.measure(v.toString(), TextStyle(color = Cs.TextMuted, fontSize = 10.sp))
            drawText(m, topLeft = Offset(left - m.size.width - 10.dp.toPx(), yy - m.size.height / 2))
            drawLine(Cs.CardBorder.copy(alpha = 0.5f), Offset(left, yy), Offset(right, yy), 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f)))
        }
        // Draw biggest movers last so they sit on top.
        slopes.sortedBy { abs(it.after - it.before) }.forEach { s ->
            val now = s.before + (s.after - s.before) * t.value
            val color = healthColor(now)
            val moved = abs(s.after - s.before) > 0.5
            drawLine(
                color.copy(alpha = if (moved) 0.75f else 0.25f),
                Offset(left, y(s.before)), Offset(right, y(now)),
                strokeWidth = if (moved) 2.5f else 1.5f, cap = StrokeCap.Round,
            )
            drawCircle(healthColor(s.before), 3.dp.toPx(), Offset(left, y(s.before)))
            drawCircle(color, 3.5.dp.toPx(), Offset(right, y(now)))
        }
    }
}

/** Tiny line chart for list rows. */
@Composable
fun Sparkline(values: List<Double>, modifier: Modifier = Modifier, height: Dp = 28.dp) {
    Canvas(modifier.height(height)) {
        if (values.size < 2) {
            values.firstOrNull()?.let { drawCircle(healthColor(it), 3.dp.toPx(), Offset(size.width, size.height / 2)) }
            return@Canvas
        }
        fun y(v: Double) = size.height - size.height * ((v - 1.0) / 9.0).toFloat()
        val step = size.width / (values.size - 1)
        val path = Path().apply {
            moveTo(0f, y(values[0]))
            values.drop(1).forEachIndexed { i, v -> lineTo(step * (i + 1), y(v)) }
        }
        drawPath(path, healthColor(values.last()), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(healthColor(values.last()), 3.dp.toPx(), Offset(size.width, y(values.last())))
    }
}

/** Animated stacked bar: share of code that is Healthy / Problematic / Unhealthy. */
@Composable
fun DistributionBar(parts: List<Pair<Color, Double>>, modifier: Modifier = Modifier) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(parts) { t.snapTo(0f); t.animateTo(1f, tween(1000, easing = EaseOutExpo)) }
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val total = parts.sumOf { it.second }.takeIf { it > 0 } ?: return@Canvas
        drawRoundRect(Cs.Navy, size = size, cornerRadius = CornerRadius(size.height / 2))
        var x = 0f
        val gap = 2.dp.toPx()
        parts.forEach { (color, v) ->
            val w = (size.width * (v / total).toFloat() * t.value)
            if (w > gap) drawRoundRect(color, Offset(x, 0f), Size(w - gap, size.height), CornerRadius(size.height / 2))
            x += w
        }
    }
}

fun prStatusColor(status: String): Color = when (status) {
    "no-issues" -> Cs.Green
    "resolved" -> Cs.Aqua
    else -> Cs.Orange
}

/**
 * PR safeguard timeline: x = analysis date, y = Code Health change of touched code,
 * bubble area = files in the PR, color = outcome.
 */
@Composable
fun PrScatter(
    prs: List<Pair<LocalDate, PrOutcome>>,
    selected: PrOutcome?,
    onSelect: (PrOutcome?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val t = remember { Animatable(0f) }
    LaunchedEffect(prs) { t.snapTo(0f); t.animateTo(1f, tween(1100, easing = EaseOutExpo)) }
    val hits = remember { mutableListOf<Pair<PrOutcome, Offset>>() }

    Canvas(
        modifier.fillMaxWidth().height(260.dp).pointerInput(prs) {
            detectTapGestures { pos ->
                onSelect(hits.minByOrNull { (it.second - pos).getDistance() }
                    ?.takeIf { (it.second - pos).getDistance() < 40.dp.toPx() }?.first)
            }
        },
    ) {
        if (prs.isEmpty()) return@Canvas
        val from = prs.minOf { it.first }; val to = prs.maxOf { it.first }
        val days = ChronoUnit.DAYS.between(from, to).coerceAtLeast(1).toFloat()
        val maxAbs = (prs.maxOf { abs(it.second.codeHealth?.change ?: 0.0) }).coerceAtLeast(0.5)
        val plot = Rect(30.dp.toPx(), 12.dp.toPx(), size.width - 16.dp.toPx(), size.height - 22.dp.toPx())
        fun x(d: LocalDate) = plot.left + plot.width * ChronoUnit.DAYS.between(from, d) / days
        fun y(c: Double) = plot.center.y - (plot.height / 2) * (c / maxAbs).toFloat()

        // Positive half tinted green, negative half red.
        drawRect(Cs.Green.copy(alpha = 0.05f), Offset(plot.left, plot.top), Size(plot.width, plot.height / 2))
        drawRect(Cs.Red.copy(alpha = 0.06f), Offset(plot.left, plot.center.y), Size(plot.width, plot.height / 2))
        drawLine(Cs.TextMuted, Offset(plot.left, plot.center.y), Offset(plot.right, plot.center.y), 1.5f)
        val axis = TextStyle(color = Cs.TextMuted, fontSize = 10.sp)
        listOf("+%.1f".format(maxAbs) to plot.top, "0" to plot.center.y, "-%.1f".format(maxAbs) to plot.bottom).forEach { (s, yy) ->
            val m = measurer.measure(s, axis)
            drawText(m, topLeft = Offset(plot.left - m.size.width - 4.dp.toPx(), yy - m.size.height / 2))
        }
        val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMM")
        listOf(from to plot.left, to to plot.right).forEachIndexed { i, (d, xx) ->
            val m = measurer.measure(d.format(fmt), axis)
            drawText(m, topLeft = Offset(if (i == 0) xx else xx - m.size.width, plot.bottom + 5.dp.toPx()))
        }

        hits.clear()
        // Jitter PRs on the same day slightly so they don't fully overlap.
        val sameDay = mutableMapOf<LocalDate, Int>()
        prs.forEach { (d, pr) ->
            val n = sameDay.getOrDefault(d, 0); sameDay[d] = n + 1
            val change = pr.codeHealth?.change ?: 0.0
            val p = Offset(x(d) + n * 5.dp.toPx(), plot.center.y + (y(change) - plot.center.y) * t.value)
            val r = (4.dp.toPx() + sqrt((pr.size ?: 1).toFloat()) * 1.6.dp.toPx()) * t.value
            val c = prStatusColor(pr.interpretation?.status ?: "")
            val isSel = selected?.prId == pr.prId
            drawCircle(c.copy(alpha = if (selected == null || isSel) 0.35f else 0.12f), r, p)
            drawCircle(c.copy(alpha = if (selected == null || isSel) 1f else 0.4f), r, p, style = Stroke(2.dp.toPx()))
            if (isSel) drawCircle(Color.White, r + 3.dp.toPx(), p, style = Stroke(2.dp.toPx()))
            hits += pr to p
        }
    }
}
