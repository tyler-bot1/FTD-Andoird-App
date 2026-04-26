package com.fullthrottlediag.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Mirror of the Drizzle schema in
 * `Full-Throttle-Diag-App1/lib/db/src/schema/procedures.ts` and the Pydantic
 * mirror in `diagnostic-agent-service/app/models/procedures.py`.
 *
 * Field names use camelCase, matching the JSON wire format the Node API
 * returns. If the backend ever switches to snake_case for procedure types,
 * add `@SerialName(...)` overrides here — do NOT rename Kotlin fields.
 */

@Serializable
data class ProcedureVehicleMatch(
    val makes: List<String>? = null,
    val models: List<String>? = null,
    val yearMin: Int? = null,
    val yearMax: Int? = null,
    val engineCodes: List<String>? = null,
)

@Serializable
data class ProcedureStep(
    val kind: String, // "request" | "wait" | "securityAccess" | "branch"
    val label: String? = null,
    val requestHex: String? = null,
    val expectedResponseHex: String? = null,
    val expectedMaskHex: String? = null,
    val delayMs: Long? = null,
    val timeoutMs: Long? = null,
    val targetEcuHex: String? = null,
    val level: Int? = null,
    val branchOn: List<ProcedureBranch>? = null,
)

@Serializable
data class ProcedureBranch(
    val matchHex: String,
    val gotoLabel: String,
)

@Serializable
data class ProcedureMockResponse(
    val matchRequestHex: String,
    val responseHex: String,
    val delayMs: Long? = null,
)

@Serializable
data class ProcedureSummary(
    val id: Int,
    val slug: String,
    val name: String,
    val description: String? = null,
    val system: String,
    val udsService: String,
    val vehicleMatch: ProcedureVehicleMatch? = null,
    val safetyWarnings: List<String> = emptyList(),
    val prerequisites: List<String> = emptyList(),
    val source: String,
    val sourceUrl: String? = null,
    val motorDocId: String? = null,
    val isPublished: Boolean = true,
    val minAppVersion: String? = null,
)

@Serializable
data class SeedKeyRecipe(
    val id: Int,
    val oem: String,
    val algorithm: String, // gm_passlock | ford_pats | chrysler_sci | generic_xor | motor_published
    val params: JsonElement? = null,
    val notes: String? = null,
)

@Serializable
data class ServiceProcedureFull(
    val id: Int,
    val slug: String,
    val name: String,
    val description: String? = null,
    val system: String,
    val udsService: String,
    val vehicleMatch: ProcedureVehicleMatch? = null,
    val udsSequence: List<ProcedureStep> = emptyList(),
    val safetyWarnings: List<String> = emptyList(),
    val prerequisites: List<String> = emptyList(),
    val mockResponses: List<ProcedureMockResponse> = emptyList(),
    val source: String,
    val sourceUrl: String? = null,
    val motorDocId: String? = null,
    val isPublished: Boolean = true,
    val minAppVersion: String? = null,
)

@Serializable
data class ProcedureDetail(
    val procedure: ServiceProcedureFull,
    val seedKeyRecipe: SeedKeyRecipe? = null,
)

@Serializable
data class ProceduresList(
    val procedures: List<ProcedureSummary> = emptyList(),
    val vehicle: ProceduresListVehicle? = null,
)

@Serializable
data class ProceduresListVehicle(
    val make: String? = null,
    val model: String? = null,
    val year: Int? = null,
    val engineCode: String? = null,
)

@Serializable
data class ProcedureRunStartRequest(
    val procedureId: Int,
    val sessionId: Int? = null,
    val deviceId: String? = null,
    val vehicleVin: String? = null,
    val status: String = "running",
    val appVersion: String? = null,
    val adapterModel: String? = null,
)

@Serializable
data class ProcedureRunStartResponse(
    val runId: Int,
)

@Serializable
data class ProcedureStepLogEntry(
    val index: Int,
    val label: String? = null,
    val kind: String,
    val requestHex: String? = null,
    val responseHex: String? = null,
    val durationMs: Long,
    val status: String, // "ok" | "nrc" | "timeout" | "skipped" | "branch"
    val nrc: String? = null,
    val message: String? = null,
    val at: String,
)

@Serializable
data class ProcedureRunPatchRequest(
    val steps: List<ProcedureStepLogEntry> = emptyList(),
    val status: String? = null,
    val finalNrc: String? = null,
    val endedAt: String? = null,
)

@Serializable
data class ProcedureCrowdsourceRequest(
    val deviceId: String? = null,
    val vehicleVin: String? = null,
    val vehicleMake: String? = null,
    val vehicleModel: String? = null,
    val vehicleYear: Int? = null,
    val intendedProcedure: String? = null,
    val requestHex: String,
    val responseHex: String? = null,
    val success: Boolean? = null,
    val notes: String? = null,
)

/** Public Service-Procedures master kill-switch flag. */
@Serializable
data class ProceduresFeatureFlag(
    val enabled: Boolean,
)
