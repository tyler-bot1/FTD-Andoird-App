package com.fullthrottlediag.app.ui.navigation

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.ui.graphics.vector.ImageVector
import com.fullthrottlediag.app.R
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
    data object Leroy : Screen("leroy/{sessionId}?leroyId={leroyId}") {
        fun withId(id: Int) = "leroy/$id"
        fun review(sessionId: Int, leroyId: String) = "leroy/$sessionId?leroyId=$leroyId"
    }
    data object Workflow     : Screen("workflow")
    data object DiagnosticHub : Screen("diagnostic_hub")
    data object DtcLookup   : Screen("dtc")
    data object ReadinessMonitors : Screen("readiness")
    data object VehicleNetwork : Screen("vehicle_network")
    data object BidirControls : Screen("bidir_controls")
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
    val icon: ImageVector? = null,
    @DrawableRes val iconRes: Int? = null,
    val label: String,
)

/**
 * Static list — used only as a fallback. Real apps should pull from [bottomNavItemsFor].
 * 5 tabs, Leroy anchored at index 2 (dead center).
 */
val bottomNavItems = listOf(
    BottomNavItem(Screen.Dashboard, icon = Icons.Filled.Home, label = "Home"),
    BottomNavItem(Screen.DiagnosticHub, icon = Icons.Filled.Analytics, label = "Scan"),
    BottomNavItem(Screen.LeroyHub, iconRes = R.drawable.ic_leroy_volt, label = "Leroy"),
    BottomNavItem(Screen.Sessions, icon = Icons.Filled.History, label = "Sessions"),
    BottomNavItem(Screen.Settings, icon = Icons.Filled.Settings, label = "Settings"),
)

/**
 * Return the appropriate bottom-nav tabs based on the caller's product mode.
 * Leroy is always the center tab regardless of mode.
 *
 *   Scanner-only (5) : Home | Scan    | Leroy | Sessions  | Settings
 *   Full access  (7) : Home | Scan    | Sessions | Leroy | Board | Customers | Settings
 *   Shop-only    (7) : Home | Sessions | Board | Leroy | Customers | Schedule | Settings
 */
fun bottomNavItemsFor(features: ShopFeatures): List<BottomNavItem> {
    val scanner = features.scanner_enabled
    val shop = features.shop_enabled
    return when {
        // 7 tabs — Leroy at index 3 (dead center)
        shop && scanner -> listOf(
            BottomNavItem(Screen.Dashboard, Icons.Filled.Home, label = "Home"),
            BottomNavItem(Screen.DiagnosticHub, Icons.Filled.Analytics, label = "Scan"),
            BottomNavItem(Screen.Sessions, Icons.Filled.History, label = "Sessions"),
            BottomNavItem(Screen.LeroyHub, iconRes = R.drawable.ic_leroy_volt, label = "Leroy"),
            BottomNavItem(Screen.WorkflowBoard, Icons.Filled.ViewColumn, label = "Board"),
            BottomNavItem(Screen.Customers, Icons.Filled.People, label = "Customers"),
            BottomNavItem(Screen.Settings, Icons.Filled.Settings, label = "Settings"),
        )
        // 7 tabs — Leroy at index 3 (dead center)
        shop -> listOf(
            BottomNavItem(Screen.Dashboard, Icons.Filled.Home, label = "Home"),
            BottomNavItem(Screen.Sessions, Icons.Filled.History, label = "Sessions"),
            BottomNavItem(Screen.WorkflowBoard, Icons.Filled.ViewColumn, label = "Board"),
            BottomNavItem(Screen.LeroyHub, iconRes = R.drawable.ic_leroy_volt, label = "Leroy"),
            BottomNavItem(Screen.Customers, Icons.Filled.People, label = "Customers"),
            BottomNavItem(Screen.AppointmentCalendar, Icons.Filled.CalendarMonth, label = "Schedule"),
            BottomNavItem(Screen.Settings, Icons.Filled.Settings, label = "Settings"),
        )
        // 5 tabs — Leroy at index 2 (dead center)
        else -> bottomNavItems
    }
}
