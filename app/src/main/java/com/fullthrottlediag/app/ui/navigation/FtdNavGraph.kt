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
import com.fullthrottlediag.app.feature.auth.AuthViewModel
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
import com.fullthrottlediag.app.feature.shop.NewRepairOrderScreen
import com.fullthrottlediag.app.feature.shop.RepairOrderDetailScreen
import com.fullthrottlediag.app.feature.shop.WorkflowBoardScreen
import com.fullthrottlediag.app.feature.shop.InspectionScreen
import com.fullthrottlediag.app.feature.shop.EstimateEditorScreen
import com.fullthrottlediag.app.feature.shop.InvoiceScreen
import com.fullthrottlediag.app.feature.shop.CustomersScreen
import com.fullthrottlediag.app.feature.shop.CustomerDetailScreen
import com.fullthrottlediag.app.feature.shop.AppointmentCalendarScreen
import com.fullthrottlediag.app.feature.shop.NewAppointmentScreen
import com.fullthrottlediag.app.feature.specialty.DynoTuningScreen
import com.fullthrottlediag.app.feature.specialty.LabScopeScreen
import com.fullthrottlediag.app.feature.specialty.SpecialtyHubScreen
import com.fullthrottlediag.app.feature.workflow.WorkflowScreen

@Composable
fun FtdNavGraph(
    navController: NavHostController,
    startDestination: String,
    modifier: Modifier = Modifier,
) {
    NavHost(navController = navController, startDestination = startDestination, modifier = modifier) {

        composable(Screen.Login.route) {
            val authVm: AuthViewModel = hiltViewModel()
            val user by authVm.currentUser.collectAsState()
            LoginScreen(
                onLoginSuccess = {
                    val landing = if (user?.shopFeatures?.shop_enabled == true) {
                        Screen.WorkflowBoard.route
                    } else {
                        Screen.DiagnosticHub.route
                    }
                    navController.navigate(landing) {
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
            LeroyScreen(
                onBack = { navController.popBackStack() },
                onNavigateToEstimate = { roId -> navController.navigate(Screen.EstimateEditor.forRo(roId)) },
                onNavigateToInvoice = { roId -> navController.navigate(Screen.InvoiceDetail.forRo(roId)) },
                onNavigateToInspection = { roId -> navController.navigate(Screen.InspectionDetail.withRoId(roId)) },
            )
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

        // ── Specialty tools ───────────────────────────────────────────────────
        composable(Screen.SpecialtyHub.route) {
            SpecialtyHubScreen(
                onNavigateToLabScope = { navController.navigate(Screen.LabScope.route) },
                onNavigateToDynoTuning = { navController.navigate(Screen.DynoTuning.route) },
                onNavigateToLeroy = { id -> navController.navigate(Screen.Leroy.withId(id)) },
            )
        }

        composable(Screen.LabScope.route) {
            LabScopeScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.DynoTuning.route) {
            DynoTuningScreen(
                onBack = { navController.popBackStack() },
                onNavigateToLeroy = { id -> navController.navigate(Screen.Leroy.withId(id)) },
            )
        }

        // ── Shop product routes ─────────────────────────────────────────────
        composable(Screen.WorkflowBoard.route) {
            WorkflowBoardScreen(
                onOpenRepairOrder = { id -> navController.navigate(Screen.RepairOrderDetail.withId(id)) },
                onNewRepairOrder = { navController.navigate(Screen.NewRepairOrder.route) },
            )
        }

        composable(Screen.NewRepairOrder.route) {
            NewRepairOrderScreen(
                onBack = { navController.popBackStack() },
                onCreated = { id ->
                    navController.navigate(Screen.RepairOrderDetail.withId(id)) {
                        popUpTo(Screen.NewRepairOrder.route) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route = Screen.RepairOrderDetail.route,
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) {
            val id = it.arguments?.getInt("id") ?: return@composable
            RepairOrderDetailScreen(
                repairOrderId = id,
                onBack = { navController.popBackStack() },
                onOpenSession = { sessionId -> navController.navigate(Screen.SessionDetail.withId(sessionId)) },
                onStartInspection = { roId -> navController.navigate(Screen.InspectionDetail.withRoId(roId)) },
                onCreateEstimate = { roId -> navController.navigate(Screen.EstimateEditor.forRo(roId)) },
                onCreateInvoice = { roId -> navController.navigate(Screen.InvoiceDetail.forRo(roId)) },
            )
        }

        composable(
            route = Screen.InspectionDetail.route,
            arguments = listOf(navArgument("roId") { type = NavType.IntType }),
        ) {
            val roId = it.arguments?.getInt("roId") ?: return@composable
            InspectionScreen(
                repairOrderId = roId,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Screen.EstimateEditor.route,
            arguments = listOf(
                navArgument("roId") { type = NavType.IntType },
                navArgument("estimateId") { type = NavType.IntType; defaultValue = -1 },
            ),
        ) {
            val roId = it.arguments?.getInt("roId") ?: return@composable
            val estId = it.arguments?.getInt("estimateId")?.takeIf { v -> v > 0 }
            EstimateEditorScreen(
                repairOrderId = roId,
                estimateId = estId,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Screen.InvoiceDetail.route,
            arguments = listOf(
                navArgument("roId") { type = NavType.IntType },
                navArgument("invoiceId") { type = NavType.IntType; defaultValue = -1 },
            ),
        ) {
            val roId = it.arguments?.getInt("roId") ?: return@composable
            val invId = it.arguments?.getInt("invoiceId")?.takeIf { v -> v > 0 }
            InvoiceScreen(
                repairOrderId = roId,
                invoiceId = invId,
                onBack = { navController.popBackStack() },
            )
        }

        // ── CRM + Scheduling routes ─────────────────────────────────────────
        composable(Screen.Customers.route) {
            CustomersScreen(
                onOpenCustomer = { id -> navController.navigate(Screen.CustomerDetail.withId(id)) },
            )
        }

        composable(
            route = Screen.CustomerDetail.route,
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) {
            val id = it.arguments?.getInt("id") ?: return@composable
            CustomerDetailScreen(
                customerId = id,
                onBack = { navController.popBackStack() },
                onOpenRepairOrder = { roId -> navController.navigate(Screen.RepairOrderDetail.withId(roId)) },
                onNewAppointment = { customerId ->
                    navController.navigate(Screen.NewAppointment.withParams(customerId = customerId))
                },
            )
        }

        composable(Screen.AppointmentCalendar.route) {
            AppointmentCalendarScreen(
                onBack = { navController.popBackStack() },
                onNewAppointment = { iso ->
                    navController.navigate(Screen.NewAppointment.withParams(isoDate = iso))
                },
                onOpenRepairOrder = { roId -> navController.navigate(Screen.RepairOrderDetail.withId(roId)) },
            )
        }

        composable(
            route = Screen.NewAppointment.route,
            arguments = listOf(
                navArgument("date") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("customerId") {
                    type = NavType.IntType
                    defaultValue = -1
                },
            ),
        ) {
            val date = it.arguments?.getString("date")
            val customerId = it.arguments?.getInt("customerId")?.takeIf { v -> v > 0 }
            NewAppointmentScreen(
                initialDate = date,
                preselectedCustomerId = customerId,
                onBack = { navController.popBackStack() },
                onCreated = { _ ->
                    navController.popBackStack()
                },
            )
        }

    }
}
