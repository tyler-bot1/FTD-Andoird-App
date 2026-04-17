package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.BoardSummary
import com.fullthrottlediag.app.core.repository.ShopRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface WorkflowBoardUiState {
    data object Idle : WorkflowBoardUiState
    data object Loading : WorkflowBoardUiState
    data class Error(val message: String) : WorkflowBoardUiState
    data class Loaded(val board: BoardSummary) : WorkflowBoardUiState
}

@HiltViewModel
class WorkflowBoardViewModel @Inject constructor(
    private val shopRepository: ShopRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<WorkflowBoardUiState>(WorkflowBoardUiState.Idle)
    val uiState: StateFlow<WorkflowBoardUiState> = _uiState.asStateFlow()

    init { refresh() }

    fun refresh() {
        _uiState.value = WorkflowBoardUiState.Loading
        viewModelScope.launch {
            shopRepository.getBoardSummary()
                .onSuccess { board ->
                    _uiState.value = WorkflowBoardUiState.Loaded(board)
                }
                .onFailure { err ->
                    _uiState.value = WorkflowBoardUiState.Error(err.message ?: "Failed to load board")
                }
        }
    }

    fun moveToStatus(id: Int, status: String, reason: String? = null) {
        viewModelScope.launch {
            shopRepository.changeStatus(id, status, reason).onSuccess {
                refresh()
            }.onFailure { err ->
                val current = _uiState.value
                if (current is WorkflowBoardUiState.Loaded) {
                    _uiState.value = WorkflowBoardUiState.Error(err.message ?: "Move failed")
                }
            }
        }
    }
}
