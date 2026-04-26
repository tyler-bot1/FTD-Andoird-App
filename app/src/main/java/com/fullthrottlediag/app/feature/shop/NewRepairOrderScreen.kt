package com.fullthrottlediag.app.feature.shop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.fullthrottlediag.app.core.model.DeferredWork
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
fun NewRepairOrderScreen(
    onBack: () -> Unit,
    onCreated: (Int) -> Unit,
    viewModel: NewRepairOrderViewModel = hiltViewModel(),
) {
    TrackScreen("new_repair_order")
    val state by viewModel.state.collectAsState()

    LaunchedEffect(state.createdId) {
        state.createdId?.let { onCreated(it) }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("New Repair Order", color = FtdGray100, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = FtdCyan)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel("Customer")
            TwoField(
                labelA = "First name",
                valueA = state.customerFirstName,
                onChangeA = { v -> viewModel.update { it.copy(customerFirstName = v) } },
                labelB = "Last name",
                valueB = state.customerLastName,
                onChangeB = { v -> viewModel.update { it.copy(customerLastName = v) } },
            )
            TwoField(
                labelA = "Phone",
                valueA = state.customerPhone,
                onChangeA = { v -> viewModel.update { it.copy(customerPhone = v) } },
                labelB = "Email",
                valueB = state.customerEmail,
                onChangeB = { v -> viewModel.update { it.copy(customerEmail = v) } },
            )

            Spacer(Modifier.height(8.dp))
            SectionLabel("Vehicle")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormField(
                    "Year",
                    state.vehicleYear,
                    { v -> viewModel.update { it.copy(vehicleYear = v) } },
                    modifier = Modifier.width(90.dp),
                )
                FormField(
                    "Make",
                    state.vehicleMake,
                    { v -> viewModel.update { it.copy(vehicleMake = v) } },
                    modifier = Modifier.weight(1f),
                )
                FormField(
                    "Model",
                    state.vehicleModel,
                    { v -> viewModel.update { it.copy(vehicleModel = v) } },
                    modifier = Modifier.weight(1f),
                )
            }
            TwoField(
                labelA = "VIN",
                valueA = state.vehicleVin,
                onChangeA = { v -> viewModel.onVinChanged(v) },
                labelB = "Plate",
                valueB = state.vehiclePlate,
                onChangeB = { v -> viewModel.update { it.copy(vehiclePlate = v) } },
            )
            FormField(
                "Mileage",
                state.vehicleMileage,
                { v -> viewModel.update { it.copy(vehicleMileage = v) } },
            )

            AnimatedVisibility(visible = state.deferredWork.isNotEmpty() && !state.deferredBannerDismissed) {
                DeferredWorkBanner(
                    items = state.deferredWork,
                    onDismiss = { viewModel.dismissDeferredBanner() },
                )
            }

            Spacer(Modifier.height(8.dp))
            SectionLabel("Concern & Assignment")
            FormField(
                "Customer concern",
                state.customerConcern,
                { v -> viewModel.update { it.copy(customerConcern = v) } },
                minLines = 2,
            )
            TwoField(
                labelA = "Bay",
                valueA = state.bayNumber,
                onChangeA = { v -> viewModel.update { it.copy(bayNumber = v) } },
                labelB = "",
                valueB = "",
                onChangeB = {},
                showB = false,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = state.isWaiter,
                    onCheckedChange = { c -> viewModel.update { it.copy(isWaiter = c) } },
                    colors = CheckboxDefaults.colors(checkedColor = FtdCyan),
                )
                Text("Customer waiting", color = FtdGray100)
            }

            Spacer(Modifier.height(12.dp))
            state.error?.let { err ->
                Text(err, color = FtdError, fontSize = 13.sp)
            }

            Button(
                onClick = { viewModel.submit() },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isSubmitting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = FtdCyan,
                    contentColor = FtdGray950,
                ),
            ) {
                if (state.isSubmitting) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = FtdGray950,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
                Text(if (state.isSubmitting) "Creating..." else "Create Repair Order")
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        color = FtdGray400,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun FormField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    minLines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, color = FtdGray400) },
        singleLine = minLines == 1,
        minLines = minLines,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = FtdGray100,
            unfocusedTextColor = FtdGray100,
            focusedBorderColor = FtdCyan,
            unfocusedBorderColor = FtdBorder,
            cursorColor = FtdCyan,
        ),
        modifier = modifier,
    )
}

@Composable
private fun TwoField(
    labelA: String,
    valueA: String,
    onChangeA: (String) -> Unit,
    labelB: String,
    valueB: String,
    onChangeB: (String) -> Unit,
    showB: Boolean = true,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FormField(labelA, valueA, onChangeA, modifier = Modifier.weight(1f))
        if (showB) {
            FormField(labelB, valueB, onChangeB, modifier = Modifier.weight(1f))
        } else {
            Box(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun DeferredWorkBanner(
    items: List<DeferredWork>,
    onDismiss: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdWarning.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.History,
                    contentDescription = null,
                    tint = FtdWarning,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Previously Recommended (${items.size})",
                    color = FtdWarning,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = FtdGray400, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            items.take(5).forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text("•", color = FtdWarning, fontSize = 13.sp, modifier = Modifier.width(14.dp))
                    Column {
                        Text(item.title, color = FtdGray100, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        if (!item.description.isNullOrBlank()) {
                            Text(item.description, color = FtdGray400, fontSize = 12.sp, maxLines = 1)
                        }
                        item.estimatedCostCents?.let { cents ->
                            Text(
                                "Est. ${"$%.2f".format(cents / 100.0)}",
                                color = FtdGray700,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
            if (items.size > 5) {
                Spacer(Modifier.height(4.dp))
                Text("+ ${items.size - 5} more", color = FtdGray400, fontSize = 12.sp)
            }
        }
    }
}
