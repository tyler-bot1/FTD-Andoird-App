package com.fullthrottlediag.app.feature.leroy

import com.fullthrottlediag.app.core.model.SessionNote
import org.junit.Assert.assertEquals
import org.junit.Test

class LeroyNoteContextTest {

    @Test
    fun buildSessionNoteDiagnosticFactsKeepsRecentNonBlankNotes() {
        val notes = listOf(
            SessionNote(
                id = 1,
                sessionId = 42,
                authorName = "Advisor",
                content = "Customer says it loses power under load.",
                noteType = "customer_concern",
                createdAt = "2026-04-26T20:15:00Z",
            ),
            SessionNote(
                id = 2,
                sessionId = 42,
                authorName = "Technician",
                content = "   ",
                noteType = "observation",
                createdAt = "2026-04-26T20:20:00Z",
            ),
            SessionNote(
                id = 3,
                sessionId = 42,
                authorName = "Technician",
                content = "CAT B1S1 was 121.2 C at idle after warm-up.",
                noteType = "observation",
                createdAt = "2026-04-26T20:30:00Z",
            ),
        )

        assertEquals(
            listOf(
                "Session note from Advisor: Customer says it loses power under load.",
                "Session note from Technician: CAT B1S1 was 121.2 C at idle after warm-up.",
            ),
            buildSessionNoteDiagnosticFacts(notes),
        )
    }
}
