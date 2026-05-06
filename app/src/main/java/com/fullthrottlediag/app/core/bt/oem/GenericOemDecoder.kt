package com.fullthrottlediag.app.core.bt.oem

import com.fullthrottlediag.app.core.bt.oem.db.OemCommandDef
import com.fullthrottlediag.app.core.bt.oem.db.OemSignalDef

/**
 * Decodes UDS positive responses into engineering values using structured
 * signal definitions (bitIndex, bitLength, multiplier, divisor, offset).
 *
 * Replaces per-PID Kotlin lambdas for OBDb-sourced definitions.
 */
object GenericOemDecoder {

    /**
     * Decode a single signal from a raw adapter response string.
     * Returns null if the response doesn't contain the expected 62+DID
     * prefix or the payload is too short for the declared bit range.
     */
    fun decode(rawResponse: String, cmd: OemCommandDef, sig: OemSignalDef): Double? {
        val payload = udsPayload(rawResponse, cmd.did) ?: return null
        return decodeFromPayload(payload, sig)
    }

    /**
     * Decode all signals for a given command from one raw response.
     * Returns a map of oemKey -> decoded value for every signal that
     * decoded successfully. Allows a single DID response to populate
     * multiple cache keys (multi-signal OBDb commands).
     */
    fun decodeAll(
        rawResponse: String,
        cmd: OemCommandDef,
    ): Map<String, Double> {
        val payload = udsPayload(rawResponse, cmd.did) ?: return emptyMap()
        val results = mutableMapOf<String, Double>()
        for (sig in cmd.signals) {
            decodeFromPayload(payload, sig)?.let { results[sig.oemKey] = it }
        }
        return results
    }

    internal fun decodeFromPayload(payload: List<Int>, sig: OemSignalDef): Double? {
        val byteStart = sig.bitIndex / 8
        val byteCount = (sig.bitLength + 7) / 8
        if (payload.size < byteStart + byteCount) return null
        if (byteCount == 0) return null

        var raw = 0L
        if (sig.littleEndian) {
            for (i in byteCount - 1 downTo 0) {
                raw = (raw shl 8) or (payload[byteStart + i].toLong() and 0xFF)
            }
        } else {
            for (i in 0 until byteCount) {
                raw = (raw shl 8) or (payload[byteStart + i].toLong() and 0xFF)
            }
        }

        if (sig.signed && raw >= (1L shl (sig.bitLength - 1))) {
            raw -= 1L shl sig.bitLength
        }

        val divisor = if (sig.divisor == 0.0) 1.0 else sig.divisor
        val value = (raw.toDouble() * sig.multiplier / divisor) + sig.offset

        sig.min?.let { if (value < it) return null }
        sig.max?.let { if (value > it) return null }
        return value
    }
}
