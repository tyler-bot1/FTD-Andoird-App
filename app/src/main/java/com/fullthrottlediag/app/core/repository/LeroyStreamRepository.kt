package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.net.OkHttpSse
import com.fullthrottlediag.app.core.model.LeroyFeedbackRequest
import com.fullthrottlediag.app.core.model.LeroyHistoryResponse
import com.fullthrottlediag.app.core.model.LeroyMessageItem
import com.fullthrottlediag.app.core.model.LeroyMessagesResponse
import com.fullthrottlediag.app.core.model.LeroyReplyRequest
import com.fullthrottlediag.app.core.model.LeroySessionSummary
import com.fullthrottlediag.app.core.model.LeroyStartRequest
import com.fullthrottlediag.app.core.util.FtdResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Repository for the Leroy (unified agent) surface.
 *
 * Split out of [DiagnosticRepository] so that the SSE + REST interactions with the
 * `/diagnostics/sessions/:id/leroy/...` endpoints live in one focused module. Vehicle
 * context lookup still lives on [DiagnosticRepository] because it operates on the
 * shared session/reading cache.
 */
@Singleton
class LeroyStreamRepository @Inject constructor(
    @Named("sse") private val sseHttpClient: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun startLeroyChat(request: LeroyStartRequest): Flow<String> = channelFlow {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val startUrl = "$baseUrl/diagnostics/leroy/chat"

        Timber.tag("API").d("POST /leroy/chat (no session)")
        val bodyJson = json.encodeToString(LeroyStartRequest.serializer(), request)
        val startReq = Request.Builder()
            .url(startUrl)
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .header("Accept", "application/json")
            .build()

        val leroyId: String
        withContext(Dispatchers.IO) {
            sseHttpClient.newCall(startReq).execute().use { response ->
                Timber.tag("API").d("POST /leroy/chat response status=${response.code}")
                if (!response.isSuccessful) throw IOException("Leroy start failed: HTTP ${response.code}")
                val body = response.body?.string() ?: throw IOException("Empty response body")
                val obj = json.parseToJsonElement(body).jsonObject
                leroyId = obj["leroy_id"]?.jsonPrimitive?.contentOrNull
                    ?: throw IOException("No leroy_id in response")
                Timber.tag("API").d("Leroy chat started id=$leroyId")
            }
        }

        val streamUrl = "$baseUrl/diagnostics/sessions/0/leroy/$leroyId/stream"
        Timber.tag("API").d("GET /leroy/$leroyId/stream (chat)")
        val streamReq = Request.Builder()
            .url(streamUrl)
            .get()
            .header("Accept", "text/event-stream")
            .build()

        try {
            OkHttpSse.readEventStream(
                sseHttpClient,
                streamReq,
                onStatus = { code -> Timber.tag("API").d("GET /leroy/stream response status=$code") },
            ) { data ->
                send(data)
                true
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "startLeroyChat stream error leroyId=$leroyId")
            throw e
        }
    }

    fun startLeroy(sessionId: Int, request: LeroyStartRequest): Flow<String> = channelFlow {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val startUrl = "$baseUrl/diagnostics/sessions/$sessionId/leroy"

        Timber.tag("API").d("POST /leroy sessionId=$sessionId")
        val bodyJson = json.encodeToString(LeroyStartRequest.serializer(), request)
        val startReq = Request.Builder()
            .url(startUrl)
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .header("Accept", "application/json")
            .build()

        val leroyId: String
        withContext(Dispatchers.IO) {
            sseHttpClient.newCall(startReq).execute().use { response ->
                Timber.tag("API").d("POST /leroy response status=${response.code}")
                if (!response.isSuccessful) throw IOException("Leroy start failed: HTTP ${response.code}")
                val body = response.body?.string() ?: throw IOException("Empty response body")
                val obj = json.parseToJsonElement(body).jsonObject
                leroyId = obj["leroy_id"]?.jsonPrimitive?.contentOrNull
                    ?: throw IOException("No leroy_id in response")
                Timber.tag("API").d("Leroy started id=$leroyId")
            }
        }

        val streamUrl = "$baseUrl/diagnostics/sessions/$sessionId/leroy/$leroyId/stream"
        Timber.tag("API").d("GET /leroy/$leroyId/stream")
        val streamReq = Request.Builder()
            .url(streamUrl)
            .get()
            .header("Accept", "text/event-stream")
            .build()

        try {
            OkHttpSse.readEventStream(
                sseHttpClient,
                streamReq,
                onStatus = { code -> Timber.tag("API").d("GET /leroy/stream response status=$code") },
            ) { data ->
                send(data)
                true
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "startLeroy stream error sessionId=$sessionId leroyId=$leroyId")
            throw e
        }
    }

    /**
     * POST a technician reply to a paused Leroy interaction.
     *
     * Does NOT open a second SSE stream. The original stream opened by [startLeroy] remains
     * live while the graph is paused at an interrupt — it will automatically receive the
     * resumed events once the graph continues. Opening a second consumer on the same
     * asyncio.Queue would split events between two connections and break the UI state.
     */
    suspend fun replyToLeroy(
        sessionId: Int,
        leroyId: String,
        answer: String,
        replyType: String = "technician_answer",
    ) {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val replyUrl = "$baseUrl/diagnostics/sessions/$sessionId/leroy/$leroyId/reply"
        val bodyJson = json.encodeToString(
            LeroyReplyRequest.serializer(),
            LeroyReplyRequest(answer = answer, replyType = replyType),
        )
        Timber.tag("API").d("POST /leroy/$leroyId/reply")
        val replyReq = Request.Builder()
            .url(replyUrl)
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .header("Accept", "application/json")
            .build()
        withContext(Dispatchers.IO) {
            sseHttpClient.newCall(replyReq).execute().use { response ->
                Timber.tag("API").d("POST /leroy/reply response status=${response.code}")
                if (!response.isSuccessful) throw IOException("Leroy reply failed: HTTP ${response.code}")
            }
        }
    }

    /**
     * Fetch a short-lived ElevenLabs conversation token from our backend.
     * The backend calls ElevenLabs /v1/convai/conversation/token using the server-side API key
     * so we never expose it on device. Token is valid for ~10 minutes.
     */
    suspend fun getVoiceToken(): String {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val url = "$baseUrl/diagnostics/leroy/voice-token"
        Timber.tag("API").d("GET /diagnostics/leroy/voice-token")
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .build()
        return withContext(Dispatchers.IO) {
            sseHttpClient.newCall(req).execute().use { response ->
                Timber.tag("API").d("GET /voice-token response status=${response.code}")
                if (!response.isSuccessful) throw IOException("Voice token fetch failed: HTTP ${response.code}")
                val body = response.body?.string() ?: throw IOException("Empty voice token response")
                json.parseToJsonElement(body).jsonObject["token"]?.jsonPrimitive?.contentOrNull
                    ?: throw IOException("No token in voice token response")
            }
        }
    }

    suspend fun cancelLeroy(sessionId: Int, leroyId: String) {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val cancelUrl = "$baseUrl/diagnostics/sessions/$sessionId/leroy/$leroyId/cancel"
        Timber.tag("API").d("POST /leroy/$leroyId/cancel")
        val req = Request.Builder()
            .url(cancelUrl)
            .post("".toRequestBody("application/json".toMediaType()))
            .header("Accept", "application/json")
            .build()
        withContext(Dispatchers.IO) {
            sseHttpClient.newCall(req).execute().use { response ->
                Timber.tag("API").d("POST /leroy/cancel response status=${response.code}")
            }
        }
    }

    suspend fun submitLeroyFeedback(
        sessionId: Int,
        leroyId: String,
        feedback: LeroyFeedbackRequest,
    ): FtdResult<Unit> {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val url = "$baseUrl/diagnostics/sessions/$sessionId/leroy/$leroyId/feedback"
        val bodyJson = json.encodeToString(LeroyFeedbackRequest.serializer(), feedback)
        Timber.tag("API").d("POST /leroy/$leroyId/feedback diagnosisCorrect=${feedback.diagnosisCorrect}")
        val req = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .header("Accept", "application/json")
            .build()
        return try {
            withContext(Dispatchers.IO) {
                sseHttpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext FtdResult.Error("Feedback failed: HTTP ${response.code}")
                    }
                    FtdResult.Success(Unit)
                }
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "submitLeroyFeedback error")
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun fetchLeroyHistory(sessionId: Int): FtdResult<List<LeroySessionSummary>> {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val url = "$baseUrl/diagnostics/sessions/$sessionId/leroy/history"
        Timber.tag("API").d("GET /leroy/history sessionId=$sessionId")
        val req = Request.Builder().url(url).get().header("Accept", "application/json").build()
        return try {
            withContext(Dispatchers.IO) {
                sseHttpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) return@withContext FtdResult.Error("HTTP ${response.code}")
                    val body = response.body?.string() ?: return@withContext FtdResult.Error("Empty body")
                    val parsed = json.decodeFromString(LeroyHistoryResponse.serializer(), body)
                    FtdResult.Success(parsed.sessions)
                }
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "fetchLeroyHistory error")
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun fetchLeroyMessages(sessionId: Int, leroyId: String): FtdResult<List<LeroyMessageItem>> {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val url = "$baseUrl/diagnostics/sessions/$sessionId/leroy/$leroyId/messages"
        Timber.tag("API").d("GET /leroy/$leroyId/messages")
        val req = Request.Builder().url(url).get().header("Accept", "application/json").build()
        return try {
            withContext(Dispatchers.IO) {
                sseHttpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) return@withContext FtdResult.Error("HTTP ${response.code}")
                    val body = response.body?.string() ?: return@withContext FtdResult.Error("Empty body")
                    val parsed = json.decodeFromString(LeroyMessagesResponse.serializer(), body)
                    FtdResult.Success(parsed.messages)
                }
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "fetchLeroyMessages error")
            FtdResult.Error(e.message ?: "Network error")
        }
    }
}
