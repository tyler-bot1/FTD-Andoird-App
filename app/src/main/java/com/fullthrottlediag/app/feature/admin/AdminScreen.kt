package com.fullthrottlediag.app.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.AccessLogEntry
import com.fullthrottlediag.app.core.model.AdminEvent
import com.fullthrottlediag.app.core.model.AdminMetrics
import com.fullthrottlediag.app.core.model.AdminShop
import com.fullthrottlediag.app.core.model.AdminUser
import com.fullthrottlediag.app.core.model.DeviceTelemetryRow
import com.fullthrottlediag.app.core.model.GoogleAllowlistEntry
import com.fullthrottlediag.app.core.model.RegisteredDevice
import com.fullthrottlediag.app.feature.auth.AuthViewModel
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdChartGreen
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard
import com.fullthrottlediag.app.ui.theme.FtdNavyElevated

private val TABS = listOf(
    "Overview", "Users", "Allowlist", "Devices", "Telemetry", "Shops", "Metrics", "Sessions", "Events", "Logs", "Audit",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    onBack: () -> Unit,
    viewModel: AdminViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel(),
) {
    val user by authViewModel.currentUser.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    val isLoading by viewModel.isLoading.collectAsState()
    val metrics by viewModel.metrics.collectAsState()
    val users by viewModel.users.collectAsState()
    val allowlist by viewModel.allowlist.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val shops by viewModel.shops.collectAsState()
    val telemetry by viewModel.telemetry.collectAsState()
    val events by viewModel.events.collectAsState()
    val auditLogs by viewModel.auditLogs.collectAsState()
    val accessLogs by viewModel.accessLogs.collectAsState()
    val sessions by viewModel.adminSessions.collectAsState()
    val sessionTotal by viewModel.adminSessionTotal.collectAsState()
    val sessionOffset by viewModel.sessionOffset.collectAsState()
    val error by viewModel.error.collectAsState()

    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            0 -> viewModel.loadMetrics()
            1 -> viewModel.loadUsers()
            2 -> viewModel.loadAllowlist()
            3 -> viewModel.loadDevices()
            4 -> viewModel.loadTelemetry()
            5 -> viewModel.loadShops()
            6 -> viewModel.loadMetrics()
            7 -> {
                viewModel.loadShops()
                viewModel.loadAdminSessions()
            }
            8 -> viewModel.loadEvents()
            9 -> viewModel.loadAccessLogs()
            10 -> viewModel.loadAuditLogs()
        }
    }

    if (user?.isSuperAdmin != true) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Access Denied", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Text(
                    "You must be a super_admin to view this page.",
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
                OutlinedButton(onClick = onBack) { Text("Back") }
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Icon(Icons.Filled.AdminPanelSettings, null, tint = FtdAmber, modifier = Modifier.size(22.dp))
            Text(
                "Admin Console",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Column(modifier = Modifier.fillMaxSize()) {
            error?.let {
                Row(
                    modifier = Modifier.fillMaxWidth().background(FtdError.copy(alpha = 0.1f)).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(it, style = MaterialTheme.typography.bodySmall.copy(color = FtdError))
                }
            }

            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor   = MaterialTheme.colorScheme.background,
                edgePadding      = 0.dp,
            ) {
                TABS.forEachIndexed { i, title ->
                    Tab(
                        selected = selectedTab == i,
                        onClick  = { selectedTab = i },
                        text = {
                            Text(
                                title,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selectedTab == i) FtdAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FtdAmber)
                }
            } else {
                when (selectedTab) {
                    0 -> OverviewTab(metrics)
                    1 -> UsersTab(users, viewModel)
                    2 -> AllowlistTab(allowlist, viewModel)
                    3 -> DevicesTab(devices, viewModel)
                    4 -> TelemetryTab(telemetry)
                    5 -> ShopsTab(shops)
                    6 -> MetricsTab(metrics)
                    7 -> AdminSessionsTab(sessions, sessionTotal, sessionOffset, shops, viewModel)
                    8 -> EventsTab(events)
                    9 -> AccessLogsTab(accessLogs)
                    10 -> AuditTab(auditLogs)
                }
            }
        }
    }
}

