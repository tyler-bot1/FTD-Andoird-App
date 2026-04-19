package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

// ── Feature flags ───────────────────────────────────────────────────────────

@Serializable
data class ShopFeatures(
    val scanner_enabled: Boolean = true,
    val shop_enabled: Boolean = false,
) {
    val scannerOnly: Boolean get() = scanner_enabled && !shop_enabled
    val shopOnly: Boolean get() = !scanner_enabled && shop_enabled
    val combined: Boolean get() = scanner_enabled && shop_enabled
}

// ── Customer ────────────────────────────────────────────────────────────────

@Serializable
data class Customer(
    val id: Int,
    val shopId: Int,
    val firstName: String,
    val lastName: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val city: String? = null,
    val state: String? = null,
    val zip: String? = null,
    val notes: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
) {
    val displayName: String get() = listOfNotNull(firstName, lastName).joinToString(" ").trim().ifEmpty { "—" }
}

@Serializable
data class CustomerListResponse(
    val items: List<Customer>,
    val limit: Int = 100,
    val offset: Int = 0,
    val hasMore: Boolean = false,
)

@Serializable
data class CreateCustomerRequest(
    val firstName: String,
    val lastName: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val city: String? = null,
    val state: String? = null,
    val zip: String? = null,
    val notes: String? = null,
)

@Serializable
data class UpdateCustomerRequest(
    val firstName: String? = null,
    val lastName: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val city: String? = null,
    val state: String? = null,
    val zip: String? = null,
    val notes: String? = null,
)

// ── Vehicle ─────────────────────────────────────────────────────────────────

@Serializable
data class Vehicle(
    val id: Int,
    val shopId: Int,
    val customerId: Int? = null,
    val vin: String? = null,
    val year: Int? = null,
    val make: String? = null,
    val model: String? = null,
    val trim: String? = null,
    val engine: String? = null,
    val transmission: String? = null,
    val mileageLast: Int? = null,
    val licensePlate: String? = null,
    val licenseState: String? = null,
    val color: String? = null,
    val notes: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
) {
    val displayTitle: String
        get() = listOfNotNull(year?.toString(), make, model).joinToString(" ").trim().ifEmpty { "Vehicle #$id" }
}

@Serializable
data class CreateVehicleRequest(
    val customerId: Int? = null,
    val vin: String? = null,
    val year: Int? = null,
    val make: String? = null,
    val model: String? = null,
    val trim: String? = null,
    val engine: String? = null,
    val transmission: String? = null,
    val mileageLast: Int? = null,
    val licensePlate: String? = null,
    val licenseState: String? = null,
    val color: String? = null,
    val notes: String? = null,
)

// ── Repair Order ────────────────────────────────────────────────────────────

object RepairOrderStatus {
    const val ARRIVED = "arrived"
    const val WAITING_SCAN = "waiting_scan"
    const val SCANNING = "scanning"
    const val TECH_REVIEW = "tech_review"
    const val ADVISOR_REVIEW = "advisor_review"
    const val WAITING_APPROVAL = "waiting_approval"
    const val APPROVED = "approved"
    const val IN_REPAIR = "in_repair"
    const val QC_VERIFICATION = "qc_verification"
    const val READY_PICKUP = "ready_pickup"
    const val CLOSED = "closed"
    const val ON_HOLD = "on_hold"

    val boardOrder = listOf(
        ARRIVED, WAITING_SCAN, SCANNING, TECH_REVIEW, ADVISOR_REVIEW,
        WAITING_APPROVAL, APPROVED, IN_REPAIR, QC_VERIFICATION, READY_PICKUP, ON_HOLD,
    )

    fun displayName(status: String): String = when (status) {
        ARRIVED -> "Arrived"
        WAITING_SCAN -> "Waiting Scan"
        SCANNING -> "Scanning"
        TECH_REVIEW -> "Tech Review"
        ADVISOR_REVIEW -> "Advisor Review"
        WAITING_APPROVAL -> "Waiting Approval"
        APPROVED -> "Approved"
        IN_REPAIR -> "In Repair"
        QC_VERIFICATION -> "QC Check"
        READY_PICKUP -> "Ready for Pickup"
        CLOSED -> "Closed"
        ON_HOLD -> "On Hold"
        else -> status.replace("_", " ").replaceFirstChar { it.uppercase() }
    }
}

