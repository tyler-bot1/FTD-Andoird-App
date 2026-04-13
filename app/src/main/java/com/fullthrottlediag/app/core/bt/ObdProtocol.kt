package com.fullthrottlediag.app.core.bt

import timber.log.Timber

/**
 * ELM327 AT commands and PID-to-value parsers.
 * All parsing returns null on any decode failure — callers must handle null gracefully.
 */
object ObdProtocol {

    // ── ELM327 init sequence ──────────────────────────────────────────────────
    val INIT_COMMANDS = listOf(
        "ATZ",      // Reset (adapter reboots — needs extra delay before next cmd)
        "ATE0",     // Echo off
        "ATL0",     // Linefeeds off
        "ATS0",     // Spaces off
        "ATH0",     // Headers off
        "ATSTFF",   // Max OBD response timeout (~1s) so SEARCHING/ECU replies finish before next cmd
        "ATSP0",    // Auto-detect protocol — first live PID poll negotiates with ECU
    )

    // ── Standard poll sequence (mode 01) ─────────────────────────────────────
    val POLL_PIDS = listOf(
        "010C",  // RPM
        "010D",  // Speed
        "0105",  // Coolant temp
        "010F",  // Intake temp
        "0111",  // Throttle position
        "0110",  // MAF rate
        "0114",  // O2 sensor voltage (bank 1, sensor 1)
        "0106",  // Short-term fuel trim bank 1
        "0104",  // Calculated engine load
        "010B",  // Intake manifold pressure (approx fuel pressure)
        "0142",  // Control module voltage (battery)
    )

    const val DTC_REQUEST   = "03"    // Mode 03: stored DTCs
    const val DTC_PENDING   = "07"    // Mode 07: pending DTCs
    const val DTC_PERMANENT = "0A"    // Mode 0A: permanent DTCs (OBD2 2010+)
    const val DTC_CLEAR     = "04"    // Mode 04: clear DTCs
    const val VIN_REQUEST   = "0902"  // Mode 09 PID 02: Vehicle Identification Number
    const val READINESS_REQUEST = "0101" // Mode 01 PID 01: readiness monitors + DTC count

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
        val dataHexLen = when (pid) {
            "0C", "10", "14", "42" -> 4
            else -> 2
        }
        val compact = raw.replace(Regex("[\\s>\r\n\u0000]"), "").uppercase()
        if (compact.contains("NODATA")) return null
        val pattern = Regex("41$pid([0-9A-F]{$dataHexLen})")
        val m = pattern.find(compact) ?: return null
        return hexBytes("41$pid${m.groupValues[1]}")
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

    fun parseVoltage(raw: String): Double? {
        val bytes = bytesMode01Pid(raw, "42") ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 1000.0
    }

    /**
     * Parse VIN from Mode 09 PID 02 response.
     *
     * ELM327 can return the multi-frame CAN response in several formats:
     *   - Single frame (ISO 15765-4 short): "490201 4A48 44 42 41 45 37..."
     *   - Multi-frame with line indices: "0: 4902 01 4A 48\r1: 44 42 41 45 37\r2: ..."
     *   - Compact (ATS0 + ATH0): "49020149484442414537..."
     *
     * Strategy:
     *   1. Strip ELM frame-index prefixes ("0:", "1:", etc.) that appear in multi-frame CAN.
     *   2. Strip all whitespace / null / ">".
     *   3. Find every "4902" chunk and collect the payload bytes after the header.
     *   4. Decode ASCII, keep alphanumeric chars, take first 17.
     */
    fun parseVin(raw: String): String? {
        if (raw.isBlank()) return null
        // Uppercase and remove ELM frame-index lines (e.g. "0:", "1:", "10:", etc.)
        val stripped = raw.uppercase()
            .replace(Regex("(?m)^\\s*[0-9A-F]{1,2}:\\s*"), "")  // strip "N:" line prefixes
            .replace(Regex("[\\s>\r\n\u0000]"), "")
        if (stripped.contains("NODATA") || stripped.contains("ERROR") || stripped.contains("UNABLETOCONNECT")) return null

        Timber.tag("ObdBt").d("parseVin stripped: '${stripped.take(120)}'")

        // Collect all hex payload bytes after any "4902XX" header occurrence
        val chunks = Regex("4902[0-9A-F]{2}([0-9A-F]*)").findAll(stripped)
        val hexPayload = buildString {
            for (chunk in chunks) append(chunk.groupValues[1])
        }

        // Fallback: if no "4902" match, the response might be raw data without the service/PID echo
        // (ATH1 mode or some adapters). Try pulling all printable ASCII directly from raw.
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

    /**
     * Parse readiness monitors from Mode 01 PID 01 response.
     * Returns a map of monitor name -> complete (true) or incomplete (false).
     * Byte B (index 2) bits 0-6 = monitor supported flags; byte C/D = completeness.
     */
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

    /**
     * Parse a DTC mode response (mode 03, 07, or 0A).
     * Returns codes like ["P0301", "C0035"] or empty list.
     *
     * The 2-char mode response byte (43 / 47 / 4A) is skipped automatically.
     * Each DTC is encoded as two bytes:
     *   byte1 high nibble → bits[3:2] = system (P/C/B/U), bits[1:0] = first digit
     *   byte1 low nibble + byte2 → last three digits (hex)
     */
    fun parseDtcs(raw: String): List<String> {
        val c = clean(raw)
        if (c.length < 6 || c.startsWith("NODATA") || c.startsWith("ERROR") || c.startsWith("UNABLE")) return emptyList()
        val dtcs = mutableListOf<String>()
        try {
            var i = 2  // skip 2-char mode response byte (43 / 47 / 4A)
            while (i + 3 < c.length) {
                val a = c[i].digitToInt(16)             // high nibble of first DTC byte
                val b = c.substring(i + 1, i + 4).toInt(16) // remaining 3 nibbles
                if (a == 0 && b == 0) break             // null padding — no more codes
                val system     = when (a shr 2) { 0 -> "P"; 1 -> "C"; 2 -> "B"; else -> "U" }
                val firstDigit = a and 0x03
                dtcs.add("$system$firstDigit${String.format("%03X", b)}")
                i += 4
            }
        } catch (_: Exception) {}
        return dtcs
    }
}
