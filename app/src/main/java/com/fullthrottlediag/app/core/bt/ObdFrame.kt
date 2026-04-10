package com.fullthrottlediag.app.core.bt

/**
 * One OBD poll snapshot. [dtcCodes] = Mode 03 stored; [pendingDtcCodes] = Mode 07; [permanentDtcCodes] = Mode 0A.
 */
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
    /** Mode 03 — stored emissions-related DTCs */
    val dtcCodes: List<String> = emptyList(),
    /** Mode 07 — pending DTCs */
    val pendingDtcCodes: List<String> = emptyList(),
    /** Mode 0A — permanent DTCs */
    val permanentDtcCodes: List<String> = emptyList(),
) {
    /** Stored + pending + permanent, deduplicated (for API / summary). */
    val allDtcCodes: List<String>
        get() = (dtcCodes + pendingDtcCodes + permanentDtcCodes).distinct()
}
