package com.fullthrottlediag.app.core.api

import com.fullthrottlediag.app.core.model.AddReadingRequest
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.LlmTokenUsage
import com.fullthrottlediag.app.core.model.DtcLookupResult
import com.fullthrottlediag.app.core.model.OdbReading
import com.fullthrottlediag.app.core.model.SessionOutcomeRequest
import com.fullthrottlediag.app.core.model.User
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

// ── Auth DTOs ─────────────────────────────────────────────────────────────────

@Serializable
data class LoginRequest(val username: String, val password: String)

@Serializable
data class LoginResponse(
    val ok: Boolean,
    val token: String,
    val user: User,
)

@Serializable
data class RefreshResponse(
    val ok: Boolean,
    val token: String,
)

@Serializable
data class GoogleAuthRequest(val credential: String)

@Serializable
data class AnalyzeResponse(
    val analysis: String,
    val sessionId: Int? = null,
    val usage: LlmTokenUsage? = null,
)

@Serializable
data class GenericOkResponse(val ok: Boolean, val message: String? = null)

@Serializable
data class VinDecodeResponse(
    val vin: String,
    val make: String? = null,
    val model: String? = null,
    val modelYear: String? = null,
)

// ── API Service ───────────────────────────────────────────────────────────────

interface FtdApiService {

    // Auth
    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): Response<LoginResponse>

    @POST("auth/refresh")
    suspend fun refresh(): Response<RefreshResponse>

    @GET("auth/me")
    suspend fun me(): Response<User>

    @POST("auth/google")
    suspend fun googleAuth(@Body body: GoogleAuthRequest): Response<LoginResponse>

    // Sessions
    @GET("diagnostics/sessions")
    suspend fun getSessions(): Response<List<DiagnosticSession>>

    @POST("diagnostics/sessions")
    suspend fun createSession(@Body body: CreateSessionRequest): Response<DiagnosticSession>

    @GET("diagnostics/sessions/{id}")
    suspend fun getSession(@Path("id") id: Int): Response<DiagnosticSession>

    @DELETE("diagnostics/sessions/{id}")
    suspend fun deleteSession(@Path("id") id: Int): Response<GenericOkResponse>

    @POST("diagnostics/sessions/{id}/readings")
    suspend fun addReading(
        @Path("id") sessionId: Int,
        @Body body: AddReadingRequest,
    ): Response<OdbReading>

    @POST("diagnostics/sessions/{id}/analyze")
    suspend fun analyzeSession(@Path("id") id: Int): Response<AnalyzeResponse>

    @POST("diagnostics/sessions/{id}/complete")
    suspend fun completeSession(@Path("id") id: Int): Response<DiagnosticSession>

    @PATCH("diagnostics/sessions/{id}/outcome")
    suspend fun submitSessionOutcome(
        @Path("id") id: Int,
        @Body body: SessionOutcomeRequest,
    ): Response<DiagnosticSession>

    // DTC lookup
    @GET("diagnostics/dtc/{code}")
    suspend fun lookupDtc(@Path("code") code: String): Response<DtcLookupResult>

        // VIN decode (proxied through backend — caches permanently in DB)
    @GET("diagnostics/vehicles/vin/{vin}")
    suspend fun decodeVin(@Path("vin") vin: String): Response<VinDecodeResponse>

    // Health
    @GET("health")
    suspend fun health(): Response<GenericOkResponse>
}
