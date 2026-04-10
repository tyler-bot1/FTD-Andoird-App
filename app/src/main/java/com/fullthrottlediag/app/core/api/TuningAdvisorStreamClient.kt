package com.fullthrottlediag.app.core.api

import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.security.TokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedReader
import javax.inject.Inject
import javax.inject.Singleton

/**
 * POST /diagnostics/sessions/:id/tuning-advisor returns SSE ([`text/event-stream`]), not JSON.
 */
@Singleton
class TuningAdvisorStreamClient @Inject constructor(
    private val client: OkHttpClient,
    private val tokenStore: TokenStore,
) {
    suspend fun stream(
        sessionId: Int,
        onChunk: (String) -> Unit,
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        val token = tokenStore.getToken()
        if (token.isNullOrBlank()) {
            onError("Not authenticated")
            return@withContext
        }
        val url = BuildConfig.API_BASE_URL.trimEnd('/') + "/diagnostics/sessions/$sessionId/tuning-advisor"
        val body = "{}".toRequestBody("application/json".toMediaType())
        val req = Request.Builder()
            .url(url)
            .post(body)
            .addHeader("Authorization", "Bearer $token")
            .build()
        try {
            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) {
                    onError("HTTP ${response.code}")
                    return@use
                }
                val stream = response.body?.byteStream() ?: run {
                    onError("Empty body")
                    return@use
                }
                BufferedReader(stream.reader(Charsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (!line.startsWith("data: ")) continue
                        val payload = line.removePrefix("data: ").trim()
                        if (payload.isEmpty()) continue
                        try {
                            val jo = JSONObject(payload)
                            when {
                                jo.optBoolean("done", false) -> {
                                    onDone()
                                    return@use
                                }
                                jo.has("error") -> {
                                    onError(jo.optString("error", "stream error"))
                                    return@use
                                }
                                jo.has("content") -> onChunk(jo.getString("content"))
                            }
                        } catch (_: Exception) {
                            /* ignore malformed line */
                        }
                    }
                }
                onDone()
            }
        } catch (e: Exception) {
            onError(e.message ?: "stream failed")
        }
    }
}
