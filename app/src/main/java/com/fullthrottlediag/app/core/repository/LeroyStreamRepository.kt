package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.net.OkHttpSse
import com.fullthrottlediag.app.core.model.LeroyFeedbackRequest
import com.fullthrottlediag.app.core.model.LeroyHistoryResponse
import com.fullthrottlediag.app.core.model.LeroyHubHistoryResponse
import com.fullthrottlediag.app.core.model.LeroyHubMessagesResponse
import com.fullthrottlediag.app.core.model.LeroyMessageItem
import com.fullthrottlediag.app.core.model.LeroyMessagesResponse
import com.fullthrottlediag.app.core.model.LeroyReplyRequest
import com.fullthrottlediag.app.core.model.LeroySessionSummary
import com.fullthrottlediag.app.core.model.LeroySnapshotResult
import com.fullthrottlediag.app.core.model.LeroyStartRequest
import com.fullthrottlediag.app.core.util.FtdResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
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
/** Ephemeral Deepgram access token issued by the Node /voice/deepgram-token route. */
data class DeepgramTokenResponse(val token: String, val expiresInSec: Int)

@Singleton
class LeroyStreamRepository @Inject constructor(
    @Named("sse") private val sseHttpClient: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Leroy request payloads omit null fields to keep context lean. The global
     * kotlinx.serialization default is `encodeDefaults = true`, which would
     * send `"field": null` for every unused PID in `LiveSnapshotPayload` (~55
     * fields). That adds ~600 tokens of noise per request without giving the
     * model any information it can act on.
     */
    private val leanJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun startLeroyChat(request: LeroyStartRequest): Flow<String> = channelFlow {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val startUrl = "$baseUrl/diagnostics/leroy/chat"

        Timber.tag("API").d("POST /leroy/chat (no session)")
        val bodyJson = leanJson.encodeToString(LeroyStartRequest.serializer(), request)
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
        val bodyJson = leanJson.encodeToString(LeroyStartRequest.serializer(), request)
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
     * POST a technician reply to a paused Leroy interaction, then open a fresh SSE stream
     * to receive the resumed events.
     *
     * Why reopen the stream: when the Python agent hits an `ask_technician` interrupt,
     * it emits a terminal `None` on the event queue and `remove_queue(leroy_id)` runs in
     * the SSE generator's `finally`. That closes the original stream connection. When the
     * client POSTs a reply, `resume_leroy` creates a brand new queue and re-emits events
     * into it — so the client MUST open a new GET stream to receive them. Without this,
     * the UI hangs forever after submit/skip with no feedback.
     *
     * Returns a Flow of raw SSE `data:` payloads (JSON strings). The flow completes when
     * the backend signals done (final_answer, error, or another pause).
     */
    fun replyToLeroy(
        sessionId: Int,
        leroyId: String,
        answer: String,
        replyType: String = "technician_answer",
    ): Flow<String> = channelFlow {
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

        val streamUrl = "$baseUrl/diagnostics/sessions/$sessionId/leroy/$leroyId/stream"
        Timber.tag("API").d("GET /leroy/$leroyId/stream (resume after reply)")
        val streamReq = Request.Builder()
            .url(streamUrl)
            .get()
            .header("Accept", "text/event-stream")
            .build()

        try {
            OkHttpSse.readEventStream(
                sseHttpClient,
                streamReq,
                onStatus = { code -> Timber.tag("API").d("GET /leroy/resume stream response status=$code") },
            ) { data ->
                send(data)
                true
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "replyToLeroy resume stream error leroyId=$leroyId")
            throw e
        }
    }

    /**
     * Open a fresh SSE stream against an existing Leroy interaction. Used when the app
     * reopens the Leroy screen while analysis is still running in the background (e.g.
     * the technician navigated away and came back via the persistent banner).
     */
    fun openLeroyStream(sessionId: Int, leroyId: String): Flow<String> = channelFlow {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val streamUrl = "$baseUrl/diagnostics/sessions/$sessionId/leroy/$leroyId/stream"
        Timber.tag("API").d("GET /leroy/$leroyId/stream (reopen)")
        val streamReq = Request.Builder()
            .url(streamUrl)
            .get()
            .header("Accept", "text/event-stream")
            .build()

        try {
            OkHttpSse.readEventStream(
                sseHttpClient,
                streamReq,
                onStatus = { code -> Timber.tag("API").d("GET /leroy/reopen stream response status=$code") },
            ) { data ->
                send(data)
                true
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "openLeroyStream error leroyId=$leroyId")
            throw e
        }
    }

    /**
     * Submit a technician photo as evidence for an active Leroy investigation.
     *
     * The Node backend forwards the image + caption to the Python agent as a
     * `photo_submission` reply. Leroy will then decide whether to call the
     * `analyze_photo` vision tool. We DON'T open an SSE stream here — the
     * existing Leroy stream remains authoritative for event delivery. Caller
     * should only invoke this while [openLeroyStream] is already live.
     */
    suspend fun submitLeroyPhoto(
        sessionId: Int,
        leroyId: String,
        imageBase64: String,
        mimeType: String = "image/jpeg",
        caption: String? = null,
        focus: String? = null,
    ) {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val url = "$baseUrl/diagnostics/sessions/$sessionId/photo"
        val payload = buildJsonObject {
            put("leroyId", leroyId)
            put("imageBase64", imageBase64)
            put("mimeType", mimeType)
            if (!caption.isNullOrBlank()) put("caption", caption)
            if (!focus.isNullOrBlank()) put("focus", focus)
        }.toString()
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody("application/json".toMediaType()))
            .header("Accept", "application/json")
            .build()
        withContext(Dispatchers.IO) {
            sseHttpClient.newCall(req).execute().use { response ->
                Timber.tag("API").d("POST /sessions/$sessionId/photo response status=${response.code}")
                if (!response.isSuccessful) {
                    throw IOException("Photo upload failed: HTTP ${response.code}")
                }
            }
        }
    }

    /**
     * Fetch a short-lived Deepgram access token from our backend. The Node
     * proxy calls Deepgram /v1/auth/grant using the server-side root key —
     * the phone only ever sees a ~60s token it can use to open a direct
     * WebSocket to Deepgram.
     */
    suspend fun getDeepgramToken(): DeepgramTokenResponse {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val url = "$baseUrl/voice/deepgram-token"
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .build()
        return withContext(Dispatchers.IO) {
            sseHttpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Deepgram token fetch failed: HTTP ${response.code}")
                val body = response.body?.string() ?: throw IOException("Empty Deepgram token response")
                val obj = json.parseToJsonElement(body).jsonObject
                val token = obj["token"]?.jsonPrimitive?.contentOrNull
                    ?: throw IOException("No token in Deepgram response")
                val expires = obj["expiresIn"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 60
                DeepgramTokenResponse(token = token, expiresInSec = expires)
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

    suspend fun fetchLeroySnapshot(sessionId: Int, leroyId: String): FtdResult<LeroySnapshotResult> {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val url = "$baseUrl/diagnostics/sessions/$sessionId/leroy/$leroyId"
        Timber.tag("API").d("GET /leroy/$leroyId (snapshot)")
        val req = Request.Builder().url(url).get().header("Accept", "application/json").build()
        return try {
            withContext(Dispatchers.IO) {
                sseHttpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) return@withContext FtdResult.Error("HTTP ${response.code}")
                    val body = response.body?.string() ?: return@withContext FtdResult.Error("Empty body")
                    val parsed = json.decodeFromString(LeroySnapshotResult.serializer(), body)
                    FtdResult.Success(parsed)
                }
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "fetchLeroySnapshot error")
            FtdResult.Error(e.message ?: "Network error")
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

    /**
     * Cross-session paginated Leroy history for the Hub screen.
     *
     * @param type one of "all", "chat", "diagnosis"
     */
    suspend fun fetchLeroyHubHistory(
        type: String,
        page: Int,
        pageSize: Int,
    ): FtdResult<LeroyHubHistoryResponse> {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val url = "$baseUrl/diagnostics/leroy/history?type=$type&page=$page&pageSize=$pageSize"
        Timber.tag("API").d("GET /leroy/history type=$type page=$page")
        val req = Request.Builder().url(url).get().header("Accept", "application/json").build()
        return try {
            withContext(Dispatchers.IO) {
                sseHttpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) return@withContext FtdResult.Error("HTTP ${response.code}")
                    val body = response.body?.string() ?: return@withContext FtdResult.Error("Empty body")
                    FtdResult.Success(json.decodeFromString(LeroyHubHistoryResponse.serializer(), body))
                }
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "fetchLeroyHubHistory error")
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    /** Fetch persisted messages for a past Leroy chat so the Hub can resume it. */
    suspend fun fetchLeroyHubMessages(
        leroyId: String,
        page: Int = 1,
        pageSize: Int = 200,
    ): FtdResult<LeroyHubMessagesResponse> {
        val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
        val url = "$baseUrl/diagnostics/leroy/$leroyId/messages?page=$page&pageSize=$pageSize"
        Timber.tag("API").d("GET /leroy/$leroyId/messages (hub)")
        val req = Request.Builder().url(url).get().header("Accept", "application/json").build()
        return try {
            withContext(Dispatchers.IO) {
                sseHttpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) return@withContext FtdResult.Error("HTTP ${response.code}")
                    val body = response.body?.string() ?: return@withContext FtdResult.Error("Empty body")
                    FtdResult.Success(json.decodeFromString(LeroyHubMessagesResponse.serializer(), body))
                }
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "fetchLeroyHubMessages error")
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
