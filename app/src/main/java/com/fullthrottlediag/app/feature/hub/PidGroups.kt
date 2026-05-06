package com.fullthrottlediag.app.feature.hub

/**
 * Pre-grouped PID bundles techs use when chasing a specific symptom or DTC family.
 *
 * Each group lists its ideal PID set. [pidKeys] are matched against [PidDescriptor.key]
 * in [ALL_PIDS] — entries that don't have a matching descriptor are silently skipped
 * (so a group like "Misfire" gracefully shows whatever fields we *do* have today and
 * fills out as we add PIDs in later phases).
 *
 * [requiresOemData] is true when the group's full value requires manufacturer-specific
 * mode-22 / UDS PIDs that are not exposed over generic mode 01 (per-cylinder misfire
 * counters, cam desired/actual, wheel speeds, trans input/output, knock retard, etc.).
 * The chart UI greys these groups out until OEM provider support lands in Phase 4.
 */
data class PidGroup(
    val key: String,
    val label: String,
    val category: GroupCategory,
    val pidKeys: List<String>,
    val requiresOemData: Boolean = false,
    val description: String = "",
)

enum class GroupCategory {
    Fuel,
    Air,
    Combustion,
    Electrical,
    Mechanical,
    Emissions,
    Triage,
}

object PidGroups {

    val QUICK_TRIAGE = PidGroup(
        key = "quick_triage",
        label = "Quick Triage",
        category = GroupCategory.Triage,
        description = "Broad engine snapshot — start here on any test drive.",
        pidKeys = listOf(
            "rpm", "speed", "throttle", "map", "maf",
            "fuelTrim", "ltftBank1", "o2", "coolant", "voltage",
        ),
    )

    val FUEL_AFR = PidGroup(
        key = "fuel_afr",
        label = "Fuel / AFR",
        category = GroupCategory.Fuel,
        description = "O2 switching, fuel trims, lambda actual vs commanded, vacuum leaks.",
        pidKeys = listOf(
            "o2", "o2DownB1S2", "o2UpB2S1", "o2DownB2S2",
            "wb1Lambda", "wb2Lambda",
            "lambdaActualB1", "lambdaCommandedB1",
            "fuelTrim", "ltftBank1", "stftBank2", "ltftBank2",
            "commandedAfr",
        ),
    )

    val THROTTLE_PEDAL = PidGroup(
        key = "throttle_pedal",
        label = "Throttle / Pedal",
        category = GroupCategory.Mechanical,
        description = "Pedal vs throttle correlation, hesitation, reduced power.",
        pidKeys = listOf(
            "accelPedal", "accelPedalD", "throttle", "absoluteThrottleB",
            "relativeThrottle", "commandedThrottleActuator", "rpm",
        ),
    )

    val AIRFLOW_LOAD = PidGroup(
        key = "airflow_load",
        label = "Airflow / Load",
        category = GroupCategory.Air,
        description = "MAF, MAP, BARO, intake restriction, false air.",
        pidKeys = listOf(
            "maf", "map", "barometric", "load", "absoluteLoad", "intake", "rpm", "throttle",
        ),
    )

    val MISFIRE = PidGroup(
        key = "misfire",
        label = "Misfire / Combustion",
        category = GroupCategory.Combustion,
        description = "Per-cylinder misfires, ignition timing, fueling reaction.",
        requiresOemData = true,
        pidKeys = listOf(
            "misfireCyl1", "misfireCyl2", "misfireCyl3", "misfireCyl4",
            "misfireCyl5", "misfireCyl6", "misfireCyl7", "misfireCyl8",
            "rpm", "timing", "fuelTrim", "ltftBank1", "o2", "map", "fuelRate",
        ),
    )

