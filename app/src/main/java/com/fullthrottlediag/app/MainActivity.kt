package com.fullthrottlediag.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fullthrottlediag.app.core.bt.BluetoothPermissions
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.util.AgentDebugLog
import com.fullthrottlediag.app.core.util.rememberIsOnline
import com.fullthrottlediag.app.feature.auth.AuthViewModel
import com.fullthrottlediag.app.feature.live.LiveDataViewModel
import com.fullthrottlediag.app.ui.components.FtdBottomNavBar
import com.fullthrottlediag.app.ui.local.BluetoothPermissionActions
import com.fullthrottlediag.app.ui.local.LocalBluetoothPermissionActions
import com.fullthrottlediag.app.ui.navigation.FtdNavGraph
import com.fullthrottlediag.app.ui.navigation.Screen
import com.fullthrottlediag.app.ui.navigation.shouldShowBottomNav
import com.fullthrottlediag.app.ui.shell.FtdAppTopBar
import com.fullthrottlediag.app.ui.shell.FtdBackgroundLayer
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // #region agent log
        AgentDebugLog.log(
            hypothesisId = "H1",
            location = "MainActivity.kt:onCreate",
            message = "activity_started",
            data = mapOf("savedState" to (savedInstanceState != null)),
        )
        // #endregion
        setContent { FtdApp() }
    }
}

@Composable
private fun FtdApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var bluetoothReady by remember {
        mutableStateOf(BluetoothPermissions.canScanAndConnect(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        bluetoothReady = grants.values.all { it } && BluetoothPermissions.canScanAndConnect(context)
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bluetoothReady = BluetoothPermissions.canScanAndConnect(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val btActions = remember(bluetoothReady, permissionLauncher) {
        BluetoothPermissionActions(
            bluetoothReady = bluetoothReady,
            requestPermissions = {
                permissionLauncher.launch(BluetoothPermissions.requiredPermissions)
            },
        )
    }

    CompositionLocalProvider(LocalBluetoothPermissionActions provides btActions) {
        FtdAppContent()
    }
}

@Composable
private fun FtdAppContent() {
    FtdTheme {
        val navController = rememberNavController()
        val authViewModel: AuthViewModel = hiltViewModel()
        val liveVm: LiveDataViewModel = hiltViewModel()
        val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
        val authChecked by authViewModel.authChecked.collectAsState()
        val user by authViewModel.currentUser.collectAsState()
        val btState by liveVm.bluetoothState.collectAsState()
        val lastObdErr by liveVm.lastError.collectAsState()
        val isOnline = rememberIsOnline()

        val startDestination = if (isLoggedIn) Screen.Dashboard.route else Screen.Login.route

        androidx.compose.runtime.LaunchedEffect(isLoggedIn, authChecked) {
            if (authChecked && !isLoggedIn) {
                val current = navController.currentBackStackEntry?.destination?.route
                if (current != null && current != Screen.Login.route) {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
        }

        val backstackEntry = navController.currentBackStackEntryAsState()
        val currentRoute = backstackEntry.value?.destination?.route
        val showBottomNav = shouldShowBottomNav(currentRoute)
        val showShell = authChecked && isLoggedIn && currentRoute != Screen.Login.route
        val config = LocalConfiguration.current
        val showWideQuickNav = config.screenWidthDp >= 900
        val isHome = currentRoute == Screen.Dashboard.route
        val liveConnected = btState == ObdBluetoothService.BtState.Connected

        // #region agent log
        LaunchedEffect(authChecked, isLoggedIn, currentRoute) {
            AgentDebugLog.log(
                hypothesisId = "H2",
                location = "MainActivity.kt:FtdAppContent",
                message = "auth_nav_state",
                data = mapOf(
                    "authChecked" to authChecked,
                    "isLoggedIn" to isLoggedIn,
                    "route" to (currentRoute ?: "null"),
                    "showShell" to (authChecked && isLoggedIn && currentRoute != Screen.Login.route),
                ),
            )
        }
        // #endregion

        if (!authChecked) {
            Box(Modifier.fillMaxSize())
            return@FtdTheme
        }

        if (!isLoggedIn) {
            Box(Modifier.fillMaxSize()) {
                FtdNavGraph(
                    navController = navController,
                    startDestination = Screen.Login.route,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            return@FtdTheme
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                if (showShell) {
                    FtdAppTopBar(
                        isHome = isHome,
                        showWideQuickNav = showWideQuickNav,
                        user = user,
                        btState = btState,
                        onNavigateHome = {
                            navController.navigate(Screen.Dashboard.route) {
                                popUpTo(Screen.Dashboard.route) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        onBackToHome = {
                            navController.navigate(Screen.Dashboard.route) {
                                popUpTo(Screen.Dashboard.route) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        onNavigateLive = {
                            navController.navigate(Screen.LiveData.route) {
                                launchSingleTop = true
                            }
                        },
                        onNavigateSessions = {
                            navController.navigate(Screen.Sessions.route) {
                                launchSingleTop = true
                            }
                        },
                        onNavigateDtc = {
                            navController.navigate(Screen.DtcLookup.withCode("P0300")) {
                                launchSingleTop = true
                            }
                        },
                        onNavigateSettings = {
                            navController.navigate(Screen.Settings.route) {
                                launchSingleTop = true
                            }
                        },
                        onNavigateAdmin = {
                            navController.navigate(Screen.Admin.route) {
                                launchSingleTop = true
                            }
                        },
                        onLogout = { authViewModel.logout() },
                    )
                }
            },
            bottomBar = {
                if (showShell && showBottomNav) {
                    FtdBottomNavBar(navController, showLiveDot = liveConnected)
                }
            },
        ) { innerPadding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                FtdBackgroundLayer {
                    Column(
                        Modifier
                            .fillMaxSize(),
                    ) {
                        if (showShell && !isOnline) {
                            Surface(color = FtdError.copy(alpha = 0.2f)) {
                                Text(
                                    "No internet connection — cached data only",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp, horizontal = 16.dp),
                                    color = FtdError,
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        if (showShell && btState == ObdBluetoothService.BtState.Error) {
                            Surface(color = FtdError.copy(alpha = 0.15f)) {
                                Text(
                                    lastObdErr ?: "OBD: connection error — check Bluetooth adapter",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp, horizontal = 16.dp),
                                    color = FtdError,
                                    style = MaterialTheme.typography.labelSmall,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            FtdNavGraph(
                                navController = navController,
                                startDestination = startDestination,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}
