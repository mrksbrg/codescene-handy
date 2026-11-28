package com.codescene.handy.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codescene.handy.data.Area
import com.codescene.handy.data.Campaign
import com.codescene.handy.data.CampaignGoal
import com.codescene.handy.data.Cluster
import com.codescene.handy.data.Crossing
import com.codescene.handy.data.FileInfo
import com.codescene.handy.data.Finding
import com.codescene.handy.data.ProjectReport
import com.codescene.handy.ui.Loadable
import com.codescene.handy.ui.charts.AreaBar
import com.codescene.handy.ui.charts.ProgressBar
import com.codescene.handy.ui.charts.ProgressRing
import com.codescene.handy.ui.charts.TrendChart
import com.codescene.handy.ui.charts.TrendSeries
import com.codescene.handy.ui.theme.Cs
import com.codescene.handy.ui.theme.healthColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Campaign goal and on-demand file findings, passed down from the view model. */
data class CampaignUi(
    val goal: CampaignGoal = CampaignGoal(),
    val onGoalChange: (CampaignGoal) -> Unit = {},
    val findings: Map<String, Loadable<List<Finding>>> = emptyMap(),
    val onLoadFindings: (String) -> Unit = {},
)

private val monthFmt = DateTimeFormatter.ofPattern("MMM yyyy")
private val dayFmt = DateTimeFormatter.ofPattern("d MMM")
private fun day(s: String): LocalDate = LocalDate.parse(s.take(10))

/** Lines of code in score bands relative to the target: done, Healthy but short of it, Problematic, Unhealthy. */
private val NearlyColor = Cs.Green.copy(alpha = 0.4f)

/** 233930 → "234k", 950 → "950". */
private fun lines(n: Int): String = when {
    n >= 100_000 -> "${(n + 500) / 1000}k"
    n >= 1_000 -> "%.1fk".format(n / 1000.0)
    else -> "$n"
}

private fun files(n: Int) = if (n == 1) "1 file" else "$n files"

@Composable
fun CampaignTab(r: ProjectReport, ui: CampaignUi = CampaignUi()) {
    val c = remember(r, ui.goal) { Campaign.from(r.allFiles, r.project.repositories.size, ui.goal) }
    var editing by remember { mutableStateOf(false) }
    if (editing) GoalDialog(c, onSave = { ui.onGoalChange(it); editing = false }, onDismiss = { editing = false })
    TabColumn {
        HeroCard(c, r.allFilesComplete, onEdit = { editing = true })
        MilestonesCard(c, r)
        BlockersCard(c, r.project.id, ui)
        MomentumCard(r, scoped = c.goal.scope != null)
        ThisMonthCard(c)
        if (c.areas.size > 1) AreasCard(c) else RemainingCard(c)
        TargetsCard(c)
    }
}

