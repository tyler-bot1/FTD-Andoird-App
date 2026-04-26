package com.fullthrottlediag.app.core.tracking

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Application-scoped holder for the currently active Leroy analysis.
 * Survives navigation — allows any screen to show the persistent
 * "Leroy is analyzing" banner and deep-link back to the running session,
 * similar to an in-progress phone call indicator.
 *
 * Also holds the active `leroyId` so that when a technician navigates
 * away and returns, the Leroy screen can reopen the existing SSE stream
 * instead of starting a new analysis from scratch.
 */
@Singleton
class ActiveLeroyTracker @Inject constructor() {

    data class ActiveLeroyInfo(
        val sessionId: Int,
        val leroyId: String? = null,
        val statusMessage: String = "Analyzing…",
        val needsInput: Boolean = false,
    )

    private val _info = MutableStateFlow<ActiveLeroyInfo?>(null)
    val info: StateFlow<ActiveLeroyInfo?> = _info.asStateFlow()

    fun start(sessionId: Int, message: String = "Starting analysis…") {
        // Preserve an existing leroyId if one is already tracked for this session
        // (e.g. the technician came back after a pause and the VM is re-init'ing).
        val existingId = _info.value?.takeIf { it.sessionId == sessionId }?.leroyId
        _info.value = ActiveLeroyInfo(
            sessionId = sessionId,
            leroyId = existingId,
            statusMessage = message,
        )
    }

    fun setLeroyId(leroyId: String) {
        val current = _info.value ?: return
        if (current.leroyId == leroyId) return
        _info.value = current.copy(leroyId = leroyId)
    }

    fun updateMessage(message: String) {
        val current = _info.value ?: return
        _info.value = current.copy(statusMessage = message, needsInput = false)
    }

    fun setNeedsInput() {
        val current = _info.value ?: return
        _info.value = current.copy(needsInput = true, statusMessage = "Leroy needs your input")
    }

    fun clearNeedsInput() {
        val current = _info.value ?: return
        _info.value = current.copy(needsInput = false)
    }

    fun finish() {
        _info.value = null
    }

    /** Snapshot for reconnect decisions made in the Leroy ViewModel init path. */
    fun infoFor(sessionId: Int): ActiveLeroyInfo? =
        _info.value?.takeIf { it.sessionId == sessionId }
}
