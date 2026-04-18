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
    ) = ObdFrame(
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
        dtcCodes     = dtcs,
    )

    private fun Double.round(decimals: Int): Double {
        val factor = Math.pow(10.0, decimals.toDouble())
        return kotlin.math.round(this * factor) / factor
    }
}
