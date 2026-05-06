package com.fullthrottlediag.app.feature.hub

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.bt.toAddReadingRequest
import com.fullthrottlediag.app.core.diagnostics.BaselineScanSnapshot
import com.fullthrottlediag.app.core.diagnostics.DataQualityFilter
import com.fullthrottlediag.app.core.diagnostics.DiagnosticAlert
import com.fullthrottlediag.app.core.diagnostics.DiagnosticFact
import com.fullthrottlediag.app.core.diagnostics.DiagnosticFeatureSet
import com.fullthrottlediag.app.core.diagnostics.DiagnosticRuleEngine
import com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager
import com.fullthrottlediag.app.core.diagnostics.DtcGroupSuggestions
import com.fullthrottlediag.app.core.diagnostics.EngineeredFeaturesCalculator
import com.fullthrottlediag.app.core.diagnostics.OperatingStateClassifier
import com.fullthrottlediag.app.core.diagnostics.OperatingStateWindowAccumulator
import com.fullthrottlediag.app.core.diagnostics.WorkflowState
import com.fullthrottlediag.app.core.diagnostics.resolveVehicleLabel
import com.fullthrottlediag.app.core.diagnostics.sessionId
import com.fullthrottlediag.app.core.model.PastRepair
import com.fullthrottlediag.app.core.model.StreamAnalysisRequest
import com.fullthrottlediag.app.core.model.StructuredDiagnosis
import com.fullthrottlediag.app.core.model.VehicleContext
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.util.FtdResult
import com.hoho.android.usbserial.driver.UsbSerialProber
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import timber.log.Timber
import javax.inject.Inject

private const val READING_POST_INTERVAL_MS = 5_000L
private const val NETWORK_ERROR_PAUSE_THRESHOLD = 5

sealed class AiSummaryState {
    data object Idle : AiSummaryState()
    data object Loading : AiSummaryState()
    data class Streaming(val partialText: String) : AiSummaryState()
    data class Ready(val diagnosis: StructuredDiagnosis) : AiSummaryState()
    data class Error(val message: String) : AiSummaryState()
}

/**
 * Visual category for a PID tile. Drives section grouping in the Live Data LIST
 * view and the toggle-category action in the "Manage PIDs" sheet. Distinct from
 * [GroupCategory] (which groups whole diagnostic workflows) — a PID can live in
 * exactly one category but may appear in many [PidGroup]s.
 */
enum class PidCategory(val label: String, val order: Int) {
    Engine("Engine Core", 0),
    Fuel("Fuel System", 1),
    Oxygen("Oxygen Sensors", 2),
    Air("Airflow & Load", 3),
    Pedal("Throttle & Pedal", 4),
    Emissions("Emissions / EVAP / EGR", 5),
    Catalyst("Catalyst", 6),
    Turbo("Turbo / Boost", 7),
    Torque("Torque", 8),
    Electrical("Electrical", 9),
    Runtime("Runtime / Odometer", 10),
    Hybrid("Hybrid / Aftertreatment", 11),
    FuelTrims("Fuel Trims", 12),
    OemEnhanced("OEM Enhanced", 13),
}

data class PidDescriptor(
    val key: String,
    val label: String,
    val unit: String,
    val category: PidCategory,
    /**
     * Critical PIDs are shown by default in the Live Data view. Non-critical PIDs
     * are hidden behind the "Manage PIDs" toggle so a first-time tech isn't
     * overwhelmed by 80 tiles. Users can flip any PID's visibility independently.
     */
    val isCritical: Boolean = false,
    /** Phase 4 — when set, [extractor] returns null on a typed field but we fall
     *  back to [ObdFrame.oemValues] for this key. */
    val oemKey: String? = null,
    /**
     * Hint for pressure PIDs about how techs read them.
     * - [com.fullthrottlediag.app.core.units.UnitFormatter.PressureKind.Vacuum]:
     *   MAP, BARO, evap pressure → display as inHg in Imperial mode.
     * - [com.fullthrottlediag.app.core.units.UnitFormatter.PressureKind.Boost]
     *   (default): boost, fuel rail, exhaust → display as psi in Imperial mode.
     * Non-pressure PIDs ignore this field.
     */
    val pressureKind: com.fullthrottlediag.app.core.units.UnitFormatter.PressureKind =
        com.fullthrottlediag.app.core.units.UnitFormatter.PressureKind.Boost,
    /**
     * Engineering Y-axis hint (e.g. 0..100 for percentages, 0..8000 for RPM).
     * Used by `FtdLineChart` so a flat trace at idle (e.g. throttle pinned at 0%)
     * doesn't visually weld to the bottom of the plot — the Y-axis expands to
     * the hint range when live samples are too uniform to span on their own.
     */
    val yHint: ClosedFloatingPointRange<Double>? = null,
    val extractor: (ObdFrame) -> Double?,
) {
    fun extract(frame: ObdFrame): Double? {
        val typed = extractor(frame)
        if (typed != null) return typed
        return oemKey?.let { frame.oemValues[it] }
    }
}

/** Convenience: build an OEM-only descriptor (no typed field, just an oemKey). */
fun oemPid(
    key: String,
    label: String,
    unit: String,
    oemKey: String,
    isCritical: Boolean = false,
    yHint: ClosedFloatingPointRange<Double>? = defaultYHintForUnit(unit),
) = PidDescriptor(
    key = key, label = label, unit = unit,
    category = PidCategory.OemEnhanced,
    isCritical = isCritical,
    oemKey = oemKey, extractor = { null },
    yHint = yHint,
)

/** Default Y-axis hint inferred from a unit string. Returns null for unknown units. */
private fun defaultYHintForUnit(unit: String): ClosedFloatingPointRange<Double>? = when (unit) {
    "%" -> 0.0..100.0
    "0/1" -> 0.0..1.0
    "°" -> -30.0..30.0
    "°C" -> 0.0..150.0
    "rpm" -> 0.0..8000.0
    "ct" -> 0.0..50.0
    "kPa" -> 0.0..300.0
    "Pa" -> -2000.0..2000.0
    "V" -> 0.0..16.0
    "mph" -> 0.0..120.0
    "km/h" -> 0.0..200.0
    ":1" -> 10.0..18.0
    "λ" -> 0.5..1.5
    "g/s" -> 0.0..200.0
    "L/h" -> 0.0..40.0
    else -> null
}

