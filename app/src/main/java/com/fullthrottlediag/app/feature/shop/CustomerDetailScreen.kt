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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.Customer
import com.fullthrottlediag.app.core.model.DeferredWork
import com.fullthrottlediag.app.core.model.RepairOrderStatus
import com.fullthrottlediag.app.core.model.RepairOrderSummary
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerDetailScreen(
    customerId: Int,
    onBack: () -> Unit,
    onOpenRepairOrder: (Int) -> Unit,
    onNewAppointment: (Int) -> Unit,
    viewModel: CustomerDetailViewModel = hiltViewModel(),
) {
    TrackScreen("customer_detail")
    val state by viewModel.state.collectAsState()
    var showEditDialog by remember { mutableStateOf(false) }

    LaunchedEffect(customerId) { viewModel.load(customerId) }

    LaunchedEffect(state.saveSuccess) {
        if (state.saveSuccess) {
            showEditDialog = false
            viewModel.consumeSaveSuccess()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        state.customer?.displayName ?: "Customer",
                        color = FtdGray100,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = FtdGray100)
                    }
                },
                actions = {
                    if (state.customer != null) {
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = FtdCyan)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        when {
            state.isLoading -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator(color = FtdCyan) }
            state.error != null -> Box(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                contentAlignment = Alignment.Center,
            ) { Text(state.error ?: "", color = FtdError) }
            state.customer != null -> CustomerBody(
                customer = state.customer!!,
                vehicles = state.vehicles,
                orders = state.orders,
                deferredWork = state.deferredWork,
                totalVisits = state.totalVisits,
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                onOpenRepairOrder = onOpenRepairOrder,
                onNewAppointment = { onNewAppointment(state.customer!!.id) },
            )
        }

        if (showEditDialog && state.customer != null) {
            EditCustomerDialog(
                initial = state.customer!!,
                saving = state.saving,
                error = state.saveError,
                onCancel = { showEditDialog = false },
                onSave = viewModel::save,
            )
        }
    }
}

