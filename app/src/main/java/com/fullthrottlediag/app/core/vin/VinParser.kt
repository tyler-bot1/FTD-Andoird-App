package com.fullthrottlediag.app.core.vin

/**
 * Extracts a 17-character VIN from OCR text (ignores spaces, dashes, line breaks).
 * Uses the standard alphabet without I, O, Q.
 */
object VinParser {

    private val vinChars = Regex("[A-HJ-NPR-Z0-9]{17}", RegexOption.IGNORE_CASE)

    fun findFirstVin(raw: String): String? {
        val compact = raw.uppercase().replace(Regex("[^A-HJ-NPR-Z0-9]"), "")
        return vinChars.find(compact)?.value?.uppercase()
    }
}
