package com.fullthrottlediag.app.feature.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.Appointment
import com.fullthrottlediag.app.core.model.AppointmentCalendarDay
import com.fullthrottlediag.app.core.model.AppointmentStatus
import com.fullthrottlediag.app.core.model.CreateAppointmentRequest
import com.fullthrottlediag.app.core.model.InlineCustomer
import com.fullthrottlediag.app.core.model.InlineVehicle
import com.fullthrottlediag.app.core.model.RepairOrder
import com.fullthrottlediag.app.core.model.UpdateAppointmentRequest
import com.fullthrottlediag.app.core.repository.ShopRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

enum class CalendarViewMode { DAY, WEEK, MONTH }

data class SuggestedSlot(
    val start: LocalDateTime,
    val durationMinutes: Int,
    val bayLabel: String,
    /** Human reason string, e.g. "Morning · Bay 1" */
    val reason: String,
) {
    val isoDate: String get() = start.toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
    val isoTime: String get() = start.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
}

data class CalendarState(
    val selectedDate: LocalDate = LocalDate.now(),
    val viewMode: CalendarViewMode = CalendarViewMode.DAY,
    val isLoading: Boolean = true,
    val error: String? = null,
    /** Populated when viewMode == DAY */
    val day: AppointmentCalendarDay? = null,
    /** Populated for WEEK/MONTH views (keyed by LocalDate.toString()) */
    val rangeAppointments: Map<String, List<Appointment>> = emptyMap(),
    val mutating: Boolean = false,
    val mutationError: String? = null,
    val convertedRepairOrder: RepairOrder? = null,
    val suggestions: List<SuggestedSlot> = emptyList(),
    val suggestionsLoading: Boolean = false,
    val suggestionDurationMinutes: Int = 60,
    val seeding: Boolean = false,
    val seedResultMessage: String? = null,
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

    fun setViewMode(mode: CalendarViewMode) {
        if (_state.value.viewMode == mode) return
        _state.update { it.copy(viewMode = mode) }
        load(_state.value.selectedDate)
    }

    fun load(date: LocalDate) {
        val mode = _state.value.viewMode
        _state.update { it.copy(selectedDate = date, isLoading = true, error = null) }
        when (mode) {
            CalendarViewMode.DAY -> loadDay(date)
            CalendarViewMode.WEEK -> loadRange(weekRange(date))
            CalendarViewMode.MONTH -> loadRange(monthRange(date))
        }
    }

    private fun loadDay(date: LocalDate) {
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

    private fun loadRange(range: Pair<LocalDate, LocalDate>) {
        viewModelScope.launch {
            val (from, to) = range
            val fromIso = from.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val toIso = to.format(DateTimeFormatter.ISO_LOCAL_DATE)
            shopRepository.getAppointments(from = fromIso, to = toIso)
                .onSuccess { list ->
                    val grouped = list.groupBy { localDateKey(it.scheduledAt) }
                    _state.update { it.copy(isLoading = false, rangeAppointments = grouped) }
                }
                .onFailure { err ->
                    _state.update { it.copy(isLoading = false, error = err.message ?: "Load failed") }
                }
        }
    }

    fun refresh() = load(_state.value.selectedDate)

    fun goToPrevDay() = load(_state.value.selectedDate.minusDays(1))
    fun goToNextDay() = load(_state.value.selectedDate.plusDays(1))
    fun goToPrevWeek() = load(_state.value.selectedDate.minusWeeks(1))
    fun goToNextWeek() = load(_state.value.selectedDate.plusWeeks(1))
    fun goToPrevMonth() = load(_state.value.selectedDate.minusMonths(1))
    fun goToNextMonth() = load(_state.value.selectedDate.plusMonths(1))
    fun goToPrev() = when (_state.value.viewMode) {
        CalendarViewMode.DAY -> goToPrevDay()
        CalendarViewMode.WEEK -> goToPrevWeek()
        CalendarViewMode.MONTH -> goToPrevMonth()
    }
    fun goToNext() = when (_state.value.viewMode) {
        CalendarViewMode.DAY -> goToNextDay()
        CalendarViewMode.WEEK -> goToNextWeek()
        CalendarViewMode.MONTH -> goToNextMonth()
    }
    fun goToToday() = load(LocalDate.now())
    fun selectDate(date: LocalDate) {
        if (_state.value.viewMode == CalendarViewMode.DAY) {
            load(date)
        } else {
            _state.update { it.copy(selectedDate = date, viewMode = CalendarViewMode.DAY) }
            loadDay(date)
        }
    }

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

    // ── Smart suggestions ──────────────────────────────────────────────────

    fun computeSuggestions(durationMinutes: Int) {
        _state.update {
            it.copy(
                suggestionsLoading = true,
                suggestions = emptyList(),
                suggestionDurationMinutes = durationMinutes,
            )
        }
        viewModelScope.launch {
            val today = LocalDate.now()
            val horizonDays = 14
            val from = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val to = today.plusDays(horizonDays.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)

            shopRepository.getAppointments(from = from, to = to)
                .onSuccess { list ->
                    val suggestions = findNextOpenSlots(
                        starting = today,
                        horizonDays = horizonDays,
                        durationMinutes = durationMinutes,
                        existing = list,
                    )
                    _state.update {
                        it.copy(
                            suggestions = suggestions,
                            suggestionsLoading = false,
                        )
                    }
                }
                .onFailure {
                    _state.update { it.copy(suggestionsLoading = false) }
                }
        }
    }

    fun clearSuggestions() {
        _state.update { it.copy(suggestions = emptyList(), suggestionsLoading = false) }
    }

    fun consumeSeedMessage() {
        _state.update { it.copy(seedResultMessage = null) }
    }

    // ── Demo seeder (debug builds) ─────────────────────────────────────────

    /**
     * Create [count] realistic-looking appointments spread across the next ~14 working days
     * (skip Sundays). Uses inline customer/vehicle so no pre-existing IDs are needed.
     */
    fun seedDemoAppointments(count: Int = 25) {
        if (_state.value.seeding) return
        _state.update { it.copy(seeding = true, seedResultMessage = null) }

        viewModelScope.launch {
            val zone = ZoneId.systemDefault()
            val startDay = LocalDate.now()
            val candidates = mutableListOf<LocalDateTime>()
            val startHours = listOf(8, 9, 10, 11, 13, 14, 15, 16, 17)
            var day = startDay
            val limit = startDay.plusDays(14)
            while (day <= limit) {
                if (day.dayOfWeek != DayOfWeek.SUNDAY) {
                    startHours.forEach { hour ->
                        candidates += LocalDateTime.of(day, LocalTime.of(hour, listOf(0, 15, 30, 45).random()))
                    }
                }
                day = day.plusDays(1)
            }
            candidates.shuffle()
            val picks = candidates.take(count)

            val firstNames = listOf(
                "James", "Maria", "David", "Sarah", "Miguel", "Linda", "Kenji", "Aisha",
                "Carlos", "Priya", "Jordan", "Emma", "Tyrone", "Nguyen", "Olivia", "Rafael",
                "Fatima", "Derek", "Zoe", "Marcus", "Hannah", "Tomas", "Leah", "Ahmed", "Grace",
            )
            val lastNames = listOf(
                "Rivera", "Patel", "Jackson", "Nguyen", "Smith", "Garcia", "Kim", "Johnson",
                "Lopez", "Brown", "Martinez", "Thompson", "Singh", "Davis", "Hernandez",
                "Wilson", "Taylor", "Anderson", "Lee", "Wright", "Reyes",
            )
            val vehicles = listOf(
                InlineVehicle(year = 2018, make = "Ford", model = "F-150"),
                InlineVehicle(year = 2020, make = "Chevrolet", model = "Silverado"),
                InlineVehicle(year = 2016, make = "Toyota", model = "Camry"),
                InlineVehicle(year = 2019, make = "Honda", model = "CR-V"),
                InlineVehicle(year = 2017, make = "Nissan", model = "Altima"),
                InlineVehicle(year = 2021, make = "Jeep", model = "Wrangler"),
                InlineVehicle(year = 2015, make = "Subaru", model = "Outback"),
                InlineVehicle(year = 2022, make = "Tesla", model = "Model 3"),
                InlineVehicle(year = 2014, make = "Dodge", model = "Ram 1500"),
                InlineVehicle(year = 2019, make = "Mazda", model = "CX-5"),
                InlineVehicle(year = 2016, make = "Hyundai", model = "Sonata"),
                InlineVehicle(year = 2020, make = "Kia", model = "Sorento"),
                InlineVehicle(year = 2013, make = "BMW", model = "3 Series"),
                InlineVehicle(year = 2018, make = "Volkswagen", model = "Jetta"),
                InlineVehicle(year = 2017, make = "GMC", model = "Sierra"),
            )
            val services = listOf(
                "Oil change" to 30,
                "Check engine light diagnosis" to 60,
                "Brake pad replacement" to 90,
                "Tire rotation and balance" to 45,
                "Transmission service" to 120,
                "Coolant flush" to 60,
                "Full 30k service" to 180,
                "AC recharge" to 45,
                "Battery replacement" to 30,
                "Wheel alignment" to 60,
                "Suspension inspection" to 60,
                "Starting issue diagnosis" to 90,
                "Timing belt replacement" to 240,
                "Spark plug replacement" to 60,
            )
            val bayOptions = listOf("Bay 1", "Bay 2", "Bay 3", null)
            val statuses = listOf(
                AppointmentStatus.SCHEDULED,
                AppointmentStatus.SCHEDULED,
                AppointmentStatus.CONFIRMED,
                AppointmentStatus.CONFIRMED,
                AppointmentStatus.ARRIVED,
            )

            var created = 0
            var failed = 0
            var lastError: String? = null

            for ((idx, slot) in picks.withIndex()) {
                val first = firstNames.random()
                val last = lastNames.random()
                val (service, defaultMins) = services.random()
                val duration = listOf(30, 45, 60, 90, 120, defaultMins).random()
                val vehicle = vehicles.random()
                val bay = bayOptions.random()
                val status = statuses.random()
                val phone = "(%03d) %03d-%04d".format((200..999).random(), (100..999).random(), (1000..9999).random())
                val isoStart = slot.atZone(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

                val request = CreateAppointmentRequest(
                    customer = InlineCustomer(
                        firstName = first,
                        lastName = last,
                        phone = phone,
                    ),
                    vehicle = vehicle,
                    scheduledAt = isoStart,
                    durationMinutes = duration,
                    bayNumber = bay,
                    serviceType = service,
                    notes = null,
                    isWaiter = (idx % 6 == 0),
                )
                val result = shopRepository.createAppointment(request)
                result.onSuccess { appt ->
                    created++
                    // Apply a non-scheduled status to a subset via PATCH so the board/calendar shows variety.
                    if (status != AppointmentStatus.SCHEDULED) {
                        shopRepository.updateAppointment(appt.id, UpdateAppointmentRequest(status = status))
                    }
                }.onFailure { err ->
                    failed++
                    lastError = err.message
                }
            }

            val summary = buildString {
                append("Seeded $created appt")
                if (created != 1) append("s")
                if (failed > 0) append(" · $failed failed")
                if (failed > 0 && lastError != null) append(" (${lastError!!.take(80)})")
            }
            _state.update { it.copy(seeding = false, seedResultMessage = summary) }
            refresh()
        }
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    fun appointmentsForTimeSlot(appointments: List<Appointment>): List<Appointment> = appointments

    fun appointmentsForDate(date: LocalDate): List<Appointment> {
        val key = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        return _state.value.rangeAppointments[key].orEmpty()
    }

    private fun weekRange(date: LocalDate): Pair<LocalDate, LocalDate> {
        val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        return start to start.plusDays(6)
    }

    private fun monthRange(date: LocalDate): Pair<LocalDate, LocalDate> {
        // 6-row calendar grid (42 days) anchored at the Sunday before the 1st.
        val first = date.withDayOfMonth(1)
        val start = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        return start to start.plusDays(41)
    }

    private fun localDateKey(iso: String): String = try {
        ZonedDateTime.parse(iso)
            .withZoneSameInstant(ZoneId.systemDefault())
            .toLocalDate()
            .format(DateTimeFormatter.ISO_LOCAL_DATE)
    } catch (e: Exception) {
        iso.substringBefore('T')
    }

    /**
     * Scan forward day-by-day and find up to 5 open slots that fit [durationMinutes].
     * Shop hours assumed 08:00 – 18:00, closed Sundays, 15-minute alignment.
     * Supports up to [bayCount] concurrent appointments per time slot.
     */
    private fun findNextOpenSlots(
        starting: LocalDate,
        horizonDays: Int,
        durationMinutes: Int,
        existing: List<Appointment>,
        bayCount: Int = 2,
    ): List<SuggestedSlot> {
        val openHour = 8
        val closeHour = 18
        val slotStep = 15
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now()

        // Group active (non-cancelled) appointments by local date
        val activeByDate: Map<LocalDate, List<Pair<LocalDateTime, LocalDateTime>>> = existing
            .asSequence()
            .filter { it.status != AppointmentStatus.CANCELLED && it.status != AppointmentStatus.NO_SHOW }
            .mapNotNull { appt ->
                runCatching {
                    val start = ZonedDateTime.parse(appt.scheduledAt).withZoneSameInstant(zone).toLocalDateTime()
                    val end = start.plusMinutes(appt.durationMinutes.toLong().coerceAtLeast(15L))
                    start.toLocalDate() to (start to end)
                }.getOrNull()
            }
            .groupBy({ it.first }, { it.second })

        val found = mutableListOf<SuggestedSlot>()
        var day = starting
        val end = starting.plusDays(horizonDays.toLong())
        while (day <= end && found.size < 5) {
            // Shop closed on Sunday
            if (day.dayOfWeek != DayOfWeek.SUNDAY) {
                val dayAppts = activeByDate[day].orEmpty()
                val dayStart = LocalDateTime.of(day, LocalTime.of(openHour, 0))
                val dayClose = LocalDateTime.of(day, LocalTime.of(closeHour, 0))
                var cursor = if (day == starting && now.isAfter(dayStart)) roundUp(now, slotStep) else dayStart
                while (cursor.plusMinutes(durationMinutes.toLong()) <= dayClose && found.size < 5) {
                    val slotEnd = cursor.plusMinutes(durationMinutes.toLong())
                    val overlapping = dayAppts.count { (s, e) -> s < slotEnd && e > cursor }
                    if (overlapping < bayCount) {
                        val bayLabel = "Bay ${overlapping + 1}"
                        found += SuggestedSlot(
                            start = cursor,
                            durationMinutes = durationMinutes,
                            bayLabel = bayLabel,
                            reason = "${dayPart(cursor.toLocalTime())} · $bayLabel",
                        )
                        // Skip ahead to avoid cluster of nearby suggestions on same day
                        cursor = cursor.plusMinutes(120L)
                    } else {
                        cursor = cursor.plusMinutes(slotStep.toLong())
                    }
                }
            }
            day = day.plusDays(1)
        }
        return found
    }

    private fun roundUp(time: LocalDateTime, stepMinutes: Int): LocalDateTime {
        val minute = time.minute
        val delta = (stepMinutes - (minute % stepMinutes)) % stepMinutes
        val rounded = time.plusMinutes(delta.toLong()).withSecond(0).withNano(0)
        return if (delta == 0) rounded else rounded
    }

    private fun dayPart(time: LocalTime): String = when {
        time.hour < 12 -> "Morning"
        time.hour < 17 -> "Afternoon"
        else -> "Evening"
    }
}
