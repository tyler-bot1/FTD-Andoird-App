package com.fullthrottlediag.app.core.diagnostics

import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.model.OperatingStateWindow
import com.fullthrottlediag.app.core.model.SensorStats
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Aggregates per-operating-state sensor statistics across a drive-test session.
 *
 * Each time a frame is classified into an operating state (via
 * [OperatingStateClassifier]), [record] folds the frame's key sensor values into
 * running min/max/mean per state. [snapshot] converts the running accumulators
 * into immutable [OperatingStateWindow] list that ships inside [LeroyStartRequest].
 *
 * Motivation: a flat list of state labels plus sensor trend directions is too
 * coarse — Leroy can't score "what were fuel trims doing *during* WOT" when all
 * it sees is "WOT appeared" and "STFT trending falling". Per-state aggregates
 * let the LLM reason about sensor behavior per maneuver the way a technician
 * reads a drive-test.
 *
 * Scoped as a Hilt @Singleton so the DiagnosticHubViewModel (which collects
 * frames) and the LeroyViewModel (which builds the start request on a different
 * screen) share the same accumulator instance. [reset] is called at session
 * teardown from the hub.
 */
@Singleton
class OperatingStateWindowAccumulator @Inject constructor() {

    private data class RunningStats(
        var sum: Double = 0.0,
        var min: Double = Double.POSITIVE_INFINITY,
        var max: Double = Double.NEGATIVE_INFINITY,
        var count: Int = 0,
    ) {
        fun add(value: Double) {
            sum += value
            if (value < min) min = value
            if (value > max) max = value
            count += 1
        }

        fun toSensorStats(): SensorStats? {
            if (count == 0) return null
            return SensorStats(
                avg = sum / count,
                min = min,
                max = max,
                sampleCount = count,
            )
        }
    }

    private data class StateAccumulator(
        var frameCount: Int = 0,
        var enterEventCount: Int = 0,
        val sensors: MutableMap<String, RunningStats> = mutableMapOf(),
    )

    private val byState = ConcurrentHashMap<String, StateAccumulator>()

    @Volatile
    private var lastState: String? = null

    fun record(frame: ObdFrame, state: String) {
        if (state == OperatingStateClassifier.UNKNOWN ||
            state == OperatingStateClassifier.KEY_ON_ENGINE_OFF
        ) {
            lastState = state
            return
        }
        val acc = byState.getOrPut(state) { StateAccumulator() }
        acc.frameCount += 1
        if (state != lastState) {
            acc.enterEventCount += 1
        }
        lastState = state

        fun track(key: String, value: Double?) {
            if (value == null) return
            val s = acc.sensors.getOrPut(key) { RunningStats() }
            s.add(value)
        }

        track("rpm", frame.rpm)
        track("engine_load", frame.engineLoad)
        track("throttle", frame.throttlePos)
        track("stft_bank1", frame.fuelTrim)
        track("ltft_bank1", frame.ltftBank1)
        track("stft_bank2", frame.stftBank2)
        track("ltft_bank2", frame.ltftBank2)
        track("o2_voltage", frame.o2Voltage)
        track("maf", frame.mafRate)
        track("timing_advance", frame.timingAdvance)
        track("coolant_temp", frame.coolantTemp)
        track("intake_temp", frame.intakeTemp)
        track("map_kpa", frame.fuelPressure)
        track("speed", frame.speed)
    }

    fun snapshot(): List<OperatingStateWindow> {
        return byState.entries
            .sortedByDescending { it.value.frameCount }
            .map { (state, acc) ->
                OperatingStateWindow(
                    state = state,
                    observedCount = acc.enterEventCount,
                    frameCount = acc.frameCount,
                    sensors = acc.sensors
                        .mapNotNull { (k, s) -> s.toSensorStats()?.let { k to it } }
                        .toMap(),
                )
            }
    }

    fun reset() {
        byState.clear()
        lastState = null
    }
}
