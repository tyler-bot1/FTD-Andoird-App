package com.fullthrottlediag.app.core.bt

import timber.log.Timber

/**
 * OBDLink MX+ (STN1170) command strings and Mode 01 / 02 / 09 response parsers.
 * Every parser returns null on any decode failure — callers must handle null gracefully.
 *
 * Docs: ISO 15031-5 / SAE J1979. PID bit-decoding for supported sets follows
 * the standard "highest bit of byte A = next-sector PID 00/20/40…" convention.
 */
object ObdProtocol {

    // ── ELM327 / STN init sequence ───────────────────────────────────────────
    val INIT_COMMANDS = listOf(
        "ATZ",      // Reset (adapter reboots — needs extra delay before next cmd)
        "ATE0",     // Echo off
        "ATL0",     // Linefeeds off
        "ATS0",     // Spaces off
        "ATH0",     // Headers off
        "ATAL",     // Allow long (>7-byte) responses — needed for multi-frame DTC / VIN
        "ATSTFF",   // Max OBD response timeout (~1s) so SEARCHING/ECU replies finish before next cmd
        "ATSP0",    // Auto-detect protocol — first live PID poll negotiates with ECU
    )

    // ── Capability discovery PIDs (each returns bitmap of next 32 supported PIDs) ──
    val SUPPORT_PROBE_PIDS = listOf(
        "0100", "0120", "0140", "0160", "0180", "01A0", "01C0",
    )

    /** Mode 09 PID 00 — bitmap of supported Mode 09 PIDs. */
    const val MODE09_SUPPORT_PROBE = "0900"

    const val DTC_REQUEST   = "03"    // Mode 03: stored DTCs
    const val DTC_PENDING   = "07"    // Mode 07: pending DTCs
    const val DTC_PERMANENT = "0A"    // Mode 0A: permanent DTCs (OBD2 2010+)
    const val DTC_CLEAR     = "04"    // Mode 04: clear DTCs
    const val VIN_REQUEST   = "0902"  // Mode 09 PID 02: Vehicle Identification Number
    const val CALID_REQUEST = "0904"  // Mode 09 PID 04: Calibration IDs
    const val CVN_REQUEST   = "0906"  // Mode 09 PID 06: Calibration Verification Numbers
    const val ECU_NAME_REQUEST = "090A" // Mode 09 PID 0A: ECU name
    const val READINESS_REQUEST = "0101" // Mode 01 PID 01: readiness monitors + DTC count

