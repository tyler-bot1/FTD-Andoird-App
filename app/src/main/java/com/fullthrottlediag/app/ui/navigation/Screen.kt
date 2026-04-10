package com.fullthrottlediag.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String) {
    data object Login         : Screen("login")
    data object Dashboard     : Screen("dashboard")
    data object LiveData      : Screen("live_data")
    data object Sessions      : Screen("sessions")
    data object NewSession    : Screen("sessions/new")
    data object SessionDetail : Screen("sessions/{sessionId}") {
        fun withId(id: Int) = "sessions/$id"
    }
    data object LiveSession : Screen("live_session/{sessionId}") {
        fun withId(id: Int) = "live_session/$id"
    }
    /** Matches web `/dtc/:code`; default P0300 from dashboard tile. */
    data object DtcLookup : Screen("dtc/{code}") {
        fun withCode(code: String = "P0300") = "dtc/$code"
    }
    data object Settings      : Screen("settings")
    data object Terms         : Screen("terms")
    data object Admin         : Screen("admin")
    data object DeepDive      : Screen("deep_dive/{sessionId}") {
        fun withId(id: Int) = "deep_dive/$id"
    }
    data object EngineTuning  : Screen("engine_tuning")
    data object ChassisEars   : Screen("chassis_ears")
    /** Raw ELM / queued transport plumbing (no OEM payloads). */
    data object VehicleWorkshop : Screen("vehicle_workshop")
}

data class BottomNavItem(
    val screen: Screen,
    val icon: ImageVector,
    val label: String,
)

/** Order matches web mobile bottom nav: Home, Live, History, DTC, Settings, Admin */
val bottomNavItems = listOf(
    BottomNavItem(Screen.Dashboard, Icons.Filled.Home, "Home"),
    BottomNavItem(Screen.LiveData, Icons.Filled.Radio, "Live"),
    BottomNavItem(Screen.Sessions, Icons.Filled.History, "History"),
    BottomNavItem(Screen.DtcLookup, Icons.Filled.Build, "DTC"),
    BottomNavItem(Screen.Settings, Icons.Filled.Settings, "Settings"),
    BottomNavItem(Screen.Admin, Icons.Filled.AdminPanelSettings, "Admin"),
)

/** Mirrors web: active = href === "/" ? location === "/" : location.startsWith(href) */
fun isBottomNavItemSelected(item: BottomNavItem, currentRoute: String?): Boolean {
    if (currentRoute == null) return false
    return when (item.screen) {
        Screen.Dashboard -> currentRoute == Screen.Dashboard.route
        Screen.LiveData -> currentRoute == Screen.LiveData.route || currentRoute.startsWith("live_data")
        Screen.Sessions ->
            currentRoute == Screen.Sessions.route ||
                currentRoute.startsWith("sessions/") ||
                currentRoute.startsWith("live_session/")
        Screen.DtcLookup -> currentRoute?.startsWith("dtc/") == true
        Screen.Settings -> currentRoute == Screen.Settings.route || currentRoute == Screen.Terms.route
        Screen.Admin -> currentRoute == Screen.Admin.route
        else -> currentRoute == item.screen.route
    }
}

/** Routes that show the bottom navigation bar — aligned with web Layout (main app + session views). */
fun shouldShowBottomNav(route: String?): Boolean {
    if (route == null || route == Screen.Login.route) return false
    if (route == Screen.NewSession.route) return false
    if (route.startsWith("deep_dive/")) return false
    if (route == Screen.EngineTuning.route || route == Screen.ChassisEars.route) return false
    if (route == Screen.VehicleWorkshop.route) return false
    return true
}
