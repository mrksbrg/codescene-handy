package com.codescene.handy.data

import android.content.Context
import androidx.core.content.edit
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What "ready" means for a project's campaign: every file in [scope] (null = all code) at [target] or higher. */
data class CampaignGoal(val scope: String? = null, val target: Double = 9.0) {
    val targetLabel: String get() = if (target % 1.0 == 0.0) "${target.toInt()}" else "$target"
    val scopeLabel: String get() = scope ?: "all code"
}

/** Remembers each project's campaign goal on this device. */
class GoalStore(context: Context) {
    private val prefs = context.getSharedPreferences("cs_campaigns", Context.MODE_PRIVATE)

    fun load(projectId: Long) = CampaignGoal(
        scope = prefs.getString("scope_$projectId", null),
        target = prefs.getFloat("target_$projectId", 9f).toDouble(),
    )

    fun save(projectId: Long, goal: CampaignGoal) = prefs.edit {
        if (goal.scope == null) remove("scope_$projectId") else putString("scope_$projectId", goal.scope)
        putFloat("target_$projectId", goal.target.toFloat())
    }
}

/**
 * Lines of code by how far they are from the goal. [nearly] is Healthy (9+) but still below a target above 9;
 * it is always 0 when the target is 9.
 */
data class LocMix(val done: Int = 0, val nearly: Int = 0, val problematic: Int = 0, val unhealthy: Int = 0) {
    val total get() = done + nearly + problematic + unhealthy
    val remaining get() = total - done
    operator fun plus(o: LocMix) = LocMix(done + o.done, nearly + o.nearly, problematic + o.problematic, unhealthy + o.unhealthy)
}

data class Area(val name: String, val mix: LocMix, val remainingFiles: List<FileInfo>)

/** A file whose Code Health crossed the target (either way) over the last month. */
data class Crossing(val file: FileInfo, val before: Double, val after: Double)

/** Remaining files that share exactly the same score: usually the same leftover issue. */
data class Cluster(val score: Double, val files: List<FileInfo>) {
    val lines get() = files.sumOf { it.linesOfCode }
}

/**
 * Uplift campaign progress toward a [CampaignGoal]: how much code in scope is still below the target,
 * how fast that is shrinking, and where the remaining work sits. Built from every file of the latest
 * analysis (explore_project_files), using each file's Code Health a month ago and now.
 */
