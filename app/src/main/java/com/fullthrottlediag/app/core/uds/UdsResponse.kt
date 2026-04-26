package com.fullthrottlediag.app.core.uds

/**
 * Result of issuing a [UdsRequest] against the adapter.
 *
 * Variants:
 *  - [Positive]   — service responded with `0x40 + serviceId` (per ISO 14229 §7).
 *  - [Negative]   — ECU returned 0x7F NRC (NegativeResponseCode); see [NegativeResponseCode].
 *  - [Timeout]    — no response in the request's `timeoutMs`.
 *  - [LinkError]  — adapter / Bluetooth IO failure.
 *  - [NotSupportedByAdapter] — current adapter (non-STN) cannot send this request.
 */
sealed class UdsResponse {
    abstract val rawHex: String

    data class Positive(
        val serviceId: Int,
        val payload: ByteArray,
        override val rawHex: String,
    ) : UdsResponse() {
        override fun equals(other: Any?): Boolean = this === other ||
            (other is Positive && serviceId == other.serviceId && payload.contentEquals(other.payload) && rawHex == other.rawHex)
        override fun hashCode(): Int {
            var h = serviceId
            h = 31 * h + payload.contentHashCode()
            h = 31 * h + rawHex.hashCode()
            return h
        }
    }

    data class Negative(
        val rejectedServiceId: Int,
        val nrc: NegativeResponseCode,
        override val rawHex: String,
    ) : UdsResponse()

    data class Timeout(override val rawHex: String = "") : UdsResponse()
    data class LinkError(val message: String, override val rawHex: String = "") : UdsResponse()
    data class NotSupportedByAdapter(val message: String, override val rawHex: String = "") : UdsResponse()

    /** True when the response is a Positive response that satisfies the requested service. */
    val isPositive: Boolean get() = this is Positive

    companion object {
        /**
         * Parse a raw ELM327 hex string (with optional spaces) into a [UdsResponse].
         * The ELM strips ISO-TP framing for us when headers are off (`ATH0`), so a
         * positive response looks like `7E8 06 50 03 ...` (with `ATH1`) or just
         * `06 50 03 ...` (with `ATH0`). We accept either by skipping leading
         * non-data tokens until we find a byte beginning with 0x40+ or 0x7F.
         */
        fun parse(raw: String, expectedServiceId: Int): UdsResponse {
            if (raw.isBlank()) return Timeout()
            val upper = raw.uppercase()
            if (upper.contains("NO DATA") || upper.contains("UNABLE")) return Timeout(raw)
            if (upper.contains("BUS INIT") || upper.contains("ERROR")) return LinkError("ELM error: $raw", raw)
            if (upper.contains("?")) return LinkError("Unknown ELM command: $raw", raw)
            if (upper.contains("CAN ERROR")) return LinkError("CAN bus error", raw)

            // Strip whitespace and convert to byte array
            val hex = upper.replace("[^0-9A-F]".toRegex(), "")
            if (hex.length < 4 || hex.length % 2 != 0) return LinkError("Malformed hex response: $raw", raw)
            val bytes = ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }

            // Walk forward until we find the SID byte. Headers may prefix
            // (3-byte CAN id) or include length byte (ISO-TP).
            for (start in 0 until bytes.size) {
                val b = bytes[start].toInt() and 0xFF
                if (b == 0x7F && start + 2 < bytes.size) {
                    val rejected = bytes[start + 1].toInt() and 0xFF
                    if (rejected == expectedServiceId) {
                        val nrcCode = bytes[start + 2].toInt() and 0xFF
                        return Negative(rejected, NegativeResponseCode.fromCode(nrcCode), raw)
                    }
                }
                if (b == expectedServiceId + 0x40) {
                    val payload = bytes.copyOfRange(start + 1, bytes.size)
                    return Positive(b, payload, raw)
                }
            }

            return LinkError("Could not locate response SID 0x${"%02X".format(expectedServiceId + 0x40)} in: $raw", raw)
        }
    }
}
