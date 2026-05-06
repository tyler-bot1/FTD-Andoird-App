package com.fullthrottlediag.app.core.bt

import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.sin

/**
 * Generates realistic OBD frames for emulator testing.
 * The active [scenario] is swapped at runtime from the Admin screen.
 * Each scenario cycles independently so charts always have movement.
 *
 * Thread-safety: [nextFrame] and [reset] are safe under concurrent calls from
 * multiple coroutines (e.g. the polling loop in
 * [ObdBluetoothService.startMockPolling] and a concurrent
 * [ObdBluetoothService.captureSensorSequence]) — `tick` is atomic so neither
 * side loses or double-counts increments.
 */
object MockObdFrameSource {

    @Volatile
    var scenario: MockVehicleScenario = MockVehicleScenario.HEALTHY_IDLE

    private val tick = AtomicInteger(0)

    fun nextFrame(): ObdFrame {
        val t = tick.getAndIncrement()
        val elapsedSec = t * 0.8  // ~800ms per tick matches real poll rate
        return when (scenario) {
            MockVehicleScenario.HEALTHY_IDLE         -> healthyIdle(elapsedSec)
            MockVehicleScenario.COLD_START_WARMUP    -> coldStartWarmup(elapsedSec)
            MockVehicleScenario.ROUGH_IDLE_MISFIRE   -> roughIdleMisfire(elapsedSec)
            MockVehicleScenario.LEAN_CONDITION       -> leanCondition(elapsedSec)
            MockVehicleScenario.OVERHEATING          -> overheating(elapsedSec)
            MockVehicleScenario.WEAK_BATTERY         -> weakBattery(elapsedSec)
            MockVehicleScenario.HIGH_SPEED_CRUISE    -> highSpeedCruise(elapsedSec)
        }
    }

    fun reset() { tick.set(0) }

    // ── Scenarios ──────────────────────────────────────────────────────────

    private fun healthyIdle(t: Double): ObdFrame {
        val rpm = 750.0 + sin(t * 0.2) * 15.0
        val coolant = 90.0 + sin(t * 0.05) * 1.0
        val stft = sin(t * 1.2) * 1.5
        val ltft = sin(t * 0.1) * 0.8
        val load = 15.0 + sin(t * 0.4) * 2.0
        val maf = 3.5 + sin(t * 0.5) * 0.4
        val o2 = if (sin(t * 1.5) > 0) 0.85 else 0.15
        return frame(
            rpm = rpm, coolant = coolant, intake = 28.0 + sin(t * 0.02) * 1.0,
            throttle = 8.5 + sin(t * 0.3) * 0.5, maf = maf, o2 = o2,
            stft = stft, ltft = ltft, load = load, fuelPressure = 36.0,
            voltage = 14.1 + sin(t * 0.15) * 0.2, timing = 12.0 + sin(t * 0.3) * 1.0,
            dtcs = emptyList(),
        )
    }

    private fun coldStartWarmup(t: Double): ObdFrame {
        val cyclePos = t % 120.0
        val warmupFraction = (cyclePos / 60.0).coerceAtMost(1.0)
        val rpm = when {
            cyclePos < 5  -> 1400.0 + sin(t * 0.8) * 80.0          // initial crank high
            cyclePos < 30 -> 1100.0 - warmupFraction * 350.0 + sin(t * 0.3) * 40.0
            else          -> 750.0 + sin(t * 0.2) * 20.0            // settled
        }
        val coolant = 20.0 + warmupFraction * 72.0 + sin(t * 0.05) * 1.5
        val stft = (-10.0 + warmupFraction * 11.0) + sin(t * 1.2) * 2.0  // rich warmup
        val ltft = (-4.0 + warmupFraction * 4.5) + sin(t * 0.1) * 0.8
        val load = 25.0 - warmupFraction * 12.0 + sin(t * 0.4) * 3.0
        val o2 = if (coolant < 55.0) 0.7 + sin(t * 0.08) * 0.1 else if (sin(t * 1.5) > 0) 0.85 else 0.15
        return frame(
            rpm = rpm, coolant = coolant, intake = 18.0 + sin(t * 0.03) * 2.0,
            throttle = 9.0 + sin(t * 0.3) * 0.8, maf = 5.0 - warmupFraction * 1.5 + sin(t * 0.5) * 0.5,
            o2 = o2, stft = stft, ltft = ltft, load = load, fuelPressure = 36.0,
            voltage = 13.9 + sin(t * 0.2) * 0.3, timing = 8.0 + warmupFraction * 6.0,
            dtcs = emptyList(),
        )
    }

