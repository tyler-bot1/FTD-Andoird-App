package com.fullthrottlediag.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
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

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { FtdApp() }
    }
}

@Composable
private fun FtdApp() {
    FtdTheme {
        val navController = rememberNavController()
        val authViewModel: AuthViewModel = hiltViewModel()
        val isLoggedIn    by authViewModel.isLoggedIn.collectAsState()
        val authChecked   by authViewModel.authChecked.collectAsState()

        val startDestination = if (isLoggedIn) Screen.DiagnosticHub.route else Screen.Login.route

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
                            )
                        }
                    },
                ) { innerPadding ->
                    FtdNavGraph(
                        navController    = navController,
                        startDestination = startDestination,
                        modifier         = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }
}
