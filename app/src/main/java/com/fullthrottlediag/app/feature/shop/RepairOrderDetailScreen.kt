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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import com.fullthrottlediag.app.core.model.Customer
import com.fullthrottlediag.app.core.model.DiagnosticFinding
import com.fullthrottlediag.app.core.model.FindingSeverity
import com.fullthrottlediag.app.core.model.LinkedSessionSummary
import com.fullthrottlediag.app.core.model.RepairOrder
import com.fullthrottlediag.app.core.model.RepairOrderEvent
import com.fullthrottlediag.app.core.model.RepairOrderStatus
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
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepairOrderDetailScreen(
    repairOrderId: Int,
    onBack: () -> Unit,
    onOpenSession: (Int) -> Unit,
    onStartInspection: (Int) -> Unit = {},
    onCreateEstimate: (Int) -> Unit = {},
    onCreateInvoice: (Int) -> Unit = {},
    viewModel: RepairOrderDetailViewModel = hiltViewModel(),
) {
    TrackScreen("repair_order_detail")
    LaunchedEffect(repairOrderId) { viewModel.load(repairOrderId) }
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    val title = when (val s = state) {
                        is RepairOrderDetailUiState.Loaded -> "RO #${s.detail.repairOrder.orderNumber}"
                        else -> "Repair Order"
                    }
                    Text(title, color = FtdGray100, fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = FtdCyan)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val s = state) {
                is RepairOrderDetailUiState.Idle, RepairOrderDetailUiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FtdCyan)
                    }
                }
                is RepairOrderDetailUiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(s.message, color = FtdError)
                    }
                }
                is RepairOrderDetailUiState.Loaded -> {
                    DetailContent(
                        ro = s.detail.repairOrder,
                        vehicle = s.detail.vehicle,
                        customer = s.detail.customer,
                        sessions = s.detail.sessions,
                        findings = s.detail.findings,
                        events = s.detail.events,
                        onStatusChange = { viewModel.changeStatus(it) },
                        onOpenSession = onOpenSession,
                        onStartInspection = { onStartInspection(repairOrderId) },
                        onCreateEstimate = { onCreateEstimate(repairOrderId) },
                        onCreateInvoice = { onCreateInvoice(repairOrderId) },
                        onNotifyCustomer = { viewModel.notifyCustomer(it) },
                        notificationHistory = s.detail.notificationHistory,
                        deferredWork = s.detail.deferredWork,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailContent(
    ro: RepairOrder,
    vehicle: Vehicle?,
    customer: Customer?,
    sessions: List<LinkedSessionSummary>,
    findings: List<DiagnosticFinding>,
    events: List<RepairOrderEvent>,
    onStatusChange: (String) -> Unit,
    onOpenSession: (Int) -> Unit,
    onStartInspection: () -> Unit,
    onCreateEstimate: () -> Unit,
    onCreateInvoice: () -> Unit,
    onNotifyCustomer: (String) -> Unit,
    notificationHistory: List<com.fullthrottlediag.app.core.model.NotificationLogEntry>,
    deferredWork: List<com.fullthrottlediag.app.core.model.DeferredWork>,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { HeaderCard(ro = ro, vehicle = vehicle, customer = customer) }
        item { StatusChipsRow(currentStatus = ro.status, onStatusChange = onStatusChange) }

        // Action buttons row
        item { ActionsRow(onStartInspection, onCreateEstimate, onCreateInvoice, onNotifyCustomer) }

        if (sessions.isNotEmpty()) {
            item {
                Text("Diagnostic Sessions", color = FtdGray100, fontWeight = FontWeight.SemiBold)
            }
            items(sessions) { session ->
                SessionRow(session = session, onClick = { onOpenSession(session.id) })
            }
        }
        if (findings.isNotEmpty()) {
            item {
                Text("Findings (${findings.size})", color = FtdGray100, fontWeight = FontWeight.SemiBold)
            }
            items(findings) { FindingRow(finding = it) }
        }
        if (deferredWork.isNotEmpty()) {
            item {
                Text("Previously Recommended", color = FtdWarning, fontWeight = FontWeight.SemiBold)
            }
            items(deferredWork) { DeferredWorkRow(deferred = it) }
        }
        if (notificationHistory.isNotEmpty()) {
            item {
                Text("Notifications (${notificationHistory.size})", color = FtdGray100, fontWeight = FontWeight.SemiBold)
            }
            items(notificationHistory) { NotificationRow(entry = it) }
        }
        if (events.isNotEmpty()) {
            item {
                Text("Activity", color = FtdGray100, fontWeight = FontWeight.SemiBold)
            }
            items(events) { EventRow(event = it) }
        }
    }
}

@Composable
private fun ActionsRow(
    onStartInspection: () -> Unit,
    onCreateEstimate: () -> Unit,
    onCreateInvoice: () -> Unit,
    onNotifyCustomer: (String) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            AssistChip(
                onClick = onStartInspection,
                label = { Text("Inspect", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = FtdCardBg, labelColor = FtdCyan, leadingIconContentColor = FtdCyan),
                border = BorderStroke(1.dp, FtdCyan.copy(alpha = 0.3f)),
            )
        }
        item {
            AssistChip(
                onClick = onCreateEstimate,
                label = { Text("Estimate", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = FtdCardBg, labelColor = FtdCyan, leadingIconContentColor = FtdCyan),
                border = BorderStroke(1.dp, FtdCyan.copy(alpha = 0.3f)),
            )
        }
        item {
            AssistChip(
                onClick = onCreateInvoice,
                label = { Text("Invoice", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = FtdCardBg, labelColor = FtdCyan, leadingIconContentColor = FtdCyan),
                border = BorderStroke(1.dp, FtdCyan.copy(alpha = 0.3f)),
            )
        }
        item {
            AssistChip(
                onClick = { onNotifyCustomer("status_update") },
                label = { Text("Notify", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = FtdCardBg, labelColor = FtdCyan, leadingIconContentColor = FtdCyan),
                border = BorderStroke(1.dp, FtdCyan.copy(alpha = 0.3f)),
            )
        }
    }
}

@Composable
private fun DeferredWorkRow(deferred: com.fullthrottlediag.app.core.model.DeferredWork) {
    val color = when (deferred.severity) {
        FindingSeverity.SAFETY, FindingSeverity.URGENT -> FtdError
        FindingSeverity.OK -> FtdSuccess
        else -> FtdWarning
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Flag, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(deferred.title, color = FtdGray100, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                deferred.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = FtdGray400, fontSize = 12.sp, maxLines = 2)
                }
                Row(modifier = Modifier.padding(top = 2.dp)) {
                    Text(FindingSeverity.displayName(deferred.severity).uppercase(), color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    deferred.costFormatted?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(it, color = FtdGray400, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(entry: com.fullthrottlediag.app.core.model.NotificationLogEntry) {
    val statusColor = if (entry.status == "sent") FtdSuccess else FtdError
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Notifications, contentDescription = null, tint = statusColor, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${entry.channel.uppercase()} · ${entry.template.replace('_', ' ')}",
                color = FtdGray100, fontSize = 12.sp,
            )
            Text("To: ${entry.recipient}", color = FtdGray400, fontSize = 10.sp)
            entry.createdAt?.let { Text(it, color = FtdGray400, fontSize = 10.sp) }
        }
        Text(entry.status.uppercase(), color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HeaderCard(ro: RepairOrder, vehicle: Vehicle?, customer: Customer?) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                vehicle?.displayTitle ?: "Unassigned vehicle",
                color = FtdGray100,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            )
            vehicle?.vin?.let {
                Text("VIN $it", color = FtdGray400, fontSize = 12.sp)
            }
            vehicle?.licensePlate?.let {
                Text("Plate $it", color = FtdGray400, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            customer?.let { c ->
                Text(c.displayName, color = FtdCyan, fontSize = 14.sp)
                c.phone?.let { Text(it, color = FtdGray400, fontSize = 12.sp) }
            }
            ro.customerConcern?.takeIf { it.isNotBlank() }?.let { concern ->
                Spacer(Modifier.height(10.dp))
                Text("Concern", color = FtdGray400, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(concern, color = FtdGray100, fontSize = 14.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row {
                StatusBadge(ro.status)
                if (ro.isWaiter) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(FtdWarning.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("WAITER", color = FtdWarning, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                ro.bayNumber?.let {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(FtdGray700, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("Bay $it", color = FtdGray100, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(status: String) {
    val color = when (status) {
        RepairOrderStatus.CLOSED -> FtdSuccess
        RepairOrderStatus.ON_HOLD -> FtdError
        RepairOrderStatus.WAITING_APPROVAL -> FtdWarning
        else -> FtdCyan
    }
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(RepairOrderStatus.displayName(status), color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StatusChipsRow(currentStatus: String, onStatusChange: (String) -> Unit) {
    Column {
        Text("Move to…", color = FtdGray400, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(RepairOrderStatus.boardOrder.filter { it != currentStatus }) { target ->
                AssistChip(
                    onClick = { onStatusChange(target) },
                    label = { Text(RepairOrderStatus.displayName(target), fontSize = 12.sp) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = FtdCardBg,
                        labelColor = FtdGray100,
                    ),
                    border = BorderStroke(1.dp, FtdBorder),
                )
            }
        }
    }
}

@Composable
private fun SessionRow(session: LinkedSessionSummary, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(session.title, color = FtdGray100, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            session.aiSummary?.take(140)?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = FtdGray400, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun FindingRow(finding: DiagnosticFinding) {
    val color = when (finding.severity) {
        FindingSeverity.SAFETY, FindingSeverity.URGENT -> FtdError
        FindingSeverity.OK -> FtdSuccess
        else -> FtdWarning
    }
    val icon = when (finding.severity) {
        FindingSeverity.SAFETY -> Icons.Default.Warning
        FindingSeverity.OK -> Icons.Default.Check
        else -> Icons.Default.Flag
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(finding.title, color = FtdGray100, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                finding.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = FtdGray400, fontSize = 12.sp, maxLines = 2)
                }
                Row(modifier = Modifier.padding(top = 2.dp)) {
                    Text(FindingSeverity.displayName(finding.severity).uppercase(), color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(finding.source.replace('_', ' '), color = FtdGray400, fontSize = 10.sp)
                }
            }
            if (finding.confirmedByTech) {
                Icon(Icons.Default.Check, contentDescription = "Confirmed", tint = FtdSuccess, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun EventRow(event: RepairOrderEvent) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Build, contentDescription = null, tint = FtdCyan, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            val label = when (event.eventType) {
                "status_change" -> "Status → ${event.toStatus?.let { RepairOrderStatus.displayName(it) }}"
                "closed" -> "Closed"
                "created" -> "Created"
                "session_linked" -> "Scan session linked"
                "finding_added" -> "Finding added"
                "tech_assigned" -> "Tech assigned"
                "advisor_assigned" -> "Advisor assigned"
                "bay_assigned" -> "Bay assigned"
                else -> event.eventType.replace('_', ' ')
            }
            Text(label, color = FtdGray100, fontSize = 12.sp)
            event.createdAt?.let {
                Text(it, color = FtdGray400, fontSize = 10.sp)
            }
        }
    }
}
