package com.codescene.handy.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

val CsJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
}

/**
 * Raw tool access: each call returns the JSON text of one CodeScene MCP tool result.
 * [FixtureToolCaller] reads recorded responses; [McpToolCaller] talks to https://codescene.io/mcp.
 */
interface ToolCaller {
    suspend fun call(tool: String, args: Map<String, Any?>): String
}

class CodeSceneRepository(private val caller: ToolCaller) {

    suspend fun projects(): List<Project> =
        CsJson.decodeFromString<ProjectsResponse>(caller.call("list_projects", mapOf("page_size" to 100))).projects

    /** Looks up one project's current metadata (e.g. latestAnalysisAt) by name. */
    suspend fun project(name: String, id: Long): Project? =
        CsJson.decodeFromString<ProjectsResponse>(caller.call("list_projects", mapOf("name" to name, "page_size" to 50)))
            .projects.firstOrNull { it.id == id }

    suspend fun accounts(): List<Account> =
        CsJson.decodeFromString<AccountsResponse>(caller.call("list_accounts", emptyMap())).accounts

    suspend fun switchAccount(id: Long): SwitchAccountResponse =
        CsJson.decodeFromString(caller.call("switch_account", mapOf("account_id" to id)))

    suspend fun report(project: Project): ProjectReport = coroutineScope {
        val id = project.id
        val assess = async { caller.call("assess_project_code_health", mapOf("project_id" to id)) }
        val trend = async { caller.call("get_code_health_trend", mapOf("project_id" to id, "page_size" to 400, "sort" to "date:asc")) }
        val files = async { caller.call("explore_project_files", mapOf("project_id" to id, "page_size" to 150, "sort" to "changeFrequency:desc")) }
        val refs = async { caller.call("list_prioritized_refactorings", mapOf("project_id" to id, "page_size" to 15)) }
        val alerts = async { caller.call("list_code_health_alerts", mapOf("project_id" to id)) }
        val prs = async { caller.call("get_pull_request_safeguard_outcomes", mapOf("project_id" to id, "page_size" to 100)) }
        ProjectReport(
            project = project,
            assess = CsJson.decodeFromString(assess.await()),
            trend = CsJson.decodeFromString(trend.await()),
            files = CsJson.decodeFromString(files.await()),
            refactorings = CsJson.decodeFromString(refs.await()),
            alerts = CsJson.decodeFromString(alerts.await()),
            prs = CsJson.decodeFromString(prs.await()),
        )
    }
}

/** Serves recorded tool responses from assets/fixtures. Every project id gets the same demo data. */
class FixtureToolCaller(private val context: Context) : ToolCaller {
    private val fileForTool = mapOf(
        "list_projects" to "projects.json",
        "assess_project_code_health" to "assess.json",
        "get_code_health_trend" to "trend.json",
        "explore_project_files" to "files.json",
        "list_prioritized_refactorings" to "refactorings.json",
        "list_code_health_alerts" to "alerts.json",
        "get_pull_request_safeguard_outcomes" to "prs.json",
    )

    override suspend fun call(tool: String, args: Map<String, Any?>): String = withContext(Dispatchers.IO) {
        val file = fileForTool[tool] ?: error("No fixture for $tool")
        context.assets.open("fixtures/$file").bufferedReader().use { it.readText() }
    }
}
