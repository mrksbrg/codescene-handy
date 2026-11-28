package com.codescene.handy.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Lines of code in each Code Health class. */
data class LocMix(val healthy: Int = 0, val problematic: Int = 0, val unhealthy: Int = 0) {
    val total get() = healthy + problematic + unhealthy
    val remaining get() = problematic + unhealthy
    operator fun plus(o: LocMix) = LocMix(healthy + o.healthy, problematic + o.problematic, unhealthy + o.unhealthy)
}

data class Area(val name: String, val mix: LocMix, val files: List<FileInfo>) {
    /** Files still below the goal, biggest first. */
    val remainingFiles get() = files.filter { (it.codeHealth?.value ?: 10.0) < Campaign.GOAL }.sortedByDescending { it.linesOfCode }
}

/** A file whose Code Health crossed the goal line (either way) over the last month. */
data class Crossing(val file: FileInfo, val before: Double, val after: Double)

/**
 * Uplift campaign progress: how much code is still below Healthy (9), how fast that is shrinking,
 * and where the remaining work sits. Built from every file of the latest analysis
 * (explore_project_files), using each file's Code Health a month ago and now.
 */
data class Campaign(
    val asOf: LocalDate,
    val mix: LocMix,
    val fileCount: Int,
    val healthyFileCount: Int,
    /** Lines below the goal a month ago, counting only files that existed then. Null without history. */
    val remainingMonthAgo: Int?,
    val uplifted: List<Crossing>,
    val regressed: List<Crossing>,
    val hotspots: List<FileInfo>,
    val upliftTargets: List<FileInfo>,
    val areas: List<Area>,
) {
    val healthyShare: Double get() = if (mix.total == 0) 1.0 else mix.healthy.toDouble() / mix.total
    val done: Boolean get() = mix.remaining == 0

    /** Net lines brought up to Healthy over the last month. */
    val pacePerMonth: Int? get() = remainingMonthAgo?.let { it - mix.remaining }

    /** Months left at the current pace; null when the pace is zero or negative. */
    val monthsLeft: Double? get() = pacePerMonth?.takeIf { it > 0 }?.let { mix.remaining.toDouble() / it }

    val eta: LocalDate? get() = monthsLeft?.takeIf { it < 120 }?.let { asOf.plusDays((it * 30.44).toLong()) }

    val healthyHotspots: Int get() = hotspots.count { (it.codeHealth?.value ?: 0.0) >= GOAL }

    companion object {
        const val GOAL = 9.0

        fun from(files: List<FileInfo>, repoCount: Int): Campaign {
            val withHealth = files.filter { it.codeHealth != null }
            val asOf = withHealth.flatMap { it.codeHealth!!.series }.maxOfOrNull { day(it.date) } ?: LocalDate.now()

            fun mixOf(fs: List<FileInfo>) = fs.fold(LocMix()) { acc, f -> acc + mixOf(f.codeHealth!!.value, f.linesOfCode) }

            var remainingMonthAgo = 0
            var anyHistory = false
            val uplifted = mutableListOf<Crossing>()
            val regressed = mutableListOf<Crossing>()
            withHealth.forEach { f ->
                val now = f.codeHealth!!.value
                val before = monthAgo(f.codeHealth.series, asOf) ?: return@forEach
                anyHistory = true
                if (before < GOAL) remainingMonthAgo += f.linesOfCode
                if (before < GOAL && now >= GOAL) uplifted += Crossing(f, before, now)
                if (before >= GOAL && now < GOAL) regressed += Crossing(f, before, now)
            }

            val areas = withHealth.groupBy { areaOf(it.path, repoCount) }
                .map { (name, fs) -> Area(name, mixOf(fs), fs) }
                .sortedWith(compareByDescending<Area> { it.mix.remaining }.thenByDescending { it.mix.total })

            return Campaign(
                asOf = asOf,
                mix = mixOf(withHealth),
                fileCount = withHealth.size,
                healthyFileCount = withHealth.count { it.codeHealth!!.value >= GOAL },
                remainingMonthAgo = remainingMonthAgo.takeIf { anyHistory },
                uplifted = uplifted.sortedByDescending { it.file.linesOfCode },
                regressed = regressed.sortedByDescending { it.file.linesOfCode },
                hotspots = withHealth.filter { it.isHotspot }.sortedByDescending { it.changeFrequency },
                upliftTargets = withHealth.filter { it.upliftTarget?.isTarget == true }
                    .sortedWith(compareBy<FileInfo> { if (it.upliftTarget?.type == "primary") 0 else 1 }.thenByDescending { it.changeFrequency }),
                areas = areas,
            )
        }

        private fun mixOf(health: Double, loc: Int) = when {
            health >= GOAL -> LocMix(healthy = loc)
            health >= 4.0 -> LocMix(problematic = loc)
            else -> LocMix(unhealthy = loc)
        }

        /** The series point 3 to 7 weeks before [asOf]: the analysis's "a month ago" value. */
        private fun monthAgo(series: List<DatedValue>, asOf: LocalDate): Double? =
            series.lastOrNull { ChronoUnit.DAYS.between(day(it.date), asOf) in 21..49 }?.value

        /** Top-level folder inside the repository (prefixed with the repository when there are several). */
        private fun areaOf(path: String, repoCount: Int): String {
            val parts = path.split('/')
            if (parts.size <= 2) return if (repoCount > 1) "${parts[0]} (root)" else "(root)"
            return if (repoCount > 1) "${parts[0]}/${parts[1]}" else parts[1]
        }

        private fun day(s: String): LocalDate = LocalDate.parse(s.take(10))
    }
}
