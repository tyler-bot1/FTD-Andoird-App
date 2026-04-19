package com.fullthrottlediag.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.ui.graphics.vector.ImageVector
import com.fullthrottlediag.app.core.model.ShopFeatures

sealed class Screen(val route: String) {
    // Auth
    data object Login : Screen("login")

    // Soft-block: subscription_admin successfully logged in but the tablet app
    // is shop-scoped — show a screen pointing them to the web dashboard.
    // See docs/identity-contract.md §6.
    data object SubscriptionAdminBlock : Screen("subscription_admin_block")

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
    data object SpecialtyHub : Screen("specialty_hub")
    data object Procedures   : Screen("procedures?vin={vin}&system={system}") {
        fun forVin(vin: String? = null, system: String? = null): String {
            val parts = buildList {
                vin?.let { add("vin=$it") }
                system?.let { add("system=$it") }
            }
            return if (parts.isEmpty()) "procedures" else "procedures?" + parts.joinToString("&")
        }
    }
    data object ProcedureDetail : Screen("procedures/{idOrSlug}") {
        fun withId(idOrSlug: String) = "procedures/$idOrSlug"
    }
    data object ProcedureRun : Screen("procedures/{idOrSlug}/run?sessionId={sessionId}") {
        fun start(idOrSlug: String, sessionId: Int? = null): String {
            val qs = sessionId?.let { "?sessionId=$it" } ?: ""
            return "procedures/$idOrSlug/run$qs"
        }
    }
    data object LabScope     : Screen("lab_scope")
    data object DynoTuning   : Screen("dyno_tuning")
    data object Settings    : Screen("settings")
    data object Admin       : Screen("admin")

    data object LeroyChat : Screen("leroy/chat?sessionId={sessionId}&leroyId={leroyId}") {
        fun withSessionId(id: Int) = "leroy/chat?sessionId=$id"
        fun noSession() = "leroy/chat"
        fun resume(leroyId: String) = "leroy/chat?leroyId=$leroyId"
    }
    // ── Leroy Hub (chat + diagnosis history) ────────────────────────────────
    data object LeroyHub : Screen("leroy/hub")

    // ── Shop product screens ────────────────────────────────────────────────
    data object WorkflowBoard : Screen("shop/board")
    data object NewRepairOrder : Screen("shop/repair-orders/new")
    data object RepairOrderDetail : Screen("shop/repair-orders/{id}") {
        fun withId(id: Int) = "shop/repair-orders/$id"
    }
    data object InspectionDetail : Screen("shop/inspections/{roId}") {
        fun withRoId(roId: Int) = "shop/inspections/$roId"
    }
    data object EstimateEditor : Screen("shop/estimates/{roId}?estimateId={estimateId}") {
        fun forRo(roId: Int) = "shop/estimates/$roId"
        fun forEstimate(roId: Int, estimateId: Int) = "shop/estimates/$roId?estimateId=$estimateId"
    }
    data object InvoiceDetail : Screen("shop/invoices/{roId}?invoiceId={invoiceId}") {
        fun forRo(roId: Int) = "shop/invoices/$roId"
        fun forInvoice(roId: Int, invoiceId: Int) = "shop/invoices/$roId?invoiceId=$invoiceId"
    }

    // ── CRM + Scheduling ────────────────────────────────────────────────────
    data object Customers : Screen("shop/customers")
    data object CustomerDetail : Screen("shop/customers/{id}") {
        fun withId(id: Int) = "shop/customers/$id"
    }
    data object AppointmentCalendar : Screen("shop/appointments")
    data object NewAppointment : Screen("shop/appointments/new?date={date}&time={time}&customerId={customerId}&roId={roId}") {
        fun withParams(
            isoDate: String? = null,
            isoTime: String? = null,
            customerId: Int? = null,
            roId: Int? = null,
        ): String {
            val params = buildList {
                isoDate?.let { add("date=$it") }
                isoTime?.let { add("time=$it") }
                customerId?.let { add("customerId=$it") }
                roId?.let { add("roId=$it") }
            }
            val qs = if (params.isEmpty()) "" else "?" + params.joinToString("&")
            return "shop/appointments/new$qs"
        }
    }
}

data class BottomNavItem(
    val screen: Screen,
    val icon: ImageVector,
    val label: String,
)

/**
 * Static list — used only as a fallback. Real apps should pull from [bottomNavItemsFor].
 */
val bottomNavItems = listOf(
    BottomNavItem(Screen.Dashboard, Icons.Filled.Home,     "Home"),
    BottomNavItem(Screen.Sessions,  Icons.Filled.History,  "Sessions"),
    BottomNavItem(Screen.DiagnosticHub, Icons.Filled.Analytics, "Scan"),
    BottomNavItem(Screen.DtcLookup, Icons.Filled.BugReport,"Codes"),
    BottomNavItem(Screen.SpecialtyHub, Icons.Filled.Build, "Tools"),
    BottomNavItem(Screen.LeroyHub,  Icons.Filled.Forum,    "Leroy"),
    BottomNavItem(Screen.Settings,  Icons.Filled.Settings, "Settings"),
)

/**
 * Return the appropriate bottom-nav tabs based on the caller's product mode.
 *
 * - Scanner only: Home, Sessions, Scan, Codes, Settings (the classic view)
 * - Shop only:    Home, Board, Customers, Sessions, Settings (shop workflow only)
 * - Combined:     Home, Board, Scan, Sessions, Settings (combined: board is entry, scan still present)
 */
fun bottomNavItemsFor(features: ShopFeatures): List<BottomNavItem> {
    val scanner = features.scanner_enabled
    val shop = features.shop_enabled
    return when {
        shop && scanner -> listOf(
            BottomNavItem(Screen.Dashboard, Icons.Filled.Home, "Home"),
            BottomNavItem(Screen.WorkflowBoard, Icons.Filled.ViewColumn, "Board"),
            BottomNavItem(Screen.AppointmentCalendar, Icons.Filled.CalendarMonth, "Schedule"),
            BottomNavItem(Screen.Customers, Icons.Filled.People, "Customers"),
            BottomNavItem(Screen.DiagnosticHub, Icons.Filled.Analytics, "Scan"),
            BottomNavItem(Screen.SpecialtyHub, Icons.Filled.Build, "Tools"),
            BottomNavItem(Screen.LeroyHub, Icons.Filled.Forum, "Leroy"),
            BottomNavItem(Screen.Settings, Icons.Filled.Settings, "Settings"),
        )
        shop -> listOf(
            BottomNavItem(Screen.Dashboard, Icons.Filled.Home, "Home"),
            BottomNavItem(Screen.WorkflowBoard, Icons.Filled.ViewColumn, "Board"),
            BottomNavItem(Screen.AppointmentCalendar, Icons.Filled.CalendarMonth, "Schedule"),
            BottomNavItem(Screen.Customers, Icons.Filled.People, "Customers"),
            BottomNavItem(Screen.SpecialtyHub, Icons.Filled.Build, "Tools"),
            BottomNavItem(Screen.LeroyHub, Icons.Filled.Forum, "Leroy"),
            BottomNavItem(Screen.Sessions, Icons.Filled.History, "Sessions"),
            BottomNavItem(Screen.Settings, Icons.Filled.Settings, "Settings"),
        )
        else -> bottomNavItems // scanner-only or unknown — classic
    }
}
