package com.fullthrottlediag.app.core.bt

/**
 * DTC scan result covering all three OBD2 code categories.
 * Populated once on adapter connect (not on every poll frame).
 */
data class DtcReadResult(
    val stored:    List<String> = emptyList(),  // Mode 03
    val pending:   List<String> = emptyList(),  // Mode 07
    val permanent: List<String> = emptyList(),  // Mode 0A
    val freezeFrame: ObdFrame?  = null,         // Mode 02
) {
    /** Union of all categories, deduplicated. */
    val all: List<String> get() = (stored + pending + permanent).distinct()
}

/**
 * Outcome of a Mode 04 ("clear DTCs") request. Surfaces a human-readable
 * reason on failure so the UI can explain *why* the ECU refused (negative
 * response, NO DATA, key state, etc.) rather than silently failing.
 */
sealed class ClearDtcResult {
    data object Success : ClearDtcResult()
    data class Failure(val message: String) : ClearDtcResult()
}

/**
 * Discovered ECU on the vehicle's CAN bus.
 *
 * Populated by [com.fullthrottlediag.app.core.bt.ObdBluetoothService.scanNetworkModules],
 * which sweeps the 11-bit CAN address range (0x700–0x7FF) and records every
 * address that responds to a UDS `3E 00` (TesterPresent) or to OBD-II Mode 03.
 *
 * `address` is the request CAN ID we sent to (e.g. `0x7E0` for the engine ECU).
 * `displayName` is a friendly label inferred from the address (e.g. "Engine
 * ECU", "Transmission", "Body Control") when it falls inside a known range.
 * `dtcCodes` are the Mode 03 stored codes that came back from this module —
 * empty when none were reported or the module didn't answer Mode 03.
 */
data class EcuModule(
    val address: Int,
    val displayName: String,
    val responded: Boolean,
    val dtcCodes: List<String> = emptyList(),
) {
    /** "0x7E0" formatted address for UI / logs. */
    val addressHex: String get() = "0x%03X".format(address)
}

/**
 * One-time vehicle info read at session start — Mode 09 (VIN, CalID, CVN, ECU Name)
 * plus Mode 01 PIDs that are effectively static (OBD standard, fuel type, max values).
 * Null values mean "not supported by this vehicle" or "not yet read".
 */
data class VehicleInfo(
    val vin: String? = null,
    val calibrationIds: List<String> = emptyList(),   // Mode 09 PID 04
    val calibrationVerificationNumbers: List<String> = emptyList(), // Mode 09 PID 06
    val ecuName: String? = null,                      // Mode 09 PID 0A
    val obdStandard: String? = null,                  // Mode 01 PID 1C
    val fuelType: String? = null,                     // Mode 01 PID 51
    val supportedMode01Pids: Set<Int> = emptySet(),   // bit-decoded from PID 00/20/40/60/80/A0
    val supportedMode09Pids: Set<Int> = emptySet(),   // bit-decoded from Mode 09 PID 00
    val maxEquivalenceRatio: Double? = null,          // PID 4F byte A
    val maxO2Voltage: Double? = null,                 // PID 4F byte B
    val maxO2Current: Double? = null,                 // PID 4F byte C
    val maxIntakeMapPressure: Double? = null,         // PID 4F byte D
    val maxMafRate: Double? = null,                   // PID 50
    val engineReferenceTorque: Double? = null,        // PID 63 (N·m) — static per engine
    val emissionRequirements: String? = null,         // PID 5F
    /**
     * ECUs discovered by [com.fullthrottlediag.app.core.bt.ObdBluetoothService.scanNetworkModules].
     * Empty until a network scan is performed (lazy — not run on every connect
     * because the sweep takes 5–10 seconds).
     */
    val discoveredModules: List<EcuModule> = emptyList(),
)

/**
 * One live frame of OBD-II data. Every field is nullable — the polling loop
 * decides which PIDs to request (gated by the discovered supported-PID set)
 * and a parser miss leaves the field null.
 *
 * Field ordering mirrors SAE J1979 PID hex where possible, grouped by subsystem.
 */
