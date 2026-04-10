package com.fullthrottlediag.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.model.User
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdChartGreen
import com.fullthrottlediag.app.ui.theme.FtdMutedText
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder

@Composable
fun FtdAppTopBar(
    isHome: Boolean,
    showWideQuickNav: Boolean,
    user: User?,
    btState: ObdBluetoothService.BtState,
    onNavigateHome: () -> Unit,
    onBackToHome: () -> Unit,
    onNavigateLive: () -> Unit,
    onNavigateSessions: () -> Unit,
    onNavigateDtc: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateAdmin: () -> Unit,
    onLogout: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), shadowElevation = 0.dp) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!isHome) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onBackToHome)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = FtdMutedText, modifier = Modifier.size(20.dp))
                        Text("Home", style = MaterialTheme.typography.bodyMedium, color = FtdMutedText)
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onNavigateHome)
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Analytics, contentDescription = null, tint = FtdAmber, modifier = Modifier.size(22.dp))
                    Text(
                        "FullThrottleDiag™",
                        style = MaterialTheme.typography.titleMedium.copy(letterSpacing = (-0.2).sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (showWideQuickNav) {
                    Row(
                        modifier = Modifier.padding(start = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QuickNavItem("Live Data", onNavigateLive)
                        QuickNavItem("History", onNavigateSessions)
                        QuickNavItem("DTC Lookup", onNavigateDtc)
                        QuickNavItem("Settings", onNavigateSettings)
                        QuickNavItem("Admin", onNavigateAdmin)
                    }
                }

                Spacer(Modifier.weight(1f))

                val connected = btState == ObdBluetoothService.BtState.Connected
                if (connected) {
                    Surface(
                        modifier = Modifier.clickable(onClick = onNavigateLive),
                        shape = RoundedCornerShape(50),
                        color = FtdChartGreen.copy(alpha = 0.12f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, FtdChartGreen.copy(alpha = 0.4f)),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(FtdChartGreen),
                            )
                            Text("OBD", style = MaterialTheme.typography.labelSmall, color = FtdChartGreen)
                        }
                    }
                }

                user?.let { u ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            if (u.isSuperAdmin) Icons.Filled.Shield else Icons.Filled.Person,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (u.isSuperAdmin) FtdAmber else FtdMutedText,
                        )
                        Text(
                            u.displayName ?: u.username,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 120.dp),
                        )
                        if (u.isSuperAdmin) {
                            Text("ADMIN", style = MaterialTheme.typography.labelSmall, color = FtdMutedText, fontSize = 8.sp)
                        }
                    }
                }

                IconButton(onClick = onNavigateSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = FtdMutedText)
                }
                if (user != null) {
                    IconButton(onClick = onLogout) {
                        Icon(Icons.Filled.Logout, contentDescription = "Sign out", tint = FtdMutedText)
                    }
                }
            }
            HorizontalDivider(color = FtdNavyBorder, thickness = 1.dp)
        }
    }
}

@Composable
private fun QuickNavItem(label: String, onClick: () -> Unit) {
    Text(
        label,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        style = MaterialTheme.typography.labelMedium,
        color = FtdMutedText,
    )
}
