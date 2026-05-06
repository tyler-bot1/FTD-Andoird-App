package com.fullthrottlediag.app.core.api

import com.fullthrottlediag.app.core.model.AddReadingRequest
import com.fullthrottlediag.app.core.model.AddSessionNoteRequest
import com.fullthrottlediag.app.core.model.AuthorizationDetail
import com.fullthrottlediag.app.core.model.AuthorizationSummary
import com.fullthrottlediag.app.core.model.CreateAuthorizationRequest
import com.fullthrottlediag.app.core.model.CreateAuthorizationResponse
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.ProcedureCrowdsourceRequest
import com.fullthrottlediag.app.core.model.ProcedureDetail
import com.fullthrottlediag.app.core.model.ProcedureRunPatchRequest
import com.fullthrottlediag.app.core.model.ProcedureRunStartRequest
import com.fullthrottlediag.app.core.model.ProcedureRunStartResponse
import com.fullthrottlediag.app.core.model.ProceduresFeatureFlag
import com.fullthrottlediag.app.core.model.ProceduresList
import com.fullthrottlediag.app.core.model.LlmTokenUsage
import com.fullthrottlediag.app.core.model.DtcLookupResult
import com.fullthrottlediag.app.core.model.OdbReading
import com.fullthrottlediag.app.core.model.SessionNote
import com.fullthrottlediag.app.core.model.SendAuthorizationResponse
import com.fullthrottlediag.app.core.model.SessionOutcomeRequest
import com.fullthrottlediag.app.core.model.UpdateAuthorizationRequest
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

// ── Crash report DTO ──────────────────────────────────────────────────────────
//
// Posted to the public /telemetry/crash endpoint. The backend persists it to
// the `crash_reports` table and surfaces it in the admin Crashes panel. Field
// names match the camelCase keys the backend accepts (it also accepts
// snake_case for compatibility, but we standardize on camelCase here).

@Serializable
data class CrashBreadcrumb(
    val ts: Long,
    val severity: String,
    val tag: String,
    val screen: String,
    val body: String,
)

@Serializable
data class CrashReportMetadata(
    val attemptCount: Int = 0,
    val queuedForMs: Long = 0,
)

@Serializable
data class CrashReportRequest(
    val crashedAt: String,
    val threadName: String? = null,
    val exceptionClass: String? = null,
    val exceptionMessage: String? = null,
    val stackTrace: String,
    val breadcrumbs: List<CrashBreadcrumb> = emptyList(),
    val appVersion: String? = null,
    val buildNumber: String? = null,
    val applicationId: String? = null,
    val deviceLabel: String? = null,
    val deviceManufacturer: String? = null,
    val deviceModel: String? = null,
    val deviceId: String? = null,
    val osVersion: String? = null,
    val userId: Int? = null,
    val shopId: Int? = null,
    val username: String? = null,
    val currentScreen: String? = null,
    val sessionId: Int? = null,
    val metadata: CrashReportMetadata = CrashReportMetadata(),
)

@Serializable
data class CrashReportResponse(val ok: Boolean, val id: Long? = null)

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

    @GET("diagnostics/sessions/{id}/notes")
    suspend fun listSessionNotes(@Path("id") sessionId: Int): Response<List<SessionNote>>

    @POST("diagnostics/sessions/{id}/notes")
    suspend fun addSessionNote(
        @Path("id") sessionId: Int,
        @Body body: AddSessionNoteRequest,
    ): Response<SessionNote>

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

    // Report
    @GET("diagnostics/sessions/{id}/report")
    suspend fun getReport(@Path("id") id: Int): Response<okhttp3.ResponseBody>

    // Authorizations (Leroy Authorize)
    @POST("diagnostics/sessions/{id}/authorizations")
    suspend fun createAuthorization(
        @Path("id") sessionId: Int,
        @Body body: CreateAuthorizationRequest,
    ): Response<CreateAuthorizationResponse>

    @GET("diagnostics/sessions/{id}/authorizations")
    suspend fun getAuthorizations(
        @Path("id") sessionId: Int,
    ): Response<List<AuthorizationSummary>>

    @GET("diagnostics/authorizations/{id}")
    suspend fun getAuthorization(
        @Path("id") id: Int,
    ): Response<AuthorizationDetail>

    @PATCH("diagnostics/authorizations/{id}")
    suspend fun updateAuthorization(
        @Path("id") id: Int,
        @Body body: UpdateAuthorizationRequest,
    ): Response<GenericOkResponse>

    @POST("diagnostics/authorizations/{id}/send")
    suspend fun sendAuthorization(
        @Path("id") id: Int,
    ): Response<SendAuthorizationResponse>

    // Health
    @GET("health")
    suspend fun health(): Response<GenericOkResponse>

    // Crash reports — public endpoint (no auth) so the post-restart drain can
    // run while the user is still on the login screen.
    @POST("telemetry/crash")
    suspend fun reportCrash(@Body body: CrashReportRequest): Response<CrashReportResponse>

    // ── OBDLink MX+ Service Procedures ────────────────────────────────────────
    // Mirrors `Full-Throttle-Diag-App1/artifacts/api-server/src/routes/procedures.ts`.

    @GET("procedures")
    suspend fun listProcedures(
        @Query("vin") vin: String? = null,
        @Query("system") system: String? = null,
        @Query("make") make: String? = null,
        @Query("model") model: String? = null,
        @Query("year") year: Int? = null,
    ): Response<ProceduresList>

    @GET("procedures/{idOrSlug}")
    suspend fun getProcedure(@Path("idOrSlug") idOrSlug: String): Response<ProcedureDetail>

    @POST("procedures/runs")
    suspend fun startProcedureRun(@Body body: ProcedureRunStartRequest): Response<ProcedureRunStartResponse>

    @PATCH("procedures/runs/{id}")
    suspend fun patchProcedureRun(
        @Path("id") runId: Int,
        @Body body: ProcedureRunPatchRequest,
    ): Response<GenericOkResponse>

    @POST("procedures/crowdsource")
    suspend fun submitProcedureCrowdsource(@Body body: ProcedureCrowdsourceRequest): Response<GenericOkResponse>

    /**
     * Public master kill-switch for the whole Service Procedures feature.
     * Returns `{ "enabled": boolean }` — the Android app should hide the menu
     * entry and stop offering Leroy's `lookup_procedure` tool when false.
     */
    @GET("procedures/feature-flag")
    suspend fun getProceduresFeatureFlag(): Response<ProceduresFeatureFlag>
}
