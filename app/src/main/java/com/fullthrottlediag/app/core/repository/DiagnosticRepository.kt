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
import com.fullthrottlediag.app.core.model.OdbReading
import com.fullthrottlediag.app.core.model.StreamAnalysisRequest
import com.fullthrottlediag.app.core.model.StreamToken
import com.fullthrottlediag.app.core.util.FtdResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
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

    suspend fun syncSessions(): FtdResult<List<DiagnosticSession>> {
        return try {
            val response = api.getSessions()
            if (response.isSuccessful) {
                val sessions = response.body()!!
                sessionDao.upsertAll(sessions.map { it.toEntity() })
                Timber.tag("Diag").i("synced ${sessions.size} sessions")
                FtdResult.Success(sessions)
            } else {
                Timber.tag("Diag").w("syncSessions failed status=${response.code()}")
                FtdResult.Error("Failed to load sessions: ${response.code()}")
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
                Timber.tag("Diag").w("createSession failed status=${response.code()}")
                FtdResult.Error("Failed to create session: ${response.code()}")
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
                FtdResult.Error("Failed to load session: ${response.code()}")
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
                FtdResult.Error("Failed to delete session: ${response.code()}")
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
                FtdResult.Error("Failed to add reading: ${response.code()}")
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
        val url = "${BuildConfig.API_BASE_URL.trimEnd('/')}/diagnostics/sessions/$sessionId/analyze/stream"
        val bodyJson = json.encodeToString(StreamAnalysisRequest.serializer(), request)
        val httpReq = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .header("Accept", "text/event-stream")
            .build()
        withContext(Dispatchers.IO) {
            okHttpClient.newCall(httpReq).execute().use { response ->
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
                    val token = runCatching { json.decodeFromString<StreamToken>(data).token }.getOrNull()
                        ?: continue
                    send(token)
                }
            }
        }
    }

    suspend fun analyzeSession(id: Int): FtdResult<String> {
        Timber.tag("Diag").i("analyzeSession id=$id")
        return try {
            val response = api.analyzeSession(id)
            if (response.isSuccessful) {
                Timber.tag("Diag").i("analyzeSession complete id=$id")
                FtdResult.Success(response.body()!!.analysis)
            } else {
                Timber.tag("Diag").w("analyzeSession failed id=$id status=${response.code()}")
                FtdResult.Error("Analysis failed: ${response.code()}")
            }
        } catch (e: Exception) {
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
                FtdResult.Error("Failed to complete session: ${response.code()}")
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    // ── Mappers ───────────────────────────────────────────────────────────────

    private fun DiagnosticSession.toEntity() = SessionEntity(
        id = id, title = title, vehicleMake = vehicleMake, vehicleModel = vehicleModel,
        vehicleYear = vehicleYear, vehicleVin = vehicleVin, customerConcern = customerConcern,
        status = status, aiSummary = aiSummary, createdAt = createdAt, completedAt = completedAt,
    )

    private fun SessionEntity.toDomain() = DiagnosticSession(
        id = id, title = title, vehicleMake = vehicleMake, vehicleModel = vehicleModel,
        vehicleYear = vehicleYear, vehicleVin = vehicleVin, customerConcern = customerConcern,
        status = status, aiSummary = aiSummary, createdAt = createdAt, completedAt = completedAt,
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
