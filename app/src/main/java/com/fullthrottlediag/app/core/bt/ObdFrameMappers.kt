package com.fullthrottlediag.app.core.bt

import com.fullthrottlediag.app.core.model.AddReadingRequest

/** Map live OBD frame to API payload for session readings. */
fun ObdFrame.toAddReadingRequest(): AddReadingRequest {
    val raw = buildString {
        append("t=").append(timestamp)
        rpm?.let { append(";rpm=").append(it) }
        speed?.let { append(";spd=").append(it) }
        coolantTemp?.let { append(";clt=").append(it) }
        voltage?.let { append(";v=").append(it) }
        if (dtcCodes.isNotEmpty()) append(";dtc=").append(dtcCodes.joinToString(","))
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
        ltftBank1 = ltftBank1,
        stftBank2 = stftBank2,
        ltftBank2 = ltftBank2,
        timingAdvance = timingAdvance,
        dtcCodes = dtcCodes,
        rawData = raw,
    )
}
