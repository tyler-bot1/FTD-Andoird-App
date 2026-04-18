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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.Invoice
import com.fullthrottlediag.app.core.model.InvoiceStatus
import com.fullthrottlediag.app.core.model.LaborLine
import com.fullthrottlediag.app.core.model.PartLine
import com.fullthrottlediag.app.core.model.PaymentMethod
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
fun InvoiceScreen(
    repairOrderId: Int,
    invoiceId: Int? = null,
    onBack: () -> Unit,
    viewModel: InvoiceViewModel = hiltViewModel(),
) {
    TrackScreen("invoice")
    LaunchedEffect(repairOrderId, invoiceId) {
        if (invoiceId != null) viewModel.loadInvoice(invoiceId)
        else viewModel.createInvoice(repairOrderId)
    }

    val state by viewModel.uiState.collectAsState()
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showVoidConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    val title = when (val s = state) {
                        is InvoiceUiState.Loaded -> "Invoice #${s.invoice.invoiceNumber}"
                        else -> "Invoice"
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
                is InvoiceUiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FtdCyan)
                    }
                }
                is InvoiceUiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(s.message, color = FtdError)
                    }
                }
                is InvoiceUiState.Loaded -> {
                    InvoiceContent(
                        invoice = s.invoice,
                        isProcessing = s.isProcessing,
                        onFinalize = { viewModel.finalizeInvoice() },
                        onRecordPayment = { showPaymentDialog = true },
                        onVoid = { showVoidConfirm = true },
                    )
                }
            }
        }
    }

    if (showPaymentDialog) {
        PaymentDialog(
            onDismiss = { showPaymentDialog = false },
            onConfirm = { method, ref ->
                showPaymentDialog = false
                viewModel.recordPayment(method, ref.takeIf { it.isNotBlank() })
            },
        )
    }

    if (showVoidConfirm) {
        AlertDialog(
            onDismissRequest = { showVoidConfirm = false },
            title = { Text("Void Invoice", color = FtdGray100) },
            text = { Text("This action cannot be undone. Are you sure?", color = FtdGray400) },
            confirmButton = {
                TextButton(onClick = {
                    showVoidConfirm = false
                    viewModel.voidInvoice()
                }) {
                    Text("Void", color = FtdError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoidConfirm = false }) {
                    Text("Cancel", color = FtdGray400)
                }
            },
            containerColor = FtdGray700,
        )
    }
}