    val FUEL_PRESSURE = PidGroup(
        key = "fuel_pressure",
        label = "Fuel Delivery",
        category = GroupCategory.Fuel,
        description = "Low-side rail, HPFP cmd vs actual, pump duty, GDI tracking.",
        requiresOemData = true,
        pidKeys = listOf(
            "fuelGauge", "fuelRailGauge", "fuelRailAbs", "fuelRailVac",
            "hpfpActual", "hpfpDesired",
            "fuelTrim", "ltftBank1", "stftBank2", "ltftBank2",
            "rpm", "load", "fuelRate",
        ),
    )

    val EVAP = PidGroup(
        key = "evap",
        label = "EVAP / Purge",
        category = GroupCategory.Emissions,
        description = "Purge command effect on trims, EVAP leaks, tank pressure.",
        pidKeys = listOf(
            "commandedPurge", "evapPressure",
            "fuelTrim", "ltftBank1", "stftBank2", "ltftBank2",
            "o2", "rpm", "fuelLevel",
        ),
    )

    val COOLING = PidGroup(
        key = "cooling",
        label = "Cooling System",
        category = GroupCategory.Mechanical,
        description = "Thermostat behavior, fan PWM, AC load on temps.",
        requiresOemData = true,
        pidKeys = listOf(
            "coolant", "speed", "load", "ambientTemp", "rpm",
            "coolingFanDuty", "oilTemp", "oilTempDme", "transOilTemp",
        ),
    )

    val CAM_CRANK = PidGroup(
        key = "cam_crank",
        label = "Cam / Crank / VVT",
        category = GroupCategory.Mechanical,
        description = "Cam desired vs actual, timing chain, VVT/VTC/VVEL response.",
        requiresOemData = true,
        pidKeys = listOf(
            "camIntakeB1Desired", "camIntakeB1Actual",
            "camIntakeB2Desired", "camIntakeB2Actual",
            "camExhaustB1Actual", "camExhaustB1Desired",
            "vtecEngaged", "vvelActual",
            "rpm", "oilTemp", "timing",
        ),
    )

    val CHARGING = PidGroup(
        key = "charging",
        label = "Charging / Electrical",
        category = GroupCategory.Electrical,
        description = "Voltage stability under load, alternator behavior.",
        pidKeys = listOf("voltage", "rpm", "load"),
    )

    val TRANSMISSION = PidGroup(
        key = "transmission",
        label = "Transmission",
        category = GroupCategory.Mechanical,
        description = "Gear cmd vs actual, slip, ATF temp, input/output speed, TCC apply.",
        requiresOemData = true,
        pidKeys = listOf(
            "transGear", "transGearActual", "transGearCommanded",
            "transInputSpeed", "transOutputSpeed", "transOilTemp",
            "cvtRatio", "cvtTemp", "cvtLinePressure",
            "speed", "throttle", "rpm", "load",
        ),
    )

    val MAINTENANCE = PidGroup(
        key = "maintenance",
        label = "Maintenance Minder",
        category = GroupCategory.Triage,
        description = "Honda Maintenance Minder code (B12 etc.) and oil life percentage.",
        requiresOemData = true,
        pidKeys = listOf("maintenanceMinder", "oilLifePercent", "odometer", "runTime"),
    )

    val BOOST = PidGroup(
        key = "boost",
        label = "Turbo / Boost",
        category = GroupCategory.Air,
        description = "Cmd vs actual boost, wastegate, charge leaks, heat soak.",
        requiresOemData = true,
        pidKeys = listOf(
            "boostDesired", "boostActual", "boostActualOem", "boostModelOem",
            "wastegateCmd", "wastegatePosition",
            "map", "barometric", "throttle", "rpm", "maf", "intake",
        ),
    )

    val IDLE = PidGroup(
        key = "idle",
        label = "Idle Control",
        category = GroupCategory.Combustion,
        description = "Idle stability, surge, stall, IAC step, AC-load compensation.",
        pidKeys = listOf(
            "rpm", "throttle", "idleAirControl",
            "fuelTrim", "ltftBank1", "map", "coolant",
        ),
    )

