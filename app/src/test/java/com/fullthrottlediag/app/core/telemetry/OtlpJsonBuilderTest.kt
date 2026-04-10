package com.fullthrottlediag.app.core.telemetry

import org.junit.Assert.assertTrue
import org.junit.Test

class OtlpJsonBuilderTest {

    @Test
    fun build_containsResourceScopeAndEscapesQuotes() {
        val json = OtlpJsonBuilder.build(
            OtlpResourceMeta("1.0", "dev", "Pixel", "14"),
            listOf(
                OtlpLogLine(
                    timeNs       = 1_700_000_000_000_000_000L,
                    severity     = FtdTelemetry.SEVERITY_INFO,
                    severityText = "INFO",
                    body         = """He said "hello"""" + "\nline2",
                    tag          = "API",
                    screen       = "login",
                    user         = "u1",
                ),
            ),
        )
        assertTrue(json.contains(""""stringValue":"ftd-android""""))
        assertTrue(json.contains(""""name":"ftd.android""""))
        assertTrue(json.contains(""""timeUnixNano":"1700000000000000000""""))
        assertTrue(json.contains("He said \\\"hello\\\""))
        assertTrue(json.contains("\\nline2"))
    }
}