// ------------------------------------------------------------------ hero

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroCard(c: Campaign, complete: Boolean, onEdit: () -> Unit) {
    val t = c.goal.targetLabel
    CsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("Uplift campaign", Modifier.weight(1f))
            Pill("Edit goal", Cs.Aqua) { onEdit() }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (c.done) "Goal reached" else "${lines(c.mix.remaining)} lines left to uplift",
            fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Cs.TextPrimary,
        )
        Text(
            if (c.goal.scope == null) "Goal: every file at Code Health $t" else "Goal: every file in ${c.goal.scope} at Code Health $t",
            fontSize = 13.sp, color = Cs.TextSecondary,
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                ProgressRing(
                    listOf(
                        Cs.Green to c.mix.done.toDouble(),
                        NearlyColor to c.mix.nearly.toDouble(),
                        Cs.Yellow to c.mix.problematic.toDouble(),
                        Cs.Red to c.mix.unhealthy.toDouble(),
                    ),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(c.doneShare * 100).toInt()}%", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Cs.TextPrimary)
                    Text("at $t", fontSize = 12.sp, color = Cs.TextSecondary)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("${c.fileCount - c.doneFileCount}", "of ${c.fileCount} files below $t")
                if (c.restructured) {
                    if (c.remainingMonthAgo != null) Stat(lines(c.reachedLines), "lines reached $t in 30 days", color = Cs.Green)
                } else {
                    c.netChange?.let { net ->
                        Stat(
                            (if (net >= 0) "−" else "+") + lines(kotlin.math.abs(net)),
                            "lines left, change in 30 days",
                            color = if (net > 0) Cs.Green else if (net < 0) Cs.Red else Cs.TextPrimary,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LegendDot(Cs.Green, "At $t ${lines(c.mix.done)}")
            if (c.goal.target > Campaign.HEALTHY) LegendDot(NearlyColor, "9 to $t ${lines(c.mix.nearly)}")
            LegendDot(Cs.Yellow, "Problematic ${lines(c.mix.problematic)}")
            LegendDot(Cs.Red, "Unhealthy ${lines(c.mix.unhealthy)}")
        }
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = Cs.CardBorder)
        Spacer(Modifier.height(12.dp))
        val eta = c.eta
        val (headline, detail) = when {
            c.done -> "Campaign complete" to "Keep it there: watch the PRs tab for regressions."
            eta != null && c.restructured -> "Done around ${eta.format(monthFmt)}" to
                "At this month's rate of ${lines(c.pacePerMonth!!)} lines reaching $t, about ${"%.1f".format(c.monthsLeft)} months to go. " +
                "${files(c.newFiles)} here are new this month, mostly split from bigger ones, so the net change in lines isn't a fair measure."
            eta != null -> "Done around ${eta.format(monthFmt)}" to
                "At this month's pace of ${lines(c.pacePerMonth!!)} lines, about ${"%.1f".format(c.monthsLeft)} months to go."
            c.pacePerMonth != null -> "No net progress this month" to "Lines below $t didn't shrink over the last 30 days."
            else -> "Pace not known yet" to "The analysis has no Code Health from a month ago."
        }
        Text(headline, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = if (eta != null || c.done) Cs.Aqua else Cs.Orange)
        Text(detail, fontSize = 13.sp, color = Cs.TextSecondary)
        if (!complete) {
            Spacer(Modifier.height(6.dp))
            Text("Large project: based on the 5000 most changed files.", fontSize = 11.sp, color = Cs.TextMuted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalDialog(c: Campaign, onSave: (CampaignGoal) -> Unit, onDismiss: () -> Unit) {
    var scope by remember { mutableStateOf(c.goal.scope) }
    var target by remember { mutableStateOf(c.goal.target) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Cs.Card,
        title = { Text("Campaign goal", color = Cs.TextPrimary) },
        text = {
            Column {
                Text("Which code", color = Cs.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("All code", Cs.Aqua, filled = scope == null) { scope = null }
                    c.allAreas.forEach { a -> Pill(a, Cs.Aqua, filled = scope == a) { scope = a } }
                }
                Spacer(Modifier.height(18.dp))
                Text("Target Code Health", color = Cs.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(9.0 to "9 Healthy", 9.5 to "9.5", 10.0 to "10 Optimal").forEach { (v, label) ->
                        Pill(label, Cs.Aqua, filled = target == v) { target = v }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(CampaignGoal(scope, target)) }) { Text("Save", color = Cs.Aqua) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Cs.TextSecondary) } },
    )
}

// ------------------------------------------------------------------ milestones

@Composable
private fun MilestonesCard(c: Campaign, r: ProjectReport) {
    val t = c.goal.targetLabel
    val avg = r.assess.codeHealth.averageCodeHealth
    val start = campaignStart(r)
    val monthAgoShare = c.remainingMonthAgo?.takeIf { !c.restructured }?.let { 1.0 - it.toDouble() / c.mix.total.coerceAtLeast(1) }
    val openHotspots = c.hotspots.filter { (it.codeHealth?.value ?: 0.0) < c.goal.target }
    val healthyFiles = c.fileCount - c.remainingFiles.count { it.codeHealth!!.value < Campaign.HEALTHY }
    CsCard {
        SectionHeader("Milestones", "How close is ready?", "White ticks mark where you were")
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (c.hotspots.isNotEmpty()) {
                Milestone(
                    "Hotspots at $t", "${c.doneHotspots} of ${c.hotspots.size}",
                    c.doneHotspots.toDouble() / c.hotspots.size,
                    note = when (openHotspots.size) {
                        0 -> "Every hotspot is there."
                        in 1..3 -> "Left: " + openHotspots.joinToString { it.fileName }
                        else -> "${openHotspots.size} hotspots left"
                    },
                )
            }
            if (c.goal.target > Campaign.HEALTHY) {
                Milestone(
                    "Files Healthy (9+)", "$healthyFiles of ${c.fileCount}",
                    healthyFiles.toDouble() / c.fileCount.coerceAtLeast(1),
                    note = "The step before $t.",
                )
            }
            Milestone(
                "Code at $t, by lines", "${(c.doneShare * 100).toInt()}%", c.doneShare,
                earlier = monthAgoShare,
                note = monthAgoShare?.let { "${(it * 100).toInt()}% a month ago" },
            )
            Milestone(
                "Files at $t", "${c.doneFileCount} of ${c.fileCount}",
                c.doneFileCount.toDouble() / c.fileCount.coerceAtLeast(1),
            )
            if (c.goal.scope == null) {
                Milestone(
                    "Average Code Health", "%.2f of %s".format(avg.value, t),
                    ((avg.value - 1) / (c.goal.target - 1)),
                    earlier = start?.let { (it.second - 1) / (c.goal.target - 1) },
                    note = start?.let { "%.2f on %s · %.2f to go".format(it.second, it.first.format(dayFmt), (c.goal.target - avg.value).coerceAtLeast(0.0)) },
                    color = healthColor(avg.value),
                )
            }
        }
    }
}

@Composable
private fun Milestone(label: String, value: String, fraction: Double, note: String? = null, earlier: Double? = null, color: Color? = null) {
    val done = fraction >= 0.999
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, fontSize = 14.sp, color = Cs.TextPrimary, modifier = Modifier.weight(1f))
            Text(if (done) "Done" else value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (done) Cs.Green else Cs.TextPrimary)
        }
        Spacer(Modifier.height(6.dp))
        ProgressBar(fraction, color ?: if (done) Cs.Green else Cs.Aqua, earlier = earlier)
        note?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, fontSize = 12.sp, color = Cs.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The lowest average Code Health in the 90 days before the latest point: where the campaign started from. */
private fun campaignStart(r: ProjectReport): Pair<LocalDate, Double>? {
    val pts = r.trend.series.mapNotNull { p -> p.averageCodeHealth?.let { day(p.date) to it } }
    val end = pts.lastOrNull()?.first ?: return null
    return pts.filter { ChronoUnit.DAYS.between(it.first, end) <= 90 }.minByOrNull { it.second }
}

// ------------------------------------------------------------------ common blockers

/**
 * Groups of remaining files with exactly the same score. Such files usually have one and the same issue left,
 * so one kind of fix can finish them all. Tap a group to look up that issue in its biggest file.
 */
@Composable
private fun BlockersCard(c: Campaign, projectId: Long, ui: CampaignUi) {
    if (c.clusters.isEmpty()) return
    var open by remember { mutableStateOf<Double?>(null) }
    val inClusters = c.clusters.sumOf { it.files.size }
    CsCard {
        SectionHeader(
            "Common blockers", "Same score, same issue?",
            "${files(inClusters)} of the ${c.remainingFiles.size} left share a score with others. Tap to see what holds them back.",
        )
        c.clusters.take(5).forEach { cl ->
            ClusterRow(cl, open == cl.score, ui) {
                open = if (open == cl.score) null else cl.score
                ui.onLoadFindings(cl.files.first().path)
            }
        }
    }
}

@Composable
private fun ClusterRow(cl: Cluster, expanded: Boolean, ui: CampaignUi, onClick: () -> Unit) {
    var showFiles by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HealthBadge(cl.score)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${files(cl.files.size)} at %.2f".format(cl.score), color = Cs.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text("${lines(cl.lines)} lines", color = Cs.TextMuted, fontSize = 12.sp)
            }
            Text(if (expanded) "Hide" else "Why?", color = Cs.Aqua, fontSize = 13.sp)
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(top = 10.dp)) {
                val sample = cl.files.first()
                when (val f = ui.findings[sample.path]) {
                    null, Loadable.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = Cs.Aqua, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Reviewing ${sample.fileName}…", color = Cs.TextSecondary, fontSize = 13.sp)
                    }
                    is Loadable.Failed -> Text("Couldn't review ${sample.fileName}: ${f.message}", color = Cs.Red, fontSize = 13.sp)
                    is Loadable.Ready -> {
                        if (f.value.isEmpty()) {
                            Text("${sample.fileName} has no open findings.", color = Cs.TextSecondary, fontSize = 13.sp)
                        } else {
                            Text("In ${sample.fileName}, the biggest of them:", color = Cs.TextSecondary, fontSize = 12.sp)
                            f.value.forEach { finding ->
                                Spacer(Modifier.height(6.dp))
                                Text(finding.name, color = Cs.Orange, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                finding.location?.symbol?.let { Text("in $it", color = Cs.TextMuted, fontSize = 12.sp) }
                            }
                            if (f.value.size == 1 && cl.files.size > 1) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "If the others match, fixing this one issue finishes ${files(cl.files.size)}.",
                                    color = Cs.TextSecondary, fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
                Text(
                    if (showFiles) "Hide files" else "Show the ${files(cl.files.size)}",
                    color = Cs.Aqua, fontSize = 13.sp,
                    modifier = Modifier.clickable { showFiles = !showFiles }.padding(top = 10.dp),
                )
                if (showFiles) cl.files.forEach { FileRow(it) }
            }
        }
    }
}

// ------------------------------------------------------------------ momentum

@Composable
private fun MomentumCard(r: ProjectReport, scoped: Boolean) {
    val pts = r.trend.series
    if (pts.size < 2) return
    val avg = pts.mapNotNull { p -> p.averageCodeHealth?.let { day(p.date) to it } }
    val hot = pts.mapNotNull { p -> p.hotspotCodeHealth?.let { day(p.date) to it } }
    if (avg.size < 2) return
    val end = avg.last().first
    val start = campaignStart(r)?.first ?: avg.first().first
    val from = start.minusDays(7).coerceAtLeast(avg.first().first)
    fun change(days: Long): Double? {
        val base = avg.lastOrNull { ChronoUnit.DAYS.between(it.first, end) >= days } ?: return null
        return avg.last().second - base.second
    }
    val week = change(7)
    val month = change(30)
    CsCard {
        SectionHeader(
            "Momentum", "Average Code Health since the start",
            (if (scoped) "Whole project. " else "") + "Drag across the chart to inspect",
        )
        TrendChart(
            series = listOf(
                TrendSeries("Average", Cs.Aqua, avg, fill = true),
                TrendSeries("Hotspots", Cs.TextPrimary, hot, fill = false),
            ),
            from = from, to = end,
            referenceLines = listOf("Healthy 9" to Campaign.HEALTHY),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot(Cs.Aqua, "Average")
            LegendDot(Cs.TextPrimary, "Hotspots")
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            month?.let { Stat(it.signed(2), "last 30 days", Modifier.weight(1f), if (it > 0) Cs.Green else Cs.TextPrimary) }
            week?.let { Stat(it.signed(2), "last 7 days", Modifier.weight(1f), if (it > 0.05) Cs.Green else Cs.Orange) }
        }
        if (week != null && month != null && month > 0.5 && week < 0.05) {
            Spacer(Modifier.height(8.dp))
            Text("The average has been flat for a week. Time for the next push?", fontSize = 13.sp, color = Cs.Orange)
        }
    }
}

// ------------------------------------------------------------------ this month

@Composable
private fun ThisMonthCard(c: Campaign) {
    if (c.remainingMonthAgo == null) return
    var showAll by remember { mutableStateOf(false) }
    val t = c.goal.targetLabel
    CsCard {
        SectionHeader("Last 30 days", "Crossed the line", "Files that reached $t, or fell below it")
        Row(Modifier.fillMaxWidth()) {
            Stat("${c.uplifted.size}", "files reached $t", Modifier.weight(1f), Cs.Green)
            Stat(lines(c.uplifted.sumOf { it.file.linesOfCode }), "lines", Modifier.weight(1f), Cs.Green)
            Stat("${c.regressed.size}", "fell below", Modifier.weight(1f), if (c.regressed.isEmpty()) Cs.TextPrimary else Cs.Red)
        }
        val list = c.regressed + c.uplifted
        if (list.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            (if (showAll) list else list.take(6)).forEach { CrossingRow(it) }
            if (list.size > 6) {
                Text(
                    if (showAll) "Show fewer" else "Show all ${list.size}",
                    color = Cs.Aqua, fontSize = 13.sp,
                    modifier = Modifier.clickable { showAll = !showAll }.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun CrossingRow(x: Crossing) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(x.file.fileName, color = Cs.TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${lines(x.file.linesOfCode)} lines", color = Cs.TextMuted, fontSize = 11.sp)
        }
        Text("%.1f".format(x.before), color = healthColor(x.before), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text("  →  ", color = Cs.TextMuted, fontSize = 13.sp)
        HealthBadge(x.after)
    }
}

// ------------------------------------------------------------------ remaining work

@Composable
private fun AreasCard(c: Campaign) {
    val areas = c.areas.filter { it.mix.remaining > 0 }
    if (areas.isEmpty()) return
    var expanded by remember { mutableStateOf<String?>(null) }
    var showAll by remember { mutableStateOf(false) }
    CsCard {
        SectionHeader("Where the work is", "Remaining lines by folder", "Each bar is one folder's code. Tap to see its biggest files.")
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (if (showAll) areas else areas.take(8)).forEach { a ->
                AreaRow(a, expanded == a.name) { expanded = if (expanded == a.name) null else a.name }
            }
        }
        if (areas.size > 8) {
            Text(
                if (showAll) "Show fewer" else "Show all ${areas.size} folders",
                color = Cs.Aqua, fontSize = 13.sp,
                modifier = Modifier.clickable { showAll = !showAll }.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun AreaRow(a: Area, expanded: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(a.name, color = Cs.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(
                "${files(a.remainingFiles.size)} · ${lines(a.mix.remaining)} left · ${a.mix.done * 100 / a.mix.total.coerceAtLeast(1)}% done",
                color = Cs.TextSecondary, fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(5.dp))
        AreaBar(listOf(Cs.Green to a.mix.done, NearlyColor to a.mix.nearly, Cs.Yellow to a.mix.problematic, Cs.Red to a.mix.unhealthy))
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(top = 6.dp, start = 8.dp)) {
                a.remainingFiles.take(6).forEach { FileRow(it) }
                if (a.remainingFiles.size > 6) {
                    Text("and ${a.remainingFiles.size - 6} more", color = Cs.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

/** For a flat scope (no subfolders): every remaining file, closest to the target or biggest first. */
@Composable
private fun RemainingCard(c: Campaign) {
    if (c.remainingFiles.isEmpty()) return
    var closest by remember { mutableStateOf(true) }
    var showAll by remember { mutableStateOf(false) }
    val sorted = if (closest) c.remainingFiles.sortedByDescending { it.codeHealth!!.value }
    else c.remainingFiles.sortedByDescending { it.linesOfCode }
    CsCard {
        SectionHeader("Still to do", "${files(c.remainingFiles.size)} below ${c.goal.targetLabel}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Closest first", Cs.Aqua, filled = closest) { closest = true }
            Pill("Biggest first", Cs.Aqua, filled = !closest) { closest = false }
        }
        Spacer(Modifier.height(8.dp))
        (if (showAll) sorted else sorted.take(10)).forEach { FileRow(it) }
        if (sorted.size > 10) {
            Text(
                if (showAll) "Show fewer" else "Show all ${sorted.size}",
                color = Cs.Aqua, fontSize = 13.sp,
                modifier = Modifier.clickable { showAll = !showAll }.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun FileRow(f: FileInfo, tag: String? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.fileName, color = Cs.TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                tag?.let { Spacer(Modifier.width(8.dp)); Pill(it, if (it == "primary") Cs.Aqua else Cs.TextSecondary) }
            }
            Text(
                "${lines(f.linesOfCode)} lines · ${f.changeFrequency} changes" + (f.knowledge?.mainAuthor?.name?.let { " · $it" } ?: ""),
                color = Cs.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        f.codeHealth?.let { HealthBadge(it.value) }
    }
}

// ------------------------------------------------------------------ uplift targets

@Composable
private fun TargetsCard(c: Campaign) {
    if (c.upliftTargets.isEmpty()) return
    CsCard {
        SectionHeader(
            "Uplift targets", "CodeScene's picks",
            "${files(c.upliftTargets.size)} CodeScene flags as the most valuable to uplift next. " +
                "${lines(c.upliftTargets.sumOf { it.linesOfCode })} lines in total.",
        )
        c.upliftTargets.forEach { FileRow(it, tag = it.upliftTarget?.type) }
    }
}
