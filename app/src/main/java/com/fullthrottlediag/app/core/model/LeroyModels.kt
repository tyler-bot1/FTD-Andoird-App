package com.fullthrottlediag.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── SSE event types (parsed from raw JSON stream) ───────────────────────

sealed class LeroyEvent {
    data class Status(val message: String) : LeroyEvent()
    data class Progress(val message: String) : LeroyEvent()
    data class Thinking(val text: String) : LeroyEvent()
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
        val suggestedGraphGroup: LeroySuggestedGraphGroup? = null,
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

// ── Server-persisted conversation history ────────────────────────────────

@Serializable
data class LeroySessionSummary(
    @SerialName("leroy_id") val leroyId: String,
    val status: String,
    @SerialName("path_taken") val pathTaken: String? = null,
    val conclusion: String? = null,
    @SerialName("token_usage") val tokenUsage: Map<String, Double>? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("message_count") val messageCount: Int = 0,
)

@Serializable
data class LeroyHistoryResponse(
    val sessions: List<LeroySessionSummary> = emptyList(),
)

// ── Cross-session Leroy Hub history ──────────────────────────────────────
//
// Returned by GET /diagnostics/leroy/history. Unlike [LeroySessionSummary],
// these rows include a [sessionId] (nullable — null for chat-only rows) and a
// human-readable [vehicleSummary], so the Hub can render either a "Chats" or
// "AI Diagnoses" card without a second round-trip.

@Serializable
data class LeroyHubItem(
    @SerialName("leroy_id") val leroyId: String,
    @SerialName("session_id") val sessionId: Int? = null,
    val status: String,
    @SerialName("path_taken") val pathTaken: String? = null,
    @SerialName("conclusion_excerpt") val conclusionExcerpt: String? = null,
    @SerialName("message_count") val messageCount: Int = 0,
    @SerialName("token_usage") val tokenUsage: Map<String, Double>? = null,
    @SerialName("vehicle_summary") val vehicleSummary: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
)

@Serializable
data class LeroyHubHistoryResponse(
    val items: List<LeroyHubItem> = emptyList(),
    val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 20,
    @SerialName("has_more") val hasMore: Boolean = false,
    val type: String = "all",
)

@Serializable
data class LeroyHubMessagesResponse(
    @SerialName("leroy_id") val leroyId: String,
    @SerialName("session_id") val sessionId: Int? = null,
    val status: String,
    val conclusion: String? = null,
    val messages: List<LeroyMessageItem> = emptyList(),
    val page: Int = 1,
    @SerialName("page_size") val pageSize: Int = 50,
    @SerialName("has_more") val hasMore: Boolean = false,
)

@Serializable
data class LeroyMessageItem(
    val role: String,
    val content: String,
    @SerialName("event_type") val eventType: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class LeroyMessagesResponse(
    val messages: List<LeroyMessageItem> = emptyList(),
)

// ── Backend snapshot (GET /leroy/{id}) — used for reconnect decisions ────

@Serializable
data class LeroySnapshotResult(
    val status: String,
    @SerialName("leroy_id") val leroyId: String = "",
    @SerialName("pending_question") val pendingQuestion: LeroySnapshotQuestion? = null,
    @SerialName("path_taken") val pathTaken: String? = null,
    @SerialName("step_count") val stepCount: Int = 0,
    @SerialName("intermediate_findings") val intermediateFindings: List<String> = emptyList(),
    @SerialName("suggested_graph_group") val suggestedGraphGroup: LeroySuggestedGraphGroup? = null,
)

/** Phase 5 — chart graph group routing returned by the Leroy agent. The Leroy
 *  screen renders an "Open <label> graph" CTA that nav's back to the live data
 *  screen with this group pre-selected. Mirrors `SuggestedGraphGroup` in
 *  [diagnostic-agent-service/app/models/leroy_responses.py]. */
@Serializable
data class LeroySuggestedGraphGroup(
    @SerialName("group_key") val groupKey: String,
    val label: String,
    val reason: String = "",
)

@Serializable
data class LeroySnapshotQuestion(
    val prompt: String = "",
    @SerialName("response_type") val responseType: String? = null,
    val options: List<LeroyQuestionOption>? = null,
)

// ── Drive-cycle per-operating-state sensor aggregates ──────────────────
//
// `OperatingStateWindow` captures what sensors were doing during each
// maneuver (warm_idle, tip_in, cruise, wot, decel_fuel_cut …) across the
// session. This gives Leroy the per-event sensor behavior it needs to score
// drive-test data the way a technician reads it, rather than just "these
// states appeared" + "this sensor trended up".

@Serializable
data class SensorStats(
    val avg: Double,
    val min: Double,
    val max: Double,
    @SerialName("sample_count") val sampleCount: Int,
)

@Serializable
data class OperatingStateWindow(
    val state: String,
    @SerialName("observed_count") val observedCount: Int,
    @SerialName("frame_count") val frameCount: Int,
    val sensors: Map<String, SensorStats> = emptyMap(),
)

// ── Structured DTC for freeze frame support ─────────────────────────────

@Serializable
data class LeroyDtcItem(
    val code: String,
    val status: String = "active",
    @SerialName("freeze_frame") val freezeFrame: Map<String, Double>? = null,
    @SerialName("freeze_frame_mileage") val freezeFrameMileage: Int? = null,
    @SerialName("occurrence_count") val occurrenceCount: Int? = null,
)

// ── Mode 06 on-board monitor test result ────────────────────────────────
//
// One row per (MID, TID) the ECU reported. `pass` is the ECU's own
// pass/fail verdict relative to its `minLimit`/`maxLimit`. Mirrors
// `Mode06Result` in diagnostic-agent-service/app/models/vehicle.py and
// `ObdProtocol.Mode06TestResult` in the Android service layer.

@Serializable
data class LeroyMode06Result(
    val mid: Int,
    val tid: Int,
    val value: Double,
    @SerialName("min_limit") val minLimit: Double? = null,
    @SerialName("max_limit") val maxLimit: Double? = null,
    @SerialName("unit_label") val unitLabel: String? = null,
    @SerialName("mid_label") val midLabel: String? = null,
    @SerialName("tid_label") val tidLabel: String? = null,
    val pass: Boolean = true,
)

// ── Live OBD-II snapshot ────────────────────────────────────────────────
//
// Mirrors `LiveSnapshot` in diagnostic-agent-service/app/models/vehicle.py.
// All fields are nullable — a parser miss or unsupported PID leaves the
// field null. snake_case `@SerialName` keys match the Python model exactly
// so the Node.js backend can pass `liveSnapshot` straight through.

@Serializable
data class LiveSnapshotPayload(
    // Engine core
    val rpm: Double? = null,
    val speed: Double? = null,
    @SerialName("engine_load") val engineLoad: Double? = null,
    @SerialName("absolute_load") val absoluteLoad: Double? = null,
    val throttle: Double? = null,
    @SerialName("relative_throttle") val relativeThrottle: Double? = null,
    @SerialName("accel_pedal") val accelPedal: Double? = null,
    @SerialName("commanded_throttle_actuator") val commandedThrottleActuator: Double? = null,
    @SerialName("timing_advance") val timingAdvance: Double? = null,

    // Fuel / Air
    @SerialName("stft_bank1") val stftBank1: Double? = null,
    @SerialName("ltft_bank1") val ltftBank1: Double? = null,
    @SerialName("stft_bank2") val stftBank2: Double? = null,
    @SerialName("ltft_bank2") val ltftBank2: Double? = null,
    val maf: Double? = null,
    @SerialName("map_kpa") val mapKpa: Double? = null,
    val barometric: Double? = null,
    @SerialName("commanded_afr") val commandedAfr: Double? = null,
    @SerialName("fuel_pressure") val fuelPressure: Double? = null,
    @SerialName("fuel_rail_abs_pressure") val fuelRailAbsPressure: Double? = null,
    @SerialName("fuel_rail_gauge_pressure") val fuelRailGaugePressure: Double? = null,
    @SerialName("fuel_rate") val fuelRate: Double? = null,
    @SerialName("fuel_level") val fuelLevel: Double? = null,
    @SerialName("ethanol_pct") val ethanolPct: Double? = null,

    // Temperature
    @SerialName("coolant_temp") val coolantTemp: Double? = null,
    @SerialName("intake_temp") val intakeTemp: Double? = null,
    @SerialName("ambient_temp") val ambientTemp: Double? = null,
    @SerialName("oil_temp") val oilTemp: Double? = null,
    @SerialName("cat_temp_b1s1") val catTempB1S1: Double? = null,
    @SerialName("cat_temp_b2s1") val catTempB2S1: Double? = null,
    @SerialName("charge_air_cooler_temp") val chargeAirCoolerTemp: Double? = null,
    @SerialName("exhaust_gas_temp_b1") val exhaustGasTempB1: Double? = null,
    @SerialName("exhaust_gas_temp_b2") val exhaustGasTempB2: Double? = null,

    // O2 sensors
    @SerialName("o2_voltage") val o2Voltage: Double? = null,
    @SerialName("o2_b1s2") val o2B1S2: Double? = null,
    @SerialName("o2_b2s1") val o2B2S1: Double? = null,
    @SerialName("o2_b2s2") val o2B2S2: Double? = null,
    @SerialName("wideband_lambda_b1s1") val widebandLambdaB1S1: Double? = null,
    @SerialName("wideband_lambda_b2s1") val widebandLambdaB2S1: Double? = null,
    @SerialName("wideband_current_b1s1") val widebandCurrentB1S1: Double? = null,
    @SerialName("wideband_current_b2s1") val widebandCurrentB2S1: Double? = null,

    // Fuel system status + secondary air
    @SerialName("fuel_system_status1") val fuelSystemStatus1: Int? = null,
    @SerialName("fuel_system_status2") val fuelSystemStatus2: Int? = null,
    @SerialName("secondary_air_status") val secondaryAirStatus: Int? = null,

    // Fuel rail + injection timing
    @SerialName("fuel_rail_pressure_vacuum") val fuelRailPressureVacuum: Double? = null,
    @SerialName("fuel_injection_timing") val fuelInjectionTiming: Double? = null,

    // Secondary fuel trims
    @SerialName("stft_secondary_b1b3") val stftSecondaryB1B3: Double? = null,
    @SerialName("ltft_secondary_b1b3") val ltftSecondaryB1B3: Double? = null,
    @SerialName("stft_secondary_b2b4") val stftSecondaryB2B4: Double? = null,
    @SerialName("ltft_secondary_b2b4") val ltftSecondaryB2B4: Double? = null,

    // Additional throttle / pedal channels
    @SerialName("absolute_throttle_b") val absoluteThrottleB: Double? = null,
    @SerialName("absolute_throttle_c") val absoluteThrottleC: Double? = null,
    @SerialName("accel_pedal_d") val accelPedalD: Double? = null,
    @SerialName("accel_pedal_f") val accelPedalF: Double? = null,
    @SerialName("relative_accel_pedal") val relativeAccelPedal: Double? = null,

    // Downstream catalyst temps
    @SerialName("cat_temp_b1s2") val catTempB1S2: Double? = null,
    @SerialName("cat_temp_b2s2") val catTempB2S2: Double? = null,

    // Wideband O2 voltages
    @SerialName("wideband_voltage_b1s1") val widebandVoltageB1S1: Double? = null,
    @SerialName("wideband_voltage_b2s1") val widebandVoltageB2S1: Double? = null,

    // Wide-range EVAP + absolute EVAP
    @SerialName("evap_vapor_pressure_wide") val evapVaporPressureWide: Double? = null,
    @SerialName("absolute_evap_vapor_pressure") val absoluteEvapVaporPressure: Double? = null,

    // Newly-polled PIDs
    @SerialName("transmission_gear") val transmissionGear: Double? = null,
    @SerialName("cylinder_fuel_rate") val cylinderFuelRate: Double? = null,
    @SerialName("throttle_pos_g") val throttlePosG: Double? = null,

    // Adapter hardware voltage (ATRV)
    @SerialName("adapter_battery_voltage") val adapterBatteryVoltage: Double? = null,

    // Emissions
    @SerialName("commanded_egr") val commandedEgr: Double? = null,
    @SerialName("egr_error") val egrError: Double? = null,
    @SerialName("commanded_purge") val commandedPurge: Double? = null,
    @SerialName("evap_vapor_pressure") val evapVaporPressure: Double? = null,

    // Turbo / Boost
    @SerialName("boost_actual") val boostActual: Double? = null,
    @SerialName("boost_commanded") val boostCommanded: Double? = null,
    @SerialName("wastegate_control") val wastegateControl: Double? = null,
    @SerialName("exhaust_pressure") val exhaustPressure: Double? = null,
    @SerialName("turbo_rpm") val turboRpm: Double? = null,
    @SerialName("dpf_temp") val dpfTemp: Double? = null,

    // Torque
    @SerialName("driver_demand_torque") val driverDemandTorque: Double? = null,
    @SerialName("actual_engine_torque") val actualEngineTorque: Double? = null,

    // Electrical / counters
    @SerialName("battery_voltage") val batteryVoltage: Double? = null,
    @SerialName("distance_with_mil") val distanceWithMil: Double? = null,
    @SerialName("distance_since_cleared") val distanceSinceCleared: Double? = null,
    @SerialName("time_run_with_mil") val timeRunWithMil: Double? = null,
    @SerialName("time_since_codes_cleared") val timeSinceCodesCleared: Double? = null,
    @SerialName("warmups_since_cleared") val warmupsSinceCleared: Int? = null,
    @SerialName("run_time") val runTime: Double? = null,
    val odometer: Double? = null,

    // Hybrid / Diesel
    @SerialName("hybrid_battery_voltage") val hybridBatteryVoltage: Double? = null,
    @SerialName("hybrid_battery_life") val hybridBatteryLife: Double? = null,
    @SerialName("diesel_exhaust_fluid") val dieselExhaustFluid: Double? = null,

    // Mode 06 on-board monitor results
    @SerialName("mode06_results") val mode06Results: List<LeroyMode06Result>? = null,

    // OEM enhanced (mode 22 / UDS) values
    @SerialName("oem_values") val oemValues: Map<String, Double>? = null,
)

// ── Request bodies ──────────────────────────────────────────────────────

@Serializable
data class LeroyStartRequest(
    val currentRpm: Double? = null,
    val currentSpeed: Double? = null,
    val currentCoolantTemp: Double? = null,
    val currentVoltage: Double? = null,
    val currentDtcCodes: List<String> = emptyList(),
    val dtcItems: List<LeroyDtcItem> = emptyList(),
    val sensorTrends: Map<String, String> = emptyMap(),
    val vehicleContext: VehicleContext? = null,
    val pastRepairs: List<PastRepair> = emptyList(),
    val diagnosticFacts: List<String> = emptyList(),
    val engineeredFeatures: Map<String, Double> = emptyMap(),
    val operatingStates: List<String> = emptyList(),
    @SerialName("operating_state_windows")
    val operatingStateWindows: List<OperatingStateWindow> = emptyList(),
    val staleSensors: List<String> = emptyList(),
    val ltftBank1: Double? = null,
    val stftBank2: Double? = null,
    val ltftBank2: Double? = null,
    val deviceCapabilities: List<String> = emptyList(),
    val isVehicleConnected: Boolean = true,
    @SerialName("max_tool_calls") val maxToolCalls: Int? = null,
    @SerialName("max_questions") val maxQuestions: Int? = null,
    val customerConcern: String? = null,
    val continuationContext: String? = null,
    @SerialName("chat_mode") val chatMode: Boolean = false,
    // When true the Python Leroy agent produces a RepairQuote (labor + part
    // lines, tax, shop-supply fee) inside its StructuredConclusion. The Node
    // backend persists that JSON into leroy_sessions.conclusion_json, and the
    // shop service auto-fills Estimates / Invoices / Inspections from it via
    // fetchLeroyConclusion(). Defaulting to true so every analysis is ready
    // to prefill downstream shop docs without extra UI wiring.
    @SerialName("generate_quote") val generateQuote: Boolean = true,
    // Full live OBD-II snapshot — the rich payload Leroy actually wants to
    // see (Mode 01 PIDs + Mode 06 on-board monitor results + OEM enhanced
    // values). Node.js merges this on top of the legacy currentRpm /
    // currentVoltage / ltftBank1 / stftBank2 / ltftBank2 fields below before
    // forwarding to the Python `LeroyRequest.snapshot`.
    @SerialName("live_snapshot") val liveSnapshot: LiveSnapshotPayload? = null,
)

@Serializable
data class LeroyReplyRequest(
    val answer: String,
    @SerialName("reply_type") val replyType: String = "technician_answer",
    @SerialName("additional_data") val additionalData: Map<String, String>? = null,
)

@Serializable
data class LeroyFeedbackRequest(
    @SerialName("diagnosis_correct") val diagnosisCorrect: Boolean,
    @SerialName("correct_hypothesis_index") val correctHypothesisIndex: Int? = null,
    @SerialName("actual_root_cause") val actualRootCause: String? = null,
    @SerialName("parts_replaced") val partsReplaced: List<String> = emptyList(),
    @SerialName("issue_resolved") val issueResolved: Boolean = true,
    @SerialName("incorrect_hypothesis_indices") val incorrectHypothesisIndices: List<Int> = emptyList(),
    @SerialName("technician_notes") val technicianNotes: String? = null,
)
