package com.fullthrottlediag.app.core.bt

import com.fullthrottlediag.app.core.model.AddReadingRequest
import com.fullthrottlediag.app.core.model.LeroyMode06Result
import com.fullthrottlediag.app.core.model.LiveSnapshotPayload

/** Failing tests always go; passing tests pad up to this total cap. */
private const val MAX_MODE06_RESULTS_TO_LEROY = 25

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

/**
 * Convert this live frame plus optional Mode 06 results into the snake_case
 * payload the Python Leroy agent expects on `LeroyRequest.snapshot`. Field
 * names track `LiveSnapshot` in `diagnostic-agent-service/app/models/vehicle.py`
 * one-for-one.
 *
 * Pass [mode06Results] from `ObdBluetoothService.readMode06Monitors()` when
 * available — Mode 06 is the AI's window into the ECU's own self-test results
 * (catalyst efficiency index, per-cylinder misfire counts, EVAP small-leak
 * decay, EGR flow tests, O2 switch times). It's frequently the data that
 * explains *why* a readiness monitor is incomplete.
 */
fun ObdFrame.toLiveSnapshotPayload(
    mode06Results: List<ObdProtocol.Mode06TestResult>? = null,
): LiveSnapshotPayload {
    // PID 70 already reports both commanded and actual boost in kPa.
    // Send failing tests first (highest diagnostic value), then passing tests
    // up to the cap. Most vehicles return 5–15 MIDs with 1–3 TIDs each; a
    // diesel with DPF/NOx/misfire-per-cylinder can reach 60+. Leroy only
    // needs the failures plus enough passing context to understand the monitor
    // health landscape — capping at 25 total keeps prompt size bounded without
    // losing any actionable data.
    val mode06Payload = mode06Results
        ?.takeIf { it.isNotEmpty() }
        ?.let { results ->
            val failing = results.filter { !it.pass }
            val passing = results.filter { it.pass }
            val capped = (failing + passing).take(MAX_MODE06_RESULTS_TO_LEROY)
            capped.map { r ->
                LeroyMode06Result(
                    mid = r.mid,
                    tid = r.tid,
                    value = r.value,
                    minLimit = r.minLimit,
                    maxLimit = r.maxLimit,
                    unitLabel = r.unitLabel,
                    midLabel = r.midLabel,
                    tidLabel = r.tidLabel,
                    pass = r.pass,
                )
            }
        }

    return LiveSnapshotPayload(
        // Engine core
        rpm = rpm,
        speed = speed,
        engineLoad = engineLoad,
        absoluteLoad = absoluteLoad,
        throttle = throttlePos,
        relativeThrottle = relativeThrottle,
        accelPedal = accelPedal ?: accelPedalD ?: accelPedalF,
        commandedThrottleActuator = commandedThrottleActuator,
        timingAdvance = timingAdvance,

        // Fuel / Air — `fuelTrim` is PID 06 = STFT Bank 1.
        stftBank1 = fuelTrim,
        ltftBank1 = ltftBank1,
        stftBank2 = stftBank2,
        ltftBank2 = ltftBank2,
        maf = mafRate,
        // PID 0B is the intake manifold absolute pressure (MAP), kPa.
        mapKpa = fuelPressure,
        barometric = barometric,
        commandedAfr = commandedAfr,
        // PID 0A — the legacy `fuelPressureGauge` is the gauge fuel pressure
        // most techs call "fuel pressure". The high-side rail values are
        // separately exposed below.
        fuelPressure = fuelPressureGauge,
        fuelRailAbsPressure = fuelRailAbsPressure,
        fuelRailGaugePressure = fuelRailGaugePressure,
        fuelRate = fuelRate,
        fuelLevel = fuelLevel,
        ethanolPct = ethanolFuelPct,

        // Temperature
        coolantTemp = coolantTemp,
        intakeTemp = intakeTemp,
        ambientTemp = ambientTemp,
        oilTemp = oilTemp,
        catTempB1S1 = catTempB1S1,
        catTempB2S1 = catTempB2S1,
        chargeAirCoolerTemp = chargeAirCoolerTemp,
        exhaustGasTempB1 = exhaustGasTempB1,
        exhaustGasTempB2 = exhaustGasTempB2,

        // O2
        o2Voltage = o2Voltage,
        o2B1S2 = o2DownstreamB1S2,
        o2B2S1 = o2UpstreamB2S1,
        o2B2S2 = o2DownstreamB2S2,
        widebandLambdaB1S1 = widebandO2_1_Lambda,
        widebandLambdaB2S1 = widebandO2_2_Lambda,
        widebandCurrentB1S1 = widebandO2_1_Current,
        widebandCurrentB2S1 = widebandO2_2_Current,
        widebandVoltageB1S1 = widebandO2_1_Voltage,
        widebandVoltageB2S1 = widebandO2_2_Voltage,

        // Fuel system status + secondary air
        fuelSystemStatus1 = fuelSystemStatus1,
        fuelSystemStatus2 = fuelSystemStatus2,
        secondaryAirStatus = secondaryAirStatus,

        // Fuel rail + injection timing
        fuelRailPressureVacuum = fuelRailPressureVacuum,
        fuelInjectionTiming = fuelInjectionTiming,

        // Secondary fuel trims
        stftSecondaryB1B3 = shortTrimSecondaryB1B3,
        ltftSecondaryB1B3 = longTrimSecondaryB1B3,
        stftSecondaryB2B4 = shortTrimSecondaryB2B4,
        ltftSecondaryB2B4 = longTrimSecondaryB2B4,

        // Additional throttle / pedal channels
        absoluteThrottleB = absoluteThrottleB,
        absoluteThrottleC = absoluteThrottleC,
        accelPedalD = accelPedalD,
        accelPedalF = accelPedalF,
        relativeAccelPedal = relativeAccelPedal,

        // Downstream catalyst temps
        catTempB1S2 = catTempB1S2,
        catTempB2S2 = catTempB2S2,

        // Wide-range EVAP + absolute EVAP
        evapVaporPressureWide = evapVaporPressureWide,
        absoluteEvapVaporPressure = absoluteEvapVaporPressure,

        // Newly-polled PIDs
        transmissionGear = transmissionGear,
        cylinderFuelRate = cylinderFuelRate,
        throttlePosG = throttlePosG,

        // Adapter hardware voltage
        adapterBatteryVoltage = adapterBatteryVoltage,

        // Emissions
        commandedEgr = commandedEgr,
        egrError = egrError,
        commandedPurge = commandedPurge,
        evapVaporPressure = evapVaporPressure,

        // Turbo / Boost
        boostActual = boostPressureActual,
        boostCommanded = boostPressureCommanded,
        wastegateControl = wastegateControl,
        exhaustPressure = exhaustPressure,
        turboRpm = turboRpm,
        dpfTemp = dpfTemp,

        // Torque
        driverDemandTorque = driverDemandTorque,
        actualEngineTorque = actualEngineTorque,

        // Electrical / counters
        batteryVoltage = voltage,
        distanceWithMil = distanceWithMil,
        distanceSinceCleared = distanceSinceCleared,
        timeRunWithMil = timeRunWithMil,
        timeSinceCodesCleared = timeSinceCodesCleared,
        warmupsSinceCleared = warmupsSinceCleared,
        runTime = runTime,
        odometer = odometer,

        // Hybrid / Diesel
        hybridBatteryVoltage = hybridBatteryVoltage,
        hybridBatteryLife = hybridBatteryLife,
        dieselExhaustFluid = dieselExhaustFluid,

        mode06Results = mode06Payload,
        oemValues = oemValues.takeIf { it.isNotEmpty() },
    )
}
