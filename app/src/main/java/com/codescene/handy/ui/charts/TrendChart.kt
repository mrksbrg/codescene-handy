package com.codescene.handy.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codescene.handy.ui.theme.Cs
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class TrendSeries(val label: String, val color: Color, val values: List<Pair<LocalDate, Double>>, val fill: Boolean)

private val dayFmt = DateTimeFormatter.ofPattern("d MMM")
private val fullFmt = DateTimeFormatter.ofPattern("d MMM yyyy")

/**
 * Time-scaled Code Health trend on a 1..10 axis with Unhealthy/Problematic/Healthy bands.
 * Lines animate in left-to-right; drag anywhere to scrub.
 */
@Composable
fun TrendChart(
    series: List<TrendSeries>,
    from: LocalDate,
    to: LocalDate,
    modifier: Modifier = Modifier,
    referenceLines: List<Pair<String, Double>> = emptyList(),
) {
    val measurer = rememberTextMeasurer()
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(series, from) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(1200, easing = EaseOutExpo))
    }
    var scrubX by remember { mutableStateOf<Float?>(null) }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(240.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { scrubX = it.x },
                    onHorizontalDrag = { change, _ -> scrubX = change.position.x },
                    onDragEnd = { scrubX = null },
                    onDragCancel = { scrubX = null },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = { scrubX = it.x; tryAwaitRelease(); scrubX = null })
            },
    ) {
        val left = 34.dp.toPx()
        val right = size.width - 8.dp.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - 22.dp.toPx()
        val plot = Rect(left, top, right, bottom)
        val totalDays = ChronoUnit.DAYS.between(from, to).coerceAtLeast(1).toFloat()

        fun x(d: LocalDate) = plot.left + plot.width * (ChronoUnit.DAYS.between(from, d) / totalDays)
        fun y(v: Double) = plot.bottom - plot.height * ((v - 1.0) / 9.0).toFloat()

        // Health bands
        val bands = listOf(1.0 to 4.0 to Cs.Red, 4.0 to 9.0 to Cs.Yellow, 9.0 to 10.0 to Cs.Green)
        bands.forEach { (range, color) ->
            drawRect(
                color.copy(alpha = 0.07f),
                topLeft = Offset(plot.left, y(range.second)),
                size = Size(plot.width, y(range.first) - y(range.second)),
            )
        }
        // Y axis labels / grid
        val axisStyle = TextStyle(color = Cs.TextMuted, fontSize = 10.sp)
        listOf(1, 4, 9, 10).forEach { v ->
            val yy = y(v.toDouble())
            drawLine(Cs.CardBorder, Offset(plot.left, yy), Offset(plot.right, yy), 1f)
            val t = measurer.measure(v.toString(), axisStyle)
            drawText(t, topLeft = Offset(plot.left - t.size.width - 6.dp.toPx(), yy - t.size.height / 2))
        }
        // Reference lines (benchmarks)
        referenceLines.forEach { (label, v) ->
            val yy = y(v)
            drawLine(
                Cs.Aqua.copy(alpha = 0.55f), Offset(plot.left, yy), Offset(plot.right, yy), 1.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
            )
            val t = measurer.measure(label, TextStyle(color = Cs.Aqua, fontSize = 9.sp))
            drawText(t, topLeft = Offset(plot.left + 4.dp.toPx(), yy - t.size.height - 1.dp.toPx()))
        }
        // X labels
        listOf(from, to).forEachIndexed { i, d ->
            val t = measurer.measure(d.format(if (i == 0) fullFmt else dayFmt), axisStyle)
            val xx = if (i == 0) plot.left else plot.right - t.size.width
            drawText(t, topLeft = Offset(xx, plot.bottom + 5.dp.toPx()))
        }

        // Lines, revealed left→right
        clipRect(plot.left - 6f, 0f, plot.left + (plot.width + 12f) * reveal.value, size.height) {
            series.forEach { s ->
                val pts = s.values.filter { !it.first.isBefore(from) && !it.first.isAfter(to) }
                if (pts.size < 2) return@forEach
                val path = Path().apply {
                    moveTo(x(pts.first().first), y(pts.first().second))
                    pts.drop(1).forEach { (d, v) -> lineTo(x(d), y(v)) }
                }
                if (s.fill) {
                    val area = Path().apply {
                        addPath(path)
                        lineTo(x(pts.last().first), plot.bottom)
                        lineTo(x(pts.first().first), plot.bottom)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(s.color.copy(alpha = 0.35f), Color.Transparent), plot.top, plot.bottom))
                }
                drawPath(path, s.color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val last = pts.last()
                drawCircle(s.color, 4.5.dp.toPx(), Offset(x(last.first), y(last.second)))
            }
        }

        // Scrubber
        scrubX?.let { sx ->
            val clamped = sx.coerceIn(plot.left, plot.right)
            val day = from.plusDays(((clamped - plot.left) / plot.width * totalDays).toLong())
            drawLine(Cs.TextSecondary, Offset(clamped, plot.top), Offset(clamped, plot.bottom), 1.5f)
            val lines = mutableListOf(day.format(fullFmt))
            series.forEach { s ->
                val nearest = s.values.filter { !it.first.isAfter(day) }.maxByOrNull { it.first } ?: return@forEach
                lines += "${s.label}  %.2f".format(nearest.second)
                drawCircle(s.color, 5.dp.toPx(), Offset(clamped, y(nearest.second)))
                drawCircle(Cs.Bg, 2.dp.toPx(), Offset(clamped, y(nearest.second)))
            }
            val text = measurer.measure(lines.joinToString("\n"), TextStyle(color = Cs.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium))
            val pad = 8.dp.toPx()
            val boxW = text.size.width + pad * 2
            val boxX = if (clamped + boxW + 10f > plot.right) clamped - boxW - 10f else clamped + 10f
            drawRoundRect(Cs.Navy.copy(alpha = 0.95f), Offset(boxX, plot.top + 4f), Size(boxW, text.size.height + pad * 2), CornerRadius(12f))
            drawText(text, topLeft = Offset(boxX + pad, plot.top + 4f + pad))
        }
    }
}
