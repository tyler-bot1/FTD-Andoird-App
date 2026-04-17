package com.fullthrottlediag.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.fullthrottlediag.app.feature.admin.AdminScreen
import com.fullthrottlediag.app.feature.auth.LoginScreen
import com.fullthrottlediag.app.feature.dashboard.DashboardScreen
import com.fullthrottlediag.app.feature.dashboard.DashboardViewModel
import com.fullthrottlediag.app.feature.dtc.DtcScreen
import com.fullthrottlediag.app.feature.live.LiveDataScreen
import com.fullthrottlediag.app.feature.sessions.NewSessionScreen
import com.fullthrottlediag.app.feature.sessions.SessionDetailScreen
import com.fullthrottlediag.app.feature.sessions.SessionsScreen
import com.fullthrottlediag.app.feature.settings.SettingsScreen
import com.fullthrottlediag.app.feature.hub.DiagnosticHubScreen
import com.fullthrottlediag.app.feature.leroy.LeroyChatScreen
import com.fullthrottlediag.app.feature.leroy.LeroyScreen
import com.fullthrottlediag.app.feature.workflow.WorkflowScreen

@Composable
fun FtdNavGraph(
    navController: NavHostController,
    startDestination: String,
    modifier: Modifier = Modifier,
) {
    NavHost(navController = navController, startDestination = startDestination, modifier = modifier) {

        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Screen.DiagnosticHub.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Dashboard.route) {
            val dashboardViewModel = hiltViewModel<DashboardViewModel>()
            val sessions by dashboardViewModel.sessions.collectAsState()
            DashboardScreen(
                onNavigateToNewSession = { navController.navigate(Screen.NewSession.route) },
                onNavigateToLive       = { navController.navigate(Screen.LiveData.route) },
                onNavigateToSessions   = { navController.navigate(Screen.Sessions.route) },
                onNavigateToDtc        = { navController.navigate(Screen.DtcLookup.route) },
                onNavigateToSettings   = { navController.navigate(Screen.Settings.route) },
                onNavigateToAdmin      = { navController.navigate(Screen.Admin.route) },
                onSessionClick         = { id -> navController.navigate(Screen.SessionDetail.withId(id)) },
                onAnalyzeWithLeroy = {
                    val active = sessions.firstOrNull { it.status != "complete" }
                    if (active != null) {
                        navController.navigate(Screen.Leroy.withId(active.id))
                    } else {
                        navController.navigate(Screen.Sessions.route)
                    }
                },
                onNavigateToWorkflow = { navController.navigate(Screen.DiagnosticHub.route) },
                viewModel = dashboardViewModel,
            )
        }

        composable(Screen.Sessions.route) {
            SessionsScreen(
                onSessionClick    = { id -> navController.navigate(Screen.SessionDetail.withId(id)) },
                onNewSessionClick = { navController.navigate(Screen.NewSession.route) },
            )
        }

        composable(Screen.NewSession.route) {
            NewSessionScreen(
                onSessionCreated = { id ->
                    navController.navigate(Screen.SessionDetail.withId(id)) {
                        popUpTo(Screen.NewSession.route) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() },
                onOpenLiveData = { navController.navigate(Screen.LiveData.route) },
            )
        }

        composable(
            route = Screen.Leroy.route,
            arguments = listOf(navArgument("sessionId") { type = NavType.IntType }),
        ) {
            LeroyScreen(onBack = { navController.popBackStack() })
        }

        composable(
            route = Screen.SessionDetail.route,
            arguments = listOf(navArgument("sessionId") { type = NavType.IntType }),
        ) { backStack ->
            val sessionId = backStack.arguments?.getInt("sessionId") ?: return@composable
            SessionDetailScreen(
                sessionId = sessionId,
                onBack = { navController.popBackStack() },
                onAiAnalyze = { navController.navigate(Screen.Leroy.withId(sessionId)) },
                onOpenLiveData = { navController.navigate(Screen.LiveData.route) },
            )
        }

        composable(Screen.Workflow.route) {
            WorkflowScreen(
                onBack = { navController.popBackStack() },
                onNavigateToSession = { id -> navController.navigate(Screen.SessionDetail.withId(id)) },
                onNavigateToAiAnalysis = { id -> navController.navigate(Screen.Leroy.withId(id)) },
            )
        }

        composable(Screen.DiagnosticHub.route) {
            DiagnosticHubScreen(
                onBack = { navController.popBackStack() },
                onNavigateToSession = { id -> navController.navigate(Screen.SessionDetail.withId(id)) },
                onNavigateToAiAnalysis = { id -> navController.navigate(Screen.Leroy.withId(id)) },
                onNavigateToInvestigation = { id -> navController.navigate(Screen.Leroy.withId(id)) },
                onNavigateToLiveData = { navController.navigate(Screen.LiveData.route) },
                onNavigateToCodes = { navController.navigate(Screen.DtcLookup.route) },
            )
        }

        composable(Screen.LiveData.route) {
            val dashVm = hiltViewModel<DashboardViewModel>()
            val allSessions by dashVm.sessions.collectAsState()
            LiveDataScreen(
                onBack = { navController.popBackStack() },
                onAnalyzeNow = {
                    val active = allSessions.firstOrNull { it.status != "complete" }
                    if (active != null) {
                        navController.navigate(Screen.Leroy.withId(active.id))
                    }
                },
            )
        }

        composable(Screen.DtcLookup.route) {
            DtcScreen(
                onOpenLiveData = { navController.navigate(Screen.LiveData.route) },
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onLogout = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Admin.route) {
            AdminScreen(onBack = { navController.popBackStack() })
        }

        composable(
            route = Screen.LeroyChat.route,
            arguments = listOf(
                navArgument("sessionId") {
                    type = NavType.IntType
                    defaultValue = -1
                },
            ),
        ) {
            LeroyChatScreen(onBack = { navController.popBackStack() })
        }

    }
}