    val EGR = PidGroup(
        key = "egr",
        label = "EGR Function",
        category = GroupCategory.Emissions,
        description = "EGR cmd vs feedback, MAP/MAF response, idle quality.",
        pidKeys = listOf(
            "commandedEgr", "map", "maf", "fuelTrim", "o2", "rpm",
        ),
    )

    val AC_PERFORMANCE = PidGroup(
        key = "ac_performance",
        label = "AC / Engine Load",
        category = GroupCategory.Mechanical,
        description = "Compressor cycling, idle compensation, fan response.",
        requiresOemData = true,
        pidKeys = listOf("rpm", "throttle", "coolant"),
    )

    val WHEEL_SPEED = PidGroup(
        key = "wheel_speed",
        label = "ABS / Wheel Speed",
        category = GroupCategory.Mechanical,
        description = "Wheel speed match, tone ring, false ABS / TC events.",
        requiresOemData = true,
        pidKeys = listOf(
            "wheelSpeedLf", "wheelSpeedRf", "wheelSpeedLr", "wheelSpeedRr", "speed",
        ),
    )

    val INTAKE_LEAK = PidGroup(
        key = "intake_leak",
        label = "Intake / Vacuum Leak",
        category = GroupCategory.Air,
        description = "Unmetered air pattern — high idle trims, MAF/MAP mismatch.",
        pidKeys = listOf(
            "fuelTrim", "ltftBank1", "stftBank2", "ltftBank2",
            "map", "maf", "o2", "rpm", "throttle", "intake",
        ),
    )

    val CATALYST = PidGroup(
        key = "catalyst",
        label = "Catalyst Efficiency",
        category = GroupCategory.Emissions,
        description = "Up vs downstream O2, P0420 / P0430 type checks.",
        pidKeys = listOf(
            "o2", "o2DownB1S2", "o2UpB2S1", "o2DownB2S2",
            "fuelTrim", "ltftBank1", "stftBank2", "ltftBank2",
        ),
    )

    val START_NO_START = PidGroup(
        key = "start_no_start",
        label = "Start / No-Start",
        category = GroupCategory.Triage,
        description = "Crank RPM, fuel/spark presence, voltage drop while cranking.",
        pidKeys = listOf(
            "rpm", "throttle", "coolant", "intake", "map", "voltage", "fuelRate",
        ),
    )

    val KNOCK_SPARK = PidGroup(
        key = "knock_spark",
        label = "Knock / Spark",
        category = GroupCategory.Combustion,
        description = "Timing pull under load, pinging, heat-related retard.",
        requiresOemData = true,
        pidKeys = listOf(
            "knockRetard", "knockRetardB1", "knockRetardB2",
            "timing", "load", "rpm", "map", "intake",
        ),
    )

    /** All groups, ordered with Quick Triage first as the default chip. */
    val ALL: List<PidGroup> = listOf(
        QUICK_TRIAGE,
        FUEL_AFR,
        AIRFLOW_LOAD,
        MISFIRE,
        FUEL_PRESSURE,
        EVAP,
        THROTTLE_PEDAL,
        BOOST,
        IDLE,
        INTAKE_LEAK,
        CATALYST,
        EGR,
        COOLING,
        CHARGING,
        CAM_CRANK,
        TRANSMISSION,
        AC_PERFORMANCE,
        WHEEL_SPEED,
        START_NO_START,
        KNOCK_SPARK,
        MAINTENANCE,
    )

    fun byKey(key: String): PidGroup? = ALL.firstOrNull { it.key == key }
}

/**
 * The PID keys from this group that actually exist in [ALL_PIDS]. Use this anywhere
 * you want to drive selection or chart series — it filters out PIDs that aren't
 * captured yet so a "Misfire" chip in Phase 1 still shows the timing + fuel-trim
 * lines we have, then auto-grows to the per-cyl counters once OEM providers ship.
 */
fun PidGroup.availablePidKeys(): List<String> {
    val known = ALL_PIDS.map { it.key }.toSet()
    return pidKeys.filter { it in known }
}
