package com.fullthrottlediag.app.core.diagnostics

import com.fullthrottlediag.app.core.bt.ObdFrame

enum class AlertSeverity { INFO, WARNING, CRITICAL }

data class DiagnosticAlert(
    val id: String,
    val severity: AlertSeverity,
    val title: String,
    val message: String,
    val relatedPids: List<String>,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Stateless deterministic rule evaluator. Feed it the current frame plus a
 * rolling window of recent frames; it returns any triggered alerts.
 *
 * Rules are based on standard OEM diagnostic thresholds.
 */
object DiagnosticRuleEngine {

    private const val STFT_HIGH_THRESHOLD = 15.0
    private const val STFT_LOW_THRESHOLD = -15.0
    private const val STFT_SUSTAINED_FRAMES = 8
    private const val COOLANT_OVERHEAT_C = 110.0
    private const val O2_STUCK_VARIATION = 0.1
    private const val O2_STUCK_MIN_FRAMES = 25
    private const val LOW_VOLTAGE_THRESHOLD = 11.5
    private const val HIGH_RPM_THRESHOLD = 6500.0

    fun evaluate(current: ObdFrame, window: List<ObdFrame>): List<DiagnosticAlert> {
        val alerts = mutableListOf<DiagnosticAlert>()

        checkFuelTrimHigh(current, window)?.let { alerts.add(it) }
        checkFuelTrimLow(current, window)?.let { alerts.add(it) }
        checkOverheat(current)?.let { alerts.add(it) }
        checkO2Stuck(window)?.let { alerts.add(it) }
        checkLowVoltage(current)?.let { alerts.add(it) }
        checkHighRpm(current)?.let { alerts.add(it) }

        return alerts
    }

    private fun checkFuelTrimHigh(current: ObdFrame, window: List<ObdFrame>): DiagnosticAlert? {
        val recent = window.takeLast(STFT_SUSTAINED_FRAMES)
        if (recent.size < STFT_SUSTAINED_FRAMES) return null
        val allHigh = recent.all { (it.fuelTrim ?: 0.0) > STFT_HIGH_THRESHOLD }
        if (!allHigh) return null
        return DiagnosticAlert(
            id = "stft_high",
            severity = AlertSeverity.WARNING,
            title = "Fuel trim high",
            message = "Short-term fuel trim sustained above +${STFT_HIGH_THRESHOLD.toInt()}% — possible lean condition (vacuum leak or fuel delivery issue).",
            relatedPids = listOf("fuelTrim", "mafRate"),
        )
    }

    private fun checkFuelTrimLow(current: ObdFrame, window: List<ObdFrame>): DiagnosticAlert? {
        val recent = window.takeLast(STFT_SUSTAINED_FRAMES)
        if (recent.size < STFT_SUSTAINED_FRAMES) return null
        val allLow = recent.all { (it.fuelTrim ?: 0.0) < STFT_LOW_THRESHOLD }
        if (!allLow) return null
        return DiagnosticAlert(
            id = "stft_low",
            severity = AlertSeverity.WARNING,
            title = "Fuel trim low",
            message = "Short-term fuel trim sustained below ${STFT_LOW_THRESHOLD.toInt()}% — possible rich condition (leaking injector or fuel pressure regulator).",
            relatedPids = listOf("fuelTrim", "mafRate"),
        )
    }

    private fun checkOverheat(current: ObdFrame): DiagnosticAlert? {
        val temp = current.coolantTemp ?: return null
        if (temp < COOLANT_OVERHEAT_C) return null
        return DiagnosticAlert(
            id = "overheat",
            severity = AlertSeverity.CRITICAL,
            title = "Engine overheating",
            message = "Coolant temperature ${temp.toInt()}°C exceeds safe threshold. Stop driving and let the engine cool.",
            relatedPids = listOf("coolantTemp"),
        )
    }

    private fun checkO2Stuck(window: List<ObdFrame>): DiagnosticAlert? {
        val o2Values = window.takeLast(O2_STUCK_MIN_FRAMES).mapNotNull { it.o2Voltage }
        if (o2Values.size < O2_STUCK_MIN_FRAMES) return null
        val range = (o2Values.max() - o2Values.min())
        if (range >= O2_STUCK_VARIATION) return null
        return DiagnosticAlert(
            id = "o2_stuck",
            severity = AlertSeverity.WARNING,
            title = "O2 sensor may be lazy",
            message = "O2 voltage variation < ${O2_STUCK_VARIATION}V over the last ${O2_STUCK_MIN_FRAMES} samples — sensor may be failing or stuck.",
            relatedPids = listOf("o2Voltage"),
        )
    }

    private fun checkLowVoltage(current: ObdFrame): DiagnosticAlert? {
        val v = current.voltage ?: return null
        if (v >= LOW_VOLTAGE_THRESHOLD) return null
        return DiagnosticAlert(
            id = "low_voltage",
            severity = AlertSeverity.WARNING,
            title = "Low system voltage",
            message = "Module voltage ${v}V is below ${LOW_VOLTAGE_THRESHOLD}V — check alternator and battery.",
            relatedPids = listOf("voltage"),
        )
    }

    private fun checkHighRpm(current: ObdFrame): DiagnosticAlert? {
        val rpm = current.rpm ?: return null
        if (rpm < HIGH_RPM_THRESHOLD) return null
        return DiagnosticAlert(
            id = "high_rpm",
            severity = AlertSeverity.INFO,
            title = "High RPM",
            message = "Engine at ${rpm.toInt()} RPM — verify intended under load or possible stuck throttle.",
            relatedPids = listOf("rpm"),
        )
    }
}
