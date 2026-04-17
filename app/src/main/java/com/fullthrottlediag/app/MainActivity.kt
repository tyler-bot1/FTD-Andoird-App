package com.fullthrottlediag.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
import com.fullthrottlediag.app.core.voice.VoiceCallManager
import com.fullthrottlediag.app.core.voice.VoiceCallState
import com.fullthrottlediag.app.feature.auth.AuthViewModel
import com.fullthrottlediag.app.ui.components.FtdBottomNavBar
import com.fullthrottlediag.app.ui.components.FtdGridBackground
import com.fullthrottlediag.app.ui.navigation.FtdNavGraph
import com.fullthrottlediag.app.ui.navigation.NavBadgeViewModel
import com.fullthrottlediag.app.ui.navigation.Screen
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdTheme
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var voiceCallManager: VoiceCallManager

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { FtdApp(voiceCallManager) }
    }
}

@Composable
private fun FtdApp(voiceCallManager: VoiceCallManager) {
    FtdTheme {
        val navController = rememberNavController()
        val authViewModel: AuthViewModel = hiltViewModel()
        val isLoggedIn    by authViewModel.isLoggedIn.collectAsState()
        val authChecked   by authViewModel.authChecked.collectAsState()
        val currentUser   by authViewModel.currentUser.collectAsState()

        val shopFeatures = currentUser?.shopFeatures ?: com.fullthrottlediag.app.core.model.ShopFeatures()

        // After login, land users on their primary product screen:
        //   - Shop-only or Combined: Workflow Board
        //   - Scanner-only: Diagnostic Hub (existing behavior)
        val startDestination = when {
            !isLoggedIn -> Screen.Login.route
            shopFeatures.shop_enabled -> Screen.WorkflowBoard.route
            else -> Screen.DiagnosticHub.route
        }

        // Navigate to login when token is cleared mid-session (or on startup with expired token).
        // current == null means NavHost just composed; null != Login.route → always navigate in that case.
        LaunchedEffect(isLoggedIn, authChecked) {
            if (authChecked && !isLoggedIn) {
                val current = navController.currentBackStackEntry?.destination?.route
                if (current != Screen.Login.route) {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
        }

        val backstackEntry  = navController.currentBackStackEntryAsState()
        val currentRoute    = backstackEntry.value?.destination?.route
        val hideNavRoutes   = setOf(Screen.Login.route)
        val showBottomNav   = currentRoute != null && currentRoute !in hideNavRoutes

        val activity = LocalContext.current as ComponentActivity
        val navBadgeViewModel: NavBadgeViewModel = hiltViewModel(activity)
        val badgeSessions by navBadgeViewModel.sessions.collectAsState()
        val activeSessionsBadge = badgeSessions.count { it.status != "complete" }

        // Track screen transitions for telemetry context
        LaunchedEffect(currentRoute) {
            val screen = currentRoute ?: "unknown"
            FtdTelemetry.currentScreen = screen
            Timber.tag("Nav").i("screen=$screen")
        }

        val hideFabRoutes = setOf(
            Screen.Login.route,
            Screen.LeroyChat.route,
            Screen.Leroy.route,
        )
        val showFab = currentRoute != null && currentRoute !in hideFabRoutes && isLoggedIn

        val voiceState by voiceCallManager.state.collectAsState()
        val voiceDuration by voiceCallManager.callDurationSec.collectAsState()
        val voiceActive = voiceState != VoiceCallState.IDLE && voiceState != VoiceCallState.ERROR
        val onLeroyChatScreen = currentRoute == Screen.LeroyChat.route

        if (authChecked) {
            FtdGridBackground {
                Scaffold(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    contentColor   = androidx.compose.ui.graphics.Color.White,
                    floatingActionButton = {
                        if (showFab) {
                            FloatingActionButton(
                                onClick = {
                                    navController.navigate(Screen.LeroyChat.noSession()) {
                                        launchSingleTop = true
                                    }
                                },
                                containerColor = FtdCyan,
                                shape = CircleShape,
                                elevation = FloatingActionButtonDefaults.elevation(6.dp),
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_leroy),
                                    contentDescription = "Chat with Leroy",
                                    modifier = Modifier.size(32.dp).clip(CircleShape),
                                )
                            }
                        }
                    },
                    bottomBar = {
                        if (showBottomNav) {
                            FtdBottomNavBar(
                                navController = navController,
                                sessionsTabBadgeCount = activeSessionsBadge,
                                shopFeatures = shopFeatures,
                            )
                        }
                    },
                ) { innerPadding ->
                    Column(modifier = Modifier.padding(innerPadding)) {
                        AnimatedVisibility(
                            visible = voiceActive && !onLeroyChatScreen,
                            enter = expandVertically(),
                            exit = shrinkVertically(),
                        ) {
                            VoiceCallBanner(
                                voiceState = voiceState,
                                durationSec = voiceDuration,
                                onTap = {
                                    navController.navigate(Screen.LeroyChat.noSession()) {
                                        launchSingleTop = true
                                    }
                                },
                                onEnd = { voiceCallManager.endCall() },
                            )
                        }

                        FtdNavGraph(
                            navController    = navController,
                            startDestination = startDestination,
                            modifier         = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceCallBanner(
    voiceState: VoiceCallState,
    durationSec: Int,
    onTap: () -> Unit,
    onEnd: () -> Unit,
) {
    val minutes = durationSec / 60
    val seconds = durationSec % 60
    val timeText = "%d:%02d".format(minutes, seconds)

    val bannerColor = when (voiceState) {
        VoiceCallState.SPEAKING -> FtdCyan
        VoiceCallState.CONNECTING -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bannerColor)
            .clickable(onClick = onTap)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_leroy),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when (voiceState) {
                        VoiceCallState.CONNECTING -> "Connecting..."
                        VoiceCallState.SPEAKING -> "Leroy speaking"
                        else -> "Leroy listening"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = androidx.compose.ui.graphics.Color.White,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                )
            }

            IconButton(
                onClick = onEnd,
                modifier = Modifier.size(28.dp),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.2f),
                ),
            ) {
                Icon(
                    Icons.Filled.CallEnd,
                    contentDescription = "End call",
                    modifier = Modifier.size(16.dp),
                    tint = androidx.compose.ui.graphics.Color.White,
                )
            }
        }
    }
}