    /**
     * Every Mode 01 PID with a fixed data-byte count. Used by [bytesMode01Pid]
     * to know how many payload nibbles to grab when the ELM response contains
     * concatenated PID replies from multiple ECUs or frames.
     */
    private val PID_DATA_BYTES: Map<String, Int> = mapOf(
        "00" to 4, "01" to 4, "20" to 4, "40" to 4, "60" to 4, "80" to 4, "A0" to 4, "C0" to 4,
        "02" to 2, "03" to 2, "04" to 1, "05" to 1, "06" to 1, "07" to 1, "08" to 1, "09" to 1,
        "0A" to 1, "0B" to 1, "0C" to 2, "0D" to 1, "0E" to 1, "0F" to 1, "10" to 2, "11" to 1,
        "12" to 1, "13" to 1,
        "14" to 2, "15" to 2, "16" to 2, "17" to 2, "18" to 2, "19" to 2, "1A" to 2, "1B" to 2,
        "1C" to 1, "1D" to 1, "1E" to 1, "1F" to 2,
        "21" to 2, "22" to 2, "23" to 2,
        "24" to 4, "25" to 4, "26" to 4, "27" to 4, "28" to 4, "29" to 4, "2A" to 4, "2B" to 4,
        "2C" to 1, "2D" to 1, "2E" to 1, "2F" to 1, "30" to 1, "31" to 2, "32" to 2, "33" to 1,
        "34" to 4, "35" to 4, "36" to 4, "37" to 4, "38" to 4, "39" to 4, "3A" to 4, "3B" to 4,
        "3C" to 2, "3D" to 2, "3E" to 2, "3F" to 2,
        "42" to 2, "43" to 2, "44" to 2, "45" to 1, "46" to 1, "47" to 1, "48" to 1, "49" to 1,
        "4A" to 1, "4B" to 1, "4C" to 1, "4D" to 2, "4E" to 2, "4F" to 4, "50" to 4,
        "51" to 1, "52" to 1, "53" to 2, "54" to 2, "55" to 2, "56" to 2, "57" to 2, "58" to 2,
        "59" to 2, "5A" to 1, "5B" to 1, "5C" to 1, "5D" to 2, "5E" to 2, "5F" to 1,
        "61" to 1, "62" to 1, "63" to 2, "64" to 5,
        "6B" to 5, "6C" to 5, "6D" to 11, "6E" to 9, "6F" to 3,
        "70" to 9, "71" to 9, "72" to 9, "73" to 5, "74" to 5, "75" to 7, "76" to 7, "77" to 5,
        "78" to 9, "79" to 9, "7A" to 7, "7B" to 7, "7C" to 9, "7D" to 7, "7E" to 7,
        "83" to 5, "86" to 5, "87" to 5, "8D" to 1,
        "9A" to 6, "9B" to 2,
        "A2" to 2, "A4" to 4, "A6" to 4,
    )

    // ── Response parsers ─────────────────────────────────────────────────────

    /** Strips whitespace, removes ELM prompts (">" or "NO DATA") and returns clean hex. */
    private fun clean(raw: String): String =
        raw.replace("\\s+".toRegex(), "").replace(">", "").uppercase()

    private fun hexBytes(clean: String): List<Int>? {
        if (clean.length < 4 || clean == "NODATA" || clean == "ERROR" || clean == "UNABLE") return null
        return try {
            (0 until clean.length step 2).map { clean.substring(it, it + 2).toInt(16) }
        } catch (_: Exception) { null }
    }

    /**
     * ELM often prefixes lines (SEARCHING…, CAN headers, frame indices). Mode 01 positive
     * responses contain `41` + two-digit PID + payload. Extract that slice before decoding.
     */
    private fun bytesMode01Pid(raw: String, pidHex: String): List<Int>? {
        val pid = pidHex.uppercase().padStart(2, '0')
        val dataBytes = PID_DATA_BYTES[pid] ?: 2
        val dataHexLen = dataBytes * 2
        val compact = raw.replace(Regex("[\\s>\r\n\u0000]"), "").uppercase()
        if (compact.contains("NODATA")) return null
        val pattern = Regex("41$pid([0-9A-F]{$dataHexLen})")
        val m = pattern.find(compact) ?: return null
        return hexBytes("41$pid${m.groupValues[1]}")
    }

    private fun payloadBytes(bytes: List<Int>?): List<Int>? {
        if (bytes == null || bytes.size < 3) return null
        return bytes.drop(2)
    }

    /**
     * Decode a Mode 01 PID-support bitmap (PIDs 00, 20, 40, 60, 80, A0, C0).
     * Each returns a 32-bit mask: byte A bit 7 = (base+1) supported, byte D bit 0 = (base+32).
     * Returns a set of absolute PID numbers (integers 0x01..0xE0).
     *
     * [baseCommand] is e.g. "0100" → base = 0x00, so bits map to PIDs 0x01..0x20.
     */
    fun parseSupportedPids(raw: String, baseCommand: String): Set<Int> {
        val basePidHex = baseCommand.takeLast(2)
        val basePid = basePidHex.toIntOrNull(16) ?: return emptySet()
        val bytes = bytesMode01Pid(raw, basePidHex) ?: return emptySet()
        val payload = payloadBytes(bytes) ?: return emptySet()
        if (payload.size < 4) return emptySet()
        val supported = mutableSetOf<Int>()
        for (byteIdx in 0..3) {
            val byte = payload[byteIdx]
            for (bitIdx in 0..7) {
                val isSet = byte and (0x80 shr bitIdx) != 0
                if (isSet) {
                    // bit 7 of byte 0 → PID base+1, bit 6 of byte 0 → PID base+2, ...
                    val offset = byteIdx * 8 + bitIdx + 1
                    supported.add(basePid + offset)
                }
            }
        }
        return supported
    }

