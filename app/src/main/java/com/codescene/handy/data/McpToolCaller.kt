package com.codescene.handy.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

/**
 * Minimal MCP client over Streamable HTTP for the hosted CodeScene MCP.
 * Auth: OAuth 2.1 bearer token with scope `remote-mcp.read` (see docs in README).
 */
class McpToolCaller(
    private val tokenProvider: suspend (forceRefresh: Boolean) -> String,
    private val endpoint: String = "https://codescene.io/mcp",
) : ToolCaller {

    private val ids = AtomicInteger(1)
    private val initLock = Mutex()
    private var sessionId: String? = null
    private var initialized = false

    override suspend fun call(tool: String, args: Map<String, Any?>): String {
        ensureInitialized()
        val result = rpc("tools/call", buildJsonObject {
            put("name", tool)
            put("arguments", JsonObject(args.filterValues { it != null }.mapValues { toJson(it.value) }))
        })
        val obj = result.jsonObject
        val text = obj["content"]?.jsonArray
            ?.firstOrNull { it.jsonObject["type"]?.jsonPrimitive?.content == "text" }
            ?.jsonObject?.get("text")?.jsonPrimitive?.content
            ?: error("Tool $tool returned no text content")
        if (obj["isError"]?.jsonPrimitive?.content == "true") error("Tool $tool failed: $text")
        return text
    }

    private suspend fun ensureInitialized() = initLock.withLock {
        if (initialized) return@withLock
        rpc("initialize", buildJsonObject {
            put("protocolVersion", "2025-06-18")
            put("capabilities", JsonObject(emptyMap()))
            put("clientInfo", buildJsonObject {
                put("name", "codescene-handy")
                put("version", "0.1.0")
            })
        })
        notify("notifications/initialized")
        initialized = true
    }

    private suspend fun notify(method: String) {
        post(buildJsonObject {
            put("jsonrpc", "2.0")
            put("method", method)
        }.toString())
    }

    private suspend fun rpc(method: String, params: JsonObject): JsonElement {
        val id = ids.getAndIncrement()
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }.toString()
        val raw = post(body) ?: error("Empty response to $method")
        val msg = CsJson.parseToJsonElement(raw).jsonObject
        msg["error"]?.let { error("MCP error on $method: $it") }
        return msg["result"] ?: JsonNull
    }

    /** POSTs a JSON-RPC message, retrying once with a refreshed token on 401. */
    private suspend fun post(body: String): String? =
        try {
            postOnce(body, tokenProvider(false))
        } catch (e: UnauthorizedException) {
            postOnce(body, tokenProvider(true))
        }

    /** Handles both application/json and text/event-stream replies. */
    private suspend fun postOnce(body: String, token: String): String? = withContext(Dispatchers.IO) {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json, text/event-stream")
            setRequestProperty("Authorization", "Bearer $token")
            sessionId?.let { setRequestProperty("Mcp-Session-Id", it) }
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            if (code == 401) throw UnauthorizedException()
            if (code == 202) return@withContext null
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                error("HTTP $code from MCP: $err")
            }
            conn.getHeaderField("Mcp-Session-Id")?.let { sessionId = it }
            val text = conn.inputStream.bufferedReader().readText()
            if (conn.contentType?.startsWith("text/event-stream") == true) {
                // Take the last `data:` payload that is a JSON-RPC response.
                text.lineSequence()
                    .filter { it.startsWith("data:") }
                    .map { it.removePrefix("data:").trim() }
                    .lastOrNull { it.contains("\"id\"") }
            } else text
        } finally {
            conn.disconnect()
        }
    }

    private fun toJson(v: Any?): JsonElement = when (v) {
        null -> JsonNull
        is Number -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        is String -> JsonPrimitive(v)
        is List<*> -> JsonArray(v.map { toJson(it) })
        else -> JsonPrimitive(v.toString())
    }
}

class UnauthorizedException : Exception("Not signed in to CodeScene")
