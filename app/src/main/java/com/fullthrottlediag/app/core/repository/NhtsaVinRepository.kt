package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.util.FtdResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class VinDecodeResult(
    val vin: String,
    val make: String?,
    val model: String?,
    val modelYear: String?,
)

/** NHTSA vPIC — free public VIN decode (no API key). */
@Singleton
class NhtsaVinRepository @Inject constructor(
    private val okHttpClient: OkHttpClient,
) {

    suspend fun decodeVin(vin: String): FtdResult<VinDecodeResult> = withContext(Dispatchers.IO) {
        val normalized = vin.trim().uppercase()
        if (normalized.length != 17) {
            return@withContext FtdResult.Error("VIN must be 17 characters")
        }
        try {
            val url = "https://vpic.nhtsa.dot.gov/api/vehicles/decodevinvalues/$normalized?format=json"
            val req = Request.Builder().url(url).get().build()
            okHttpClient.newCall(req).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Timber.tag("VinDecode").w("NHTSA HTTP ${response.code}")
                    return@withContext FtdResult.Error("Could not decode VIN (${response.code})")
                }
                val root = JSONObject(body)
                val results = root.optJSONArray("Results") ?: return@withContext FtdResult.Error("No decode result")
                if (results.length() == 0) return@withContext FtdResult.Error("Empty decode result")
                val row = results.getJSONObject(0)
                val make = row.optString("Make").trim().takeIf { it.isNotBlank() && !it.equals("null", true) }
                val model = row.optString("Model").trim().takeIf { it.isNotBlank() && !it.equals("null", true) }
                val year = row.optString("ModelYear").trim().takeIf { it.isNotBlank() && !it.equals("null", true) }
                FtdResult.Success(
                    VinDecodeResult(
                        vin = normalized,
                        make = make,
                        model = model,
                        modelYear = year,
                    ),
                )
            }
        } catch (e: Exception) {
            Timber.tag("VinDecode").e(e, "decode failed")
            FtdResult.Error(e.message ?: "VIN decode failed")
        }
    }
}
