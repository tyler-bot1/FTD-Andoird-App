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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.RepairOrderStatus
import com.fullthrottlediag.app.core.model.RepairOrderSummary
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray700
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowBoardScreen(
    onOpenRepairOrder: (Int) -> Unit,
    onNewRepairOrder: () -> Unit,
    viewModel: WorkflowBoardViewModel = hiltViewModel(),
) {
    TrackScreen("workflow_board")
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Workflow Board", fontWeight = FontWeight.Bold, color = FtdGray100)
                        Text("Live shop status", fontSize = 12.sp, color = FtdGray400)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = FtdCyan)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewRepairOrder,
                containerColor = FtdCyan,
                contentColor = FtdGray950,
            ) { Icon(Icons.Default.Add, contentDescription = "New repair order") }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val s = state) {
                is WorkflowBoardUiState.Idle, WorkflowBoardUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FtdCyan)
                    }
                }
                is WorkflowBoardUiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(s.message, color = FtdError, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                is WorkflowBoardUiState.Loaded -> {
                    BoardColumns(
                        columns = s.board.columns,
                        grouped = s.board.grouped,
                        onOpenRepairOrder = onOpenRepairOrder,
                    )
                }
            }
        }
    }
}

@Composable
private fun BoardColumns(
    columns: List<String>,
    grouped: Map<String, List<RepairOrderSummary>>,
    onOpenRepairOrder: (Int) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(columns) { column ->
            val orders = grouped[column] ?: emptyList()
            BoardColumn(
                columnKey = column,
                orders = orders,
                onOpenRepairOrder = onOpenRepairOrder,
            )
        }
    }
}

@Composable
private fun BoardColumn(
    columnKey: String,
    orders: List<RepairOrderSummary>,
    onOpenRepairOrder: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .width(280.dp)
            .fillMaxSize()
            .background(FtdGray700.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                RepairOrderStatus.displayName(columnKey),
                color = FtdGray100,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${orders.size}",
                color = FtdGray400,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(orders) { order ->
                OrderCard(order = order, onClick = { onOpenRepairOrder(order.id) })
            }
        }
    }
}

@Composable
private fun OrderCard(order: RepairOrderSummary, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = FtdCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("#${order.orderNumber}", color = FtdCyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                if (order.isWaiter) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(FtdWarning.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text("WAITER", color = FtdWarning, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.weight(1f))
                order.bayNumber?.let {
                    Text("Bay $it", color = FtdGray400, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                order.vehicleLabel,
                color = FtdGray100,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Icon(Icons.Default.Person, contentDescription = null, tint = FtdGray400, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    order.customerLabel,
                    color = FtdGray400,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            order.customerConcern?.takeIf { it.isNotBlank() }?.let { concern ->
                Spacer(Modifier.height(6.dp))
                Text(
                    concern,
                    color = FtdGray400,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            order.techDisplayName?.let { tech ->
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.HourglassTop, contentDescription = null, tint = FtdCyan, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tech, color = FtdCyan, fontSize = 11.sp)
                }
            }
        }
    }
}
