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
import com.fullthrottlediag.app.feature.auth.SubscriptionAdminBlockScreen
import com.fullthrottlediag.app.feature.dashboard.DashboardScreen
import com.fullthrottlediag.app.feature.dashboard.DashboardViewModel
import com.fullthrottlediag.app.feature.dtc.DtcScreen
import com.fullthrottlediag.app.feature.live.LiveDataScreen
import com.fullthrottlediag.app.feature.procedures.ProcedureDetailScreen
import com.fullthrottlediag.app.feature.procedures.ProcedureRunScreen
import com.fullthrottlediag.app.feature.procedures.ProceduresScreen
import com.fullthrottlediag.app.feature.readiness.ReadinessMonitorScreen
import com.fullthrottlediag.app.feature.sessions.NewSessionScreen
import com.fullthrottlediag.app.feature.sessions.SessionDetailScreen
import com.fullthrottlediag.app.feature.sessions.SessionsScreen
import com.fullthrottlediag.app.feature.settings.SettingsScreen
import com.fullthrottlediag.app.feature.hub.DiagnosticHubScreen
import com.fullthrottlediag.app.feature.leroy.LeroyChatScreen
import com.fullthrottlediag.app.feature.leroy.LeroyHubScreen
import com.fullthrottlediag.app.feature.leroy.LeroyScreen
import com.fullthrottlediag.app.feature.network.VehicleNetworkScreen
import com.fullthrottlediag.app.feature.procedures.BidirControlScreen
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
                    // Mirror the cold-start landing logic in MainActivity: shop
                    // users go to Dashboard ("Home"), scanner-only goes to the
                    // Diagnostic Hub. The Workflow Board is one tap away on the
                    // bottom nav for shop users who specifically want it.
                    val landing = when {
                        user?.isSubscriptionAdmin == true -> Screen.SubscriptionAdminBlock.route
                        user?.shopFeatures?.shop_enabled == true -> Screen.Dashboard.route
                        else -> Screen.DiagnosticHub.route
                    }
                    navController.navigate(landing) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.SubscriptionAdminBlock.route) {
            SubscriptionAdminBlockScreen()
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
            arguments = listOf(
                navArgument("sessionId") { type = NavType.IntType },
                navArgument("leroyId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) {
            LeroyScreen(
                onBack = { navController.popBackStack() },
                onNavigateToEstimate = { roId -> navController.navigate(Screen.EstimateEditor.forRo(roId)) },
                onNavigateToInvoice = { roId -> navController.navigate(Screen.InvoiceDetail.forRo(roId)) },
                onNavigateToInspection = { roId -> navController.navigate(Screen.InspectionDetail.withRoId(roId)) },
                onOpenGraphGroup = { groupKey ->
                    com.fullthrottlediag.app.feature.hub.PendingGraphGroupBus.request(groupKey)
                    navController.navigate(Screen.LiveData.route)
                },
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
                onNavigateToLiveData = { navController.navigate(Screen.LiveData.route) },
                onNavigateToCodes = { navController.navigate(Screen.DtcLookup.route) },
                onNavigateToNetwork = { navController.navigate(Screen.VehicleNetwork.route) },
                onNavigateToTools = { navController.navigate(Screen.SpecialtyHub.route) },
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
                onBack = if (navController.previousBackStackEntry != null) {
                    { navController.popBackStack() }
                } else null,
            )
        }

        composable(Screen.ReadinessMonitors.route) {
            ReadinessMonitorScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(Screen.VehicleNetwork.route) {
            VehicleNetworkScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(Screen.BidirControls.route) {
            BidirControlScreen(
                onBack = { navController.popBackStack() },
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
                navArgument("leroyId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) {
            LeroyChatScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.LeroyHub.route) {
            LeroyHubScreen(
                onBack = { navController.popBackStack() },
                onOpenChat = { leroyId ->
                    val route = if (leroyId != null) Screen.LeroyChat.resume(leroyId) else Screen.LeroyChat.noSession()
                    navController.navigate(route)
                },
                onOpenDiagnosis = { sessionId, leroyId ->
                    navController.navigate(Screen.Leroy.review(sessionId, leroyId))
                },
            )
        }

        // ── Specialty tools ───────────────────────────────────────────────────
        composable(Screen.SpecialtyHub.route) {
            SpecialtyHubScreen(
                onBack = { navController.popBackStack() },
                onNavigateToLabScope = { navController.navigate(Screen.LabScope.route) },
                onNavigateToDynoTuning = { navController.navigate(Screen.DynoTuning.route) },
                onNavigateToLeroy = { id -> navController.navigate(Screen.Leroy.withId(id)) },
                onNavigateToLeroyChat = { navController.navigate(Screen.LeroyChat.noSession()) },
                onNavigateToDtcLookup = { navController.navigate(Screen.DtcLookup.route) },
                onNavigateToLiveData = { navController.navigate(Screen.LiveData.route) },
                onNavigateToProcedures = { navController.navigate(Screen.Procedures.forVin()) },
                onNavigateToReadiness = { navController.navigate(Screen.ReadinessMonitors.route) },
                onNavigateToBidirControls = { navController.navigate(Screen.BidirControls.route) },
            )
        }

        composable(Screen.LabScope.route) {
            LabScopeScreen(
                onBack = { navController.popBackStack() },
                onNavigateToLeroy = { id -> navController.navigate(Screen.Leroy.withId(id)) },
            )
        }

        composable(Screen.DynoTuning.route) {
            DynoTuningScreen(
                onBack = { navController.popBackStack() },
                onNavigateToLeroy = { id -> navController.navigate(Screen.Leroy.withId(id)) },
            )
        }

        // ── Service Procedures (OBDLink MX+ / UDS) ──────────────────────────
        // Phase-1 mock-first: list, detail (safety + prereq checklist), run.
        composable(
            route = Screen.Procedures.route,
            arguments = listOf(
                navArgument("vin") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("system") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) {
            ProceduresScreen(
                onBack = { navController.popBackStack() },
                onProcedureClick = { slug -> navController.navigate(Screen.ProcedureDetail.withId(slug)) },
            )
        }

        composable(
            route = Screen.ProcedureDetail.route,
            arguments = listOf(navArgument("idOrSlug") { type = NavType.StringType }),
        ) {
            ProcedureDetailScreen(
                onBack = { navController.popBackStack() },
                onRunProcedure = { slug -> navController.navigate(Screen.ProcedureRun.start(slug)) },
            )
        }

        composable(
            route = Screen.ProcedureRun.route,
            arguments = listOf(
                navArgument("idOrSlug") { type = NavType.StringType },
                navArgument("sessionId") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) {
            ProcedureRunScreen(
                onBack = { navController.popBackStack() },
            )
        }

        // ── Shop product routes ─────────────────────────────────────────────
        // Every shop-only destination is wrapped in [ShopFeatureGate] so a
        // deep-link / stale back-stack can't land a non-shop user on shop UI.
        composable(Screen.WorkflowBoard.route) {
            ShopFeatureGate(navController) {
                WorkflowBoardScreen(
                    onOpenRepairOrder = { id -> navController.navigate(Screen.RepairOrderDetail.withId(id)) },
                    onNewRepairOrder = { navController.navigate(Screen.NewRepairOrder.route) },
                )
            }
        }

        composable(Screen.NewRepairOrder.route) {
            ShopFeatureGate(navController) {
                NewRepairOrderScreen(
                    onBack = { navController.popBackStack() },
                    onCreated = { id ->
                        navController.navigate(Screen.RepairOrderDetail.withId(id)) {
                            popUpTo(Screen.NewRepairOrder.route) { inclusive = true }
                        }
                    },
                )
            }
        }

        composable(
            route = Screen.RepairOrderDetail.route,
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) {
            val id = it.arguments?.getInt("id") ?: return@composable
            ShopFeatureGate(navController) {
                RepairOrderDetailScreen(
                    repairOrderId = id,
                    onBack = { navController.popBackStack() },
                    onOpenSession = { sessionId -> navController.navigate(Screen.SessionDetail.withId(sessionId)) },
                    onStartInspection = { roId -> navController.navigate(Screen.InspectionDetail.withRoId(roId)) },
                    onCreateEstimate = { roId -> navController.navigate(Screen.EstimateEditor.forRo(roId)) },
                    onCreateInvoice = { roId -> navController.navigate(Screen.InvoiceDetail.forRo(roId)) },
                    onSchedule = { roId -> navController.navigate(Screen.NewAppointment.withParams(roId = roId)) },
                )
            }
        }

        composable(
            route = Screen.InspectionDetail.route,
            arguments = listOf(navArgument("roId") { type = NavType.IntType }),
        ) {
            val roId = it.arguments?.getInt("roId") ?: return@composable
            ShopFeatureGate(navController) {
                InspectionScreen(
                    repairOrderId = roId,
                    onBack = { navController.popBackStack() },
                )
            }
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
            ShopFeatureGate(navController) {
                EstimateEditorScreen(
                    repairOrderId = roId,
                    estimateId = estId,
                    onBack = { navController.popBackStack() },
                )
            }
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
            ShopFeatureGate(navController) {
                InvoiceScreen(
                    repairOrderId = roId,
                    invoiceId = invId,
                    onBack = { navController.popBackStack() },
                )
            }
        }

        // ── CRM + Scheduling routes ─────────────────────────────────────────
        composable(Screen.Customers.route) {
            ShopFeatureGate(navController) {
                CustomersScreen(
                    onOpenCustomer = { id -> navController.navigate(Screen.CustomerDetail.withId(id)) },
                )
            }
        }

        composable(
            route = Screen.CustomerDetail.route,
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) {
            val id = it.arguments?.getInt("id") ?: return@composable
            ShopFeatureGate(navController) {
                CustomerDetailScreen(
                    customerId = id,
                    onBack = { navController.popBackStack() },
                    onOpenRepairOrder = { roId -> navController.navigate(Screen.RepairOrderDetail.withId(roId)) },
                    onNewAppointment = { customerId ->
                        navController.navigate(Screen.NewAppointment.withParams(customerId = customerId))
                    },
                )
            }
        }

        composable(Screen.AppointmentCalendar.route) {
            ShopFeatureGate(navController) {
                AppointmentCalendarScreen(
                    onBack = { navController.popBackStack() },
                    onNewAppointment = { iso, time ->
                        navController.navigate(
                            Screen.NewAppointment.withParams(isoDate = iso, isoTime = time),
                        )
                    },
                    onOpenRepairOrder = { roId -> navController.navigate(Screen.RepairOrderDetail.withId(roId)) },
                )
            }
        }

        composable(
            route = Screen.NewAppointment.route,
            arguments = listOf(
                navArgument("date") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("time") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("customerId") {
                    type = NavType.IntType
                    defaultValue = -1
                },
                navArgument("roId") {
                    type = NavType.IntType
                    defaultValue = -1
                },
            ),
        ) {
            val date = it.arguments?.getString("date")
            val time = it.arguments?.getString("time")
            val customerId = it.arguments?.getInt("customerId")?.takeIf { v -> v > 0 }
            val roId = it.arguments?.getInt("roId")?.takeIf { v -> v > 0 }
            ShopFeatureGate(navController) {
                NewAppointmentScreen(
                    initialDate = date,
                    initialTime = time,
                    preselectedCustomerId = customerId,
                    preselectedRepairOrderId = roId,
                    onBack = { navController.popBackStack() },
                    onCreated = { _ ->
                        navController.popBackStack()
                    },
                )
            }
        }

    }
}

/**
 * Gate for any shop-only destination. Three states:
 *  - Loading: /me hasn't resolved yet → show nothing (caller supplies default).
 *  - shop_enabled=false: user opened a shop deep-link without the feature →
 *    redirect to [Screen.DiagnosticHub] (the fallback landing for scanner-only
 *    accounts) and pop the offending route so Back doesn't come here again.
 *  - shop_enabled=true OR super_admin: render the protected screen.
 *
 * This is intentionally cheap — it reads a cached [User] from [AuthViewModel]
 * and never hits the network itself.
 */
@Composable
private fun ShopFeatureGate(
    navController: NavHostController,
    content: @Composable () -> Unit,
) {
    val authVm: AuthViewModel = hiltViewModel()
    val user by authVm.currentUser.collectAsState()
    val enabled = user?.let { it.shopFeatures.shop_enabled || it.isSuperAdmin }

    when (enabled) {
        null -> {
            // Auth not loaded yet — don't render shop UI with unknown permissions,
            // but don't redirect either (would fight a legitimate in-flight load).
        }
        false -> {
            LaunchedEffect(Unit) {
                navController.navigate(Screen.DiagnosticHub.route) {
                    popUpTo(Screen.DiagnosticHub.route) { inclusive = false }
                    launchSingleTop = true
                }
            }
        }
        true -> content()
    }
}
