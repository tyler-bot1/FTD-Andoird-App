package com.fullthrottlediag.app.feature.specialty

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.repository.ProcedureRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backing VM for [SpecialtyHubScreen]. Currently only exposes the master
 * Service-Procedures kill-switch — the rest of the hub is static. The flag
 * is fetched once on init; failures collapse silently to `enabled = false`
 * so the menu entry stays hidden if the backend is unreachable.
 */
@HiltViewModel
class SpecialtyHubViewModel @Inject constructor(
    private val procedures: ProcedureRepository,
) : ViewModel() {

    private val _proceduresEnabled = MutableStateFlow(false)
    val proceduresEnabled: StateFlow<Boolean> = _proceduresEnabled.asStateFlow()

    init {
        viewModelScope.launch {
            _proceduresEnabled.value = procedures.getFeatureFlag().enabled
        }
    }
}
