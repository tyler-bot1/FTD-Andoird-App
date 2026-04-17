package com.fullthrottlediag.app.feature.shop

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.Customer
import com.fullthrottlediag.app.core.model.Vehicle
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray700
import com.fullthrottlediag.app.ui.theme.FtdGray950
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewAppointmentScreen(
    initialDate: String?,
    preselectedCustomerId: Int?,
    onBack: () -> Unit,
    onCreated: (appointmentId: Int) -> Unit,
    viewModel: NewAppointmentViewModel = hiltViewModel(),
) {
    TrackScreen("new_appointment")
    val state by viewModel.state.collectAsState()
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    LaunchedEffect(initialDate, preselectedCustomerId) {
        viewModel.setInitialDate(initialDate)
        preselectedCustomerId?.takeIf { it > 0 }?.let { viewModel.preselectCustomer(it) }
    }

    LaunchedEffect(state.createdAppointment) {
        val created = state.createdAppointment
        if (created != null) {
            onCreated(created.id)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("New appointment", color = FtdGray100, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = FtdGray100)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { DateTimeSection(state, onOpenDate = { showDatePicker = true }, onOpenTime = { showTimePicker = true }, onDurationChange = viewModel::setDuration) }
            item { CustomerSection(state, viewModel) }
            item { VehicleSection(state, viewModel) }
            item { BayAndServiceSection(state, viewModel) }
            item { NotesSection(state, viewModel) }
            item { WaiterSection(state, viewModel) }

            state.error?.let { err ->
                item {
                    Text(err, color = FtdError, fontSize = 13.sp)
                }
            }

            item {
                Button(
                    onClick = viewModel::submit,
                    enabled = !state.isSubmitting,
                    colors = ButtonDefaults.buttonColors(containerColor = FtdCyan, contentColor = FtdGray950),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (state.isSubmitting) "Booking…" else "Book appointment", fontWeight = FontWeight.SemiBold)
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }

        if (showDatePicker) {
            DatePickerSheet(
                initial = state.date,
                onDismiss = { showDatePicker = false },
                onPick = { picked ->
                    viewModel.setDate(picked)
                    showDatePicker = false
                },
            )
        }
        if (showTimePicker) {
            TimePickerSheet(
                initial = state.time,
                onDismiss = { showTimePicker = false },
                onPick = { picked ->
                    viewModel.setTime(picked)
                    showTimePicker = false
                },
            )
        }
    }
}

@Composable
private fun SectionCard(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = FtdCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, color = FtdGray100, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTimeSection(
    state: NewAppointmentFormState,
    onOpenDate: () -> Unit,
    onOpenTime: () -> Unit,
    onDurationChange: (Int) -> Unit,
) {
    SectionCard("When", Icons.Default.CalendarMonth) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PickerField(
                label = "Date",
                value = state.date.format(DateTimeFormatter.ofPattern("EEE, MMM d")),
                onClick = onOpenDate,
                icon = Icons.Default.CalendarMonth,
                modifier = Modifier.weight(1f),
            )
            PickerField(
                label = "Time",
                value = state.time.format(DateTimeFormatter.ofPattern("h:mm a")),
                onClick = onOpenTime,
                icon = Icons.Default.Schedule,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text("Duration", color = FtdGray400, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(30, 60, 90, 120, 180).forEach { minutes ->
                FilterChip(
                    selected = state.durationMinutes == minutes,
                    onClick = { onDurationChange(minutes) },
                    label = {
                        Text(
                            if (minutes < 60) "${minutes}m" else "${minutes / 60}h",
                            fontSize = 12.sp,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = FtdCyan,
                        selectedLabelColor = FtdGray950,
                    ),
                )
            }
        }
    }
}

@Composable
private fun PickerField(
    label: String,
    value: String,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdGray700.copy(alpha = 0.4f)),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = FtdCyan, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = FtdGray400, fontSize = 10.sp)
                Text(value, color = FtdGray100, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun CustomerSection(state: NewAppointmentFormState, viewModel: NewAppointmentViewModel) {
    SectionCard("Customer", Icons.Default.Person) {
        val selected = state.selectedCustomer
        if (selected != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(selected.displayName, color = FtdGray100, fontWeight = FontWeight.SemiBold)
                    selected.phone?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = FtdGray400, fontSize = 12.sp)
                    }
                }
                IconButton(onClick = viewModel::clearSelectedCustomer) {
                    Icon(Icons.Default.Close, "Clear", tint = FtdGray400)
                }
            }
        } else {
            OutlinedTextField(
                value = state.customerSearchQuery,
                onValueChange = viewModel::onCustomerQueryChanged,
                placeholder = { Text("Search existing customer…", color = FtdGray400) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = FtdCyan) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors(),
            )
            if (state.customerSearchLoading) {
                Row(modifier = Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = FtdCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("Searching…", color = FtdGray400, fontSize = 12.sp)
                }
            }
            state.customerSearchResults.take(6).forEach { c ->
                CustomerSearchRow(c, onClick = { viewModel.selectCustomer(c) })
            }
            if (state.customerSearchQuery.isNotBlank() && state.customerSearchResults.isEmpty() && !state.customerSearchLoading) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Text("Or add new walk-in:", color = FtdGray400, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    InlineCustomerFields(state, viewModel)
                }
            }
        }
    }
}

