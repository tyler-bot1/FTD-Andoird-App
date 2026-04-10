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

    const val DTC_REQUEST           = "03"   // Mode 03: stored DTCs → response 43
    const val DTC_PENDING_REQUEST   = "07"   // Mode 07: pending DTCs → 47
    const val DTC_PERMANENT_REQUEST = "0A"   // Mode 0A: permanent DTCs → 4A
    const val DTC_CLEAR             = "04"   // Mode 04: clear DTCs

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
     * SAE J2012 — two data bytes → one DTC string (e.g. P0300).
     */
    private fun decodeObdDtcPair(byteA: Int, byteB: Int): String {
        val typeBits = (byteA shr 6) and 0x03
        val prefix = arrayOf("P", "C", "B", "U")[typeBits]
        val digit1 = (byteA shr 4) and 0x03
        val d2 = byteA and 0x0f
        val d3 = (byteB shr 4) and 0x0f
        val d4 = byteB and 0x0f
        return "$prefix$digit1${d2.toString(16)}${d3.toString(16)}${d4.toString(16)}".uppercase()
    }

    /**
     * Parse DTC response for service 03 / 07 / 0A (hex headers 43, 47, 4A after cleaning).
     */
    fun parseDtcServiceResponse(raw: String, serviceHeaderHex: String): List<String> {
        val c = clean(raw)
        if (c.startsWith("NODATA") || c.contains("UNABLETOCONNECT") || c.contains("CANERROR")) return emptyList()
        val idx = c.indexOf(serviceHeaderHex)
        if (idx < 0) return emptyList()
        val hex = c.substring(idx + serviceHeaderHex.length)
        if (hex.length < 4) return emptyList()
        val out = mutableListOf<String>()
        try {
            var i = 0
            while (i + 3 < hex.length) {
                val b1 = hex.substring(i, i + 2).toInt(16)
                val b2 = hex.substring(i + 2, i + 4).toInt(16)
                if (b1 == 0 && b2 == 0) break
                out.add(decodeObdDtcPair(b1, b2))
                i += 4
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return out.distinct()
    }

    fun parseDtcs(raw: String): List<String> = parseDtcServiceResponse(raw, "43")
}