    /** Parse Mode 09 PID 00 support bitmap (same layout as Mode 01 but with 49 echo). */
    fun parseMode09SupportedPids(raw: String): Set<Int> {
        val compact = raw.replace(Regex("[\\s>\r\n\u0000]"), "").uppercase()
        val m = Regex("4900([0-9A-F]{8})").find(compact) ?: return emptySet()
        val bytes = hexBytes("4900${m.groupValues[1]}") ?: return emptySet()
        val payload = payloadBytes(bytes) ?: return emptySet()
        if (payload.size < 4) return emptySet()
        val supported = mutableSetOf<Int>()
        for (byteIdx in 0..3) {
            val byte = payload[byteIdx]
            for (bitIdx in 0..7) {
                if (byte and (0x80 shr bitIdx) != 0) {
                    supported.add(byteIdx * 8 + bitIdx + 1)
                }
            }
        }
        return supported
    }

    fun parseRpm(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "0C") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 4.0
    }

    fun parseSpeed(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "0D") ?: return null
        if (bytes.size < 3) return null
        return bytes[2].toDouble()
    }

    fun parseCoolantTemp(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "05") ?: return null
        if (bytes.size < 3) return null
        return bytes[2].toDouble() - 40
    }

    fun parseIntakeTemp(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "0F") ?: return null
        if (bytes.size < 3) return null
        return bytes[2].toDouble() - 40
    }

    fun parseThrottlePos(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "11") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseMafRate(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "10") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 100.0
    }

    fun parseO2Voltage(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "14") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] / 200.0
    }

    fun parseFuelTrim(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "06") ?: return null
        if (bytes.size < 3) return null
        return (bytes[2] - 128) * 100.0 / 128.0
    }

    fun parseFuelTrimPid(raw: String, pidHex: String): Double? {
        val bytes = bytesMode01Pid(raw, pidHex) ?: return null
        if (bytes.size < 3) return null
        return (bytes[2] - 128) * 100.0 / 128.0
    }

    fun parseTimingAdvance(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "0E") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] / 2.0 - 64.0
    }

    fun parseEngineLoad(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "04") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseFuelPressure(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "0B") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 3.0  // kPa (MAP-style PID 0B)
    }

    /** PID 0A — fuel line gauge pressure (0–765 kPa). Distinct from MAP at PID 0B. */
    fun parseFuelGaugePressure(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "0A") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 3.0
    }

    fun parseVoltage(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "42") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 1000.0
    }

    fun parseFuelLevel(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "2F") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseAmbientTemp(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "46") ?: return null
        if (bytes.size < 3) return null
        return bytes[2].toDouble() - 40
    }

    fun parseOilTemp(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "5C") ?: return null
        if (bytes.size < 3) return null
        return bytes[2].toDouble() - 40
    }

    fun parseBarometric(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "33") ?: return null
        if (bytes.size < 3) return null
        return bytes[2].toDouble()
    }

    fun parseRunTime(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "1F") ?: return null
        if (bytes.size < 4) return null
        return (bytes[2] * 256.0) + bytes[3]
    }

    fun parseAccelPedal(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "49") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseFuelRate(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "5E") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) * 0.05
    }

    fun parseCommandedEgr(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "2C") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseEgrError(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "2D") ?: return null
        if (bytes.size < 3) return null
        return (bytes[2] - 128) * 100.0 / 128.0
    }

    fun parseCommandedPurge(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "2E") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseEvapVaporPressure(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "32") ?: return null
        if (bytes.size < 4) return null
        val raw16 = (bytes[2] shl 8) or bytes[3]
        val signed = if (raw16 >= 0x8000) raw16 - 0x10000 else raw16
        return signed * 0.25
    }

    fun parseAbsoluteLoad(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "43") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) * 100.0 / 255.0
    }

    /** PID 44 — commanded equivalence ratio (λ). Callers multiply ×14.7 for AFR. */
    fun parseCommandedEquivRatio(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "44") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 32768.0
    }

    fun parseRelativeThrottle(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "45") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseAbsoluteThrottleB(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "47") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseAbsoluteThrottleC(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "48") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseAccelPedalD(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "4A") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseAccelPedalF(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "4B") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseCommandedThrottleActuator(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "4C") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseO2DownstreamB1S2(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "15") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] / 200.0
    }

    fun parseO2UpstreamB2S1(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "18") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] / 200.0
    }

    fun parseO2DownstreamB2S2(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "19") ?: return null
        if (bytes.size < 3) return null
        return bytes[2] / 200.0
    }

    // ── Distance + warmups (PID 21, 30, 31, 4D, 4E) ──────────────────────
    fun parseDistanceWithMil(raw: String): Double? = word(raw, "21")
    fun parseWarmupsSinceCleared(raw: String): Int? = byteA(raw, "30")
    fun parseDistanceSinceCleared(raw: String): Double? = word(raw, "31")
    fun parseTimeRunWithMil(raw: String): Double? = word(raw, "4D")
    fun parseTimeSinceCodesCleared(raw: String): Double? = word(raw, "4E")

    // ── Fuel rail + wideband O2 (PID 22, 23, 24–2B, 34–3B) ───────────────
    /** PID 22 — fuel rail pressure relative to manifold vacuum. ((A*256)+B)*0.079 kPa. */
    fun parseFuelRailPressureVacuum(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "22") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) * 0.079
    }
    /** PID 23 — fuel rail gauge pressure (diesel / direct injection). ((A*256)+B)*10 kPa. */
    fun parseFuelRailGaugePressure(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "23") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) * 10.0
    }
    /** PID 59 — fuel rail absolute pressure. ((A*256)+B)*10 kPa. */
    fun parseFuelRailAbsPressure(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "59") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) * 10.0
    }

    /**
     * Wideband O2 sensor PIDs 24–2B (voltage) and 34–3B (current).
     * 24–2B layout: (A B) = 2/65536 * word → lambda; (C D) = 8/65536 * word → volts.
     * 34–3B layout: (A B) = 2/65536 * word → lambda; (C D) signed → mA (center 0x8000).
     */
    data class WidebandVolt(val lambda: Double, val voltage: Double)
    data class WidebandCurrent(val lambda: Double, val currentMa: Double)

    fun parseWidebandVolt(raw: String, pidHex: String): WidebandVolt? {
        val bytes = bytesMode01Pid(raw, pidHex) ?: return null
        if (bytes.size < 6) return null
        val lambdaWord = (bytes[2] shl 8) or bytes[3]
        val voltWord = (bytes[4] shl 8) or bytes[5]
        val lambda = lambdaWord * 2.0 / 65536.0
        val voltage = voltWord * 8.0 / 65536.0
        return WidebandVolt(lambda, voltage)
    }

    fun parseWidebandCurrent(raw: String, pidHex: String): WidebandCurrent? {
        val bytes = bytesMode01Pid(raw, pidHex) ?: return null
        if (bytes.size < 6) return null
        val lambdaWord = (bytes[2] shl 8) or bytes[3]
        val currentWord = (bytes[4] shl 8) or bytes[5]
        val lambda = lambdaWord * 2.0 / 65536.0
        val signed = if (currentWord >= 0x8000) currentWord - 0x10000 else currentWord
        val currentMa = signed / 256.0
        return WidebandCurrent(lambda, currentMa)
    }

    // ── Catalyst temperatures (PID 3C–3F) ────────────────────────────────
    /** ((A*256)+B) / 10 - 40 → °C. */
    fun parseCatalystTemp(raw: String, pidHex: String): Double? {
        val bytes = bytesMode01Pid(raw, pidHex) ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 10.0 - 40.0
    }

    // ── Ethanol, hybrid battery, DPF, NOx, PM, EGT ────────────────────────
    fun parseEthanolPct(raw: String): Double? = byteA(raw, "52")?.let { it * 100.0 / 255.0 }
    fun parseHybridBatteryLife(raw: String): Double? = byteA(raw, "5B")?.let { it * 100.0 / 255.0 }
    fun parseFuelInjectionTiming(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "5D") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 128.0 - 210.0
    }

    // ── Torque suite (PID 61, 62, 63, 64) ────────────────────────────────
    fun parseDriverDemandTorque(raw: String): Double? = byteA(raw, "61")?.let { it.toDouble() - 125.0 }
    fun parseActualTorque(raw: String): Double? = byteA(raw, "62")?.let { it.toDouble() - 125.0 }
    fun parseReferenceTorque(raw: String): Double? = word(raw, "63")

    // ── Turbo suite (PID 70, 72, 73, 74, 75, 77, 78, 79, 7B, 7C) ─────────
    /** PID 70 — boost pressure control. Returns Pair(commandedKPa, actualKPa). */
    fun parseBoostPressure(raw: String): Pair<Double, Double>? {
        val bytes = bytesMode01Pid(raw, "70") ?: return null
        if (bytes.size < 7) return null
        val commanded = ((bytes[3] * 256.0) + bytes[4]) * 0.03125
        val actual = ((bytes[5] * 256.0) + bytes[6]) * 0.03125
        return commanded to actual
    }

    fun parseWastegateControl(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "72") ?: return null
        if (bytes.size < 5) return null
        return ((bytes[3] * 256.0) + bytes[4]) * 100.0 / 65535.0
    }

    fun parseExhaustPressure(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "73") ?: return null
        if (bytes.size < 5) return null
        return ((bytes[3] * 256.0) + bytes[4]) * 0.01
    }

    fun parseTurboRpm(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "74") ?: return null
        if (bytes.size < 5) return null
        return ((bytes[3] * 256.0) + bytes[4]) * 10.0
    }

    /** PID 77 — charge air cooler temperature. Two sensors; we return sensor A °C. */
    fun parseCacTemp(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "77") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 10.0 - 40.0
    }

    /** PID 78 / 79 — EGT per bank. Returns first sensor's °C. */
    fun parseExhaustTemp(raw: String, pidHex: String): Double? {
        val bytes = bytesMode01Pid(raw, pidHex) ?: return null
        if (bytes.size < 5) return null
        return ((bytes[3] * 256.0) + bytes[4]) / 10.0 - 40.0
    }

    fun parseDpfTemp(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "7C") ?: return null
        if (bytes.size < 5) return null
        return ((bytes[3] * 256.0) + bytes[4]) / 10.0 - 40.0
    }

    // ── Hybrid / odometer / trans ─────────────────────────────────────────
    fun parseHybridBatteryVoltage(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "9A") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 100.0
    }

    fun parseDef(raw: String): Double? = byteA(raw, "9B")?.let { it * 100.0 / 255.0 }

    fun parseOdometer(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "A6") ?: return null
        if (bytes.size < 6) return null
        val raw32 = ((bytes[2].toLong() and 0xFF) shl 24) or
            ((bytes[3].toLong() and 0xFF) shl 16) or
            ((bytes[4].toLong() and 0xFF) shl 8) or
            (bytes[5].toLong() and 0xFF)
        return raw32 * 0.1
    }

    fun parseOilTempPid64(raw: String): Double? = null  // placeholder — not a standard PID

    // ── Mode 01 PID 03 — fuel system status (bit-encoded byte pair) ─────
    fun parseFuelSystemStatus(raw: String): Pair<Int, Int>? {
        val bytes = bytesMode01Pid(raw, "03") ?: return null
        if (bytes.size < 4) return null
        return bytes[2] to bytes[3]
    }

    // ── Mode 01 PID 1C — OBD standard conformance byte ──────────────────
    fun parseObdStandard(raw: String): String? {
        val b = byteA(raw, "1C") ?: return null
        return when (b) {
            1 -> "OBD-II (CARB)"
            2 -> "OBD (EPA)"
            3 -> "OBD and OBD-II"
            4 -> "OBD-I"
            5 -> "Not OBD compliant"
            6 -> "EOBD"
            7 -> "EOBD and OBD-II"
            8 -> "EOBD and OBD"
            9 -> "EOBD, OBD, OBD-II"
            10 -> "JOBD"
            11 -> "JOBD and OBD-II"
            12 -> "JOBD and EOBD"
            13 -> "JOBD, EOBD, OBD-II"
            17 -> "EMD"
            18 -> "EMD+"
            19 -> "HD OBD-C"
            20 -> "HD OBD"
            21 -> "WWH OBD"
            23 -> "HD EOBD-I"
            24 -> "HD EOBD-I N"
            25 -> "HD EOBD-II"
            26 -> "HD EOBD-II N"
            28 -> "OBDBr-1"
            29 -> "OBDBr-2"
            30 -> "KOBD"
            31 -> "IOBD-I"
            32 -> "IOBD-II"
            33 -> "HD EOBD-VI"
            else -> "Standard $b"
        }
    }

    // ── Mode 01 PID 51 — fuel type (single byte enum) ────────────────────
    fun parseFuelType(raw: String): String? {
        val b = byteA(raw, "51") ?: return null
        return when (b) {
            0 -> "Not available"
            1 -> "Gasoline"
            2 -> "Methanol"
            3 -> "Ethanol"
            4 -> "Diesel"
            5 -> "LPG"
            6 -> "CNG"
            7 -> "Propane"
            8 -> "Electric"
            9 -> "Bifuel gasoline"
            10 -> "Bifuel methanol"
            11 -> "Bifuel ethanol"
            12 -> "Bifuel LPG"
            13 -> "Bifuel CNG"
            14 -> "Bifuel propane"
            15 -> "Bifuel electric"
            16 -> "Bifuel mixed electric / combustion"
            17 -> "Hybrid gasoline"
            18 -> "Hybrid ethanol"
            19 -> "Hybrid diesel"
            20 -> "Hybrid electric"
            21 -> "Hybrid mixed electric / combustion"
            22 -> "Hybrid regenerative"
            else -> "Type $b"
        }
    }

    /** Mode 01 PID 5F — emission requirements enum. */
    fun parseEmissionRequirements(raw: String): String? {
        val b = byteA(raw, "5F") ?: return null
        return when (b) {
            0x0E -> "EU / Heavy-Duty"
            0x14 -> "EU / Light-Duty"
            0x1E -> "EPA"
            0x28 -> "CARB"
            0x32 -> "JOBD"
            else -> "Requirement 0x${"%02X".format(b)}"
        }
    }

    // ── Mode 09 CalID / CVN / ECU name ───────────────────────────────────

    /** Parse Mode 09 PID 04 — Calibration IDs. Each CalID is 16 ASCII bytes, count in first byte. */
    fun parseCalibrationIds(raw: String): List<String> {
        val hex = multiFrameHex(raw, "4904") ?: return emptyList()
        if (hex.length < 2) return emptyList()
        val countByte = hex.substring(0, 2).toIntOrNull(16) ?: return emptyList()
        val body = hex.substring(2)
        val ids = mutableListOf<String>()
        var i = 0
        while (i + 32 <= body.length && ids.size < countByte) {
            val slice = body.substring(i, i + 32)
            i += 32
            val chars = buildString {
                for (j in slice.indices step 2) {
                    val code = slice.substring(j, j + 2).toIntOrNull(16) ?: continue
                    if (code in 32..126) append(code.toChar())
                }
            }.trim()
            if (chars.isNotEmpty()) ids.add(chars)
        }
        return ids
    }

    /** Parse Mode 09 PID 06 — Calibration Verification Numbers (4 bytes each, count in byte A). */
    fun parseCalibrationVerificationNumbers(raw: String): List<String> {
        val hex = multiFrameHex(raw, "4906") ?: return emptyList()
        if (hex.length < 2) return emptyList()
        val countByte = hex.substring(0, 2).toIntOrNull(16) ?: return emptyList()
        val body = hex.substring(2)
        val cvns = mutableListOf<String>()
        var i = 0
        while (i + 8 <= body.length && cvns.size < countByte) {
            cvns.add(body.substring(i, i + 8))
            i += 8
        }
        return cvns
    }

    /** Parse Mode 09 PID 0A — ECU name (ASCII, 20 chars). */
    fun parseEcuName(raw: String): String? {
        val hex = multiFrameHex(raw, "490A") ?: return null
        val countByte = hex.substring(0, 2).toIntOrNull(16) ?: 1
        val body = hex.substring(2)
        val take = (countByte * 20 * 2).coerceAtMost(body.length)
        val chars = buildString {
            for (i in 0 until take step 2) {
                if (i + 2 > body.length) break
                val code = body.substring(i, i + 2).toIntOrNull(16) ?: continue
                if (code in 32..126) append(code.toChar())
            }
        }.trim()
        return chars.ifBlank { null }
    }

    /**
     * Collect hex payload bytes following the given Mode 09 response echo
     * (e.g. "4904" for CalID, "4906" for CVN, "490A" for ECU name). Handles
     * multi-line CAN ISO-TP frames prefixed with "N:".
     */
    private fun multiFrameHex(raw: String, serviceEcho: String): String? {
        val stripped = raw.uppercase()
            .replace(Regex("(?m)^\\s*[0-9A-F]{1,2}:\\s*"), "")
            .replace(Regex("[\\s>\r\n\u0000]"), "")
        if (stripped.contains("NODATA") || stripped.contains("ERROR") || stripped.contains("UNABLETOCONNECT")) return null
        val pattern = Regex("$serviceEcho([0-9A-F]+)")
        val matches = pattern.findAll(stripped).toList()
        if (matches.isEmpty()) return null
        return buildString { matches.forEach { append(it.groupValues[1]) } }
    }

    // ── Helpers for one-byte and word PIDs ──────────────────────────────
    private fun byteA(raw: String, pidHex: String): Int? {
        val bytes = bytesMode01Pid(raw, pidHex) ?: return null
        if (bytes.size < 3) return null
        return bytes[2]
    }
    private fun word(raw: String, pidHex: String): Double? {
        val bytes = bytesMode01Pid(raw, pidHex) ?: return null
        if (bytes.size < 4) return null
        return (bytes[2] * 256.0) + bytes[3]
    }

    // ── VIN (Mode 09 PID 02) ─────────────────────────────────────────────
    fun parseVin(raw: String): String? {
        if (raw.isBlank()) return null
        val stripped = raw.uppercase()
            .replace(Regex("(?m)^\\s*[0-9A-F]{1,2}:\\s*"), "")
            .replace(Regex("[\\s>\r\n\u0000]"), "")
        if (stripped.contains("NODATA") || stripped.contains("ERROR") || stripped.contains("UNABLETOCONNECT")) return null

        Timber.tag("ObdBt").d("parseVin stripped: '${stripped.take(120)}'")

        val chunks = Regex("4902[0-9A-F]{2}([0-9A-F]*)").findAll(stripped)
        val hexPayload = buildString {
            for (chunk in chunks) append(chunk.groupValues[1])
        }

        if (hexPayload.length < 34) {
            val directVin = raw.uppercase()
                .replace(Regex("[^A-HJ-NPR-Z0-9]"), "")
                .let { Regex("[A-HJ-NPR-Z0-9]{17}").find(it)?.value }
            if (directVin != null) {
                Timber.tag("ObdBt").d("parseVin fallback direct-ASCII match: $directVin")
                return directVin
            }
            Timber.tag("ObdBt").d("parseVin: hexPayload too short (${hexPayload.length} chars), raw='${raw.take(200)}'")
            return null
        }

        val vin = buildString {
            for (i in hexPayload.indices step 2) {
                if (i + 2 > hexPayload.length) break
                val code = hexPayload.substring(i, i + 2).toIntOrNull(16) ?: continue
                val c = code.toChar()
                if (c.isLetterOrDigit()) append(c)
            }
        }
        return if (vin.length >= 17) vin.take(17) else null
    }

    fun parseReadiness(raw: String): Map<String, Boolean> {
        val bytes = bytesMode01Pid(raw, "01") ?: return emptyMap()
        if (bytes.size < 6) return emptyMap()
        val supported = bytes[3]
        val incomplete = bytes[4]

        val monitors = mutableMapOf<String, Boolean>()
        val names = listOf("Misfire", "Fuel System", "Components",
            "Catalyst", "Heated Catalyst", "EVAP System", "Secondary Air",
            "O2 Sensor", "O2 Sensor Heater", "EGR/VVT")

        for (i in 0 until minOf(names.size, 8)) {
            val bit = 1 shl i
            if (supported and bit != 0) {
                monitors[names[i]] = (incomplete and bit == 0)
            }
        }
        return monitors
    }

    fun parseDtcs(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val upper = raw.uppercase()
        if (upper.contains("NODATA") || upper.contains("NO DATA") ||
            upper.contains("ERROR") || upper.contains("UNABLETOCONNECT") ||
            upper.contains("UNABLE TO CONNECT")) return emptyList()

        val stripped = upper
            .replace(Regex("(?m)^\\s*[0-9A-F]{1,2}:\\s*"), "")
            .replace(Regex("[\\s>\r\n\u0000]"), "")
        if (stripped.length < 4) return emptyList()

        val sids = listOf("43", "47", "4A")
        val sid = sids.firstOrNull { stripped.contains(it) } ?: return emptyList()
        val sidIdx = stripped.indexOf(sid)
        val afterSid = stripped.substring(sidIdx + 2)
        if (afterSid.length < 4) return emptyList()

        val noCb = decodeDtcPairs(afterSid)
        val withCb = if (afterSid.length >= 6) decodeDtcPairs(afterSid.substring(2)) else emptyList()

        val result = if (withCb.size > noCb.size) withCb else noCb

        Timber.tag("ObdBt").d(
            "parseDtcs sid=$sid noCb=${noCb.size}$noCb withCb=${withCb.size}$withCb → ${result.size}$result"
        )
        return result
    }

    private fun decodeDtcPairs(hex: String): List<String> {
        val dtcs = mutableListOf<String>()
        try {
            var i = 0
            while (i + 4 <= hex.length) {
                val a = hex[i].digitToInt(16)
                val b = hex.substring(i + 1, i + 4).toInt(16)
                i += 4
                if (a == 0 && b == 0) continue
                val system = when (a shr 2) { 0 -> "P"; 1 -> "C"; 2 -> "B"; else -> "U" }
                val firstDigit = a and 0x03
                dtcs.add("$system$firstDigit${String.format("%03X", b)}")
            }
        } catch (_: Exception) {}
        return dtcs.distinct()
    }
}
