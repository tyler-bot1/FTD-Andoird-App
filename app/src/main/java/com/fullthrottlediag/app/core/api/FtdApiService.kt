package com.fullthrottlediag.app.core.api

import com.fullthrottlediag.app.core.model.AddReadingRequest
import com.fullthrottlediag.app.core.model.AdminEvent
import com.fullthrottlediag.app.core.model.AdminMetrics
import com.fullthrottlediag.app.core.model.AdminSessionsPage
import com.fullthrottlediag.app.core.model.AdminShop
import com.fullthrottlediag.app.core.model.DeviceTelemetryRow
import com.fullthrottlediag.app.core.model.AdminUser
import com.fullthrottlediag.app.core.model.AuditLog
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.core.model.CreateUserRequest
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.DtcLookupResult
import com.fullthrottlediag.app.core.model.GoogleAllowlistEntry
import com.fullthrottlediag.app.core.device.DeviceTelemetryPayload
import com.fullthrottlediag.app.core.model.AccessLogEntry
import com.fullthrottlediag.app.core.model.MaintenanceScanResult
import com.fullthrottlediag.app.core.model.NhtsaRecallResult
import com.fullthrottlediag.app.core.model.OdbReading
import com.fullthrottlediag.app.core.model.RegisteredDevice
import com.fullthrottlediag.app.core.model.SessionNoteDto
import com.fullthrottlediag.app.core.model.User
import kotlinx.serialization.Serializable
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

// ── Auth DTOs ─────────────────────────────────────────────────────────────────

@Serializable data class LoginRequest(val username: String, val password: String)

@Serializable
data class LoginResponse(val ok: Boolean, val token: String, val user: User)

@Serializable
data class RefreshResponse(val ok: Boolean, val token: String)

@Serializable data class GoogleAuthRequest(val credential: String)

@Serializable
data class AnalyzeResponse(val analysis: String, val sessionId: Int? = null)

@Serializable
data class GenericOkResponse(val ok: Boolean, val message: String? = null)

@Serializable data class AddEmailRequest(val email: String)

/** Matches POST /api/diagnostics/sessions/:id/notes (collaboration router). */
@Serializable
data class AddSessionNoteRequest(
    val content: String,
    val authorName: String? = "Technician",
    val noteType: String? = "observation",
)

@Serializable
data class SessionNoteResponse(val id: Int? = null, val content: String? = null)

/** Matches PUT /api/admin/sessions/:id/notes (body field is `note`, not `notes`). */
@Serializable
data class AdminSessionNoteRequest(val note: String)

@Serializable
data class RegisterDeviceRequest(
    val deviceFingerprint: String,
    val deviceName: String,
    val platform: String? = "android",
    val model: String? = null,
    val appVersion: String? = null,
)

// ── API Service ───────────────────────────────────────────────────────────────

interface FtdApiService {

