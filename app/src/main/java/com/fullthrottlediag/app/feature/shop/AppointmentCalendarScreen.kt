package com.fullthrottlediag.app.feature.shop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Garage
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.fullthrottlediag.app.core.model.Appointment
import com.fullthrottlediag.app.core.model.AppointmentStatus
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray700
import com.fullthrottlediag.app.ui.theme.FtdGray950
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppointmentCalendarScreen(
    onBack: () -> Unit,
    onNewAppointment: (isoDate: String) -> Unit,
    onOpenRepairOrder: (Int) -> Unit,
    viewModel: AppointmentCalendarViewModel = hiltViewModel(),
) {
    TrackScreen("appointment_calendar")
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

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

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Schedule", color = FtdGray100, fontWeight = FontWeight.Bold)
                        Text(
                            state.selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d")),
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
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    val iso = state.selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                    onNewAppointment(iso)
                },
                containerColor = FtdCyan,
                contentColor = FtdGray950,
            ) { Icon(Icons.Default.Add, contentDescription = "New appointment") }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp),
        ) {
            DateNavigator(
                selectedDate = state.selectedDate,
                onPrev = viewModel::goToPrevDay,
                onNext = viewModel::goToNextDay,
            )
            Spacer(Modifier.height(8.dp))

            when {
                state.isLoading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(color = FtdCyan) }
                state.error != null -> Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(state.error ?: "", color = FtdError) }
                else -> DayView(
                    day = state.day,
                    onChangeStatus = viewModel::changeStatus,
                    onDelete = viewModel::deleteAppointment,
                    onConvertToRo = viewModel::convertToRepairOrder,
                )
            }
        }
    }
}

@Composable
private fun DateNavigator(
    selectedDate: LocalDate,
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
                Icon(Icons.Default.ChevronLeft, "Previous day", tint = FtdCyan)
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.CalendarToday,
                        null,
                        tint = FtdCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        selectedDate.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy")),
                        color = FtdGray100,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Default.ChevronRight, "Next day", tint = FtdCyan)
            }
        }
    }
}

@Composable
private fun DayView(
    day: com.fullthrottlediag.app.core.model.AppointmentCalendarDay?,
    onChangeStatus: (Int, String) -> Unit,
    onDelete: (Int) -> Unit,
    onConvertToRo: (Int) -> Unit,
) {
    val totalCount = (day?.byBay?.values?.sumOf { it.size } ?: 0) + (day?.unassigned?.size ?: 0)

    LazyColumn(
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (day == null || totalCount == 0) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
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
                        Text("No appointments", color = FtdGray400)
                        Text("Tap + to book one", color = FtdGray400, fontSize = 12.sp)
                    }
                }
            }
            return@LazyColumn
        }

        day.bays.forEach { bay ->
            val list = day.byBay[bay].orEmpty()
            if (list.isNotEmpty()) {
                item {
                    BayHeader(name = bay, count = list.size)
                }
                items(list, key = { "bay-${bay}-${it.id}" }) { appt ->
                    AppointmentCard(
                        appointment = appt,
                        onChangeStatus = onChangeStatus,
                        onDelete = onDelete,
                        onConvertToRo = onConvertToRo,
                    )
                }
            }
        }

        if (day.unassigned.isNotEmpty()) {
            item { BayHeader(name = "Unassigned", count = day.unassigned.size) }
            items(day.unassigned, key = { "unassigned-${it.id}" }) { appt ->
                AppointmentCard(
                    appointment = appt,
                    onChangeStatus = onChangeStatus,
                    onDelete = onDelete,
                    onConvertToRo = onConvertToRo,
                )
            }
        }

        item { Spacer(Modifier.height(32.dp)) }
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
