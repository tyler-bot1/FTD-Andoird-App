package com.fullthrottlediag.app.feature.shop

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.Estimate
import com.fullthrottlediag.app.core.model.LaborLine
import com.fullthrottlediag.app.core.model.PartLine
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

private fun formatCurrency(cents: Int): String = "$%.2f".format(cents / 100.0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EstimateEditorScreen(
    repairOrderId: Int,
    estimateId: Int? = null,
    onBack: () -> Unit,
    viewModel: EstimateEditorViewModel = hiltViewModel(),
) {
    TrackScreen("estimate_editor")
    LaunchedEffect(estimateId, repairOrderId) {
        if (estimateId != null) viewModel.loadEstimate(estimateId)
        else viewModel.createEstimate(repairOrderId)
    }
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = FtdGray950,
        topBar = {
            TopAppBar(
                title = { Text("Estimate", color = FtdGray100, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = FtdCyan)
                    }
                },
                actions = {
                    val loaded = state as? EstimateEditorUiState.Loaded
                    TextButton(onClick = { viewModel.saveEstimate() }, enabled = loaded != null) {
                        Text("Save", color = if (loaded != null) FtdCyan else FtdGray400)
                    }
                    if (loaded != null && loaded.estimate.status == "draft") {
                        IconButton(
                            onClick = { viewModel.sendEstimate() },
                            enabled = !loaded.isSending,
                        ) {
                            if (loaded.isSending) {
                                CircularProgressIndicator(color = FtdCyan, modifier = Modifier.padding(4.dp))
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = FtdSuccess)
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val s = state) {
                is EstimateEditorUiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FtdCyan)
                    }
                }
                is EstimateEditorUiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(s.message, color = FtdError)
                    }
                }
                is EstimateEditorUiState.Loaded -> {
                    EditorContent(estimate = s.estimate, viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
private fun EditorContent(estimate: Estimate, viewModel: EstimateEditorViewModel) {
    var showAddLabor by remember { mutableStateOf(false) }
    var showAddPart by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ── Labor Lines ──
        item {
            Text("Labor", color = FtdGray100, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        itemsIndexed(estimate.laborLines) { index, line ->
            LaborLineCard(line = line, onRemove = { viewModel.removeLaborLine(index) })
        }
        item {
            Button(
                onClick = { showAddLabor = true },
                colors = ButtonDefaults.buttonColors(containerColor = FtdGray700),
                shape = RoundedCornerShape(8.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = FtdCyan)
                Spacer(Modifier.width(6.dp))
                Text("Add Labor", color = FtdCyan)
            }
        }

        // ── Part Lines ──
        item { Spacer(Modifier.height(4.dp)) }
        item {
            Text("Parts", color = FtdGray100, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        itemsIndexed(estimate.partLines) { index, line ->
            PartLineCard(line = line, onRemove = { viewModel.removePartLine(index) })
        }
        item {
            Button(
                onClick = { showAddPart = true },
                colors = ButtonDefaults.buttonColors(containerColor = FtdGray700),
                shape = RoundedCornerShape(8.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = FtdCyan)
                Spacer(Modifier.width(6.dp))
                Text("Add Part", color = FtdCyan)
            }
        }

        // ── Totals ──
        item { Spacer(Modifier.height(4.dp)) }
        item { TotalsSection(estimate = estimate, viewModel = viewModel) }

        // ── Customer Info ──
        item { Spacer(Modifier.height(4.dp)) }
        item { CustomerInfoSection(estimate = estimate, viewModel = viewModel) }

        item { Spacer(Modifier.height(32.dp)) }
    }

    if (showAddLabor) {
        AddLaborDialog(
            onDismiss = { showAddLabor = false },
            onAdd = { desc, hours, rateCents, code ->
                viewModel.addLaborLine(desc, hours, rateCents, code)
                showAddLabor = false
            },
        )
    }
    if (showAddPart) {
        AddPartDialog(
            onDismiss = { showAddPart = false },
            onAdd = { desc, partNum, qty, priceCents, partType ->
                viewModel.addPartLine(desc, partNum, qty, priceCents, partType)
                showAddPart = false
            },
        )
    }
}

@Composable
private fun LaborLineCard(line: LaborLine, onRemove: () -> Unit) {
    val lineTotal = (line.hours * line.rateCents).toInt()
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(line.description, color = FtdGray100, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "${line.hours}h × ${formatCurrency(line.rateCents)}",
                    color = FtdGray400,
                    fontSize = 12.sp,
                )
                line.procedureCode?.let {
                    Text(it, color = FtdGray400, fontSize = 11.sp)
                }
            }
            Text(formatCurrency(lineTotal), color = FtdGray100, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Delete, contentDescription = "Remove", tint = FtdError)
            }
        }
    }
}

@Composable
private fun PartLineCard(line: PartLine, onRemove: () -> Unit) {
    val lineTotal = line.quantity * line.unitPriceCents
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(line.description, color = FtdGray100, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${line.quantity} × ${formatCurrency(line.unitPriceCents)}",
                        color = FtdGray400,
                        fontSize = 12.sp,
                    )
                    line.partNumber?.let {
                        Text("PN: $it", color = FtdGray400, fontSize = 11.sp)
                    }
                    line.partType?.let {
                        Text(it.replaceFirstChar { c -> c.uppercase() }, color = FtdCyan, fontSize = 11.sp)
                    }
                    if (line.status == "provisional") {
                        Text("Suggested by Leroy", color = FtdCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(formatCurrency(lineTotal), color = FtdGray100, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = FtdError)
                }
            }
            line.searchUrl?.takeIf { it.isNotBlank() }?.let { url ->
                // Link-preview style card — tapping opens the vendor search page.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                        .background(FtdGray700.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.ShoppingCart,
                        contentDescription = null,
                        tint = FtdCyan,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Search on RockAuto", color = FtdCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(url, color = FtdGray400, fontSize = 10.sp, maxLines = 1)
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open link",
                        tint = FtdCyan,
                    )
                }
            }
        }
    }
}

