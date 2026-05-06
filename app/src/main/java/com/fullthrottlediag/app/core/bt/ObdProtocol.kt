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
        "ATAT1",    // Adaptive timing level 1 — lets the adapter shorten inter-frame
                    // wait once it learns the vehicle's actual response latency. Level 2
                    // (ATAT2) is more aggressive but can miss slow ECUs; level 1 is the
                    // safe-fast default recommended by ELM/STN datasheets.
        "ATST32",   // OBD response timeout ~200 ms (50 × 4 ms). ATSTFF (~1 s) was
                    // overly conservative; most CAN ECUs reply in <50 ms and adaptive
                    // timing further trims wait on subsequent frames.
        "ATSP0",    // Auto-detect protocol — first live PID poll negotiates with ECU
    )

    // ── Capability discovery PIDs (each returns bitmap of next 32 supported PIDs) ──
    val SUPPORT_PROBE_PIDS = listOf(
        "0100", "0120", "0140", "0160", "0180", "01A0", "01C0",
    )

    /** Mode 09 PID 00 — bitmap of supported Mode 09 PIDs. */
    const val MODE09_SUPPORT_PROBE = "0900"

    /** Mode 06 MID 00 — bitmap of supported Mode 06 MIDs (test monitor IDs). */
    const val MODE06_SUPPORT_PROBE = "0600"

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

    // ── PID 13 / 1D — O2 sensor presence bitmaps ──────────────────────
    fun parseO2SensorsPresent(raw: String): Int? = byteA(raw, "13")
    fun parseO2SensorsPresent4Bank(raw: String): Int? = byteA(raw, "1D")

    // ── PID 1E — auxiliary input status (PTO) ───────────────────────
    fun parseAuxInputStatus(raw: String): Int? = byteA(raw, "1E")

    // ── PID 53 — absolute EVAP system vapor pressure (kPa) ──────────
    fun parseAbsoluteEvapPressure(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "53") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 200.0
    }

    // ── PID 64 — engine percent torque points (5 bytes) ─────────────
    data class TorquePoints(val idle: Double, val pt1: Double, val pt2: Double, val pt3: Double, val pt4: Double)
    fun parseTorquePoints(raw: String): TorquePoints? {
        val bytes = bytesMode01Pid(raw, "64") ?: return null
        if (bytes.size < 7) return null
        return TorquePoints(
            idle = bytes[2].toDouble() - 125.0,
            pt1 = bytes[3].toDouble() - 125.0,
            pt2 = bytes[4].toDouble() - 125.0,
            pt3 = bytes[5].toDouble() - 125.0,
            pt4 = bytes[6].toDouble() - 125.0,
        )
    }

    // ── PID 8D — throttle position G (%) ────────────────────────────
    fun parseThrottlePosG(raw: String): Double? {
        val b = byteA(raw, "8D") ?: return null
        return b * 100.0 / 255.0
    }

    // ── PID A2 — cylinder fuel rate (mg/stroke) ─────────────────────
    fun parseCylinderFuelRate(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "A2") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 20.0
    }

    // ── PID A4 — transmission actual gear ratio ─────────────────────
    fun parseTransmissionGear(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "A4") ?: return null
        if (bytes.size < 6) return null
        val actual = ((bytes[4] * 256.0) + bytes[5]) * 0.001
        return if (actual > 0.0) actual else null
    }

    // ── PID 4F — max values (equiv ratio, O2 V, O2 mA, MAP) ────────
    data class MaxSensorValues(val maxEquivRatio: Double, val maxO2Voltage: Double, val maxO2Current: Double, val maxMapPressure: Double)
    fun parseMaxSensorValues(raw: String): MaxSensorValues? {
        val bytes = bytesMode01Pid(raw, "4F") ?: return null
        if (bytes.size < 6) return null
        return MaxSensorValues(
            maxEquivRatio = if (bytes[2] == 0) 2.0 else bytes[2].toDouble(),
            maxO2Voltage = if (bytes[3] == 0) 8.0 else bytes[3].toDouble(),
            maxO2Current = if (bytes[4] == 0) 128.0 else bytes[4].toDouble(),
            maxMapPressure = if (bytes[5] == 0) 255.0 else bytes[5] * 10.0,
        )
    }

    // ── PID 50 — max MAF air flow rate (g/s) ────────────────────────
    fun parseMaxMafRate(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "50") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) * 0.1
    }

    // ── ATRV — adapter hardware battery voltage (STN/ELM) ───────────
    fun parseAtrvVoltage(raw: String): Double? {
        val cleaned = raw.replace(Regex("[^0-9.]"), "")
        return cleaned.toDoubleOrNull()
    }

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

    /** True if Mode 09 PID $02 hex (49 02) appears in the payload. */
    private fun responseContainsVinPid(raw: String): Boolean {
        val c = raw.replace(Regex("[\\s>\r\n]"), "").uppercase()
        return c.contains("4902")
    }

    fun parseVin(raw: String): String? {
        if (raw.isBlank()) return null

        // ELM "not ready" — STOPPED / SEARCHING before ECU responds to 0902 (field: OBDLink + ISO-9141).
        val compactNoise = raw.replace(Regex("[\\s>\r\n]"), "").uppercase()
        if (!responseContainsVinPid(raw)) {
            val elmNoise = compactNoise == "STOPPED" ||
                compactNoise.startsWith("SEARCHING") ||
                compactNoise == ">" ||
                compactNoise.startsWith("UNABLETOCONNECT")
            if (elmNoise) {
                Timber.tag("ObdBt").d("parseVin: ELM noise without Mode09 VIN (${compactNoise.take(40)})")
                return null
            }
        }

        // Strip ISO-TP raw frame-ID bytes BEFORE collapsing whitespace so we
        // only remove bytes at actual line/frame boundaries, never inside payload.
        // Some adapters (cheap ELM clones, older OBDLINK firmware with ATCAF0)
        // emit raw ISO-TP framing without ELM sequence-number decorators:
        //   "10 14 49 02 01 31 46 ..."   ← first frame (10 = FC, 14 = length)
        //   "21 54 45 57 31 45 38 ..."   ← consecutive frame seq 0x21
        //   "22 41 33 32 37 34 39 ..."   ← consecutive frame seq 0x22
        // Stripping at line level keeps the regex byte-aligned and avoids
        // corrupting nibble pairs in the actual VIN payload.
        val preStripped = raw.uppercase()
            .replace(Regex("(?m)^\\s*10[0-9A-F]{2}\\s+"), "")  // first-frame header+length at line start
            .replace(Regex("(?m)^\\s*2[1-9A-F]\\s+"), "")       // consecutive-frame seq byte at line start

        val stripped = preStripped
            .replace(Regex("(?m)^\\s*[0-9A-F]{1,2}:\\s*"), "")
            .replace(Regex("[\\s>\r\n\u0000]"), "")
        if (stripped.contains("NODATA") || stripped.contains("ERROR") || stripped.contains("UNABLETOCONNECT")) return null

        Timber.tag("ObdBt").d("parseVin stripped: '${stripped.take(120)}'")

        // Remove leading preamble (e.g. "014") so 4902 aligns for hex extraction.
        var subject = stripped
        val ix4902 = stripped.indexOf("4902")
        if (ix4902 > 0) {
            subject = stripped.substring(ix4902)
            Timber.tag("ObdBt").d("parseVin aligned to first 4902 at offset $ix4902")
        }

        val chunks = Regex("4902[0-9A-F]{2}([0-9A-F]*)").findAll(subject)
        val hexPayload = buildString {
            for (chunk in chunks) append(chunk.groupValues[1])
        }

        if (hexPayload.length < 34) {
            Timber.tag("ObdBt").w(
                "parseVin: hexPayload too short (${hexPayload.length}); stripped='${stripped.take(96)}'"
            )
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

    // ── Freeze frame (Mode 02) helpers ────────────────────────────────────

    /**
     * Freeze frame responses are Mode 02: the ECU prefix is `42` instead of
     * `41`, plus a one-byte frame number (almost always `00`) is sandwiched
     * between the PID and the data payload. The Mode 01 parsers in this object
     * search for `41<PID>` so we rewrite the response into Mode 01 shape:
     *
     *   `4205 00 7B`   →   `4105 7B`     (coolant temp at frame 0)
     *   `42 0C 00 1A F8` → `41 0C 1A F8` (RPM at frame 0)
     *
     * This lets `readFreezeFrame()` reuse every existing Mode 01 parser
     * without forking the implementation per service.
     */
    fun freezeFrameToMode01(raw: String, pidHex: String, frameNumber: String = "00"): String {
        val pid = pidHex.uppercase().padStart(2, '0')
        val frame = frameNumber.uppercase().padStart(2, '0')
        val compact = raw.replace(Regex("[\\s>\r\n\u0000]"), "").uppercase()
        if (compact.contains("NODATA")) return raw
        // Drop the frame number byte that follows the echoed PID.
        return compact.replace(Regex("42$pid$frame"), "41$pid")
            // Some adapters omit the explicit frame byte (non-conformant) — handle that fallback.
            .let { if (it == compact) compact.replace("42$pid", "41$pid") else it }
    }

    // ── Mode 06 — On-board monitoring test results ────────────────────────

    /**
     * One Mode 06 test slot. A single MID may publish many TIDs, each holding a
     * measured value plus min/max thresholds. Pass = `value` is within
     * [`minLimit`, `maxLimit`].
     */
    data class Mode06TestResult(
        val mid: Int,
        val tid: Int,
        val unitAndScalingId: Int,
        val value: Double,
        val minLimit: Double,
        val maxLimit: Double,
        val pass: Boolean,
        val unitLabel: String,
        val midLabel: String,
        val tidLabel: String,
    )

    /** Decode supported MIDs from the bitmap probes (0600 / 0620 / 0640 / 0660 / 0680 / 06A0). */
    fun parseSupportedMode06Mids(raw: String, baseCommand: String): Set<Int> {
        val baseMidHex = baseCommand.takeLast(2)
        val baseMid = baseMidHex.toIntOrNull(16) ?: return emptySet()
        val compact = raw.replace(Regex("[\\s>\r\n\u0000]"), "").uppercase()
        if (compact.contains("NODATA")) return emptySet()
        val m = Regex("46$baseMidHex([0-9A-F]{8})").find(compact) ?: return emptySet()
        val payloadHex = m.groupValues[1]
        val bytes = (0 until payloadHex.length step 2).map { payloadHex.substring(it, it + 2).toInt(16) }
        val supported = mutableSetOf<Int>()
        for (byteIdx in 0..3) {
            val byte = bytes[byteIdx]
            for (bitIdx in 0..7) {
                if (byte and (0x80 shr bitIdx) != 0) {
                    supported.add(baseMid + byteIdx * 8 + bitIdx + 1)
                }
            }
        }
        return supported
    }

    /**
     * Parse one Mode 06 MID response (`06 MID`). Each MID returns one or more
     * 9-byte test records: `46 MID TID UASID value(2) min(2) max(2)`.
     *
     * Returns every record found in the response, computing pass/fail from the
     * limits and translating the unit-and-scaling ID into a human label.
     */
    fun parseMode06Result(raw: String, midHex: String): List<Mode06TestResult> {
        val mid = midHex.uppercase().padStart(2, '0')
        val midNum = mid.toIntOrNull(16) ?: return emptyList()
        val compact = raw.replace(Regex("[\\s>\r\n\u0000]"), "").uppercase()
        if (compact.contains("NODATA") || compact.contains("ERROR")) return emptyList()
        val results = mutableListOf<Mode06TestResult>()
        val pattern = Regex("46$mid([0-9A-F]{14})")
        for (m in pattern.findAll(compact)) {
            val record = m.groupValues[1]
            val tid = record.substring(0, 2).toInt(16)
            val uasid = record.substring(2, 4).toInt(16)
            val rawValue = record.substring(4, 8).toInt(16)
            val rawMin = record.substring(8, 12).toInt(16)
            val rawMax = record.substring(12, 16).toInt(16)
            val (scale, unit, signed) = uasidScale(uasid)
            val value = applyUasid(rawValue, scale, signed)
            val minLimit = applyUasid(rawMin, scale, signed)
            val maxLimit = applyUasid(rawMax, scale, signed)
            val pass = value in minLimit..maxLimit
            results.add(
                Mode06TestResult(
                    mid = midNum,
                    tid = tid,
                    unitAndScalingId = uasid,
                    value = value,
                    minLimit = minLimit,
                    maxLimit = maxLimit,
                    pass = pass,
                    unitLabel = unit,
                    midLabel = MODE06_MID_LABELS[midNum] ?: "MID 0x${"%02X".format(midNum)}",
                    tidLabel = "TID 0x${"%02X".format(tid)}",
                )
            )
        }
        return results
    }

    private fun applyUasid(raw: Int, scale: Double, signed: Boolean): Double {
        val v = if (signed && raw >= 0x8000) raw - 0x10000 else raw
        return v * scale
    }

    /** UASID → (scale, unit-label, signed). Covers the codes a typical ECU returns; unknown IDs default to raw integer. */
    private fun uasidScale(uasid: Int): Triple<Double, String, Boolean> = when (uasid) {
        0x01 -> Triple(1.0, "raw", false)
        0x02 -> Triple(0.1, "raw", false)
        0x03 -> Triple(0.01, "raw", false)
        0x04 -> Triple(0.001, "raw", false)
        0x05 -> Triple(0.0000305, "raw", false)
        0x06 -> Triple(0.000305, "raw", false)
        0x07 -> Triple(0.25, "rpm", false)
        0x08 -> Triple(0.01, "km/h", false)
        0x09 -> Triple(1.0, "km/h", false)
        0x0A -> Triple(0.122, "mV", false)
        0x0B -> Triple(0.001, "V", false)
        0x0C -> Triple(0.01, "V", false)
        0x0D -> Triple(0.00390625, "mA", false)
        0x0E -> Triple(0.001, "A", false)
        0x0F -> Triple(0.01, "A", false)
        0x10 -> Triple(1.0, "ms", false)
        0x11 -> Triple(0.1, "s", false)
        0x12 -> Triple(1.0, "min", false)
        0x13 -> Triple(1.0, "s", false)
        0x14 -> Triple(0.0009766, "Ω·m", false)
        0x15 -> Triple(0.001, "Ω", false)
        0x16 -> Triple(1.0, "Ω", false)
        0x17 -> Triple(0.1, "kPa (gauge)", false)
        0x18 -> Triple(0.0117, "kPa (abs)", false)
        0x19 -> Triple(0.079, "kPa", false)
        0x1A -> Triple(1.0, "kPa", false)
        0x1B -> Triple(10.0, "kPa", false)
        0x1C -> Triple(0.01, "°/s", false)
        0x1D -> Triple(0.5, "°/s", false)
        0x1E -> Triple(0.0039062, "g/s", false)
        0x1F -> Triple(0.00833, "g/s", false)
        0x20 -> Triple(1.0, "Pa/s", false)
        0x21 -> Triple(0.25, "kPa/s", false)
        0x22 -> Triple(0.001, "kg/h", false)
        0x23 -> Triple(0.01, "g/cyl", false)
        0x24 -> Triple(0.01, "mg/stroke", false)
        0x25 -> Triple(0.25, "°", true)   // crank angle, signed
        0x26 -> Triple(0.01, "%", false)
        0x27 -> Triple(0.001525879, "%", false)
        0x28 -> Triple(0.1, "°C", true)   // signed temperature
        0x29 -> Triple(0.0305, "kPa", false)
        0x2A -> Triple(0.05, "kPa", false)
        0x2B -> Triple(1.0, "rev", false)
        0x2C -> Triple(1.0, "km", false)
        0x2D -> Triple(0.122, "mV/500ms", false)
        0x2E -> Triple(0.000305, "V/500ms", false)
        0x2F -> Triple(0.000305, "mg/cm²", false)
        0x30 -> Triple(1.0, "lambda", false)
        0x31 -> Triple(0.000305, "lambda", false)
        0x80 -> Triple(1.0, "raw (signed)", true)
        0x81 -> Triple(0.1, "raw (signed)", true)
        0x82 -> Triple(0.01, "raw (signed)", true)
        else -> Triple(1.0, "uasid 0x${"%02X".format(uasid)}", false)
    }

    // ── Mode 05 — O2 sensor monitoring test results ─────────────────────────
    // Legacy pre-CAN service (SAE J1979 §6.4). Each test is a (TID, sensor)
    // pair. TID 0x01–0x0B are defined by the standard; OEM-specific TIDs may
    // appear as well. Many CAN-only vehicles report these through Mode 06
    // instead, so this function returning empty is normal for newer cars.

    /** Support probes for Mode 05 — TID 00 returns a bitmap like Mode 01 PID 00. */
    const val MODE05_SUPPORT_PROBE = "0500"

    data class Mode05TestResult(
        val tid: Int,
        val sensorId: Int,
        val value: Double,
        val tidLabel: String,
        val sensorLabel: String,
        val unit: String,
    )

    /**
     * Decode supported TIDs from Mode 05 TID 00 bitmap.
     * Request `05 00 00` → response `45 00 BITMAP(4)`.
     */
    fun parseSupportedMode05Tids(raw: String): Set<Int> {
        val compact = clean(raw)
        if (compact.contains("NODATA")) return emptySet()
        val m = Regex("4500([0-9A-F]{8})").find(compact) ?: return emptySet()
        val payloadHex = m.groupValues[1]
        val bytes = (0 until payloadHex.length step 2).map { payloadHex.substring(it, it + 2).toInt(16) }
        val supported = mutableSetOf<Int>()
        for (byteIdx in 0..3) {
            val byte = bytes[byteIdx]
            for (bitIdx in 0..7) {
                if (byte and (0x80 shr bitIdx) != 0) {
                    supported.add(byteIdx * 8 + bitIdx + 1)
                }
            }
        }
        return supported
    }

    /**
     * Parse one Mode 05 TID+sensor response. Typical request: `05 TT SS` where
     * TT = test ID, SS = sensor number. Response: `45 TT SS VVVV` (2-byte value).
     *
     * Scaling depends on the TID:
     *   TID 01/02: rich-to-lean / lean-to-rich switch time → value × 0.004 s
     *   TID 03/04/05: O2 sensor voltage thresholds → value × 0.005 V
     *   TID 06/07/08: switch time thresholds → value × 0.004 s
     *   TID 09:       sensor period → value × 0.04 s
     *   All others default to raw integer.
     */
    fun parseMode05Result(raw: String, tid: Int, sensorId: Int): Mode05TestResult? {
        val compact = clean(raw)
        if (compact.contains("NODATA")) return null
        val tidHex = "%02X".format(tid)
        val sensorHex = "%02X".format(sensorId)
        val m = Regex("45$tidHex$sensorHex([0-9A-F]{4})").find(compact) ?: return null
        val rawValue = m.groupValues[1].toInt(16)
        val (scale, unit) = mode05Scale(tid)
        return Mode05TestResult(
            tid = tid,
            sensorId = sensorId,
            value = rawValue * scale,
            tidLabel = MODE05_TID_LABELS[tid] ?: "TID 0x$tidHex",
            sensorLabel = mode05SensorLabel(sensorId),
            unit = unit,
        )
    }

    private fun mode05Scale(tid: Int): Pair<Double, String> = when (tid) {
        0x01, 0x02, 0x06, 0x07, 0x08 -> 0.004 to "s"
        0x03, 0x04, 0x05 -> 0.005 to "V"
        0x09 -> 0.04 to "s"
        else -> 1.0 to "raw"
    }

    private fun mode05SensorLabel(sensorId: Int): String = when (sensorId) {
        0x01 -> "B1S1"
        0x02 -> "B1S2"
        0x03 -> "B1S3"
        0x04 -> "B1S4"
        0x05 -> "B2S1"
        0x06 -> "B2S2"
        0x07 -> "B2S3"
        0x08 -> "B2S4"
        else -> "Sensor 0x${"%02X".format(sensorId)}"
    }

    val MODE05_TID_LABELS: Map<Int, String> = mapOf(
        0x01 to "Rich-to-Lean Switch Time",
        0x02 to "Lean-to-Rich Switch Time",
        0x03 to "Low Voltage for Switch Time",
        0x04 to "High Voltage for Switch Time",
        0x05 to "Rich-to-Lean Switch Threshold",
        0x06 to "Lean-to-Rich Switch Threshold",
        0x07 to "Minimum O2 Sensor Voltage",
        0x08 to "Maximum O2 Sensor Voltage",
        0x09 to "Transition Time Threshold",
        0x0A to "Period Between Sensor Transitions",
        0x0B to "Number of Sensor Transitions",
    )

    // O2 sensor IDs 0x01..0x08 (4 banks × 2 sensors max on V-engines)
    val MODE05_SENSOR_IDS = (0x01..0x08).toList()

    // ── Mode 08 — Request control of on-board system / test / component ───
    // SAE J1979 §6.7. The ECU either accepts the command and actuates the
    // output (positive response 48 TID …) or rejects it with a NRC (7F 08 xx).
    // This is a generic OBD-II service distinct from UDS routineControl (31)
    // and inputOutputControlByIdentifier (2F) — it works on any OBD-II
    // vehicle without knowing OEM-specific DID addresses.

    /** Support probe — TID 00 → bitmap of supported TIDs. */
    const val MODE08_SUPPORT_PROBE = "0800"

    data class Mode08Tid(
        val tid: Int,
        val label: String,
    )

    val KNOWN_MODE08_TIDS: List<Mode08Tid> = listOf(
        Mode08Tid(0x01, "EVAP Canister Purge"),
        Mode08Tid(0x02, "EVAP Canister Close"),
        Mode08Tid(0x03, "Cooling Fan 1"),
        Mode08Tid(0x04, "Cooling Fan 2"),
        Mode08Tid(0x05, "A/C Clutch Relay"),
        Mode08Tid(0x06, "Exhaust Gas Recirculation"),
        Mode08Tid(0x07, "Secondary Air Pump"),
        Mode08Tid(0x08, "Fuel Pump Relay"),
    )

    fun parseSupportedMode08Tids(raw: String): Set<Int> {
        val compact = clean(raw)
        if (compact.contains("NODATA")) return emptySet()
        val m = Regex("4800([0-9A-F]{8})").find(compact) ?: return emptySet()
        val payloadHex = m.groupValues[1]
        val bytes = (0 until payloadHex.length step 2).map { payloadHex.substring(it, it + 2).toInt(16) }
        val supported = mutableSetOf<Int>()
        for (byteIdx in 0..3) {
            val byte = bytes[byteIdx]
            for (bitIdx in 0..7) {
                if (byte and (0x80 shr bitIdx) != 0) {
                    supported.add(byteIdx * 8 + bitIdx + 1)
                }
            }
        }
        return supported
    }

    /** Result of a Mode 08 command. */
    sealed class Mode08Result {
        data class Accepted(val tid: Int, val responseHex: String) : Mode08Result()
        data class Rejected(val tid: Int, val nrc: String?) : Mode08Result()
        data class Unsupported(val tid: Int) : Mode08Result()
        data class Error(val tid: Int, val message: String) : Mode08Result()
    }

    fun parseMode08Response(raw: String, tid: Int): Mode08Result {
        val compact = clean(raw)
        val tidHex = "%02X".format(tid)
        if (compact.contains("NODATA")) return Mode08Result.Unsupported(tid)
        if (compact.contains("7F08")) {
            val nrcMatch = Regex("7F08([0-9A-F]{2})").find(compact)
            return Mode08Result.Rejected(tid, nrcMatch?.groupValues?.get(1))
        }
        if (compact.contains("48$tidHex")) {
            return Mode08Result.Accepted(tid, compact)
        }
        return Mode08Result.Error(tid, "Unexpected response: ${compact.take(40)}")
    }

    /**
     * Standardized Mode 06 MID assignments per SAE J1979 / ISO 15031-5. Covers
     * O2 sensor banks, catalyst monitors, EGR/VVT, EVAP, secondary air, fuel
     * system, and misfire monitoring. Manufacturers use proprietary MIDs above
     * 0xA0; we surface those by hex for the tech to interpret.
     */
    val MODE06_MID_LABELS: Map<Int, String> = mapOf(
        0x01 to "O2 Sensor Monitor B1S1",
        0x02 to "O2 Sensor Monitor B1S2",
        0x03 to "O2 Sensor Monitor B1S3",
        0x04 to "O2 Sensor Monitor B1S4",
        0x05 to "O2 Sensor Monitor B2S1",
        0x06 to "O2 Sensor Monitor B2S2",
        0x07 to "O2 Sensor Monitor B2S3",
        0x08 to "O2 Sensor Monitor B2S4",
        0x21 to "Catalyst Monitor Bank 1",
        0x22 to "Catalyst Monitor Bank 2",
        0x31 to "EGR / VVT Monitor Bank 1",
        0x32 to "EGR / VVT Monitor Bank 2",
        0x33 to "Cold Start Strategy Monitor",
        0x34 to "PM Filter Monitor Bank 1",
        0x35 to "PM Filter Monitor Bank 2",
        0x36 to "Exhaust Gas Sensor Monitor Bank 1",
        0x37 to "Exhaust Gas Sensor Monitor Bank 2",
        0x38 to "Reagent System Monitor Bank 1",
        0x39 to "Reagent System Monitor Bank 2",
        0x3A to "NMHC Catalyst Monitor Bank 1",
        0x3B to "NMHC Catalyst Monitor Bank 2",
        0x3C to "NOx Adsorber Monitor Bank 1",
        0x3D to "NOx Adsorber Monitor Bank 2",
        0x3E to "Boost Pressure Monitor",
        0x41 to "Fuel System Monitor Bank 1",
        0x42 to "Fuel System Monitor Bank 2",
        0x43 to "Misfire Monitor",
        0xA1 to "Misfire Monitor — Cylinder 1 Data",
        0xA2 to "Misfire Monitor — Cylinder 2 Data",
        0xA3 to "Misfire Monitor — Cylinder 3 Data",
        0xA4 to "Misfire Monitor — Cylinder 4 Data",
        0xA5 to "Misfire Monitor — Cylinder 5 Data",
        0xA6 to "Misfire Monitor — Cylinder 6 Data",
        0xA7 to "Misfire Monitor — Cylinder 7 Data",
        0xA8 to "Misfire Monitor — Cylinder 8 Data",
        0xA9 to "Misfire Monitor — Cylinder 9 Data",
        0xAA to "Misfire Monitor — Cylinder 10 Data",
        0xAB to "Misfire Monitor — Cylinder 11 Data",
        0xAC to "Misfire Monitor — Cylinder 12 Data",
    )
}
