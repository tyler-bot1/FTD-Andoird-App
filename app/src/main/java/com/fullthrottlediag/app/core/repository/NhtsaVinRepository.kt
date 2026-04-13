package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.util.FtdResult
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class VinDecodeResult(
    val vin: String,
    val make: String?,
    val model: String?,
    val modelYear: String?,
)

/**
 * Decodes VINs via the FTD backend (/api/diagnostics/vehicles/vin/:vin).
 * The backend proxies NHTSA vPIC and caches results permanently in DB.
 * All traffic routes through our own API — no direct third-party calls from the app.
 */
@Singleton
class NhtsaVinRepository @Inject constructor(
    private val api: FtdApiService,
) {
    suspend fun decodeVin(vin: String): FtdResult<VinDecodeResult> {
        val normalized = vin.trim().uppercase()
        if (normalized.length != 17) {
            return FtdResult.Error("VIN must be 17 characters")
        }
        return try {
            val response = api.decodeVin(normalized)
            if (response.isSuccessful) {
                val body = response.body()!!
                Timber.tag("VinScan").i(
                    "VIN decode vin=***${normalized.takeLast(4)} make=${body.make} model=${body.model} year=${body.modelYear}"
                )
                FtdResult.Success(
                    VinDecodeResult(
                        vin = body.vin,
                        make = body.make,
                        model = body.model,
                        modelYear = body.modelYear,
                    )
                )
            } else {
                val code = response.code()
                val errBody = response.errorBody()?.string()?.take(200)
                Timber.tag("VinScan").w("VIN decode backend error status=$code vin=***${normalized.takeLast(4)} body=$errBody")
                FtdResult.Error("Could not decode VIN ($code)")
            }
        } catch (e: Exception) {
            Timber.tag("VinScan").e(e, "VIN decode network error")
            FtdResult.Error(e.message ?: "VIN decode failed")
        }
    }
}
