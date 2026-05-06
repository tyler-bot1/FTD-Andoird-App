package com.fullthrottlediag.app.core.units

/**
 * Pure stateless conversion of a (value, source-unit) pair to a display-ready
 * (value, unit) pair under the active [UnitSystem]. Lives outside Compose and
 * Hilt so it can be unit-tested and called from any layer (UI tiles, charts,
 * Leroy report builders, etc.).
 *
 * The "source unit" string must match what [com.fullthrottlediag.app.feature.hub.PidDescriptor.unit]
 * uses (`"kPa"`, `"°C"`, `"km/h"` / `"mph"` ⟂ canonical lookup is normalized
 * inside [convert]). PIDs whose unit is dimensionless (`"%"`, `"V"`, `"rpm"`,
 * `"°"`, etc.) round-trip unchanged in either system.
 */
object UnitFormatter {

    data class Display(val value: Double?, val unit: String)

    /** Hint for pressure PIDs that should prefer inHg (vacuum/atmospheric)
     *  rather than psi when in [UnitSystem.Imperial]. MAP and BARO are the
     *  classic candidates — techs read those as inHg of vacuum, not psi. */
    enum class PressureKind { Boost, Vacuum }

    /**
     * Convert the raw extractor value to the unit system the user picked.
     *
     * @param value raw value as the OBD-II protocol reports it (always SI/metric
     *   for unit-bearing PIDs; null if the ECU didn't provide a reading).
     * @param sourceUnit the canonical source unit string from [PidDescriptor.unit].
     * @param system the user's active [UnitSystem].
     * @param pressureKind hint for pressure PIDs (default [PressureKind.Boost]).
     */
    fun convert(
        value: Double?,
        sourceUnit: String,
        system: UnitSystem,
        pressureKind: PressureKind = PressureKind.Boost,
    ): Display {
        if (system == UnitSystem.Metric || value == null) {
            return Display(value, sourceUnit)
        }
        // Imperial branch: map by canonical SI unit.
        return when (normalize(sourceUnit)) {
            "km/h"  -> Display(value * 0.621371, "mph")
            "mph"   -> Display(value, "mph") // already imperial
            "°C", "C" -> Display(value * 9.0 / 5.0 + 32.0, "°F")
            "°F"    -> Display(value, "°F")
            "kPa"   -> when (pressureKind) {
                PressureKind.Boost  -> Display(value * 0.145038, "psi")
                PressureKind.Vacuum -> Display(value * 0.2953, "inHg")
            }
            "Pa"    -> when (pressureKind) {
                PressureKind.Boost  -> Display(value * 0.000145038, "psi")
                PressureKind.Vacuum -> Display(value * 0.0002953, "inHg")
            }
            "bar"   -> Display(value * 14.5038, "psi")
            "g/s"   -> Display(value * 0.132277, "lb/min")
            "km"    -> Display(value * 0.621371, "mi")
            "L/h"   -> Display(value * 0.264172, "gal/h")
            "L"     -> Display(value * 0.264172, "gal")
            // Pass-through for dimensionless / already-imperial / time / count.
            else    -> Display(value, sourceUnit)
        }
    }

    /** Format the converted value as a string, with sensible precision per unit. */
    fun formatValue(display: Display): String {
        val v = display.value ?: return "--"
        return when (display.unit) {
            "mph", "rpm" -> v.toInt().toString()
            "psi", "inHg", "bar", "kPa", "Pa" -> "%.1f".format(v)
            "°F", "°C" -> v.toInt().toString()
            "V" -> "%.2f".format(v)
            "λ" -> "%.3f".format(v)
            else -> if (v.isFinite() && v >= 100) v.toInt().toString() else "%.1f".format(v)
        }
    }

    private fun normalize(unit: String): String = unit.trim()
}