data class ObdFrame(
    val timestamp: Long = System.currentTimeMillis(),

    // ── Engine core (0x04–0x11) ──────────────────────────────────────────
    val engineLoad: Double?   = null,   // PID 04 — %
    val coolantTemp: Double?  = null,   // PID 05 — °C
    val fuelTrim: Double?     = null,   // PID 06 — STFT B1 %
    val ltftBank1: Double?    = null,   // PID 07 — %
    val stftBank2: Double?    = null,   // PID 08 — %
    val ltftBank2: Double?    = null,   // PID 09 — %
    val fuelPressureGauge: Double? = null, // PID 0A — kPa (gauge, 0–765)
    val fuelPressure: Double? = null,   // PID 0B — Intake manifold pressure (MAP), kPa
    val rpm: Double?          = null,   // PID 0C — rpm
    val speed: Double?        = null,   // PID 0D — km/h (converted to mph by UI if desired)
    val timingAdvance: Double? = null,  // PID 0E — °
    val intakeTemp: Double?   = null,   // PID 0F — °C
    val mafRate: Double?      = null,   // PID 10 — g/s
    val throttlePos: Double?  = null,   // PID 11 — %

    // ── Fuel status + secondary air (0x03, 0x12) ─────────────────────────
    val fuelSystemStatus1: Int? = null, // PID 03 byte A — bit encoded
    val fuelSystemStatus2: Int? = null, // PID 03 byte B — bit encoded
    val secondaryAirStatus: Int? = null, // PID 12 — bit encoded

    // ── O2 sensors narrow-band (0x14–0x1B) ────────────────────────────────
    val o2Voltage: Double?    = null,   // PID 14 — B1S1 V
    val o2DownstreamB1S2: Double? = null, // PID 15 — V
    val o2UpstreamB2S1: Double?   = null, // PID 18 — V
    val o2DownstreamB2S2: Double? = null, // PID 19 — V
    val o2SensorsPresent: Int? = null,  // PID 13 — bit-encoded 2-bank layout
    val o2SensorsPresent4: Int? = null, // PID 1D — bit-encoded 4-bank layout

    // ── Runtime + MIL (0x1E, 0x1F, 0x21, 0x4D, 0x4E) ─────────────────────
    val auxInputStatus: Int?  = null,   // PID 1E — PTO etc
    val runTime: Double?      = null,   // PID 1F — seconds
    val distanceWithMil: Double? = null,// PID 21 — km
    val timeRunWithMil: Double? = null, // PID 4D — min
    val timeSinceCodesCleared: Double? = null, // PID 4E — min
    val warmupsSinceCleared: Int? = null, // PID 30 — count
    val distanceSinceCleared: Double? = null, // PID 31 — km

    // ── Fuel rail + purge + EVAP (0x22, 0x23, 0x2C–0x34, 0x59) ───────────
    val fuelRailPressureVacuum: Double? = null, // PID 22 — kPa
    val fuelRailGaugePressure: Double? = null,  // PID 23 — kPa
    val commandedEgr: Double? = null,   // PID 2C — %
    val egrError: Double?     = null,   // PID 2D — %
    val commandedPurge: Double? = null, // PID 2E — %
    val fuelLevel: Double?     = null,  // PID 2F — %
    val evapVaporPressure: Double? = null, // PID 32 — Pa (signed)
    val barometric: Double?    = null,  // PID 33 — kPa
    val fuelRailAbsPressure: Double? = null, // PID 59 — kPa

    // ── Wideband O2 (0x24–0x2B lambda+V; 0x34–0x3B lambda+mA) ────────────
    val widebandO2_1_Lambda: Double? = null, // PID 24 / 34 — ratio (λ)
    val widebandO2_1_Voltage: Double? = null, // PID 24 — V
    val widebandO2_1_Current: Double? = null, // PID 34 — mA
    val widebandO2_2_Lambda: Double? = null, // PID 25 — ratio
    val widebandO2_2_Voltage: Double? = null, // PID 25 — V
    val widebandO2_2_Current: Double? = null, // PID 35 — mA

    // ── Catalyst temps (0x3C–0x3F) ───────────────────────────────────────
    val catTempB1S1: Double? = null,    // PID 3C — °C
    val catTempB2S1: Double? = null,    // PID 3D — °C
    val catTempB1S2: Double? = null,    // PID 3E — °C
    val catTempB2S2: Double? = null,    // PID 3F — °C

    // ── Electrical + load + AFR (0x42–0x4C) ─────────────────────────────
    val voltage: Double?      = null,   // PID 42 — V (control module voltage)
    val absoluteLoad: Double? = null,   // PID 43 — %
    val commandedAfr: Double? = null,   // PID 44 — λ × 14.7
    val relativeThrottle: Double? = null, // PID 45 — %
    val ambientTemp: Double?  = null,   // PID 46 — °C
    val absoluteThrottleB: Double? = null, // PID 47 — %
    val absoluteThrottleC: Double? = null, // PID 48 — %
    val accelPedal: Double?   = null,   // PID 49 — APP-D (technically; naming kept for back-compat)
    val accelPedalD: Double?  = null,   // PID 4A — APP-E %
    val accelPedalF: Double?  = null,   // PID 4B — APP-F %
    val commandedThrottleActuator: Double? = null, // PID 4C — %

    // ── Secondary O2 trims + fuel system meta (0x51–0x5B) ────────────────
    val ethanolFuelPct: Double? = null, // PID 52 — %
    val absoluteEvapVaporPressure: Double? = null, // PID 53 — kPa
    val evapVaporPressureWide: Double? = null, // PID 54 — Pa signed (wide-range)
    val shortTrimSecondaryB1B3: Double? = null, // PID 55 — %
    val longTrimSecondaryB1B3: Double? = null,  // PID 56 — %
    val shortTrimSecondaryB2B4: Double? = null, // PID 57 — %
    val longTrimSecondaryB2B4: Double? = null,  // PID 58 — %
    val relativeAccelPedal: Double? = null, // PID 5A — %
    val hybridBatteryLife: Double? = null,  // PID 5B — %

    // ── Oil / fuel timing / fuel rate (0x5C–0x5E) ───────────────────────
    val oilTemp: Double?       = null,  // PID 5C — °C
    val fuelInjectionTiming: Double? = null, // PID 5D — °
    val fuelRate: Double?      = null,  // PID 5E — L/h

    // ── Torque suite (0x61–0x64) ─────────────────────────────────────────
    val driverDemandTorque: Double? = null, // PID 61 — %
    val actualEngineTorque: Double? = null, // PID 62 — %
    val engineReferenceTorque: Double? = null, // PID 63 — N·m (usually static)
    val enginePercentTorqueIdle: Double? = null, // PID 64 byte A — %
    val enginePercentTorquePoint1: Double? = null, // PID 64 byte B — %

    // ── Turbo / boost / CAC (0x70–0x7C) ──────────────────────────────────
    val boostPressureCommanded: Double? = null, // PID 70 — kPa
    val boostPressureActual: Double? = null,    // PID 70 sensor B — kPa
    val wastegateControl: Double? = null,       // PID 72 — %
    val turboInletPressure: Double? = null,     // PID 6F — kPa
    val exhaustPressure: Double? = null,        // PID 73 — kPa
    val turboRpm: Double? = null,               // PID 74 — rpm
    val turboTempA: Double? = null,             // PID 75 — °C
    val chargeAirCoolerTemp: Double? = null,    // PID 77 — °C
    val exhaustGasTempB1: Double? = null,       // PID 78 — °C
    val exhaustGasTempB2: Double? = null,       // PID 79 — °C
    val dpfInletPressure: Double? = null,       // PID 7B — kPa
    val dpfTemp: Double? = null,                // PID 7C — °C

    // ── NOx / DEF / hybrid (0x83, 0x86, 0x9A, 0x9B) ──────────────────────
    val noxSensor1: Double? = null,             // PID 83 — ppm
    val particulateMatter: Double? = null,      // PID 86 — mg/m³
    val hybridBatteryVoltage: Double? = null,   // PID 9A — V
    val dieselExhaustFluid: Double? = null,     // PID 9B — %

    // ── Extended (0xA2–0xA6) ─────────────────────────────────────────────
    val cylinderFuelRate: Double? = null,       // PID A2 — mg/stroke
    val transmissionGear: Double? = null,       // PID A4 — gear ratio / index
    val odometer: Double? = null,               // PID A6 — km
    val throttlePosG: Double? = null,           // PID 8D — %

    // ── Adapter hardware voltage (ATRV) ─────────────────────────────
    val adapterBatteryVoltage: Double? = null, // Direct ADC on OBD pin 16

    /**
     * Phase 4 — OEM-enhanced PID values (mode 22 / UDS, manufacturer-specific). Keyed
     * by short identifiers like `misfire_cyl_1`, `cam_intake_actual`, `wheel_speed_lf`,
     * `boost_actual`, etc. Empty until an [OemPidProvider] for the connected vehicle's
     * make is selected.
     */
    val oemValues: Map<String, Double> = emptyMap(),
    val dtcCodes: List<String> = emptyList(),
)