@Serializable
data class RepairOrder(
    val id: Int,
    val shopId: Int,
    val orderNumber: Int,
    val vehicleId: Int? = null,
    val customerId: Int? = null,
    val sessionId: Int? = null,
    val status: String = RepairOrderStatus.ARRIVED,
    val assignedTechId: Int? = null,
    val assignedAdvisorId: Int? = null,
    val bayNumber: String? = null,
    val customerConcern: String? = null,
    val internalNotes: String? = null,
    val isWaiter: Boolean = false,
    val promisedTime: String? = null,
    val createdBy: Int? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val closedAt: String? = null,
)

@Serializable
data class RepairOrderSummary(
    val id: Int,
    val orderNumber: Int,
    val shopId: Int? = null,
    val status: String,
    val bayNumber: String? = null,
    val customerConcern: String? = null,
    val isWaiter: Boolean = false,
    val promisedTime: String? = null,
    val assignedTechId: Int? = null,
    val assignedAdvisorId: Int? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val closedAt: String? = null,
    val vehicleId: Int? = null,
    val vehicleYear: Int? = null,
    val vehicleMake: String? = null,
    val vehicleModel: String? = null,
    val vehicleVin: String? = null,
    val vehiclePlate: String? = null,
    val customerId: Int? = null,
    val customerFirstName: String? = null,
    val customerLastName: String? = null,
    val customerPhone: String? = null,
    val techDisplayName: String? = null,
    val photoCount: Int = 0,
) {
    val vehicleLabel: String
        get() = listOfNotNull(vehicleYear?.toString(), vehicleMake, vehicleModel).joinToString(" ").trim().ifEmpty { "Unassigned vehicle" }
    val customerLabel: String
        get() = listOfNotNull(customerFirstName, customerLastName).joinToString(" ").trim().ifEmpty { "Walk-in" }
}

@Serializable
data class BoardSummary(
    val columns: List<String>,
    val grouped: Map<String, List<RepairOrderSummary>>,
)

@Serializable
data class InlineCustomer(
    val firstName: String,
    val lastName: String? = null,
    val phone: String? = null,
    val email: String? = null,
)

@Serializable
data class InlineVehicle(
    val vin: String? = null,
    val year: Int? = null,
    val make: String? = null,
    val model: String? = null,
    val licensePlate: String? = null,
    val color: String? = null,
)

@Serializable
data class CreateRepairOrderRequest(
    val shopId: Int? = null,
    val customerId: Int? = null,
    val customer: InlineCustomer? = null,
    val vehicleId: Int? = null,
    val vehicle: InlineVehicle? = null,
    val sessionId: Int? = null,
    val status: String? = null,
    val assignedTechId: Int? = null,
    val assignedAdvisorId: Int? = null,
    val bayNumber: String? = null,
    val customerConcern: String? = null,
    val internalNotes: String? = null,
    val isWaiter: Boolean = false,
    val promisedTime: String? = null,
)

@Serializable
data class UpdateRepairOrderRequest(
    val vehicleId: Int? = null,
    val customerId: Int? = null,
    val sessionId: Int? = null,
    val assignedTechId: Int? = null,
    val assignedAdvisorId: Int? = null,
    val bayNumber: String? = null,
    val customerConcern: String? = null,
    val internalNotes: String? = null,
    val isWaiter: Boolean? = null,
    val promisedTime: String? = null,
)

@Serializable
data class ChangeStatusRequest(
    val status: String,
    val reason: String? = null,
)

@Serializable
data class RepairOrderEvent(
    val id: Int,
    val repairOrderId: Int,
    val eventType: String,
    val fromStatus: String? = null,
    val toStatus: String? = null,
    val actorId: Int? = null,
    val metadata: kotlinx.serialization.json.JsonElement? = null,
    val createdAt: String? = null,
)