    // ── Auth ──────────────────────────────────────────────────────────────────
    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): Response<LoginResponse>

    @POST("auth/refresh")
    suspend fun refresh(): Response<RefreshResponse>

    @GET("auth/me")
    suspend fun me(): Response<User>

    @POST("auth/google")
    suspend fun googleAuth(@Body body: GoogleAuthRequest): Response<LoginResponse>

    @POST("auth/register-device")
    suspend fun registerDevice(@Body body: RegisterDeviceRequest): Response<GenericOkResponse>

    @POST("telemetry/device")
    suspend fun postDeviceTelemetry(@Body body: DeviceTelemetryPayload): Response<GenericOkResponse>

    // ── Sessions ──────────────────────────────────────────────────────────────
    @GET("diagnostics/sessions")
    suspend fun getSessions(): Response<List<DiagnosticSession>>

    @POST("diagnostics/sessions")
    suspend fun createSession(@Body body: CreateSessionRequest): Response<DiagnosticSession>

    @GET("diagnostics/sessions/{id}")
    suspend fun getSession(@Path("id") id: Int): Response<DiagnosticSession>

    /** 204 No Content on success — use ResponseBody so Retrofit does not require a JSON body. */
    @DELETE("diagnostics/sessions/{id}")
    suspend fun deleteSession(@Path("id") id: Int): Response<ResponseBody>

    @POST("diagnostics/sessions/{id}/readings")
    suspend fun addReading(
        @Path("id") sessionId: Int,
        @Body body: AddReadingRequest,
    ): Response<OdbReading>

    @POST("diagnostics/sessions/{id}/analyze")
    suspend fun analyzeSession(@Path("id") id: Int): Response<AnalyzeResponse>

    @POST("diagnostics/sessions/{id}/complete")
    suspend fun completeSession(@Path("id") id: Int): Response<DiagnosticSession>

    @POST("diagnostics/sessions/{id}/maintenance-scan")
    suspend fun maintenanceScan(@Path("id") id: Int): Response<MaintenanceScanResult>

    @GET("diagnostics/sessions/{id}/notes")
    suspend fun listSessionNotes(@Path("id") id: Int): Response<List<SessionNoteDto>>

    @POST("diagnostics/sessions/{id}/notes")
    suspend fun addSessionNote(
        @Path("id") id: Int,
        @Body body: AddSessionNoteRequest,
    ): Response<SessionNoteResponse>

    @POST("diagnostics/demo-seed")
    suspend fun demoSeed(): Response<GenericOkResponse>

    // ── DTC ───────────────────────────────────────────────────────────────────
    @GET("diagnostics/dtc/{code}")
    suspend fun lookupDtc(@Path("code") code: String): Response<DtcLookupResult>

    // ── NHTSA ─────────────────────────────────────────────────────────────────
    @GET("diagnostics/nhtsa/recalls")
    suspend fun nhtsaRecalls(
        @Query("make") make: String,
        @Query("model") model: String,
        @Query("year") year: Int,
    ): Response<NhtsaRecallResult>

    // ── Admin ─────────────────────────────────────────────────────────────────
    @GET("admin/metrics")
    suspend fun adminMetrics(): Response<AdminMetrics>

    @GET("admin/users")
    suspend fun adminUsers(): Response<List<AdminUser>>

    @POST("users")
    suspend fun createUser(@Body body: CreateUserRequest): Response<AdminUser>

    @PUT("users/{id}")
    suspend fun updateUser(@Path("id") id: Int, @Body body: CreateUserRequest): Response<AdminUser>

    @DELETE("users/{id}")
    suspend fun deleteUser(@Path("id") id: Int): Response<GenericOkResponse>

    @GET("admin/google-allowlist")
    suspend fun googleAllowlist(): Response<List<GoogleAllowlistEntry>>

    @POST("admin/google-allowlist")
    suspend fun addToAllowlist(@Body body: AddEmailRequest): Response<GoogleAllowlistEntry>

    @DELETE("admin/google-allowlist/{id}")
    suspend fun removeFromAllowlist(@Path("id") id: Int): Response<GenericOkResponse>

    @GET("admin/registered-devices")
    suspend fun registeredDevices(): Response<List<RegisteredDevice>>

    @DELETE("admin/registered-devices/{id}")
    suspend fun revokeDevice(@Path("id") id: Int): Response<GenericOkResponse>

    @GET("admin/shops")
    suspend fun adminShops(): Response<List<AdminShop>>

    @GET("admin/devices")
    suspend fun adminDeviceTelemetry(@Query("limit") limit: Int = 200): Response<List<DeviceTelemetryRow>>

    @GET("admin/sessions")
    suspend fun adminSessions(
        @Query("search") search: String? = null,
        @Query("status") status: String? = null,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null,
        @Query("shopId") shopId: Int? = null,
    ): Response<AdminSessionsPage>

    @GET("admin/events")
    suspend fun adminEvents(@Query("limit") limit: Int = 50): Response<List<AdminEvent>>

    @GET("admin/logs")
    suspend fun adminLogs(): Response<List<AccessLogEntry>>

    @GET("admin/audit-logs")
    suspend fun auditLogs(): Response<List<AuditLog>>

    @PUT("admin/sessions/{id}/notes")
    suspend fun adminUpdateNotes(
        @Path("id") id: Int,
        @Body body: AdminSessionNoteRequest,
    ): Response<GenericOkResponse>

    // ── Health ────────────────────────────────────────────────────────────────
    @GET("health")
    suspend fun health(): Response<GenericOkResponse>
}
