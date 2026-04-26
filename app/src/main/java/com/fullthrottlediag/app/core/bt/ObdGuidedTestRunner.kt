package com.fullthrottlediag.app.core.bt

import timber.log.Timber

/**
 * Runs the fixed catalog of guided diagnostic tests (idle stability, charging system,
 * sensor verification, throttle response, cranking) by driving [ObdBluetoothService]'s
 * focused sensor capture.
 *
 * Extracted out of [ObdBluetoothService] so that the test catalog can grow without
 * bloating the transport class. Receives a [capture] lambda so it can be unit-tested
 * against a fake capture source.
 */
class ObdGuidedTestRunner(
    private val capture: suspend (signals: List<String>, durationMs: Long) -> ObdBluetoothService.CaptureResult,
) {
    data class GuidedTestResult(
        val testName: String,
        val passed: Boolean?,
        val summary: String,
        val data: Map<String, String> = emptyMap(),
        val frames: List<ObdFrame> = emptyList(),
    )

    suspend fun run(
        testName: String,
        parameters: Map<String, String> = emptyMap(),
    ): GuidedTestResult {
        Timber.tag(TAG).i("runGuidedTest: $testName params=$parameters")
        return when (testName) {
            "idle_stability" -> runIdleStabilityTest()
            "charging_system" -> runChargingSystemTest()
            "sensor_verification" -> runSensorVerificationTest(parameters)
            "throttle_response" -> runThrottleResponseTest()
            "cranking" -> runCrankingTest()
            else -> GuidedTestResult(
                testName,
                null,
                "Test '$testName' is not yet supported. Technician should perform this test manually.",
            )
        }
    }

    private suspend fun runIdleStabilityTest(): GuidedTestResult {
        val capture = capture(listOf("rpm", "engine_load", "stft_bank1", "ltft_bank1"), 15_000L)
        if (capture.frames.isEmpty()) return GuidedTestResult("idle_stability", null, "No data captured — vehicle may not be connected.")

        val rpmValues = capture.frames.mapNotNull { it.rpm }
        if (rpmValues.isEmpty()) return GuidedTestResult("idle_stability", null, "RPM data not available.")

        val avgRpm = rpmValues.average()
        val rpmVariance = rpmValues.map { (it - avgRpm) * (it - avgRpm) }.average()
        val rpmStdDev = kotlin.math.sqrt(rpmVariance)
        val stable = rpmStdDev < 50.0

        val data = mapOf(
            "avg_rpm" to "%.0f".format(avgRpm),
            "rpm_std_dev" to "%.1f".format(rpmStdDev),
            "frames_captured" to "${capture.frames.size}",
            "duration_ms" to "${capture.durationMs}",
        )
        val summary = if (stable) {
            "Idle is stable. Average RPM: ${"%.0f".format(avgRpm)}, std dev: ${"%.1f".format(rpmStdDev)} RPM."
        } else {
            "Idle is UNSTABLE. Average RPM: ${"%.0f".format(avgRpm)}, std dev: ${"%.1f".format(rpmStdDev)} RPM — fluctuation exceeds 50 RPM threshold."
        }
        return GuidedTestResult("idle_stability", stable, summary, data, capture.frames)
    }

    private suspend fun runChargingSystemTest(): GuidedTestResult {
        val capture = capture(listOf("voltage", "rpm"), 10_000L)
        if (capture.frames.isEmpty()) return GuidedTestResult("charging_system", null, "No data captured.")

        val voltages = capture.frames.mapNotNull { it.voltage }
        if (voltages.isEmpty()) return GuidedTestResult("charging_system", null, "Battery voltage data not available.")

        val avgVoltage = voltages.average()
        val minVoltage = voltages.min()
        val maxVoltage = voltages.max()
        val normal = avgVoltage in 13.5..14.8

        val data = mapOf(
            "avg_voltage" to "%.2f".format(avgVoltage),
            "min_voltage" to "%.2f".format(minVoltage),
            "max_voltage" to "%.2f".format(maxVoltage),
        )
        val summary = if (normal) {
            "Charging system operating normally. Average voltage: ${"%.2f".format(avgVoltage)}V (range: ${"%.2f".format(minVoltage)}-${"%.2f".format(maxVoltage)}V)."
        } else {
            "Charging system anomaly detected. Average voltage: ${"%.2f".format(avgVoltage)}V — expected 13.5-14.8V."
        }
        return GuidedTestResult("charging_system", normal, summary, data, capture.frames)
    }

    private suspend fun runSensorVerificationTest(parameters: Map<String, String>): GuidedTestResult {
        val sensorName = parameters["sensor"] ?: "all"
        val capture = capture(listOf(sensorName), 10_000L)
        if (capture.frames.isEmpty()) return GuidedTestResult("sensor_verification", null, "No data captured.")

        val nonNullCount = capture.frames.count { frame ->
            when (sensorName) {
                "rpm" -> frame.rpm != null
                "coolant_temp" -> frame.coolantTemp != null
                "o2_voltage" -> frame.o2Voltage != null
                "maf" -> frame.mafRate != null
                "voltage" -> frame.voltage != null
                else -> true
            }
        }
        val reliability = nonNullCount.toDouble() / capture.frames.size
        val responsive = reliability > 0.8

        val summary = "Sensor '$sensorName' responded in ${(reliability * 100).toInt()}% of frames (${nonNullCount}/${capture.frames.size})."
        return GuidedTestResult("sensor_verification", responsive, summary, mapOf("reliability" to "%.2f".format(reliability)))
    }

    private suspend fun runThrottleResponseTest(): GuidedTestResult {
        val capture = capture(listOf("throttle", "rpm", "engine_load"), 10_000L)
        if (capture.frames.isEmpty()) return GuidedTestResult("throttle_response", null, "No data captured.")

        val throttleValues = capture.frames.mapNotNull { it.throttlePos }
        val rpmValues = capture.frames.mapNotNull { it.rpm }
        if (throttleValues.isEmpty() || rpmValues.isEmpty()) return GuidedTestResult("throttle_response", null, "Insufficient data.")

        val throttleRange = (throttleValues.maxOrNull() ?: 0.0) - (throttleValues.minOrNull() ?: 0.0)
        val rpmRange = (rpmValues.maxOrNull() ?: 0.0) - (rpmValues.minOrNull() ?: 0.0)

        val data = mapOf(
            "throttle_range" to "%.1f".format(throttleRange),
            "rpm_range" to "%.0f".format(rpmRange),
        )
        val summary = "Throttle range: ${"%.1f".format(throttleRange)}%, RPM range: ${"%.0f".format(rpmRange)}. " +
            if (throttleRange < 5) "Throttle was nearly static — ask technician to vary throttle during test." else "Throttle variation captured."
        return GuidedTestResult("throttle_response", null, summary, data, capture.frames)
    }

    private suspend fun runCrankingTest(): GuidedTestResult {
        val capture = capture(listOf("rpm", "voltage"), 10_000L)
        if (capture.frames.isEmpty()) return GuidedTestResult("cranking", null, "No data captured.")

        val voltages = capture.frames.mapNotNull { it.voltage }
        val minVoltage = voltages.minOrNull()
        val data = mutableMapOf<String, String>()
        if (minVoltage != null) data["min_cranking_voltage"] = "%.2f".format(minVoltage)

        val summary = if (minVoltage != null && minVoltage < 9.6) {
            "Cranking voltage dropped to ${"%.2f".format(minVoltage)}V — below 9.6V threshold, possible weak battery or starter draw."
        } else if (minVoltage != null) {
            "Cranking voltage held at ${"%.2f".format(minVoltage)}V — within normal range."
        } else {
            "Voltage data not available during capture."
        }
        return GuidedTestResult("cranking", minVoltage?.let { it >= 9.6 }, summary, data, capture.frames)
    }

    companion object {
        private const val TAG = "ObdBt"
    }
}