@Composable
private fun TotalsSection(estimate: Estimate, viewModel: EstimateEditorViewModel) {
    val laborTotal = estimate.laborLines.sumOf { (it.hours * it.rateCents).toInt() }
    val partsTotal = estimate.partLines.sumOf { it.quantity * it.unitPriceCents }

    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Totals", color = FtdGray100, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.height(12.dp))

            TotalRow("Labor", formatCurrency(laborTotal))
            TotalRow("Parts", formatCurrency(partsTotal))
            TotalRow("Shop Supplies", formatCurrency(estimate.shopSupplyFeeCents))
            if (estimate.discountCents > 0) {
                TotalRow("Discount", "-${formatCurrency(estimate.discountCents)}", valueColor = FtdSuccess)
            }
            HorizontalDivider(color = FtdBorder, modifier = Modifier.padding(vertical = 8.dp))
            TotalRow("Subtotal", formatCurrency(estimate.subtotalCents))
            TotalRow("Tax (${"%g".format(estimate.taxRate * 100)}%)", formatCurrency(estimate.taxCents))
            HorizontalDivider(color = FtdBorder, modifier = Modifier.padding(vertical = 8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Total", color = FtdGray100, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(formatCurrency(estimate.totalCents), color = FtdCyan, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }

            Spacer(Modifier.height(16.dp))

            var taxInput by remember(estimate.taxRate) { mutableStateOf(if (estimate.taxRate > 0) "%.2f".format(estimate.taxRate * 100) else "") }
            var supplyInput by remember(estimate.shopSupplyFeeCents) {
                mutableStateOf(if (estimate.shopSupplyFeeCents > 0) "%.2f".format(estimate.shopSupplyFeeCents / 100.0) else "")
            }
            var discountInput by remember(estimate.discountCents) {
                mutableStateOf(if (estimate.discountCents > 0) "%.2f".format(estimate.discountCents / 100.0) else "")
            }

            EditorField(
                label = "Tax Rate (%)",
                value = taxInput,
                onValueChange = {
                    taxInput = it
                    it.toDoubleOrNull()?.let { pct -> viewModel.updateTaxRate(pct / 100.0) }
                },
                keyboardType = KeyboardType.Decimal,
            )
            Spacer(Modifier.height(8.dp))
            EditorField(
                label = "Shop Supplies ($)",
                value = supplyInput,
                onValueChange = {
                    supplyInput = it
                    it.toDoubleOrNull()?.let { d -> viewModel.updateShopSupplyFee((d * 100).toInt()) }
                },
                keyboardType = KeyboardType.Decimal,
            )
            Spacer(Modifier.height(8.dp))
            EditorField(
                label = "Discount ($)",
                value = discountInput,
                onValueChange = {
                    discountInput = it
                    it.toDoubleOrNull()?.let { d -> viewModel.updateDiscount((d * 100).toInt()) }
                },
                keyboardType = KeyboardType.Decimal,
            )
            Spacer(Modifier.height(8.dp))
            var notesInput by remember(estimate.notes) { mutableStateOf(estimate.notes ?: "") }
            EditorField(
                label = "Notes",
                value = notesInput,
                onValueChange = {
                    notesInput = it
                    viewModel.updateNotes(it)
                },
                singleLine = false,
            )
        }
    }
}

@Composable
private fun TotalRow(label: String, value: String, valueColor: Color = FtdGray100) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = FtdGray400, fontSize = 14.sp)
        Text(value, color = valueColor, fontSize = 14.sp)
    }
}

