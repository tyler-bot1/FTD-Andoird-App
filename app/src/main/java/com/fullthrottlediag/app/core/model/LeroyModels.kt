package com.fullthrottlediag.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── SSE event types (parsed from raw JSON stream) ───────────────────────

sealed class LeroyEvent {
    data class Status(val message: String) : LeroyEvent()
    data class Progress(val message: String) : LeroyEvent()
    data class Question(
        val prompt: String,
        val responseType: LeroyResponseType,
        val options: List<LeroyQuestionOption>?,
    ) : LeroyEvent()
    data class ToolResultSummary(val toolName: String, val summary: String) : LeroyEvent()
    data class AnalysisUpdate(val analysis: LeroyAnalysisState) : LeroyEvent()
    data class FinalAnswer(
        val summary: String,
        val likelyCauses: List<String>?,
        val supportingEvidence: List<String>?,
        val recommendedNextSteps: List<String>?,
        val technicianActions: List<String>?,
    ) : LeroyEvent()
    data class Recommendation(val recommendation: String) : LeroyEvent()
    data class Error(val message: String) : LeroyEvent()
}

enum class LeroyResponseType {
    FREE_TEXT, MULTIPLE_CHOICE, HYBRID;

    companion object {
        fun from(raw: String?): LeroyResponseType = when (raw?.lowercase()) {
            "multiple_choice" -> MULTIPLE_CHOICE
            "hybrid" -> HYBRID
            else -> FREE_TEXT
        }
    }
}

@Serializable
data class LeroyQuestionOption(
    val id: String,
    val label: String,
    val value: String,
)

// ── Analysis workspace state ────────────────────────────────────────────

@Serializable
data class LeroyAnalysisState(
    val mode: String = "analyze",
    val status: String = "analyzing",
    @SerialName("current_assessment") val currentAssessment: AssessmentSummary = AssessmentSummary(),
    @SerialName("likely_causes") val likelyCauses: List<DiagnosticCauseItem> = emptyList(),
    @SerialName("recommended_next_checks") val recommendedNextChecks: List<NextCheck> = emptyList(),
    @SerialName("observed_signals") val observedSignals: List<ObservedSignal> = emptyList(),
    @SerialName("questions_for_technician") val questionsForTechnician: List<TechQuestion> = emptyList(),
    @SerialName("change_log") val changeLog: List<ChangeEntry> = emptyList(),
    @SerialName("user_visible_message") val userVisibleMessage: String = "",
    // Fault domain classification
    @SerialName("fault_domain") val faultDomain: String? = null,
    // Contradictions and gaps
    @SerialName("contradictory_signals") val contradictorySignals: List<String> = emptyList(),
    @SerialName("missing_evidence") val missingEvidence: List<String> = emptyList(),
    // Urgency & driveability classification
    val driveability: String? = null,
    val urgency: String? = null,
    @SerialName("safety_risk") val safetyRisk: Boolean = false,
    @SerialName("safety_notes") val safetyNotes: String? = null,
    // Customer-facing output
    @SerialName("customer_summary") val customerSummary: String? = null,
    @SerialName("consequence_if_ignored") val consequenceIfIgnored: String? = null,
)

@Serializable
data class AssessmentSummary(
    val summary: String = "",
    val confidence: String = "low",
)

@Serializable
data class DiagnosticCauseItem(
    val id: String = "",
    val label: String = "",
    val confidence: Double = 0.0,
    val explanation: String = "",
    @SerialName("supporting_signals") val supportingSignals: List<String> = emptyList(),
    @SerialName("contradicting_signals") val contradictingSignals: List<String> = emptyList(),
    @SerialName("what_would_prove") val whatWouldProve: String? = null,
    @SerialName("what_would_disprove") val whatWouldDisprove: String? = null,
)

@Serializable
data class NextCheck(
    val id: String = "",
    val action: String = "",
    val rationale: String = "",
    val priority: String = "medium",
)

@Serializable
data class ObservedSignal(
    val id: String = "",
    val label: String = "",
    val value: String? = null,
    val interpretation: String = "",
)

@Serializable
data class TechQuestion(
    val id: String = "",
    val question: String = "",
    @SerialName("why_it_matters") val whyItMatters: String = "",
)

@Serializable
data class ChangeEntry(
    val id: String = "",
    val change: String = "",
    val reason: String = "",
)

// ── Request bodies ──────────────────────────────────────────────────────

@Serializable
data class LeroyStartRequest(
    val currentRpm: Double? = null,
    val currentSpeed: Double? = null,
    val currentCoolantTemp: Double? = null,
    val currentVoltage: Double? = null,
    val currentDtcCodes: List<String> = emptyList(),
    val sensorTrends: Map<String, String> = emptyMap(),
    val vehicleContext: VehicleContext? = null,
    val pastRepairs: List<PastRepair> = emptyList(),
    val diagnosticFacts: List<String> = emptyList(),
    val engineeredFeatures: Map<String, Double> = emptyMap(),
    val operatingStates: List<String> = emptyList(),
    val staleSensors: List<String> = emptyList(),
    val ltftBank1: Double? = null,
    val stftBank2: Double? = null,
    val ltftBank2: Double? = null,
    val deviceCapabilities: List<String> = emptyList(),
    val isVehicleConnected: Boolean = true,
    @SerialName("max_tool_calls") val maxToolCalls: Int? = null,
    @SerialName("max_questions") val maxQuestions: Int? = null,
    val customerConcern: String? = null,
)

@Serializable
data class LeroyReplyRequest(
    val answer: String,
    @SerialName("reply_type") val replyType: String = "technician_answer",
    @SerialName("additional_data") val additionalData: Map<String, String>? = null,
)
