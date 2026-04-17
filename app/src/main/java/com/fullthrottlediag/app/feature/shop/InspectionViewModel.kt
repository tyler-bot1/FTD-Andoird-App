package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.*
import com.fullthrottlediag.app.core.repository.ShopRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface InspectionUiState {
    data object Loading : InspectionUiState
    data class Error(val message: String) : InspectionUiState
    data class Loaded(
        val detail: InspectionDetail,
        val isSending: Boolean = false,
    ) : InspectionUiState
}

@HiltViewModel
class InspectionViewModel @Inject constructor(
    private val shopRepository: ShopRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<InspectionUiState>(InspectionUiState.Loading)
    val uiState: StateFlow<InspectionUiState> = _uiState.asStateFlow()

    private var currentInspectionId: Int? = null

    fun startInspection(repairOrderId: Int, vehicleId: Int? = null, customerId: Int? = null) {
        _uiState.value = InspectionUiState.Loading
        viewModelScope.launch {
            shopRepository.createInspection(
                CreateInspectionRequest(
                    repairOrderId = repairOrderId,
                    vehicleId = vehicleId,
                    customerId = customerId,
                )
            ).onSuccess { inspection ->
                currentInspectionId = inspection.id
                loadInspection(inspection.id)
            }.onFailure { err ->
                _uiState.value = InspectionUiState.Error(err.message ?: "Failed to create inspection")
            }
        }
    }

    fun loadInspection(id: Int) {
        currentInspectionId = id
        _uiState.value = InspectionUiState.Loading
        viewModelScope.launch {
            shopRepository.getInspection(id)
                .onSuccess { detail ->
                    _uiState.value = InspectionUiState.Loaded(detail)
                }
                .onFailure { err ->
                    _uiState.value = InspectionUiState.Error(err.message ?: "Failed to load inspection")
                }
        }
    }

    fun addFinding(category: String, severity: String, title: String, description: String?) {
        val id = currentInspectionId ?: return
        viewModelScope.launch {
            shopRepository.addInspectionFinding(
                id,
                CreateInspectionFindingRequest(
                    category = category,
                    severity = severity,
                    title = title,
                    description = description,
                )
            ).onSuccess { refresh() }
                .onFailure { err ->
                    _uiState.value = InspectionUiState.Error(err.message ?: "Failed to add finding")
                }
        }
    }

    fun addMedia(findingId: Int?, mediaType: String, dataBase64: String? = null, filename: String? = null, caption: String?) {
        val id = currentInspectionId ?: return
        viewModelScope.launch {
            shopRepository.addInspectionMedia(
                id,
                CreateInspectionMediaRequest(
                    findingId = findingId,
                    mediaType = mediaType,
                    filename = filename,
                    caption = caption,
                    dataBase64 = dataBase64,
                )
            ).onSuccess { refresh() }
                .onFailure { err ->
                    _uiState.value = InspectionUiState.Error(err.message ?: "Failed to add media")
                }
        }
    }

    fun completeInspection() {
        val id = currentInspectionId ?: return
        viewModelScope.launch {
            shopRepository.updateInspection(id, UpdateInspectionRequest(status = "complete"))
                .onSuccess { refresh() }
                .onFailure { err ->
                    _uiState.value = InspectionUiState.Error(err.message ?: "Failed to complete inspection")
                }
        }
    }

    fun sendToCustomer(
        phone: String? = null,
        email: String? = null,
        customerName: String? = null,
        vehicleDescription: String? = null,
    ) {
        val id = currentInspectionId ?: return
        val current = _uiState.value
        if (current is InspectionUiState.Loaded) {
            _uiState.value = current.copy(isSending = true)
        }
        viewModelScope.launch {
            shopRepository.sendInspection(
                id,
                SendInspectionRequest(
                    phone = phone,
                    email = email,
                    customerName = customerName,
                    vehicleDescription = vehicleDescription,
                )
            ).onSuccess { refresh() }
                .onFailure { err ->
                    _uiState.value = InspectionUiState.Error(err.message ?: "Failed to send inspection")
                }
        }
    }

    fun refresh() {
        currentInspectionId?.let { loadInspection(it) }
    }
}
