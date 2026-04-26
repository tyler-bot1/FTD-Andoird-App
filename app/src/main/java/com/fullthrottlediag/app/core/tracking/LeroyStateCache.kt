package com.fullthrottlediag.app.core.tracking

import com.fullthrottlediag.app.core.model.LeroyAnalysisState
import com.fullthrottlediag.app.core.model.LeroyEvent
import com.fullthrottlediag.app.core.model.LeroySessionSummary
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Application-scoped cache for in-progress Leroy analysis state.
 *
 * When the technician navigates away from the Leroy screen (e.g. checks
 * another screen, responds to a customer) the NavBackStackEntry is popped
 * and the LeroyViewModel is destroyed. Without this cache, returning via
 * the persistent banner would show "Connecting to Leroy" and lose the
 * entire analysis, thinking trace, conversation history, and progress.
 *
 * The ViewModel writes here on every meaningful state change and reads on
 * init when reconnecting to an active run. The cache is keyed by sessionId
 * so concurrent analyses on different sessions won't collide.
 */
@Singleton
class LeroyStateCache @Inject constructor() {

    data class CachedLeroyState(
        val sessionId: Int,
        val leroyId: String,
        val analysis: LeroyAnalysisState,
        val conversationLog: List<ConversationSnapshot>,
        val progressMessages: List<String>,
        val thinkingStream: String,
        val rawThinkingBuffer: String,
        val pendingQuestion: LeroyEvent.Question?,
        val isStreaming: Boolean,
        val hasReceivedTerminal: Boolean,
        val skipAllQuestions: Boolean,
        val priorSessions: List<LeroySessionSummary>,
    )

    data class ConversationSnapshot(
        val iconName: String,
        val text: String,
        val isError: Boolean,
        val isInternal: Boolean,
    )

    private var _cached: CachedLeroyState? = null

    fun save(state: CachedLeroyState) {
        _cached = state
    }

    fun restore(sessionId: Int): CachedLeroyState? =
        _cached?.takeIf { it.sessionId == sessionId }

    fun clear(sessionId: Int) {
        if (_cached?.sessionId == sessionId) _cached = null
    }

    fun clearAll() {
        _cached = null
    }
}
