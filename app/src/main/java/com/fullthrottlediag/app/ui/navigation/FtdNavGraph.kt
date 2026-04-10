package com.fullthrottlediag.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.fullthrottlediag.app.feature.admin.AdminScreen
import com.fullthrottlediag.app.feature.auth.LoginScreen
import com.fullthrottlediag.app.feature.chassis.ChassisEarsScreen
import com.fullthrottlediag.app.feature.dashboard.DashboardScreen
import com.fullthrottlediag.app.feature.deepdive.DeepDiveScreen
import com.fullthrottlediag.app.feature.dtc.DtcScreen
import com.fullthrottlediag.app.feature.live.LiveDataScreen
import com.fullthrottlediag.app.feature.livesession.LiveSessionScreen
import com.fullthrottlediag.app.feature.sessions.NewSessionScreen
import com.fullthrottlediag.app.feature.sessions.SessionDetailScreen
import com.fullthrottlediag.app.feature.sessions.SessionsScreen
import com.fullthrottlediag.app.feature.settings.SettingsScreen
import com.fullthrottlediag.app.feature.settings.TermsScreen
import com.fullthrottlediag.app.feature.tuning.EngineTuningScreen
import com.fullthrottlediag.app.feature.vehicleworkshop.VehicleWorkshopScreen
import com.fullthrottlediag.app.core.util.AgentDebugLog

@Composable
fun FtdNavGraph(
    navController: NavHostController,
    startDestination: String,
    modifier: Modifier = Modifier,
) {
    // #region agent log
    LaunchedEffect(startDestination) {
        AgentDebugLog.log(
            hypothesisId = "H4",
            location = "FtdNavGraph.kt",
            message = "nav_host_compose",
            data = mapOf("startDestination" to startDestination),
        )
    }
    // #endregion
    NavHost(navController = navController, startDestination = startDestination, modifier = modifier) {

        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Dashboard.route) {
            DashboardScreen(
                onNavigateToSessions     = { navController.navigate(Screen.Sessions.route) },
                onNavigateToLive         = { navController.navigate(Screen.LiveData.route) },
                onNavigateToNewSession   = { navController.navigate(Screen.NewSession.route) },
                onNavigateToDtc          = { navController.navigate(Screen.DtcLookup.withCode("P0300")) },
                onNavigateToSettings     = { navController.navigate(Screen.Settings.route) },
                onNavigateToDeepDive     = { navController.navigate(Screen.DeepDive.withId(0)) },
                onNavigateToEngineTuning  = { navController.navigate(Screen.EngineTuning.route) },
                onNavigateToChassisEars    = { navController.navigate(Screen.ChassisEars.route) },
                onNavigateToLiveSession    = { id -> navController.navigate(Screen.LiveSession.withId(id)) },
                onSessionClick             = { id -> navController.navigate(Screen.LiveSession.withId(id)) },
            )
        }

        composable(Screen.Sessions.route) {
            SessionsScreen(
                onSessionClick    = { id -> navController.navigate(Screen.LiveSession.withId(id)) },
                onNewSessionClick = { navController.navigate(Screen.NewSession.route) },
            )
        }

        composable(Screen.NewSession.route) {
            NewSessionScreen(
                onSessionCreated = { id ->
                    navController.navigate(Screen.LiveSession.withId(id)) {
                        popUpTo(Screen.NewSession.route) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route     = Screen.SessionDetail.route,
            arguments = listOf(navArgument("sessionId") { type = NavType.IntType }),
        ) { backStack ->
            val sessionId = backStack.arguments?.getInt("sessionId") ?: return@composable
            SessionDetailScreen(
                sessionId  = sessionId,
                onBack     = { navController.popBackStack() },
                onDeepDive = { navController.navigate(Screen.DeepDive.withId(sessionId)) },
            )
        }

        composable(Screen.LiveData.route) {
            LiveDataScreen(
                onOpenVehicleWorkshop = { navController.navigate(Screen.VehicleWorkshop.route) },
            )
        }

        composable(Screen.VehicleWorkshop.route) {
            VehicleWorkshopScreen(onBack = { navController.popBackStack() })
        }

        composable(
            route     = Screen.LiveSession.route,
            arguments = listOf(navArgument("sessionId") { type = NavType.IntType }),
        ) {
            val sessionId = it.arguments?.getInt("sessionId") ?: return@composable
            LiveSessionScreen(
                onBack = { navController.popBackStack() },
                onOpenSessionDetail = { sid ->
                    navController.navigate(Screen.SessionDetail.withId(sid)) {
                        popUpTo(Screen.LiveSession.route) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route = Screen.DtcLookup.route,
            arguments = listOf(
                navArgument("code") {
                    type = NavType.StringType
                    defaultValue = "P0300"
                },
            ),
        ) { entry ->
            val code = entry.arguments?.getString("code") ?: "P0300"
            DtcScreen(
                initialCode = code,
                onOpenVehicleWorkshop = { navController.navigate(Screen.VehicleWorkshop.route) },
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onLogout = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onOpenTerms = { navController.navigate(Screen.Terms.route) },
            )
        }

        composable(Screen.Terms.route) {
            TermsScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.Admin.route) {
            AdminScreen(onBack = { navController.popBackStack() })
        }

        composable(
            route     = Screen.DeepDive.route,
            arguments = listOf(navArgument("sessionId") { type = NavType.IntType }),
        ) { backStack ->
            val sessionId = backStack.arguments?.getInt("sessionId") ?: 0
            DeepDiveScreen(
                sessionId = sessionId,
                onBack    = { navController.popBackStack() },
            )
        }

        composable(Screen.EngineTuning.route) {
            EngineTuningScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.ChassisEars.route) {
            ChassisEarsScreen(onBack = { navController.popBackStack() })
        }
    }
}
