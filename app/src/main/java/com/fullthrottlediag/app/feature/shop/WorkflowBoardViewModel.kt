package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.BoardSummary
import com.fullthrottlediag.app.core.model.CreateRepairOrderMediaRequest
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
    data class Loaded(
        val board: BoardSummary,
        val uploadingPhotoRoId: Int? = null,
        val photoMessage: String? = null,
    ) : WorkflowBoardUiState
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

    fun quickAddPhoto(repairOrderId: Int, dataBase64: String) {
        val current = _uiState.value
        if (current !is WorkflowBoardUiState.Loaded) return
        _uiState.value = current.copy(uploadingPhotoRoId = repairOrderId, photoMessage = null)
        viewModelScope.launch {
            val result = shopRepository.addRepairOrderMedia(
                repairOrderId,
                CreateRepairOrderMediaRequest(
                    mediaType = "photo",
                    filename = "ro_${repairOrderId}_${System.currentTimeMillis()}.jpg",
                    caption = null,
                    dataBase64 = dataBase64,
                ),
            )
            result
                .onSuccess {
                    shopRepository.getBoardSummary().onSuccess { board ->
                        _uiState.value = WorkflowBoardUiState.Loaded(
                            board = board,
                            uploadingPhotoRoId = null,
                            photoMessage = "Photo added",
                        )
                    }.onFailure {
                        val latest = _uiState.value
                        if (latest is WorkflowBoardUiState.Loaded) {
                            _uiState.value = latest.copy(uploadingPhotoRoId = null, photoMessage = "Photo added")
                        }
                    }
                }
                .onFailure { err ->
                    val latest = _uiState.value
                    if (latest is WorkflowBoardUiState.Loaded) {
                        _uiState.value = latest.copy(
                            uploadingPhotoRoId = null,
                            photoMessage = err.message ?: "Failed to add photo",
                        )
                    }
                }
        }
    }

    fun dismissPhotoMessage() {
        val current = _uiState.value
        if (current is WorkflowBoardUiState.Loaded && current.photoMessage != null) {
            _uiState.value = current.copy(photoMessage = null)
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
