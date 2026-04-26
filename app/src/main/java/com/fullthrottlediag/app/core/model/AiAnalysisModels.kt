package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

/** Optional live OBD snapshot sent with streaming analyze; server still loads full session + readings. */
@Serializable
data class StreamAnalysisRequest(
    val currentRpm: Double? = null,
    val currentSpeed: Double? = null,
    val currentCoolantTemp: Double? = null,
    val currentVoltage: Double? = null,
    val currentDtcCodes: List<String> = emptyList(),
    val sensorTrends: Map<String, String> = emptyMap(),
    val triggeredAlerts: List<String> = emptyList(),
    val vehicleContext: VehicleContext? = null,
    val pastRepairs: List<PastRepair> = emptyList(),
    val diagnosticFacts: List<String> = emptyList(),
    val engineeredFeatures: Map<String, Double> = emptyMap(),
    val operatingStates: List<String> = emptyList(),
    val dataQualityScore: Double? = null,
    val staleSensors: List<String> = emptyList(),
    val ltftBank1: Double? = null,
    val stftBank2: Double? = null,
    val ltftBank2: Double? = null,
    /** Tells the backend to append a JSON extraction block so the LLM reliably returns StructuredDiagnosis. */
    val structured: Boolean = true,
)

@Serializable
data class PastRepair(
    val sessionTitle: String,
    val repairActions: List<String>,
    val resolved: Boolean,
    val notes: String? = null,
)

@Serializable
data class VehicleContext(
    val make: String,
    val model: String,
    val year: Int,
    val vin: String? = null,
)

@Serializable
data class StreamToken(val token: String)

// ── Structured Diagnosis Output ──────────────────────────────────────────────

@Serializable
data class StructuredDiagnosis(
    val summary: String = "",
    val urgency: String = "low",
    val customerConcern: String = "",
    val likelyCauses: List<DiagnosisCause> = emptyList(),
    val nextSteps: List<String> = emptyList(),
    val reasoningChain: List<String> = emptyList(),
    val supportingSignals: List<String> = emptyList(),
    val recommendedTests: List<String> = emptyList(),
    val escalateToDeepAnalysis: Boolean = false,
    val rawMarkdown: String? = null,
)

@Serializable
data class DiagnosisCause(
    val description: String,
    val confidence: Double = 0.0,
    val supportingEvidence: List<String> = emptyList(),
)
