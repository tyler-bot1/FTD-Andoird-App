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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.Customer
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
fun CustomersScreen(
    onOpenCustomer: (Int) -> Unit,
    viewModel: CustomersViewModel = hiltViewModel(),
) {
    TrackScreen("customers")
    val state by viewModel.uiState.collectAsState()
    val query by viewModel.query.collectAsState()
    val createState by viewModel.createState.collectAsState()
    var showCreateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(createState.createdCustomer) {
        val created = createState.createdCustomer
        if (created != null) {
            showCreateDialog = false
            onOpenCustomer(created.id)
            viewModel.consumeCreated()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Customers", fontWeight = FontWeight.Bold, color = FtdGray100)
                        Text("Shop CRM", fontSize = 12.sp, color = FtdGray400)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = FtdCyan,
                contentColor = FtdGray950,
            ) { Icon(Icons.Default.PersonAdd, contentDescription = "New customer") }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            SearchBar(
                query = query,
                onQueryChange = viewModel::onQueryChanged,
                onClear = { viewModel.onQueryChanged("") },
            )
            Spacer(Modifier.height(12.dp))
            when (val s = state) {
                CustomersUiState.Loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = FtdCyan)
                }
                is CustomersUiState.Error -> Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(s.message, color = FtdError)
                }
                is CustomersUiState.Loaded -> CustomerList(
                    customers = s.customers,
                    onOpenCustomer = onOpenCustomer,
                )
            }
        }

        if (showCreateDialog) {
            NewCustomerDialog(
                isSubmitting = createState.isSubmitting,
                error = createState.error,
                onCancel = {
                    showCreateDialog = false
                    viewModel.consumeCreated()
                },
                onCreate = { first, last, phone, email ->
                    viewModel.createCustomer(first, last, phone, email)
                },
            )
        }
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text("Search by name, phone, email…", color = FtdGray400) },
        leadingIcon = { Icon(Icons.Default.Search, null, tint = FtdCyan) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = FtdGray400)
                }
            }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = FtdCyan,
            unfocusedBorderColor = FtdBorder,
            focusedTextColor = FtdGray100,
            unfocusedTextColor = FtdGray100,
        ),
    )
}

@Composable
private fun CustomerList(
    customers: List<Customer>,
    onOpenCustomer: (Int) -> Unit,
) {
    if (customers.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Default.Person,
                    contentDescription = null,
                    tint = FtdGray400,
                    modifier = Modifier.size(48.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text("No customers yet", color = FtdGray400)
                Text("Tap + to add one", color = FtdGray400, fontSize = 12.sp)
            }
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(customers, key = { it.id }) { customer ->
            CustomerRow(customer = customer, onClick = { onOpenCustomer(customer.id) })
        }
    }
}

@Composable
private fun CustomerRow(customer: Customer, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(FtdCyan.copy(alpha = 0.15f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    initialsOf(customer),
                    color = FtdCyan,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    customer.displayName,
                    color = FtdGray100,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    customer.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                        Icon(
                            Icons.Default.Phone,
                            null,
                            tint = FtdGray400,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(phone, color = FtdGray400, fontSize = 12.sp, maxLines = 1)
                    }
                    if (!customer.phone.isNullOrBlank() && !customer.email.isNullOrBlank()) {
                        Spacer(Modifier.width(10.dp))
                    }
                    customer.email?.takeIf { it.isNotBlank() }?.let { email ->
                        Icon(
                            Icons.Default.Email,
                            null,
                            tint = FtdGray400,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            email,
                            color = FtdGray400,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            }
        }
    }
}

private fun initialsOf(c: Customer): String {
    val first = c.firstName.firstOrNull()?.uppercase().orEmpty()
    val last = c.lastName?.firstOrNull()?.uppercase().orEmpty()
    return (first + last).ifEmpty { "?" }
}

@Composable
private fun NewCustomerDialog(
    isSubmitting: Boolean,
    error: String?,
    onCancel: () -> Unit,
    onCreate: (first: String, last: String?, phone: String?, email: String?) -> Unit,
) {
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("New customer", color = FtdGray100, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = first,
                    onValueChange = { first = it },
                    label = { Text("First name*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = last,
                    onValueChange = { last = it },
                    label = { Text("Last name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(it, color = FtdError, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(first, last, phone, email) },
                enabled = !isSubmitting && first.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = FtdCyan, contentColor = FtdGray950),
            ) {
                Text(if (isSubmitting) "Saving…" else "Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel", color = FtdGray400) }
        },
        containerColor = FtdGray700,
    )
}
