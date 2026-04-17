package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.Appointment
import com.fullthrottlediag.app.core.model.AppointmentCalendarDay
import com.fullthrottlediag.app.core.model.RepairOrder
import com.fullthrottlediag.app.core.model.UpdateAppointmentRequest
import com.fullthrottlediag.app.core.repository.ShopRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class CalendarState(
    val selectedDate: LocalDate = LocalDate.now(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val day: AppointmentCalendarDay? = null,
    val mutating: Boolean = false,
    val mutationError: String? = null,
    val convertedRepairOrder: RepairOrder? = null,
)

@HiltViewModel
class AppointmentCalendarViewModel @Inject constructor(
    private val shopRepository: ShopRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(CalendarState())
    val state: StateFlow<CalendarState> = _state.asStateFlow()

    init {
        load(LocalDate.now())
    }

    fun load(date: LocalDate) {
        _state.update { it.copy(selectedDate = date, isLoading = true, error = null) }
        viewModelScope.launch {
            val iso = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
            shopRepository.getAppointmentCalendar(iso)
                .onSuccess { calendarDay ->
                    _state.update { it.copy(isLoading = false, day = calendarDay) }
                }
                .onFailure { err ->
                    _state.update { it.copy(isLoading = false, error = err.message ?: "Load failed") }
                }
        }
    }

    fun refresh() = load(_state.value.selectedDate)

    fun goToPrevDay() = load(_state.value.selectedDate.minusDays(1))
    fun goToNextDay() = load(_state.value.selectedDate.plusDays(1))
    fun goToToday() = load(LocalDate.now())

    fun changeStatus(appointmentId: Int, newStatus: String) {
        _state.update { it.copy(mutating = true, mutationError = null) }
        viewModelScope.launch {
            shopRepository.updateAppointment(appointmentId, UpdateAppointmentRequest(status = newStatus))
                .onSuccess {
                    _state.update { it.copy(mutating = false) }
                    refresh()
                }
                .onFailure { err ->
                    _state.update { it.copy(mutating = false, mutationError = err.message ?: "Update failed") }
                }
        }
    }

    fun deleteAppointment(appointmentId: Int) {
        _state.update { it.copy(mutating = true, mutationError = null) }
        viewModelScope.launch {
            shopRepository.deleteAppointment(appointmentId)
                .onSuccess {
                    _state.update { it.copy(mutating = false) }
                    refresh()
                }
                .onFailure { err ->
                    _state.update { it.copy(mutating = false, mutationError = err.message ?: "Delete failed") }
                }
        }
    }

    fun convertToRepairOrder(appointmentId: Int) {
        _state.update { it.copy(mutating = true, mutationError = null, convertedRepairOrder = null) }
        viewModelScope.launch {
            shopRepository.convertAppointmentToRepairOrder(appointmentId)
                .onSuccess { ro ->
                    _state.update { it.copy(mutating = false, convertedRepairOrder = ro) }
                    refresh()
                }
                .onFailure { err ->
                    _state.update { it.copy(mutating = false, mutationError = err.message ?: "Convert failed") }
                }
        }
    }

    fun consumeConverted() {
        _state.update { it.copy(convertedRepairOrder = null) }
    }

    fun consumeMutationError() {
        _state.update { it.copy(mutationError = null) }
    }

    fun appointmentsForTimeSlot(appointments: List<Appointment>): List<Appointment> = appointments
}
