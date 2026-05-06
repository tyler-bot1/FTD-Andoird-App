package com.fullthrottlediag.app.core.diagnostics

import com.fullthrottlediag.app.feature.hub.PidGroup
import com.fullthrottlediag.app.feature.hub.PidGroups

/**
 * Maps observed DTCs to the chart graph group most likely to help diagnose them.
 *
 * Used by the hub / live screens to surface a "DTC suggests Fuel / AFR — tap to load"
 * banner above the chart. Rules deliberately favor the most useful single group; if
 * multiple matches happen we pick the first ranked entry — the tech can always swap
 * groups manually with the chip row.
 */
object DtcGroupSuggestions {

    private data class Rule(
        val groupKey: String,
        val matches: (String) -> Boolean,
        val rank: Int,
    )

    private val rules: List<Rule> = listOf(
        // Fuel / AFR — lean / rich, fuel trim out of range
        Rule(PidGroups.FUEL_AFR.key, { it in setOf("P0171", "P0172", "P0173", "P0174", "P0175") }, 10),
        Rule(PidGroups.FUEL_AFR.key, { it.startsWith("P013") || it.startsWith("P014") }, 20), // O2/AFR sensor codes

        // Throttle / Pedal correlation
        Rule(PidGroups.THROTTLE_PEDAL.key, { it in setOf("P0121", "P0122", "P0123", "P0124", "P2135", "P2138") }, 10),
        Rule(PidGroups.THROTTLE_PEDAL.key, { it.startsWith("P122") }, 20),

        // Cam / Crank correlation, VVT
        Rule(PidGroups.CAM_CRANK.key, { it in setOf("P0016", "P0017", "P0018", "P0019", "P0008", "P0009") }, 10),
        Rule(PidGroups.CAM_CRANK.key, { it in setOf("P0010", "P0011", "P0012", "P0013", "P0014", "P0015", "P0020", "P0021", "P0022", "P0023", "P0024", "P0025") }, 20),

        // Misfire — random + per-cylinder
        Rule(PidGroups.MISFIRE.key, { it.startsWith("P030") && it.length == 5 }, 10),

        // Catalyst efficiency
        Rule(PidGroups.CATALYST.key, { it in setOf("P0420", "P0421", "P0422", "P0423", "P0424", "P0430", "P0431", "P0432", "P0433", "P0434") }, 10),

        // EVAP / Purge
        Rule(PidGroups.EVAP.key, { it in setOf("P0440", "P0441", "P0442", "P0443", "P0444", "P0445", "P0446", "P0447", "P0448", "P0449", "P0450", "P0451", "P0452", "P0453", "P0455", "P0456", "P0457") }, 10),

        // Cooling / thermostat
        Rule(PidGroups.COOLING.key, { it in setOf("P0117", "P0118", "P0119", "P0125", "P0126", "P0128", "P0217") }, 10),
        Rule(PidGroups.COOLING.key, { it in setOf("P0480", "P0481", "P0482", "P0483") }, 20), // fan circuits

        // Fuel pressure / pump / regulator
        Rule(PidGroups.FUEL_PRESSURE.key, { it in setOf("P0087", "P0088", "P0089", "P0090", "P0091", "P0092", "P0190", "P0191", "P0192", "P0193", "P0194") }, 10),
        Rule(PidGroups.FUEL_PRESSURE.key, { it in setOf("P0230", "P0231", "P0232", "P0628", "P0629") }, 20), // pump circuits

        // Boost / turbo
        Rule(PidGroups.BOOST.key, { it in setOf("P0234", "P0235", "P0236", "P0237", "P0238", "P0245", "P0246", "P0247", "P0248", "P0299") }, 10),
        Rule(PidGroups.BOOST.key, { it in setOf("P0033", "P0034", "P0035", "P0045", "P0046", "P0047", "P0048", "P0049") }, 20), // wastegate / boost solenoid

        // EGR
        Rule(PidGroups.EGR.key, { it in setOf("P0400", "P0401", "P0402", "P0403", "P0404", "P0405", "P0406", "P0407", "P0408", "P0409") }, 10),

        // Knock / spark control
        Rule(PidGroups.KNOCK_SPARK.key, { it in setOf("P0324", "P0325", "P0326", "P0327", "P0328", "P0329", "P0330", "P0331", "P0332", "P0333", "P0334") }, 10),

        // Charging / electrical
        Rule(PidGroups.CHARGING.key, { it in setOf("P0562", "P0563", "P0620", "P0621", "P0622", "P0625", "P0626") }, 10),

        // Idle control
        Rule(PidGroups.IDLE.key, { it in setOf("P0505", "P0506", "P0507", "P0508", "P0509") }, 10),

        // Transmission — broad P07xx range
        Rule(PidGroups.TRANSMISSION.key, { it.startsWith("P07") || it.startsWith("P08") }, 10),

        // ABS / wheel speed — C-codes from chassis controller
        Rule(PidGroups.WHEEL_SPEED.key, { it.startsWith("C") }, 10),

        // MAP / MAF / load airflow sensor codes → Airflow group
        Rule(PidGroups.AIRFLOW_LOAD.key, { it in setOf("P0100", "P0101", "P0102", "P0103", "P0104", "P0105", "P0106", "P0107", "P0108", "P0109") }, 10),
    )

    /**
     * Pick a single suggested group from the supplied DTC list. Returns null when no
     * rules match (for example: only U-codes / network codes that aren't powertrain).
     *
     * Rule rank is preserved — lower rank wins when several groups apply. We don't try
     * to be clever about ranking by frequency; a tech tapping different chips is fine.
     */
    fun suggest(dtcs: Collection<String>): PidGroup? {
        if (dtcs.isEmpty()) return null
        val normalized = dtcs.map { it.uppercase().trim() }
        val match = rules
            .asSequence()
            .filter { rule -> normalized.any(rule.matches) }
            .minByOrNull { it.rank }
            ?: return null
        return PidGroups.byKey(match.groupKey)
    }
}
