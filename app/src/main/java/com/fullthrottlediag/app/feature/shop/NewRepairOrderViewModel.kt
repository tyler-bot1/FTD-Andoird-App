package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.CreateRepairOrderRequest
import com.fullthrottlediag.app.core.model.DeferredWork
import com.fullthrottlediag.app.core.model.InlineCustomer
import com.fullthrottlediag.app.core.model.InlineVehicle
import com.fullthrottlediag.app.core.model.RepairOrder
import com.fullthrottlediag.app.core.repository.ShopRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NewRepairOrderFormState(
    val customerFirstName: String = "",
    val customerLastName: String = "",
    val customerPhone: String = "",
    val customerEmail: String = "",
    val vehicleYear: String = "",
    val vehicleMake: String = "",
    val vehicleModel: String = "",
    val vehicleVin: String = "",
    val vehiclePlate: String = "",
    val vehicleMileage: String = "",
    val customerConcern: String = "",
    val bayNumber: String = "",
    val isWaiter: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val createdId: Int? = null,
    val deferredWork: List<DeferredWork> = emptyList(),
    val deferredBannerDismissed: Boolean = false,
)

@HiltViewModel
class NewRepairOrderViewModel @Inject constructor(
    private val shopRepository: ShopRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(NewRepairOrderFormState())
    val state: StateFlow<NewRepairOrderFormState> = _state.asStateFlow()

    fun update(transform: (NewRepairOrderFormState) -> NewRepairOrderFormState) {
        _state.update(transform)
    }

    fun onVinChanged(vin: String) {
        _state.update { it.copy(vehicleVin = vin) }
        val trimmed = vin.trim().uppercase()
        if (trimmed.length == 17) {
            viewModelScope.launch { fetchDeferredWorkForVin(trimmed) }
        } else if (trimmed.length < 17) {
            _state.update { it.copy(deferredWork = emptyList(), deferredBannerDismissed = false) }
        }
    }

    fun dismissDeferredBanner() {
        _state.update { it.copy(deferredBannerDismissed = true) }
    }

    private suspend fun fetchDeferredWorkForVin(vin: String) {
        val vehicles = shopRepository.lookupVehicleByVin(vin).getOrNull() ?: return
        if (vehicles.isEmpty()) return
        val vehicleId = vehicles[0].id
        shopRepository.getVehicleDeferredWork(vehicleId).onSuccess { items ->
            if (items.isNotEmpty()) {
                _state.update { it.copy(deferredWork = items, deferredBannerDismissed = false) }
            }
        }
    }

    fun submit() {
        val s = _state.value
        if (s.customerFirstName.isBlank() && s.vehicleVin.isBlank() && s.vehicleMake.isBlank()) {
            _state.update { it.copy(error = "Customer name or vehicle info required") }
            return
        }
        _state.update { it.copy(isSubmitting = true, error = null) }
        val request = CreateRepairOrderRequest(
            customer = if (s.customerFirstName.isNotBlank()) {
                InlineCustomer(
                    firstName = s.customerFirstName.trim(),
                    lastName = s.customerLastName.trim().ifEmpty { null },
                    phone = s.customerPhone.trim().ifEmpty { null },
                    email = s.customerEmail.trim().ifEmpty { null },
                )
            } else null,
            vehicle = if (s.vehicleMake.isNotBlank() || s.vehicleVin.isNotBlank() || s.vehiclePlate.isNotBlank()) {
                InlineVehicle(
                    vin = s.vehicleVin.trim().uppercase().ifEmpty { null },
                    year = s.vehicleYear.trim().toIntOrNull(),
                    make = s.vehicleMake.trim().ifEmpty { null },
                    model = s.vehicleModel.trim().ifEmpty { null },
                    licensePlate = s.vehiclePlate.trim().uppercase().ifEmpty { null },
                )
            } else null,
            customerConcern = s.customerConcern.trim().ifEmpty { null },
            bayNumber = s.bayNumber.trim().ifEmpty { null },
            isWaiter = s.isWaiter,
        )
        viewModelScope.launch {
            shopRepository.createRepairOrder(request)
                .onSuccess { ro: RepairOrder ->
                    _state.update { it.copy(isSubmitting = false, createdId = ro.id) }
                }
                .onFailure { err ->
                    _state.update { it.copy(isSubmitting = false, error = err.message ?: "Create failed") }
                }
        }
    }
}
