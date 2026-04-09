package com.fullthrottlediag.app.core.bt

data class ObdFrame(
    val timestamp: Long = System.currentTimeMillis(),
    val rpm: Double?          = null,
    val speed: Double?        = null,
    val coolantTemp: Double?  = null,
    val intakeTemp: Double?   = null,
    val throttlePos: Double?  = null,
    val mafRate: Double?      = null,
    val o2Voltage: Double?    = null,
    val fuelTrim: Double?     = null,
    val engineLoad: Double?   = null,
    val fuelPressure: Double? = null,
    val voltage: Double?      = null,
    val dtcCodes: List<String> = emptyList(),
)
