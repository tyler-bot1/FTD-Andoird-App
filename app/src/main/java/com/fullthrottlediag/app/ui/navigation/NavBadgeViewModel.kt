package com.fullthrottlediag.app.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Activity-scoped: observes session list for bottom-nav badge without tying to a nav back stack entry. */
@HiltViewModel
class NavBadgeViewModel @Inject constructor(
    diagRepo: DiagnosticRepository,
) : ViewModel() {
    val sessions: StateFlow<List<DiagnosticSession>> = diagRepo.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
