package com.codescene.handy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codescene.handy.data.FileInfo
import com.codescene.handy.data.HealthMetric
import com.codescene.handy.data.PrOutcome
import com.codescene.handy.data.ProjectReport
import com.codescene.handy.data.RefactoringFile
import com.codescene.handy.ui.charts.DistributionBar
import com.codescene.handy.ui.charts.HealthGauge
import com.codescene.handy.ui.charts.HotspotTreemap
import com.codescene.handy.ui.charts.PrScatter
import com.codescene.handy.ui.charts.Slope
import com.codescene.handy.ui.charts.Sparkline
import com.codescene.handy.ui.charts.TreemapSize
import com.codescene.handy.ui.charts.TrendChart
import com.codescene.handy.ui.charts.TrendSeries
import com.codescene.handy.ui.charts.UpliftSlopeChart
import com.codescene.handy.ui.charts.prStatusColor
import com.codescene.handy.ui.theme.Cs
import com.codescene.handy.ui.theme.classificationLabel
import com.codescene.handy.ui.theme.healthColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private fun day(s: String): LocalDate = LocalDate.parse(s.take(10))
private val monthYear = DateTimeFormatter.ofPattern("MMM yyyy")

// ============================== Overview ==============================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewTab(r: ProjectReport) {
    val ch = r.assess.codeHealth
    val ticks = r.assess.benchmarks?.benchmarks.orEmpty().filter { it.id in setOf("industry-average", "healthy-code", "ai-friendly") }
    TabColumn {
        CsCard {
            Row(Modifier.fillMaxWidth()) {
                GaugeColumn("Average", ch.averageCodeHealth, ticks, ch.aiReadinessContext?.averageCodeHealth?.interpretation?.label, Modifier.weight(1f))
                GaugeColumn("Hotspots", ch.hotspotCodeHealth, ticks, ch.aiReadinessContext?.hotspotCodeHealth?.interpretation?.label, Modifier.weight(1f))
            }
            ch.comparisonPeriod?.let {
                Text(
                    "Change since ${day(it.from).format(monthYear)}",
                    fontSize = 11.sp, color = Cs.TextMuted, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }

        TrendCard(r)
        HealthMixCard(r)
        UpliftCard(r)
        AlertsCard(r)

        CsCard {
            SectionHeader("Languages", "What the analysis covered")
            val total = ch.languages.sumOf { it.linesOfCode }.coerceAtLeast(1)
            val palette = listOf(Cs.Aqua, Cs.Teal, Cs.Blue, Cs.Violet, Cs.TextSecondary)
            DistributionBar(ch.languages.mapIndexed { i, l -> palette[i % palette.size] to l.linesOfCode.toDouble() })
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ch.languages.forEachIndexed { i, l ->
                    LegendDot(palette[i % palette.size], "${l.name} ${l.linesOfCode * 100 / total}%")
                }
            }
        }
    }
}

@Composable
private fun GaugeColumn(title: String, m: HealthMetric, ticks: List<com.codescene.handy.data.Benchmark>, ai: String?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        HealthGauge(m.value, title, benchmarks = ticks)
        Row(verticalAlignment = Alignment.CenterVertically) {
            m.delta?.let { Pill(it.signed(), if (it >= 0) Cs.Green else Cs.Red) }
        }
        Spacer(Modifier.height(6.dp))
        Text(classificationLabel(m.classification), color = healthColor(m.value), fontWeight = FontWeight.Medium, fontSize = 14.sp)
        ai?.let { Text(it, color = Cs.Aqua, fontSize = 12.sp) }
        m.nextGoal?.let { Text("Next: ${it.label} (${it.value.toInt()})", color = Cs.TextMuted, fontSize = 11.sp) }
    }
}

