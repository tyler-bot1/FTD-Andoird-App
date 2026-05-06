package com.fullthrottlediag.app.core.bt.oem

/**
 * Structured result from parsing a UDS (Mode 22) adapter response.
 * Replaces the nullable [List]<[Int]> return from [udsPayload] to give
 * callers actionable information about failures.
 */
sealed class UdsResult {
    /** ECU responded with `62 DID payload` — the happy path. */
    data class Ok(val bytes: List<Int>) : UdsResult()

    /**
     * ECU responded with a UDS Negative Response `7F 22 XX`.
     * [nrc] is the raw NRC byte; [nrcName] is a human-readable label.
     */
    data class NegativeResponse(val nrc: Int, val nrcName: String) : UdsResult()

    /** Adapter returned `NO DATA` — ECU did not respond at all. */
    data object NoData : UdsResult()

    /** Adapter returned `UNABLE TO CONNECT`. */
    data object UnableToConnect : UdsResult()

    /** Adapter returned `STOPPED` (user-initiated or timeout). */
    data object Stopped : UdsResult()

    /** Adapter returned `ERROR` or an unparseable response. */
    data class TransportError(val raw: String) : UdsResult()
}

/**
 * Parse a raw ELM327/STN response into a [UdsResult] for the given DID.
 *
 * Checks for negative responses (`7F 22 XX`) before looking for
 * the positive `62 DID` pattern, giving callers precise failure reasons.
 */
fun udsResultParse(raw: String?, didHex: String = ""): UdsResult {
    if (raw == null) return UdsResult.TransportError("")
    val cleaned = cleanResponse(raw)

    if (cleaned.contains("NODATA")) return UdsResult.NoData
    if (cleaned.contains("UNABLETOCONNECT")) return UdsResult.UnableToConnect
    if (cleaned.contains("STOPPED")) return UdsResult.Stopped
    if (cleaned.contains("ERROR")) return UdsResult.TransportError(cleaned.take(60))

    val nrcPattern = Regex("7F22([0-9A-F]{2})")
    val nrcMatch = nrcPattern.find(cleaned)
    if (nrcMatch != null) {
        val nrc = nrcMatch.groupValues[1].toInt(16)
        return UdsResult.NegativeResponse(nrc, nrcName(nrc))
    }

    val posPattern = Regex("62${didHex.uppercase()}([0-9A-F]+)")
    val posMatch = posPattern.find(cleaned) ?: return UdsResult.TransportError(cleaned.take(60))
    val hex = posMatch.groupValues[1]
    if (hex.length < 2 || hex.length % 2 != 0) {
        return UdsResult.TransportError(cleaned.take(60))
    }
    return try {
        val bytes = (0 until hex.length step 2).map { hex.substring(it, it + 2).toInt(16) }
        UdsResult.Ok(bytes)
    } catch (_: Exception) {
        UdsResult.TransportError(cleaned.take(60))
    }
}

/**
 * True if this NRC means "this DID will never work on this ECU" and
 * the DID should be permanently skipped for this VIN.
 */
fun UdsResult.NegativeResponse.isPermanentReject(): Boolean = when (nrc) {
    0x11, // serviceNotSupported
    0x12, // subFunctionNotSupported
    0x31, // requestOutOfRange
    0x33, // securityAccessDenied
    -> true
    else -> false
}

/**
 * True if this NRC suggests a retry may succeed (conditions changed, ECU busy).
 */
fun UdsResult.NegativeResponse.isRetryable(): Boolean = when (nrc) {
    0x22, // conditionsNotCorrect (engine not running, etc.)
    0x78, // responsePending (ECU processing)
    0x21, // busyRepeatRequest
    -> true
    else -> false
}

@Suppress("MagicNumber")
private fun nrcName(nrc: Int): String = when (nrc) {
    0x10 -> "generalReject"
    0x11 -> "serviceNotSupported"
    0x12 -> "subFunctionNotSupported"
    0x13 -> "incorrectMessageLength"
    0x14 -> "responseTooLong"
    0x21 -> "busyRepeatRequest"
    0x22 -> "conditionsNotCorrect"
    0x24 -> "requestSequenceError"
    0x25 -> "noResponseFromSubnet"
    0x26 -> "failurePreventsExecution"
    0x31 -> "requestOutOfRange"
    0x33 -> "securityAccessDenied"
    0x35 -> "invalidKey"
    0x36 -> "exceededNumberOfAttempts"
    0x37 -> "requiredTimeDelayNotExpired"
    0x70 -> "uploadDownloadNotAccepted"
    0x71 -> "transferDataSuspended"
    0x72 -> "generalProgrammingFailure"
    0x73 -> "wrongBlockSequenceCounter"
    0x78 -> "responsePending"
    0x7E -> "subFunctionNotSupportedInActiveSession"
    0x7F -> "serviceNotSupportedInActiveSession"
    else -> "unknown_0x${nrc.toString(16).uppercase().padStart(2, '0')}"
}
