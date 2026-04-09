package com.fullthrottlediag.app.core.bt

/**
 * ELM327 AT commands and PID-to-value parsers.
 * All parsing returns null on any decode failure — callers must handle null gracefully.
 */
object ObdProtocol {

    // ── ELM327 init sequence ──────────────────────────────────────────────────
    val INIT_COMMANDS = listOf(
        "ATZ",      // Reset
        "ATE0",     // Echo off
        "ATL0",     // Linefeeds off
        "ATS0",     // Spaces off
        "ATH0",     // Headers off
        "ATSP0",    // Auto-detect protocol
        "0100",     // Supported PIDs — triggers protocol negotiation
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

    const val DTC_REQUEST   = "03"    // Mode 03: request stored DTCs
    const val DTC_CLEAR     = "04"    // Mode 04: clear DTCs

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

    fun parseRpm(raw: String): Double? {
        val bytes = hexBytes(clean(raw)) ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 4.0
    }

    fun parseSpeed(raw: String): Double? {
        val bytes = hexBytes(clean(raw)) ?: return null
        if (bytes.size < 3) return null
        return bytes[2].toDouble()
    }

    fun parseCoolantTemp(raw: String): Double? {
        val bytes = hexBytes(clean(raw)) ?: return null
        if (bytes.size < 3) return null
        return bytes[2].toDouble() - 40
    }

    fun parseIntakeTemp(raw: String): Double? = parseCoolantTemp(raw)  // same formula

    fun parseThrottlePos(raw: String): Double? {
        val bytes = hexBytes(clean(raw)) ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseMafRate(raw: String): Double? {
        val bytes = hexBytes(clean(raw)) ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 100.0
    }

    fun parseO2Voltage(raw: String): Double? {
        val bytes = hexBytes(clean(raw)) ?: return null
        if (bytes.size < 3) return null
        return bytes[2] / 200.0
    }

    fun parseFuelTrim(raw: String): Double? {
        val bytes = hexBytes(clean(raw)) ?: return null
        if (bytes.size < 3) return null
        return (bytes[2] - 128) * 100.0 / 128.0
    }

    fun parseEngineLoad(raw: String): Double? {
        val bytes = hexBytes(clean(raw)) ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 100.0 / 255.0
    }

    fun parseFuelPressure(raw: String): Double? {
        val bytes = hexBytes(clean(raw)) ?: return null
        if (bytes.size < 3) return null
        return bytes[2] * 3.0  // kPa
    }

    fun parseVoltage(raw: String): Double? {
        val bytes = hexBytes(clean(raw)) ?: return null
        if (bytes.size < 4) return null
        return ((bytes[2] * 256.0) + bytes[3]) / 1000.0
    }

    /**
     * Parse mode-03 DTC response.
     * Returns list of codes like ["P0301", "C0035"] or empty list.
     */
    fun parseDtcs(raw: String): List<String> {
        val c = clean(raw)
        if (c == "4300" || c.startsWith("NODATA") || c.length < 6) return emptyList()
        val dtcs = mutableListOf<String>()
        try {
            // Skip mode byte "43", then pairs
            var i = 2
            while (i + 3 < c.length) {
                val a = c[i].digitToInt(16)
                val b = c.substring(i + 1, i + 4).toInt(16)
                if (a == 0 && b == 0) break
                val prefix = when (a shr 2) {
                    0    -> "P0"
                    1    -> "P1"
                    2    -> "P2"
                    3    -> "P3"
                    4    -> "C0"
                    5    -> "C1"
                    6    -> "B0"
                    7    -> "B1"
                    8    -> "U0"
                    9    -> "U1"
                    else -> "P0"
                }
                val suffix = String.format("%03X", (a and 0x03) * 256 + b)
                dtcs.add("$prefix$suffix")
                i += 4
            }
        } catch (_: Exception) {}
        return dtcs
    }
}
