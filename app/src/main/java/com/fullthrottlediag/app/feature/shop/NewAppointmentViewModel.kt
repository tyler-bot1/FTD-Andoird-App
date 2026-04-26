package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.Appointment
import com.fullthrottlediag.app.core.model.CreateAppointmentRequest
import com.fullthrottlediag.app.core.model.Customer
import com.fullthrottlediag.app.core.model.InlineCustomer
import com.fullthrottlediag.app.core.model.InlineVehicle
import com.fullthrottlediag.app.core.model.RepairOrderSummary
import com.fullthrottlediag.app.core.model.Vehicle
import com.fullthrottlediag.app.core.repository.NhtsaVinRepository
import com.fullthrottlediag.app.core.repository.ShopRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class NewAppointmentFormState(
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime = LocalTime.of(9, 0),
    val durationMinutes: Int = 60,
    val bayNumber: String = "",
    val serviceType: String = "",
    val notes: String = "",
    val isWaiter: Boolean = false,

    val selectedCustomer: Customer? = null,
    val selectedVehicle: Vehicle? = null,

    val inlineFirstName: String = "",
    val inlineLastName: String = "",
    val inlinePhone: String = "",
    val inlineEmail: String = "",
    val inlineVehicleVin: String = "",
    val inlineVehicleYear: String = "",
    val inlineVehicleMake: String = "",
    val inlineVehicleModel: String = "",

    val customerSearchQuery: String = "",
    val customerSearchResults: List<Customer> = emptyList(),
    val customerSearchLoading: Boolean = false,
    val vehiclesForCustomer: List<Vehicle> = emptyList(),

    // VIN decode
    val isVinDecoding: Boolean = false,

    // Linked repair order
    val linkedRepairOrderId: Int? = null,
    val linkedRepairOrderLabel: String? = null,
    val roSearchQuery: String = "",
    val roSearchResults: List<RepairOrderSummary> = emptyList(),
    val roSearchLoading: Boolean = false,

    val isSubmitting: Boolean = false,
    val error: String? = null,
    val createdAppointment: Appointment? = null,
)

