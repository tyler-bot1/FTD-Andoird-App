package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.bt.MockObdConfig
import com.fullthrottlediag.app.core.db.dao.ReadingDao
import com.fullthrottlediag.app.core.db.dao.SessionDao
import com.fullthrottlediag.app.core.db.entity.ReadingEntity
import com.fullthrottlediag.app.core.db.entity.SessionEntity
import com.fullthrottlediag.app.core.model.AddReadingRequest
import com.fullthrottlediag.app.core.model.AddSessionNoteRequest
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.LlmTokenUsage
import com.fullthrottlediag.app.core.model.OdbReading
import com.fullthrottlediag.app.core.model.SessionNote
import com.fullthrottlediag.app.core.model.SessionOutcomeRequest
import com.fullthrottlediag.app.core.model.StreamAnalysisRequest
import com.fullthrottlediag.app.core.model.StreamToken
import com.fullthrottlediag.app.core.net.OkHttpSse
import com.fullthrottlediag.app.core.telemetry.AiUsageTelemetry
import com.fullthrottlediag.app.core.util.FtdResult
import com.fullthrottlediag.app.core.util.safeApiCall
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
import javax.inject.Named
import javax.inject.Singleton

@Singleton
class DiagnosticRepository @Inject constructor(
    private val api: FtdApiService,
    private val sessionDao: SessionDao,
    private val readingDao: ReadingDao,
    @Named("sse") private val sseHttpClient: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mockSessionNotes = mutableMapOf<Int, MutableList<SessionNote>>()

    // ── Sessions ─────────────────────────────────────────────────────────────

    fun observeSessions(): Flow<List<DiagnosticSession>> =
        sessionDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    suspend fun observeSessionsSnapshot(): List<DiagnosticSession> =
        sessionDao.getAllNow().map { it.toDomain() }

    fun getCachedSession(id: Int): DiagnosticSession? {
        val cached = sessionDao.getByIdSync(id) ?: return null
        val readings = readingDao.getForSessionSync(id).map { it.toDomain() }
        return cached.toDomain().copy(readings = readings)
    }

    fun getPastRepairsByVin(vin: String, excludeSessionId: Int): List<DiagnosticSession> {
        if (vin.isBlank()) return emptyList()
        return sessionDao.getByVinSync(vin)
            .filter { it.id != excludeSessionId }
            .map { it.toDomain() }
            .filter { it.repairActions.isNotEmpty() }
    }

    /**
     * Aggregate DTC codes observed in past sessions for this VIN, newest-first,
     * de-duplicated by code (keeping the most recent occurrence per code).
     *
     * "Past" here means any session for this VIN — active or complete. We read
     * every reading's `dtcCodesJson` and pick the latest timestamp per code.
     *
     * This is the source of truth for the DTC screen's "Previously Seen" list:
     * the caller is expected to exclude anything currently in the live ECU scan
     * so we only surface codes that have cleared themselves.
     */
    fun getPastDtcCodesByVin(vin: String): List<com.fullthrottlediag.app.feature.dtc.HistoricalDtc> {
        if (vin.isBlank()) return emptyList()
        val sessions = sessionDao.getByVinSync(vin)
        if (sessions.isEmpty()) return emptyList()

        val stringListSerializer = ListSerializer(String.serializer())
        val latestByCode = mutableMapOf<String, com.fullthrottlediag.app.feature.dtc.HistoricalDtc>()

        sessions.forEach { session ->
            val readings = readingDao.getForSessionSync(session.id)
            readings.forEach { reading ->
                val codes = try {
                    json.decodeFromString(stringListSerializer, reading.dtcCodesJson)
                } catch (_: Exception) {
                    emptyList()
                }
                codes.forEach { raw ->
                    val code = raw.trim().uppercase()
                    if (code.isBlank()) return@forEach
                    val existing = latestByCode[code]
                    val thisTs = reading.timestamp
                    if (existing == null || isLater(thisTs, existing.lastSeenAt)) {
                        latestByCode[code] = com.fullthrottlediag.app.feature.dtc.HistoricalDtc(
                            code = code,
                            lastSeenAt = thisTs,
                            lastSeenSessionId = session.id,
                        )
                    }
                }
            }
        }

        return latestByCode.values.sortedByDescending { it.lastSeenAt ?: "" }
    }

    private fun isLater(a: String?, b: String?): Boolean {
        if (a == null) return false
        if (b == null) return true
        return a > b
    }

    suspend fun updateLeroyRunId(sessionId: Int, leroyRunId: String) {
        sessionDao.updateLeroyRunId(sessionId, leroyRunId)
    }

    suspend fun syncSessions(): FtdResult<List<DiagnosticSession>> {
        if (MockObdConfig.enabled) {
            val local = sessionDao.getAllNow().map { it.toDomain() }
            return FtdResult.Success(local)
        }
        return try {
            val response = api.getSessions()
            if (response.isSuccessful) {
                val sessions = response.body()!!
                val serverIds = sessions.map { it.id }
                if (serverIds.isEmpty()) {
                    readingDao.deleteAll()
                    sessionDao.deleteAll()
                } else {
                    readingDao.deleteNotInSessions(serverIds)
                    sessionDao.deleteNotIn(serverIds)
                }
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
        if (MockObdConfig.enabled) {
            val mockId = (System.currentTimeMillis() % 100_000).toInt().coerceAtLeast(1)
            val now = java.time.Instant.now().toString()
            val mockEntity = SessionEntity(
                id = mockId, title = request.title,
                vehicleMake = request.vehicleMake, vehicleModel = request.vehicleModel,
                vehicleYear = request.vehicleYear, vehicleVin = request.vehicleVin,
                customerConcern = request.customerConcern, status = "active",
                aiSummary = null, createdAt = now, completedAt = null,
            )
            sessionDao.upsert(mockEntity)
            Timber.tag("Diag").i("Mock session created id=$mockId")
            return FtdResult.Success(mockEntity.toDomain())
        }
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
        if (MockObdConfig.enabled) {
            val cached = sessionDao.getById(id)
            // If the cached session has aiSummary already, serve it immediately from
            // the local DB (no network needed). If aiSummary is missing, fall through
            // to the network fetch so the Leroy screen can reconstruct the analysis.
            if (cached != null && !cached.aiSummary.isNullOrBlank()) {
                val readings = readingDao.getForSession(id).map { it.toDomain() }
                return FtdResult.Success(cached.toDomain().copy(readings = readings))
            }
            // cached is null or has no aiSummary — fall through to network
        }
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
        if (MockObdConfig.enabled) {
            sessionDao.delete(id)
            return FtdResult.Success(Unit)
        }
        val result = safeApiCall(
            errorPrefix = "Failed to delete session",
            transform = { },
        ) { api.deleteSession(id) }
        if (result is FtdResult.Success) sessionDao.delete(id)
        return result
    }

    suspend fun addReading(sessionId: Int, request: AddReadingRequest): FtdResult<OdbReading> {
        Timber.tag("API").d("POST /readings sessionId=$sessionId rpm=${request.rpm} speed=${request.speed}")

        // Guard: if the parent session isn't in Room the FK constraint will crash the app.
        val sessionExists = sessionDao.getById(sessionId) != null
        if (!sessionExists) {
            Timber.tag("API").w("POST /readings SKIP — session $sessionId not in local DB yet")
            return FtdResult.Error("Session $sessionId not found locally")
        }

        if (MockObdConfig.enabled) {
            val mockId = newMockReadingId(sessionId)
            val entity = request.toReadingEntity(mockId, sessionId)
            return try {
                readingDao.upsert(entity)
                Timber.tag("API").d("POST /readings MOCK id=$mockId sessionId=$sessionId")
                FtdResult.Success(entity.toDomain())
            } catch (e: Exception) {
                Timber.tag("API").e(e, "POST /readings MOCK FAIL sessionId=$sessionId")
                FtdResult.Error(e.message ?: "Mock reading insert failed")
            }
        }
        return try {
            val response = api.addReading(sessionId, request)
            if (response.isSuccessful) {
                val reading = response.body()!!
                readingDao.upsert(reading.toEntity())
                Timber.tag("API").d("POST /readings OK id=${reading.id}")
                FtdResult.Success(reading)
            } else {
                val code = response.code()
                val errBody = response.errorBody()?.string()?.take(200)
                Timber.tag("API").w("POST /readings FAIL status=$code body=$errBody")
                val kind = when (code) {
                    401, 403 -> FtdResult.Error.Kind.AUTH
                    in 400..499 -> FtdResult.Error.Kind.CLIENT
                    in 500..599 -> FtdResult.Error.Kind.SERVER
                    else -> FtdResult.Error.Kind.UNKNOWN
                }
                FtdResult.Error("POST /readings FAIL status=$code body=$errBody", code = code, kind = kind)
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "POST /readings EXCEPTION sessionId=$sessionId")
            val kind = when (e) {
                is java.net.UnknownHostException, is java.io.IOException -> FtdResult.Error.Kind.NETWORK
                else -> FtdResult.Error.Kind.UNKNOWN
            }
            FtdResult.Error(e.message ?: "Network error", kind = kind)
        }
    }

    suspend fun listSessionNotes(sessionId: Int): FtdResult<List<SessionNote>> {
        if (MockObdConfig.enabled) {
            return FtdResult.Success(mockSessionNotes[sessionId]?.toList().orEmpty())
        }
        return safeApiCall(errorPrefix = "Failed to load session notes") {
            api.listSessionNotes(sessionId)
        }
    }

    suspend fun addSessionNote(
        sessionId: Int,
        request: AddSessionNoteRequest,
    ): FtdResult<SessionNote> {
        if (request.content.isBlank()) {
            return FtdResult.Error("Note content is required", kind = FtdResult.Error.Kind.CLIENT)
        }
        if (MockObdConfig.enabled) {
            val note = SessionNote(
                id = (System.currentTimeMillis() % 100_000).toInt().coerceAtLeast(1),
                sessionId = sessionId,
                authorName = request.authorName?.takeIf { it.isNotBlank() } ?: "Technician",
                authorColor = request.authorColor?.takeIf { it.isNotBlank() } ?: "#f97316",
                content = request.content.trim(),
                noteType = request.noteType,
                createdAt = java.time.Instant.now().toString(),
            )
            val notes = mockSessionNotes.getOrPut(sessionId) { mutableListOf() }
            notes.add(0, note)
            return FtdResult.Success(note)
        }
        return safeApiCall(errorPrefix = "Failed to add session note") {
            api.addSessionNote(sessionId, request.copy(content = request.content.trim()))
        }
    }

    /**
     * SSE stream from [POST /diagnostics/sessions/{id}/analyze/stream].
     * Each emission is a text token; server ends with `data: [DONE]`.
     */
    fun streamAnalysis(sessionId: Int, request: StreamAnalysisRequest): Flow<String> {
        // In mock mode the session only exists locally — route to the sessionless
        // snapshot endpoint so we still hit the real AI agent with live mock data.
        val url = if (MockObdConfig.enabled) {
            "${BuildConfig.API_BASE_URL.trimEnd('/')}/diagnostics/analyze/snapshot"
        } else {
            "${BuildConfig.API_BASE_URL.trimEnd('/')}/diagnostics/sessions/$sessionId/analyze"
        }
        return channelFlow {
        val sessionRow = sessionDao.getById(sessionId)
        val bodyJson = json.encodeToString(StreamAnalysisRequest.serializer(), request)
        val requestBodyChars = bodyJson.length
        Timber.tag("API").d("POST /analyze SSE sessionId=$sessionId bodyLen=$requestBodyChars")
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
            OkHttpSse.readEventStream(
                sseHttpClient,
                httpReq,
                onStatus = { code ->
                    httpStatus = code
                    Timber.tag("API").d("POST /analyze SSE response status=$code")
                },
            ) { data ->
                if (data == "[DONE]") {
                    false
                } else {
                    val payload = parseStreamSsePayload(data)
                    payload.token?.let { t ->
                        outputChars += t.length
                        send(t)
                    }
                    payload.structured?.let { s -> send("$STRUCTURED_MARKER$s") }
                    if (payload.usage != null) lastUsage = payload.usage
                    true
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
            val structuredEl = obj["structured"]
            val structured = when {
                structuredEl == null || structuredEl is JsonNull -> null
                else -> structuredEl.toString()
            }
            StreamSsePayload(token, usage, structured)
        } catch (_: Exception) {
            val legacy = runCatching { json.decodeFromString(StreamToken.serializer(), data).token }.getOrNull()
            StreamSsePayload(legacy, null, null)
        }
    }

    private data class StreamSsePayload(val token: String?, val usage: LlmTokenUsage?, val structured: String? = null)

    companion object {
        /** Sentinel prefix used to relay structured JSON through the token flow. */
        internal const val STRUCTURED_MARKER = "\u0000STRUCTURED:"
    }

    // Leroy (unified agent) lives in [LeroyStreamRepository].

    suspend fun analyzeSession(id: Int): FtdResult<String> {
        Timber.tag("Diag").i("analyzeSession id=$id")
        if (MockObdConfig.enabled) {
            sessionDao.getById(id) ?: return FtdResult.Error("Session not found")
            val readingCount = readingDao.getForSession(id).size
            if (readingCount == 0) {
                return FtdResult.Error("No readings recorded — tap Record first, then try AI Analyze.")
            }
            return FtdResult.Success("")
        }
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
        if (MockObdConfig.enabled) {
            val cached = sessionDao.getById(id) ?: return FtdResult.Error("Mock: session $id not found")
            val completed = cached.copy(status = "complete")
            sessionDao.upsert(completed)
            val readings = readingDao.getForSession(id).map { it.toDomain() }
            return FtdResult.Success(completed.toDomain().copy(readings = readings))
        }
        return try {
            val response = api.completeSession(id)
            if (response.isSuccessful) {
                val session = response.body()!!
                sessionDao.upsert(session.toEntity())
                if (session.readings.isNotEmpty()) {
                    readingDao.deleteForSession(id)
                    readingDao.upsertAll(session.readings.map { it.toEntity() })
                }
                FtdResult.Success(session)
            } else {
                val code = response.code()
                val errBody = response.errorBody()?.string()?.take(200)
                Timber.tag("API").w("POST /complete FAIL status=$code body=$errBody sessionId=$id")
                val kind = when (code) {
                    401, 403 -> FtdResult.Error.Kind.AUTH
                    in 400..499 -> FtdResult.Error.Kind.CLIENT
                    in 500..599 -> FtdResult.Error.Kind.SERVER
                    else -> FtdResult.Error.Kind.UNKNOWN
                }
                FtdResult.Error("Failed to complete session: $code", code = code, kind = kind)
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "POST /complete EXCEPTION sessionId=$id")
            val kind = when (e) {
                is java.net.UnknownHostException, is java.io.IOException -> FtdResult.Error.Kind.NETWORK
                else -> FtdResult.Error.Kind.UNKNOWN
            }
            FtdResult.Error(e.message ?: "Network error", kind = kind)
        }
    }

    suspend fun markAutoClosed(id: Int) {
        val cached = sessionDao.getById(id) ?: return
        sessionDao.upsert(cached.copy(autoClosedAt = System.currentTimeMillis()))
    }

    suspend fun submitOutcome(id: Int, request: SessionOutcomeRequest): FtdResult<DiagnosticSession> {
        Timber.tag("API").d("PATCH /outcome id=$id actions=${request.repairActions.size} resolved=${request.resolved}")
        if (MockObdConfig.enabled) {
            val cached = sessionDao.getById(id) ?: return FtdResult.Error("Mock: session $id not found")
            sessionDao.upsert(cached.copy(status = "complete"))
            val readings = readingDao.getForSession(id).map { it.toDomain() }
            Timber.tag("API").d("PATCH /outcome MOCK id=$id")
            return FtdResult.Success(cached.toDomain().copy(readings = readings))
        }
        return try {
            val response = api.submitSessionOutcome(id, request)
            if (response.isSuccessful) {
                val session = response.body()!!
                sessionDao.upsert(session.toEntity())
                Timber.tag("API").d("PATCH /outcome OK id=$id")
                FtdResult.Success(session)
            } else {
                val code = response.code()
                val errBody = response.errorBody()?.string()?.take(200)
                Timber.tag("API").w("PATCH /outcome FAIL id=$id status=$code body=$errBody")
                FtdResult.Error("Failed to save outcome: $code", code = code)
            }
        } catch (e: Exception) {
            Timber.tag("API").e(e, "PATCH /outcome EXCEPTION id=$id")
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    // ── Mappers ───────────────────────────────────────────────────────────────

    private fun newMockReadingId(sessionId: Int): Int {
        val mixed = (System.nanoTime() xor (sessionId.toLong() shl 20)).toInt() and 0x7FFFFFFF
        return mixed.takeIf { it != 0 } ?: 1
    }

    private fun AddReadingRequest.resolveFuelTrim(): Double? {
        if (fuelTrim != null) return fuelTrim
        val parts = listOfNotNull(ltftBank1, stftBank2, ltftBank2)
        if (parts.isEmpty()) return null
        return parts.average()
    }

    private fun AddReadingRequest.toReadingEntity(id: Int, sessionId: Int) = ReadingEntity(
        id = id,
        sessionId = sessionId,
        rpm = rpm,
        speed = speed,
        coolantTemp = coolantTemp,
        intakeTemp = intakeTemp,
        throttlePos = throttlePos,
        mafRate = mafRate,
        o2Voltage = o2Voltage,
        fuelTrim = resolveFuelTrim(),
        engineLoad = engineLoad,
        fuelPressure = fuelPressure,
        voltage = voltage,
        dtcCodesJson = json.encodeToString(ListSerializer(String.serializer()), dtcCodes),
        timestamp = java.time.Instant.now().toString(),
    )

    suspend fun fetchReportJson(sessionId: Int): FtdResult<String> {
        return try {
            val response = api.getReport(sessionId)
            if (response.isSuccessful) {
                val body = response.body()?.string() ?: "{}"
                FtdResult.Success(body)
            } else {
                FtdResult.Error("Report fetch failed: ${response.code()}", code = response.code())
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    private fun DiagnosticSession.toEntity() = SessionEntity(
        id = id, title = title, vehicleMake = vehicleMake, vehicleModel = vehicleModel,
        vehicleYear = vehicleYear, vehicleVin = vehicleVin, customerConcern = customerConcern,
        status = status, aiSummary = aiSummary,
        repairActionsJson = if (repairActions.isNotEmpty()) json.encodeToString(ListSerializer(String.serializer()), repairActions) else null,
        repairResolved = repairResolved, repairNotes = repairNotes,
        createdAt = createdAt, completedAt = completedAt,
        autoClosedAt = autoClosedAt,
        leroyRunId = leroyRunId,
    )

    // ── Authorizations (Leroy Authorize) ──────────────────────────────────

    suspend fun createAuthorization(
        sessionId: Int,
        request: com.fullthrottlediag.app.core.model.CreateAuthorizationRequest,
    ): FtdResult<com.fullthrottlediag.app.core.model.CreateAuthorizationResponse> {
        return try {
            val response = api.createAuthorization(sessionId, request)
            if (response.isSuccessful) {
                FtdResult.Success(response.body()!!)
            } else {
                FtdResult.Error("Create authorization failed: ${response.code()}", code = response.code())
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun sendAuthorization(authId: Int): FtdResult<com.fullthrottlediag.app.core.model.SendAuthorizationResponse> {
        return try {
            val response = api.sendAuthorization(authId)
            if (response.isSuccessful) {
                FtdResult.Success(response.body()!!)
            } else {
                FtdResult.Error("Send authorization failed: ${response.code()}", code = response.code())
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun getAuthorizations(sessionId: Int): FtdResult<List<com.fullthrottlediag.app.core.model.AuthorizationSummary>> {
        return try {
            val response = api.getAuthorizations(sessionId)
            if (response.isSuccessful) {
                FtdResult.Success(response.body() ?: emptyList())
            } else {
                FtdResult.Error("Get authorizations failed: ${response.code()}", code = response.code())
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    private fun SessionEntity.toDomain() = DiagnosticSession(
        id = id, title = title, vehicleMake = vehicleMake, vehicleModel = vehicleModel,
        vehicleYear = vehicleYear, vehicleVin = vehicleVin, customerConcern = customerConcern,
        status = status, aiSummary = aiSummary,
        repairActions = repairActionsJson?.let { runCatching { json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrDefault(emptyList()) } ?: emptyList(),
        repairResolved = repairResolved, repairNotes = repairNotes,
        createdAt = createdAt, completedAt = completedAt,
        autoClosedAt = autoClosedAt,
        leroyRunId = leroyRunId,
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
