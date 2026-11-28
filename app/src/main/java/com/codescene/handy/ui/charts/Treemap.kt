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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codescene.handy.data.FileInfo
import com.codescene.handy.ui.theme.Cs
import com.codescene.handy.ui.theme.healthColor
import kotlin.math.max
import kotlin.math.min

/** Squarified treemap layout (Bruls et al.). Returns one rect per item with a positive weight. */
fun <T> squarify(items: List<Pair<T, Double>>, rect: Rect): List<Pair<T, Rect>> {
    val positive = items.filter { it.second > 0 }
    val total = positive.sumOf { it.second }
    if (positive.isEmpty() || total <= 0 || rect.width <= 0 || rect.height <= 0) return emptyList()
    val scale = rect.width.toDouble() * rect.height / total
    val queue = positive.sortedByDescending { it.second }.map { it.first to it.second * scale }

    fun worst(row: List<Pair<T, Double>>, side: Double): Double {
        val s = row.sumOf { it.second }
        val mx = row.maxOf { it.second }
        val mn = row.minOf { it.second }
        return max(side * side * mx / (s * s), s * s / (side * side * mn))
    }

    val out = mutableListOf<Pair<T, Rect>>()
    var r = rect
    var i = 0
    while (i < queue.size) {
        val side = min(r.width, r.height).toDouble()
        val row = mutableListOf(queue[i++])
        while (i < queue.size && worst(row + queue[i], side) <= worst(row, side)) row += queue[i++]
        val rowArea = row.sumOf { it.second }
        if (r.width >= r.height) {
            val w = (rowArea / r.height).toFloat()
            var y = r.top
            row.forEach { (t, a) ->
                val h = (a / w).toFloat()
                out += t to Rect(r.left, y, r.left + w, y + h); y += h
            }
            r = Rect(r.left + w, r.top, r.right, r.bottom)
        } else {
            val h = (rowArea / r.width).toFloat()
            var x = r.left
            row.forEach { (t, a) ->
                val w = (a / h).toFloat()
                out += t to Rect(x, r.top, x + w, r.top + h); x += w
            }
            r = Rect(r.left, r.top + h, r.right, r.bottom)
        }
    }
    return out
}

enum class TreemapSize(val label: String) { CHANGES("Change frequency"), LOC("Lines of code") }

/**
 * Hotspot map: files grouped by folder, area = change frequency (or LOC), color = Code Health.
 */
@Composable
fun HotspotTreemap(
    files: List<FileInfo>,
    sizeBy: TreemapSize,
    selected: FileInfo?,
    onSelect: (FileInfo?) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 440.dp,
) {
    val measurer = rememberTextMeasurer()
    val appear = remember { Animatable(0f) }
    LaunchedEffect(sizeBy) {
        appear.snapTo(0f)
        appear.animateTo(1f, tween(900, easing = EaseOutExpo))
    }

    fun weight(f: FileInfo) = when (sizeBy) {
        TreemapSize.CHANGES -> f.changeFrequency.toDouble()
        TreemapSize.LOC -> f.linesOfCode.toDouble()
    }

    val groups = remember(files) {
        files.filter { it.codeHealth != null }.groupBy { (it.parentPath ?: "").substringAfter('/', it.parentPath ?: "") }
    }
    // Last drawn layout, used for hit-testing taps. Mutated in place so the gesture lambda sees updates.
    val lastLayout = remember { mutableListOf<Pair<FileInfo, Rect>>() }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(files, sizeBy) {
                detectTapGestures { pos ->
                    onSelect(lastLayout.firstOrNull { it.second.contains(pos) }?.first)
                }
            },
    ) {
        val bounds = Rect(0f, 0f, size.width, size.height)
        val groupRects = squarify(groups.map { (k, v) -> k to v.sumOf { weight(it) } }, bounds)
        val layout = mutableListOf<Pair<FileInfo, Rect>>()
        val gap = 1.5.dp.toPx()
        val header = 16.dp.toPx()

        groupRects.forEach { (name, gr) ->
            val showHeader = gr.height > header * 3 && gr.width > 60.dp.toPx()
            val inner = Rect(gr.left + gap, gr.top + (if (showHeader) header else gap), gr.right - gap, gr.bottom - gap)
            drawRoundRect(Cs.Navy, Offset(gr.left + 1, gr.top + 1), Size(gr.width - 2, gr.height - 2), CornerRadius(8f))
            if (showHeader) {
                val t = measurer.measure(
                    name.ifEmpty { "/" }.uppercase(),
                    TextStyle(color = Cs.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp),
                    overflow = TextOverflow.Ellipsis, maxLines = 1,
                    constraints = Constraints(maxWidth = (gr.width - 12.dp.toPx()).toInt().coerceAtLeast(1)),
                )
                drawText(t, topLeft = Offset(gr.left + 6.dp.toPx(), gr.top + 3.dp.toPx()))
            }
            layout += squarify(groups.getValue(name).map { it to weight(it) }, inner)
        }
        lastLayout.clear(); lastLayout.addAll(layout)

        val a = appear.value
        layout.forEach { (f, r) ->
            val score = f.codeHealth!!.value
            // Grow each cell from its center during the intro animation.
            val cx = r.center.x; val cy = r.center.y
            val w = (r.width - gap) * a; val h = (r.height - gap) * a
            if (w <= 0f || h <= 0f) return@forEach
            val tl = Offset(cx - w / 2, cy - h / 2)
            val color = healthColor(score)
            val isSel = selected?.path == f.path
            drawRoundRect(color.copy(alpha = if (selected == null || isSel) 0.9f else 0.35f), tl, Size(w, h), CornerRadius(6f))
            if (f.upliftTarget?.isTarget == true) {
                drawRoundRect(Color.White.copy(alpha = 0.9f), tl, Size(w, h), CornerRadius(6f), style = Stroke(1.5.dp.toPx()))
            }
            if (isSel) drawRoundRect(Color.White, tl, Size(w, h), CornerRadius(6f), style = Stroke(3.dp.toPx()))
            if (a > 0.95f && w > 48.dp.toPx() && h > 22.dp.toPx()) {
                val t = measurer.measure(
                    f.fileName,
                    TextStyle(color = Cs.Bg, fontSize = if (h > 50.dp.toPx() && w > 90.dp.toPx()) 12.sp else 10.sp, fontWeight = FontWeight.Medium),
                    overflow = TextOverflow.Ellipsis, maxLines = 1,
                    constraints = Constraints(maxWidth = (w - 8.dp.toPx()).toInt().coerceAtLeast(1)),
                )
                drawText(t, topLeft = Offset(tl.x + 4.dp.toPx(), tl.y + 3.dp.toPx()))
            }
        }
    }
}