@Composable
private fun TrendCard(r: ProjectReport) {
    val pts = r.trend.series
    if (pts.isEmpty()) return
    val end = day(pts.last().date)
    var range by remember { mutableStateOf(45L) }
    val from = if (range == 0L) day(pts.first().date) else end.minusDays(range)
    val avg = pts.mapNotNull { p -> p.averageCodeHealth?.let { day(p.date) to it } }
    val hot = pts.mapNotNull { p -> p.hotspotCodeHealth?.let { day(p.date) to it } }
    val industry = r.assess.benchmarks?.benchmarks?.firstOrNull { it.id == "industry-average" }

    CsCard {
        SectionHeader("Trend", "Code Health over time", "Drag across the chart to inspect")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("30d" to 30L, "45d" to 45L, "All" to 0L).forEach { (label, v) ->
                Pill(label, Cs.Aqua, filled = range == v) { range = v }
            }
        }
        Spacer(Modifier.height(12.dp))
        TrendChart(
            series = listOf(
                TrendSeries("Average", Cs.Aqua, avg, fill = true),
                TrendSeries("Hotspots", Cs.TextPrimary, hot, fill = false),
            ),
            from = from, to = end,
            referenceLines = listOfNotNull(industry?.let { "Industry avg ${it.value}" to it.value }),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot(Cs.Aqua, "Average")
            LegendDot(Cs.TextPrimary, "Hotspots")
        }
    }
}

@Composable
private fun HealthMixCard(r: ProjectReport) {
    val files = r.files.files.filter { it.codeHealth != null }
    val byClass = files.groupBy { it.codeHealth!!.classification }.mapValues { (_, v) -> v.sumOf { it.linesOfCode }.toDouble() }
    val s = r.files.summary
    CsCard {
        SectionHeader("Health mix", "Where your code stands", "Lines of code in the ${files.size} most changed files")
        DistributionBar(
            listOf(
                Cs.Green to (byClass["healthy-code"] ?: 0.0),
                Cs.Yellow to (byClass["problematic-code"] ?: 0.0),
                Cs.Red to (byClass["unhealthy-code"] ?: 0.0),
            ),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LegendDot(Cs.Green, "Healthy"); LegendDot(Cs.Yellow, "Problematic"); LegendDot(Cs.Red, "Unhealthy")
        }
        if (s != null) {
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth()) {
                Stat("${s.totalFiles}", "Files", Modifier.weight(1f))
                Stat("${s.hotspotCount}", "Hotspots", Modifier.weight(1f), Cs.Orange)
                Stat("${s.healthyHotspotCount}", "Healthy hotspots", Modifier.weight(1f), Cs.Green)
                Stat("${s.upliftTargetCount}", "Uplift targets", Modifier.weight(1f), Cs.Aqua)
            }
        }
    }
}

@Composable
private fun UpliftCard(r: ProjectReport) {
    val withHistory = r.files.files.filter { (it.codeHealth?.series?.size ?: 0) >= 2 }
    if (withHistory.isEmpty()) return
    val slopes = withHistory.map { Slope(it.fileName, it.codeHealth!!.series.first().value, it.codeHealth.value) }
    val improved = slopes.count { it.after - it.before >= 1.0 }
    val declined = slopes.count { it.before - it.after >= 0.5 }
    val firstDate = withHistory.minOf { day(it.codeHealth!!.series.first().date) }
    CsCard {
        SectionHeader("A year of change", "Before and after, file by file", "Each line is a frequently changed file")
        UpliftSlopeChart(slopes, beforeLabel = firstDate.format(monthYear), afterLabel = "Now")
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Stat("$improved", "files up 1+ points", Modifier.weight(1f), Cs.Green)
            Stat("$declined", "files declined", Modifier.weight(1f), Cs.Red)
            Stat("${withHistory.size}", "files tracked", Modifier.weight(1f))
        }
    }
}

