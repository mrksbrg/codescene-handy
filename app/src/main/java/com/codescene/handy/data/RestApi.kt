package com.codescene.handy.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores a CodeScene personal access token, encrypted with an AES key that never leaves the Android Keystore.
 * The PAT is only used for REST actions the read-only MCP can't do (starting an analysis).
 */
class PatStore(context: Context) {
    private val prefs = context.getSharedPreferences("cs_pat", Context.MODE_PRIVATE)
    private val alias = "codescene-handy-pat"

    val hasToken: Boolean get() = prefs.contains("ct")

    fun save(token: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val ct = cipher.doFinal(token.trim().toByteArray())
        prefs.edit {
            putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            putString("ct", Base64.encodeToString(ct, Base64.NO_WRAP))
        }
    }

    fun load(): String? {
        val iv = prefs.getString("iv", null) ?: return null
        val ct = prefs.getString("ct", null) ?: return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(ct, Base64.NO_WRAP)))
        }.getOrNull()
    }

    fun clear() = prefs.edit { clear() }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }
}

sealed interface RunAnalysisResult {
    data object Started : RunAnalysisResult
    data class Refused(val message: String) : RunAnalysisResult
    data object BadToken : RunAnalysisResult
}

/** CodeScene Cloud REST API v2 (https://codescene.io/docs/integrations/rest-api.html). */
class CodeSceneRest(private val pat: () -> String?, private val host: String = "https://api.codescene.io") {

    suspend fun runAnalysis(projectId: Long): RunAnalysisResult = withContext(Dispatchers.IO) {
        val token = pat() ?: return@withContext RunAnalysisResult.BadToken
        val conn = (URL("$host/v2/projects/$projectId/run-analysis").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            conn.outputStream.use { it.write("{}".toByteArray()) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
            when {
                code in 200..299 -> RunAnalysisResult.Started
                code == 401 -> RunAnalysisResult.BadToken
                code == 403 -> RunAnalysisResult.Refused("Your token can't start analyses of this project.")
                code == 409 -> RunAnalysisResult.Refused(
                    "An analysis is already running or queued, or the daily limit was reached." + detail(text),
                )
                else -> RunAnalysisResult.Refused("CodeScene answered HTTP $code." + detail(text))
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun detail(body: String): String {
        val msg = runCatching {
            CsJson.parseToJsonElement(body).let { el ->
                (el as? kotlinx.serialization.json.JsonObject)?.let { o ->
                    (o["message"] ?: o["message-html"] ?: o["description"] ?: o["title"] ?: o["error"])?.toString()?.trim('"')
                }
            }
        }.getOrNull()
        return msg?.let { " ($it)" } ?: ""
    }
}
