package com.fullthrottlediag.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

@Serializable
data class DiagnosticSession(
    val id: Int,
    val title: String,
    val vehicleMake: String,
    val vehicleModel: String,
    val vehicleYear: Int,
    val vehicleVin: String? = null,
    val customerConcern: String? = null,
    val shopId: Int? = null,
    val createdBy: Int? = null,
    val status: String = "active",     // "active" | "complete"
    val aiSummary: String? = null,
    val maintenanceRecommendations: String? = null,
    val repairActions: List<String> = emptyList(),
    val repairResolved: Boolean? = null,
    val repairNotes: String? = null,
    val createdAt: String? = null,
    val completedAt: String? = null,
    val autoClosedAt: Long? = null,
    @SerialName("leroy_run_id") val leroyRunId: String? = null,
    val readings: List<OdbReading> = emptyList(),
)

@Serializable
data class OdbReading(
    val id: Int,
    val sessionId: Int,
    val rpm: Double? = null,
    val speed: Double? = null,
    val coolantTemp: Double? = null,
    val intakeTemp: Double? = null,
    val throttlePos: Double? = null,
    val mafRate: Double? = null,
    val o2Voltage: Double? = null,
    val fuelTrim: Double? = null,
    val engineLoad: Double? = null,
    val fuelPressure: Double? = null,
    val voltage: Double? = null,
    val dtcCodes: List<String> = emptyList(),
    val rawData: String? = null,
    val timestamp: String? = null,
)

@Serializable
data class CreateSessionRequest(
    val title: String,
    val vehicleMake: String,
    val vehicleModel: String,
    val vehicleYear: Int,
    val vehicleVin: String? = null,
    val customerConcern: String? = null,
    val shopId: Int? = null,
)

@Serializable
data class SessionNote(
    val id: Int,
    val sessionId: Int,
    val authorName: String = "Technician",
    val authorColor: String = "#f97316",
    val authorId: Int? = null,
    val content: String,
    val noteType: String = "observation",
    val createdAt: String? = null,
)

@Serializable
data class AddSessionNoteRequest(
    val authorName: String? = null,
    val authorColor: String? = null,
    val content: String,
    val noteType: String = "observation",
)

@Serializable
@OptIn(ExperimentalSerializationApi::class)
data class SessionOutcomeRequest(
    @EncodeDefault
    val repairActions: List<String> = emptyList(),
    @EncodeDefault
    val resolved: Boolean = false,
    val notes: String? = null,
    // Which AI probable cause (or free text / "other") the tech confirmed
    // was correct. Null when the cause-confirmation step is skipped.
    val confirmedCause: String? = null,
    // Whether the AI's top-ranked cause matched the actual fix. Used for
    // downstream ML / shop-intelligence analysis.
    val aiCauseCorrect: Boolean? = null,
    val outcomeStructured: OutcomeStructured? = null,
)

@Serializable
data class OutcomeStructured(
    val confirmedDtcs: List<String>? = null,
    @SerialName("ai_cause_correct") val aiCauseCorrect: Boolean? = null,
    @SerialName("ai_cause_rank") val aiCauseRank: Int? = null,
    @SerialName("parts_replaced") val partsReplaced: List<String>? = null,
    @SerialName("labor_performed") val laborPerformed: List<String>? = null,
)

object CommonRepairActions {
    val all = listOf(
        "Vacuum leak repair",
        "MAF sensor replacement",
        "O2 sensor replacement",
        "Spark plug replacement",
        "Ignition coil replacement",
        "Fuel injector cleaning/replacement",
        "Catalytic converter replacement",
        "EGR valve cleaning/replacement",
        "Thermostat replacement",
        "Coolant leak repair",
        "Intake manifold gasket replacement",
        "Air filter replacement",
        "Fuel pump replacement",
        "Throttle body cleaning",
        "PCV valve replacement",
        "Battery replacement",
        "Alternator replacement",
        "Wiring harness repair",
        "ECU reset/reprogram",
        "Other",
    )
}

@Serializable
data class AddReadingRequest(
    val rpm: Double? = null,
    val speed: Double? = null,
    val coolantTemp: Double? = null,
    val intakeTemp: Double? = null,
    val throttlePos: Double? = null,
    val mafRate: Double? = null,
    val o2Voltage: Double? = null,
    val fuelTrim: Double? = null,
    val engineLoad: Double? = null,
    val fuelPressure: Double? = null,
    val voltage: Double? = null,
    val stftBank1: Double? = null,
    val ltftBank1: Double? = null,
    val stftBank2: Double? = null,
    val ltftBank2: Double? = null,
    val timingAdvance: Double? = null,
    // Phase 3 — expanded standard OBD-II coverage (only the high-value ones get
    // dedicated columns on the backend; everything else rides in rawData JSON).
    val o2DownstreamB1S2: Double? = null,
    val o2UpstreamB2S1: Double? = null,
    val o2DownstreamB2S2: Double? = null,
    val commandedAfr: Double? = null,
    val evapVaporPressure: Double? = null,
    val dtcCodes: List<String> = emptyList(),
    // OBD-II Mode 01 PID 01 readiness monitor state captured at baseline scan.
    // Values are "complete" | "incomplete" | "not_supported". Included on every
    // reading so the Python agent can always see monitor state even mid-session.
    val readinessData: Map<String, String>? = null,
    val rawData: String? = null,
)