@Serializable
data class LinkedSessionSummary(
    val id: Int,
    val title: String,
    val status: String,
    val aiSummary: String? = null,
    val createdAt: String? = null,
    val completedAt: String? = null,
)

@Serializable
data class RepairOrderDetail(
    val repairOrder: RepairOrder,
    val vehicle: Vehicle? = null,
    val customer: Customer? = null,
    val events: List<RepairOrderEvent> = emptyList(),
    val findings: List<DiagnosticFinding> = emptyList(),
    val sessions: List<LinkedSessionSummary> = emptyList(),
    val authorizations: List<AuthorizationSummary> = emptyList(),
    val notificationHistory: List<NotificationLogEntry> = emptyList(),
    val deferredWork: List<DeferredWork> = emptyList(),
    val media: List<RepairOrderMedia> = emptyList(),
    val aiConclusion: AiConclusion? = null,
)

// ── Repair Order Media ──────────────────────────────────────────────────────

@Serializable
data class RepairOrderMedia(
    val id: Int,
    val shopId: Int,
    val repairOrderId: Int,
    val uploadedById: Int? = null,
    val mediaType: String = "photo",
    val storageKey: String,
    val thumbnailKey: String? = null,
    val caption: String? = null,
    val url: String? = null,
    val thumbnailUrl: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class CreateRepairOrderMediaRequest(
    val mediaType: String = "photo",
    val filename: String? = null,
    val caption: String? = null,
    val dataBase64: String? = null,
)

@Serializable
data class UpdateRepairOrderMediaRequest(
    val caption: String? = null,
)

// ── Findings ────────────────────────────────────────────────────────────────

object FindingSource {
    const val AI_LEROY = "ai_leroy"
    const val TECHNICIAN = "technician"
    const val INSPECTION = "inspection"
    const val CUSTOMER_REPORT = "customer_report"
}

object FindingSeverity {
    const val OK = "ok"
    const val MONITOR = "monitor"
    const val URGENT = "urgent"
    const val SAFETY = "safety"

    fun displayName(s: String): String = when (s) {
        OK -> "OK"
        MONITOR -> "Monitor"
        URGENT -> "Urgent"
        SAFETY -> "Safety"
        else -> s.replaceFirstChar { it.uppercase() }
    }
}

@Serializable
data class DiagnosticFinding(
    val id: Int,
    val shopId: Int,
    val repairOrderId: Int? = null,
    val sessionId: Int? = null,
    val source: String,
    val category: String? = null,
    val severity: String = FindingSeverity.MONITOR,
    val title: String,
    val description: String? = null,
    val evidenceMediaIds: List<String>? = null,
    val confirmedByTech: Boolean = false,
    val confirmedByTechAt: String? = null,
    val aiConfidence: Int? = null,
    val createdBy: Int? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class CreateFindingRequest(
    val repairOrderId: Int? = null,
    val sessionId: Int? = null,
    val source: String,
    val category: String? = null,
    val severity: String = FindingSeverity.MONITOR,
    val title: String,
    val description: String? = null,
    val evidenceMediaIds: List<String>? = null,
    val confirmedByTech: Boolean = false,
    val aiConfidence: Int? = null,
)

@Serializable
data class UpdateFindingRequest(
    val category: String? = null,
    val severity: String? = null,
    val title: String? = null,
    val description: String? = null,
    val evidenceMediaIds: List<String>? = null,
    val confirmedByTech: Boolean? = null,
)

@Serializable
data class ImportAiFindingsRequest(
    val causes: List<AiCause> = emptyList(),
    val recommendations: List<String> = emptyList(),
    val signals: List<String> = emptyList(),
    val sessionId: Int? = null,
)

@Serializable
data class AiCause(
    val title: String,
    val description: String? = null,
    val severity: String? = null,
    val category: String? = null,
    val confidence: Double? = null,
)

@Serializable
data class ImportAiFindingsResponse(
    val created: Int,
    val ids: List<Int>,
)

@Serializable
data class VehicleHistoryResponse(
    val vehicle: Vehicle,
    val orders: List<RepairOrder> = emptyList(),
    val sessions: List<LinkedSessionSummary> = emptyList(),
    val findings: List<DiagnosticFinding> = emptyList(),
)

@Serializable
data class CustomerHistoryResponse(
    val customer: Customer,
    val orders: List<RepairOrderSummary> = emptyList(),
    val totalVisits: Int = 0,
)

// ── AI Conclusion (embedded in RO detail response) ──────────────────────────

@Serializable
data class AiConclusion(
    val summary: String = "",
    val customerSummary: String? = null,
    val urgency: String? = null,
    val driveability: String? = null,
    val safetyRisk: Boolean = false,
    val safetyNotes: String? = null,
    val consequenceIfIgnored: String? = null,
    val confidence: Double = 0.0,
    val rawMarkdown: String? = null,
)

// ── Appointments ────────────────────────────────────────────────────────────

object AppointmentStatus {
    const val SCHEDULED = "scheduled"
    const val CONFIRMED = "confirmed"
    const val ARRIVED = "arrived"
    const val IN_SERVICE = "in_service"
    const val COMPLETED = "completed"
    const val CANCELLED = "cancelled"
    const val NO_SHOW = "no_show"

    fun displayName(status: String): String = when (status) {
        SCHEDULED -> "Scheduled"
        CONFIRMED -> "Confirmed"
        ARRIVED -> "Arrived"
        IN_SERVICE -> "In Service"
        COMPLETED -> "Completed"
        CANCELLED -> "Cancelled"
        NO_SHOW -> "No Show"
        else -> status.replace("_", " ").replaceFirstChar { it.uppercase() }
    }
}

@Serializable
data class Appointment(
    val id: Int,
    val shopId: Int,
    val customerId: Int? = null,
    val vehicleId: Int? = null,
    val repairOrderId: Int? = null,
    val scheduledAt: String,
    val durationMinutes: Int = 60,
    val bayNumber: String? = null,
    val serviceType: String? = null,
    val notes: String? = null,
    val status: String = AppointmentStatus.SCHEDULED,
    val isWaiter: Boolean = false,
    val reminderSentAt: String? = null,
    val createdBy: Int? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    // Joined display fields
    val customerFirstName: String? = null,
    val customerLastName: String? = null,
    val customerPhone: String? = null,
    val vehicleYear: Int? = null,
    val vehicleMake: String? = null,
    val vehicleModel: String? = null,
) {
    val customerLabel: String
        get() = listOfNotNull(customerFirstName, customerLastName).joinToString(" ").trim().ifEmpty { "Walk-in" }
    val vehicleLabel: String
        get() = listOfNotNull(vehicleYear?.toString(), vehicleMake, vehicleModel).joinToString(" ").trim().ifEmpty { "No vehicle" }
}

@Serializable
data class CreateAppointmentRequest(
    val customerId: Int? = null,
    val customer: InlineCustomer? = null,
    val vehicleId: Int? = null,
    val vehicle: InlineVehicle? = null,
    val scheduledAt: String,
    val durationMinutes: Int = 60,
    val bayNumber: String? = null,
    val serviceType: String? = null,
    val notes: String? = null,
    val isWaiter: Boolean = false,
)

@Serializable
data class UpdateAppointmentRequest(
    val customerId: Int? = null,
    val vehicleId: Int? = null,
    val scheduledAt: String? = null,
    val durationMinutes: Int? = null,
    val bayNumber: String? = null,
    val serviceType: String? = null,
    val notes: String? = null,
    val status: String? = null,
    val isWaiter: Boolean? = null,
)

@Serializable
data class AppointmentCalendarDay(
    val date: String,
    val bays: List<String>,
    val byBay: Map<String, List<Appointment>>,
    val unassigned: List<Appointment>,
)