@Composable
private fun CustomerInfoSection(estimate: Estimate, viewModel: EstimateEditorViewModel) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Customer Info", color = FtdGray100, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.height(12.dp))

            var nameInput by remember(estimate.customerName) { mutableStateOf(estimate.customerName ?: "") }
            var phoneInput by remember(estimate.customerPhone) { mutableStateOf(estimate.customerPhone ?: "") }
            var emailInput by remember(estimate.customerEmail) { mutableStateOf(estimate.customerEmail ?: "") }

            EditorField(
                label = "Name",
                value = nameInput,
                onValueChange = {
                    nameInput = it
                    viewModel.updateCustomerInfo(name = it)
                },
            )
            Spacer(Modifier.height(8.dp))
            EditorField(
                label = "Phone",
                value = phoneInput,
                onValueChange = {
                    phoneInput = it
                    viewModel.updateCustomerInfo(phone = it)
                },
                keyboardType = KeyboardType.Phone,
            )
            Spacer(Modifier.height(8.dp))
            EditorField(
                label = "Email",
                value = emailInput,
                onValueChange = {
                    emailInput = it
                    viewModel.updateCustomerInfo(email = it)
                },
                keyboardType = KeyboardType.Email,
            )
        }
    }
}

@Composable
private fun EditorField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = FtdGray400, fontSize = 12.sp) },
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = FtdGray100,
            unfocusedTextColor = FtdGray100,
            cursorColor = FtdCyan,
            focusedBorderColor = FtdCyan,
            unfocusedBorderColor = FtdBorder,
            focusedLabelColor = FtdCyan,
            unfocusedLabelColor = FtdGray400,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun AddLaborDialog(onDismiss: () -> Unit, onAdd: (String, Double, Int, String?) -> Unit) {
    var description by remember { mutableStateOf("") }
    var hoursText by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FtdGray700,
        title = { Text("Add Labor Line", color = FtdGray100) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EditorField(label = "Description", value = description, onValueChange = { description = it })
                EditorField(label = "Hours", value = hoursText, onValueChange = { hoursText = it }, keyboardType = KeyboardType.Decimal)
                EditorField(label = "Rate ($)", value = rateText, onValueChange = { rateText = it }, keyboardType = KeyboardType.Decimal)
                EditorField(label = "Procedure Code (optional)", value = code, onValueChange = { code = it })
            }
        },
        confirmButton = {
            val hours = hoursText.toDoubleOrNull()
            val rateCents = rateText.toDoubleOrNull()?.let { (it * 100).toInt() }
            TextButton(
                onClick = { if (hours != null && rateCents != null) onAdd(description, hours, rateCents, code.ifBlank { null }) },
                enabled = description.isNotBlank() && hours != null && rateCents != null,
            ) {
                Text("Add", color = FtdCyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = FtdGray400) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPartDialog(onDismiss: () -> Unit, onAdd: (String, String?, Int, Int, String?) -> Unit) {
    var description by remember { mutableStateOf("") }
    var partNumber by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("1") }
    var priceText by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<String?>(null) }

    val partTypes = listOf("oem" to "OEM", "aftermarket" to "Aftermarket", "remanufactured" to "Reman")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FtdGray700,
        title = { Text("Add Part", color = FtdGray100) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EditorField(label = "Description", value = description, onValueChange = { description = it })
                EditorField(label = "Part Number (optional)", value = partNumber, onValueChange = { partNumber = it })
                EditorField(label = "Quantity", value = qtyText, onValueChange = { qtyText = it }, keyboardType = KeyboardType.Number)
                EditorField(label = "Unit Price ($)", value = priceText, onValueChange = { priceText = it }, keyboardType = KeyboardType.Decimal)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    partTypes.forEach { (value, label) ->
                        FilterChip(
                            selected = selectedType == value,
                            onClick = { selectedType = if (selectedType == value) null else value },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = FtdCardBg,
                                labelColor = FtdGray100,
                                selectedContainerColor = FtdCyan.copy(alpha = 0.2f),
                                selectedLabelColor = FtdCyan,
                            ),
                            border = BorderStroke(1.dp, if (selectedType == value) FtdCyan else FtdBorder),
                        )
                    }
                }
            }
        },
        confirmButton = {
            val qty = qtyText.toIntOrNull()
            val priceCents = priceText.toDoubleOrNull()?.let { (it * 100).toInt() }
            TextButton(
                onClick = { if (qty != null && priceCents != null) onAdd(description, partNumber.ifBlank { null }, qty, priceCents, selectedType) },
                enabled = description.isNotBlank() && qty != null && priceCents != null,
            ) {
                Text("Add", color = FtdCyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = FtdGray400) }
        },
    )
}
