package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.db.dao.ReadingDao
import com.fullthrottlediag.app.core.db.dao.SessionDao
import com.fullthrottlediag.app.core.db.entity.ReadingEntity
import com.fullthrottlediag.app.core.db.entity.SessionEntity
import com.fullthrottlediag.app.core.model.AddReadingRequest
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.OdbReading
import com.fullthrottlediag.app.core.util.FtdResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DiagnosticRepository @Inject constructor(
    private val api: FtdApiService,
    private val sessionDao: SessionDao,
    private val readingDao: ReadingDao,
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
                FtdResult.Success(sessions)
            } else {
                FtdResult.Error("Failed to load sessions: ${response.code()}")
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun createSession(request: CreateSessionRequest): FtdResult<DiagnosticSession> {
        return try {
            val response = api.createSession(request)
            if (response.isSuccessful) {
                val session = response.body()!!
                sessionDao.upsert(session.toEntity())
                FtdResult.Success(session)
            } else {
                FtdResult.Error("Failed to create session: ${response.code()}")
            }
        } catch (e: Exception) {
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
            response.body()?.close()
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

    suspend fun analyzeSession(id: Int): FtdResult<String> {
        return try {
            val response = api.analyzeSession(id)
            if (response.isSuccessful) {
                FtdResult.Success(response.body()!!.analysis)
            } else {
                FtdResult.Error("Analysis failed: ${response.code()}")
            }
        } catch (e: Exception) {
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

    suspend fun demoSeed(): FtdResult<Unit> {
        return try {
            val response = api.demoSeed()
            if (response.isSuccessful) FtdResult.Success(Unit)
            else FtdResult.Error("Demo seed failed: ${response.code()}")
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun updateNotes(id: Int, notes: String): FtdResult<Unit> {
        return try {
            val response = api.addSessionNote(
                id,
                com.fullthrottlediag.app.core.api.AddSessionNoteRequest(content = notes.trim()),
            )
            if (response.isSuccessful) FtdResult.Success(Unit)
            else FtdResult.Error("Failed to save notes: ${response.code()}")
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun maintenanceScan(id: Int): FtdResult<com.fullthrottlediag.app.core.model.MaintenanceScanResult> {
        return try {
            val response = api.maintenanceScan(id)
            if (response.isSuccessful) FtdResult.Success(response.body()!!)
            else FtdResult.Error("Maintenance scan failed: ${response.code()}")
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
