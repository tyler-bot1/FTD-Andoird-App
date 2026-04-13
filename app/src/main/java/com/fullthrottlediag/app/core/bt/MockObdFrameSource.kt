package com.fullthrottlediag.app.core.bt

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Generates realistic-looking OBD frames for emulator testing.
 * Values cycle over time to exercise charts, alerts, and rules engine.
 *
 * Scenario: engine warming up from cold idle, then settling to warm idle.
 *   0-30s   Cold idle   RPM ~900, coolant 35->90°C, rich mixture (neg STFT)
 *  30-90s   Warm idle   RPM ~750, coolant stable 90°C, trims near 0
 *  90-120s  Rev blip    RPM 750->3500->750, load spike, MAF spike
 * 120s+     Repeat cycle
 */
object MockObdFrameSource {

    private var tick = 0

    /** Call on every poll interval; returns a new simulated frame. */
    fun nextFrame(): ObdFrame {
        val t = tick++
        val elapsedSec = t * 0.8  // ~800ms per tick matches real poll rate

        val phaseAngle = (elapsedSec % 120.0) / 120.0 * 2 * PI

        // ── RPM ──────────────────────────────────────────────────────────────
        val rpm = when {
            elapsedSec % 120 < 30  -> 900.0 + sin(elapsedSec * 0.3) * 30.0              // cold idle
            elapsedSec % 120 < 90  -> 750.0 + sin(elapsedSec * 0.2) * 20.0              // warm idle
            else -> {                                                                       // rev blip
                val blipPhase = (elapsedSec % 120.0 - 90.0) / 30.0
                val blip = sin(blipPhase * PI).coerceAtLeast(0.0)
                750.0 + blip * 2750.0
            }
        }

        // ── Coolant temp — warms from 35°C to 90°C over first 30s ────────────
        val coolant = (35.0 + (elapsedSec / 30.0).coerceAtMost(1.0) * 55.0)
            .plus(sin(elapsedSec * 0.05) * 1.5)

        // ── Intake air temp — slowly tracks ambient + slight engine heat ─────
        val intakeTemp = 22.0 + (coolant - 35.0) * 0.1 + sin(elapsedSec * 0.02) * 2.0

        // ── Throttle — correlates with RPM ────────────────────────────────────
        val rpmFraction = ((rpm - 750.0) / 2750.0).coerceIn(0.0, 1.0)
        val throttlePos = 8.0 + rpmFraction * 55.0 + sin(elapsedSec * 0.7) * 1.5

        // ── MAF rate — scales with RPM and throttle ───────────────────────────
        val mafRate = 3.5 + rpmFraction * 14.0 + sin(elapsedSec * 0.5) * 0.8

        // ── Engine load ────────────────────────────────────────────────────────
        val engineLoad = 15.0 + rpmFraction * 50.0 + sin(elapsedSec * 0.4) * 3.0

        // ── Fuel trim — rich during warm-up, settles near zero ────────────────
        val warmupFraction = (elapsedSec / 30.0).coerceAtMost(1.0)
        val stft = (-8.0 + warmupFraction * 9.0) + sin(elapsedSec * 1.2) * 1.5
        val ltft = (-3.0 + warmupFraction * 3.5) + sin(elapsedSec * 0.1) * 0.8

        // ── O2 sensor — switching behavior when warm, flat when cold ─────────
        val o2Voltage = if (coolant < 60.0) {
            0.45 + sin(elapsedSec * 0.1) * 0.05       // cold — near mid-point
        } else {
            val switchRate = 1.5 + rpmFraction * 2.0
            if (sin(elapsedSec * switchRate) > 0) 0.85 else 0.15  // lean/rich switching
        }

        // ── Fuel pressure (MAP) ───────────────────────────────────────────────
        val fuelPressure = 35.0 + rpmFraction * 25.0 + sin(elapsedSec * 0.6) * 2.0

        // ── Module voltage ────────────────────────────────────────────────────
        val voltage = 14.1 + sin(elapsedSec * 0.15) * 0.2

        // ── Timing advance ────────────────────────────────────────────────────
        val timingAdvance = 10.0 + rpmFraction * 22.0 + sin(elapsedSec * 0.4) * 1.5

        // ── Bank 2 values (slightly different from bank 1) ────────────────────
        val stftBank2 = stft + sin(elapsedSec * 0.9) * 0.8
        val ltftBank2 = ltft + sin(elapsedSec * 0.07) * 0.5

        return ObdFrame(
            rpm          = rpm.round(0),
            speed        = 0.0,
            coolantTemp  = coolant.round(1),
            intakeTemp   = intakeTemp.round(1),
            throttlePos  = throttlePos.round(1),
            mafRate      = mafRate.round(2),
            o2Voltage    = o2Voltage.round(3),
            fuelTrim     = stft.round(2),
            engineLoad   = engineLoad.round(1),
            fuelPressure = fuelPressure.round(1),
            voltage      = voltage.round(2),
            ltftBank1    = ltft.round(2),
            stftBank2    = stftBank2.round(2),
            ltftBank2    = ltftBank2.round(2),
            timingAdvance = timingAdvance.round(1),
            dtcCodes     = emptyList(),
        )
    }

    fun reset() { tick = 0 }

    private fun Double.round(decimals: Int): Double {
        val factor = Math.pow(10.0, decimals.toDouble())
        return kotlin.math.round(this * factor) / factor
    }
}
