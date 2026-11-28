package com.codescene.handy.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.Closeable
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * OAuth 2.1 (authorization code + PKCE, public client) against the CodeScene authorization server.
 *
 * Prototype choice: we sign in as CodeScene's built-in public client `cs-remote-mcp`, the documented client id for
 * user-configured MCP clients without CIMD support. It accepts loopback redirects
 * `http://127.0.0.1:<any port>/callback`, received here by [LoopbackReceiver].
 * Before wider distribution, switch to the app's own CIMD client (docs/client.json) and have it allowlisted by
 * account admins (ADR-0006 in the CodeScene repo).
 */
object CsOAuth {
    const val CLIENT_ID = "cs-remote-mcp"
    const val AUTHORIZE = "https://codescene.io/oauth2/auth"
    const val TOKEN = "https://codescene.io/oauth2/token"
    const val SCOPE = "remote-mcp.read"
    const val RESOURCE = "https://codescene.io/mcp"

    /** Deep link the loopback page uses to bring the app back to the front. */
    const val RETURN_INTENT = "intent://oauth#Intent;scheme=codescene-handy;package=com.codescene.handy;end"
}

@Serializable
private data class TokenResponse(
    val access_token: String,
    val refresh_token: String? = null,
    val expires_in: Long? = null,
    val token_type: String? = null,
)

/**
 * One-shot HTTP server on 127.0.0.1 that receives the OAuth redirect from the browser
 * and answers with a small page that sends the user back to the app.
 */
class LoopbackReceiver : Closeable {
    private val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
    val redirectUri: String = "http://127.0.0.1:${server.localPort}/callback"

    /** Blocks (on IO) until the browser hits /callback; returns the redirect URI with its query. */
    suspend fun await(): Uri = withContext(Dispatchers.IO) {
        server.soTimeout = 10 * 60_000
        var result: Uri? = null
        while (result == null) {
            val socket = server.accept()
            try {
                val requestLine = socket.getInputStream().bufferedReader().readLine().orEmpty()
                val target = requestLine.split(' ').getOrNull(1).orEmpty()
                val out = socket.getOutputStream()
                if (target.startsWith("/callback")) {
                    val uri = Uri.parse("http://127.0.0.1$target")
                    out.write(httpResponse(200, page(uri.getQueryParameter("error"), uri.getQueryParameter("error_description"))))
                    result = uri
                } else {
                    out.write(httpResponse(404, "<p>Not found</p>"))
                }
                out.flush()
            } finally {
                socket.close()
            }
        }
        result
    }

    override fun close() {
        runCatching { server.close() }
    }

    private fun httpResponse(code: Int, html: String): ByteArray {
        val body = html.toByteArray()
        val status = if (code == 200) "200 OK" else "404 Not Found"
        return ("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray() + body
    }

    private fun page(error: String?, description: String?): String {
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val (title, msg) = if (error == null) {
            "Signed in" to "Returning to CodeScene Handy…"
        } else {
            "Sign-in failed" to esc(error + (description?.let { ": $it" } ?: ""))
        }
        return """<!doctype html><html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1"><title>CodeScene Handy</title>
            <style>body{font-family:system-ui,sans-serif;background:#0B1A33;color:#F2F4F8;display:grid;place-items:center;
            min-height:100vh;margin:0;padding:16px;text-align:center}p{color:#B3BCCD}
            a{display:inline-block;margin-top:16px;background:#5ED5D9;color:#162C53;padding:12px 20px;border-radius:6px;
            text-decoration:none;font-weight:600}</style></head>
            <body><main><h1>$title</h1><p>$msg</p><a href="${CsOAuth.RETURN_INTENT}">Open CodeScene Handy</a></main>
            <script>setTimeout(function(){location.href="${CsOAuth.RETURN_INTENT}";},300);</script></body></html>"""
    }
}

class AuthManager(context: Context) {
    private val prefs = context.getSharedPreferences("cs_auth", Context.MODE_PRIVATE)
    private val lock = Mutex()

