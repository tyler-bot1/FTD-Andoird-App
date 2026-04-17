package com.fullthrottlediag.app.core.bt

/**
 * Available mock vehicle/fault scenarios for emulator testing.
 * Selected from the Admin screen and persisted across sessions.
 */
enum class MockVehicleScenario(
    val displayName: String,
    val description: String,
    val dtcCodes: List<String> = emptyList(),
) {
    HEALTHY_IDLE(
        displayName = "Healthy Idle",
        description = "Normal warm engine. Stable RPM ~750, good trims, charging voltage OK.",
    ),
    COLD_START_WARMUP(
        displayName = "Cold Start Warm-up",
        description = "Engine starting cold. RPM high, coolant climbing, rich mixture.",
    ),
    ROUGH_IDLE_MISFIRE(
        displayName = "Rough Idle / Misfire",
        description = "Unstable RPM, large STFT swings, cylinder misfire pattern.",
        dtcCodes = listOf("P0300", "P0301"),
    ),
    LEAN_CONDITION(
        displayName = "Lean Condition (P0171)",
        description = "High positive fuel trims, low MAF, O2 sensor reading lean.",
        dtcCodes = listOf("P0171", "P0174"),
    ),
    OVERHEATING(
        displayName = "Overheating Engine",
        description = "Coolant temp climbing toward 110°C+, thermostat fault pattern.",
        dtcCodes = listOf("P0217"),
    ),
    WEAK_BATTERY(
        displayName = "Weak Battery / Charging Fault",
        description = "Voltage dropping 11–12V, unstable at idle, alternator suspect.",
        dtcCodes = listOf("P0562"),
    ),
    HIGH_SPEED_CRUISE(
        displayName = "Highway Cruise",
        description = "Steady 65 mph, RPM ~2200, load moderate, trims stable.",
    ),
}