@Composable
private fun OverviewTab(metrics: AdminMetrics?) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            if (metrics == null) {
                Text("Loading metrics…", style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                return@item
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCard("Sessions Today", "${metrics.sessionsToday}", FtdAmber, Modifier.weight(1f))
                    MetricCard("AI Calls Today", "${metrics.aiCallsToday}", FtdChartGreen, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCard(
                        "Avg AI Latency",
                        if (metrics.avgAiLatencyMs != null) "${metrics.avgAiLatencyMs!!.toInt()} ms" else "—",
                        FtdInfo,
                        Modifier.weight(1f),
                    )
                    MetricCard("Total Sessions", "${metrics.totalSessions}", FtdAmber, Modifier.weight(1f))
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun MetricCard(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = FtdNavyCard), shape = RoundedCornerShape(10.dp), border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall.copy(color = color, fontWeight = FontWeight.Bold))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UsersTab(users: List<AdminUser>, viewModel: AdminViewModel) {
    var showCreate by remember { mutableStateOf(false) }
    var newUsername by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var newDisplay  by remember { mutableStateOf("") }
    var newRole     by remember { mutableStateOf("technician") }
    var roleExpanded by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${users.size} Users", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                Button(onClick = { showCreate = !showCreate }, colors = ButtonDefaults.buttonColors(containerColor = FtdAmber)) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add User")
                }
            }
        }

        if (showCreate) {
            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = FtdNavyCard), shape = RoundedCornerShape(10.dp), border = androidx.compose.foundation.BorderStroke(1.dp, FtdAmber.copy(alpha = 0.4f))) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("New User", style = MaterialTheme.typography.labelMedium.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold))
                        AdminTextField("Username", newUsername, { newUsername = it })
                        AdminTextField("Password", newPassword, { newPassword = it }, isPassword = true)
                        AdminTextField("Display Name", newDisplay, { newDisplay = it })

                        ExposedDropdownMenuBox(expanded = roleExpanded, onExpandedChange = { roleExpanded = it }) {
                            OutlinedTextField(
                                value         = newRole,
                                onValueChange = {},
                                readOnly      = true,
                                label         = { Text("Role") },
                                trailingIcon  = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = roleExpanded) },
                                modifier      = Modifier.fillMaxWidth().menuAnchor(),
                                colors        = adminTextFieldColors(),
                                shape         = RoundedCornerShape(8.dp),
                            )
                            ExposedDropdownMenu(expanded = roleExpanded, onDismissRequest = { roleExpanded = false }) {
                                listOf("technician", "shop_admin", "super_admin").forEach { role ->
                                    DropdownMenuItem(text = { Text(role) }, onClick = { newRole = role; roleExpanded = false })
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick  = {
                                    viewModel.createUser(newUsername, newPassword, newDisplay, newRole)
                                    showCreate = false
                                    newUsername = ""; newPassword = ""; newDisplay = ""; newRole = "technician"
                                },
                                enabled  = newUsername.isNotBlank() && newPassword.isNotBlank(),
                                modifier = Modifier.weight(1f),
                                colors   = ButtonDefaults.buttonColors(containerColor = FtdAmber),
                            ) { Text("Create") }
                            OutlinedButton(onClick = { showCreate = false }, modifier = Modifier.weight(1f)) { Text("Cancel") }
                        }
                    }
                }
            }
        }

        items(users) { user ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = FtdNavyCard), shape = RoundedCornerShape(8.dp), border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Group, null, tint = FtdAmber, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(user.displayName ?: user.username, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text("@${user.username} · ${user.role.replace("_", " ")}", style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                    }
                    IconButton(onClick = { viewModel.deleteUser(user.id) }) {
                        Icon(Icons.Filled.Delete, "Delete", tint = FtdError.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun AllowlistTab(allowlist: List<GoogleAllowlistEntry>, viewModel: AdminViewModel) {
    var newEmail by remember { mutableStateOf("") }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Google OAuth Allowlist", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.height(4.dp))
            Text("Only emails on this list can sign in with Google.", style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value         = newEmail,
                    onValueChange = { newEmail = it },
                    label         = { Text("Email address") },
                    singleLine    = true,
                    modifier      = Modifier.weight(1f),
                    colors        = adminTextFieldColors(),
                    shape         = RoundedCornerShape(8.dp),
                )
                Button(
                    onClick  = { if (newEmail.isNotBlank()) { viewModel.addToAllowlist(newEmail); newEmail = "" } },
                    colors   = ButtonDefaults.buttonColors(containerColor = FtdAmber),
                    modifier = Modifier.height(56.dp),
                ) { Text("Add") }
            }
        }
        items(allowlist) { entry ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = FtdNavyCard), shape = RoundedCornerShape(8.dp), border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Email, null, tint = FtdInfo, modifier = Modifier.size(18.dp))
                    Text(entry.email, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { viewModel.removeFromAllowlist(entry.id) }) {
                        Icon(Icons.Filled.Delete, "Remove", tint = FtdError.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun DevicesTab(devices: List<RegisteredDevice>, viewModel: AdminViewModel) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("${devices.size} Registered Devices", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)) }
        items(devices) { device ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = FtdNavyCard), shape = RoundedCornerShape(8.dp), border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Devices, null, tint = FtdAmber, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(device.deviceName ?: "Unknown Device", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                        Text("${device.platform ?: "Unknown"} · User #${device.userId}", style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                        device.registeredAt?.let { Text(it.take(10), style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)) }
                    }
                    IconButton(onClick = { viewModel.revokeDevice(device.id) }) {
                        Icon(Icons.Filled.Lock, "Revoke", tint = FtdError.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminSessionsTab(
    sessions: List<com.fullthrottlediag.app.core.model.DiagnosticSession>,
    total: Int,
    offset: Int,
    shops: List<AdminShop>,
    viewModel: AdminViewModel,
) {
    val shopFilter by viewModel.sessionShopFilter.collectAsState()
    var shopMenu by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ExposedDropdownMenuBox(expanded = shopMenu, onExpandedChange = { shopMenu = it }) {
                    OutlinedTextField(
                        value = shops.find { it.id == shopFilter }?.name ?: "All Shops",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Shop") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = shopMenu) },
                        modifier = Modifier.width(200.dp).menuAnchor(),
                        colors = adminTextFieldColors(),
                    )
                    ExposedDropdownMenu(expanded = shopMenu, onDismissRequest = { shopMenu = false }) {
                        DropdownMenuItem(text = { Text("All Shops") }, onClick = { viewModel.setSessionShopFilter(null); shopMenu = false })
                        shops.forEach { s ->
                            DropdownMenuItem(text = { Text(s.name) }, onClick = { viewModel.setSessionShopFilter(s.id); shopMenu = false })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { viewModel.adminSessionsPrevPage() }, enabled = offset > 0) { Text("Prev") }
                    Text(
                        "${offset + 1}–${offset + sessions.size} of $total",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    )
                    OutlinedButton(
                        onClick = { viewModel.adminSessionsNextPage() },
                        enabled = offset + sessions.size < total,
                    ) { Text("Next") }
                }
            }
        }
        items(sessions) { s ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = FtdNavyCard), shape = RoundedCornerShape(8.dp), border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(s.title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                    Text("${s.vehicleYear} ${s.vehicleMake} ${s.vehicleModel} · #${s.id}", style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                    Text(s.status.uppercase(), style = MaterialTheme.typography.labelSmall.copy(color = if (s.status == "active") FtdChartGreen else FtdAmber))
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun TelemetryTab(rows: List<DeviceTelemetryRow>) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(
                "Recent device telemetry samples (web + native).",
                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            )
            Spacer(Modifier.height(8.dp))
        }
        items(rows) { r ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = FtdNavyCard),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("#${r.id} · ${r.platform ?: "—"}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(r.userAgent ?: "—", style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant), maxLines = 2)
                    Text(
                        "${r.screenWidth}×${r.screenHeight} · ${r.collectedAt?.take(19) ?: "—"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun ShopsTab(shops: List<AdminShop>) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(shops) { s ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = FtdNavyCard),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
            ) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(s.name, fontWeight = FontWeight.SemiBold)
                        Text(s.slug ?: "—", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Users: ${s.userCount}", style = MaterialTheme.typography.labelSmall)
                        Text("Sessions: ${s.sessionCount}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun MetricsTab(metrics: AdminMetrics?) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            if (metrics == null) {
                Text("Loading…")
                return@item
            }
            Text("Sessions per Day", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            metrics.sessionsPerDay.forEach { d ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(d.day ?: "—", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                    Text("${d.count}", fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = FtdNavyBorder)
            }
            Spacer(Modifier.height(16.dp))
            Text("AI Calls per Day", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            metrics.aiCallsPerDay.forEach { d ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(d.day ?: "—", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                    Text("${d.count}", fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = FtdNavyBorder)
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun AccessLogsTab(logs: List<AccessLogEntry>) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { Text("Access / login attempts", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)) }
        items(logs) { log ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(FtdNavyCard)
                    .border(1.dp, FtdNavyBorder, RoundedCornerShape(6.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(log.username ?: "—", style = MaterialTheme.typography.labelMedium)
                    Text(log.ip, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant))
                }
                Text(
                    if (log.success == true) "OK" else "FAIL",
                    color = if (log.success == true) FtdChartGreen else FtdError,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun EventsTab(events: List<AdminEvent>) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { Text("Recent Events", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)) }
        items(events) { event ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(FtdNavyCard).border(1.dp, FtdNavyBorder, RoundedCornerShape(6.dp)).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Event, null, tint = FtdInfo, modifier = Modifier.size(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(event.eventType ?: "event", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    event.createdAt?.let { Text(it.take(19).replace("T", " "), style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)) }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun AuditTab(logs: List<com.fullthrottlediag.app.core.model.AuditLog>) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { Text("Audit Trail", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)) }
        items(logs) { log ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(FtdNavyCard).border(1.dp, FtdNavyBorder, RoundedCornerShape(6.dp)).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Shield, null, tint = FtdAmber, modifier = Modifier.size(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(log.action ?: "action", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    Text("User #${log.userId} · ${log.ipAddress ?: "unknown ip"}", style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                    log.createdAt?.let { Text(it.take(19).replace("T", " "), style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)) }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun AdminTextField(label: String, value: String, onValue: (String) -> Unit, isPassword: Boolean = false) {
    OutlinedTextField(
        value         = value,
        onValueChange = onValue,
        label         = { Text(label) },
        singleLine    = true,
        modifier      = Modifier.fillMaxWidth(),
        visualTransformation = if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = if (isPassword) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
        colors        = adminTextFieldColors(),
        shape         = RoundedCornerShape(8.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun adminTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor      = FtdAmber,
    unfocusedBorderColor    = FtdNavyBorder,
    focusedContainerColor   = FtdNavyElevated,
    unfocusedContainerColor = FtdNavyElevated,
    focusedLabelColor       = FtdAmber,
)
