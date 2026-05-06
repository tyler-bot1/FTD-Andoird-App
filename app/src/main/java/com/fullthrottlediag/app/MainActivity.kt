package com.fullthrottlediag.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.language.LanguagePreferences
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
import com.fullthrottlediag.app.core.tracking.ActiveLeroyTracker
import com.fullthrottlediag.app.core.voice.VoiceCallManager
import com.fullthrottlediag.app.core.voice.VoiceCallState
import com.fullthrottlediag.app.feature.auth.AuthViewModel
import com.fullthrottlediag.app.ui.components.FtdBottomNavBar
import com.fullthrottlediag.app.ui.components.FtdGridBackground
import com.fullthrottlediag.app.ui.components.LeroyPulseBadge
import com.fullthrottlediag.app.ui.navigation.FtdNavGraph
import com.fullthrottlediag.app.ui.navigation.LeroyBannerViewModel
import com.fullthrottlediag.app.ui.navigation.NavBadgeViewModel
import com.fullthrottlediag.app.ui.navigation.Screen
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdTheme
import android.os.Build
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var voiceCallManager: VoiceCallManager
    @Inject lateinit var unitPreferences: com.fullthrottlediag.app.core.units.UnitPreferences
    @Inject lateinit var themePreferences: com.fullthrottlediag.app.core.theme.ThemePreferences
    @Inject lateinit var obdService: ObdBluetoothService

    /**
     * Apply the user's saved UI language to the activity's base context so all
     * resource lookups (`stringResource`, `Text(stringResource(...))`, etc.)
     * resolve against the chosen locale. We read raw SharedPreferences here
     * because Hilt hasn't injected anything yet at this point in the lifecycle.
     *
     * After the user picks a new language in Settings, the screen calls
     * `Activity.recreate()`, which re-runs this method with the freshly saved
     * value.
     */
    override fun attachBaseContext(newBase: Context) {
        val tag = LanguagePreferences.readSavedTag(newBase)
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { FtdApp(voiceCallManager, unitPreferences, themePreferences) }
        // Handle USB attach when the app is launched cold by the USB intent
        handleUsbAttachIntent(intent)
    }

    /**
     * Called when the activity is already running and a USB OBD adapter is plugged
     * in. Android delivers USB_DEVICE_ATTACHED here instead of re-creating the
     * activity because we declared configChanges that include USB plug events.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleUsbAttachIntent(intent)
    }

    private fun handleUsbAttachIntent(intent: Intent?) {
        if (intent?.action != UsbManager.ACTION_USB_DEVICE_ATTACHED) return
        val device: UsbDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        } ?: return

        val usbManager = getSystemService(USB_SERVICE) as UsbManager
        Timber.tag("UsbObd").i(
            "USB adapter attached — ${device.productName ?: device.deviceName} " +
                "(vid=0x%04X pid=0x%04X)", device.vendorId, device.productId,
        )

        obdService.notifyUsbAttached()

        if (usbManager.hasPermission(device)) {
            kotlinx.coroutines.MainScope().launch { obdService.connectUsb(device) }
        }
    }
}

@Composable
private fun FtdApp(
    voiceCallManager: VoiceCallManager,
    unitPreferences: com.fullthrottlediag.app.core.units.UnitPreferences,
    themePreferences: com.fullthrottlediag.app.core.theme.ThemePreferences,
) {
    val unitSystem by unitPreferences.system.collectAsState()
    val appTheme by themePreferences.theme.collectAsState()
    androidx.compose.runtime.CompositionLocalProvider(
        com.fullthrottlediag.app.core.units.LocalUnitSystem provides unitSystem,
    ) {
    FtdTheme(darkTheme = appTheme == com.fullthrottlediag.app.core.theme.AppTheme.Dark) {
        val navController = rememberNavController()
        val authViewModel: AuthViewModel = hiltViewModel()
        val isLoggedIn    by authViewModel.isLoggedIn.collectAsState()
        val authChecked   by authViewModel.authChecked.collectAsState()
        val currentUser   by authViewModel.currentUser.collectAsState()

        // Admins (super_admin, shop_admin) always get both scanner + shop
        // regardless of what the server returned in shopFeatures.
        val shopFeatures = when {
            currentUser?.isSuperAdmin == true || currentUser?.isShopAdmin == true ->
                com.fullthrottlediag.app.core.model.ShopFeatures(scanner_enabled = true, shop_enabled = true)
            else -> currentUser?.shopFeatures ?: com.fullthrottlediag.app.core.model.ShopFeatures()
        }

        // After login, land users on their primary product screen:
        //   - Subscription admin: soft-block (web-only role) — see docs/identity-contract.md §6
        //   - Shop user (any combination of shop / scanner): Dashboard ("Home" tab)
        //     — surfaces today's appointments, active session resume, and quick
        //     diagnostic launchers so the tech doesn't have to think about which
        //     tab to open first.
        //   - Scanner-only: Diagnostic Hub (existing behavior)
        val startDestination = when {
            !isLoggedIn -> Screen.Login.route
            currentUser?.isSubscriptionAdmin == true -> Screen.SubscriptionAdminBlock.route
            currentUser?.hasShop == true -> Screen.Dashboard.route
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
        val hideNavRoutes   = setOf(Screen.Login.route, Screen.SubscriptionAdminBlock.route)
        val showBottomNav   = currentRoute != null && currentRoute !in hideNavRoutes

        val activity = LocalContext.current as ComponentActivity
        val navBadgeViewModel: NavBadgeViewModel = hiltViewModel(activity)
        val badgeSessions by navBadgeViewModel.sessions.collectAsState()
        val activeSessionsBadge = badgeSessions.count { it.status != "complete" }

        val leroyBannerViewModel: LeroyBannerViewModel = hiltViewModel(activity)
        val activeLeroyInfo by leroyBannerViewModel.activeLeroyInfo.collectAsState()

        // Track screen transitions for telemetry context
        LaunchedEffect(currentRoute) {
            val screen = currentRoute ?: "unknown"
            FtdTelemetry.currentScreen = screen
            Timber.tag("Nav").i("screen=$screen")
        }

        // Show the Leroy activity banner on every screen except the Leroy screen itself
        val onLeroyScreen = currentRoute?.startsWith("leroy/") == true && currentRoute != Screen.LeroyChat.route
        val showLeroyBanner = activeLeroyInfo != null && !onLeroyScreen && isLoggedIn

        val voiceState by voiceCallManager.state.collectAsState()
        val voiceDuration by voiceCallManager.callDurationSec.collectAsState()
        val voiceActive = voiceState != VoiceCallState.IDLE && voiceState != VoiceCallState.ERROR
        val onLeroyChatScreen = currentRoute == Screen.LeroyChat.route

        if (authChecked) {
            FtdGridBackground {
                Box(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        contentColor   = androidx.compose.ui.graphics.Color.White,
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

                            AnimatedVisibility(
                                visible = showLeroyBanner,
                                enter = expandVertically(),
                                exit = shrinkVertically(),
                            ) {
                                activeLeroyInfo?.let { info ->
                                    LeroyActivityBanner(
                                        statusMessage = info.statusMessage,
                                        needsInput = info.needsInput,
                                        onTap = {
                                            navController.navigate(Screen.Leroy.withId(info.sessionId)) {
                                                launchSingleTop = true
                                            }
                                        },
                                    )
                                }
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
    }
}

@Composable
private fun LeroyActivityBanner(
    statusMessage: String,
    needsInput: Boolean,
    onTap: () -> Unit,
) {
    val pulse = rememberInfiniteTransition(label = "leroyBannerPulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dotAlpha",
    )

    val bannerColor = if (needsInput)
        androidx.compose.ui.graphics.Color(0xFFFFC107) // Amber — needs attention
    else
        androidx.compose.ui.graphics.Color(0xFF1565C0) // Dark blue — running

    Box(
        modifier = androidx.compose.ui.Modifier
            .fillMaxWidth()
            .background(bannerColor)
            .clickable(onClick = onTap)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(modifier = androidx.compose.ui.Modifier.fillMaxWidth()) {
            Row(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LeroyPulseBadge(
                        modifier = androidx.compose.ui.Modifier
                            .size(20.dp)
                            .alpha(dotAlpha),
                        size = 20.dp,
                        showWordmark = false,
                    )
                    Spacer(androidx.compose.ui.Modifier.width(8.dp))
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = androidx.compose.ui.graphics.Color.White,
                    )
                }
                Text(
                    text = if (needsInput) "Tap to answer ›" else "Tap to view ›",
                    style = MaterialTheme.typography.labelSmall,
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                )
            }
            if (!needsInput) {
                Spacer(androidx.compose.ui.Modifier.height(4.dp))
                LinearProgressIndicator(
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.7f),
                    trackColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.2f),
                )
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

    val FtdAmber = androidx.compose.ui.graphics.Color(0xFFFFC107)
    val bannerColor = when (voiceState) {
        VoiceCallState.SPEAKING -> FtdCyan
        VoiceCallState.THINKING -> FtdAmber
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
                LeroyPulseBadge(
                    modifier = Modifier.size(22.dp),
                    size = 22.dp,
                    showWordmark = false,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when (voiceState) {
                        VoiceCallState.CONNECTING -> "Connecting..."
                        VoiceCallState.THINKING -> "Leroy thinking..."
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
