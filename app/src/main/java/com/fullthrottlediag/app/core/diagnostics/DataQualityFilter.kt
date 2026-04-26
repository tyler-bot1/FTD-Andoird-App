package com.fullthrottlediag.app.core.diagnostics

import com.fullthrottlediag.app.core.bt.ObdFrame

/**
 * Validates each OBD frame for plausibility, detects stale sensors, and scores
 * data completeness. Runs on-device before data is sent to the backend or AI.
 *
 * The PID coverage here mirrors the (much larger) Mode 01 catalog that
 * [com.fullthrottlediag.app.core.bt.ObdBluetoothService] now polls. Because not
 * every vehicle exposes every PID, the quality score is computed against the
 * list of *expected* PIDs — the subset whose plausibility bounds we have — so
 * a car missing wideband O2 / boost / EGR doesn't get a lower score than a car
 * that exposes them but produces bad values.
 */
object DataQualityFilter {

    data class QualityResult(
        val score: Double,
        val staleSensors: List<String>,
        val implausibleFields: List<String>,
        val presentPidCount: Int,
        val expectedPidCount: Int,
    )

    private const val STALE_THRESHOLD = 20

    private data class Bounds(val min: Double, val max: Double)

    // Plausibility bounds for every live-polled PID in ObdFrame. Bounds are
    // intentionally generous — they catch adapter/parser bugs (negative RPM,
    // 500 °C coolant, 99 V battery) without flagging aggressive but legal
    // readings (turbo boost to 300 kPa, cold-start trims at ±40 %).
    private val plausibilityBounds = mapOf(
        // Engine Core
        "rpm" to Bounds(0.0, 15_000.0),
        "speed" to Bounds(0.0, 300.0),
        "coolantTemp" to Bounds(-40.0, 180.0),
        "engineLoad" to Bounds(0.0, 100.0),
        "timingAdvance" to Bounds(-64.0, 64.0),
        "oilTemp" to Bounds(-40.0, 200.0),
        "absoluteLoad" to Bounds(0.0, 200.0),

        // Fuel System
        "fuelPressure" to Bounds(0.0, 800.0),              // MAP (kPa)
        "fuelPressureGauge" to Bounds(0.0, 800.0),
        "fuelRailPressureVacuum" to Bounds(0.0, 800.0),
        "fuelRailGaugePressure" to Bounds(0.0, 700_000.0), // kPa (high common-rail)
        "fuelRailAbsPressure" to Bounds(0.0, 700_000.0),
        "fuelLevel" to Bounds(0.0, 100.0),
        "fuelRate" to Bounds(0.0, 300.0),                  // L/h
        "fuelInjectionTiming" to Bounds(-210.0, 302.0),
        "ethanolFuelPct" to Bounds(0.0, 100.0),
        "commandedAfr" to Bounds(0.0, 30.0),

        // Fuel Trims
        "fuelTrim" to Bounds(-50.0, 50.0),
        "ltftBank1" to Bounds(-50.0, 50.0),
        "stftBank2" to Bounds(-50.0, 50.0),
        "ltftBank2" to Bounds(-50.0, 50.0),
        "shortTrimSecondaryB1B3" to Bounds(-50.0, 50.0),
        "longTrimSecondaryB1B3" to Bounds(-50.0, 50.0),
        "shortTrimSecondaryB2B4" to Bounds(-50.0, 50.0),
        "longTrimSecondaryB2B4" to Bounds(-50.0, 50.0),

        // Oxygen Sensors
        "o2Voltage" to Bounds(0.0, 2.0),
        "o2DownstreamB1S2" to Bounds(0.0, 2.0),
        "o2UpstreamB2S1" to Bounds(0.0, 2.0),
        "o2DownstreamB2S2" to Bounds(0.0, 2.0),
        "widebandO2_1_Lambda" to Bounds(0.0, 2.0),
        "widebandO2_1_Voltage" to Bounds(0.0, 8.0),
        "widebandO2_1_Current" to Bounds(-128.0, 128.0),
        "widebandO2_2_Lambda" to Bounds(0.0, 2.0),
        "widebandO2_2_Voltage" to Bounds(0.0, 8.0),
        "widebandO2_2_Current" to Bounds(-128.0, 128.0),

        // Airflow & Load
        "intakeTemp" to Bounds(-40.0, 120.0),
        "mafRate" to Bounds(0.0, 700.0),
        "barometric" to Bounds(0.0, 200.0),
        "ambientTemp" to Bounds(-60.0, 80.0),
        "exhaustGasTempB1" to Bounds(-40.0, 1200.0),
        "exhaustGasTempB2" to Bounds(-40.0, 1200.0),

        // Throttle & Pedal
        "throttlePos" to Bounds(0.0, 100.0),
        "relativeThrottle" to Bounds(0.0, 100.0),
        "absoluteThrottleB" to Bounds(0.0, 100.0),
        "absoluteThrottleC" to Bounds(0.0, 100.0),
        "throttlePosG" to Bounds(0.0, 100.0),
        "accelPedalD" to Bounds(0.0, 100.0),
        "accelPedalF" to Bounds(0.0, 100.0),
        "commandedThrottleActuator" to Bounds(0.0, 100.0),
        "accelPedal" to Bounds(0.0, 100.0),
        "relativeAccelPedal" to Bounds(0.0, 100.0),

        // Emissions / EVAP / EGR
        "commandedEgr" to Bounds(0.0, 100.0),
        "egrError" to Bounds(-100.0, 100.0),
        "commandedPurge" to Bounds(0.0, 100.0),
        "evapVaporPressure" to Bounds(-8192.0, 8192.0),
        "absoluteEvapVaporPressure" to Bounds(0.0, 327.675),
        "evapVaporPressureWide" to Bounds(-32767.0, 32767.0),

        // Catalyst
        "catTempB1S1" to Bounds(-40.0, 1200.0),
        "catTempB2S1" to Bounds(-40.0, 1200.0),
        "catTempB1S2" to Bounds(-40.0, 1200.0),
        "catTempB2S2" to Bounds(-40.0, 1200.0),

        // Turbo / Boost
        "boostPressureCommanded" to Bounds(0.0, 500.0),
        "boostPressureActual" to Bounds(0.0, 500.0),
        "turboInletPressure" to Bounds(0.0, 500.0),
        "exhaustPressure" to Bounds(0.0, 500.0),
        "turboTempA" to Bounds(-40.0, 1000.0),
        "turboRpm" to Bounds(0.0, 300_000.0),
        "chargeAirCoolerTemp" to Bounds(-40.0, 200.0),
        "wastegateControl" to Bounds(0.0, 100.0),
        "dpfInletPressure" to Bounds(0.0, 500.0),
        "dpfTemp" to Bounds(-40.0, 1000.0),

        // Torque
        "driverDemandTorque" to Bounds(-125.0, 125.0),
        "actualEngineTorque" to Bounds(-125.0, 125.0),
        "enginePercentTorqueIdle" to Bounds(-125.0, 125.0),
        "enginePercentTorquePoint1" to Bounds(-125.0, 125.0),

        // Electrical
        "voltage" to Bounds(0.0, 30.0),

        // NOx / DEF / Hybrid / Extended
        "noxSensor1" to Bounds(0.0, 5000.0),
        "particulateMatter" to Bounds(0.0, 1000.0),
        "hybridBatteryVoltage" to Bounds(0.0, 600.0),
        "hybridBatteryLife" to Bounds(0.0, 100.0),
        "dieselExhaustFluid" to Bounds(0.0, 100.0),
        "cylinderFuelRate" to Bounds(0.0, 2000.0),
        "transmissionGear" to Bounds(0.0, 20.0),

        // Runtime / Odometer
        "runTime" to Bounds(0.0, 65_535.0),
        "distanceWithMil" to Bounds(0.0, 65_535.0),
        "distanceSinceCleared" to Bounds(0.0, 65_535.0),
        "warmupsSinceCleared" to Bounds(0.0, 255.0),
        "timeSinceCodesCleared" to Bounds(0.0, 65_535.0),
        "timeRunWithMil" to Bounds(0.0, 65_535.0),
        "odometer" to Bounds(0.0, 429_496_729.5),
    )