    private fun roughIdleMisfire(t: Double): ObdFrame {
        // Misfire: RPM drops every ~3s, large STFT excursions
        val misfirePulse = sin(t * (PI / 3.0))  // pulse every ~6s
        val rpm = 700.0 + misfirePulse * 180.0 + sin(t * 0.8) * 60.0
        val stft = sin(t * 1.8) * 8.0 + if (misfirePulse < -0.5) -6.0 else 0.0
        val ltft = 3.5 + sin(t * 0.12) * 1.5
        val load = 18.0 + misfirePulse * 10.0 + sin(t * 0.5) * 5.0
        val o2 = 0.45 + sin(t * (0.8 + misfirePulse * 0.5)) * 0.35
        return frame(
            rpm = rpm, coolant = 88.0 + sin(t * 0.04) * 2.0, intake = 28.0,
            throttle = 8.5 + sin(t * 0.4) * 2.0, maf = 3.8 + misfirePulse * 0.6,
            o2 = o2, stft = stft, ltft = ltft, load = load, fuelPressure = 35.0,
            voltage = 13.8 + sin(t * 0.2) * 0.3, timing = 8.0 + sin(t * 0.6) * 3.0,
            dtcs = scenario.dtcCodes,
        )
    }

    private fun leanCondition(t: Double): ObdFrame {
        // Lean: positive trims, low MAF, O2 pinned lean
        val stft = 12.0 + sin(t * 1.0) * 3.0   // consistently positive = lean
        val ltft = 14.5 + sin(t * 0.08) * 2.0
        val maf = 2.1 + sin(t * 0.4) * 0.3      // low MAF — vacuum leak or sensor fault
        val o2 = 0.15 + sin(t * 0.5) * 0.08     // O2 stuck lean
        val rpm = 720.0 + sin(t * 0.3) * 25.0
        val load = 12.0 + sin(t * 0.4) * 2.0
        return frame(
            rpm = rpm, coolant = 89.0 + sin(t * 0.05) * 1.0, intake = 30.0,
            throttle = 7.5 + sin(t * 0.3) * 0.5, maf = maf, o2 = o2,
            stft = stft, ltft = ltft, load = load, fuelPressure = 34.0,
            voltage = 14.0 + sin(t * 0.15) * 0.2, timing = 13.0 + sin(t * 0.3) * 1.5,
            dtcs = scenario.dtcCodes,
        )
    }

    private fun overheating(t: Double): ObdFrame {
        // Coolant climbs toward 115°C and oscillates at high temp
        val cyclePos = t % 90.0
        val heatFraction = (cyclePos / 60.0).coerceAtMost(1.0)
        val coolant = 88.0 + heatFraction * 28.0 + sin(t * 0.08) * 2.0  // tops at ~116°C
        val rpm = 800.0 + (if (coolant > 105.0) sin(t * 0.5) * 60.0 else sin(t * 0.2) * 15.0)
        val stft = sin(t * 1.2) * 2.5 + if (coolant > 108.0) 4.0 else 0.0  // goes rich when hot
        val load = 20.0 + (coolant - 88.0) * 0.5 + sin(t * 0.4) * 2.0
        val o2 = if (coolant > 108.0) (if (sin(t * 1.0) > 0) 0.9 else 0.6) else (if (sin(t * 1.5) > 0) 0.85 else 0.15)
        return frame(
            rpm = rpm, coolant = coolant, intake = 35.0 + heatFraction * 8.0,
            throttle = 9.0 + sin(t * 0.3) * 0.8, maf = 4.0 + sin(t * 0.5) * 0.5,
            o2 = o2, stft = stft, ltft = sin(t * 0.1) * 1.0, load = load, fuelPressure = 35.0,
            voltage = 13.6 - heatFraction * 0.5 + sin(t * 0.2) * 0.2, timing = 10.0 + sin(t * 0.4) * 2.0,
            dtcs = scenario.dtcCodes,
        )
    }