val ALL_PIDS = listOf(
    // ── Engine Core (critical — always shown by default) ─────────────────
    PidDescriptor("rpm", "ENGINE RPM", "rpm", PidCategory.Engine, isCritical = true, yHint = 0.0..8000.0) { it.rpm },
    // PID 0D is km/h per OBD-II spec; UnitFormatter converts to mph in Imperial mode.
    PidDescriptor("speed", "SPEED", "km/h", PidCategory.Engine, isCritical = true, yHint = 0.0..200.0) { it.speed },
    PidDescriptor("coolant", "COOLANT", "°C", PidCategory.Engine, isCritical = true, yHint = -20.0..120.0) { it.coolantTemp },
    PidDescriptor("load", "ENGINE LOAD", "%", PidCategory.Engine, isCritical = true, yHint = 0.0..100.0) { it.engineLoad },
    PidDescriptor("timing", "TIMING ADV", "°", PidCategory.Engine, isCritical = true, yHint = -30.0..60.0) { it.timingAdvance },
    PidDescriptor("oilTemp", "OIL TEMP", "°C", PidCategory.Engine, yHint = 0.0..150.0) { it.oilTemp },

    // ── Fuel System ──────────────────────────────────────────────────────
    // NOTE: PID 0B is Intake Manifold Absolute Pressure (MAP), not fuel pressure.
    // The ObdFrame field is mis-named `fuelPressure` for legacy reasons; the
    // descriptor here correctly labels it as MAP and routes it to Air.
    PidDescriptor("fuelGauge", "FUEL GAUGE", "kPa", PidCategory.Fuel) { it.fuelPressureGauge },
    PidDescriptor("fuelRailVac", "RAIL (vac)", "kPa", PidCategory.Fuel) { it.fuelRailPressureVacuum },
    PidDescriptor("fuelRailGauge", "RAIL (gauge)", "kPa", PidCategory.Fuel) { it.fuelRailGaugePressure },
    PidDescriptor("fuelRailAbs", "RAIL (abs)", "kPa", PidCategory.Fuel) { it.fuelRailAbsPressure },
    PidDescriptor("fuelLevel", "FUEL LEVEL", "%", PidCategory.Fuel) { it.fuelLevel },
    PidDescriptor("fuelRate", "FUEL RATE", "L/h", PidCategory.Fuel) { it.fuelRate },
    PidDescriptor("fuelTiming", "INJ TIMING", "°", PidCategory.Fuel) { it.fuelInjectionTiming },
    PidDescriptor("ethanol", "ETHANOL %", "%", PidCategory.Fuel) { it.ethanolFuelPct },
    PidDescriptor("commandedAfr", "CMD AFR", ":1", PidCategory.Fuel, isCritical = true, yHint = 10.0..18.0) { it.commandedAfr },

    // ── Fuel Trims (primary + secondary) ────────────────────────────────
    PidDescriptor("fuelTrim", "STFT B1", "%", PidCategory.FuelTrims, isCritical = true, yHint = -25.0..25.0) { it.fuelTrim },
    PidDescriptor("ltftBank1", "LTFT B1", "%", PidCategory.FuelTrims, isCritical = true, yHint = -25.0..25.0) { it.ltftBank1 },
    PidDescriptor("stftBank2", "STFT B2", "%", PidCategory.FuelTrims) { it.stftBank2 },
    PidDescriptor("ltftBank2", "LTFT B2", "%", PidCategory.FuelTrims) { it.ltftBank2 },
    PidDescriptor("secShortB1", "SEC STFT B1/B3", "%", PidCategory.FuelTrims) { it.shortTrimSecondaryB1B3 },
    PidDescriptor("secLongB1", "SEC LTFT B1/B3", "%", PidCategory.FuelTrims) { it.longTrimSecondaryB1B3 },
    PidDescriptor("secShortB2", "SEC STFT B2/B4", "%", PidCategory.FuelTrims) { it.shortTrimSecondaryB2B4 },
    PidDescriptor("secLongB2", "SEC LTFT B2/B4", "%", PidCategory.FuelTrims) { it.longTrimSecondaryB2B4 },

    // ── Oxygen Sensors (narrow + wide band) ─────────────────────────────
    PidDescriptor("o2", "O2 B1S1", "V", PidCategory.Oxygen, isCritical = true, yHint = 0.0..1.1) { it.o2Voltage },
    PidDescriptor("o2DownB1S2", "O2 B1S2", "V", PidCategory.Oxygen) { it.o2DownstreamB1S2 },
    PidDescriptor("o2UpB2S1", "O2 B2S1", "V", PidCategory.Oxygen) { it.o2UpstreamB2S1 },
    PidDescriptor("o2DownB2S2", "O2 B2S2", "V", PidCategory.Oxygen) { it.o2DownstreamB2S2 },
    PidDescriptor("wb1Lambda", "WB O2 #1 λ", "λ", PidCategory.Oxygen) { it.widebandO2_1_Lambda },
    PidDescriptor("wb1Voltage", "WB O2 #1", "V", PidCategory.Oxygen) { it.widebandO2_1_Voltage },
    PidDescriptor("wb1Current", "WB O2 #1", "mA", PidCategory.Oxygen) { it.widebandO2_1_Current },
    PidDescriptor("wb2Lambda", "WB O2 #2 λ", "λ", PidCategory.Oxygen) { it.widebandO2_2_Lambda },
    PidDescriptor("wb2Voltage", "WB O2 #2", "V", PidCategory.Oxygen) { it.widebandO2_2_Voltage },
    PidDescriptor("wb2Current", "WB O2 #2", "mA", PidCategory.Oxygen) { it.widebandO2_2_Current },

    // ── Airflow & Load ──────────────────────────────────────────────────
    PidDescriptor(
        "map", "MAP", "kPa", PidCategory.Air, isCritical = true,
        pressureKind = com.fullthrottlediag.app.core.units.UnitFormatter.PressureKind.Vacuum,
        yHint = 0.0..120.0,
    ) { it.fuelPressure },
    PidDescriptor("maf", "MAF", "g/s", PidCategory.Air, isCritical = true, yHint = 0.0..200.0) { it.mafRate },
    PidDescriptor("intake", "INTAKE TEMP", "°C", PidCategory.Air, isCritical = true, yHint = -20.0..120.0,
        oemKey = "intake_temp_oem") { it.intakeTemp },
    PidDescriptor(
        "barometric", "BARO", "kPa", PidCategory.Air,
        pressureKind = com.fullthrottlediag.app.core.units.UnitFormatter.PressureKind.Vacuum,
    ) { it.barometric },
    PidDescriptor("ambientTemp", "AMBIENT", "°C", PidCategory.Air, oemKey = "ambient_temp_oem") { it.ambientTemp },
    PidDescriptor("absoluteLoad", "ABS LOAD", "%", PidCategory.Air) { it.absoluteLoad },

    // ── Throttle & Pedal ────────────────────────────────────────────────
    // THROTTLE — primary Mode 01 0x11 with Honda OEM fallback (DID 0x1107) for
    // PCMs that don't expose 0x11 over generic mode 01.
    PidDescriptor(
        "throttle", "THROTTLE", "%", PidCategory.Pedal,
        isCritical = true, yHint = 0.0..100.0,
        oemKey = "throttle_pos_oem",
    ) { it.throttlePos },
    PidDescriptor("relativeThrottle", "REL TPS", "%", PidCategory.Pedal, yHint = 0.0..100.0) { it.relativeThrottle },
    PidDescriptor("absoluteThrottleB", "TPS B", "%", PidCategory.Pedal, yHint = 0.0..100.0) { it.absoluteThrottleB },
    PidDescriptor("absoluteThrottleC", "TPS C", "%", PidCategory.Pedal, yHint = 0.0..100.0) { it.absoluteThrottleC },
    PidDescriptor("commandedThrottleActuator", "CMD TPS", "%", PidCategory.Pedal, yHint = 0.0..100.0) { it.commandedThrottleActuator },
    // APP D — Mode 01 0x49 with Honda OEM fallback (DID 0x1108).
    PidDescriptor(
        "accelPedal", "APP D", "%", PidCategory.Pedal,
        isCritical = true, yHint = 0.0..100.0,
        oemKey = "accel_pedal_oem",
    ) { it.accelPedal },
    PidDescriptor("accelPedalD", "APP E", "%", PidCategory.Pedal, yHint = 0.0..100.0) { it.accelPedalD },
    PidDescriptor("accelPedalF", "APP F", "%", PidCategory.Pedal, yHint = 0.0..100.0) { it.accelPedalF },
    PidDescriptor("relativeAccelPedal", "APP REL", "%", PidCategory.Pedal, yHint = 0.0..100.0) { it.relativeAccelPedal },

    // ── Emissions / EVAP / EGR ─────────────────────────────────────────
    PidDescriptor("commandedEgr", "EGR CMD", "%", PidCategory.Emissions) { it.commandedEgr },
    PidDescriptor("egrError", "EGR ERROR", "%", PidCategory.Emissions) { it.egrError },
    PidDescriptor("commandedPurge", "PURGE CMD", "%", PidCategory.Emissions) { it.commandedPurge },
    PidDescriptor(
        "evapPressure", "EVAP PRESS", "Pa", PidCategory.Emissions,
        pressureKind = com.fullthrottlediag.app.core.units.UnitFormatter.PressureKind.Vacuum,
    ) { it.evapVaporPressure },
    PidDescriptor(
        "evapPressureWide", "EVAP (wide)", "Pa", PidCategory.Emissions,
        pressureKind = com.fullthrottlediag.app.core.units.UnitFormatter.PressureKind.Vacuum,
    ) { it.evapVaporPressureWide },

    // ── Catalyst ────────────────────────────────────────────────────────
    PidDescriptor("catB1S1", "CAT B1S1", "°C", PidCategory.Catalyst, oemKey = "cat_temp_b1s1") { it.catTempB1S1 },
    PidDescriptor("catB2S1", "CAT B2S1", "°C", PidCategory.Catalyst, oemKey = "cat_temp_b2s1") { it.catTempB2S1 },
    PidDescriptor("catB1S2", "CAT B1S2", "°C", PidCategory.Catalyst, oemKey = "cat_temp_b1s2") { it.catTempB1S2 },
    PidDescriptor("catB2S2", "CAT B2S2", "°C", PidCategory.Catalyst, oemKey = "cat_temp_b2s2") { it.catTempB2S2 },

    // ── Turbo / Boost / CAC / EGT / DPF ────────────────────────────────
    PidDescriptor("boostCmd", "BOOST CMD", "kPa", PidCategory.Turbo) { it.boostPressureCommanded },
    PidDescriptor("boostActual", "BOOST ACT", "kPa", PidCategory.Turbo) { it.boostPressureActual },
    PidDescriptor("wastegate", "WASTEGATE", "%", PidCategory.Turbo) { it.wastegateControl },
    PidDescriptor("exhPress", "EXH PRESS", "kPa", PidCategory.Turbo) { it.exhaustPressure },
    PidDescriptor("turboRpm", "TURBO RPM", "rpm", PidCategory.Turbo) { it.turboRpm },
    PidDescriptor("cacTemp", "CAC TEMP", "°C", PidCategory.Turbo) { it.chargeAirCoolerTemp },
    PidDescriptor("egtB1", "EGT B1", "°C", PidCategory.Turbo) { it.exhaustGasTempB1 },
    PidDescriptor("egtB2", "EGT B2", "°C", PidCategory.Turbo) { it.exhaustGasTempB2 },
    PidDescriptor("dpfTemp", "DPF TEMP", "°C", PidCategory.Turbo) { it.dpfTemp },

    // ── Torque ──────────────────────────────────────────────────────────
    // Mode 01 0x61 / 0x62 are commonly NOT supported on Honda PCMs — falls
    // through to Honda OEM DIDs 0x110F / 0x1110 (Nm) when configured.
    PidDescriptor(
        "driverDemand", "DRV DEMAND", "%", PidCategory.Torque,
        yHint = 0.0..100.0,
        oemKey = "engine_torque_desired",
    ) { it.driverDemandTorque },
    PidDescriptor(
        "actualTorque", "ACT TORQUE", "%", PidCategory.Torque,
        yHint = 0.0..100.0,
        oemKey = "engine_torque_actual",
    ) { it.actualEngineTorque },
    // PID 0xA4 — actual gear (numeric ratio for stepped autos, ratio for CVTs).
    // Many vehicles report this on Mode 01 even when they don't expose torque
    // intervention PIDs, so it's worth surfacing as a tile.
    PidDescriptor(
        "transGear", "GEAR", "ratio", PidCategory.Torque,
        yHint = 0.0..10.0,
        oemKey = "trans_gear_actual",
    ) { it.transmissionGear },

    // ── Electrical ──────────────────────────────────────────────────────
    PidDescriptor("voltage", "BATTERY", "V", PidCategory.Electrical, isCritical = true, yHint = 10.0..16.0) { it.voltage },

    // ── Runtime / MIL / Odometer ────────────────────────────────────────
    PidDescriptor("runTime", "RUN TIME", "s", PidCategory.Runtime) { it.runTime },
    PidDescriptor("distWithMil", "DIST w/ MIL", "km", PidCategory.Runtime) { it.distanceWithMil },
    PidDescriptor("timeRunMil", "TIME w/ MIL", "min", PidCategory.Runtime) { it.timeRunWithMil },
    PidDescriptor("timeSinceClr", "SINCE CLEAR", "min", PidCategory.Runtime) { it.timeSinceCodesCleared },
    PidDescriptor("warmupsCleared", "WARMUPS", "ct", PidCategory.Runtime) { it.warmupsSinceCleared?.toDouble() },
    PidDescriptor("distCleared", "DIST (clr)", "km", PidCategory.Runtime) { it.distanceSinceCleared },
    PidDescriptor("odometer", "ODOMETER", "km", PidCategory.Runtime) { it.odometer },

    // ── Hybrid / Aftertreatment ─────────────────────────────────────────
    PidDescriptor("hybridVolt", "HYBRID BATT", "V", PidCategory.Hybrid) { it.hybridBatteryVoltage },
    PidDescriptor("hybridLife", "HYBRID LIFE", "%", PidCategory.Hybrid) { it.hybridBatteryLife },
    PidDescriptor("def", "DEF LEVEL", "%", PidCategory.Hybrid) { it.dieselExhaustFluid },

    // ── OEM Enhanced (Mode 22). Values come from the active OemPidProvider. ──
    // One entry per logical parameter. The filter in orderedLivePids hides any
    // entry whose oemKey is not in the active provider's pid set, so only the
    // tiles relevant to the connected make are ever shown.
    oemPid("misfireCyl1",        "MISFIRE C1",      "ct",    "misfire_cyl_1"),
    oemPid("misfireCyl2",        "MISFIRE C2",      "ct",    "misfire_cyl_2"),
    oemPid("misfireCyl3",        "MISFIRE C3",      "ct",    "misfire_cyl_3"),
    oemPid("misfireCyl4",        "MISFIRE C4",      "ct",    "misfire_cyl_4"),
    oemPid("misfireCyl5",        "MISFIRE C5",      "ct",    "misfire_cyl_5"),
    oemPid("misfireCyl6",        "MISFIRE C6",      "ct",    "misfire_cyl_6"),
    oemPid("misfireCyl7",        "MISFIRE C7",      "ct",    "misfire_cyl_7"),
    oemPid("misfireCyl8",        "MISFIRE C8",      "ct",    "misfire_cyl_8"),
    oemPid("camIntakeB1Desired", "CAM INT DES",     "°",     "cam_intake_b1_desired"),
    oemPid("camIntakeB1Actual",  "CAM INT ACT",     "°",     "cam_intake_b1_actual"),
    oemPid("camIntakeB2Desired", "CAM INT B2 DES",  "°",     "cam_intake_b2_desired"),
    oemPid("camIntakeB2Actual",  "CAM INT B2 ACT",  "°",     "cam_intake_b2_actual"),
    oemPid("camExhaustB1Actual", "CAM EXH ACT",     "°",     "cam_exhaust_b1_actual"),
    oemPid("camExhaustB1Desired","CAM EXH DES",     "°",     "cam_exhaust_b1_desired"),
    oemPid("camCrankCorrelation","CAM/CRANK ERR",   "°",     "cam_crank_correlation"),
    oemPid("boostDesired",       "BOOST DES",       "kPa",   "boost_desired"),
    oemPid("boostActualOem",     "BOOST ACT (OEM)", "kPa",   "boost_actual"),
    oemPid("boostModelOem",      "BOOST MODEL",     "kPa",   "boost_model"),
    oemPid("wastegateCmd",       "WG CMD (OEM)",    "%",     "wastegate_cmd"),
    oemPid("wastegatePosition",  "WG POSITION",     "%",     "wastegate_position"),
    oemPid("knockRetard",        "KNOCK RETARD",    "°",     "knock_retard"),
    oemPid("knockRetardB1",      "KNOCK B1",        "°",     "knock_retard_b1"),
    oemPid("knockRetardB2",      "KNOCK B2",        "°",     "knock_retard_b2"),
    oemPid("lambdaActualB1",     "λ ACT B1",        "λ",     "lambda_actual_b1"),
    oemPid("lambdaCommandedB1",  "λ CMD B1",        "λ",     "lambda_commanded_b1"),
    oemPid("wheelSpeedLf",       "WHEEL LF",        "mph",   "wheel_speed_lf"),
    oemPid("wheelSpeedRf",       "WHEEL RF",        "mph",   "wheel_speed_rf"),
    oemPid("wheelSpeedLr",       "WHEEL LR",        "mph",   "wheel_speed_lr"),
    oemPid("wheelSpeedRr",       "WHEEL RR",        "mph",   "wheel_speed_rr"),
    oemPid("hpfpActual",         "HPFP ACT",        "kPa",   "hpfp_actual"),
    oemPid("hpfpDesired",        "HPFP DES",        "kPa",   "hpfp_desired"),
    oemPid("transGearActual",    "TRANS GEAR ACT",  "gear",  "trans_gear_actual"),
    oemPid("transGearCommanded", "TRANS GEAR CMD",  "gear",  "trans_gear_commanded"),
    oemPid("transOilTemp",       "TRANS OIL TEMP",  "°C",    "trans_oil_temp"),
    oemPid("transInputSpeed",    "TRANS IN",        "rpm",   "trans_input_rpm"),
    oemPid("transOutputSpeed",   "TRANS OUT",       "rpm",   "trans_output_rpm"),
    oemPid("cvtRatio",           "CVT RATIO",       "ratio", "cvt_ratio"),
    oemPid("cvtTemp",            "CVT TEMP",        "°C",    "cvt_temp"),
    oemPid("cvtLinePressure",    "CVT LINE PRESS",  "kPa",   "cvt_line_pressure"),
    oemPid("vvelActual",         "VVEL ACT",        "°",     "vvel_actual"),
    oemPid("idleAirControl",     "IAC POS",         "%",     "idle_air_control_position"),
    oemPid("coolingFanDuty",     "FAN DUTY",        "%",     "cooling_fan_duty"),
    oemPid("oilTempDme",         "OIL TEMP (DME)",  "°C",    "oil_temp_dme"),
    oemPid("ficmInjectionPw",    "FICM PW",         "µs",    "ficm_injection_pulse_width"),
    oemPid("ficmSupplyVoltage",  "FICM SUPPLY",     "V",     "ficm_supply_voltage"),
    oemPid("mdsActive",          "MDS ACTIVE",      "0/1",   "mds_active"),
    oemPid("vtecEngaged",        "VTEC ENGAGED",    "0/1",   "vtec_engaged"),
    oemPid("ftpKpa",             "FUEL TANK PRESS", "kPa",   "ftp_kpa"),
    oemPid("rearTorquePct",      "REAR TORQUE",     "%",     "rear_torque_pct"),
    oemPid("engineTorqueActual", "TORQUE ACT (OEM)","Nm",    "engine_torque_actual"),
    oemPid("engineTorqueDesired","TORQUE DES (OEM)","Nm",    "engine_torque_desired"),
    oemPid("maintenanceMinder",  "MAINT MINDER",    "code",  "maintenance_minder_code"),
    oemPid("oilLifePercent",     "OIL LIFE",        "%",     "oil_life_percent"),
    oemPid("ambientTempOem",     "AMBIENT (OEM)",   "°C",    "ambient_temp_oem"),
    oemPid("intakeTempOem",      "INTAKE (OEM)",    "°C",    "intake_temp_oem"),
    oemPid("throttlePosOem",     "THROTTLE (OEM)",  "%",     "throttle_pos_oem"),
    oemPid("accelPedalOem",      "ACCEL PEDAL(OEM)","°",     "accel_pedal_oem"),
    oemPid("catTempB1S1Oem",     "CAT B1S1 (OEM)",  "°C",    "cat_temp_b1s1"),
    oemPid("catTempB2S1Oem",     "CAT B2S1 (OEM)",  "°C",    "cat_temp_b2s1"),
    oemPid("catTempB1S2Oem",     "CAT B1S2 (OEM)",  "°C",    "cat_temp_b1s2"),
    oemPid("catTempB2S2Oem",     "CAT B2S2 (OEM)",  "°C",    "cat_temp_b2s2"),
)