@HiltViewModel
class NewAppointmentViewModel @Inject constructor(
    private val shopRepository: ShopRepository,
    private val nhtsaVinRepository: NhtsaVinRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(NewAppointmentFormState())
    val state: StateFlow<NewAppointmentFormState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var roSearchJob: Job? = null

    fun setInitialDate(isoDate: String?) {
        val date = isoDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
        _state.update { it.copy(date = date) }
    }

    fun setInitialTime(isoTime: String?) {
        if (isoTime.isNullOrBlank()) return
        val parsed = runCatching { LocalTime.parse(isoTime) }.getOrNull() ?: return
        _state.update { it.copy(time = parsed) }
    }

    fun setDate(date: LocalDate) = _state.update { it.copy(date = date) }
    fun setTime(time: LocalTime) = _state.update { it.copy(time = time) }
    fun setDuration(minutes: Int) = _state.update { it.copy(durationMinutes = minutes) }
    fun setBay(bay: String) = _state.update { it.copy(bayNumber = bay) }
    fun setServiceType(value: String) = _state.update { it.copy(serviceType = value) }
    fun setNotes(value: String) = _state.update { it.copy(notes = value) }
    fun setIsWaiter(value: Boolean) = _state.update { it.copy(isWaiter = value) }

    fun setInlineFirstName(v: String) = _state.update { it.copy(inlineFirstName = v) }
    fun setInlineLastName(v: String) = _state.update { it.copy(inlineLastName = v) }
    fun setInlinePhone(v: String) = _state.update { it.copy(inlinePhone = v) }
    fun setInlineEmail(v: String) = _state.update { it.copy(inlineEmail = v) }
    fun setInlineVin(v: String) = _state.update { it.copy(inlineVehicleVin = v) }
    fun setInlineYear(v: String) = _state.update { it.copy(inlineVehicleYear = v) }
    fun setInlineMake(v: String) = _state.update { it.copy(inlineVehicleMake = v) }
    fun setInlineModel(v: String) = _state.update { it.copy(inlineVehicleModel = v) }

    fun onCustomerQueryChanged(query: String) {
        _state.update { it.copy(customerSearchQuery = query) }
        if (query.isBlank()) {
            _state.update { it.copy(customerSearchResults = emptyList(), customerSearchLoading = false) }
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(250)
            _state.update { it.copy(customerSearchLoading = true) }
            shopRepository.getCustomers(query)
                .onSuccess { list ->
                    _state.update { it.copy(customerSearchResults = list, customerSearchLoading = false) }
                }
                .onFailure {
                    _state.update { it.copy(customerSearchLoading = false) }
                }
        }
    }

    fun selectCustomer(customer: Customer) {
        _state.update {
            it.copy(
                selectedCustomer = customer,
                selectedVehicle = null,
                customerSearchQuery = customer.displayName,
                customerSearchResults = emptyList(),
            )
        }
        loadVehiclesForCustomer(customer.id)
    }

    fun clearSelectedCustomer() {
        _state.update {
            it.copy(
                selectedCustomer = null,
                selectedVehicle = null,
                vehiclesForCustomer = emptyList(),
                customerSearchQuery = "",
            )
        }
    }

    fun selectVehicle(vehicle: Vehicle?) {
        _state.update { it.copy(selectedVehicle = vehicle) }
    }

    fun preselectCustomer(customerId: Int) {
        viewModelScope.launch {
            shopRepository.getCustomer(customerId).onSuccess { customer ->
                selectCustomer(customer)
            }
        }
    }

    /** Called when VinScanScreen returns a decoded VIN. Fills in VIN fields + triggers NHTSA decode for year/make/model. */
    fun applyScannedVin(vin: String, make: String?, model: String?, modelYear: String?) {
        _state.update {
            it.copy(
                inlineVehicleVin = vin,
                inlineVehicleMake = make ?: it.inlineVehicleMake,
                inlineVehicleModel = model ?: it.inlineVehicleModel,
                inlineVehicleYear = modelYear?.takeIf { y -> y.length == 4 && y.all { c -> c.isDigit() } }
                    ?: it.inlineVehicleYear,
            )
        }
        // If VinScanScreen already decoded the VIN we're done. If year/make are blank, decode now.
        val s = _state.value
        if ((s.inlineVehicleMake.isBlank() || s.inlineVehicleYear.isBlank()) && vin.length == 17) {
            decodeVinFromApi(vin)
        }
    }

    private fun decodeVinFromApi(vin: String) {
        _state.update { it.copy(isVinDecoding = true) }
        viewModelScope.launch {
            when (val r = nhtsaVinRepository.decodeVin(vin)) {
                is FtdResult.Success -> _state.update { s ->
                    s.copy(
                        isVinDecoding = false,
                        inlineVehicleMake = r.data.make?.takeIf { it.isNotBlank() } ?: s.inlineVehicleMake,
                        inlineVehicleModel = r.data.model?.takeIf { it.isNotBlank() } ?: s.inlineVehicleModel,
                        inlineVehicleYear = r.data.modelYear?.takeIf { it.length == 4 && it.all { c -> c.isDigit() } }
                            ?: s.inlineVehicleYear,
                    )
                }
                else -> _state.update { it.copy(isVinDecoding = false) }
            }
        }
    }

    // ── Link Repair Order ──────────────────────────────────────────────────

    fun onRoSearchQueryChanged(query: String) {
        _state.update { it.copy(roSearchQuery = query) }
        if (query.isBlank()) {
            _state.update { it.copy(roSearchResults = emptyList(), roSearchLoading = false) }
            return
        }
        roSearchJob?.cancel()
        roSearchJob = viewModelScope.launch {
            delay(300)
            _state.update { it.copy(roSearchLoading = true) }
            shopRepository.getRepairOrders()
                .onSuccess { list ->
                    val q = query.lowercase()
                    val filtered = list.filter { ro ->
                        ro.vehicleLabel.lowercase().contains(q) ||
                            ro.customerLabel.lowercase().contains(q) ||
                            ro.vehicleVin?.lowercase()?.contains(q) == true ||
                            ro.orderNumber.toString().contains(q) ||
                            ro.customerConcern?.lowercase()?.contains(q) == true
                    }
                    _state.update { it.copy(roSearchResults = filtered, roSearchLoading = false) }
                }
                .onFailure {
                    _state.update { it.copy(roSearchLoading = false) }
                }
        }
    }

    fun linkRepairOrder(ro: RepairOrderSummary) {
        _state.update { s ->
            s.copy(
                linkedRepairOrderId = ro.id,
                linkedRepairOrderLabel = "RO #${ro.orderNumber} · ${ro.vehicleLabel}",
                roSearchQuery = "",
                roSearchResults = emptyList(),
                serviceType = ro.customerConcern?.take(80) ?: s.serviceType,
                bayNumber = ro.bayNumber ?: s.bayNumber,
                isWaiter = ro.isWaiter,
                // Populate inline customer name if no customer selected yet
                inlineFirstName = if (s.selectedCustomer == null && s.inlineFirstName.isBlank())
                    ro.customerFirstName ?: s.inlineFirstName else s.inlineFirstName,
                inlineLastName = if (s.selectedCustomer == null && s.inlineLastName.isBlank())
                    ro.customerLastName ?: s.inlineLastName else s.inlineLastName,
                inlinePhone = if (s.selectedCustomer == null && s.inlinePhone.isBlank())
                    ro.customerPhone ?: s.inlinePhone else s.inlinePhone,
                // Populate inline vehicle if none selected
                inlineVehicleVin = if (s.selectedVehicle == null && s.inlineVehicleVin.isBlank())
                    ro.vehicleVin ?: s.inlineVehicleVin else s.inlineVehicleVin,
                inlineVehicleYear = if (s.selectedVehicle == null && s.inlineVehicleYear.isBlank())
                    ro.vehicleYear?.toString() ?: s.inlineVehicleYear else s.inlineVehicleYear,
                inlineVehicleMake = if (s.selectedVehicle == null && s.inlineVehicleMake.isBlank())
                    ro.vehicleMake ?: s.inlineVehicleMake else s.inlineVehicleMake,
                inlineVehicleModel = if (s.selectedVehicle == null && s.inlineVehicleModel.isBlank())
                    ro.vehicleModel ?: s.inlineVehicleModel else s.inlineVehicleModel,
            )
        }
        // If the RO has a customerId, pre-select that customer
        ro.customerId?.let { cId ->
            if (_state.value.selectedCustomer == null) {
                preselectCustomer(cId)
            }
        }
    }

    fun unlinkRepairOrder() {
        _state.update { it.copy(linkedRepairOrderId = null, linkedRepairOrderLabel = null) }
    }

    /** Pre-populate form from a repair order ID (navigated from RepairOrderDetail → Schedule). */
    fun preloadFromRepairOrder(roId: Int) {
        viewModelScope.launch {
            shopRepository.getRepairOrder(roId).onSuccess { detail ->
                val ro = detail.repairOrder
                val vehicle = detail.vehicle
                val customer = detail.customer
                _state.update { s ->
                    s.copy(
                        linkedRepairOrderId = ro.id,
                        linkedRepairOrderLabel = "RO #${ro.orderNumber}" +
                            (vehicle?.displayTitle?.let { " · $it" } ?: ""),
                        serviceType = ro.customerConcern?.take(80) ?: s.serviceType,
                        bayNumber = ro.bayNumber ?: s.bayNumber,
                        isWaiter = ro.isWaiter,
                        inlineVehicleVin = vehicle?.vin ?: s.inlineVehicleVin,
                        inlineVehicleYear = vehicle?.year?.toString() ?: s.inlineVehicleYear,
                        inlineVehicleMake = vehicle?.make ?: s.inlineVehicleMake,
                        inlineVehicleModel = vehicle?.model ?: s.inlineVehicleModel,
                    )
                }
                customer?.let { selectCustomer(it) }
                vehicle?.let { v ->
                    if (_state.value.selectedVehicle == null) {
                        _state.update { it.copy(selectedVehicle = v) }
                    }
                }
            }
        }
    }

    private fun loadVehiclesForCustomer(customerId: Int) {
        viewModelScope.launch {
            shopRepository.getVehicles(customerId = customerId).onSuccess { list ->
                _state.update { it.copy(vehiclesForCustomer = list) }
            }
        }
    }

    fun submit() {
        val s = _state.value
        if (s.selectedCustomer == null && s.inlineFirstName.isBlank()) {
            _state.update { it.copy(error = "Pick a customer or enter a first name") }
            return
        }
        _state.update { it.copy(isSubmitting = true, error = null) }

        val dateTime = LocalDateTime.of(s.date, s.time)
            .atZone(ZoneId.systemDefault())
        val iso = dateTime.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

        val request = CreateAppointmentRequest(
            customerId = s.selectedCustomer?.id,
            customer = if (s.selectedCustomer == null && s.inlineFirstName.isNotBlank()) {
                InlineCustomer(
                    firstName = s.inlineFirstName.trim(),
                    lastName = s.inlineLastName.trim().ifEmpty { null },
                    phone = s.inlinePhone.trim().ifEmpty { null },
                    email = s.inlineEmail.trim().ifEmpty { null },
                )
            } else null,
            vehicleId = s.selectedVehicle?.id,
            vehicle = if (s.selectedVehicle == null && (s.inlineVehicleMake.isNotBlank() || s.inlineVehicleVin.isNotBlank())) {
                InlineVehicle(
                    vin = s.inlineVehicleVin.trim().uppercase().ifEmpty { null },
                    year = s.inlineVehicleYear.trim().toIntOrNull(),
                    make = s.inlineVehicleMake.trim().ifEmpty { null },
                    model = s.inlineVehicleModel.trim().ifEmpty { null },
                )
            } else null,
            scheduledAt = iso,
            durationMinutes = s.durationMinutes,
            bayNumber = s.bayNumber.trim().ifEmpty { null },
            serviceType = s.serviceType.trim().ifEmpty { null },
            notes = s.notes.trim().ifEmpty { null },
            isWaiter = s.isWaiter,
        )

        viewModelScope.launch {
            shopRepository.createAppointment(request)
                .onSuccess { created ->
                    _state.update { it.copy(isSubmitting = false, createdAppointment = created) }
                }
                .onFailure { err ->
                    _state.update { it.copy(isSubmitting = false, error = err.message ?: "Create failed") }
                }
        }
    }
}
