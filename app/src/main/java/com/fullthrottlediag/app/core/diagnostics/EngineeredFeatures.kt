package com.fullthrottlediag.app.core.diagnostics

import com.fullthrottlediag.app.core.bt.ObdFrame
import kotlin.math.abs
import kotlin.math.sqrt

data class DiagnosticFeatureSet(
    val totalTrimBank1: Double?,
    val totalTrimBank2: Double?,
    val trimDeltaIdleVsCruise: Double?,
    val mafPerLiter: Double?,
    val coolantWarmupSlope: Double?,
    val o2SwitchRatePerMin: Double?,
    val voltageSagUnderLoad: Double?,
    val rpmStabilityIndex: Double?,
    val loadAtWarmIdle: Double?,
    val operatingStateCounts: Map<String, Int>,
)

object EngineeredFeaturesCalculator {

    private const val O2_CROSS_THRESHOLD = 0.45

    fun compute(
        window: List<ObdFrame>,
        operatingStates: List<String>,
        engineDisplacementL: Double? = null,
    ): DiagnosticFeatureSet {
        val totalTrimB1 = computeTotalTrimBank1(window)
        val totalTrimB2 = computeTotalTrimBank2(window)
        val trimDelta = computeTrimDeltaIdleVsCruise(window, operatingStates)
        val mafPerL = computeMafPerLiter(window, operatingStates, engineDisplacementL)
        val warmupSlope = computeCoolantWarmupSlope(window)
        val o2Rate = computeO2SwitchRate(window)
        val voltSag = computeVoltageSag(window, operatingStates)
        val rpmStability = computeRpmStability(window, operatingStates)
        val idleLoad = computeLoadAtWarmIdle(window, operatingStates)
        val stateCounts = operatingStates.groupingBy { it }.eachCount()

        return DiagnosticFeatureSet(
            totalTrimBank1 = totalTrimB1,
            totalTrimBank2 = totalTrimB2,
            trimDeltaIdleVsCruise = trimDelta,
            mafPerLiter = mafPerL,
            coolantWarmupSlope = warmupSlope,
            o2SwitchRatePerMin = o2Rate,
            voltageSagUnderLoad = voltSag,
            rpmStabilityIndex = rpmStability,
            loadAtWarmIdle = idleLoad,
            operatingStateCounts = stateCounts,
        )
    }

    private fun computeTotalTrimBank1(window: List<ObdFrame>): Double? {
        val stft = window.mapNotNull { it.fuelTrim }
        val ltft = window.mapNotNull { it.ltftBank1 }
        if (stft.isEmpty()) return null
        val avgStft = stft.average()
        val avgLtft = if (ltft.isNotEmpty()) ltft.average() else 0.0
        return avgStft + avgLtft
    }

    private fun computeTotalTrimBank2(window: List<ObdFrame>): Double? {
        val stft = window.mapNotNull { it.stftBank2 }
        val ltft = window.mapNotNull { it.ltftBank2 }
        if (stft.isEmpty() && ltft.isEmpty()) return null
        val avgStft = if (stft.isNotEmpty()) stft.average() else 0.0
        val avgLtft = if (ltft.isNotEmpty()) ltft.average() else 0.0
        return avgStft + avgLtft
    }

    private fun computeTrimDeltaIdleVsCruise(
        window: List<ObdFrame>,
        operatingStates: List<String>,
    ): Double? {
        if (window.size != operatingStates.size) return null
        val idleTrims = mutableListOf<Double>()
        val loadTrims = mutableListOf<Double>()
        for (i in window.indices) {
            val stft = window[i].fuelTrim ?: continue
            val ltft = window[i].ltftBank1 ?: 0.0
            val total = stft + ltft
            when (operatingStates[i]) {
                OperatingStateClassifier.WARM_IDLE -> idleTrims.add(total)
                OperatingStateClassifier.PARTIAL_LOAD,
                OperatingStateClassifier.CRUISE -> loadTrims.add(total)
            }
        }
        if (idleTrims.size < 3 || loadTrims.size < 3) return null
        return idleTrims.average() - loadTrims.average()
    }

    private fun computeMafPerLiter(
        window: List<ObdFrame>,
        operatingStates: List<String>,
        displacementL: Double?,
    ): Double? {
        val disp = displacementL ?: return null
        if (disp <= 0) return null
        if (window.size != operatingStates.size) return null
        val idleMaf = mutableListOf<Double>()
        for (i in window.indices) {
            if (operatingStates[i] == OperatingStateClassifier.WARM_IDLE) {
                window[i].mafRate?.let { idleMaf.add(it) }
            }
        }
        if (idleMaf.size < 3) return null
        return idleMaf.average() / disp
    }

    private fun computeCoolantWarmupSlope(window: List<ObdFrame>): Double? {
        val temps = window.mapNotNull { f -> f.coolantTemp?.let { f.timestamp to it } }
        if (temps.size < 5) return null
        val first = temps.first()
        val last = temps.last()
        val elapsedMin = (last.first - first.first) / 60_000.0
        if (elapsedMin < 0.5) return null
        return (last.second - first.second) / elapsedMin
    }

    private fun computeO2SwitchRate(window: List<ObdFrame>): Double? {
        val o2 = window.mapNotNull { f -> f.o2Voltage?.let { f.timestamp to it } }
        if (o2.size < 10) return null
        var crossings = 0
        for (i in 1 until o2.size) {
            val prev = o2[i - 1].second
            val curr = o2[i].second
            if ((prev < O2_CROSS_THRESHOLD && curr >= O2_CROSS_THRESHOLD) ||
                (prev >= O2_CROSS_THRESHOLD && curr < O2_CROSS_THRESHOLD)
            ) {
                crossings++
            }
        }
        val durationMin = (o2.last().first - o2.first().first) / 60_000.0
        if (durationMin < 0.1) return null
        return crossings / durationMin
    }

    private fun computeVoltageSag(
        window: List<ObdFrame>,
        operatingStates: List<String>,
    ): Double? {
        if (window.size != operatingStates.size) return null
        val idleV = mutableListOf<Double>()
        val loadV = mutableListOf<Double>()
        for (i in window.indices) {
            val v = window[i].voltage ?: continue
            when (operatingStates[i]) {
                OperatingStateClassifier.WARM_IDLE -> idleV.add(v)
                OperatingStateClassifier.PARTIAL_LOAD -> loadV.add(v)
            }
        }
        if (idleV.size < 3 || loadV.size < 3) return null
        return idleV.average() - loadV.average()
    }

    private fun computeRpmStability(
        window: List<ObdFrame>,
        operatingStates: List<String>,
    ): Double? {
        if (window.size != operatingStates.size) return null
        val idleRpms = mutableListOf<Double>()
        for (i in window.indices) {
            if (operatingStates[i] == OperatingStateClassifier.WARM_IDLE) {
                window[i].rpm?.let { idleRpms.add(it) }
            }
        }
        if (idleRpms.size < 5) return null
        val mean = idleRpms.average()
        val variance = idleRpms.sumOf { (it - mean) * (it - mean) } / idleRpms.size
        return sqrt(variance)
    }

    private fun computeLoadAtWarmIdle(
        window: List<ObdFrame>,
        operatingStates: List<String>,
    ): Double? {
        if (window.size != operatingStates.size) return null
        val loads = mutableListOf<Double>()
        for (i in window.indices) {
            if (operatingStates[i] == OperatingStateClassifier.WARM_IDLE) {
                window[i].engineLoad?.let { loads.add(it) }
            }
        }
        if (loads.size < 3) return null
        return loads.average()
    }
}
