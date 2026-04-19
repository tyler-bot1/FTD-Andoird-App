package com.fullthrottlediag.app.feature.procedures

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.ProcedureDetail
import com.fullthrottlediag.app.core.repository.ProcedureRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Detail screen view model. Loads a single procedure plus its (optional)
 * SecurityAccess seed-key recipe so the prerequisite checklist and safety
 * sheet have everything they need before the run screen is opened.
 *
 * The route arg `idOrSlug` accepts either a numeric primary key or the
 * human-readable slug — the backend handles both.
 */
@HiltViewModel
class ProcedureDetailViewModel @Inject constructor(
    private val repo: ProcedureRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val idOrSlug: String =
        savedState.get<String>("idOrSlug") ?: error("ProcedureDetail requires idOrSlug")

    sealed class State {
        data object Loading : State()
        data class Loaded(
            val detail: ProcedureDetail,
            val checklist: List<PrereqItem>,
        ) : State()
        data class Error(val message: String) : State()
    }

    /**
     * UI-side mirror of a prerequisite. We start every checklist item
     * unchecked; the user has to physically acknowledge each before the
     * "Start procedure" button enables.
     */
    data class PrereqItem(val text: String, val checked: Boolean = false)

    private val _state = MutableStateFlow<State>(State.Loading)
    val state: StateFlow<State> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.value = State.Loading
            when (val r = repo.get(idOrSlug)) {
                is FtdResult.Success -> _state.value = State.Loaded(
                    detail = r.data,
                    checklist = r.data.procedure.prerequisites.map { PrereqItem(it) },
                )
                is FtdResult.Error -> _state.value = State.Error(r.message)
                FtdResult.Loading -> Unit
            }
        }
    }

    fun togglePrereq(index: Int) {
        val current = _state.value as? State.Loaded ?: return
        val updated = current.checklist.toMutableList().also {
            it[index] = it[index].copy(checked = !it[index].checked)
        }
        _state.value = current.copy(checklist = updated)
    }

    /** All prerequisites must be acknowledged before we let the tech run. */
    val allPrereqsChecked: Boolean
        get() = (_state.value as? State.Loaded)
            ?.checklist
            ?.all { it.checked }
            ?: false
}
