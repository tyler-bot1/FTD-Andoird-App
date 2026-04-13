package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.db.dao.ReadingDao
import com.fullthrottlediag.app.core.db.dao.SessionDao
import com.fullthrottlediag.app.core.db.entity.ReadingEntity
import com.fullthrottlediag.app.core.db.entity.SessionEntity
import com.fullthrottlediag.app.core.model.AddReadingRequest
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.LlmTokenUsage
import com.fullthrottlediag.app.core.model.OdbReading
import com.fullthrottlediag.app.core.model.SessionOutcomeRequest
import com.fullthrottlediag.app.core.model.StreamAnalysisRequest
import com.fullthrottlediag.app.core.model.StreamToken
import com.fullthrottlediag.app.core.telemetry.AiUsageTelemetry
import com.fullthrottlediag.app.core.util.FtdResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DiagnosticRepository @Inject constructor(
    private val api: FtdApiService,
    private val sessionDao: SessionDao,
    private val readingDao: ReadingDao,
    private val okHttpClient: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

    // ── Sessions ─────────────────────────────────────────────────────────────

    fun observeSessions(): Flow<List<DiagnosticSession>> =
        sessionDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    fun getCachedSession(id: Int): DiagnosticSession? =
        sessionDao.getByIdSync(id)?.toDomain()

    fun getPastRepairsByVin(vin: String, excludeSessionId: Int): List<DiagnosticSession> {
        if (vin.isBlank()) return emptyList()
        return sessionDao.getByVinSync(vin)
            .filter { it.id != excludeSessionId }
            .map { it.toDomain() }
            .filter { it.repairActions.isNotEmpty() }
    }

    suspend fun syncSessions(): FtdResult<List<DiagnosticSession>> {
        return try {
            val response = api.getSessions()
            if (response.isSuccessful) {
                val sessions = response.body()!!
                sessionDao.upsertAll(sessions.map { it.toEntity() })
                Timber.tag("Diag").i("synced ${sessions.size} sessions")
                FtdResult.Success(sessions)
            } else {
                val code = response.code()
                val errBody = response.errorBody()?.string()?.take(300)
                Timber.tag("Diag").w("syncSessions failed status=$code body=$errBody")
                FtdResult.Error("Failed to load sessions: $code", code = code)
            }
        } catch (e: Exception) {
            Timber.tag("Diag").e(e, "syncSessions network error")
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun createSession(request: CreateSessionRequest): FtdResult<DiagnosticSession> {
        Timber.tag("Diag").i("createSession vehicle=${request.vehicleMake} ${request.vehicleModel} ${request.vehicleYear}")
        return try {
            val response = api.createSession(request)
            if (response.isSuccessful) {
                val session = response.body()!!
                sessionDao.upsert(session.toEntity())
                Timber.tag("Diag").i("session created id=${session.id}")
                FtdResult.Success(session)
            } else {
                val code = response.code()
                val errBody = response.errorBody()?.string()?.take(300)
                Timber.tag("Diag").w("createSession failed status=$code body=$errBody")
                FtdResult.Error("Failed to create session: $code", code = code)
            }
        } catch (e: Exception) {
            Timber.tag("Diag").e(e, "createSession network error")
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun getSession(id: Int): FtdResult<DiagnosticSession> {
        return try {
            val response = api.getSession(id)
            if (response.isSuccessful) {
                val session = response.body()!!
                sessionDao.upsert(session.toEntity())
                readingDao.deleteForSession(id)
                readingDao.upsertAll(session.readings.map { it.toEntity() })
                FtdResult.Success(session)
            } else {
                val code = response.code()
                FtdResult.Error("Failed to load session: $code", code = code)
            }
        } catch (e: Exception) {
            // Return cached version on network failure
            val cached = sessionDao.getById(id)
            if (cached != null) {
                val readings = readingDao.getForSession(id).map { it.toDomain() }
                FtdResult.Success(cached.toDomain().copy(readings = readings))
            } else {
                FtdResult.Error(e.message ?: "Network error")
            }
        }
    }

    suspend fun deleteSession(id: Int): FtdResult<Unit> {
        return try {
            val response = api.deleteSession(id)
            if (response.isSuccessful) {
                sessionDao.delete(id)
                FtdResult.Success(Unit)
            } else {
                val code = response.code()
                FtdResult.Error("Failed to delete session: $code", code = code)
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun addReading(sessionId: Int, request: AddReadingRequest): FtdResult<OdbReading> {
        return try {
            val response = api.addReading(sessionId, request)
            if (response.isSuccessful) {
                val reading = response.body()!!
                readingDao.upsert(reading.toEntity())
                FtdResult.Success(reading)
            } else {
                val code = response.code()
                FtdResult.Error("Failed to add reading: $code", code = code)
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    /**
     * SSE stream from [POST /diagnostics/sessions/{id}/analyze/stream].
     * Each emission is a text token; server ends with `data: [DONE]`.
     */
    fun streamAnalysis(sessionId: Int, request: StreamAnalysisRequest): Flow<String> = channelFlow {
        val sessionRow = sessionDao.getById(sessionId)
        val url = "${BuildConfig.API_BASE_URL.trimEnd('/')}/diagnostics/sessions/$sessionId/analyze/stream"
        val bodyJson = json.encodeToString(StreamAnalysisRequest.serializer(), request)
        val requestBodyChars = bodyJson.length
        val httpReq = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .header("Accept", "text/event-stream")
            .build()
        val startMs = System.currentTimeMillis()
        var httpStatus = 0
        var outputChars = 0
        var lastUsage: LlmTokenUsage? = null
        try {
            withContext(Dispatchers.IO) {
                okHttpClient.newCall(httpReq).execute().use { response ->
                    httpStatus = response.code
                    if (!response.isSuccessful) {
                        throw IOException("Stream failed: HTTP ${response.code}")
                    }
                    val source = response.body?.source()
                        ?: throw IOException("Empty response body")
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty()) continue
                        if (data == "[DONE]") break
                        val payload = parseStreamSsePayload(data)
                        payload.token?.let { t ->
                            outputChars += t.length
                            send(t)
                        }
                        if (payload.usage != null) lastUsage = payload.usage
                    }
                }
            }
            val durationMs = System.currentTimeMillis() - startMs
            AiUsageTelemetry.logAnalyzeStream(
                sessionId, sessionRow, httpStatus, durationMs, requestBodyChars, outputChars, lastUsage, null,
            )
        } catch (e: Exception) {
            val durationMs = System.currentTimeMillis() - startMs
            val status = if (httpStatus == 0) -1 else httpStatus
            AiUsageTelemetry.logAnalyzeStream(
                sessionId, sessionRow, status, durationMs, requestBodyChars, outputChars, lastUsage, e.message,
            )
            throw e
        }
    }

    private fun parseStreamSsePayload(data: String): StreamSsePayload {
        return try {
            val obj = json.parseToJsonElement(data).jsonObject
            val token = obj["token"]?.jsonPrimitive?.contentOrNull
            val usageEl = obj["usage"]
            val usage = when {
                usageEl == null || usageEl is JsonNull -> null
                else -> json.decodeFromJsonElement(LlmTokenUsage.serializer(), usageEl)
            }
            StreamSsePayload(token, usage)
        } catch (_: Exception) {
            val legacy = runCatching { json.decodeFromString(StreamToken.serializer(), data).token }.getOrNull()
            StreamSsePayload(legacy, null)
        }
    }

    private data class StreamSsePayload(val token: String?, val usage: LlmTokenUsage?)

    /**
     * SSE stream from [POST /diagnostics/sessions/{id}/investigate].
     * Emits raw JSON event strings; caller parses the type field.
     */
    fun startInvestigation(sessionId: Int): Flow<String> = channelFlow {
        val url = "${BuildConfig.API_BASE_URL.trimEnd('/')}/diagnostics/sessions/$sessionId/investigate"
        val httpReq = Request.Builder()
            .url(url)
            .post("{}".toRequestBody("application/json".toMediaType()))
            .header("Accept", "text/event-stream")
            .build()
        try {
            withContext(Dispatchers.IO) {
                okHttpClient.newCall(httpReq).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Investigation failed: HTTP ${response.code}")
                    val source = response.body?.source() ?: throw IOException("Empty response body")
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty()) continue
                        send(data)
                    }
                }
            }
        } catch (e: Exception) {
            Timber.tag("Diag").e(e, "startInvestigation stream error sessionId=$sessionId")
            throw e
        }
    }

    /**
     * SSE stream from [POST /diagnostics/sessions/{id}/investigate/reply].
     * Resumes a paused investigation after the technician answers a question.
     */
    fun replyToInvestigation(sessionId: Int, investigationId: Int, answer: String): Flow<String> = channelFlow {
        val url = "${BuildConfig.API_BASE_URL.trimEnd('/')}/diagnostics/sessions/$sessionId/investigate/reply"
        val bodyJson = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put("investigationId", kotlinx.serialization.json.JsonPrimitive(investigationId))
                put("answer", kotlinx.serialization.json.JsonPrimitive(answer))
            }
        )
        val httpReq = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .header("Accept", "text/event-stream")
            .build()
        try {
            withContext(Dispatchers.IO) {
                okHttpClient.newCall(httpReq).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Investigation reply failed: HTTP ${response.code}")
                    val source = response.body?.source() ?: throw IOException("Empty response body")
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty()) continue
                        send(data)
                    }
                }
            }
        } catch (e: Exception) {
            Timber.tag("Diag").e(e, "replyToInvestigation stream error sessionId=$sessionId investigationId=$investigationId")
            throw e
        }
    }

    suspend fun analyzeSession(id: Int): FtdResult<String> {
        Timber.tag("Diag").i("analyzeSession id=$id")
        val startMs = System.currentTimeMillis()
        val sessionRow = sessionDao.getById(id)
        return try {
            val response = api.analyzeSession(id)
            val durationMs = System.currentTimeMillis() - startMs
            val code = response.code()
            if (response.isSuccessful) {
                val body = response.body()!!
                AiUsageTelemetry.logAnalyzeBatch(
                    id, sessionRow, code, durationMs, body.analysis.length, body.usage, null,
                )
                Timber.tag("Diag").i("analyzeSession complete id=$id")
                FtdResult.Success(body.analysis)
            } else {
                val err = response.errorBody()?.string()?.take(300)
                AiUsageTelemetry.logAnalyzeBatch(id, sessionRow, code, durationMs, 0, null, err)
                Timber.tag("Diag").w("analyzeSession failed id=$id status=$code")
                FtdResult.Error("Analysis failed: $code", code = code)
            }
        } catch (e: Exception) {
            val durationMs = System.currentTimeMillis() - startMs
            AiUsageTelemetry.logAnalyzeBatch(id, sessionRow, 0, durationMs, 0, null, e.message)
            Timber.tag("Diag").e(e, "analyzeSession network error id=$id")
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun completeSession(id: Int): FtdResult<DiagnosticSession> {
        return try {
            val response = api.completeSession(id)
            if (response.isSuccessful) {
                val session = response.body()!!
                sessionDao.upsert(session.toEntity())
                FtdResult.Success(session)
            } else {
                val code = response.code()
                FtdResult.Error("Failed to complete session: $code", code = code)
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun submitOutcome(id: Int, request: SessionOutcomeRequest): FtdResult<DiagnosticSession> {
        Timber.tag("Diag").i("submitOutcome id=$id actions=${request.repairActions.size} resolved=${request.resolved}")
        return try {
            val response = api.submitSessionOutcome(id, request)
            if (response.isSuccessful) {
                val session = response.body()!!
                sessionDao.upsert(session.toEntity())
                Timber.tag("Diag").i("outcome submitted id=$id")
                FtdResult.Success(session)
            } else {
                val code = response.code()
                Timber.tag("Diag").w("submitOutcome failed id=$id status=$code")
                FtdResult.Error("Failed to save outcome: $code", code = code)
            }
        } catch (e: Exception) {
            Timber.tag("Diag").e(e, "submitOutcome network error id=$id")
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    // ── Mappers ───────────────────────────────────────────────────────────────

    private fun DiagnosticSession.toEntity() = SessionEntity(
        id = id, title = title, vehicleMake = vehicleMake, vehicleModel = vehicleModel,
        vehicleYear = vehicleYear, vehicleVin = vehicleVin, customerConcern = customerConcern,
        status = status, aiSummary = aiSummary,
        repairActionsJson = if (repairActions.isNotEmpty()) json.encodeToString(ListSerializer(String.serializer()), repairActions) else null,
        repairResolved = repairResolved, repairNotes = repairNotes,
        createdAt = createdAt, completedAt = completedAt,
    )

    private fun SessionEntity.toDomain() = DiagnosticSession(
        id = id, title = title, vehicleMake = vehicleMake, vehicleModel = vehicleModel,
        vehicleYear = vehicleYear, vehicleVin = vehicleVin, customerConcern = customerConcern,
        status = status, aiSummary = aiSummary,
        repairActions = repairActionsJson?.let { runCatching { json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrDefault(emptyList()) } ?: emptyList(),
        repairResolved = repairResolved, repairNotes = repairNotes,
        createdAt = createdAt, completedAt = completedAt,
    )

    private fun OdbReading.toEntity() = ReadingEntity(
        id = id, sessionId = sessionId, rpm = rpm, speed = speed, coolantTemp = coolantTemp,
        intakeTemp = intakeTemp, throttlePos = throttlePos, mafRate = mafRate,
        o2Voltage = o2Voltage, fuelTrim = fuelTrim, engineLoad = engineLoad,
        fuelPressure = fuelPressure, voltage = voltage,
        dtcCodesJson = json.encodeToString(ListSerializer(String.serializer()), dtcCodes),
        timestamp = timestamp,
    )

    private fun ReadingEntity.toDomain() = OdbReading(
        id = id, sessionId = sessionId, rpm = rpm, speed = speed, coolantTemp = coolantTemp,
        intakeTemp = intakeTemp, throttlePos = throttlePos, mafRate = mafRate,
        o2Voltage = o2Voltage, fuelTrim = fuelTrim, engineLoad = engineLoad,
        fuelPressure = fuelPressure, voltage = voltage,
        dtcCodes = try { json.decodeFromString(ListSerializer(String.serializer()), dtcCodesJson) } catch (_: Exception) { emptyList() },
        timestamp = timestamp,
    )
}
