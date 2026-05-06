package com.fullthrottlediag.app.feature.leroy

import com.fullthrottlediag.app.core.model.SessionNote

fun buildSessionNoteDiagnosticFacts(
    notes: List<SessionNote>,
    maxNotes: Int = 8,
): List<String> =
    notes
        .asSequence()
        .mapNotNull { note ->
            val content = note.content.trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val author = note.authorName.trim().ifBlank { "Technician" }
            "Session note from $author: $content"
        }
        .take(maxNotes)
        .toList()
