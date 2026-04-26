package com.fullthrottlediag.app.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray800
import com.fullthrottlediag.app.ui.theme.FtdGray900
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdOrange

/** Public override URL is left intentionally hard-coded; the dev tablet build
 *  hits the same Railway dev host the web dashboard runs on. Keep in sync with
 *  docs/identity-contract.md §6. */
private const val WEB_DASHBOARD_URL =
    "https://full-throttle-diag-app1-dev.up.railway.app/app/overview"

/**
 * Shown after a successful login when the authenticated user has
 * [com.fullthrottlediag.app.core.model.User.isSubscriptionAdmin] = true.
 *
 * The tablet app is shop-scoped (every shop-only screen is gated through
 * [com.fullthrottlediag.app.ui.navigation.ShopFeatureGate]) and a
 * subscription_admin has `shopId = null`, so dropping them on the dashboard
 * would silently strip most controls. Instead we acknowledge the login and
 * redirect them to the web role center.
 */
@Composable
fun SubscriptionAdminBlockScreen(
    onOpenWebDashboard: (url: String) -> Unit = {},
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val user by viewModel.currentUser.collectAsState()
    val uriHandler = LocalUriHandler.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(FtdGray950, FtdGray900))
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    color = FtdCardBg,
                    shape = RoundedCornerShape(20.dp),
                )
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = FtdAmber,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = "You're signed in as a subscription admin",
                color = FtdGray100,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            user?.displayName?.takeIf { it.isNotBlank() }?.let { name ->
                Text(
                    text = name,
                    color = FtdGray400,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                text = "This tablet app is for shop floor work — scanner sessions, repair orders, and Leroy diagnostics. Subscription admins manage shops, shop admins, and analytics from the web dashboard instead.",
                color = FtdGray400,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    onOpenWebDashboard(WEB_DASHBOARD_URL)
                    runCatching { uriHandler.openUri(WEB_DASHBOARD_URL) }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FtdOrange,
                    contentColor = FtdGray950,
                ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Filled.OpenInBrowser, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text(
                    "Open web dashboard",
                    fontWeight = FontWeight.SemiBold,
                )
            }
            OutlinedButton(
                onClick = { viewModel.logout() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, FtdBorder),
            ) {
                Icon(Icons.Filled.Logout, contentDescription = null, tint = FtdGray100)
                Spacer(Modifier.size(8.dp))
                Text("Log out", color = FtdGray100)
            }
            Text(
                text = "If you need shop floor access on this tablet, ask your subscription admin to create a shop_admin or technician account for you.",
                color = FtdGray800,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
