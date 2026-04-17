package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.Customer
import com.fullthrottlediag.app.core.model.DeferredWork
import com.fullthrottlediag.app.core.model.RepairOrderSummary
import com.fullthrottlediag.app.core.model.UpdateCustomerRequest
import com.fullthrottlediag.app.core.model.Vehicle
import com.fullthrottlediag.app.core.repository.ShopRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CustomerDetailState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val customer: Customer? = null,
    val vehicles: List<Vehicle> = emptyList(),
    val orders: List<RepairOrderSummary> = emptyList(),
    val deferredWork: List<DeferredWork> = emptyList(),
    val totalVisits: Int = 0,
    val saving: Boolean = false,
    val saveError: String? = null,
    val saveSuccess: Boolean = false,
)

@HiltViewModel
class CustomerDetailViewModel @Inject constructor(
    private val shopRepository: ShopRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(CustomerDetailState())
    val state: StateFlow<CustomerDetailState> = _state.asStateFlow()

    private var customerId: Int = -1

    fun load(id: Int) {
        customerId = id
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val customerDeferred = async { shopRepository.getCustomer(id) }
            val historyDeferred = async { shopRepository.getCustomerHistory(id) }
            val vehiclesDeferred = async { shopRepository.getVehicles(customerId = id) }
            val deferredWorkDeferred = async { shopRepository.getCustomerDeferredWork(id) }

            val customerResult = customerDeferred.await()
            val historyResult = historyDeferred.await()
            val vehiclesResult = vehiclesDeferred.await()
            val deferredWorkResult = deferredWorkDeferred.await()

            val customer = customerResult.getOrNull()
            if (customer == null) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = customerResult.exceptionOrNull()?.message ?: "Customer not found",
                    )
                }
                return@launch
            }

            val history = historyResult.getOrNull()
            val orders = history?.orders.orEmpty()
            val totalVisits = history?.totalVisits ?: orders.size
            val vehicles = vehiclesResult.getOrNull().orEmpty()
            val deferred = deferredWorkResult.getOrNull().orEmpty()

            _state.update {
                it.copy(
                    isLoading = false,
                    error = null,
                    customer = customer,
                    vehicles = vehicles,
                    orders = orders,
                    deferredWork = deferred,
                    totalVisits = totalVisits,
                )
            }
        }
    }

    fun refresh() {
        if (customerId > 0) load(customerId)
    }

    fun save(
        firstName: String,
        lastName: String?,
        phone: String?,
        email: String?,
        address: String?,
        city: String?,
        stateAbbrev: String?,
        zip: String?,
        notes: String?,
    ) {
        if (firstName.isBlank()) {
            _state.update { it.copy(saveError = "First name required") }
            return
        }
        _state.update { it.copy(saving = true, saveError = null, saveSuccess = false) }
        viewModelScope.launch {
            shopRepository.updateCustomer(
                customerId,
                UpdateCustomerRequest(
                    firstName = firstName.trim(),
                    lastName = lastName?.trim()?.ifEmpty { null },
                    phone = phone?.trim()?.ifEmpty { null },
                    email = email?.trim()?.ifEmpty { null },
                    address = address?.trim()?.ifEmpty { null },
                    city = city?.trim()?.ifEmpty { null },
                    state = stateAbbrev?.trim()?.ifEmpty { null },
                    zip = zip?.trim()?.ifEmpty { null },
                    notes = notes?.trim()?.ifEmpty { null },
                ),
            ).onSuccess { updated ->
                _state.update {
                    it.copy(
                        saving = false,
                        saveSuccess = true,
                        customer = updated,
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(saving = false, saveError = err.message ?: "Save failed") }
            }
        }
    }

    fun consumeSaveSuccess() {
        _state.update { it.copy(saveSuccess = false) }
    }
}
