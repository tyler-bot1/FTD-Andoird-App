package com.fullthrottlediag.app.feature.live

data class PidCoverageSummary(
    val observedKeys: Set<String>,
    val expectedKeys: Set<String>,
    val missingExpectedKeys: Set<String>,
    val extraObservedKeys: Set<String>,
)

/**
 * Conservative J1979 baseline for a 2014 gas F-150 class light truck.
 *
 * This is intentionally standard OBD-II only. Ford-enhanced Mode 22 coverage
 * depends on the connected ECU and any matching OEM provider.
 */
val F150_STANDARD_OBD_BASELINE_KEYS: Set<String> = setOf(
    "rpm",
    "speed",
    "coolant",
    "load",
    "timing",
    "fuelTrim",
    "ltftBank1",
    "stftBank2",
    "ltftBank2",
    "o2",
    "o2DownB1S2",
    "map",
    "maf",
    "intake",
    "barometric",
    "throttle",
    "voltage",
    "runTime",
    "fuelLevel",
    "commandedPurge",
    "commandedAfr",
    "ambientTemp",
)

fun buildPidCoverageSummary(
    observedKeys: Set<String>,
    expectedKeys: Set<String> = F150_STANDARD_OBD_BASELINE_KEYS,
): PidCoverageSummary {
    return PidCoverageSummary(
        observedKeys = observedKeys,
        expectedKeys = expectedKeys,
        missingExpectedKeys = expectedKeys - observedKeys,
        extraObservedKeys = observedKeys - expectedKeys,
    )
}
