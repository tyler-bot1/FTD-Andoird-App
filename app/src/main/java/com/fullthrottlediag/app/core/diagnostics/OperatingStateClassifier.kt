package com.fullthrottlediag.app.core.diagnostics

import com.fullthrottlediag.app.core.bt.ObdFrame
import kotlin.math.abs

/**
 * Classifies each OBD frame into a vehicle operating state based on PID values.
 * The operating state is the single most important context for every downstream
 * analysis — rules, engineered features, and AI prompts all depend on knowing
 * "what was the car doing when this reading was taken."
 */
object OperatingStateClassifier {

    const val COLD_START = "cold_start"
    const val WARM_IDLE = "warm_idle"
    const val COLD_IDLE = "cold_idle"
    const val PARTIAL_LOAD = "partial_load"
    const val CRUISE = "cruise"
    const val TIP_IN = "tip_in"
    const val DECEL_FUEL_CUT = "decel_fuel_cut"
    const val WOT = "wot"
    const val KEY_ON_ENGINE_OFF = "koeo"
    const val UNKNOWN = "unknown"

    private const val WARM_COOLANT_C = 80.0
    private const val COLD_START_COOLANT_C = 60.0
    private const val COLD_START_SESSION_AGE_MS = 3 * 60 * 1000L

    private const val IDLE_RPM_LOW = 400.0
    private const val IDLE_RPM_HIGH = 1100.0
    private const val IDLE_TPS_MAX = 5.0

    private const val WOT_TPS_MIN = 85.0
    private const val TIP_IN_TPS_RISE = 15.0

    private const val CRUISE_SPEED_TOLERANCE = 3.0
    private const val CRUISE_TPS_TOLERANCE = 3.0
    private const val CRUISE_MIN_FRAMES = 8

    fun classify(
        current: ObdFrame,
        window: List<ObdFrame>,
        sessionStartMs: Long,
    ): String {
        val rpm = current.rpm ?: return UNKNOWN
        val tps = current.throttlePos
        val speed = current.speed
        val coolant = current.coolantTemp

        if (rpm < 50) return KEY_ON_ENGINE_OFF

        if (tps != null && tps >= WOT_TPS_MIN) return WOT

        if (isTipIn(current, window)) return TIP_IN

        if (isDecelFuelCut(current)) return DECEL_FUEL_CUT

        if (isCruise(current, window)) return CRUISE

        if (speed != null && speed < 2.0 && rpm < IDLE_RPM_HIGH && rpm >= IDLE_RPM_LOW) {
            if (coolant != null && coolant < COLD_START_COOLANT_C &&
                (current.timestamp - sessionStartMs) < COLD_START_SESSION_AGE_MS
            ) {
                return COLD_START
            }
            return if (coolant != null && coolant >= WARM_COOLANT_C) WARM_IDLE else COLD_IDLE
        }

        if (speed != null && speed > 0 && tps != null && tps in 5.0..40.0 &&
            rpm in 1000.0..3500.0
        ) {
            return PARTIAL_LOAD
        }

        return UNKNOWN
    }

    private fun isTipIn(current: ObdFrame, window: List<ObdFrame>): Boolean {
        val currentTps = current.throttlePos ?: return false
        val recent = window.takeLast(3)
        if (recent.size < 2) return false
        val firstTps = recent.first().throttlePos ?: return false
        return (currentTps - firstTps) >= TIP_IN_TPS_RISE
    }

    private fun isDecelFuelCut(current: ObdFrame): Boolean {
        val tps = current.throttlePos ?: return false
        val rpm = current.rpm ?: return false
        return tps < 2.0 && rpm > IDLE_RPM_HIGH
    }

    private fun isCruise(current: ObdFrame, window: List<ObdFrame>): Boolean {
        val speed = current.speed ?: return false
        if (speed < 20.0) return false
        val recent = window.takeLast(CRUISE_MIN_FRAMES)
        if (recent.size < CRUISE_MIN_FRAMES) return false
        val speeds = recent.mapNotNull { it.speed }
        val tpsValues = recent.mapNotNull { it.throttlePos }
        if (speeds.size < CRUISE_MIN_FRAMES) return false
        val avgSpeed = speeds.average()
        val avgTps = if (tpsValues.isNotEmpty()) tpsValues.average() else return false
        val speedStable = speeds.all { abs(it - avgSpeed) <= CRUISE_SPEED_TOLERANCE }
        val tpsStable = tpsValues.all { abs(it - avgTps) <= CRUISE_TPS_TOLERANCE }
        return speedStable && tpsStable
    }
}