    private val pidExtractors: Map<String, (ObdFrame) -> Double?> = mapOf(
        "rpm" to { it.rpm },
        "speed" to { it.speed },
        "coolantTemp" to { it.coolantTemp },
        "engineLoad" to { it.engineLoad },
        "timingAdvance" to { it.timingAdvance },
        "oilTemp" to { it.oilTemp },
        "absoluteLoad" to { it.absoluteLoad },
        "fuelPressure" to { it.fuelPressure },
        "fuelPressureGauge" to { it.fuelPressureGauge },
        "fuelRailPressureVacuum" to { it.fuelRailPressureVacuum },
        "fuelRailGaugePressure" to { it.fuelRailGaugePressure },
        "fuelRailAbsPressure" to { it.fuelRailAbsPressure },
        "fuelLevel" to { it.fuelLevel },
        "fuelRate" to { it.fuelRate },
        "fuelInjectionTiming" to { it.fuelInjectionTiming },
        "ethanolFuelPct" to { it.ethanolFuelPct },
        "commandedAfr" to { it.commandedAfr },
        "fuelTrim" to { it.fuelTrim },
        "ltftBank1" to { it.ltftBank1 },
        "stftBank2" to { it.stftBank2 },
        "ltftBank2" to { it.ltftBank2 },
        "shortTrimSecondaryB1B3" to { it.shortTrimSecondaryB1B3 },
        "longTrimSecondaryB1B3" to { it.longTrimSecondaryB1B3 },
        "shortTrimSecondaryB2B4" to { it.shortTrimSecondaryB2B4 },
        "longTrimSecondaryB2B4" to { it.longTrimSecondaryB2B4 },
        "o2Voltage" to { it.o2Voltage },
        "o2DownstreamB1S2" to { it.o2DownstreamB1S2 },
        "o2UpstreamB2S1" to { it.o2UpstreamB2S1 },
        "o2DownstreamB2S2" to { it.o2DownstreamB2S2 },
        "widebandO2_1_Lambda" to { it.widebandO2_1_Lambda },
        "widebandO2_1_Voltage" to { it.widebandO2_1_Voltage },
        "widebandO2_1_Current" to { it.widebandO2_1_Current },
        "widebandO2_2_Lambda" to { it.widebandO2_2_Lambda },
        "widebandO2_2_Voltage" to { it.widebandO2_2_Voltage },
        "widebandO2_2_Current" to { it.widebandO2_2_Current },
        "intakeTemp" to { it.intakeTemp },
        "mafRate" to { it.mafRate },
        "barometric" to { it.barometric },
        "ambientTemp" to { it.ambientTemp },
        "exhaustGasTempB1" to { it.exhaustGasTempB1 },
        "exhaustGasTempB2" to { it.exhaustGasTempB2 },
        "throttlePos" to { it.throttlePos },
        "relativeThrottle" to { it.relativeThrottle },
        "absoluteThrottleB" to { it.absoluteThrottleB },
        "absoluteThrottleC" to { it.absoluteThrottleC },
        "throttlePosG" to { it.throttlePosG },
        "accelPedalD" to { it.accelPedalD },
        "accelPedalF" to { it.accelPedalF },
        "commandedThrottleActuator" to { it.commandedThrottleActuator },
        "accelPedal" to { it.accelPedal },
        "relativeAccelPedal" to { it.relativeAccelPedal },
        "commandedEgr" to { it.commandedEgr },
        "egrError" to { it.egrError },
        "commandedPurge" to { it.commandedPurge },
        "evapVaporPressure" to { it.evapVaporPressure },
        "absoluteEvapVaporPressure" to { it.absoluteEvapVaporPressure },
        "evapVaporPressureWide" to { it.evapVaporPressureWide },
        "catTempB1S1" to { it.catTempB1S1 },
        "catTempB2S1" to { it.catTempB2S1 },
        "catTempB1S2" to { it.catTempB1S2 },
        "catTempB2S2" to { it.catTempB2S2 },
        "boostPressureCommanded" to { it.boostPressureCommanded },
        "boostPressureActual" to { it.boostPressureActual },
        "turboInletPressure" to { it.turboInletPressure },
        "exhaustPressure" to { it.exhaustPressure },
        "turboTempA" to { it.turboTempA },
        "turboRpm" to { it.turboRpm },
        "chargeAirCoolerTemp" to { it.chargeAirCoolerTemp },
        "wastegateControl" to { it.wastegateControl },
        "dpfInletPressure" to { it.dpfInletPressure },
        "dpfTemp" to { it.dpfTemp },
        "driverDemandTorque" to { it.driverDemandTorque },
        "actualEngineTorque" to { it.actualEngineTorque },
        "enginePercentTorqueIdle" to { it.enginePercentTorqueIdle },
        "enginePercentTorquePoint1" to { it.enginePercentTorquePoint1 },
        "voltage" to { it.voltage },
        "noxSensor1" to { it.noxSensor1 },
        "particulateMatter" to { it.particulateMatter },
        "hybridBatteryVoltage" to { it.hybridBatteryVoltage },
        "hybridBatteryLife" to { it.hybridBatteryLife },
        "dieselExhaustFluid" to { it.dieselExhaustFluid },
        "cylinderFuelRate" to { it.cylinderFuelRate },
        "transmissionGear" to { it.transmissionGear },
        "runTime" to { it.runTime },
        "distanceWithMil" to { it.distanceWithMil },
        "distanceSinceCleared" to { it.distanceSinceCleared },
        "warmupsSinceCleared" to { it.warmupsSinceCleared?.toDouble() },
        "timeSinceCodesCleared" to { it.timeSinceCodesCleared },
        "timeRunWithMil" to { it.timeRunWithMil },
        "odometer" to { it.odometer },
    )

