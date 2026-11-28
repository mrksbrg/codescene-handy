package com.codescene.handy.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.codescene.handy.data.Crossing
import com.codescene.handy.data.FileInfo
import com.codescene.handy.data.ProjectReport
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

private val monthFmt = DateTimeFormatter.ofPattern("MMM yyyy")
private val dayFmt = DateTimeFormatter.ofPattern("d MMM")
private fun day(s: String): LocalDate = LocalDate.parse(s.take(10))

/** 233930 → "234k", 950 → "950". */
private fun lines(n: Int): String = when {
    n >= 100_000 -> "${(n + 500) / 1000}k"
    n >= 1_000 -> "%.1fk".format(n / 1000.0)
    else -> "$n"
}

private fun files(n: Int) = if (n == 1) "1 file" else "$n files"

@Composable
fun CampaignTab(r: ProjectReport) {
    val c = remember(r) { Campaign.from(r.allFiles, r.project.repositories.size) }
    TabColumn {
        HeroCard(c, r.allFilesComplete)
        MilestonesCard(c, r)
        MomentumCard(r)
        ThisMonthCard(c)
        AreasCard(c)
        TargetsCard(c)
    }
}

// ------------------------------------------------------------------ hero

@Composable
private fun HeroCard(c: Campaign, complete: Boolean) {
    CsCard {
        Eyebrow("Uplift campaign")
        Spacer(Modifier.height(4.dp))
        Text(
            if (c.done) "All code is Healthy" else "${lines(c.mix.remaining)} lines left to uplift",
            fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Cs.TextPrimary,
        )
        Text("Goal: every file at Code Health ${Campaign.GOAL.toInt()} or higher", fontSize = 13.sp, color = Cs.TextSecondary)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                ProgressRing(
                    listOf(
                        Cs.Green to c.mix.healthy.toDouble(),
                        Cs.Yellow to c.mix.problematic.toDouble(),
                        Cs.Red to c.mix.unhealthy.toDouble(),
                    ),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(c.healthyShare * 100).toInt()}%", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Cs.TextPrimary)
                    Text("healthy", fontSize = 12.sp, color = Cs.TextSecondary)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("${c.fileCount - c.healthyFileCount}", "files below ${Campaign.GOAL.toInt()}")
                c.pacePerMonth?.let { pace ->
                    Stat(
                        (if (pace >= 0) "−" else "+") + lines(kotlin.math.abs(pace)),
                        "lines left, change in 30 days",
                        color = if (pace > 0) Cs.Green else if (pace < 0) Cs.Red else Cs.TextPrimary,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LegendDot(Cs.Green, "Healthy ${lines(c.mix.healthy)}")
            LegendDot(Cs.Yellow, "Problematic ${lines(c.mix.problematic)}")
            LegendDot(Cs.Red, "Unhealthy ${lines(c.mix.unhealthy)}")
        }
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = Cs.CardBorder)
        Spacer(Modifier.height(12.dp))
        val eta = c.eta
        val (headline, detail) = when {
            c.done -> "Campaign complete" to "Keep it there: watch the PRs tab for regressions."
            eta != null -> "Done around ${eta.format(monthFmt)}" to
                "At this month's pace of ${lines(c.pacePerMonth!!)} lines, about ${"%.1f".format(c.monthsLeft)} months to go."
            c.pacePerMonth != null -> "No net progress this month" to "Lines below Healthy didn't shrink over the last 30 days."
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

// ------------------------------------------------------------------ milestones

@Composable
private fun MilestonesCard(c: Campaign, r: ProjectReport) {
    val avg = r.assess.codeHealth.averageCodeHealth
    val start = campaignStart(r)
    val monthAgoShare = c.remainingMonthAgo?.let { 1.0 - it.toDouble() / c.mix.total.coerceAtLeast(1) }
    val sickHotspots = c.hotspots.filter { (it.codeHealth?.value ?: 0.0) < Campaign.GOAL }
    CsCard {
        SectionHeader("Milestones", "How close is ready?", "White ticks mark where you were")
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (c.hotspots.isNotEmpty()) {
                Milestone(
                    "Hotspots Healthy", "${c.healthyHotspots} of ${c.hotspots.size}",
                    c.healthyHotspots.toDouble() / c.hotspots.size,
                    note = when (sickHotspots.size) {
                        0 -> "Every hotspot is Healthy."
                        in 1..3 -> "Left: " + sickHotspots.joinToString { it.fileName }
                        else -> "${sickHotspots.size} hotspots left"
                    },
                )
            }
            Milestone(
                "Code Healthy, by lines", "${(c.healthyShare * 100).toInt()}%", c.healthyShare,
                earlier = monthAgoShare,
                note = monthAgoShare?.let { "${(it * 100).toInt()}% a month ago" },
            )
            Milestone(
                "Files Healthy", "${c.healthyFileCount} of ${c.fileCount}",
                c.healthyFileCount.toDouble() / c.fileCount.coerceAtLeast(1),
            )
            Milestone(
                "Average Code Health", "%.2f of %d".format(avg.value, Campaign.GOAL.toInt()),
                ((avg.value - 1) / (Campaign.GOAL - 1)),
                earlier = start?.let { (it.second - 1) / (Campaign.GOAL - 1) },
                note = start?.let { "%.2f on %s · %.2f to go".format(it.second, it.first.format(dayFmt), (Campaign.GOAL - avg.value).coerceAtLeast(0.0)) },
                color = healthColor(avg.value),
            )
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

// ------------------------------------------------------------------ momentum

@Composable
private fun MomentumCard(r: ProjectReport) {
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
        SectionHeader("Momentum", "Average Code Health since the start", "Drag across the chart to inspect")
        TrendChart(
            series = listOf(
                TrendSeries("Average", Cs.Aqua, avg, fill = true),
                TrendSeries("Hotspots", Cs.TextPrimary, hot, fill = false),
            ),
            from = from, to = end,
            referenceLines = listOf("Goal ${Campaign.GOAL.toInt()}" to Campaign.GOAL),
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
    CsCard {
        SectionHeader("Last 30 days", "Crossed the line", "Files that reached Healthy, or fell below it")
        Row(Modifier.fillMaxWidth()) {
            Stat("${c.uplifted.size}", "files uplifted", Modifier.weight(1f), Cs.Green)
            Stat(lines(c.uplifted.sumOf { it.file.linesOfCode }), "lines uplifted", Modifier.weight(1f), Cs.Green)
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

// ------------------------------------------------------------------ areas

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
                "${files(a.remainingFiles.size)} · ${lines(a.mix.remaining)} left · ${a.mix.healthy * 100 / a.mix.total.coerceAtLeast(1)}% done",
                color = Cs.TextSecondary, fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(5.dp))
        AreaBar(a.mix.healthy, a.mix.problematic, a.mix.unhealthy, a.mix.total)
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
            "${c.upliftTargets.size} files CodeScene flags as the most valuable to uplift next. " +
                "${lines(c.upliftTargets.sumOf { it.linesOfCode })} lines in total.",
        )
        c.upliftTargets.forEach { FileRow(it, tag = it.upliftTarget?.type) }
    }
}
