package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.model.DtcLookupResult
import com.fullthrottlediag.app.core.telemetry.AiUsageTelemetry
import com.fullthrottlediag.app.core.util.FtdResult
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DtcRepository @Inject constructor(
    private val api: FtdApiService,
) {
    private val json = Json { ignoreUnknownKeys = true }

    // Simple in-memory cache — avoid hammering the API for repeated lookups in a session
    private val cache = mutableMapOf<String, DtcLookupResult>()

    suspend fun lookup(code: String): FtdResult<DtcLookupResult> {
        val normalized = code.trim().uppercase()
        cache[normalized]?.let { cached ->
            val approxChars = runCatching {
                json.encodeToString(DtcLookupResult.serializer(), cached).length
            }.getOrElse { 0 }
            AiUsageTelemetry.logDtcLookupCacheHit(
                normalized, approxChars, !cached.aiAnalysis.isNullOrBlank(),
            )
            return FtdResult.Success(cached)
        }

        val startMs = System.currentTimeMillis()
        return try {
            val response = api.lookupDtc(normalized)
            val durationMs = System.currentTimeMillis() - startMs
            val status = response.code()
            if (response.isSuccessful) {
                val result = response.body()!!
                cache[normalized] = result
                val approxChars = runCatching {
                    json.encodeToString(DtcLookupResult.serializer(), result).length
                }.getOrElse { 0 }
                AiUsageTelemetry.logDtcLookup(
                    normalized, status, durationMs, approxChars, result.usage,
                    !result.aiAnalysis.isNullOrBlank(), null,
                )
                FtdResult.Success(result)
            } else {
                val err = response.errorBody()?.string()?.take(300)
                AiUsageTelemetry.logDtcLookup(normalized, status, durationMs, 0, null, false, err)
                FtdResult.Error("DTC lookup failed: $status", code = status)
            }
        } catch (e: Exception) {
            val durationMs = System.currentTimeMillis() - startMs
            AiUsageTelemetry.logDtcLookup(normalized, 0, durationMs, 0, null, false, e.message)
            FtdResult.Error(e.message ?: "Network error")
        }
    }
}
