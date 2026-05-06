package com.fullthrottlediag.app.core.bt.oem

/**
 * North-American VIN model year from position 10 (ISO 3779 VIS).
 *
 * Letters repeat every 30 years — for OBD-II–era tooling we resolve ambiguity by taking
 * the **later** of the two plausible years (`max(cycle₁, cycle₁ + 30)`), which aligns
 * a 1984-vs-2014 `E` code with MY2014 for light trucks manufactured this century.
 *
 * Digit codes `1`–`9` map to MY2001–MY2009.
 */
@Suppress("MagicNumber") // Calendar years from VIN spec
internal fun northAmericanModelYearFromVin(vin17: String): Int? {
    if (vin17.length != 17) return null
    val c = vin17[9].uppercaseChar()
    if (c in '1'..'9') return 2000 + c.digitToInt()
    val y1 = YEAR_CODE_PRIMARY[c] ?: return null
    return maxOf(y1, y1 + 30)
}

@Suppress("MagicNumber") // Historical model years keyed by MY letter (SAE/VIN convention)
private val YEAR_CODE_PRIMARY: Map<Char, Int> =
    mapOf(
        'A' to 1980, 'B' to 1981, 'C' to 1982, 'D' to 1983,
        'E' to 1984, 'F' to 1985, 'G' to 1986, 'H' to 1987,
        'J' to 1988, 'K' to 1989, 'L' to 1990, 'M' to 1991,
        'N' to 1992, 'P' to 1993, 'R' to 1994, 'S' to 1995,
        'T' to 1996, 'V' to 1997, 'W' to 1998, 'X' to 1999,
        'Y' to 2000,
    )