data class Campaign(
    val goal: CampaignGoal,
    val asOf: LocalDate,
    val mix: LocMix,
    val fileCount: Int,
    val doneFileCount: Int,
    /** Lines below the target a month ago, counting only files that existed then. Null without history. */
    val remainingMonthAgo: Int?,
    val uplifted: List<Crossing>,
    val regressed: List<Crossing>,
    val hotspots: List<FileInfo>,
    val upliftTargets: List<FileInfo>,
    val areas: List<Area>,
    val remainingFiles: List<FileInfo>,
    val clusters: List<Cluster>,
    /** Folders the goal can be scoped to. */
    val allAreas: List<String>,
    /** Files in scope with no Code Health a month ago: new, mostly split out of bigger files. */
    val newFiles: Int,
    val newFileLines: Int,
) {
    /**
     * True when much of the scope is new files. The analysis only has today's line counts, so code that moved out
     * of a shrinking file can't be traced, and the net change in remaining lines is not meaningful.
     */
    val restructured: Boolean get() = newFileLines > mix.total / 10

    /** Lines that reached the target over the last month. */
    val reachedLines: Int get() = uplifted.sumOf { it.file.linesOfCode }

    val doneShare: Double get() = if (mix.total == 0) 1.0 else mix.done.toDouble() / mix.total
    val done: Boolean get() = mix.remaining == 0

    /** Net change in remaining lines over the last month (positive = fewer left). */
    val netChange: Int? get() = remainingMonthAgo?.let { it - mix.remaining }

    /**
     * Lines per month used for the forecast: the net change normally, or the lines that reached the target
     * when the scope was [restructured].
     */
    val pacePerMonth: Int? get() = if (restructured) reachedLines.takeIf { remainingMonthAgo != null } else netChange

    /** Months left at the current pace; null when the pace is zero or negative. */
    val monthsLeft: Double? get() = pacePerMonth?.takeIf { it > 0 }?.let { mix.remaining.toDouble() / it }

    val eta: LocalDate? get() = monthsLeft?.takeIf { it < 120 }?.let { asOf.plusDays((it * 30.44).toLong()) }

    val doneHotspots: Int get() = hotspots.count { (it.codeHealth?.value ?: 0.0) >= goal.target }

    companion object {
        const val HEALTHY = 9.0

        fun from(files: List<FileInfo>, repoCount: Int, goal: CampaignGoal): Campaign {
            val withHealth = files.filter { it.codeHealth != null }
            val allAreas = withHealth.map { areaOf(it.path, repoCount) }.distinct().sorted()
            val scope = goal.scope?.takeIf { it in allAreas }
            val inScope = if (scope == null) withHealth else withHealth.filter { areaOf(it.path, repoCount) == scope }
            val target = goal.target
            val asOf = withHealth.flatMap { it.codeHealth!!.series }.maxOfOrNull { day(it.date) } ?: LocalDate.now()

            fun mixOf(f: FileInfo): LocMix {
                val h = f.codeHealth!!.value
                val loc = f.linesOfCode
                return when {
                    h >= target -> LocMix(done = loc)
                    h >= HEALTHY -> LocMix(nearly = loc)
                    h >= 4.0 -> LocMix(problematic = loc)
                    else -> LocMix(unhealthy = loc)
                }
            }
            fun mixOf(fs: List<FileInfo>) = fs.fold(LocMix()) { acc, f -> acc + mixOf(f) }

            var newFiles = 0
            var newFileLines = 0
            var remainingMonthAgo = 0
            var anyHistory = false
            val uplifted = mutableListOf<Crossing>()
            val regressed = mutableListOf<Crossing>()
            inScope.forEach { f ->
                val now = f.codeHealth!!.value
                val before = monthAgo(f.codeHealth.series, asOf)
                if (before == null) { newFiles++; newFileLines += f.linesOfCode; return@forEach }
                anyHistory = true
                if (before < target) remainingMonthAgo += f.linesOfCode
                if (before < target && now >= target) uplifted += Crossing(f, before, now)
                if (before >= target && now < target) regressed += Crossing(f, before, now)
            }

            val remaining = inScope.filter { it.codeHealth!!.value < target }
            val areas = inScope.groupBy { if (scope == null) areaOf(it.path, repoCount) else subAreaOf(it.path) }
                .map { (name, fs) ->
                    Area(name, mixOf(fs), fs.filter { it.codeHealth!!.value < target }.sortedByDescending { it.linesOfCode })
                }
                .sortedWith(compareByDescending<Area> { it.mix.remaining }.thenByDescending { it.mix.total })

            val clusters = remaining.groupBy { Math.round(it.codeHealth!!.value * 100) / 100.0 }
                .filter { it.value.size >= 4 }
                .map { (score, fs) -> Cluster(score, fs.sortedByDescending { it.linesOfCode }) }
                .sortedByDescending { it.files.size }

            return Campaign(
                goal = CampaignGoal(scope, target),
                asOf = asOf,
                mix = mixOf(inScope),
                fileCount = inScope.size,
                doneFileCount = inScope.size - remaining.size,
                remainingMonthAgo = remainingMonthAgo.takeIf { anyHistory },
                uplifted = uplifted.sortedByDescending { it.file.linesOfCode },
                regressed = regressed.sortedByDescending { it.file.linesOfCode },
                hotspots = inScope.filter { it.isHotspot }.sortedByDescending { it.changeFrequency },
                upliftTargets = inScope.filter { it.upliftTarget?.isTarget == true }
                    .sortedWith(compareBy<FileInfo> { if (it.upliftTarget?.type == "primary") 0 else 1 }.thenByDescending { it.changeFrequency }),
                areas = areas,
                remainingFiles = remaining,
                clusters = clusters,
                allAreas = allAreas,
                newFiles = newFiles,
                newFileLines = newFileLines,
            )
        }

        /** The series point 3 to 7 weeks before [asOf]: the analysis's "a month ago" value. */
        private fun monthAgo(series: List<DatedValue>, asOf: LocalDate): Double? =
            series.lastOrNull { ChronoUnit.DAYS.between(day(it.date), asOf) in 21..49 }?.value

        /** Top-level folder inside the repository (prefixed with the repository when there are several). */
        fun areaOf(path: String, repoCount: Int): String {
            val parts = path.split('/')
            if (parts.size <= 2) return if (repoCount > 1) "${parts[0]} (root)" else "(root)"
            return if (repoCount > 1) "${parts[0]}/${parts[1]}" else parts[1]
        }

        /** Next folder below [scope], or "(top level)" for files directly in it. */
        private fun subAreaOf(path: String): String {
            val parts = path.split('/') // repo/folder/sub/…/file
            return if (parts.size > 3) parts[2] else "(top level)"
        }

        private fun day(s: String): LocalDate = LocalDate.parse(s.take(10))
    }
}
