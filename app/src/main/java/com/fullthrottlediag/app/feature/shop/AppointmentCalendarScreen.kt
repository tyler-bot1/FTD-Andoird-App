package com.fullthrottlediag.app.feature.shop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CalendarViewDay
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Garage
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.model.Appointment
import com.fullthrottlediag.app.core.model.AppointmentStatus
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.ui.components.LeroyIcon
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray700
import com.fullthrottlediag.app.ui.theme.FtdGray800
import com.fullthrottlediag.app.ui.theme.FtdGray900
import com.fullthrottlediag.app.ui.theme.FtdGray950
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppointmentCalendarScreen(
    onBack: () -> Unit,
    onNewAppointment: (isoDate: String?, isoTime: String?) -> Unit,
    onOpenRepairOrder: (Int) -> Unit,
    viewModel: AppointmentCalendarViewModel = hiltViewModel(),
) {
    TrackScreen("appointment_calendar")
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSuggestSheet by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }

    LaunchedEffect(state.convertedRepairOrder) {
        val ro = state.convertedRepairOrder
        if (ro != null) {
            viewModel.consumeConverted()
            onOpenRepairOrder(ro.id)
        }
    }
    LaunchedEffect(state.mutationError) {
        val err = state.mutationError
        if (err != null) {
            snackbarHostState.showSnackbar(err)
            viewModel.consumeMutationError()
        }
    }
    LaunchedEffect(state.seedResultMessage) {
        val msg = state.seedResultMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSeedMessage()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Schedule", color = FtdGray100, fontWeight = FontWeight.Bold)
                        Text(
                            periodSubtitle(state.selectedDate, state.viewMode),
                            color = FtdGray400,
                            fontSize = 12.sp,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = FtdGray100)
                    }
                },
                actions = {
                    TextButton(onClick = viewModel::goToToday) {
                        Text("Today", color = FtdCyan, fontWeight = FontWeight.SemiBold)
                    }
                    if (BuildConfig.DEBUG) {
                        Box {
                            IconButton(onClick = { overflowOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More", tint = FtdGray100)
                            }
                            DropdownMenu(
                                expanded = overflowOpen,
                                onDismissRequest = { overflowOpen = false },
                            ) {
                                DropdownMenuItem(
                                    enabled = !state.seeding,
                                    leadingIcon = {
                                        Icon(Icons.Default.Science, null, tint = FtdCyan)
                                    },
                                    text = {
                                        Text(if (state.seeding) "Seeding…" else "Seed 25 demo appts")
                                    },
                                    onClick = {
                                        overflowOpen = false
                                        viewModel.seedDemoAppointments(25)
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
            ) {
                ViewModeToggle(
                    mode = state.viewMode,
                    onSelect = viewModel::setViewMode,
                )
                Spacer(Modifier.height(8.dp))
                PeriodNavigator(
                    state = state,
                    onPrev = viewModel::goToPrev,
                    onNext = viewModel::goToNext,
                )
                Spacer(Modifier.height(10.dp))

                when {
                    state.isLoading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator(color = FtdCyan) }
                    state.error != null -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(state.error ?: "", color = FtdError) }
                    else -> when (state.viewMode) {
                        CalendarViewMode.DAY -> DayView(
                            day = state.day,
                            onChangeStatus = viewModel::changeStatus,
                            onDelete = viewModel::deleteAppointment,
                            onConvertToRo = viewModel::convertToRepairOrder,
                        )
                        CalendarViewMode.WEEK -> WeekView(
                            anchor = state.selectedDate,
                            appointmentsByDate = state.rangeAppointments,
                            onPickDate = viewModel::selectDate,
                        )
                        CalendarViewMode.MONTH -> MonthView(
                            anchor = state.selectedDate,
                            appointmentsByDate = state.rangeAppointments,
                            onPickDate = viewModel::selectDate,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExtendedFloatingActionButton(
                    onClick = {
                        viewModel.computeSuggestions(durationMinutes = state.suggestionDurationMinutes)
                        showSuggestSheet = true
                    },
                    containerColor = FtdGray700,
                    contentColor = FtdCyan,
                ) {
                    LeroyIcon(size = 20.dp, tint = FtdCyan)
                    Spacer(Modifier.width(6.dp))
                    Text("Suggest a time", fontWeight = FontWeight.SemiBold)
                }
                FloatingActionButton(
                    onClick = {
                        val iso = state.selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                        onNewAppointment(iso, null)
                    },
                    containerColor = FtdCyan,
                    contentColor = FtdGray950,
                ) { Icon(Icons.Default.Add, contentDescription = "New appointment") }
            }
        }
    }

    if (showSuggestSheet) {
        SuggestTimeSheet(
            state = state,
            onDismiss = {
                showSuggestSheet = false
                viewModel.clearSuggestions()
            },
            onDurationChange = viewModel::computeSuggestions,
            onPick = { slot ->
                showSuggestSheet = false
                viewModel.clearSuggestions()
                onNewAppointment(slot.isoDate, slot.isoTime)
            },
        )
    }
}

// ── View-mode toggle ───────────────────────────────────────────────────────

@Composable
private fun ViewModeToggle(
    mode: CalendarViewMode,
    onSelect: (CalendarViewMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(FtdGray800, RoundedCornerShape(10.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        ToggleChip(
            selected = mode == CalendarViewMode.DAY,
            label = "Day",
            onClick = { onSelect(CalendarViewMode.DAY) },
            modifier = Modifier.weight(1f),
        )
        ToggleChip(
            selected = mode == CalendarViewMode.WEEK,
            label = "Week",
            onClick = { onSelect(CalendarViewMode.WEEK) },
            modifier = Modifier.weight(1f),
        )
        ToggleChip(
            selected = mode == CalendarViewMode.MONTH,
            label = "Month",
            onClick = { onSelect(CalendarViewMode.MONTH) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ToggleChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) FtdCyan else Color.Transparent
    val fg = if (selected) FtdGray950 else FtdGray100
    Box(
        modifier = modifier
            .background(bg, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

// ── Period navigator ───────────────────────────────────────────────────────

@Composable
private fun PeriodNavigator(
    state: CalendarState,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
        ) {
            IconButton(onClick = onPrev) {
                Icon(Icons.Default.ChevronLeft, "Previous", tint = FtdCyan)
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        when (state.viewMode) {
                            CalendarViewMode.DAY -> Icons.Default.CalendarViewDay
                            CalendarViewMode.WEEK -> Icons.Default.CalendarViewWeek
                            CalendarViewMode.MONTH -> Icons.Default.CalendarMonth
                        },
                        null,
                        tint = FtdCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        periodTitle(state.selectedDate, state.viewMode),
                        color = FtdGray100,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Default.ChevronRight, "Next", tint = FtdCyan)
            }
        }
    }
}

// ── Day view (unchanged behaviour) ─────────────────────────────────────────

@Composable
private fun DayView(
    day: com.fullthrottlediag.app.core.model.AppointmentCalendarDay?,
    onChangeStatus: (Int, String) -> Unit,
    onDelete: (Int) -> Unit,
    onConvertToRo: (Int) -> Unit,
) {
    val totalCount = (day?.byBay?.values?.sumOf { it.size } ?: 0) + (day?.unassigned?.size ?: 0)

    LazyColumn(
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (day == null || totalCount == 0) {
            item {
                EmptyState("No appointments", "Tap + to book one")
            }
            return@LazyColumn
        }

        day.bays.forEach { bay ->
            val list = day.byBay[bay].orEmpty()
            if (list.isNotEmpty()) {
                item { BayHeader(name = bay, count = list.size) }
                items(list, key = { "bay-${bay}-${it.id}" }) { appt ->
                    AppointmentCard(appt, onChangeStatus, onDelete, onConvertToRo)
                }
            }
        }

        if (day.unassigned.isNotEmpty()) {
            item { BayHeader(name = "Unassigned", count = day.unassigned.size) }
            items(day.unassigned, key = { "unassigned-${it.id}" }) { appt ->
                AppointmentCard(appt, onChangeStatus, onDelete, onConvertToRo)
            }
        }

        item { Spacer(Modifier.height(32.dp)) }
    }
}

// ── Month view ─────────────────────────────────────────────────────────────

@Composable
private fun MonthView(
    anchor: LocalDate,
    appointmentsByDate: Map<String, List<Appointment>>,
    onPickDate: (LocalDate) -> Unit,
) {
    val firstOfMonth = anchor.withDayOfMonth(1)
    val gridStart = firstOfMonth.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    val today = LocalDate.now()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        // Day-of-week header
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { letter ->
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        letter,
                        color = FtdGray400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            }
        }

        // 6 rows × 7 cells
        for (row in 0 until 6) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val date = gridStart.plusDays((row * 7 + col).toLong())
                    val inMonth = date.month == anchor.month
                    val key = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
                    val appts = appointmentsByDate[key].orEmpty()
                    MonthCell(
                        date = date,
                        inMonth = inMonth,
                        isToday = date == today,
                        isSelected = date == anchor,
                        appointmentCount = appts.size,
                        modifier = Modifier.weight(1f),
                        onClick = { onPickDate(date) },
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Mini agenda for selected date
        val key = anchor.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val appts = appointmentsByDate[key].orEmpty().sortedBy { it.scheduledAt }
        MiniAgenda(
            date = anchor,
            appts = appts,
            onOpenDay = { onPickDate(anchor) },
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun MonthCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    appointmentCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val textColor = when {
        !inMonth -> FtdGray400.copy(alpha = 0.4f)
        isSelected -> FtdGray950
        else -> FtdGray100
    }
    val bg = when {
        isSelected -> FtdCyan
        isToday -> FtdGray700
        else -> Color.Transparent
    }
    val border = if (isToday && !isSelected) FtdCyan else Color.Transparent

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .background(bg, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        Text(
            date.dayOfMonth.toString(),
            color = textColor,
            fontSize = 13.sp,
            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        if (appointmentCount > 0 && inMonth) {
            Row(
                modifier = Modifier.align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val dots = minOf(appointmentCount, 3)
                val dotColor = if (isSelected) FtdGray950 else FtdCyan
                repeat(dots) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .background(dotColor, CircleShape),
                    )
                }
                if (appointmentCount > 3) {
                    Text("+", color = dotColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (border != Color.Transparent) {
            // Draw simple border via Box overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Transparent, RoundedCornerShape(8.dp)),
            )
        }
    }
}

@Composable
private fun MiniAgenda(
    date: LocalDate,
    appts: List<Appointment>,
    onOpenDay: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenDay),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CalendarToday, null, tint = FtdCyan, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    date.format(DateTimeFormatter.ofPattern("EEEE, MMM d")),
                    color = FtdGray100,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Text("${appts.size} appt${if (appts.size == 1) "" else "s"}", color = FtdGray400, fontSize = 12.sp)
            }
            if (appts.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("No appointments — tap to add one", color = FtdGray400, fontSize = 12.sp)
            } else {
                Spacer(Modifier.height(8.dp))
                appts.take(5).forEach { a ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        Text(
                            formatShortTime(a.scheduledAt),
                            color = FtdCyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.width(64.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                a.customerLabel,
                                color = FtdGray100,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = listOfNotNull(
                                a.vehicleLabel.takeIf { it != "No vehicle" },
                                a.serviceType?.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(sub, color = FtdGray400, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                if (appts.size > 5) {
                    Text("+ ${appts.size - 5} more", color = FtdGray400, fontSize = 11.sp)
                }
            }
        }
    }
}

// ── Week view ──────────────────────────────────────────────────────────────

@Composable
private fun WeekView(
    anchor: LocalDate,
    appointmentsByDate: Map<String, List<Appointment>>,
    onPickDate: (LocalDate) -> Unit,
) {
    val start = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    val days = (0..6).map { start.plusDays(it.toLong()) }
    val today = LocalDate.now()

    Column(modifier = Modifier.fillMaxSize()) {
        // Day headers
        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(44.dp))
            days.forEach { date ->
                val selected = date == anchor
                val isToday = date == today
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onPickDate(date) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        color = if (selected) FtdCyan else FtdGray400,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(
                                if (selected) FtdCyan else Color.Transparent,
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            date.dayOfMonth.toString(),
                            color = when {
                                selected -> FtdGray950
                                isToday -> FtdCyan
                                else -> FtdGray100
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }

        // Time-grid
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            val startHour = 7
            val endHour = 19
            (startHour until endHour).forEach { hour ->
                Row(modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Box(
                        modifier = Modifier.width(44.dp).fillMaxHeight(),
                        contentAlignment = Alignment.TopEnd,
                    ) {
                        Text(
                            formatHour(hour),
                            color = FtdGray400,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(end = 6.dp, top = 2.dp),
                        )
                    }
                    days.forEach { date ->
                        val key = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
                        val appts = appointmentsByDate[key].orEmpty().filter {
                            val lt = parseLocalTime(it.scheduledAt)
                            lt != null && lt.hour == hour
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(1.dp)
                                .background(FtdGray900.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                .clickable { onPickDate(date) },
                        ) {
                            Column(modifier = Modifier.padding(2.dp)) {
                                appts.take(2).forEach { appt ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 1.dp)
                                            .background(FtdCyan.copy(alpha = 0.3f), RoundedCornerShape(3.dp))
                                            .padding(horizontal = 3.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            appt.customerLabel,
                                            color = FtdGray100,
                                            fontSize = 9.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                                if (appts.size > 2) {
                                    Text(
                                        "+${appts.size - 2}",
                                        color = FtdCyan,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

// ── Smart-suggestion bottom sheet ──────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuggestTimeSheet(
    state: CalendarState,
    onDismiss: () -> Unit,
    onDurationChange: (Int) -> Unit,
    onPick: (SuggestedSlot) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FtdGray900,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LeroyIcon(size = 20.dp, tint = FtdCyan)
                Spacer(Modifier.width(8.dp))
                Text("Suggested times", color = FtdGray100, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Next available openings based on shop hours and current bookings.",
                color = FtdGray400,
                fontSize = 12.sp,
            )

            Spacer(Modifier.height(14.dp))
            Text("Duration", color = FtdGray400, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(30, 60, 90, 120, 180, 240).forEach { minutes ->
                    val selected = minutes == state.suggestionDurationMinutes
                    Box(
                        modifier = Modifier
                            .background(
                                if (selected) FtdCyan else FtdGray800,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { onDurationChange(minutes) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            formatDuration(minutes),
                            color = if (selected) FtdGray950 else FtdGray100,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            when {
                state.suggestionsLoading -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(color = FtdCyan) }
                state.suggestions.isEmpty() -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "No open slots in the next 2 weeks. Try a shorter duration.",
                        color = FtdGray400,
                        fontSize = 13.sp,
                    )
                }
                else -> state.suggestions.forEach { slot ->
                    SuggestedSlotRow(slot = slot, onPick = { onPick(slot) })
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun SuggestedSlotRow(slot: SuggestedSlot, onPick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onPick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    slot.start.format(DateTimeFormatter.ofPattern("EEE, MMM d")),
                    color = FtdGray100,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                Text(
                    "${slot.start.format(DateTimeFormatter.ofPattern("h:mm a"))} · ${slot.reason}",
                    color = FtdGray400,
                    fontSize = 12.sp,
                )
            }
            Button(
                onClick = onPick,
                colors = ButtonDefaults.buttonColors(containerColor = FtdCyan, contentColor = FtdGray950),
            ) { Text("Book", fontWeight = FontWeight.SemiBold) }
        }
    }
}

// ── Shared pieces (day card, empty state, helpers) ─────────────────────────

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Default.CalendarToday,
                null,
                tint = FtdGray400,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(title, color = FtdGray400)
            Text(subtitle, color = FtdGray400, fontSize = 12.sp)
        }
    }
}

@Composable
private fun BayHeader(name: String, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
    ) {
        Icon(Icons.Default.Garage, null, tint = FtdCyan, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(name, color = FtdGray100, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(6.dp))
        Text("($count)", color = FtdGray400, fontSize = 12.sp)
    }
}

@Composable
private fun AppointmentCard(
    appointment: Appointment,
    onChangeStatus: (Int, String) -> Unit,
    onDelete: (Int) -> Unit,
    onConvertToRo: (Int) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().clickable { menuOpen = true },
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Column(
                modifier = Modifier.width(70.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    formatShortTime(appointment.scheduledAt),
                    color = FtdCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                Text(
                    "${appointment.durationMinutes} min",
                    color = FtdGray400,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, null, tint = FtdGray400, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        appointment.customerLabel,
                        color = FtdGray100,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (appointment.isWaiter) {
                        Spacer(Modifier.width(6.dp))
                        Badge("WAITER", FtdCyan)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Icon(Icons.Default.DirectionsCar, null, tint = FtdGray400, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        appointment.vehicleLabel,
                        color = FtdGray400,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                appointment.serviceType?.takeIf { it.isNotBlank() }?.let { service ->
                    Text(
                        service,
                        color = FtdGray100,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                appointment.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                    Text(
                        notes,
                        color = FtdGray400,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 2.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                StatusPill(appointment.status)
                Spacer(Modifier.height(6.dp))
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Actions", tint = FtdCyan, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        val next = nextStatusFor(appointment.status)
                        if (next != null) {
                            DropdownMenuItem(
                                text = { Text("Mark ${AppointmentStatus.displayName(next)}") },
                                onClick = {
                                    menuOpen = false
                                    onChangeStatus(appointment.id, next)
                                },
                            )
                        }
                        if (appointment.repairOrderId == null && appointment.status != AppointmentStatus.CANCELLED) {
                            DropdownMenuItem(
                                text = { Text("Start Repair Order") },
                                onClick = {
                                    menuOpen = false
                                    onConvertToRo(appointment.id)
                                },
                            )
                        }
                        if (appointment.status != AppointmentStatus.CANCELLED) {
                            DropdownMenuItem(
                                text = { Text("Cancel appointment") },
                                onClick = {
                                    menuOpen = false
                                    onChangeStatus(appointment.id, AppointmentStatus.CANCELLED)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete", color = FtdError) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = FtdError) },
                            onClick = {
                                menuOpen = false
                                confirmDelete = true
                            },
                        )
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete appointment?", color = FtdGray100) },
            text = { Text("This will remove the appointment. Continue?", color = FtdGray400) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete(appointment.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FtdError),
                ) { Text("Delete") }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmDelete = false }) {
                    Text("Cancel", color = FtdGray400)
                }
            },
            containerColor = FtdGray700,
        )
    }
}

@Composable
private fun Badge(label: String, color: Color) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(label, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StatusPill(status: String) {
    val (bg, fg) = when (status) {
        AppointmentStatus.CONFIRMED -> FtdCyan.copy(alpha = 0.2f) to FtdCyan
        AppointmentStatus.ARRIVED -> Color(0xFF66BB6A).copy(alpha = 0.25f) to Color(0xFF66BB6A)
        AppointmentStatus.IN_SERVICE -> Color(0xFFFFA726).copy(alpha = 0.25f) to Color(0xFFFFA726)
        AppointmentStatus.COMPLETED -> FtdGray700 to FtdGray400
        AppointmentStatus.CANCELLED, AppointmentStatus.NO_SHOW -> FtdError.copy(alpha = 0.2f) to FtdError
        else -> FtdGray700.copy(alpha = 0.6f) to FtdGray100
    }
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            AppointmentStatus.displayName(status),
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

// ── Pure helpers ───────────────────────────────────────────────────────────

private fun nextStatusFor(current: String): String? = when (current) {
    AppointmentStatus.SCHEDULED -> AppointmentStatus.CONFIRMED
    AppointmentStatus.CONFIRMED -> AppointmentStatus.ARRIVED
    AppointmentStatus.ARRIVED -> AppointmentStatus.IN_SERVICE
    AppointmentStatus.IN_SERVICE -> AppointmentStatus.COMPLETED
    else -> null
}

private fun formatShortTime(iso: String): String = try {
    val zoned = ZonedDateTime.parse(iso).withZoneSameInstant(ZoneId.systemDefault())
    zoned.format(DateTimeFormatter.ofPattern("h:mm a"))
} catch (e: Exception) {
    iso.substringAfter('T').take(5)
}

private fun parseLocalTime(iso: String): LocalDateTime? = try {
    ZonedDateTime.parse(iso).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
} catch (e: Exception) {
    null
}

private fun formatHour(hour: Int): String = when {
    hour == 0 -> "12a"
    hour < 12 -> "${hour}a"
    hour == 12 -> "12p"
    else -> "${hour - 12}p"
}

private fun periodTitle(date: LocalDate, mode: CalendarViewMode): String = when (mode) {
    CalendarViewMode.DAY -> date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy"))
    CalendarViewMode.WEEK -> {
        val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        val end = start.plusDays(6)
        val same = start.month == end.month
        if (same) {
            "${start.format(DateTimeFormatter.ofPattern("MMM d"))} – ${end.dayOfMonth}, ${end.year}"
        } else {
            "${start.format(DateTimeFormatter.ofPattern("MMM d"))} – ${end.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}"
        }
    }
    CalendarViewMode.MONTH -> date.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
}

private fun periodSubtitle(date: LocalDate, mode: CalendarViewMode): String = when (mode) {
    CalendarViewMode.DAY -> date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
    CalendarViewMode.WEEK -> "Week of ${date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)).format(DateTimeFormatter.ofPattern("MMM d"))}"
    CalendarViewMode.MONTH -> date.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
}

private fun formatDuration(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}m"
}
