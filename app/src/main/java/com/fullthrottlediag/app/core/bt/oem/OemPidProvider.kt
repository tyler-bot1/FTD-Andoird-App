package com.fullthrottlediag.app.core.bt.oem

/**
 * Phase 4 — OEM-enhanced PID dictionary for a single manufacturer family.
 *
 * Generic OBD-II (mode 01) only exposes a small subset of what an ECU actually
 * publishes. The data techs really need for [com.fullthrottlediag.app.feature.hub.PidGroups]
 * — per-cylinder misfire counters, cam desired vs actual, wheel speeds, transmission
 * input/output, boost actual vs commanded, knock retard — lives behind manufacturer
 * mode 22 (UDS ReadDataByIdentifier) requests, often on dedicated CAN headers.
 *
 * Each provider ships:
 *  - an [oemKey] used in [com.fullthrottlediag.app.core.bt.ObdFrame.oemValues]
 *  - the request bytes ([pollCommand]) — typically `ATSH <header>` then `22 XXXX`
 *  - a parser that turns the ELM response into a Double or null on miss
 *  - rough scaling docs in the data class so we can tune per-vehicle later
 *
 * Selection happens via [OemProviderRegistry] from the decoded VIN's WMI prefix.
 * If no provider matches, [OemPidProvider] is null and we fall back to standard
 * mode-01 only — the chart simply doesn't show OEM lines.
 */
data class OemPid(
    val oemKey: String,
    val label: String,
    val unit: String,
    /** Pre-formatted line(s) to send. Most are two: header set + UDS request. */
    val commands: List<String>,
    /** ELM response → engineering value. Returns null on NO DATA / parse failure. */
    val parser: (String) -> Double?,
    /** True when this DID lives on MS-CAN (125 kbps) — requires STP53/STP33 bus switch. */
    val requiresMsCan: Boolean = false,
)

interface OemPidProvider {
    val makeFamily: String
    val displayName: String
    /** WMI prefixes (first 3 VIN chars) this provider claims. */
    val wmiPrefixes: Set<String>
    val pids: List<OemPid>
}

/**
 * Strip ELM whitespace / linefeeds / `>` prompts and uppercase. Centralized so
 * every provider parser starts from the same canonical form.
 */
internal fun cleanResponse(raw: String): String =
    raw.replace(Regex("[\\s>\r\n\u0000]"), "").uppercase()

/**
 * Find the bytes following a positive UDS response header `62 XX XX` for the given
 * 4-hex-digit DID. Mode 22 positive response is `62` + the original 2-byte DID.
 * Returns the trailing payload bytes as a list of integers, or null if not present.
 */
internal fun udsPayload(raw: String, didHex: String): List<Int>? {
    val cleaned = cleanResponse(raw)
    if (cleaned.contains("NODATA") || cleaned.contains("ERROR") ||
        cleaned.contains("UNABLETOCONNECT") || cleaned.contains("STOPPED")) return null
    val pattern = Regex("62${didHex.uppercase()}([0-9A-F]+)")
    val match = pattern.find(cleaned) ?: return null
    val hex = match.groupValues[1]
    if (hex.length < 2 || hex.length % 2 != 0) return null
    return try {
        (0 until hex.length step 2).map { hex.substring(it, it + 2).toInt(16) }
    } catch (_: Exception) { null }
}

/**
 * Explain why [udsPayload] would return null for a given raw response.
 * Used to distinguish between ECU_NODATA (DID not supported), adapter errors,
 * and the "ECU responded but wrong frame format" case — critical for cross-vehicle
 * DID discovery: if we see NO_62_PATTERN the ECU IS talking to us, just not with
 * the expected DID. If we see ECU_NODATA the DID is simply not implemented.
 */
internal fun udsFailureReason(raw: String, didHex: String): String {
    val cleaned = cleanResponse(raw)
    return when {
        cleaned.contains("NODATA")             -> "ECU_NODATA"
        cleaned.contains("UNABLETOCONNECT")    -> "UNABLE_TO_CONNECT"
        cleaned.contains("STOPPED")            -> "ADAPTER_STOPPED"
        cleaned.contains("ERROR")              -> "ADAPTER_ERROR"
        !cleaned.contains("62${didHex.uppercase()}") ->
            "NO_62_PATTERN(did=$didHex cleaned='${cleaned.take(40)}')"
        else                                   ->
            "PARSE_FAIL(did=$didHex cleaned='${cleaned.take(40)}')"
    }
}
