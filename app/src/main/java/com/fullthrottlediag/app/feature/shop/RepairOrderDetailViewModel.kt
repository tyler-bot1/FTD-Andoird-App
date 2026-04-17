package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.RepairOrderDetail
import com.fullthrottlediag.app.core.model.SendNotificationRequest
import com.fullthrottlediag.app.core.repository.ShopRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface RepairOrderDetailUiState {
    data object Idle : RepairOrderDetailUiState
    data object Loading : RepairOrderDetailUiState
    data class Error(val message: String) : RepairOrderDetailUiState
    data class Loaded(val detail: RepairOrderDetail) : RepairOrderDetailUiState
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
                        detail.copy(
                            notificationHistory = notifications,
                            deferredWork = deferred,
                        )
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
}