@Composable
private fun AlertsCard(r: ProjectReport) {
    CsCard {
        SectionHeader("Alerts", "What needs attention")
        if (r.alerts.alerts.isEmpty()) {
            Text(r.alerts.message ?: "No alerts. Nice.", color = Cs.Green)
        }
        r.alerts.alerts.forEachIndexed { i, a ->
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Cs.CardBorder)
            Text(a.description ?: a.name, color = Cs.TextPrimary, fontWeight = FontWeight.Medium)
            a.explanation?.let { Text(it, color = Cs.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp)) }
            Spacer(Modifier.height(8.dp))
            a.details.take(5).forEach { d ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(d.name.substringAfterLast('/'), color = Cs.TextPrimary, fontSize = 13.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                    val spark = listOfNotNull(d.year, d.month, d.now)
                    if (spark.size >= 2) Sparkline(spark, Modifier.width(56.dp))
                    Spacer(Modifier.width(10.dp))
                    d.now?.let { HealthBadge(it) }
                }
            }
            if (a.details.size > 5) Text("+ ${a.details.size - 5} more", color = Cs.TextMuted, fontSize = 12.sp)
        }
    }
}

// ============================== Hotspots ==============================

@Composable
fun HotspotsTab(r: ProjectReport) {
    var sizeBy by remember { mutableStateOf(TreemapSize.CHANGES) }
    var selected by remember { mutableStateOf<FileInfo?>(null) }
    TabColumn {
        CsCard {
            SectionHeader("Hotspot map", "Where development happens", "Area shows ${sizeBy.label.lowercase()}, color shows Code Health. Outlined cells are uplift targets.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TreemapSize.entries.forEach { s -> Pill(s.label, Cs.Aqua, filled = sizeBy == s) { sizeBy = s; selected = null } }
            }
            Spacer(Modifier.height(12.dp))
            HotspotTreemap(r.files.files, sizeBy, selected, { selected = it })
            Spacer(Modifier.height(10.dp))
            HealthScaleLegend()
        }
        selected?.let { FileDetail(it) } ?: CsCard {
            Text("Tap a file in the map for details", color = Cs.TextSecondary)
        }
        CsCard {
            SectionHeader("Top hotspots", "Most frequently changed files")
            r.files.files.take(12).forEachIndexed { i, f ->
                if (i > 0) HorizontalDivider(color = Cs.CardBorder)
                Row(
                    Modifier.fillMaxWidth().clickable { selected = f }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${i + 1}", color = Cs.TextMuted, fontSize = 12.sp, modifier = Modifier.width(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.fileName, color = Cs.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
                        Text("${f.changeFrequency} changes · ${f.linesOfCode} LOC", color = Cs.TextMuted, fontSize = 11.sp)
                    }
                    f.codeHealth?.let { h ->
                        Sparkline(h.series.map { it.value }.ifEmpty { listOf(h.value) }, Modifier.width(56.dp))
                        Spacer(Modifier.width(10.dp))
                        HealthBadge(h.value)
                    }
                }
            }
        }
    }
}

@Composable
private fun FileDetail(f: FileInfo) {
    val h = f.codeHealth ?: return
    CsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(f.fileName, style = MaterialTheme.typography.titleLarge, color = Cs.TextPrimary, fontFamily = FontFamily.Monospace)
                Text(f.parentPath ?: "", color = Cs.TextMuted, fontSize = 12.sp)
            }
            HealthBadge(h.value)
        }
        Spacer(Modifier.height(12.dp))
        if (h.series.size >= 2) {
            Sparkline(h.series.map { it.value }, Modifier.fillMaxWidth(), height = 48.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(h.series.first().date.take(10), fontSize = 10.sp, color = Cs.TextMuted)
                Text("Now", fontSize = 10.sp, color = Cs.TextMuted)
            }
            Spacer(Modifier.height(12.dp))
        }
        Row(Modifier.fillMaxWidth()) {
            Stat("${f.changeFrequency}", "Changes", Modifier.weight(1f))
            Stat("${f.linesOfCode}", "Lines", Modifier.weight(1f))
            Stat(
                h.trend?.direction?.replaceFirstChar { it.uppercase() } ?: "—", "Trend", Modifier.weight(1f),
                when (h.trend?.direction) { "improving" -> Cs.Green; "declining" -> Cs.Red; else -> Cs.TextPrimary },
            )
        }
        f.knowledge?.mainAuthor?.let {
            Spacer(Modifier.height(10.dp))
            Text("Main author: ${it.name}" + (it.ownership?.let { o -> " (${(o * 100).toInt()}%)" } ?: ""), color = Cs.TextSecondary, fontSize = 12.sp)
        }
    }
}

