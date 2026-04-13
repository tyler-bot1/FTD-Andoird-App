package com.fullthrottlediag.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String) {
    // Auth
    data object Login : Screen("login")

    // Main destinations
    data object Dashboard    : Screen("dashboard")
    data object LiveData     : Screen("live_data")
    data object Sessions     : Screen("sessions")
    data object NewSession   : Screen("sessions/new")
    data object SessionDetail : Screen("sessions/{sessionId}") {
        fun withId(id: Int) = "sessions/$id"
    }
    data object AiAnalysis : Screen("sessions/{sessionId}/ai_analyze") {
        fun withId(id: Int) = "sessions/$id/ai_analyze"
    }
    data object Workflow     : Screen("workflow")
    data object DtcLookup   : Screen("dtc")
    data object Settings    : Screen("settings")
    data object Admin       : Screen("admin")

    // Deep-dive sub-screens
    data object DeepDive    : Screen("deep_dive/{sessionId}") {
        fun withId(id: Int) = "deep_dive/$id"
    }
    data object Investigation : Screen("investigation/{sessionId}") {
        fun withId(id: Int) = "investigation/$id"
    }
}

data class BottomNavItem(
    val screen: Screen,
    val icon: ImageVector,
    val label: String,
)

val bottomNavItems = listOf(
    BottomNavItem(Screen.Dashboard, Icons.Filled.Home,     "Home"),
    BottomNavItem(Screen.Sessions,  Icons.Filled.History,  "Sessions"),
    BottomNavItem(Screen.LiveData,  Icons.Filled.Analytics,"Live"),
    BottomNavItem(Screen.DtcLookup, Icons.Filled.BugReport,"DTC Scan"),
    BottomNavItem(Screen.Settings,  Icons.Filled.Settings, "Settings"),
)
