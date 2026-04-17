package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.Customer
import com.fullthrottlediag.app.core.model.CreateCustomerRequest
import com.fullthrottlediag.app.core.repository.ShopRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface CustomersUiState {
    data object Loading : CustomersUiState
    data class Loaded(val customers: List<Customer>) : CustomersUiState
    data class Error(val message: String) : CustomersUiState
}

data class CustomerCreateState(
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val createdCustomer: Customer? = null,
)

@HiltViewModel
class CustomersViewModel @Inject constructor(
    private val shopRepository: ShopRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<CustomersUiState>(CustomersUiState.Loading)
    val uiState: StateFlow<CustomersUiState> = _uiState.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _createState = MutableStateFlow(CustomerCreateState())
    val createState: StateFlow<CustomerCreateState> = _createState.asStateFlow()

    private var searchJob: Job? = null

    init {
        load()
    }

    fun onQueryChanged(newQuery: String) {
        _query.value = newQuery
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(250)
            load()
        }
    }

    fun load() {
        _uiState.value = CustomersUiState.Loading
        viewModelScope.launch {
            shopRepository.getCustomers(_query.value.trim().ifEmpty { null })
                .onSuccess { list -> _uiState.value = CustomersUiState.Loaded(list) }
                .onFailure { err ->
                    _uiState.value = CustomersUiState.Error(err.message ?: "Failed to load customers")
                }
        }
    }

    fun refresh() = load()

    fun createCustomer(
        firstName: String,
        lastName: String?,
        phone: String?,
        email: String?,
    ) {
        if (firstName.isBlank()) {
            _createState.update { it.copy(error = "First name required") }
            return
        }
        _createState.update { CustomerCreateState(isSubmitting = true) }
        viewModelScope.launch {
            shopRepository.createCustomer(
                CreateCustomerRequest(
                    firstName = firstName.trim(),
                    lastName = lastName?.trim()?.ifEmpty { null },
                    phone = phone?.trim()?.ifEmpty { null },
                    email = email?.trim()?.ifEmpty { null },
                ),
            ).onSuccess { created ->
                _createState.update { CustomerCreateState(createdCustomer = created) }
                load()
            }.onFailure { err ->
                _createState.update { CustomerCreateState(error = err.message ?: "Create failed") }
            }
        }
    }

    fun consumeCreated() {
        _createState.update { CustomerCreateState() }
    }
}
