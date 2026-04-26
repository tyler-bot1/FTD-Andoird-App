package com.fullthrottlediag.app.core.uds

/**
 * Single ISO 14229 UDS service request.
 *
 * Wire format on the OBD bus is `serviceId | subFunction? | did_hi did_lo? | data...`.
 * The adapter layer is responsible for:
 *  - bus selection (CAN / MS-CAN / SW-CAN / J1850 / KWP2000) based on the
 *    procedure's vehicle profile,
 *  - setting the ECU header (`ATSH`/`ATCRA`) to [targetEcuHex] before sending,
 *  - serializing concurrent UDS requests on the same adapter lock.
 *
 * Hex strings are always uppercase and contiguous (no separators).
 */
data class UdsRequest(
    val serviceId: Int,
    val subFunction: Int? = null,
    val did: Int? = null,
    val data: ByteArray = ByteArray(0),
    val targetEcuHex: String = DEFAULT_FUNCTIONAL_ECU,
    val timeoutMs: Long = 2000L,
) {
    /** Encode the request as a hex string ready for the ELM327 wire. */
    fun toWireHex(): String {
        val bytes = mutableListOf<Byte>()
        bytes.add(serviceId.toByte())
        subFunction?.let { bytes.add(it.toByte()) }
        did?.let {
            bytes.add(((it ushr 8) and 0xFF).toByte())
            bytes.add((it and 0xFF).toByte())
        }
        for (b in data) bytes.add(b)
        return bytes.joinToString("") { "%02X".format(it.toInt() and 0xFF) }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is UdsRequest) return false
        return serviceId == other.serviceId &&
            subFunction == other.subFunction &&
            did == other.did &&
            data.contentEquals(other.data) &&
            targetEcuHex == other.targetEcuHex
    }

    override fun hashCode(): Int {
        var h = serviceId
        h = 31 * h + (subFunction ?: 0)
        h = 31 * h + (did ?: 0)
        h = 31 * h + data.contentHashCode()
        h = 31 * h + targetEcuHex.hashCode()
        return h
    }

    companion object {
        /** Functional broadcast ECU id (CAN 11-bit) — used when the procedure
         *  doesn't pin a specific physical address. */
        const val DEFAULT_FUNCTIONAL_ECU: String = "7DF"

        /** Build a UDS request from a raw hex string (e.g. "31010203" or "62F18C"). */
        fun fromHex(hex: String, targetEcuHex: String = DEFAULT_FUNCTIONAL_ECU, timeoutMs: Long = 2000L): UdsRequest {
            val clean = hex.replace(" ", "").uppercase()
            require(clean.length >= 2 && clean.length % 2 == 0) { "Invalid UDS hex: '$hex'" }
            val bytes = ByteArray(clean.length / 2) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            return UdsRequest(
                serviceId = bytes[0].toInt() and 0xFF,
                subFunction = if (bytes.size >= 2) bytes[1].toInt() and 0xFF else null,
                did = null,
                data = if (bytes.size > 2) bytes.copyOfRange(2, bytes.size) else ByteArray(0),
                targetEcuHex = targetEcuHex,
                timeoutMs = timeoutMs,
            )
        }
    }
}
