package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.CreateRepairOrderMediaRequest
import com.fullthrottlediag.app.core.model.RepairOrderDetail
import com.fullthrottlediag.app.core.model.SendNotificationRequest
import com.fullthrottlediag.app.core.repository.ShopRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface RepairOrderDetailUiState {
    data object Idle : RepairOrderDetailUiState
    data object Loading : RepairOrderDetailUiState
    data class Error(val message: String) : RepairOrderDetailUiState
    data class Loaded(
        val detail: RepairOrderDetail,
        val isUploadingPhoto: Boolean = false,
        val photoError: String? = null,
    ) : RepairOrderDetailUiState
}

@HiltViewModel
class RepairOrderDetailViewModel @Inject constructor(
    private val shopRepository: ShopRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<RepairOrderDetailUiState>(RepairOrderDetailUiState.Idle)
    val uiState: StateFlow<RepairOrderDetailUiState> = _uiState.asStateFlow()

    private var currentId: Int? = null

    fun load(id: Int) {
        currentId = id
        _uiState.value = RepairOrderDetailUiState.Loading
        viewModelScope.launch {
            shopRepository.getRepairOrder(id)
                .onSuccess { detail ->
                    val roId = detail.repairOrder.id
                    val vehicleId = detail.repairOrder.vehicleId

                    val notifications = shopRepository.getNotificationHistory(roId).getOrDefault(emptyList())
                    val deferred = if (vehicleId != null) {
                        shopRepository.getVehicleDeferredWork(vehicleId).getOrDefault(emptyList())
                    } else emptyList()

                    _uiState.value = RepairOrderDetailUiState.Loaded(
                        detail = detail.copy(
                            notificationHistory = notifications,
                            deferredWork = deferred,
                        ),
                    )
                }
                .onFailure { err ->
                    _uiState.value = RepairOrderDetailUiState.Error(err.message ?: "Failed to load repair order")
                }
        }
    }

    fun refresh() {
        currentId?.let { load(it) }
    }

    fun changeStatus(newStatus: String) {
        val id = currentId ?: return
        viewModelScope.launch {
            shopRepository.changeStatus(id, newStatus).onSuccess { refresh() }
        }
    }

    fun notifyCustomer(template: String) {
        val id = currentId ?: return
        viewModelScope.launch {
            shopRepository.notifyCustomer(id, SendNotificationRequest(template = template))
                .onSuccess { refresh() }
        }
    }

    // ── Photos ──────────────────────────────────────────────────────────────

    fun addPhoto(dataBase64: String, caption: String?) {
        val id = currentId ?: return
        markUploading(true, clearError = true)
        viewModelScope.launch {
            shopRepository.addRepairOrderMedia(
                id,
                CreateRepairOrderMediaRequest(
                    mediaType = "photo",
                    caption = caption,
                    dataBase64 = dataBase64,
                ),
            ).onSuccess { newMedia ->
                _uiState.update { state ->
                    if (state is RepairOrderDetailUiState.Loaded) {
                        state.copy(
                            detail = state.detail.copy(media = listOf(newMedia) + state.detail.media),
                            isUploadingPhoto = false,
                            photoError = null,
                        )
                    } else state
                }
            }.onFailure { err ->
                setPhotoError(err.message ?: "Photo upload failed")
            }
        }
    }

    fun updatePhotoCaption(mediaId: Int, caption: String?) {
        val id = currentId ?: return
        viewModelScope.launch {
            shopRepository.updateRepairOrderMediaCaption(id, mediaId, caption)
                .onSuccess { updated ->
                    _uiState.update { state ->
                        if (state is RepairOrderDetailUiState.Loaded) {
                            state.copy(
                                detail = state.detail.copy(
                                    media = state.detail.media.map { if (it.id == mediaId) updated else it },
                                ),
                            )
                        } else state
                    }
                }
                .onFailure { err -> setPhotoError(err.message ?: "Caption update failed") }
        }
    }

    fun deletePhoto(mediaId: Int) {
        val id = currentId ?: return
        viewModelScope.launch {
            shopRepository.deleteRepairOrderMedia(id, mediaId)
                .onSuccess {
                    _uiState.update { state ->
                        if (state is RepairOrderDetailUiState.Loaded) {
                            state.copy(
                                detail = state.detail.copy(
                                    media = state.detail.media.filterNot { it.id == mediaId },
                                ),
                            )
                        } else state
                    }
                }
                .onFailure { err -> setPhotoError(err.message ?: "Delete failed") }
        }
    }

    fun dismissPhotoError() {
        _uiState.update { state ->
            if (state is RepairOrderDetailUiState.Loaded) state.copy(photoError = null) else state
        }
    }

    private fun markUploading(uploading: Boolean, clearError: Boolean = false) {
        _uiState.update { state ->
            if (state is RepairOrderDetailUiState.Loaded) {
                state.copy(
                    isUploadingPhoto = uploading,
                    photoError = if (clearError) null else state.photoError,
                )
            } else state
        }
    }

    private fun setPhotoError(message: String) {
        _uiState.update { state ->
            if (state is RepairOrderDetailUiState.Loaded) {
                state.copy(isUploadingPhoto = false, photoError = message)
            } else state
        }
    }
}
