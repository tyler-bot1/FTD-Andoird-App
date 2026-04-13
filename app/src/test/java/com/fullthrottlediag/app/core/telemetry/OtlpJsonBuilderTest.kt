package com.fullthrottlediag.app.core.telemetry

import org.junit.Assert.assertTrue
import org.junit.Test

class OtlpJsonBuilderTest {

    @Test
    fun build_containsResourceScopeAndEscapesQuotes() {
        val json = OtlpJsonBuilder.build(
            OtlpResourceMeta("1.0", "dev", "Pixel", "14", "store-a"),
            listOf(
                OtlpLogLine(
                    timeNs       = 1_700_000_000_000_000_000L,
                    severity     = FtdTelemetry.SEVERITY_INFO,
                    severityText = "INFO",
                    body         = """He said "hello"""" + "\nline2",
                    tag          = "API",
                    screen       = "login",
                    user         = "u1",
                    attributes   = mapOf("ai.operation" to "analyze_batch"),
                ),
            ),
        )
        assertTrue(json.contains(""""stringValue":"ftd-android""""))
        assertTrue(json.contains(""""name":"ftd.android""""))
        assertTrue(json.contains(""""timeUnixNano":"1700000000000000000""""))
        assertTrue(json.contains("He said \\\"hello\\\""))
        assertTrue(json.contains("\\nline2"))
        assertTrue(json.contains(""""key":"ai.operation""""))
        assertTrue(json.contains("analyze_batch"))
    }
}