    val isSignedIn: Boolean get() = prefs.getString("refresh", null) != null || prefs.getString("access", null) != null

    /** Builds the authorization URL for [redirectUri] and remembers the PKCE verifier/state. */
    fun authorizationUrl(redirectUri: String): Uri {
        val verifier = randomToken(48)
        val state = randomToken(16)
        prefs.edit {
            putString("pkce_verifier", verifier)
            putString("pkce_state", state)
            putString("pkce_redirect", redirectUri)
        }
        val challenge = b64url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        return Uri.parse(CsOAuth.AUTHORIZE).buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", CsOAuth.CLIENT_ID)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("scope", CsOAuth.SCOPE)
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("resource", CsOAuth.RESOURCE)
            .build()
    }

    /** Exchanges the code from the redirect (…/callback?code=…&state=… or ?error=…) for tokens. */
    suspend fun completeSignIn(redirect: Uri) {
        redirect.getQueryParameter("error")?.let { err ->
            val desc = redirect.getQueryParameter("error_description")
            throw IllegalStateException("Sign-in failed: $err" + (desc?.let { " ($it)" } ?: ""))
        }
        val code = redirect.getQueryParameter("code") ?: error("No authorization code in redirect")
        val expectedState = prefs.getString("pkce_state", null)
        if (expectedState == null || redirect.getQueryParameter("state") != expectedState) error("Sign-in state mismatch, please try again")
        val verifier = prefs.getString("pkce_verifier", null) ?: error("Missing PKCE verifier")
        val redirectUri = prefs.getString("pkce_redirect", null) ?: error("Missing redirect URI")
        val tokens = postForm(
            mapOf(
                "grant_type" to "authorization_code",
                "code" to code,
                "redirect_uri" to redirectUri,
                "client_id" to CsOAuth.CLIENT_ID,
                "code_verifier" to verifier,
                "resource" to CsOAuth.RESOURCE,
            ),
        )
        save(tokens)
        prefs.edit { remove("pkce_verifier"); remove("pkce_state") }
    }

    /** Returns a usable access token, refreshing it when it is about to expire. */
    suspend fun accessToken(forceRefresh: Boolean = false): String = lock.withLock {
        val access = prefs.getString("access", null)
        val expiresAt = prefs.getLong("expires_at", 0L)
        if (!forceRefresh && access != null && System.currentTimeMillis() < expiresAt - 60_000) return access
        val refresh = prefs.getString("refresh", null) ?: throw UnauthorizedException()
        val tokens = postForm(
            mapOf(
                "grant_type" to "refresh_token",
                "refresh_token" to refresh,
                "client_id" to CsOAuth.CLIENT_ID,
                "resource" to CsOAuth.RESOURCE,
            ),
        )
        save(tokens)
        tokens.access_token
    }

    fun signOut() = prefs.edit { clear() }

    private fun save(t: TokenResponse) = prefs.edit {
        putString("access", t.access_token)
        t.refresh_token?.let { putString("refresh", it) }
        putLong("expires_at", System.currentTimeMillis() + (t.expires_in ?: 3600L) * 1000)
    }

    private suspend fun postForm(form: Map<String, String>): TokenResponse = withContext(Dispatchers.IO) {
        val body = form.entries.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        val conn = (URL(CsOAuth.TOKEN).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) {
                Log.w("CsAuth", "Token endpoint HTTP $code: $text")
                if (form["grant_type"] == "refresh_token" && code in 400..401) {
                    signOut(); throw UnauthorizedException()
                }
                error("Token request failed (HTTP $code): $text")
            }
            CsJson.decodeFromString<TokenResponse>(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun randomToken(bytes: Int) = ByteArray(bytes).also { SecureRandom().nextBytes(it) }.let(::b64url)
    private fun b64url(b: ByteArray) = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
}
