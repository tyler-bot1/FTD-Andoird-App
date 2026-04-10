package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.model.DtcLookupResult
import com.fullthrottlediag.app.core.util.FtdResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DtcRepository @Inject constructor(
    private val api: FtdApiService,
) {
    // Simple in-memory cache — avoid hammering the API for repeated lookups in a session
    private val cache = mutableMapOf<String, DtcLookupResult>()

    suspend fun lookup(code: String): FtdResult<DtcLookupResult> {
        val normalized = code.trim().uppercase()
        cache[normalized]?.let { return FtdResult.Success(it) }

        return try {
            val response = api.lookupDtc(normalized)
            if (response.isSuccessful) {
                val result = response.body()!!
                cache[normalized] = result
                FtdResult.Success(result)
            } else {
                FtdResult.Error("DTC lookup failed: ${response.code()}")
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }
}
