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
    data object Leroy : Screen("leroy/{sessionId}") {
        fun withId(id: Int) = "leroy/$id"
    }
    data object Workflow     : Screen("workflow")
    data object DiagnosticHub : Screen("diagnostic_hub")
    data object DtcLookup   : Screen("dtc")
    data object Settings    : Screen("settings")
    data object Admin       : Screen("admin")

    data object LeroyChat : Screen("leroy/chat?sessionId={sessionId}") {
        fun withSessionId(id: Int) = "leroy/chat?sessionId=$id"
        fun noSession() = "leroy/chat"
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
    BottomNavItem(Screen.DiagnosticHub, Icons.Filled.Analytics, "Scan"),
    BottomNavItem(Screen.DtcLookup, Icons.Filled.BugReport,"Codes"),
    BottomNavItem(Screen.Settings,  Icons.Filled.Settings, "Settings"),
)