// ============================== Refactor ==============================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RefactorTab(r: ProjectReport) {
    val maxCc = r.refactorings.files.flatMap { it.recommendations }.maxOfOrNull { it.evidence?.cyclomaticComplexity ?: 0 }?.coerceAtLeast(1) ?: 1
    TabColumn {
        SectionHeader("Refactor first", "Prioritized by impact", "Hotspots ranked by change frequency, defects, size and complexity")
        r.refactorings.files.forEach { f -> RefactoringCard(f, maxCc) }
        r.refactorings.totalCount?.let {
            Text("Showing ${r.refactorings.files.size} of $it files", color = Cs.TextMuted, fontSize = 12.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RefactoringCard(f: RefactoringFile, maxCc: Int) {
    CsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(f.fileName, style = MaterialTheme.typography.titleMedium, color = Cs.TextPrimary, fontFamily = FontFamily.Monospace)
                Text("${f.changeFrequency} changes · ${f.linesOfCode} LOC", color = Cs.TextMuted, fontSize = 12.sp)
            }
            f.codeHealth?.let { HealthBadge(it.value) }
        }
        if (f.upliftTarget?.isTarget == true) {
            Spacer(Modifier.height(8.dp))
            Pill("${f.upliftTarget.type ?: ""} uplift target".trim().replaceFirstChar { it.uppercase() }, Cs.Aqua)
        }
        f.recommendations.forEach { rec ->
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("#${rec.rank}", color = Cs.Aqua, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.width(28.dp))
                Text(rec.target, color = Cs.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 14.sp, modifier = Modifier.weight(1f))
                rec.evidence?.cyclomaticComplexity?.let { Text("CC $it", color = Cs.TextSecondary, fontSize = 12.sp) }
            }
            rec.evidence?.cyclomaticComplexity?.let { cc ->
                // Complexity bar, log-ish scaled so small and huge functions are both visible.
                val frac = (kotlin.math.ln(1.0 + cc) / kotlin.math.ln(1.0 + maxCc)).toFloat()
                Box(Modifier.padding(start = 28.dp, top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Cs.Navy)) {
                    Box(
                        Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(3.dp))
                            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Cs.Yellow, Cs.Red))),
                    )
                }
            }
            if (rec.evidence?.codeHealthIssues?.isNotEmpty() == true) {
                FlowRow(
                    Modifier.padding(start = 28.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rec.evidence.codeHealthIssues.forEach { Pill(it, Cs.Orange) }
                }
            }
            rec.evidence?.let { e ->
                Text(
                    listOfNotNull(e.loc?.let { "$it lines" }, e.revisions?.let { "$it revisions" }).joinToString(" · "),
                    color = Cs.TextMuted, fontSize = 11.sp, modifier = Modifier.padding(start = 28.dp, top = 6.dp),
                )
            }
        }
    }
}

// ============================== PRs ==============================

