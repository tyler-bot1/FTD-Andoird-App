package com.fullthrottlediag.app.core.bt

/**
 * DTC scan result covering all three OBD2 code categories.
 * Populated once on adapter connect (not on every poll frame).
 */
data class DtcReadResult(
    val stored:    List<String> = emptyList(),  // Mode 03
    val pending:   List<String> = emptyList(),  // Mode 07
    val permanent: List<String> = emptyList(),  // Mode 0A
    val freezeFrame: ObdFrame?  = null,         // Mode 02
) {
    /** Union of all categories, deduplicated. */
    val all: List<String> get() = (stored + pending + permanent).distinct()
}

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
    val ltftBank1: Double?    = null,
    val stftBank2: Double?    = null,
    val ltftBank2: Double?    = null,
    val timingAdvance: Double? = null,
    val dtcCodes: List<String> = emptyList(),
)
