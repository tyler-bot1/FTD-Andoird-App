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
    val createdAt: String? = null,
    val completedAt: String? = null,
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
    val dtcCodes: List<String> = emptyList(),
    val rawData: String? = null,
)