@Composable
fun PrsTab(r: ProjectReport) {
    val prs = r.prs.outcomes.sortedBy { it.analysisDate }
    var selected by remember { mutableStateOf<PrOutcome?>(null) }
    val detected = prs.sumOf { it.statistics?.findingsDetected ?: 0 }
    val fixed = prs.sumOf { it.statistics?.findingsFixed ?: 0 }
    val ignored = prs.sumOf { it.statistics?.findingsIgnored ?: 0 }
    TabColumn {
        CsCard {
            SectionHeader("Safeguards", "Code Health in pull requests")
            Row(Modifier.fillMaxWidth()) {
                Stat("${prs.size}", "PRs", Modifier.weight(1f))
                Stat("$detected", "Findings", Modifier.weight(1f), Cs.Orange)
                Stat("$fixed", "Fixed", Modifier.weight(1f), Cs.Green)
                Stat("$ignored", "Ignored", Modifier.weight(1f), Cs.Red)
            }
            Spacer(Modifier.height(14.dp))
            val improvedPrs = prs.count { (it.codeHealth?.change ?: 0.0) > 0.0 }
            Text(
                "$improvedPrs of ${prs.size} PRs left the code healthier",
                color = Cs.TextSecondary, fontSize = 13.sp,
            )
        }
        CsCard {
            SectionHeader("Timeline", "Every PR, its impact", "Up means healthier. Bubble size shows files touched. Tap a bubble.")
            PrScatter(prs.map { day(it.analysisDate) to it }, selected, { selected = it })
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LegendDot(prStatusColor("no-issues"), "No issues")
                LegendDot(prStatusColor("resolved"), "Resolved")
                LegendDot(prStatusColor("unresolved"), "Unresolved")
            }
        }
        selected?.let { PrDetail(it) }
        CsCard {
            SectionHeader("Recent", "Latest pull requests")
            prs.reversed().take(10).forEachIndexed { i, pr ->
                if (i > 0) HorizontalDivider(color = Cs.CardBorder)
                PrRow(pr) { selected = pr }
            }
        }
    }
}

@Composable
private fun PrRow(pr: PrOutcome, onClick: () -> Unit) {
    val status = pr.interpretation?.status ?: ""
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(32.dp).clip(RoundedCornerShape(2.dp)).background(prStatusColor(status)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("PR #${pr.prId}", color = Cs.TextPrimary, fontWeight = FontWeight.Medium)
            Text("${pr.analysisDate.take(10)} · ${pr.size ?: "?"} files · ${pr.statistics?.findingsDetected ?: 0} findings", color = Cs.TextMuted, fontSize = 12.sp)
        }
        pr.codeHealth?.change?.let {
            Text(it.signed(2), color = if (it >= 0) Cs.Green else Cs.Red, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PrDetail(pr: PrOutcome) {
    val status = pr.interpretation?.status ?: ""
    CsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("PR #${pr.prId}", style = MaterialTheme.typography.titleLarge, color = Cs.TextPrimary)
                Text("${pr.repository ?: ""} · ${pr.analysisDate.take(10)}", color = Cs.TextMuted, fontSize = 12.sp)
            }
            Pill(status.replace('-', ' ').replaceFirstChar { it.uppercase() }, prStatusColor(status))
        }
        Spacer(Modifier.height(12.dp))
        val s = pr.statistics
        Row(Modifier.fillMaxWidth()) {
            Stat("${s?.findingsDetected ?: 0}", "Detected", Modifier.weight(1f))
            Stat("${s?.findingsFixed ?: 0}", "Fixed", Modifier.weight(1f), Cs.Green)
            Stat("${s?.findingsIgnored ?: 0}", "Ignored", Modifier.weight(1f), Cs.Red)
        }
        pr.codeHealth?.let { h ->
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                Stat(h.before?.let { "%.1f".format(it) } ?: "new", "Before", Modifier.weight(1f))
                Stat(h.change?.signed(2) ?: "—", "Change", Modifier.weight(1f), if ((h.change ?: 0.0) >= 0) Cs.Green else Cs.Red)
                Stat("${h.improvedFiles}/${h.degradedFiles}", "Improved/degraded", Modifier.weight(1f))
            }
            h.worst?.let {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Worst file: ", color = Cs.TextSecondary, fontSize = 12.sp)
                    Text(it.file.substringAfterLast('/'), color = Cs.TextPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                    HealthBadge(it.score)
                }
            }
        }
    }
}

