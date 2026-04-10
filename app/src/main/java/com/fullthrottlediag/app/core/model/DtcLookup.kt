package com.fullthrottlediag.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DtcLookupResult(
    val code: String,
    val description: String? = null,
    val system: String? = null,              // engine|transmission|fuel|emissions|body|chassis
    val severity: String? = null,            // low|medium|high|critical
    val possibleCauses: List<String> = emptyList(),
    val diagnosticSteps: List<String> = emptyList(),
    val condemningCriteria: String? = null,
    val whatHappensIfIgnored: String? = null,
    val aiAnalysis: String? = null,          // legacy field, kept for compat
)

@Serializable
data class NhtsaRecallResult(
    val count: Int = 0,
    val results: List<NhtsaRecall> = emptyList(),
)

@Serializable
data class NhtsaRecall(
    val NHTSACampaignNumber: String? = null,
    val Component: String? = null,
    val Summary: String? = null,
    val Consequence: String? = null,
    val Remedy: String? = null,
    val ReportReceivedDate: String? = null,
)

@Serializable
data class DailyCount(
    val day: String? = null,
    val count: Int = 0,
)

@Serializable
data class AdminMetrics(
    val sessionsToday: Int = 0,
    val aiCallsToday: Int = 0,
    val avgAiLatencyMs: Double? = null,
    val totalSessions: Int = 0,
    val sessionsPerDay: List<DailyCount> = emptyList(),
    val aiCallsPerDay: List<DailyCount> = emptyList(),
)

@Serializable
data class AdminSessionsPage(
    val sessions: List<DiagnosticSession> = emptyList(),
    val total: Int = 0,
    val limit: Int = 50,
    val offset: Int = 0,
)

@Serializable
data class AdminUser(
    val id: Int,
    val username: String,
    val displayName: String? = null,
    val role: String,
    val shopId: Int? = null,
    val createdAt: String? = null,
)

@Serializable
data class CreateUserRequest(
    val username: String,
    val password: String,
    val displayName: String? = null,
    val role: String = "technician",
    val shopId: Int? = null,
)

@Serializable
data class GoogleAllowlistEntry(
    val id: Int,
    val email: String,
    val addedAt: String? = null,
)

@Serializable
data class RegisteredDevice(
    val id: Int,
    val userId: Int? = null,
    val deviceName: String? = null,
    val platform: String? = null,
    val registeredAt: String? = null,
)

@Serializable
data class AdminShop(
    val id: Int,
    val name: String,
    val slug: String? = null,
    val createdAt: String? = null,
    val userCount: Int = 0,
    val sessionCount: Int = 0,
    val isActive: Boolean? = null,
)

@Serializable
data class DeviceTelemetryRow(
    val id: Int,
    val platform: String? = null,
    @SerialName("user_agent") val userAgent: String? = null,
    @SerialName("screen_width") val screenWidth: Int? = null,
    @SerialName("screen_height") val screenHeight: Int? = null,
    @SerialName("collected_at") val collectedAt: String? = null,
)

@Serializable
data class AdminEvent(
    val id: Int,
    val eventType: String? = null,
    val userId: Int? = null,
    val metadata: String? = null,
    val createdAt: String? = null,
)

@Serializable
data class AuditLog(
    val id: Int,
    val action: String? = null,
    val userId: Int? = null,
    val ipAddress: String? = null,
    val createdAt: String? = null,
)

/** GET /api/admin/logs — access log rows (login attempts). */
@Serializable
data class AccessLogEntry(
    val id: Int,
    val ip: String,
    val userAgent: String? = null,
    val country: String? = null,
    val region: String? = null,
    val city: String? = null,
    val username: String? = null,
    val isAdminAttempt: Boolean? = null,
    val success: Boolean? = null,
    val attemptedAt: String? = null,
)

@Serializable
data class SessionNotes(
    val notes: String,
)

@Serializable
data class SessionNoteDto(
    val id: Int,
    val sessionId: Int? = null,
    val authorName: String? = null,
    val authorColor: String? = null,
    val content: String? = null,
    val noteType: String? = null,
    val createdAt: String? = null,
)

@Serializable
data class MaintenanceRecommendation(
    val id: String? = null,
    val category: String? = null,
    val priority: String? = null,
    val title: String? = null,
    val evidence: String? = null,
    val detail: String? = null,
    val serviceItem: String? = null,
    val estimatedValue: String? = null,
)

/** POST /diagnostics/sessions/:id/maintenance-scan — AI JSON with structured recommendations. */
@Serializable
data class MaintenanceScanResult(
    val recommendations: List<MaintenanceRecommendation> = emptyList(),
)
