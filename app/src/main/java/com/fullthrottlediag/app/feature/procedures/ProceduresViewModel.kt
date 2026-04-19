package com.fullthrottlediag.app.feature.procedures

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.ProcedureSummary
import com.fullthrottlediag.app.core.repository.ProcedureRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * List screen view model. Loads the published Phase-1 procedure catalog,
 * filtered by VIN / system if those query args are present on the deep link.
 *
 * Selecting an entry navigates to [ProcedureDetailScreen] via the route the
 * Composable supplies — this ViewModel owns the data only, never navigation.
 */
@HiltViewModel
class ProceduresViewModel @Inject constructor(
    private val repo: ProcedureRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val vin: String? = savedState.get<String>("vin")
    private val system: String? = savedState.get<String>("system")

    sealed class State {
        data object Loading : State()
        data class Loaded(val items: List<ProcedureSummary>, val vin: String?, val system: String?) : State()
        data class Error(val message: String) : State()
    }

    private val _state = MutableStateFlow<State>(State.Loading)
    val state: StateFlow<State> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.value = State.Loading
            when (val result = repo.list(vin = vin, system = system)) {
                is FtdResult.Success -> _state.value = State.Loaded(
                    items = result.data.procedures,
                    vin = vin,
                    system = system,
                )
                is FtdResult.Error -> _state.value = State.Error(result.message)
                FtdResult.Loading -> Unit
            }
        }
    }
}
