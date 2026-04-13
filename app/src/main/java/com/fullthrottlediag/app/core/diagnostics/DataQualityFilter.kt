package com.fullthrottlediag.app.core.diagnostics

import com.fullthrottlediag.app.core.bt.ObdFrame

/**
 * Validates each OBD frame for plausibility, detects stale sensors, and scores
 * data completeness. Runs on-device before data is sent to the backend or AI.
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
    private const val EXPECTED_PID_COUNT = 11

    private data class Bounds(val min: Double, val max: Double)

    private val plausibilityBounds = mapOf(
        "rpm" to Bounds(0.0, 15_000.0),
        "speed" to Bounds(0.0, 300.0),
        "coolantTemp" to Bounds(-40.0, 180.0),
        "intakeTemp" to Bounds(-40.0, 120.0),
        "throttlePos" to Bounds(0.0, 100.0),
        "mafRate" to Bounds(0.0, 700.0),
        "o2Voltage" to Bounds(0.0, 2.0),
        "fuelTrim" to Bounds(-50.0, 50.0),
        "engineLoad" to Bounds(0.0, 100.0),
        "fuelPressure" to Bounds(0.0, 800.0),
        "voltage" to Bounds(0.0, 20.0),
    )

    fun evaluate(current: ObdFrame, window: List<ObdFrame>): QualityResult {
        val implausible = mutableListOf<String>()
        val stale = mutableListOf<String>()
        var presentCount = 0

        val pidValues = mapOf(
            "rpm" to current.rpm,
            "speed" to current.speed,
            "coolantTemp" to current.coolantTemp,
            "intakeTemp" to current.intakeTemp,
            "throttlePos" to current.throttlePos,
            "mafRate" to current.mafRate,
            "o2Voltage" to current.o2Voltage,
            "fuelTrim" to current.fuelTrim,
            "engineLoad" to current.engineLoad,
            "fuelPressure" to current.fuelPressure,
            "voltage" to current.voltage,
        )

        for ((name, value) in pidValues) {
            if (value == null) continue
            presentCount++
            val bounds = plausibilityBounds[name] ?: continue
            if (value < bounds.min || value > bounds.max) {
                implausible.add(name)
            }
        }

        if (window.size >= STALE_THRESHOLD) {
            val tail = window.takeLast(STALE_THRESHOLD)
            for ((name, currentVal) in pidValues) {
                if (currentVal == null) continue
                val extractor = pidExtractor(name)
                val allSame = tail.all { frame ->
                    val v = extractor(frame)
                    v != null && v == currentVal
                }
                if (allSame) stale.add(name)
            }
        }

        val completeness = if (EXPECTED_PID_COUNT > 0) {
            presentCount.toDouble() / EXPECTED_PID_COUNT
        } else 0.0

        val penaltyStale = stale.size * 0.05
        val penaltyImplausible = implausible.size * 0.1
        val score = (completeness - penaltyStale - penaltyImplausible).coerceIn(0.0, 1.0)

        return QualityResult(
            score = score,
            staleSensors = stale,
            implausibleFields = implausible,
            presentPidCount = presentCount,
            expectedPidCount = EXPECTED_PID_COUNT,
        )
    }

    private fun pidExtractor(name: String): (ObdFrame) -> Double? = when (name) {
        "rpm" -> { f -> f.rpm }
        "speed" -> { f -> f.speed }
        "coolantTemp" -> { f -> f.coolantTemp }
        "intakeTemp" -> { f -> f.intakeTemp }
        "throttlePos" -> { f -> f.throttlePos }
        "mafRate" -> { f -> f.mafRate }
        "o2Voltage" -> { f -> f.o2Voltage }
        "fuelTrim" -> { f -> f.fuelTrim }
        "engineLoad" -> { f -> f.engineLoad }
        "fuelPressure" -> { f -> f.fuelPressure }
        "voltage" -> { f -> f.voltage }
        else -> { _ -> null }
    }
}
