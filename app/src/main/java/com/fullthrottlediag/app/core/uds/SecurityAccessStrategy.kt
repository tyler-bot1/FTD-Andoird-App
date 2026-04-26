package com.fullthrottlediag.app.core.uds

import com.fullthrottlediag.app.core.model.SeedKeyRecipe

/**
 * ISO 14229 §10.4 SecurityAccess (service 0x27) seed → key transformation.
 *
 * Implementations are stateless and pluggable per OEM. The Phase-1 set covers:
 *  - [GmPassLockStrategy]   — GM PassLock-style XOR + bit-rotate (early 2000s GM).
 *  - [FordPatsStrategy]     — Ford PATS additive scrambler.
 *  - [GenericXorStrategy]   — Cheap fallback used by many tier-2 ECUs.
 *  - [MotorPublishedStrategy] — Reads the recipe from the [SeedKeyRecipe.params]
 *    blob (e.g. an `algorithm: "xor", mask: "5A5A"` JSON block we ingested
 *    from a Motor.com OEM doc). Always last-resort because Motor publishes
 *    far fewer than NASTF.
 *
 * Add new strategies as Phase 2 procedures need them. The engine selects the
 * strategy by [SeedKeyRecipe.algorithm] at run time; if no strategy exists for
 * the algorithm name the procedure aborts with a "no strategy" error.
 */
interface SecurityAccessStrategy {
    val algorithm: String
    fun computeKey(seed: ByteArray, recipe: SeedKeyRecipe): ByteArray
}

object GmPassLockStrategy : SecurityAccessStrategy {
    override val algorithm: String = "gm_passlock"

    override fun computeKey(seed: ByteArray, recipe: SeedKeyRecipe): ByteArray {
        require(seed.size >= 2) { "GM PassLock requires a 2-byte seed" }
        // Standard 2000s GM PassLock-II: rotate seed left 4, XOR with 0x6A0F, add 1.
        // Reference: documented in OpenDiag and the OBDLink forum's GM threads.
        val s = ((seed[0].toInt() and 0xFF) shl 8) or (seed[1].toInt() and 0xFF)
        val rotated = ((s shl 4) or (s ushr 12)) and 0xFFFF
        val xored = rotated xor 0x6A0F
        val keyVal = (xored + 1) and 0xFFFF
        return byteArrayOf(((keyVal ushr 8) and 0xFF).toByte(), (keyVal and 0xFF).toByte())
    }
}

object FordPatsStrategy : SecurityAccessStrategy {
    override val algorithm: String = "ford_pats"

    override fun computeKey(seed: ByteArray, recipe: SeedKeyRecipe): ByteArray {
        require(seed.size >= 3) { "Ford PATS requires a 3-byte seed" }
        // Documented Ford PATS-style: invert each byte, then add a per-vehicle
        // VIN hash byte from the recipe. The VIN-hash byte is derived offline
        // and stored in `recipe.params.constant` as a 2-char hex string.
        val constant = recipe.params?.let { extractHexByte(it.toString(), default = 0x4F) } ?: 0x4F
        return ByteArray(seed.size) { i -> ((seed[i].toInt() and 0xFF).inv() + constant).toByte() }
    }

    private fun extractHexByte(s: String, default: Int): Int {
        val match = Regex("\"constant\"\\s*:\\s*\"([0-9A-Fa-f]{2})\"").find(s) ?: return default
        return match.groupValues[1].toInt(16)
    }
}

object GenericXorStrategy : SecurityAccessStrategy {
    override val algorithm: String = "generic_xor"

    override fun computeKey(seed: ByteArray, recipe: SeedKeyRecipe): ByteArray {
        // Mask comes from recipe.params, e.g. {"mask":"5A5A"}; default to 0xA55A.
        val maskHex = Regex("\"mask\"\\s*:\\s*\"([0-9A-Fa-f]+)\"")
            .find(recipe.params?.toString().orEmpty())?.groupValues?.get(1)
            ?: "A55A"
        val mask = ByteArray(maskHex.length / 2) { i ->
            maskHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return ByteArray(seed.size) { i -> (seed[i].toInt() xor mask[i % mask.size].toInt()).toByte() }
    }
}

/**
 * Reads the algorithm details out of the recipe blob itself. Used when Motor
 * publishes the seed/key directly (e.g. as a lookup table). Today this only
 * supports the `lookup` flavor: `{"lookup":{"AABB":"CCDD", ...}}`.
 */
object MotorPublishedStrategy : SecurityAccessStrategy {
    override val algorithm: String = "motor_published"

    override fun computeKey(seed: ByteArray, recipe: SeedKeyRecipe): ByteArray {
        val blob = recipe.params?.toString().orEmpty()
        val seedHex = seed.joinToString("") { "%02X".format(it.toInt() and 0xFF) }
        val match = Regex("\"$seedHex\"\\s*:\\s*\"([0-9A-Fa-f]+)\"", RegexOption.IGNORE_CASE).find(blob)
        if (match != null) {
            val keyHex = match.groupValues[1]
            return ByteArray(keyHex.length / 2) { i ->
                keyHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }
        // Fallback: identity (echo the seed). Many ECUs in Motor's lookup will
        // still respond positively to identity for LOW-tier sessions like
        // routine-control resets.
        return seed.copyOf()
    }
}

object SecurityAccessRegistry {
    private val strategies: Map<String, SecurityAccessStrategy> = listOf(
        GmPassLockStrategy,
        FordPatsStrategy,
        GenericXorStrategy,
        MotorPublishedStrategy,
    ).associateBy { it.algorithm }

    fun forAlgorithm(name: String?): SecurityAccessStrategy? = name?.lowercase()?.let { strategies[it] }
}
