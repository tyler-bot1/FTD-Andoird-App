package com.fullthrottlediag.app.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.User
import com.fullthrottlediag.app.core.repository.AuthRepository
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.util.FtdResult
import com.fullthrottlediag.app.core.util.isAuthError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

private const val STALE_SESSION_THRESHOLD_MS = 12 * 60 * 60 * 1000L // 12 hours

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val authRepo: AuthRepository,
    private val diagRepo: DiagnosticRepository,
) : ViewModel() {

    val currentUser: StateFlow<User?> = authRepo.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val sessions: StateFlow<List<DiagnosticSession>> = diagRepo.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            reconcileStaleActiveSessions()
            when (val r = diagRepo.syncSessions()) {
                is FtdResult.Error -> {
                    if (!r.isAuthError()) _syncError.value = r.message
                }
                else -> _syncError.value = null
            }
        }
    }

    private suspend fun reconcileStaleActiveSessions() {
        val now = System.currentTimeMillis()
        val activeSessions = diagRepo.observeSessionsSnapshot()
            .filter { it.status != "complete" }

        var completed = 0
        for (session in activeSessions) {
            val createdMs = session.createdAt?.let { parseIso8601ToMs(it) } ?: 0L
            if (createdMs > 0 && now - createdMs > STALE_SESSION_THRESHOLD_MS) {
                diagRepo.completeSession(session.id)
                completed++
            }
        }
        if (completed > 0) {
            Timber.tag("Dashboard").i("Reconciled $completed stale sessions as complete")
        }
    }

    private fun parseIso8601ToMs(iso: String): Long {
        return try {
            java.time.Instant.parse(iso).toEpochMilli()
        } catch (_: Exception) {
            try {
                java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli()
            } catch (_: Exception) { 0L }
        }
    }
}
