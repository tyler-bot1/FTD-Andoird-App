package com.fullthrottlediag.app.core.model

import kotlinx.serialization.SerialName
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
data class SessionOutcomeRequest(
    val repairActions: List<String> = emptyList(),
    val resolved: Boolean = false,
    val notes: String? = null,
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
    val ltftBank1: Double? = null,
    val stftBank2: Double? = null,
    val ltftBank2: Double? = null,
    val timingAdvance: Double? = null,
    val dtcCodes: List<String> = emptyList(),
    val rawData: String? = null,
)
