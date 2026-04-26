package com.fullthrottlediag.app.core.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticRepositoryConstantsTest {

    @Test
    fun structuredMarker_startsWithNullChar() {
        val marker = DiagnosticRepository.STRUCTURED_MARKER
        assertTrue(marker.startsWith("\u0000"))
    }

    @Test
    fun structuredMarker_canSplitPayloadCorrectly() {
        val marker = DiagnosticRepository.STRUCTURED_MARKER
        val payload = """{"summary": "test"}"""
        val combined = "$marker$payload"
        assertTrue(combined.startsWith(marker))
        assertEquals(payload, combined.removePrefix(marker))
    }

    @Test
    fun structuredMarker_notPresentInNormalToken() {
        val normalToken = "The engine shows signs of "
        assertTrue(!normalToken.contains(DiagnosticRepository.STRUCTURED_MARKER))
    }
}
