package com.fullthrottlediag.app.core.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredDiagnosisParsingTest {

    private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

    @OptIn(ExperimentalSerializationApi::class)
    private val snakeCaseJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        namingStrategy = JsonNamingStrategy.SnakeCase
    }

    @Test
    fun parseCamelCaseJson() {
        val json = """
        {
            "summary": "Engine misfire on cylinder 2",
            "urgency": "high",
            "customerConcern": "Rough idle",
            "likelyCauses": [
                { "description": "Ignition coil failure", "confidence": 0.85, "supportingEvidence": ["P0302 DTC", "Misfire count high"] },
                { "description": "Spark plug fouling", "confidence": 0.60 }
            ],
            "nextSteps": ["Swap coil packs", "Check spark plugs"],
            "recommendedTests": ["Compression test", "Leak-down test"],
            "escalateToDeepAnalysis": true
        }
        """.trimIndent()

        val diag = lenientJson.decodeFromString<StructuredDiagnosis>(json)
        assertEquals("Engine misfire on cylinder 2", diag.summary)
        assertEquals("high", diag.urgency)
        assertEquals("Rough idle", diag.customerConcern)
        assertEquals(2, diag.likelyCauses.size)
        assertEquals(0.85, diag.likelyCauses[0].confidence, 0.001)
        assertEquals(listOf("P0302 DTC", "Misfire count high"), diag.likelyCauses[0].supportingEvidence)
        assertEquals(emptyList<String>(), diag.likelyCauses[1].supportingEvidence)
        assertEquals(listOf("Swap coil packs", "Check spark plugs"), diag.nextSteps)
        assertEquals(listOf("Compression test", "Leak-down test"), diag.recommendedTests)
        assertTrue(diag.escalateToDeepAnalysis)
    }

    @Test
    fun parseSnakeCaseJson() {
        val json = """
        {
            "summary": "Catalytic converter degradation",
            "urgency": "medium",
            "customer_concern": "Check engine light on",
            "likely_causes": [
                { "description": "Cat below threshold", "confidence": 0.72, "supporting_evidence": ["P0420 stored"] }
            ],
            "next_steps": ["Monitor catalyst efficiency"],
            "recommended_tests": ["Oxygen sensor waveform analysis"],
            "escalate_to_deep_analysis": false,
            "reasoning_chain": ["P0420 indicates catalyst efficiency", "Bank 1 sensor ratio trending"],
            "supporting_signals": ["LTFT Bank1 +8%"]
        }
        """.trimIndent()

        val diag = snakeCaseJson.decodeFromString<StructuredDiagnosis>(json)
        assertEquals("Catalytic converter degradation", diag.summary)
        assertEquals("medium", diag.urgency)
        assertEquals("Check engine light on", diag.customerConcern)
        assertEquals(1, diag.likelyCauses.size)
        assertEquals("Cat below threshold", diag.likelyCauses[0].description)
        assertEquals(listOf("P0420 stored"), diag.likelyCauses[0].supportingEvidence)
        assertEquals(listOf("Monitor catalyst efficiency"), diag.nextSteps)
        assertEquals(listOf("Oxygen sensor waveform analysis"), diag.recommendedTests)
        assertFalse(diag.escalateToDeepAnalysis)
        assertEquals(listOf("P0420 indicates catalyst efficiency", "Bank 1 sensor ratio trending"), diag.reasoningChain)
        assertEquals(listOf("LTFT Bank1 +8%"), diag.supportingSignals)
    }

    @Test
    fun parseMinimalJson_defaultsApplied() {
        val json = """{"summary": "All clear"}"""
        val diag = lenientJson.decodeFromString<StructuredDiagnosis>(json)
        assertEquals("All clear", diag.summary)
        assertEquals("low", diag.urgency)
        assertEquals("", diag.customerConcern)
        assertEquals(emptyList<DiagnosisCause>(), diag.likelyCauses)
        assertEquals(emptyList<String>(), diag.nextSteps)
        assertEquals(emptyList<String>(), diag.recommendedTests)
        assertFalse(diag.escalateToDeepAnalysis)
    }

    @Test
    fun parseIgnoresUnknownFields() {
        val json = """{"summary": "Test", "unknownField": 42, "anotherUnknown": "data"}"""
        val diag = lenientJson.decodeFromString<StructuredDiagnosis>(json)
        assertEquals("Test", diag.summary)
    }

    @Test
    fun sessionOutcomeRequest_defaultRepairActionsIsEmptyList() {
        val req = SessionOutcomeRequest()
        assertEquals(emptyList<String>(), req.repairActions)
        assertFalse(req.resolved)
    }

    @Test
    fun sessionOutcomeRequest_serializesRepairActions() {
        val req = SessionOutcomeRequest(repairActions = listOf("Changed oil"), resolved = true, notes = "Fixed")
        val json = Json.encodeToString(SessionOutcomeRequest.serializer(), req)
        assertTrue("JSON must contain repairActions", json.contains("repairActions"))
        assertTrue("JSON must contain the action", json.contains("Changed oil"))
    }

    @Test
    fun sessionOutcomeRequest_serializesDefaultOutcomeContractFields() {
        val json = Json.encodeToString(SessionOutcomeRequest.serializer(), SessionOutcomeRequest())
        assertTrue("JSON must contain default empty repairActions", json.contains(""""repairActions":[]"""))
        assertTrue("JSON must contain default resolved=false", json.contains(""""resolved":false"""))
    }

    @Test
    fun streamAnalysisRequest_structuredDefaultTrue() {
        val req = StreamAnalysisRequest()
        assertTrue(req.structured)
    }
}
