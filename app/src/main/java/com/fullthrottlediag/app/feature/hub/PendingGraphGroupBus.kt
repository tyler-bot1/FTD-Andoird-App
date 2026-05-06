package com.fullthrottlediag.app.feature.hub

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Phase 5 — process-wide single-shot bus for "open this graph group on the next
 * live-data screen render".
 *
 * Used when Leroy decides a complaint maps to a specific [PidGroup] and surfaces
 * an "Open <label> graph" CTA: the Leroy screen calls [request] with the group
 * key + a back-navigation, and [LiveDataViewModel] / [DiagnosticHubViewModel]
 * both call [consume] on init to pick up and apply the pending key, then clear it.
 *
 * Singleton state is appropriate because the request is transient (single-shot)
 * and Hilt lifecycle is overkill — we don't want this scoped to either screen.
 */
object PendingGraphGroupBus {
    private val _pendingGroupKey = MutableStateFlow<String?>(null)
    val pendingGroupKey: StateFlow<String?> = _pendingGroupKey.asStateFlow()

    fun request(groupKey: String) {
        _pendingGroupKey.value = groupKey
    }

    /** Returns the pending key (if any) and immediately clears it. */
    fun consume(): String? {
        val current = _pendingGroupKey.value
        if (current != null) _pendingGroupKey.value = null
        return current
    }
}
