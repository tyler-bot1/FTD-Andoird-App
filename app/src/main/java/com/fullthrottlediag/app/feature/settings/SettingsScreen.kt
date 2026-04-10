package com.fullthrottlediag.app.feature.settings

import android.os.Build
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard
import com.fullthrottlediag.app.ui.theme.FtdNavyElevated

private data class AdapterCatalogEntry(
    val brand: String,
    val model: String,
    val protocol: String,
    val connection: String,
    val tier: String,
    val notes: String,
)

private val ADAPTER_CATALOG = listOf(
    AdapterCatalogEntry("XTOOL", "Anyscan A30M V2.0", "All OBD-II protocols", "Bluetooth", "Flagship", "Full bi-directional control, ABS/SRS/EPB coverage"),
    AdapterCatalogEntry("OBDLink", "MX+", "OBD-II + MS-CAN", "Bluetooth 4.0", "Consumer Pro", "Fastest ELM327-compatible adapter, iOS/Android"),
    AdapterCatalogEntry("BlueDriver", "Pro", "CAN/ISO/VPW/PWM", "Bluetooth", "Consumer", "Freeze frame + enhanced codes on select makes"),
    AdapterCatalogEntry("Autel", "MaxiAP AP200", "CAN/K-Line/OBD-II", "Bluetooth", "Pro Android", "Full system scan, active tests, TPMS reset"),
    AdapterCatalogEntry("Launch", "aiOBD / ThinkDiag", "CAN/K-Line", "Bluetooth", "Pro Android", "Cloud diagnostics, remote expert assist"),
    AdapterCatalogEntry("Snap-on", "Zeus Android", "Proprietary + OBD", "Bluetooth", "Pro Android", "OEM-level bi-directional control"),
    AdapterCatalogEntry("Alltech", "AT300", "OBD-II CAN", "Bluetooth", "Pro Android", "Supports enhanced PIDs on most OBDII vehicles"),
    AdapterCatalogEntry("Generic", "ELM327 v2.2+", "ISO15765 CAN", "Bluetooth SPP", "Consumer", "Use with FTD native BT connection. Ensure v2.2+"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onLogout: () -> Unit,
    onOpenTerms: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val user by viewModel.currentUser.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            "Settings",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        LazyColumn(
            modifier       = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Account section
            item {
                user?.let {
                    SettingsSection(title = "Account", icon = Icons.Filled.Person) {
                        SettingsRow("Username", it.username)
                        if (!it.displayName.isNullOrBlank()) SettingsRow("Display Name", it.displayName)
                        SettingsRow("Role", it.role.replace("_", " ").replaceFirstChar { c -> c.uppercase() })
                        if (it.shopName != null) SettingsRow("Shop", it.shopName)
                    }
                }
            }

            // OBD Adapter catalog
            item {
                SettingsSection(title = "Supported OBD Adapters", icon = Icons.Filled.Bluetooth) {
                    ADAPTER_CATALOG.groupBy { it.tier }.forEach { (tier, entries) ->
                        Text(
                            tier.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = FtdAmber,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp,
                            ),
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                        )
                        entries.forEach { adapter ->
                            AdapterRow(adapter)
                        }
                    }
                }
            }

            // Device info
            item {
                SettingsSection(title = "Device Info", icon = Icons.Filled.Info) {
                    SettingsRow("Android", "API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
                    SettingsRow("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
                    SettingsRow("App Version", BuildConfig.VERSION_NAME)
                    SettingsRow("Build", if (BuildConfig.DEBUG) "Debug" else "Release")
                    SettingsRow("API Endpoint", BuildConfig.API_BASE_URL.removePrefix("https://").removeSuffix("/api"))
                }
            }

            // Connection info
            item {
                SettingsSection(title = "Bluetooth OBD Connection", icon = Icons.Filled.BluetoothConnected) {
                    Text(
                        "FTD connects directly to your ELM327 OBD-II adapter over Bluetooth SPP (Serial Port Profile). " +
                        "No intermediate server — raw socket to the adapter at up to 10 Hz.\n\n" +
                        "Ensure your adapter is paired in Android Bluetooth settings before connecting.",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    )
                }
            }

            item {
                SettingsSection(title = "Legal", icon = Icons.Filled.VerifiedUser) {
                    TextButton(onClick = onOpenTerms) {
                        Text("Terms of Service", color = FtdAmber, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "Feedback: email support@fullthrottlediag.com or contact your shop admin.",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    )
                }
            }

            // Sign out
            item {
                Button(
                    onClick  = { viewModel.logout(onLogout) },
                    colors   = ButtonDefaults.buttonColors(containerColor = FtdError),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Filled.Logout, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Sign Out", fontWeight = FontWeight.SemiBold)
                }
            }

            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape    = RoundedCornerShape(12.dp),
        border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, tint = FtdAmber, modifier = Modifier.size(18.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp),
                )
            }
            HorizontalDivider(color = FtdNavyBorder, modifier = Modifier.padding(vertical = 4.dp))
            content()
        }
    }
}

@Composable
private fun SettingsRow(label: String, value: String) {
    Row(
        modifier              = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment     = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant), modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
    }
}

@Composable
private fun AdapterRow(adapter: AdapterCatalogEntry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(FtdNavyElevated)
            .border(1.dp, FtdNavyBorder, RoundedCornerShape(8.dp))
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("${adapter.brand} ${adapter.model}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(FtdAmber.copy(alpha = 0.12f))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(adapter.connection, style = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontSize = 9.sp))
            }
        }
        Text(adapter.protocol, style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
        Text(adapter.notes, style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 15.sp))
    }
    Spacer(Modifier.height(4.dp))
}
