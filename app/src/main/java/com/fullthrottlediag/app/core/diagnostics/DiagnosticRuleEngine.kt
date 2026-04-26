package com.fullthrottlediag.app.core.diagnostics

import com.fullthrottlediag.app.core.bt.ObdFrame
import kotlin.math.abs
import kotlin.math.sqrt

enum class AlertSeverity { INFO, WARNING, CRITICAL }

data class DiagnosticAlert(
    val id: String,
    val severity: AlertSeverity,
    val title: String,
    val message: String,
    val relatedPids: List<String>,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class DiagnosticFact(
    val id: String,
    val category: String,
    val statement: String,
    val severity: AlertSeverity,
    val supportingData: Map<String, String>,
    val operatingState: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

object DiagnosticRuleEngine {

    private const val STFT_HIGH_THRESHOLD = 15.0
    private const val STFT_LOW_THRESHOLD = -15.0
    private const val STFT_SUSTAINED_FRAMES = 8
    private const val TOTAL_TRIM_HIGH = 20.0
    private const val TOTAL_TRIM_MODERATE = 15.0
    private const val TOTAL_TRIM_RICH = -15.0
    private const val COOLANT_OVERHEAT_C = 110.0
    private const val O2_STUCK_VARIATION = 0.1
    private const val O2_STUCK_MIN_FRAMES = 25
    private const val O2_HIGH_V = 0.7
    private const val O2_LOW_V = 0.2
    private const val O2_SLOW_SWITCH_PER_MIN = 4.0
    private const val LOW_VOLTAGE_THRESHOLD = 11.5
    private const val ALT_LOW_THRESHOLD = 13.2
    private const val HIGH_RPM_THRESHOLD = 6500.0
    private const val RPM_INSTABILITY_THRESHOLD = 60.0
    private const val THERMOSTAT_STUCK_TEMP = 75.0
    private const val THERMOSTAT_MIN_FRAMES = 30
    private const val WARMUP_SLOPE_LOW = 3.0
    private const val VOLTAGE_SAG_HIGH = 0.8
    private const val MAF_PER_LITER_LOW = 0.5
    private const val HIGH_LOAD_IDLE = 45.0
    private const val IDLE_TPS_MAX = 5.0

    fun evaluate(
        current: ObdFrame,
        window: List<ObdFrame>,
        features: DiagnosticFeatureSet? = null,
        operatingState: String = OperatingStateClassifier.UNKNOWN,
    ): Pair<List<DiagnosticAlert>, List<DiagnosticFact>> {
        val alerts = mutableListOf<DiagnosticAlert>()
        val facts = mutableListOf<DiagnosticFact>()

        // --- Lean/Rich fuel trim rules ---
        checkFuelTrimHigh(current, window)?.let { alerts.add(it) }
        checkFuelTrimLow(current, window)?.let { alerts.add(it) }

        checkTotalTrimHighIdle(current, window, operatingState, features)?.let { (a, f) ->
            alerts.add(a); facts.add(f)
        }
        checkTrimImprovesOffIdle(features, operatingState)?.let { facts.add(it) }
        checkTrimSameAcrossLoads(features, operatingState)?.let { facts.add(it) }
        checkRichTrimHigh(features, operatingState)?.let { (a, f) ->
            alerts.add(a); facts.add(f)
        }
        checkB2LeanOnly(features, operatingState)?.let { facts.add(it) }

        // --- O2 pattern rules ---
        checkO2StuckHigh(window, operatingState)?.let { (a, f) ->
            alerts.add(a); facts.add(f)
        }
        checkO2StuckLow(window, operatingState)?.let { (a, f) ->
            alerts.add(a); facts.add(f)
        }
        checkO2Lazy(features, operatingState)?.let { (a, f) ->
            alerts.add(a); facts.add(f)
        }
        checkO2FastSwitching(features, operatingState)?.let { facts.add(it) }

        // --- Misfire indicators ---
        checkRpmInstabilityIdle(features, operatingState)?.let { (a, f) ->
            alerts.add(a); facts.add(f)
        }

        // --- Catalyst ---
        checkUpstreamO2StuckNotCatalyst(window, current, operatingState)?.let { facts.add(it) }

        // --- Cooling ---
        checkOverheat(current)?.let { alerts.add(it) }
        checkThermostatStuckOpen(window, operatingState)?.let { (a, f) ->
            alerts.add(a); facts.add(f)
        }
        checkCoolantDeltaLow(features, operatingState)?.let { facts.add(it) }

        // --- Charging ---
        checkLowVoltage(current)?.let { alerts.add(it) }
        checkAlternatorLow(window, operatingState)?.let { (a, f) ->
            alerts.add(a); facts.add(f)
        }
        checkVoltageSagHigh(features, operatingState)?.let { facts.add(it) }

        // --- MAF ---
        checkMafLowForDisplacement(features, operatingState)?.let { (a, f) ->
            alerts.add(a); facts.add(f)
        }

        // --- Load anomaly ---
        checkHighLoadAtIdle(current, operatingState)?.let { (a, f) ->
            alerts.add(a); facts.add(f)
        }

        // --- EVAP (data-limited) ---
        checkEvapLimitedData(current, operatingState)?.let { facts.add(it) }

        // --- High RPM ---
        checkHighRpm(current)?.let { alerts.add(it) }

        return Pair(alerts, facts)
    }

    // ── Original 6 rules (slightly updated) ────────────────────────────

    private fun checkFuelTrimHigh(current: ObdFrame, window: List<ObdFrame>): DiagnosticAlert? {
        val recent = window.takeLast(STFT_SUSTAINED_FRAMES)
        if (recent.size < STFT_SUSTAINED_FRAMES) return null
        val allHigh = recent.all { (it.fuelTrim ?: 0.0) > STFT_HIGH_THRESHOLD }
        if (!allHigh) return null
        return DiagnosticAlert(
            id = "stft_high", severity = AlertSeverity.WARNING,
            title = "Fuel trim high",
            message = "STFT sustained above +${STFT_HIGH_THRESHOLD.toInt()}% — possible lean condition.",
            relatedPids = listOf("fuelTrim", "mafRate"),
        )
    }

    private fun checkFuelTrimLow(current: ObdFrame, window: List<ObdFrame>): DiagnosticAlert? {
        val recent = window.takeLast(STFT_SUSTAINED_FRAMES)
        if (recent.size < STFT_SUSTAINED_FRAMES) return null
        val allLow = recent.all { (it.fuelTrim ?: 0.0) < STFT_LOW_THRESHOLD }
        if (!allLow) return null
        return DiagnosticAlert(
            id = "stft_low", severity = AlertSeverity.WARNING,
            title = "Fuel trim low",
            message = "STFT sustained below ${STFT_LOW_THRESHOLD.toInt()}% — possible rich condition.",
            relatedPids = listOf("fuelTrim", "mafRate"),
        )
    }

    private fun checkOverheat(current: ObdFrame): DiagnosticAlert? {
        val temp = current.coolantTemp ?: return null
        if (temp < COOLANT_OVERHEAT_C) return null
        return DiagnosticAlert(
            id = "overheat", severity = AlertSeverity.CRITICAL,
            title = "Engine overheating",
            message = "Coolant ${temp.toInt()}°C exceeds safe threshold.",
            relatedPids = listOf("coolantTemp"),
        )
    }

    private fun checkLowVoltage(current: ObdFrame): DiagnosticAlert? {
        val v = current.voltage ?: return null
        if (v >= LOW_VOLTAGE_THRESHOLD) return null
        return DiagnosticAlert(
            id = "low_voltage", severity = AlertSeverity.WARNING,
            title = "Low system voltage",
            message = "Module voltage ${v}V below ${LOW_VOLTAGE_THRESHOLD}V.",
            relatedPids = listOf("voltage"),
        )
    }

    private fun checkHighRpm(current: ObdFrame): DiagnosticAlert? {
        val rpm = current.rpm ?: return null
        if (rpm < HIGH_RPM_THRESHOLD) return null
        return DiagnosticAlert(
            id = "high_rpm", severity = AlertSeverity.INFO,
            title = "High RPM",
            message = "Engine at ${rpm.toInt()} RPM.",
            relatedPids = listOf("rpm"),
        )
    }

    // ── New lean/rich with LTFT ────────────────────────────────────────

    private fun checkTotalTrimHighIdle(
        current: ObdFrame, window: List<ObdFrame>,
        opState: String, features: DiagnosticFeatureSet?,
    ): Pair<DiagnosticAlert, DiagnosticFact>? {
        if (opState != OperatingStateClassifier.WARM_IDLE) return null
        val totalTrim = features?.totalTrimBank1 ?: return null
        if (totalTrim <= TOTAL_TRIM_HIGH) return null
        val recent = window.takeLast(STFT_SUSTAINED_FRAMES)
        if (recent.size < STFT_SUSTAINED_FRAMES) return null
        val stft = current.fuelTrim ?: 0.0
        val ltft = current.ltftBank1 ?: 0.0
        val alert = DiagnosticAlert(
            id = "total_trim_high_idle", severity = AlertSeverity.WARNING,
            title = "Total fuel trim high at idle",
            message = "STFT+LTFT B1 = ${String.format("%.1f", totalTrim)}% at warm idle.",
            relatedPids = listOf("fuelTrim", "ltftBank1"),
        )
        val fact = DiagnosticFact(
            id = "total_trim_high_idle", category = "fuel_trim",
            statement = "Bank 1 total fuel trim +${String.format("%.0f", totalTrim)}% at warm idle (STFT ${String.format("%+.0f", stft)}%, LTFT ${String.format("%+.0f", ltft)}%)",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("totalTrim" to "$totalTrim", "stft" to "$stft", "ltft" to "$ltft"),
            operatingState = opState,
        )
        return Pair(alert, fact)
    }

    private fun checkTrimImprovesOffIdle(
        features: DiagnosticFeatureSet?, opState: String,
    ): DiagnosticFact? {
        val totalTrim = features?.totalTrimBank1 ?: return null
        val delta = features.trimDeltaIdleVsCruise ?: return null
        if (totalTrim <= TOTAL_TRIM_MODERATE || delta <= 7.0) return null
        return DiagnosticFact(
            id = "trim_improves_off_idle", category = "fuel_trim",
            statement = "Trim improves to ${String.format("%+.0f", totalTrim - delta)}% off-idle — vacuum/intake leak pattern",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("totalTrim" to "$totalTrim", "delta" to "$delta"),
            operatingState = opState,
        )
    }

    private fun checkTrimSameAcrossLoads(
        features: DiagnosticFeatureSet?, opState: String,
    ): DiagnosticFact? {
        val totalTrim = features?.totalTrimBank1 ?: return null
        val delta = features.trimDeltaIdleVsCruise ?: return null
        if (totalTrim <= TOTAL_TRIM_MODERATE || abs(delta) > 5.0) return null
        return DiagnosticFact(
            id = "trim_same_across_loads", category = "fuel_trim",
            statement = "Total trim +${String.format("%.0f", totalTrim)}% across both idle and load — fuel delivery or MAF offset",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("totalTrim" to "$totalTrim", "delta" to "$delta"),
            operatingState = opState,
        )
    }

    private fun checkRichTrimHigh(
        features: DiagnosticFeatureSet?, opState: String,
    ): Pair<DiagnosticAlert, DiagnosticFact>? {
        if (opState != OperatingStateClassifier.WARM_IDLE) return null
        val totalTrim = features?.totalTrimBank1 ?: return null
        if (totalTrim >= TOTAL_TRIM_RICH) return null
        val alert = DiagnosticAlert(
            id = "rich_trim_high", severity = AlertSeverity.WARNING,
            title = "Rich condition at idle",
            message = "Total trim B1 = ${String.format("%.1f", totalTrim)}% (rich).",
            relatedPids = listOf("fuelTrim", "ltftBank1"),
        )
        val fact = DiagnosticFact(
            id = "rich_trim_high", category = "fuel_trim",
            statement = "Rich condition: total trim B1 ${String.format("%+.0f", totalTrim)}% at warm idle",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("totalTrim" to "$totalTrim"),
            operatingState = opState,
        )
        return Pair(alert, fact)
    }

    private fun checkB2LeanOnly(
        features: DiagnosticFeatureSet?, opState: String,
    ): DiagnosticFact? {
        val b1 = features?.totalTrimBank1 ?: return null
        val b2 = features.totalTrimBank2 ?: return null
        if (b2 <= TOTAL_TRIM_MODERATE || b1 > 10.0) return null
        return DiagnosticFact(
            id = "b2_lean_only", category = "fuel_trim",
            statement = "Bank 2 lean (+${String.format("%.0f", b2)}%) while Bank 1 normal (${String.format("%+.0f", b1)}%) — B2-specific issue",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("b1" to "$b1", "b2" to "$b2"),
            operatingState = opState,
        )
    }

    // ── O2 pattern rules ───────────────────────────────────────────────

    private fun checkO2StuckHigh(
        window: List<ObdFrame>, opState: String,
    ): Pair<DiagnosticAlert, DiagnosticFact>? {
        val o2Values = window.takeLast(O2_STUCK_MIN_FRAMES).mapNotNull { it.o2Voltage }
        if (o2Values.size < O2_STUCK_MIN_FRAMES) return null
        if (o2Values.any { it < O2_HIGH_V }) return null
        val alert = DiagnosticAlert(
            id = "o2_stuck_high", severity = AlertSeverity.WARNING,
            title = "O2 stuck high",
            message = "O2 > ${O2_HIGH_V}V for $O2_STUCK_MIN_FRAMES+ frames — rich bias or failed sensor.",
            relatedPids = listOf("o2Voltage"),
        )
        val fact = DiagnosticFact(
            id = "o2_stuck_high", category = "o2",
            statement = "O2 B1S1 stuck above ${O2_HIGH_V}V for $O2_STUCK_MIN_FRAMES+ frames (rich bias / failed sensor)",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("avgO2" to String.format("%.2f", o2Values.average())),
            operatingState = opState,
        )
        return Pair(alert, fact)
    }

    private fun checkO2StuckLow(
        window: List<ObdFrame>, opState: String,
    ): Pair<DiagnosticAlert, DiagnosticFact>? {
        val o2Values = window.takeLast(O2_STUCK_MIN_FRAMES).mapNotNull { it.o2Voltage }
        if (o2Values.size < O2_STUCK_MIN_FRAMES) return null
        if (o2Values.any { it > O2_LOW_V }) return null
        val alert = DiagnosticAlert(
            id = "o2_stuck_low", severity = AlertSeverity.WARNING,
            title = "O2 stuck low",
            message = "O2 < ${O2_LOW_V}V for $O2_STUCK_MIN_FRAMES+ frames — lean bias or open circuit.",
            relatedPids = listOf("o2Voltage"),
        )
        val fact = DiagnosticFact(
            id = "o2_stuck_low", category = "o2",
            statement = "O2 B1S1 stuck below ${O2_LOW_V}V for $O2_STUCK_MIN_FRAMES+ frames (lean bias / open circuit)",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("avgO2" to String.format("%.2f", o2Values.average())),
            operatingState = opState,
        )
        return Pair(alert, fact)
    }

    private fun checkO2Lazy(
        features: DiagnosticFeatureSet?, opState: String,
    ): Pair<DiagnosticAlert, DiagnosticFact>? {
        val rate = features?.o2SwitchRatePerMin ?: return null
        if (rate >= O2_SLOW_SWITCH_PER_MIN) return null
        val alert = DiagnosticAlert(
            id = "o2_lazy", severity = AlertSeverity.WARNING,
            title = "O2 sensor lazy",
            message = "O2 switching ${String.format("%.1f", rate)}/min (expected >$O2_SLOW_SWITCH_PER_MIN).",
            relatedPids = listOf("o2Voltage"),
        )
        val fact = DiagnosticFact(
            id = "o2_lazy", category = "o2",
            statement = "O2 switch rate ${String.format("%.1f", rate)}/min — slow/degraded sensor",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("switchRate" to "$rate"),
            operatingState = opState,
        )
        return Pair(alert, fact)
    }

    private fun checkO2FastSwitching(
        features: DiagnosticFeatureSet?, opState: String,
    ): DiagnosticFact? {
        val rate = features?.o2SwitchRatePerMin ?: return null
        if (rate < O2_SLOW_SWITCH_PER_MIN) return null
        return DiagnosticFact(
            id = "o2_fast_switching", category = "o2",
            statement = "O2 B1S1 switching normally at ${String.format("%.1f", rate)}/min — sensor is good",
            severity = AlertSeverity.INFO,
            supportingData = mapOf("switchRate" to "$rate"),
            operatingState = opState,
        )
    }

    // ── Misfire ─────────────────────────────────────────────────────────

    private fun checkRpmInstabilityIdle(
        features: DiagnosticFeatureSet?, opState: String,
    ): Pair<DiagnosticAlert, DiagnosticFact>? {
        if (opState != OperatingStateClassifier.WARM_IDLE) return null
        val idx = features?.rpmStabilityIndex ?: return null
        if (idx < RPM_INSTABILITY_THRESHOLD) return null
        val alert = DiagnosticAlert(
            id = "rpm_instability_idle", severity = AlertSeverity.WARNING,
            title = "Rough idle detected",
            message = "RPM stddev ${String.format("%.0f", idx)} at warm idle — possible misfire.",
            relatedPids = listOf("rpm"),
        )
        val fact = DiagnosticFact(
            id = "rpm_instability_idle", category = "misfire",
            statement = "RPM instability index ${String.format("%.0f", idx)} at warm idle (rough idle / misfire indicator)",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("rpmStdDev" to "$idx"),
            operatingState = opState,
        )
        return Pair(alert, fact)
    }

    // ── Catalyst ────────────────────────────────────────────────────────

    private fun checkUpstreamO2StuckNotCatalyst(
        window: List<ObdFrame>, current: ObdFrame, opState: String,
    ): DiagnosticFact? {
        val o2Values = window.takeLast(O2_STUCK_MIN_FRAMES).mapNotNull { it.o2Voltage }
        if (o2Values.size < O2_STUCK_MIN_FRAMES) return null
        val range = o2Values.max() - o2Values.min()
        if (range >= O2_STUCK_VARIATION) return null
        val hasCatCode = current.dtcCodes.any { it.startsWith("P0420") || it.startsWith("P0430") }
        if (!hasCatCode) return null
        return DiagnosticFact(
            id = "upstream_o2_stuck_not_catalyst", category = "o2",
            statement = "O2 stuck (range ${String.format("%.2f", range)}V) with P0420/P0430 present — O2 sensor may be causing false catalyst code",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("o2Range" to "$range", "dtcCodes" to current.dtcCodes.joinToString()),
            operatingState = opState,
        )
    }

    // ── Cooling ─────────────────────────────────────────────────────────

    private fun checkThermostatStuckOpen(
        window: List<ObdFrame>, opState: String,
    ): Pair<DiagnosticAlert, DiagnosticFact>? {
        if (window.size < THERMOSTAT_MIN_FRAMES) return null
        val elapsedMin = (window.last().timestamp - window.first().timestamp) / 60_000.0
        if (elapsedMin < 10.0) return null
        val partialCount = window.count { f ->
            val rpm = f.rpm ?: 0.0
            val spd = f.speed ?: 0.0
            rpm > 1000 && spd > 5
        }
        if (partialCount < 10) return null
        val lastCoolant = window.last().coolantTemp ?: return null
        if (lastCoolant >= THERMOSTAT_STUCK_TEMP) return null
        val alert = DiagnosticAlert(
            id = "thermostat_stuck_open", severity = AlertSeverity.WARNING,
            title = "Thermostat may be stuck open",
            message = "Coolant ${lastCoolant.toInt()}°C after ${String.format("%.0f", elapsedMin)} min of driving.",
            relatedPids = listOf("coolantTemp"),
        )
        val fact = DiagnosticFact(
            id = "thermostat_stuck_open", category = "cooling",
            statement = "Coolant only ${lastCoolant.toInt()}°C after ${String.format("%.0f", elapsedMin)} min with load frames — thermostat stuck open",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("coolant" to "$lastCoolant", "minutes" to "$elapsedMin"),
            operatingState = opState,
        )
        return Pair(alert, fact)
    }

    private fun checkCoolantDeltaLow(
        features: DiagnosticFeatureSet?, opState: String,
    ): DiagnosticFact? {
        val slope = features?.coolantWarmupSlope ?: return null
        if (slope >= WARMUP_SLOPE_LOW || slope < 0) return null
        return DiagnosticFact(
            id = "coolant_delta_low", category = "cooling",
            statement = "Coolant warm-up slope ${String.format("%.1f", slope)}°C/min — slow warm-up (thermostat concern)",
            severity = AlertSeverity.INFO,
            supportingData = mapOf("slope" to "$slope"),
            operatingState = opState,
        )
    }

    // ── Charging ────────────────────────────────────────────────────────

    private fun checkAlternatorLow(
        window: List<ObdFrame>, opState: String,
    ): Pair<DiagnosticAlert, DiagnosticFact>? {
        val recent = window.takeLast(5)
        if (recent.size < 5) return null
        val aboveIdle = recent.filter { (it.rpm ?: 0.0) > 1500.0 }
        if (aboveIdle.size < 5) return null
        val voltages = aboveIdle.mapNotNull { it.voltage }
        if (voltages.isEmpty()) return null
        val avgV = voltages.average()
        if (avgV >= ALT_LOW_THRESHOLD) return null
        val alert = DiagnosticAlert(
            id = "alternator_low", severity = AlertSeverity.WARNING,
            title = "Alternator output low",
            message = "Avg ${String.format("%.1f", avgV)}V at RPM > 1500 (expected > $ALT_LOW_THRESHOLD).",
            relatedPids = listOf("voltage", "rpm"),
        )
        val fact = DiagnosticFact(
            id = "alternator_low", category = "charging",
            statement = "Alternator output ${String.format("%.1f", avgV)}V at RPM > 1500 — below ${ALT_LOW_THRESHOLD}V threshold",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("avgVoltage" to "$avgV"),
            operatingState = opState,
        )
        return Pair(alert, fact)
    }

    private fun checkVoltageSagHigh(
        features: DiagnosticFeatureSet?, opState: String,
    ): DiagnosticFact? {
        val sag = features?.voltageSagUnderLoad ?: return null
        if (sag < VOLTAGE_SAG_HIGH) return null
        return DiagnosticFact(
            id = "voltage_sag_high", category = "charging",
            statement = "Voltage sag idle→load: ${String.format("%.2f", sag)}V — battery/cable resistance concern",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("sag" to "$sag"),
            operatingState = opState,
        )
    }

    // ── MAF ─────────────────────────────────────────────────────────────

    private fun checkMafLowForDisplacement(
        features: DiagnosticFeatureSet?, opState: String,
    ): Pair<DiagnosticAlert, DiagnosticFact>? {
        val mafPerL = features?.mafPerLiter ?: return null
        if (mafPerL >= MAF_PER_LITER_LOW) return null
        val alert = DiagnosticAlert(
            id = "maf_low", severity = AlertSeverity.WARNING,
            title = "MAF reading low",
            message = "MAF/L = ${String.format("%.2f", mafPerL)} at idle (expected > $MAF_PER_LITER_LOW).",
            relatedPids = listOf("mafRate"),
        )
        val fact = DiagnosticFact(
            id = "maf_low_for_displacement", category = "maf",
            statement = "MAF per liter ${String.format("%.2f", mafPerL)} g/s/L at warm idle — low/dirty sensor",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("mafPerLiter" to "$mafPerL"),
            operatingState = opState,
        )
        return Pair(alert, fact)
    }

    // ── Load anomaly ────────────────────────────────────────────────────

    private fun checkHighLoadAtIdle(
        current: ObdFrame, opState: String,
    ): Pair<DiagnosticAlert, DiagnosticFact>? {
        if (opState != OperatingStateClassifier.WARM_IDLE) return null
        val load = current.engineLoad ?: return null
        val tps = current.throttlePos ?: return null
        if (load < HIGH_LOAD_IDLE || tps > IDLE_TPS_MAX) return null
        val alert = DiagnosticAlert(
            id = "high_load_idle", severity = AlertSeverity.WARNING,
            title = "High load at idle",
            message = "Engine load ${String.format("%.0f", load)}% with TPS ${String.format("%.1f", tps)}%.",
            relatedPids = listOf("engineLoad", "throttlePos"),
        )
        val fact = DiagnosticFact(
            id = "high_load_at_idle", category = "load",
            statement = "Engine load ${String.format("%.0f", load)}% at warm idle with TPS ${String.format("%.1f", tps)}% — compression/timing concern",
            severity = AlertSeverity.WARNING,
            supportingData = mapOf("load" to "$load", "tps" to "$tps"),
            operatingState = opState,
        )
        return Pair(alert, fact)
    }

    // ── EVAP (data-limited) ─────────────────────────────────────────────

    private fun checkEvapLimitedData(
        current: ObdFrame, opState: String,
    ): DiagnosticFact? {
        val evapCodes = current.dtcCodes.filter {
            it.startsWith("P044") || it.startsWith("P045")
        }
        if (evapCodes.isEmpty()) return null
        return DiagnosticFact(
            id = "evap_limited_data", category = "evap",
            statement = "EVAP code(s) ${evapCodes.joinToString()} present — limited on-board data for EVAP analysis",
            severity = AlertSeverity.INFO,
            supportingData = mapOf("codes" to evapCodes.joinToString()),
            operatingState = opState,
        )
    }
}
