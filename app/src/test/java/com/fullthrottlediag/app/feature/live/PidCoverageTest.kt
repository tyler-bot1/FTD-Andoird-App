package com.fullthrottlediag.app.feature.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PidCoverageTest {

    @Test
    fun f150BaselineIncludesCoreGasTruckPids() {
        assertTrue("rpm should be expected", F150_STANDARD_OBD_BASELINE_KEYS.contains("rpm"))
        assertTrue("fuel trims should be expected", F150_STANDARD_OBD_BASELINE_KEYS.contains("ltftBank1"))
        assertTrue("voltage should be expected", F150_STANDARD_OBD_BASELINE_KEYS.contains("voltage"))
    }

    @Test
    fun coverageSummaryComputesMissingAndExtraKeys() {
        val summary = buildPidCoverageSummary(
            observedKeys = setOf("rpm", "speed", "voltage", "boostActual"),
            expectedKeys = setOf("rpm", "speed", "coolant", "voltage"),
        )

        assertEquals(setOf("coolant"), summary.missingExpectedKeys)
        assertEquals(setOf("boostActual"), summary.extraObservedKeys)
    }
}