@Composable
private fun InvoiceContent(
    invoice: Invoice,
    isProcessing: Boolean,
    onFinalize: () -> Unit,
    onRecordPayment: () -> Unit,
    onVoid: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { InvoiceStatusBadge(invoice.status) }

        if (invoice.laborLines.isNotEmpty()) {
            item {
                Text("Labor", color = FtdGray100, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            items(invoice.laborLines) { line -> LaborLineRow(line) }
        }

        if (invoice.partLines.isNotEmpty()) {
            item {
                Text("Parts", color = FtdGray100, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            items(invoice.partLines) { line -> PartLineRow(line) }
        }

        item { TotalsCard(invoice) }

        if (invoice.status == InvoiceStatus.PAID) {
            item { PaymentInfoCard(invoice) }
        }

        item {
            ActionButtons(
                status = invoice.status,
                isProcessing = isProcessing,
                onFinalize = onFinalize,
                onRecordPayment = onRecordPayment,
                onVoid = onVoid,
            )
        }
    }
}

@Composable
private fun InvoiceStatusBadge(status: String) {
    val (color, label) = when (status) {
        InvoiceStatus.DRAFT -> FtdGray400 to "Draft"
        InvoiceStatus.FINALIZED -> FtdCyan to "Finalized"
        InvoiceStatus.PAID -> FtdSuccess to "Paid"
        InvoiceStatus.VOID -> FtdError to "Void"
        else -> FtdGray400 to InvoiceStatus.displayName(status)
    }
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(label.uppercase(), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LaborLineRow(line: LaborLine) {
    val totalCents = (line.hours * line.rateCents).toInt()
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(line.description, color = FtdGray100, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Row {
                Text("${line.hours}h × ${formatCents(line.rateCents)}", color = FtdGray400, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text(formatCents(totalCents), color = FtdGray100, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PartLineRow(line: PartLine) {
    val totalCents = line.quantity * line.unitPriceCents
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(line.description, color = FtdGray100, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Row {
                val qtyLabel = if (line.quantity > 1) "${line.quantity} × ${formatCents(line.unitPriceCents)}" else formatCents(line.unitPriceCents)
                Text(qtyLabel, color = FtdGray400, fontSize = 12.sp)
                line.partNumber?.let { pn ->
                    Spacer(Modifier.width(8.dp))
                    Text("#$pn", color = FtdGray400, fontSize = 11.sp)
                }
                Spacer(Modifier.weight(1f))
                Text(formatCents(totalCents), color = FtdGray100, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            line.searchUrl?.takeIf { it.isNotBlank() }?.let { url ->
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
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
                        Text("Find this part on RockAuto", color = FtdCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
private fun TotalsCard(invoice: Invoice) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            TotalRow("Subtotal", invoice.subtotalCents)
            if (invoice.shopSupplyFeeCents > 0) {
                TotalRow("Shop Supplies", invoice.shopSupplyFeeCents)
            }
            if (invoice.discountCents > 0) {
                TotalRow("Discount", -invoice.discountCents, valueColor = FtdSuccess)
            }
            TotalRow("Tax", invoice.taxCents)
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = FtdBorder)
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("Total", color = FtdGray100, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.weight(1f))
                Text(formatCents(invoice.totalCents), color = FtdCyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun TotalRow(label: String, cents: Int, valueColor: Color = FtdGray100) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    ) {
        Text(label, color = FtdGray400, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Text(formatCents(cents), color = valueColor, fontSize = 13.sp)
    }
}

@Composable
private fun PaymentInfoCard(invoice: Invoice) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdSuccess.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Payment Received", color = FtdSuccess, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            invoice.paymentMethod?.let {
                Row {
                    Text("Method", color = FtdGray400, fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    Text(PaymentMethod.displayName(it), color = FtdGray100, fontSize = 13.sp)
                }
            }
            invoice.paymentReference?.let { ref ->
                Row {
                    Text("Reference", color = FtdGray400, fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    Text(ref, color = FtdGray100, fontSize = 13.sp)
                }
            }
            invoice.paidAt?.let { date ->
                Row {
                    Text("Paid", color = FtdGray400, fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    Text(date, color = FtdGray100, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun ActionButtons(
    status: String,
    isProcessing: Boolean,
    onFinalize: () -> Unit,
    onRecordPayment: () -> Unit,
    onVoid: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (status) {
            InvoiceStatus.DRAFT -> {
                Button(
                    onClick = onFinalize,
                    enabled = !isProcessing,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = FtdCyan, contentColor = FtdGray950),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    if (isProcessing) CircularProgressIndicator(
                        modifier = Modifier.height(18.dp).width(18.dp),
                        color = FtdGray950,
                        strokeWidth = 2.dp,
                    )
                    else Text("Finalize Invoice", fontWeight = FontWeight.Bold)
                }
            }
            InvoiceStatus.FINALIZED -> {
                Button(
                    onClick = onRecordPayment,
                    enabled = !isProcessing,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = FtdSuccess, contentColor = FtdGray950),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    if (isProcessing) CircularProgressIndicator(
                        modifier = Modifier.height(18.dp).width(18.dp),
                        color = FtdGray950,
                        strokeWidth = 2.dp,
                    )
                    else Text("Record Payment", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (status == InvoiceStatus.DRAFT || status == InvoiceStatus.FINALIZED) {
            TextButton(
                onClick = onVoid,
                enabled = !isProcessing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Void Invoice", color = if (isProcessing) FtdGray400 else FtdError, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun PaymentDialog(
    onDismiss: () -> Unit,
    onConfirm: (method: String, reference: String) -> Unit,
) {
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var reference by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Payment", color = FtdGray100) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Payment Method", color = FtdGray400, fontSize = 12.sp)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PaymentMethod.all.forEach { method ->
                        val isSelected = method == selectedMethod
                        val bg = if (isSelected) FtdCyan.copy(alpha = 0.15f) else Color.Transparent
                        val border = if (isSelected) FtdCyan else FtdBorder
                        Card(
                            onClick = { selectedMethod = method },
                            colors = CardDefaults.cardColors(containerColor = bg),
                            border = BorderStroke(1.dp, border),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(
                                    PaymentMethod.displayName(method),
                                    color = if (isSelected) FtdCyan else FtdGray100,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("Reference (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = FtdGray100,
                        unfocusedTextColor = FtdGray100,
                        focusedBorderColor = FtdCyan,
                        unfocusedBorderColor = FtdBorder,
                        focusedLabelColor = FtdCyan,
                        unfocusedLabelColor = FtdGray400,
                        cursorColor = FtdCyan,
                    ),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedMethod, reference) },
                colors = ButtonDefaults.buttonColors(containerColor = FtdSuccess, contentColor = FtdGray950),
            ) {
                Text("Confirm Payment", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = FtdGray400)
            }
        },
        containerColor = FtdGray700,
    )
}

private fun formatCents(cents: Int): String {
    val negative = cents < 0
    val abs = kotlin.math.abs(cents)
    val formatted = "$${abs / 100}.${"%02d".format(abs % 100)}"
    return if (negative) "-$formatted" else formatted
}
