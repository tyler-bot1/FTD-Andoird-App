package com.fullthrottlediag.app.core.bt

import com.fullthrottlediag.app.core.model.AddReadingRequest

/** Map live OBD frame to API payload for session readings.
 *
 * [readinessMonitors] is the baseline Mode 01 PID 01 scan result, captured once
 * per session by [com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager].
 * We attach it to every reading so the backend can always expose monitor state
 * even if the client reconnects or the AI pulls a mid-session snapshot.
 */
fun ObdFrame.toAddReadingRequest(
    readinessMonitors: Map<String, Boolean>? = null,
): AddReadingRequest {
    val raw = buildString {
        append("t=").append(timestamp)
        rpm?.let { append(";rpm=").append(it) }
        speed?.let { append(";spd=").append(it) }
        coolantTemp?.let { append(";clt=").append(it) }
        voltage?.let { append(";v=").append(it) }
        // Phase 3 — non-promoted standard PIDs ride here (no dedicated column).
        commandedPurge?.let { append(";purge=").append(it) }
        absoluteLoad?.let { append(";absLoad=").append(it) }
        relativeThrottle?.let { append(";relTps=").append(it) }
        absoluteThrottleB?.let { append(";tpsB=").append(it) }
        accelPedalD?.let { append(";appD=").append(it) }
        commandedThrottleActuator?.let { append(";cmdTps=").append(it) }
        // Phase 4 — OEM map serialized as comma-separated key=value pairs in rawData.
        // The backend's diagnostic_readings.rawData jsonb column is the landing pad.
        if (oemValues.isNotEmpty()) {
            append(";oem=")
            append(oemValues.entries.joinToString(",") { "${it.key}=${it.value}" })
        }
        if (dtcCodes.isNotEmpty()) append(";dtc=").append(dtcCodes.joinToString(","))
    }
    // ObdFrame.fuelTrim is PID 06 = Short Term Fuel Trim Bank 1. We populate both
    // the legacy `fuelTrim` column (kept for backwards-compat with older readings)
    // and the new `stftBank1` column so SQL queries can join trims symmetrically.
    val stft1 = fuelTrim
    val readinessPayload = readinessMonitors?.mapValues { (_, complete) ->
        if (complete) "complete" else "incomplete"
    }
    return AddReadingRequest(
        rpm = rpm,
        speed = speed,
        coolantTemp = coolantTemp,
        intakeTemp = intakeTemp,
        throttlePos = throttlePos,
        mafRate = mafRate,
        o2Voltage = o2Voltage,
        fuelTrim = fuelTrim,
        engineLoad = engineLoad,
        fuelPressure = fuelPressure,
        voltage = voltage,
        stftBank1 = stft1,
        ltftBank1 = ltftBank1,
        stftBank2 = stftBank2,
        ltftBank2 = ltftBank2,
        timingAdvance = timingAdvance,
        o2DownstreamB1S2 = o2DownstreamB1S2,
        o2UpstreamB2S1 = o2UpstreamB2S1,
        o2DownstreamB2S2 = o2DownstreamB2S2,
        commandedAfr = commandedAfr,
        evapVaporPressure = evapVaporPressure,
        dtcCodes = dtcCodes,
        readinessData = readinessPayload,
        rawData = raw,
    )
}
