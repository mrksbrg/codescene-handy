package com.codescene.handy.data

import kotlinx.serialization.Serializable

// Data classes mirror the JSON returned by the hosted CodeScene MCP tools.
// Only the fields the app renders are declared; unknown keys are ignored.

// ---- list_projects ----
@Serializable
data class ProjectsResponse(val projects: List<Project> = emptyList(), val nextPageToken: String? = null)

@Serializable
data class Project(
    val id: Long,
    val name: String,
    val repositories: List<String> = emptyList(),
    val latestAnalysisAt: String? = null,
    val analysed: Boolean = false,
    val resultsMessage: String? = null,
)

// ---- shared ----
@Serializable
data class DatedValue(val date: String, val value: Double)

@Serializable
data class Trend(val direction: String? = null, val pace: String? = null)

@Serializable
data class Benchmark(val id: String, val label: String, val value: Double, val type: String)

@Serializable
data class Interpretation(val interpretation: Benchmark? = null, val nextGoal: Benchmark? = null)

// ---- assess_project_code_health ----
@Serializable
data class AssessResponse(
    val benchmarks: BenchmarkSet? = null,
    val codeHealth: ProjectCodeHealth,
)

@Serializable
data class BenchmarkSet(val benchmarks: List<Benchmark> = emptyList())

@Serializable
data class ProjectCodeHealth(
    val asOf: String? = null,
    val averageCodeHealth: HealthMetric,
    val hotspotCodeHealth: HealthMetric,
    val languages: List<Language> = emptyList(),
    val comparisonPeriod: Period? = null,
    val aiReadinessContext: AiReadiness? = null,
    val staleness: Staleness? = null,
)

@Serializable
data class HealthMetric(
    val value: Double,
    val delta: Double? = null,
    val classification: String? = null,
    val nextGoal: Benchmark? = null,
    val series: List<DatedValue> = emptyList(),
    val trend: Trend? = null,
)

@Serializable
data class Language(val name: String, val fileCount: Int, val linesOfCode: Int)

@Serializable
data class Period(val from: String, val to: String)

@Serializable
data class AiReadiness(val averageCodeHealth: Interpretation? = null, val hotspotCodeHealth: Interpretation? = null)

@Serializable
data class Staleness(val classification: String? = null, val analysisAgeDays: Int? = null, val codeAgeDays: Int? = null)

// ---- get_code_health_trend ----
@Serializable
data class TrendResponse(val series: List<TrendPoint> = emptyList())

@Serializable
data class TrendPoint(
    val date: String,
    val averageCodeHealth: Double? = null,
    val hotspotCodeHealth: Double? = null,
    val projections: Projections? = null,
)

@Serializable
data class Projections(val realized: ProjectionValue? = null, val potential: ProjectionValue? = null)

@Serializable
data class ProjectionValue(val averageCodeHealth: Double? = null)

// ---- explore_project_files ----
@Serializable
data class FilesResponse(
    val summary: FilesSummary? = null,
    val files: List<FileInfo> = emptyList(),
    val asOf: String? = null,
    val nextPageToken: String? = null,
)

@Serializable
data class FilesSummary(
    val totalFiles: Int = 0,
    val hotspotCount: Int = 0,
    val upliftTargetCount: Int = 0,
    val healthyHotspotCount: Int = 0,
)

@Serializable
data class FileInfo(
    val path: String,
    val linesOfCode: Int = 0,
    val changeFrequency: Int = 0,
    val codeHealth: FileHealth? = null,
    val language: String? = null,
    val parentPath: String? = null,
    val isHotspot: Boolean = false,
    val upliftTarget: UpliftTarget? = null,
    val knowledge: Knowledge? = null,
) {
    val fileName: String get() = path.substringAfterLast('/')
}

@Serializable
data class FileHealth(
    val value: Double,
    val classification: String? = null,
    val series: List<DatedValue> = emptyList(),
    val trend: Trend? = null,
)

@Serializable
data class UpliftTarget(val isTarget: Boolean = false, val type: String? = null)

@Serializable
data class Knowledge(val mainAuthor: Author? = null, val authorCount: Int? = null)