/** PIDs for a given visual category, preserving their order in [ALL_PIDS]. */
fun pidsInCategory(category: PidCategory): List<PidDescriptor> =
    ALL_PIDS.filter { it.category == category }

/** PidDescriptor.key → PidDescriptor lookup. */
val PID_INDEX: Map<String, PidDescriptor> = ALL_PIDS.associateBy { it.key }

/** Keys that should default to visible in the Live Data view. */
val DEFAULT_VISIBLE_PID_KEYS: Set<String> = ALL_PIDS.filter { it.isCritical }.map { it.key }.toSet()

private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

@OptIn(ExperimentalSerializationApi::class)
private val snakeCaseJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    namingStrategy = JsonNamingStrategy.SnakeCase
}

@HiltViewModel
class DiagnosticHubViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val workflowManager: DiagnosticWorkflowManager,
    private val obdService: ObdBluetoothService,
    private val diagRepo: DiagnosticRepository,
    private val operatingStateWindows: OperatingStateWindowAccumulator,
    private val connectionPrefs: com.fullthrottlediag.app.core.connection.ConnectionPreferences,
) : ViewModel() {

    private val usbManager: UsbManager
        get() = appContext.getSystemService(Context.USB_SERVICE) as UsbManager

    // ── Re-exposed workflow state ────────────────────────────────────────────

    val workflowState: StateFlow<WorkflowState> = workflowManager.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkflowState.Idle)

    val baselineScan: StateFlow<BaselineScanSnapshot?> = workflowManager.baselineScan
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val hasLeroyAnalysis: StateFlow<Boolean> = combine(
        workflowState,
        diagRepo.observeSessions(),
    ) { state, sessions ->
        val sid = state.sessionId ?: return@combine false
        sessions.find { it.id == sid }?.aiSummary?.isNotBlank() == true
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val btState: StateFlow<ObdBluetoothService.BtState> = obdService.state

    /** User-visible error from the BT layer (e.g. "no paired adapter", "permission denied").
     *  Surfaced in IdleHubContent so a silent connect failure never leaves the
     *  "Connect to Vehicle" button looking unresponsive. */
    val lastConnectError: StateFlow<String?> = obdService.lastError

    /**
     * Year + Make + Model header text. Resolves from:
     *   1. The sticky [DiagnosticWorkflowManager.identifiedVehicle] cache — set
     *      the moment the workflow enters VehicleIdentified and held until the
     *      next `returnToIdle()`. Survives state transitions all the way through
     *      LiveDataActive / Paused / Reconnecting / SessionReview.
     *   2. The cached session row — covers app cold-starts where the workflow
     *      manager is back at Idle but a session is being reopened.
     *
     * Returns "" when nothing is known yet so callers can fall back to a static
     * placeholder ("VEHICLE DIAGNOSTICS") via `takeIf { it.isNotBlank() }`.
     */
    val vehicleLabel: String
        get() = resolveVehicleLabel(workflowManager, diagRepo)

    /** Sticky identified-vehicle stream — collect this in Composables that need
     *  the YYYY MAKE MODEL header to update reactively. */
    val identifiedVehicle: StateFlow<com.fullthrottlediag.app.core.diagnostics.IdentifiedVehicle?> =
        workflowManager.identifiedVehicle

    // ── Live OBD data ────────────────────────────────────────────────────────

    private val _liveFrame = MutableStateFlow<ObdFrame?>(null)
    val liveFrame: StateFlow<ObdFrame?> = _liveFrame.asStateFlow()

    private val _frameHistory = MutableStateFlow<List<ObdFrame>>(emptyList())
    val frameHistory: StateFlow<List<ObdFrame>> = _frameHistory.asStateFlow()

    /** Phase 2 — DTC-driven graph group suggestion. Combines stored / pending / permanent
     *  baseline DTCs with any DTCs riding on the live frame and returns the most relevant
     *  group from [DtcGroupSuggestions]. Null when no rule matches. */
    val suggestedGroup: StateFlow<PidGroup?> = combine(
        workflowManager.baselineScan,
        _liveFrame,
    ) { baseline, frame ->
        val dtcs = buildSet {
            baseline?.let {
                addAll(it.dtcStored)
                addAll(it.dtcPending)
                addAll(it.dtcPermanent)
            }
            frame?.dtcCodes?.let { addAll(it) }
        }
        DtcGroupSuggestions.suggest(dtcs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ── Diagnostics ──────────────────────────────────────────────────────────

    private val _activeAlerts = MutableStateFlow<List<DiagnosticAlert>>(emptyList())
    val activeAlerts: StateFlow<List<DiagnosticAlert>> = _activeAlerts.asStateFlow()

    private val _operatingState = MutableStateFlow("unknown")
    val operatingState: StateFlow<String> = _operatingState.asStateFlow()

    private val _dataQuality = MutableStateFlow<DataQualityFilter.QualityResult?>(null)
    val dataQuality: StateFlow<DataQualityFilter.QualityResult?> = _dataQuality.asStateFlow()

    private val _featureSet = MutableStateFlow<DiagnosticFeatureSet?>(null)
    private val _diagnosticFacts = MutableStateFlow<List<DiagnosticFact>>(emptyList())
    private val _operatingStateHistory = MutableStateFlow<List<String>>(emptyList())

    private val dismissedAlertIds = mutableSetOf<String>()

    // ── AI summary ───────────────────────────────────────────────────────────

    private val _aiSummary = MutableStateFlow<AiSummaryState>(AiSummaryState.Idle)
    val aiSummary: StateFlow<AiSummaryState> = _aiSummary.asStateFlow()

    // ── Priority hints for PID ordering ─────────────────────────────────────

    val priorityHints: List<String>
        get() {
            val hints = mutableListOf<String>()
            val sid = workflowState.value.sessionId
            if (sid != null) {
                runCatching { diagRepo.getCachedSession(sid) }.getOrNull()?.customerConcern?.let { concern ->
                    concern.split(",", ";", "|").map { it.trim().lowercase() }.filter { it.isNotBlank() }
                        .forEach { hints.add(it) }
                }
            }
            baselineScan.value?.let { scan ->
                (scan.dtcStored + scan.dtcPending + scan.dtcPermanent)
                    .map { it.lowercase() }
                    .forEach { hints.add(it) }
            }
            return hints
        }

    // ── Chart PID selection ──────────────────────────────────────────────────

    private val _activeGroupKey = MutableStateFlow(PidGroups.QUICK_TRIAGE.key)
    val activeGroup: StateFlow<PidGroup> = _activeGroupKey
        .map { key -> PidGroups.byKey(key) ?: PidGroups.QUICK_TRIAGE }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PidGroups.QUICK_TRIAGE)

    private val _selectedChartPids = MutableStateFlow(
        PidGroups.QUICK_TRIAGE.availablePidKeys().toSet()
    )
    val selectedChartPids: StateFlow<Set<String>> = _selectedChartPids.asStateFlow()

    // ── Timeline / playback ──────────────────────────────────────────────────

    private val _timelinePosition = MutableStateFlow(-1) // -1 = live
    val timelinePosition: StateFlow<Int> = _timelinePosition.asStateFlow()

    private val _isLiveMode = MutableStateFlow(true)
    val isLiveMode: StateFlow<Boolean> = _isLiveMode.asStateFlow()

    // ── Focus PID ────────────────────────────────────────────────────────────

    private val _focusedPid = MutableStateFlow<String?>(null)
    val focusedPid: StateFlow<String?> = _focusedPid.asStateFlow()

    // ── Recording ────────────────────────────────────────────────────────────

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingSampleCount = MutableStateFlow(0)
    val recordingSampleCount: StateFlow<Int> = _recordingSampleCount.asStateFlow()

    // ── Internal jobs ────────────────────────────────────────────────────────

    private var frameCollectionJob: Job? = null
    private var aiRefreshJob: Job? = null
    private var lastPostAt = 0L
    private var consecutiveReadingNetworkErrors = 0

    init {
        // Phase 5 — pick up any pending graph group routed from Leroy.
        PendingGraphGroupBus.consume()?.let { setActiveGroup(it) }
        viewModelScope.launch {
            workflowManager.resumeToLiveDataIfSessionStillActive()
            startFrameCollectionIfNeeded()
        }
    }

    private fun startFrameCollectionIfNeeded() {
        val ws = workflowManager.state.value
        val needsFrames = ws is WorkflowState.LiveDataActive ||
            ws is WorkflowState.AiAnalysisRunning ||
            ws is WorkflowState.InitialScanRunning
        if (needsFrames && obdService.state.value == ObdBluetoothService.BtState.Connected) {
            startCollecting()
        }
    }

    // ── Workflow delegation ──────────────────────────────────────────────────

    fun connectAdapter(address: String = "") {
        val ws = workflowManager.state.value
        val isStuck = ws is WorkflowState.LiveDataActive ||
            ws is WorkflowState.SessionReview ||
            ws is WorkflowState.SessionClosed ||
            ws is WorkflowState.AiAnalysisRunning
        viewModelScope.launch {
            if (isStuck || obdService.state.value != ObdBluetoothService.BtState.Disconnected) {
                Timber.tag("DiagHub").i("Disconnecting before reconnect (workflow=${ws::class.simpleName} bt=${obdService.state.value})")
                workflowManager.returnToIdle()
                obdService.disconnect() // suspend — completes before connect() runs
            }
            obdService.connect(address)
        }
        startCollecting()
    }

    fun disconnectAdapter() {
        frameCollectionJob?.cancel()
        viewModelScope.launch { obdService.disconnect() }
    }

    // ── USB OTG ──────────────────────────────────────────────────────────────

    val usbAttachTick: StateFlow<Int> = obdService.usbAttachTick

    val preferUsb: StateFlow<Boolean> = connectionPrefs.preferUsb

    fun availableUsbDevices(): List<UsbDevice> =
        UsbSerialProber.getDefaultProber().findAllDrivers(usbManager).map { it.device }

    fun hasUsbPermission(device: UsbDevice): Boolean =
        usbManager.hasPermission(device)

    fun connectUsb(device: UsbDevice) {
        val tag = "UsbObd"
        Timber.tag(tag).i("connectUsb requested — ${device.productName ?: device.deviceName}")
        val ws = workflowManager.state.value
        viewModelScope.launch {
            val isActive = ws is WorkflowState.LiveDataActive ||
                ws is WorkflowState.SessionReview ||
                ws is WorkflowState.SessionClosed ||
                ws is WorkflowState.AiAnalysisRunning
            if (isActive || obdService.state.value != ObdBluetoothService.BtState.Disconnected) {
                workflowManager.returnToIdle()
                obdService.disconnect()
            }
            obdService.connectUsb(device)
        }
        startCollecting()
    }

    fun confirmVehicle(make: String, model: String, year: Int, vin: String?) {
        workflowManager.confirmVehicle(make, model, year, vin)
    }

    fun endSession() {
        frameCollectionJob?.cancel()
        aiRefreshJob?.cancel()
        _isRecording.value = false
        operatingStateWindows.reset()
        workflowManager.endSession()
    }

    fun closeSession() {
        workflowManager.closeSession()
    }

    fun returnToIdle() {
        frameCollectionJob?.cancel()
        aiRefreshJob?.cancel()
        _liveFrame.value = null
        _frameHistory.value = emptyList()
        _activeAlerts.value = emptyList()
        _isRecording.value = false
        _recordingSampleCount.value = 0
        _aiSummary.value = AiSummaryState.Idle
        consecutiveReadingNetworkErrors = 0
        operatingStateWindows.reset()
        workflowManager.returnToIdle()
    }

    fun retryConnection() {
        workflowManager.retryConnection()
    }

    // ── Alert management ─────────────────────────────────────────────────────

    fun dismissAlert(alertId: String) {
        dismissedAlertIds.add(alertId)
        _activeAlerts.value = _activeAlerts.value.filter { it.id !in dismissedAlertIds }
    }

    // ── Chart PID selection ──────────────────────────────────────────────────

    fun toggleChartPid(pid: String) {
        val current = _selectedChartPids.value
        _selectedChartPids.value = if (pid in current) current - pid else current + pid
    }

    /** Switch to a graph group: replaces the chart PID selection with that group's
     *  available PIDs (intersected with [ALL_PIDS]). Greyed groups still apply — they
     *  just leave the chart sparse until the matching PIDs come online in later phases. */
    fun setActiveGroup(groupKey: String) {
        val group = PidGroups.byKey(groupKey) ?: return
        _activeGroupKey.value = group.key
        _selectedChartPids.value = group.availablePidKeys().toSet()
    }

    // ── Timeline ─────────────────────────────────────────────────────────────

    fun seekTimeline(index: Int) {
        val maxIdx = _frameHistory.value.size - 1
        if (index >= maxIdx || index < 0) {
            _timelinePosition.value = -1
            _isLiveMode.value = true
        } else {
            _timelinePosition.value = index
            _isLiveMode.value = false
        }
    }

    fun returnToLive() {
        _timelinePosition.value = -1
        _isLiveMode.value = true
    }

    // ── Focus mode ───────────────────────────────────────────────────────────

    fun openFocusPid(pid: String) {
        _focusedPid.value = pid
    }

    fun closeFocusPid() {
        _focusedPid.value = null
    }

    // ── AI summary ───────────────────────────────────────────────────────────

    fun runAnalysis() {
        val current = _aiSummary.value
        if (current is AiSummaryState.Loading || current is AiSummaryState.Streaming) return
        val sessionId = workflowState.value.sessionId ?: return
        aiRefreshJob?.cancel()
        aiRefreshJob = viewModelScope.launch {
            _aiSummary.value = AiSummaryState.Loading
            try {
                val req = buildLiveSnapshotRequest()
                val sb = StringBuilder()
                var agentStructuredJson: String? = null
                diagRepo.streamAnalysis(sessionId, req).collect { token ->
                    if (token.startsWith(DiagnosticRepository.STRUCTURED_MARKER)) {
                        agentStructuredJson = token.removePrefix(DiagnosticRepository.STRUCTURED_MARKER)
                    } else {
                        sb.append(token)
                        _aiSummary.value = AiSummaryState.Streaming(sb.toString())
                    }
                }
                val parsed = agentStructuredJson?.let { tryParseStructuredJson(it, sb.toString()) }
                    ?: tryParseStructured(sb.toString())
                _aiSummary.value = AiSummaryState.Ready(parsed)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) {
                    _aiSummary.value = AiSummaryState.Idle
                    return@launch
                }
                Timber.tag("HubAI").e(e, "AI analysis failed")
                _aiSummary.value = AiSummaryState.Error(
                    e.message?.take(120) ?: "Analysis failed",
                )
            }
        }
    }

    fun cancelAnalysis() {
        aiRefreshJob?.cancel()
        _aiSummary.value = AiSummaryState.Idle
    }

    // ── Frame collection (mirrors WorkflowViewModel) ─────────────────────────

    private fun startCollecting() {
        frameCollectionJob?.cancel()
        frameCollectionJob = viewModelScope.launch {
            obdService.frameFlow.collect { frame ->
                _liveFrame.value = frame
                val history = (_frameHistory.value + frame).takeLast(100)
                _frameHistory.value = history

                if (_isRecording.value) {
                    _recordingSampleCount.value = _recordingSampleCount.value + 1
                }

                val opState = OperatingStateClassifier.classify(
                    frame, history, workflowManager.currentSessionStartMs,
                )
                _operatingState.value = opState
                operatingStateWindows.record(frame, opState)

                val opHistory = (_operatingStateHistory.value + opState).takeLast(100)
                _operatingStateHistory.value = opHistory

                val quality = DataQualityFilter.evaluate(frame, history)
                _dataQuality.value = quality

                val features = EngineeredFeaturesCalculator.compute(history, opHistory)
                _featureSet.value = features

                val (alerts, facts) = DiagnosticRuleEngine.evaluate(
                    frame, history, features, opState,
                )
                _activeAlerts.value = alerts.filter { it.id !in dismissedAlertIds }
                _diagnosticFacts.value = facts

                val ws = workflowState.value
                val sessionId = ws.sessionId
                val isActiveSession = ws is WorkflowState.LiveDataActive ||
                    ws is WorkflowState.AiAnalysisRunning ||
                    ws is WorkflowState.LeroyActive
                if (sessionId != null && isActiveSession) {
                    _isRecording.value = true
                    val analysisActive = _aiSummary.value.let {
                        it is AiSummaryState.Loading || it is AiSummaryState.Streaming
                    }
                    if (!analysisActive) {
                        val now = System.currentTimeMillis()
                        if (now - lastPostAt >= READING_POST_INTERVAL_MS) {
                            lastPostAt = now
                            val readiness = baselineScan.value?.readinessMonitors
                            when (val result = diagRepo.addReading(sessionId, frame.toAddReadingRequest(readiness))) {
                                is FtdResult.Success -> {
                                    consecutiveReadingNetworkErrors = 0
                                    workflowManager.onReadingPosted()
                                }
                                is FtdResult.Error -> {
                                    Timber.tag("Hub").w("addReading failed sessionId=$sessionId code=${result.code} kind=${result.kind}: ${result.message}")
                                    when {
                                        result.code == 404 -> {
                                            Timber.tag("Hub").e("Session $sessionId not found on server (404) — moving to session review")
                                            workflowManager.endSession()
                                        }
                                        result.kind == FtdResult.Error.Kind.NETWORK -> {
                                            consecutiveReadingNetworkErrors++
                                            if (consecutiveReadingNetworkErrors >= NETWORK_ERROR_PAUSE_THRESHOLD) {
                                                Timber.tag("Hub").e("$consecutiveReadingNetworkErrors consecutive network errors posting to session $sessionId — moving to session review")
                                                workflowManager.endSession()
                                            }
                                        }
                                        else -> {}
                                    }
                                }
                                else -> {}
                            }
                        }
                    }
                }
            }
        }
    }

    // ── Build AI request (same pattern as AiAnalysisViewModel) ───────────────

    private fun buildLiveSnapshotRequest(): StreamAnalysisRequest {
        val base = StreamAnalysisRequest()
        val sessionId = workflowState.value.sessionId ?: return base

        val session = runCatching { diagRepo.getCachedSession(sessionId) }.getOrNull()
        val vehicleContext = session?.let {
            VehicleContext(make = it.vehicleMake, model = it.vehicleModel, year = it.vehicleYear, vin = it.vehicleVin)
        }
        val pastRepairs = session?.vehicleVin?.let { vin ->
            runCatching {
                diagRepo.getPastRepairsByVin(vin, sessionId).map { s ->
                    PastRepair(sessionTitle = s.title, repairActions = s.repairActions, resolved = s.repairResolved ?: false, notes = s.repairNotes)
                }
            }.getOrDefault(emptyList())
        } ?: emptyList()

        if (obdService.state.value != ObdBluetoothService.BtState.Connected) {
            return base.copy(vehicleContext = vehicleContext, pastRepairs = pastRepairs)
        }

        val frame = obdService.frameFlow.replayCache.lastOrNull()
            ?: return base.copy(vehicleContext = vehicleContext)

        val recentFrames = obdService.frameFlow.replayCache
        val opStates = recentFrames.map { f ->
            OperatingStateClassifier.classify(f, recentFrames, workflowManager.currentSessionStartMs)
        }
        val currentOpState = opStates.lastOrNull() ?: OperatingStateClassifier.UNKNOWN
        val quality = DataQualityFilter.evaluate(frame, recentFrames)
        val features = EngineeredFeaturesCalculator.compute(recentFrames, opStates)
        val (alerts, facts) = DiagnosticRuleEngine.evaluate(frame, recentFrames, features, currentOpState)
        val trends = computeTrends(recentFrames)
        val featureMap = buildMap {
            features.totalTrimBank1?.let { put("totalTrimBank1", it) }
            features.totalTrimBank2?.let { put("totalTrimBank2", it) }
            features.trimDeltaIdleVsCruise?.let { put("trimDeltaIdleVsCruise", it) }
            features.mafPerLiter?.let { put("mafPerLiter", it) }
            features.coolantWarmupSlope?.let { put("coolantWarmupSlope", it) }
            features.o2SwitchRatePerMin?.let { put("o2SwitchRatePerMin", it) }
            features.voltageSagUnderLoad?.let { put("voltageSagUnderLoad", it) }
            features.rpmStabilityIndex?.let { put("rpmStabilityIndex", it) }
            features.loadAtWarmIdle?.let { put("loadAtWarmIdle", it) }
        }

        return StreamAnalysisRequest(
            currentRpm = frame.rpm,
            currentSpeed = frame.speed,
            currentCoolantTemp = frame.coolantTemp,
            currentVoltage = frame.voltage,
            currentDtcCodes = frame.dtcCodes,
            sensorTrends = trends,
            triggeredAlerts = alerts.map { "${it.title}: ${it.message}" },
            vehicleContext = vehicleContext,
            pastRepairs = pastRepairs,
            diagnosticFacts = facts.map { it.statement },
            engineeredFeatures = featureMap,
            operatingStates = opStates.distinct(),
            dataQualityScore = quality.score,
            staleSensors = quality.staleSensors,
            ltftBank1 = frame.ltftBank1,
            stftBank2 = frame.stftBank2,
            ltftBank2 = frame.ltftBank2,
        )
    }

    private fun computeTrends(frames: List<ObdFrame>): Map<String, String> {
        if (frames.size < 5) return emptyMap()
        val recent = frames.takeLast(20)
        val trends = mutableMapOf<String, String>()
        fun trend(label: String, extractor: (ObdFrame) -> Double?) {
            val values = recent.mapNotNull(extractor)
            if (values.size < 3) return
            val first = values.take(values.size / 2).average()
            val second = values.drop(values.size / 2).average()
            val diff = second - first
            trends[label] = when {
                diff > 2.0 -> "rising"
                diff < -2.0 -> "falling"
                else -> "stable"
            }
        }
        trend("rpm") { it.rpm }
        trend("fuelTrim") { it.fuelTrim }
        trend("coolantTemp") { it.coolantTemp }
        trend("o2Voltage") { it.o2Voltage }
        trend("engineLoad") { it.engineLoad }
        trend("mafRate") { it.mafRate }
        return trends
    }

    private fun tryParseStructuredJson(json: String, rawText: String): StructuredDiagnosis? {
        if (json.isBlank()) return null
        return try {
            snakeCaseJson.decodeFromString<StructuredDiagnosis>(json)
                .copy(rawMarkdown = rawText.ifBlank { null })
        } catch (e: Exception) {
            Timber.tag("HubAI").w("Agent structured JSON parse failed: ${e.message}")
            null
        }
    }

    private fun tryParseStructured(raw: String): StructuredDiagnosis {
        val trimmed = raw.trim()
        val jsonCandidate = if (trimmed.startsWith("{")) {
            trimmed
        } else {
            val start = trimmed.indexOf("```json")
            val end = trimmed.lastIndexOf("```")
            if (start >= 0 && end > start) trimmed.substring(start + 7, end).trim() else null
        }
        if (jsonCandidate != null) {
            try {
                return lenientJson.decodeFromString<StructuredDiagnosis>(jsonCandidate)
                    .copy(rawMarkdown = raw)
            } catch (_: Exception) { }
        }
        val lines = raw.lines()
        val summary = lines.firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim() ?: ""
        return StructuredDiagnosis(summary = summary, rawMarkdown = raw)
    }

    override fun onCleared() {
        frameCollectionJob?.cancel()
        aiRefreshJob?.cancel()
        super.onCleared()
    }
}
