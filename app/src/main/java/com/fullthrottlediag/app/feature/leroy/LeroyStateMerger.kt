package com.fullthrottlediag.app.feature.leroy

import com.fullthrottlediag.app.core.model.LeroyAnalysisState

/**
 * Pure, stateless helpers for reconciling incoming Leroy partial analysis snapshots with
 * the accumulated state held by [LeroyViewModel]. Extracted so the merge semantics can be
 * unit-tested and reviewed independently of the ViewModel's side-effectful code.
 */
internal object LeroyStateMerger {

    /** Merge [incoming] on top of [current] preserving existing values for blank / empty fields. */
    fun merge(current: LeroyAnalysisState, incoming: LeroyAnalysisState): LeroyAnalysisState =
        current.copy(
            mode = incoming.mode.takeIf { it.isNotBlank() } ?: current.mode,
            status = incoming.status.takeIf { it.isNotBlank() } ?: current.status,
            currentAssessment = if (incoming.currentAssessment.summary.isNotBlank()
                && !isSummaryJsonFragment(incoming.currentAssessment.summary)
            ) {
                incoming.currentAssessment
            } else {
                current.currentAssessment
            },
            likelyCauses = mergeById(current.likelyCauses, incoming.likelyCauses) { it.id },
            recommendedNextChecks = mergeById(
                current.recommendedNextChecks, incoming.recommendedNextChecks,
            ) { it.id },
            observedSignals = mergeById(
                current.observedSignals, incoming.observedSignals,
            ) { it.id },
            questionsForTechnician = if (incoming.questionsForTechnician.isNotEmpty()) {
                incoming.questionsForTechnician
            } else {
                current.questionsForTechnician
            },
            changeLog = (current.changeLog + incoming.changeLog).distinctBy { it.id },
            userVisibleMessage = incoming.userVisibleMessage.takeIf { it.isNotBlank() }
                ?: current.userVisibleMessage,
            faultDomain = incoming.faultDomain?.takeIf { it.isNotBlank() }
                ?: current.faultDomain,
            contradictorySignals = incoming.contradictorySignals.takeIf { it.isNotEmpty() }
                ?: current.contradictorySignals,
            missingEvidence = incoming.missingEvidence.takeIf { it.isNotEmpty() }
                ?: current.missingEvidence,
            driveability = incoming.driveability?.takeIf { it.isNotBlank() }
                ?: current.driveability,
            urgency = incoming.urgency?.takeIf { it.isNotBlank() }
                ?: current.urgency,
            safetyRisk = incoming.safetyRisk || current.safetyRisk,
            safetyNotes = incoming.safetyNotes?.takeIf { it.isNotBlank() }
                ?: current.safetyNotes,
            customerSummary = incoming.customerSummary?.takeIf { it.isNotBlank() }
                ?: current.customerSummary,
            consequenceIfIgnored = incoming.consequenceIfIgnored?.takeIf { it.isNotBlank() }
                ?: current.consequenceIfIgnored,
        )

    private val JSON_FRAGMENT = Regex("""^\s*[\[{"']|^\s*[a-z_]+\s*:""")

    internal fun isSummaryJsonFragment(summary: String): Boolean {
        val t = summary.trim()
        return t.startsWith("{") || t.startsWith("[") || t.startsWith("\"")
            || JSON_FRAGMENT.containsMatchIn(t)
    }

    /**
     * Merge two lists where items with the same id in [incoming] replace their counterparts in
     * [existing]. New ids from [incoming] are appended. Order is preserved best-effort by
     * iterating the merged map in insertion order.
     */
    fun <T> mergeById(
        existing: List<T>,
        incoming: List<T>,
        idExtractor: (T) -> String,
    ): List<T> {
        if (incoming.isEmpty()) return existing
        val map = existing.associateBy(idExtractor).toMutableMap()
        for (item in incoming) {
            map[idExtractor(item)] = item
        }
        return map.values.toList()
    }
}