@Composable
private fun CustomerBody(
    customer: Customer,
    vehicles: List<Vehicle>,
    orders: List<RepairOrderSummary>,
    deferredWork: List<DeferredWork>,
    totalVisits: Int,
    modifier: Modifier = Modifier,
    onOpenRepairOrder: (Int) -> Unit,
    onNewAppointment: () -> Unit,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            CustomerHeaderCard(
                customer = customer,
                vehicleCount = vehicles.size,
                totalVisits = totalVisits,
                deferredCount = deferredWork.size,
                onNewAppointment = onNewAppointment,
            )
        }
        if (vehicles.isNotEmpty()) {
            item { SectionHeader("Vehicles (${vehicles.size})") }
            items(vehicles, key = { it.id }) { VehicleRow(it) }
        }
        if (orders.isNotEmpty()) {
            item { SectionHeader("Service history (${orders.size})") }
            items(orders, key = { it.id }) { order ->
                RepairOrderRow(order, onClick = { onOpenRepairOrder(order.id) })
            }
        }
        if (deferredWork.isNotEmpty()) {
            item { SectionHeader("Deferred work (${deferredWork.size})") }
            items(deferredWork, key = { it.id }) { DeferredRow(it) }
        }
        if (vehicles.isEmpty() && orders.isEmpty() && deferredWork.isEmpty()) {
            item {
                Text(
                    "No vehicles or service history yet.",
                    color = FtdGray400,
                    modifier = Modifier.padding(top = 32.dp),
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun CustomerHeaderCard(
    customer: Customer,
    vehicleCount: Int,
    totalVisits: Int,
    deferredCount: Int,
    onNewAppointment: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(FtdCyan.copy(alpha = 0.15f), RoundedCornerShape(28.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val initial = customer.firstName.firstOrNull()?.uppercase() ?: "?"
                    val last = customer.lastName?.firstOrNull()?.uppercase() ?: ""
                    Text("$initial$last", color = FtdCyan, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        customer.displayName,
                        color = FtdGray100,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                    )
                    customer.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                            Icon(Icons.Default.Phone, null, tint = FtdGray400, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(phone, color = FtdGray400, fontSize = 13.sp)
                        }
                    }
                    customer.email?.takeIf { it.isNotBlank() }?.let { email ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                            Icon(Icons.Default.Email, null, tint = FtdGray400, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(email, color = FtdGray400, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            val addrParts = listOfNotNull(customer.address, customer.city, customer.state, customer.zip)
                .filter { it.isNotBlank() }
            if (addrParts.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(addrParts.joinToString(", "), color = FtdGray400, fontSize = 13.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip("$vehicleCount vehicles", Icons.Default.DirectionsCar)
                StatChip("$totalVisits visits", Icons.Default.Build)
                if (deferredCount > 0) {
                    StatChip("$deferredCount deferred", Icons.Default.Notifications)
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onNewAppointment,
                colors = ButtonDefaults.buttonColors(containerColor = FtdCyan, contentColor = FtdGray950),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Book appointment", fontWeight = FontWeight.SemiBold)
            }
            customer.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                Spacer(Modifier.height(10.dp))
                Text("Notes", color = FtdGray400, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(notes, color = FtdGray100, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun StatChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    AssistChip(
        onClick = {},
        enabled = false,
        label = { Text(label, fontSize = 12.sp) },
        leadingIcon = { Icon(icon, null, modifier = Modifier.size(14.dp)) },
        colors = AssistChipDefaults.assistChipColors(
            disabledContainerColor = FtdGray700.copy(alpha = 0.6f),
            disabledLabelColor = FtdGray100,
            disabledLeadingIconContentColor = FtdCyan,
        ),
    )
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        color = FtdGray400,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun VehicleRow(vehicle: Vehicle) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.DirectionsCar,
                contentDescription = null,
                tint = FtdCyan,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(vehicle.displayTitle, color = FtdGray100, fontWeight = FontWeight.SemiBold)
                val metaParts = listOfNotNull(
                    vehicle.vin?.takeIf { it.isNotBlank() }?.let { "VIN: ${it.takeLast(6)}" },
                    vehicle.licensePlate?.takeIf { it.isNotBlank() }?.let { "Plate: $it" },
                    vehicle.mileageLast?.let { "${it} mi" },
                )
                if (metaParts.isNotEmpty()) {
                    Text(
                        metaParts.joinToString(" • "),
                        color = FtdGray400,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RepairOrderRow(order: RepairOrderSummary, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("RO #${order.id}", color = FtdGray100, fontWeight = FontWeight.SemiBold)
                val vehicleLabel = listOfNotNull(
                    order.vehicleYear?.toString(),
                    order.vehicleMake,
                    order.vehicleModel,
                ).joinToString(" ").trim().ifEmpty { "Vehicle" }
                Text(vehicleLabel, color = FtdGray400, fontSize = 12.sp)
                order.customerConcern?.takeIf { it.isNotBlank() }?.let { concern ->
                    Text(
                        concern,
                        color = FtdGray400,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            StatusBadge(order.status)
        }
    }
}

@Composable
private fun StatusBadge(status: String) {
    val (bg, fg) = when (status) {
        RepairOrderStatus.CLOSED, RepairOrderStatus.READY_PICKUP -> FtdCyan.copy(alpha = 0.2f) to FtdCyan
        RepairOrderStatus.IN_REPAIR, RepairOrderStatus.SCANNING -> Color(0xFFFFA726).copy(alpha = 0.2f) to Color(0xFFFFA726)
        else -> FtdGray700 to FtdGray100
    }
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            status.replace("_", " ").replaceFirstChar { it.uppercase() },
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun DeferredRow(item: DeferredWork) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(12.dp)) {
            Icon(
                Icons.Default.Notifications,
                null,
                tint = FtdCyan,
                modifier = Modifier.size(20.dp).padding(top = 2.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, color = FtdGray100, fontWeight = FontWeight.SemiBold)
                item.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = FtdGray400, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun EditCustomerDialog(
    initial: Customer,
    saving: Boolean,
    error: String?,
    onCancel: () -> Unit,
    onSave: (first: String, last: String?, phone: String?, email: String?, address: String?, city: String?, state: String?, zip: String?, notes: String?) -> Unit,
) {
    var first by remember { mutableStateOf(initial.firstName) }
    var last by remember { mutableStateOf(initial.lastName.orEmpty()) }
    var phone by remember { mutableStateOf(initial.phone.orEmpty()) }
    var email by remember { mutableStateOf(initial.email.orEmpty()) }
    var address by remember { mutableStateOf(initial.address.orEmpty()) }
    var city by remember { mutableStateOf(initial.city.orEmpty()) }
    var stateAbbrev by remember { mutableStateOf(initial.state.orEmpty()) }
    var zip by remember { mutableStateOf(initial.zip.orEmpty()) }
    var notes by remember { mutableStateOf(initial.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Edit customer", color = FtdGray100, fontWeight = FontWeight.SemiBold) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedTextField(value = first, onValueChange = { first = it }, label = { Text("First name*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = last, onValueChange = { last = it }, label = { Text("Last name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = stateAbbrev, onValueChange = { stateAbbrev = it }, label = { Text("ST") }, singleLine = true, modifier = Modifier.width(64.dp))
                        OutlinedTextField(value = zip, onValueChange = { zip = it }, label = { Text("ZIP") }, singleLine = true, modifier = Modifier.width(84.dp))
                    }
                }
                item {
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                }
                error?.let { item { Text(it, color = FtdError, fontSize = 13.sp) } }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(first, last, phone, email, address, city, stateAbbrev, zip, notes) },
                enabled = !saving && first.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = FtdCyan, contentColor = FtdGray950),
            ) {
                Text(if (saving) "Saving…" else "Save")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onCancel) { Text("Cancel", color = FtdGray400) }
        },
        containerColor = FtdGray700,
    )
}