    private fun weakBattery(t: Double): ObdFrame {
        // Voltage sagging 11–12V, RPM slightly unstable
        val cyclePos = t % 60.0
        val dischargeFraction = (cyclePos / 50.0).coerceAtMost(1.0)
        val voltage = 14.2 - dischargeFraction * 2.8 + sin(t * 0.4) * 0.3  // sags from 14.2 → 11.4V
        val rpm = 700.0 + sin(t * 0.3) * 30.0 + if (voltage < 12.5) sin(t * 1.5) * 50.0 else 0.0
        val stft = sin(t * 1.2) * 2.0
        val load = 18.0 + sin(t * 0.4) * 3.0
        return frame(
            rpm = rpm, coolant = 89.0 + sin(t * 0.05) * 1.0, intake = 28.0,
            throttle = 8.5 + sin(t * 0.3) * 0.5, maf = 3.6 + sin(t * 0.5) * 0.3,
            o2 = if (sin(t * 1.5) > 0) 0.85 else 0.15, stft = stft, ltft = 0.8,
            load = load, fuelPressure = 35.5, voltage = voltage.coerceAtLeast(10.5),
            timing = 11.0 + sin(t * 0.3) * 1.0, dtcs = scenario.dtcCodes,
        )
    }

    private fun highSpeedCruise(t: Double): ObdFrame {
        // 65 mph cruise, light load, steady RPM ~2200
        val rpm = 2200.0 + sin(t * 0.15) * 40.0
        val speed = 64.5 + sin(t * 0.1) * 1.5
        val load = 38.0 + sin(t * 0.3) * 4.0
        val throttle = 22.0 + sin(t * 0.2) * 2.0
        val maf = 14.0 + sin(t * 0.4) * 1.0
        val stft = sin(t * 1.0) * 1.2
        val ltft = 1.0 + sin(t * 0.1) * 0.5
        val o2 = if (sin(t * 2.0) > 0) 0.88 else 0.12  // fast switching at speed
        val fuelPressure = 45.0 + sin(t * 0.6) * 3.0
        val timing = 22.0 + sin(t * 0.3) * 2.0
        return frame(
            rpm = rpm, speed = speed, coolant = 91.0 + sin(t * 0.04) * 1.0, intake = 30.0 + sin(t * 0.05) * 2.0,
            throttle = throttle, maf = maf, o2 = o2, stft = stft, ltft = ltft,
            load = load, fuelPressure = fuelPressure, voltage = 14.2 + sin(t * 0.12) * 0.15,
            timing = timing, dtcs = emptyList(),
        )
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    @Suppress("LongParameterList")
    private fun frame(
        rpm: Double, speed: Double = 0.0, coolant: Double, intake: Double,
        throttle: Double, maf: Double, o2: Double, stft: Double, ltft: Double,
        load: Double, fuelPressure: Double, voltage: Double, timing: Double,
        dtcs: List<String>,
    ): ObdFrame {
        val t = tick.get().toDouble() * 0.8
        val fuelBurnRate = (maf / 14.7) * 3.6  // kg/h rough → approximate L/h
        val oilOffset = (coolant - 90.0).coerceIn(-10.0, 20.0)
        val oilTemp = coolant + 2.0 + sin(t * 0.03) * 1.5 + oilOffset * 0.15
        val ambient = 22.0 + sin(t * 0.01) * 2.5
        val baro = 101.3 + sin(t * 0.02) * 0.6
        val fuelLvl = (85.0 - (t * 0.005)).coerceIn(5.0, 100.0)
        val accel = (throttle * 0.85 + sin(t * 0.4) * 1.2).coerceIn(0.0, 100.0)
        val egr = when {
            rpm > 1800 && load > 35 -> 18.0 + sin(t * 0.3) * 4.0
            rpm > 1200 -> 8.0 + sin(t * 0.25) * 2.5
            else -> 0.5 + sin(t * 0.1) * 0.4
        }.coerceIn(0.0, 100.0)
        val runTimeSec = tick.get().toDouble() * 0.8

        // Derived secondary values — shaped off primary metrics so charts look
        // plausible without needing a per-scenario custom value. Formulas pick
        // realistic magnitudes for a healthy modern turbo-gas engine so the
        // mock UI exercise the full tile grid without screaming "fake".
        val absLoad = (load * 1.3 + sin(t * 0.2) * 3.0).coerceIn(0.0, 200.0)
        val railGauge = (fuelPressure * 1.05 + sin(t * 0.3) * 0.8).round(1)
        val railAbs = (fuelPressure + 101.3).round(1)
        val fuelRailVac = (fuelPressure * 0.4 + sin(t * 0.4) * 0.3).round(1)
        val commandedAfr = (14.7 + sin(t * 0.5) * 0.25).round(2)
        val ethanol = (10.0 + sin(t * 0.02) * 1.5).round(1)
        val secShortB1 = (stft * 0.4 + sin(t * 0.9) * 0.6).round(2)
        val secLongB1 = (ltft * 0.3 + sin(t * 0.08) * 0.4).round(2)
        val secShortB2 = (stft * 0.35 + sin(t * 0.95) * 0.6).round(2)
        val secLongB2 = (ltft * 0.28 + sin(t * 0.07) * 0.4).round(2)
        val relAccel = accel * 0.92
        val relThrottle = throttle * 0.9
        val absTpsB = throttle + sin(t * 0.3) * 1.0
        val absTpsC = throttle + sin(t * 0.35) * 1.0
        val cmdTpsAct = (throttle + sin(t * 0.4) * 0.7).coerceIn(0.0, 100.0)
        val accelPedalD = accel * 0.98
        val accelPedalF = accel * 0.96
        val o2DownB1S2 = (0.6 + sin(t * 0.4) * 0.08).round(3)
        val o2UpB2S1 = (o2 + sin(t * 0.15) * 0.04).round(3)
        val o2DownB2S2 = (0.6 + sin(t * 0.45) * 0.08).round(3)
        val wb1Lambda = (1.0 + sin(t * 0.5) * 0.04).round(3)
        val wb1Voltage = (1.2 + sin(t * 0.5) * 0.05).round(3)
        val wb1Current = (sin(t * 0.7) * 1.5).round(2)
        val wb2Lambda = (1.0 + sin(t * 0.48) * 0.04).round(3)
        val wb2Voltage = (1.2 + sin(t * 0.52) * 0.05).round(3)
        val wb2Current = (sin(t * 0.67) * 1.5).round(2)
        val boostFromLoad = when {
            rpm > 2000 && load > 40 -> ((load - 40.0) * 2.8 + 101.3 + sin(t * 0.6) * 3.0).coerceIn(101.3, 260.0)
            else -> (101.3 + sin(t * 0.2) * 2.0)
        }
        val boostActual = boostFromLoad.round(1)
        val boostCmd = (boostActual + sin(t * 0.3) * 1.5).round(1)
        val wastegate = ((boostActual - 101.3) * 0.9).coerceIn(0.0, 100.0).round(1)
        val cacTemp = (intake + 12.0 + sin(t * 0.05) * 2.0).round(1)
        val egtBase = (load * 6.0 + 180.0 + sin(t * 0.25) * 20.0).coerceIn(80.0, 1100.0)
        val egtB1 = egtBase.round(1)
        val egtB2 = (egtBase + sin(t * 0.27) * 12.0).round(1)
        val catB1S1 = (egtBase + 120.0 + sin(t * 0.2) * 15.0).coerceIn(100.0, 1200.0).round(1)
        val catB2S1 = (egtBase + 125.0 + sin(t * 0.22) * 15.0).coerceIn(100.0, 1200.0).round(1)
        val catB1S2 = (egtBase * 0.82 + sin(t * 0.21) * 12.0).round(1)
        val catB2S2 = (egtBase * 0.80 + sin(t * 0.23) * 12.0).round(1)
        val dpfInlet = (101.3 + load * 0.3 + sin(t * 0.4) * 1.2).round(1)
        val dpfTemp = (egtBase * 0.7).round(1)
        val driverDemand = (load * 1.4 + sin(t * 0.4) * 2.0).coerceIn(-125.0, 125.0).round(1)
        val actualTorque = (load * 1.2 + sin(t * 0.4) * 2.0).coerceIn(-125.0, 125.0).round(1)
        val pctTorqueIdle = (25.0 + sin(t * 0.15) * 2.0).round(1)
        val pctTorquePoint1 = (42.0 + sin(t * 0.2) * 2.0).round(1)
        val cmdPurge = (5.0 + sin(t * 0.35) * 4.0).coerceIn(0.0, 100.0).round(1)
        val evapPress = (sin(t * 0.25) * 120.0).round(1)  // Pa
        val evapPressWide = (sin(t * 0.25) * 180.0).round(1)
        val absEvap = (20.0 + sin(t * 0.15) * 3.5).round(2)
        val distWithMil = 0.0
        val distCleared = (tick.get() * 0.03).round(1)
        val timeSinceClr = (tick.get() * 0.01).round(0)
        val timeRunMil = 0.0
        val warmupsCleared = (tick.get() / 3600).coerceAtLeast(0)  // one warmup every ~48 min of sim
        val odometer = (85_432.0 + tick.get() * 0.008).round(1)
        val hybridVolt = (14.2 + sin(t * 0.1) * 0.3).round(2)
        val hybridLife = (75.0 + sin(t * 0.02) * 2.0).round(1)
        val def = (65.0 - sin(t * 0.005) * 1.0).coerceIn(0.0, 100.0).round(1)
        val noxSensor = (15.0 + sin(t * 0.4) * 4.0).coerceIn(0.0, 5000.0).round(1)
        val pmSensor = (0.05 + sin(t * 0.4) * 0.02).round(3)
        val cylFuelRate = (fuelBurnRate / 4.0 * 1000.0 / 60.0).round(2)
        val transGear = when {
            speed < 5 -> 0.0
            speed < 15 -> 1.0
            speed < 30 -> 2.0
            speed < 45 -> 3.0
            speed < 60 -> 4.0
            else -> 5.0
        }

        return ObdFrame(
            rpm          = rpm.round(0),
            speed        = speed.round(1),
            coolantTemp  = coolant.round(1),
            intakeTemp   = intake.round(1),
            throttlePos  = throttle.round(1),
            mafRate      = maf.round(2),
            o2Voltage    = o2.round(3),
            fuelTrim     = stft.round(2),
            engineLoad   = load.round(1),
            fuelPressure = fuelPressure.round(1),
            voltage      = voltage.round(2),
            ltftBank1    = ltft.round(2),
            stftBank2    = (stft + sin(System.currentTimeMillis() * 0.0000009) * 0.8).round(2),
            ltftBank2    = (ltft + sin(System.currentTimeMillis() * 0.00000007) * 0.5).round(2),
            timingAdvance = timing.round(1),
            fuelLevel    = fuelLvl.round(1),
            ambientTemp  = ambient.round(1),
            oilTemp      = oilTemp.round(1),
            barometric   = baro.round(1),
            runTime      = runTimeSec.round(0),
            accelPedal   = accel.round(1),
            fuelRate     = fuelBurnRate.round(2),
            commandedEgr = egr.round(1),

            // ── Fuel System (expanded) ──
            fuelPressureGauge      = fuelPressure.round(1),
            fuelRailPressureVacuum = fuelRailVac,
            fuelRailGaugePressure  = railGauge,
            fuelRailAbsPressure    = railAbs,
            fuelInjectionTiming    = (sin(t * 0.3) * 8.0 + 4.0).round(1),
            ethanolFuelPct         = ethanol,
            commandedAfr           = commandedAfr,

            // ── Fuel Trims (secondary) ──
            shortTrimSecondaryB1B3 = secShortB1,
            longTrimSecondaryB1B3  = secLongB1,
            shortTrimSecondaryB2B4 = secShortB2,
            longTrimSecondaryB2B4  = secLongB2,

            // ── O2 Sensors (full suite) ──
            o2DownstreamB1S2       = o2DownB1S2,
            o2UpstreamB2S1         = o2UpB2S1,
            o2DownstreamB2S2       = o2DownB2S2,
            widebandO2_1_Lambda    = wb1Lambda,
            widebandO2_1_Voltage   = wb1Voltage,
            widebandO2_1_Current   = wb1Current,
            widebandO2_2_Lambda    = wb2Lambda,
            widebandO2_2_Voltage   = wb2Voltage,
            widebandO2_2_Current   = wb2Current,

            // ── Airflow & Load ──
            absoluteLoad           = absLoad.round(1),

            // ── Throttle & Pedal (expanded) ──
            relativeThrottle         = relThrottle.round(1),
            absoluteThrottleB        = absTpsB.round(1),
            absoluteThrottleC        = absTpsC.round(1),
            commandedThrottleActuator = cmdTpsAct.round(1),
            accelPedalD              = accelPedalD.round(1),
            accelPedalF              = accelPedalF.round(1),
            relativeAccelPedal       = relAccel.round(1),

            // ── Emissions / EVAP ──
            egrError                  = (sin(t * 0.3) * 2.5).round(1),
            commandedPurge            = cmdPurge,
            evapVaporPressure         = evapPress,
            absoluteEvapVaporPressure = absEvap,
            evapVaporPressureWide     = evapPressWide,

            // ── Catalyst ──
            catTempB1S1 = catB1S1,
            catTempB2S1 = catB2S1,
            catTempB1S2 = catB1S2,
            catTempB2S2 = catB2S2,

            // ── Turbo / Boost ──
            boostPressureCommanded = boostCmd,
            boostPressureActual    = boostActual,
            wastegateControl       = wastegate,
            chargeAirCoolerTemp    = cacTemp,
            exhaustGasTempB1       = egtB1,
            exhaustGasTempB2       = egtB2,
            exhaustPressure        = (dpfInlet + sin(t * 0.4) * 1.0).round(1),
            turboInletPressure     = (boostActual * 0.7 + sin(t * 0.3) * 1.5).round(1),
            turboRpm               = (rpm * 8.0 + sin(t * 0.5) * 500.0).coerceAtLeast(0.0).round(0),
            turboTempA             = (egtB1 * 0.85).round(1),
            dpfInletPressure       = dpfInlet,
            dpfTemp                = dpfTemp,

            // ── Torque ──
            driverDemandTorque         = driverDemand,
            actualEngineTorque         = actualTorque,
            enginePercentTorqueIdle    = pctTorqueIdle,
            enginePercentTorquePoint1  = pctTorquePoint1,

            // ── Runtime / Odometer ──
            distanceWithMil       = distWithMil,
            distanceSinceCleared  = distCleared,
            warmupsSinceCleared   = warmupsCleared,
            timeSinceCodesCleared = timeSinceClr,
            timeRunWithMil        = timeRunMil,
            odometer              = odometer,

            // ── Hybrid / Aftertreatment ──
            hybridBatteryVoltage = hybridVolt,
            hybridBatteryLife    = hybridLife,
            dieselExhaustFluid   = def,
            noxSensor1           = noxSensor,
            particulateMatter    = pmSensor,
            cylinderFuelRate     = cylFuelRate,
            transmissionGear     = transGear,

            // ── OEM Enhanced (Mode 22) mock data ──
            // Simulates a Ford / Lincoln provider so every OEM tile has live data.
            oemValues = buildOemValues(t, rpm, load, stft, ltft, catB1S1, catB2S1, catB1S2, catB2S2, boostActual, wastegate, transGear),

            dtcCodes     = dtcs,
        )
    }

    @Suppress("LongParameterList")
    private fun buildOemValues(
        t: Double,
        rpm: Double,
        load: Double,
        stft: Double,
        ltft: Double,
        catB1S1: Double,
        catB2S1: Double,
        catB1S2: Double,
        catB2S2: Double,
        boostActual: Double,
        wastegate: Double,
        transGear: Double,
    ): Map<String, Double> {
        // Per-cylinder misfire counters — cylinders 1–4 occasionally misfire on rough idle
        val baseMisfire = if (load < 20.0 && rpm < 900.0) (sin(t * (kotlin.math.PI / 3.0)).coerceAtLeast(0.0) * 3.0) else 0.0
        val misfires = (1..8).associate { cyl ->
            val jitter = sin(t * (0.7 + cyl * 0.11)) * 0.5
            "misfire_cyl_$cyl" to (baseMisfire * (if (cyl <= 2) 1.0 else 0.3) + jitter).coerceAtLeast(0.0).round(0)
        }

        // VCT (Ti-VCT) — intake/exhaust phasers track load
        val vctBase = (load * 0.6 + sin(t * 0.4) * 4.0).coerceIn(-10.0, 50.0)
        val vct = mapOf(
            "cam_intake_b1_actual"   to vctBase.round(1),
            "cam_intake_b1_desired"  to (vctBase + sin(t * 0.2) * 1.5).round(1),
            "cam_exhaust_b1_actual"  to (-vctBase * 0.4 + sin(t * 0.35) * 2.0).round(1),
            "cam_exhaust_b1_desired" to (-vctBase * 0.4 + sin(t * 0.25) * 1.5).round(1),
        )

        // Turbo / boost
        val boost = mapOf(
            "boost_actual"   to (boostActual - 101.3).coerceAtLeast(0.0).round(1),
            "wastegate_cmd"  to wastegate,
        )

        // Knock retard — more retard at high load
        val knockBase = if (load > 60.0) (sin(t * 1.5).coerceAtLeast(0.0) * 4.0) else 0.0
        val knock = mapOf(
            "knock_retard"    to knockBase.round(1),
            "knock_retard_b1" to (knockBase * 0.9 + sin(t * 1.6).coerceAtLeast(0.0) * 1.5).round(1),
            "knock_retard_b2" to (knockBase * 1.1 + sin(t * 1.4).coerceAtLeast(0.0) * 1.5).round(1),
        )

        // Transmission
        val trans = mapOf(
            "trans_gear_commanded" to transGear,
            "trans_gear_actual"    to transGear,
        )

        // Catalyst temps (OEM reads, mirrors what Mode 01 would show)
        val cats = mapOf(
            "cat_temp_b1s1" to catB1S1,
            "cat_temp_b2s1" to catB2S1,
            "cat_temp_b1s2" to catB1S2,
            "cat_temp_b2s2" to catB2S2,
        )

        // ABS wheel speeds (simulate ~same as vehicle speed with small per-wheel variation)
        val speedMph = (rpm / 2200.0 * 65.0).coerceIn(0.0, 150.0)
        val wheelSpeeds = mapOf(
            "wheel_speed_lf" to (speedMph + sin(t * 2.1) * 0.3).coerceAtLeast(0.0).round(1),
            "wheel_speed_rf" to (speedMph + sin(t * 2.3) * 0.3).coerceAtLeast(0.0).round(1),
            "wheel_speed_lr" to (speedMph + sin(t * 1.9) * 0.3).coerceAtLeast(0.0).round(1),
            "wheel_speed_rr" to (speedMph + sin(t * 2.0) * 0.3).coerceAtLeast(0.0).round(1),
        )

        return misfires + vct + boost + knock + trans + cats + wheelSpeeds
    }

    private fun Double.round(decimals: Int): Double {
        val factor = Math.pow(10.0, decimals.toDouble())
        return kotlin.math.round(this * factor) / factor
    }
}