@Serializable
data class Author(val name: String, val ownership: Double? = null)

// ---- list_prioritized_refactorings ----
@Serializable
data class RefactoringsResponse(val files: List<RefactoringFile> = emptyList(), val totalCount: Int? = null)

@Serializable
data class RefactoringFile(
    val path: String,
    val changeFrequency: Int = 0,
    val linesOfCode: Int = 0,
    val codeHealth: FileHealth? = null,
    val upliftTarget: UpliftTarget? = null,
    val recommendations: List<Recommendation> = emptyList(),
) {
    val fileName: String get() = path.substringAfterLast('/')
}

@Serializable
data class Recommendation(
    val rank: Int,
    val scope: String,
    val target: String,
    val text: String,
    val evidence: Evidence? = null,
)

@Serializable
data class Evidence(
    val revisions: Int? = null,
    val loc: Int? = null,
    val cyclomaticComplexity: Int? = null,
    val codeHealthIssues: List<String> = emptyList(),
)

// ---- list_code_health_alerts ----
@Serializable
data class AlertsResponse(val alerts: List<Alert> = emptyList(), val message: String? = null)

@Serializable
data class Alert(
    val name: String,
    val explanation: String? = null,
    val description: String? = null,
    val detailsRef: String? = null,
    val details: List<AlertDetail> = emptyList(),
)

@Serializable
data class AlertDetail(
    val name: String,
    val year: Double? = null,
    val month: Double? = null,
    val now: Double? = null,
    val delta: Double? = null,
)

// ---- get_pull_request_safeguard_outcomes ----
@Serializable
data class PrOutcomesResponse(val outcomes: List<PrOutcome> = emptyList(), val nextPageToken: String? = null)

@Serializable
data class PrOutcome(
    val prId: String,
    val analysisDate: String,
    val repository: String? = null,
    val statistics: PrStatistics? = null,
    val interpretation: PrInterpretation? = null,
    val size: Int? = null,
    val codeHealth: PrCodeHealth? = null,
)

@Serializable
data class PrStatistics(
    val findingsDetected: Int = 0,
    val findingsFixed: Int = 0,
    val findingsIgnored: Int = 0,
    val findingsSuppressed: Int = 0,
)

@Serializable
data class PrInterpretation(val netChange: Int = 0, val status: String = "no-issues")

@Serializable
data class PrCodeHealth(
    val before: Double? = null,
    val change: Double? = null,
    val worst: WorstFile? = null,
    val degradedFiles: Int = 0,
    val improvedFiles: Int = 0,
    val checks: Int = 0,
)

@Serializable
data class WorstFile(val score: Double, val file: String)

// ---- Aggregated view model data ----
data class ProjectReport(
    val project: Project,
    val assess: AssessResponse,
    val trend: TrendResponse,
    /** The most frequently changed files (Overview, Hotspots). */
    val files: FilesResponse,
    /** Every file in the project, for the uplift campaign. */
    val allFiles: List<FileInfo>,
    /** False when the project was too large to list every file. */
    val allFilesComplete: Boolean,
    val refactorings: RefactoringsResponse,
    val alerts: AlertsResponse,
    val prs: PrOutcomesResponse,
)

// ---- list_accounts / switch_account ----
@Serializable
data class AccountsResponse(val accounts: List<Account> = emptyList())

@Serializable
data class Account(
    val id: Long,
    val name: String,
    val type: String? = null,
    val role: String? = null,
    val current: Boolean = false,
    val slug: String? = null,
)

@Serializable
data class SwitchAccountResponse(val switched: Boolean = false, val account: Account? = null, val message: String? = null)

// ---- review_analyzed_file ----
@Serializable
data class ReviewResponse(val review: FileReview)

@Serializable
data class FileReview(val findings: List<Finding> = emptyList())

@Serializable
data class Finding(
    val id: String,
    val name: String,
    val severity: String? = null,
    val description: String? = null,
    val recommendation: String? = null,
    val location: FindingLocation? = null,
)

@Serializable
data class FindingLocation(val symbol: String? = null, val startLine: Int? = null)
