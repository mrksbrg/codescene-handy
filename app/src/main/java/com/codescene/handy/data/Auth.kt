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
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * OAuth 2.1 (authorization code + PKCE, public client) against the CodeScene authorization server.
 * The client is identified by a Client ID Metadata Document hosted at [CLIENT_ID].
 */
object CsOAuth {
    const val CLIENT_ID = "https://mrksbrg.github.io/codescene-handy/client.json"
    const val AUTHORIZE = "https://codescene.io/oauth2/auth"
    const val TOKEN = "https://codescene.io/oauth2/token"
    const val SCOPE = "remote-mcp.read"
    const val RESOURCE = "https://codescene.io/mcp"
    const val REDIRECT_APP = "codescene-handy://oauth"
    const val REDIRECT_HTTPS = "https://mrksbrg.github.io/codescene-handy/callback.html"
}

@Serializable
private data class TokenResponse(
    val access_token: String,
    val refresh_token: String? = null,
    val expires_in: Long? = null,
    val token_type: String? = null,
)

class AuthManager(context: Context) {
    private val prefs = context.getSharedPreferences("cs_auth", Context.MODE_PRIVATE)
    private val lock = Mutex()

    val isSignedIn: Boolean get() = prefs.getString("refresh", null) != null || prefs.getString("access", null) != null

    /** Builds the authorization URL and remembers the PKCE verifier/state for the redirect. */
    fun startSignIn(useHttpsRedirect: Boolean): Uri {
        val verifier = randomToken(48)
        val state = randomToken(16)
        val redirect = if (useHttpsRedirect) CsOAuth.REDIRECT_HTTPS else CsOAuth.REDIRECT_APP
        prefs.edit {
            putString("pkce_verifier", verifier)
            putString("pkce_state", state)
            putString("pkce_redirect", redirect)
        }
        val challenge = b64url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        return Uri.parse(CsOAuth.AUTHORIZE).buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", CsOAuth.CLIENT_ID)
            .appendQueryParameter("redirect_uri", redirect)
            .appendQueryParameter("scope", CsOAuth.SCOPE)
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("resource", CsOAuth.RESOURCE)
            .build()
    }

    /** Handles codescene-handy://oauth?code=…&state=… (or ?error=…). */
    suspend fun completeSignIn(redirect: Uri) {
        redirect.getQueryParameter("error")?.let { err ->
            val desc = redirect.getQueryParameter("error_description")
            throw IllegalStateException("Sign-in failed: $err" + (desc?.let { " ($it)" } ?: ""))
        }
        val code = redirect.getQueryParameter("code") ?: error("No authorization code in redirect")
        val expectedState = prefs.getString("pkce_state", null)
        if (expectedState == null || redirect.getQueryParameter("state") != expectedState) error("Sign-in state mismatch, please try again")
        val verifier = prefs.getString("pkce_verifier", null) ?: error("Missing PKCE verifier")
        val redirectUri = prefs.getString("pkce_redirect", CsOAuth.REDIRECT_APP)!!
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