@Composable
private fun CustomerSearchRow(customer: Customer, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Person, null, tint = FtdGray400, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(customer.displayName, color = FtdGray100, fontSize = 14.sp)
            customer.phone?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = FtdGray400, fontSize = 11.sp)
            }
        }
        Icon(Icons.Default.Check, null, tint = FtdCyan.copy(alpha = 0f), modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun InlineCustomerFields(state: NewAppointmentFormState, viewModel: NewAppointmentViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = state.inlineFirstName, onValueChange = viewModel::setInlineFirstName, label = { Text("First*") }, singleLine = true, modifier = Modifier.weight(1f), colors = fieldColors())
            OutlinedTextField(value = state.inlineLastName, onValueChange = viewModel::setInlineLastName, label = { Text("Last") }, singleLine = true, modifier = Modifier.weight(1f), colors = fieldColors())
        }
        OutlinedTextField(value = state.inlinePhone, onValueChange = viewModel::setInlinePhone, label = { Text("Phone") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(), colors = fieldColors())
    }
}

@Composable
private fun VehicleSection(state: NewAppointmentFormState, viewModel: NewAppointmentViewModel) {
    SectionCard("Vehicle", Icons.Default.DirectionsCar) {
        if (state.selectedCustomer != null && state.vehiclesForCustomer.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                state.vehiclesForCustomer.forEach { v ->
                    val selected = state.selectedVehicle?.id == v.id
                    AssistChip(
                        onClick = { viewModel.selectVehicle(if (selected) null else v) },
                        label = { Text(v.displayTitle, fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.DirectionsCar, null, modifier = Modifier.size(14.dp)) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (selected) FtdCyan.copy(alpha = 0.25f) else FtdGray700.copy(alpha = 0.5f),
                            labelColor = FtdGray100,
                            leadingIconContentColor = if (selected) FtdCyan else FtdGray400,
                        ),
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = FtdBorder)
        }
        Text(
            if (state.selectedVehicle == null) "Or add vehicle:" else "Selected existing vehicle",
            color = FtdGray400,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (state.selectedVehicle == null) {
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = state.inlineVehicleVin, onValueChange = viewModel::setInlineVin, label = { Text("VIN (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = state.inlineVehicleYear, onValueChange = viewModel::setInlineYear, label = { Text("Year") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(90.dp), colors = fieldColors())
                    OutlinedTextField(value = state.inlineVehicleMake, onValueChange = viewModel::setInlineMake, label = { Text("Make") }, singleLine = true, modifier = Modifier.weight(1f), colors = fieldColors())
                }
                OutlinedTextField(value = state.inlineVehicleModel, onValueChange = viewModel::setInlineModel, label = { Text("Model") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
            }
        }
    }
}

@Composable
private fun BayAndServiceSection(state: NewAppointmentFormState, viewModel: NewAppointmentViewModel) {
    SectionCard("Details", Icons.Default.Schedule) {
        Text("Bay", color = FtdGray400, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("1", "2", "3", "4").forEach { bay ->
                FilterChip(
                    selected = state.bayNumber == bay,
                    onClick = { viewModel.setBay(if (state.bayNumber == bay) "" else bay) },
                    label = { Text("Bay $bay", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = FtdCyan,
                        selectedLabelColor = FtdGray950,
                    ),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = state.serviceType,
            onValueChange = viewModel::setServiceType,
            label = { Text("Service type") },
            placeholder = { Text("e.g. Oil change, Check engine light", color = FtdGray400) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = fieldColors(),
        )
    }
}

@Composable
private fun NotesSection(state: NewAppointmentFormState, viewModel: NewAppointmentViewModel) {
    SectionCard("Notes", Icons.Default.Schedule) {
        OutlinedTextField(
            value = state.notes,
            onValueChange = viewModel::setNotes,
            placeholder = { Text("Anything the tech should know", color = FtdGray400) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            colors = fieldColors(),
        )
    }
}

@Composable
private fun WaiterSection(state: NewAppointmentFormState, viewModel: NewAppointmentViewModel) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Customer waiting", color = FtdGray100, fontWeight = FontWeight.SemiBold)
                Text("They'll stay on-site during service", color = FtdGray400, fontSize = 12.sp)
            }
            Switch(
                checked = state.isWaiter,
                onCheckedChange = viewModel::setIsWaiter,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = FtdGray950,
                    checkedTrackColor = FtdCyan,
                ),
            )
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FtdCyan,
    unfocusedBorderColor = FtdBorder,
    focusedTextColor = FtdGray100,
    unfocusedTextColor = FtdGray100,
    focusedLabelColor = FtdCyan,
    unfocusedLabelColor = FtdGray400,
    cursorColor = FtdCyan,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerSheet(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val initialMillis = initial.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis ?: initialMillis
                val picked = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
                onPick(picked)
            }) { Text("OK", color = FtdCyan) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = FtdGray400) }
        },
    ) {
        DatePicker(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerSheet(
    initial: LocalTime,
    onDismiss: () -> Unit,
    onPick: (LocalTime) -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = false,
    )
    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = FtdGray700),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Select time", color = FtdGray100, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                TimePicker(state = state)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = FtdGray400) }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = { onPick(LocalTime.of(state.hour, state.minute)) },
                        colors = ButtonDefaults.buttonColors(containerColor = FtdCyan, contentColor = FtdGray950),
                    ) { Text("OK") }
                }
            }
        }
    }
}