    fun evaluate(current: ObdFrame, window: List<ObdFrame>): QualityResult {
        val implausible = mutableListOf<String>()
        val stale = mutableListOf<String>()
        var presentCount = 0

        // Expected PIDs = union of what the ECU has ever provided in the
        // window plus the current frame. This makes completeness score self-
        // calibrating to the vehicle: a Prius that never exposes MAP won't
        // get penalized for a missing MAP value.
        val everSeen = mutableSetOf<String>()
        for ((name, extractor) in pidExtractors) {
            if (extractor(current) != null) everSeen.add(name)
        }
        for (frame in window) {
            for ((name, extractor) in pidExtractors) {
                if (name in everSeen) continue
                if (extractor(frame) != null) everSeen.add(name)
            }
        }

        val expectedCount = everSeen.size.coerceAtLeast(1)

        for (name in everSeen) {
            val value = pidExtractors.getValue(name)(current) ?: continue
            presentCount++
            val bounds = plausibilityBounds[name] ?: continue
            if (value < bounds.min || value > bounds.max) {
                implausible.add(name)
            }
        }

        if (window.size >= STALE_THRESHOLD) {
            val tail = window.takeLast(STALE_THRESHOLD)
            for (name in everSeen) {
                val currentVal = pidExtractors.getValue(name)(current) ?: continue
                val extractor = pidExtractors.getValue(name)
                val allSame = tail.all { frame ->
                    val v = extractor(frame)
                    v != null && v == currentVal
                }
                if (allSame) stale.add(name)
            }
        }

        val completeness = presentCount.toDouble() / expectedCount
        val penaltyStale = stale.size * 0.02
        val penaltyImplausible = implausible.size * 0.1
        val score = (completeness - penaltyStale - penaltyImplausible).coerceIn(0.0, 1.0)

        return QualityResult(
            score = score,
            staleSensors = stale,
            implausibleFields = implausible,
            presentPidCount = presentCount,
            expectedPidCount = expectedCount,
        )
    }
}
