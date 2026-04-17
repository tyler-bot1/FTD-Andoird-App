package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.api.FtdShopApiService
import com.fullthrottlediag.app.core.model.BoardSummary
import com.fullthrottlediag.app.core.model.ChangeStatusRequest
import com.fullthrottlediag.app.core.model.CreateCustomerRequest
import com.fullthrottlediag.app.core.model.CreateFindingRequest
import com.fullthrottlediag.app.core.model.CreateRepairOrderRequest
import com.fullthrottlediag.app.core.model.CreateVehicleRequest
import com.fullthrottlediag.app.core.model.Customer
import com.fullthrottlediag.app.core.model.CustomerHistoryResponse
import com.fullthrottlediag.app.core.model.DiagnosticFinding
import com.fullthrottlediag.app.core.model.ImportAiFindingsRequest
import com.fullthrottlediag.app.core.model.ImportAiFindingsResponse
import com.fullthrottlediag.app.core.model.RepairOrder
import com.fullthrottlediag.app.core.model.RepairOrderDetail
import com.fullthrottlediag.app.core.model.RepairOrderSummary
import com.fullthrottlediag.app.core.model.UpdateCustomerRequest
import com.fullthrottlediag.app.core.model.UpdateFindingRequest
import com.fullthrottlediag.app.core.model.UpdateRepairOrderRequest
import com.fullthrottlediag.app.core.model.Vehicle
import com.fullthrottlediag.app.core.model.VehicleHistoryResponse
import com.fullthrottlediag.app.core.model.Inspection
import com.fullthrottlediag.app.core.model.InspectionDetail
import com.fullthrottlediag.app.core.model.InspectionMedia
import com.fullthrottlediag.app.core.model.CreateInspectionRequest
import com.fullthrottlediag.app.core.model.UpdateInspectionRequest
import com.fullthrottlediag.app.core.model.CreateInspectionFindingRequest
import com.fullthrottlediag.app.core.model.CreateInspectionMediaRequest
import com.fullthrottlediag.app.core.model.SendInspectionRequest
import com.fullthrottlediag.app.core.model.SendInspectionResponse
import com.fullthrottlediag.app.core.model.Estimate
import com.fullthrottlediag.app.core.model.CreateEstimateRequest
import com.fullthrottlediag.app.core.model.UpdateEstimateRequest
import com.fullthrottlediag.app.core.model.SendEstimateResponse
import com.fullthrottlediag.app.core.model.Invoice
import com.fullthrottlediag.app.core.model.CreateInvoiceRequest
import com.fullthrottlediag.app.core.model.UpdateInvoiceRequest
import com.fullthrottlediag.app.core.model.PayInvoiceRequest
import com.fullthrottlediag.app.core.model.NotificationLogEntry
import com.fullthrottlediag.app.core.model.SendNotificationRequest
import com.fullthrottlediag.app.core.model.SendNotificationResponse
import com.fullthrottlediag.app.core.model.DeferredWork
import com.fullthrottlediag.app.core.model.CreateDeferredWorkRequest
import com.fullthrottlediag.app.core.model.UpdateDeferredWorkRequest
import com.fullthrottlediag.app.core.model.Appointment
import com.fullthrottlediag.app.core.model.AppointmentCalendarDay
import com.fullthrottlediag.app.core.model.CreateAppointmentRequest
import com.fullthrottlediag.app.core.model.UpdateAppointmentRequest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ShopRepository @Inject constructor(
    private val api: FtdShopApiService,
) {
    // ── Repair Orders ───────────────────────────────────────────────────────

    suspend fun getBoardSummary(): Result<BoardSummary> = runCatching {
        val res = api.getBoardSummary()
        if (!res.isSuccessful) error("Board load failed: ${res.code()}")
        res.body() ?: error("Empty board response")
    }

    suspend fun getRepairOrders(
        status: String? = null,
        techId: Int? = null,
        advisorId: Int? = null,
        sessionId: Int? = null,
    ): Result<List<RepairOrderSummary>> = runCatching {
        val res = api.getRepairOrders(status = status, techId = techId, advisorId = advisorId, sessionId = sessionId)
        if (!res.isSuccessful) error("Repair orders load failed: ${res.code()}")
        res.body() ?: emptyList()
    }

    suspend fun findRepairOrderBySessionId(sessionId: Int): Result<RepairOrderSummary?> = runCatching {
        val res = api.getRepairOrders(sessionId = sessionId, limit = 1)
        if (!res.isSuccessful) error("RO lookup failed: ${res.code()}")
        res.body()?.firstOrNull()
    }

    suspend fun createRepairOrder(body: CreateRepairOrderRequest): Result<RepairOrder> = runCatching {
        val res = api.createRepairOrder(body)
        if (!res.isSuccessful) error("Create RO failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun getRepairOrder(id: Int): Result<RepairOrderDetail> = runCatching {
        val res = api.getRepairOrder(id)
        if (!res.isSuccessful) error("RO detail load failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun updateRepairOrder(id: Int, body: UpdateRepairOrderRequest): Result<RepairOrder> = runCatching {
        val res = api.updateRepairOrder(id, body)
        if (!res.isSuccessful) error("RO update failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun changeStatus(id: Int, status: String, reason: String? = null): Result<RepairOrder> = runCatching {
        val res = api.changeRepairOrderStatus(id, ChangeStatusRequest(status = status, reason = reason))
        if (!res.isSuccessful) error("Status change failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun deleteRepairOrder(id: Int): Result<Unit> = runCatching {
        val res = api.deleteRepairOrder(id)
        if (!res.isSuccessful && res.code() != 204) error("Delete RO failed: ${res.code()}")
    }

    suspend fun importAiFindings(
        repairOrderId: Int,
        body: ImportAiFindingsRequest,
    ): Result<ImportAiFindingsResponse> = runCatching {
        val res = api.importAiFindings(repairOrderId, body)
        if (!res.isSuccessful) error("AI import failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    // ── Customers ───────────────────────────────────────────────────────────

    suspend fun getCustomers(query: String? = null): Result<List<Customer>> = runCatching {
        val res = api.getCustomers(q = query)
        if (!res.isSuccessful) error("Customers load failed: ${res.code()}")
        res.body() ?: emptyList()
    }

    suspend fun createCustomer(body: CreateCustomerRequest): Result<Customer> = runCatching {
        val res = api.createCustomer(body)
        if (!res.isSuccessful) error("Create customer failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun getCustomer(id: Int): Result<Customer> = runCatching {
        val res = api.getCustomer(id)
        if (!res.isSuccessful) error("Customer load failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun updateCustomer(id: Int, body: UpdateCustomerRequest): Result<Customer> = runCatching {
        val res = api.updateCustomer(id, body)
        if (!res.isSuccessful) error("Update customer failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun getCustomerHistory(id: Int): Result<CustomerHistoryResponse> = runCatching {
        val res = api.getCustomerHistory(id)
        if (!res.isSuccessful) error("Customer history failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    // ── Vehicles ────────────────────────────────────────────────────────────

    suspend fun getVehicles(query: String? = null, customerId: Int? = null): Result<List<Vehicle>> = runCatching {
        val res = api.getVehicles(q = query, customerId = customerId)
        if (!res.isSuccessful) error("Vehicles load failed: ${res.code()}")
        res.body() ?: emptyList()
    }

    suspend fun createVehicle(body: CreateVehicleRequest): Result<Vehicle> = runCatching {
        val res = api.createVehicle(body)
        if (!res.isSuccessful) error("Create vehicle failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun getVehicle(id: Int): Result<Vehicle> = runCatching {
        val res = api.getVehicle(id)
        if (!res.isSuccessful) error("Vehicle load failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun getVehicleHistory(id: Int): Result<VehicleHistoryResponse> = runCatching {
        val res = api.getVehicleHistory(id)
        if (!res.isSuccessful) error("Vehicle history failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun lookupVehicleByVin(vin: String): Result<List<Vehicle>> = runCatching {
        val res = api.lookupVehicleByVin(vin)
        if (!res.isSuccessful) error("VIN lookup failed: ${res.code()}")
        res.body() ?: emptyList()
    }

    // ── Findings ────────────────────────────────────────────────────────────

    suspend fun getFindings(repairOrderId: Int? = null, sessionId: Int? = null): Result<List<DiagnosticFinding>> = runCatching {
        val res = api.getFindings(repairOrderId = repairOrderId, sessionId = sessionId)
        if (!res.isSuccessful) error("Findings load failed: ${res.code()}")
        res.body() ?: emptyList()
    }

    suspend fun createFinding(body: CreateFindingRequest): Result<DiagnosticFinding> = runCatching {
        val res = api.createFinding(body)
        if (!res.isSuccessful) error("Create finding failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun updateFinding(id: Int, body: UpdateFindingRequest): Result<DiagnosticFinding> = runCatching {
        val res = api.updateFinding(id, body)
        if (!res.isSuccessful) error("Update finding failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun deleteFinding(id: Int): Result<Unit> = runCatching {
        val res = api.deleteFinding(id)
        if (!res.isSuccessful && res.code() != 204) error("Delete finding failed: ${res.code()}")
    }

    // ── Inspections ──────────────────────────────────────────────────────────

    suspend fun createInspection(body: CreateInspectionRequest): Result<Inspection> = runCatching {
        val res = api.createInspection(body)
        if (!res.isSuccessful) error("Create inspection failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun getInspection(id: Int): Result<InspectionDetail> = runCatching {
        val res = api.getInspection(id)
        if (!res.isSuccessful) error("Inspection load failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun updateInspection(id: Int, body: UpdateInspectionRequest): Result<Inspection> = runCatching {
        val res = api.updateInspection(id, body)
        if (!res.isSuccessful) error("Inspection update failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun addInspectionFinding(inspectionId: Int, body: CreateInspectionFindingRequest): Result<DiagnosticFinding> = runCatching {
        val res = api.addInspectionFinding(inspectionId, body)
        if (!res.isSuccessful) error("Add finding failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun addInspectionMedia(inspectionId: Int, body: CreateInspectionMediaRequest): Result<InspectionMedia> = runCatching {
        val res = api.addInspectionMedia(inspectionId, body)
        if (!res.isSuccessful) error("Add media failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun sendInspection(id: Int, body: SendInspectionRequest): Result<SendInspectionResponse> = runCatching {
        val res = api.sendInspection(id, body)
        if (!res.isSuccessful) error("Send inspection failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    // ── Estimates ────────────────────────────────────────────────────────────

    suspend fun createEstimate(repairOrderId: Int, body: CreateEstimateRequest): Result<Estimate> = runCatching {
        val res = api.createEstimate(repairOrderId, body)
        if (!res.isSuccessful) error("Create estimate failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun getEstimate(id: Int): Result<Estimate> = runCatching {
        val res = api.getEstimate(id)
        if (!res.isSuccessful) error("Estimate load failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun updateEstimate(id: Int, body: UpdateEstimateRequest): Result<Estimate> = runCatching {
        val res = api.updateEstimate(id, body)
        if (!res.isSuccessful) error("Estimate update failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun sendEstimate(id: Int): Result<SendEstimateResponse> = runCatching {
        val res = api.sendEstimate(id)
        if (!res.isSuccessful) error("Send estimate failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun deleteEstimate(id: Int): Result<Unit> = runCatching {
        val res = api.deleteEstimate(id)
        if (!res.isSuccessful && res.code() != 204) error("Delete estimate failed: ${res.code()}")
    }

    // ── Invoices ─────────────────────────────────────────────────────────────

    suspend fun createInvoice(repairOrderId: Int, body: CreateInvoiceRequest = CreateInvoiceRequest()): Result<Invoice> = runCatching {
        val res = api.createInvoice(repairOrderId, body)
        if (!res.isSuccessful) error("Create invoice failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun getInvoice(id: Int): Result<Invoice> = runCatching {
        val res = api.getInvoice(id)
        if (!res.isSuccessful) error("Invoice load failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun updateInvoice(id: Int, body: UpdateInvoiceRequest): Result<Invoice> = runCatching {
        val res = api.updateInvoice(id, body)
        if (!res.isSuccessful) error("Invoice update failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun finalizeInvoice(id: Int): Result<Unit> = runCatching {
        val res = api.finalizeInvoice(id)
        if (!res.isSuccessful) error("Finalize invoice failed: ${res.code()}")
    }

    suspend fun payInvoice(id: Int, body: PayInvoiceRequest): Result<Unit> = runCatching {
        val res = api.payInvoice(id, body)
        if (!res.isSuccessful) error("Pay invoice failed: ${res.code()}")
    }

    suspend fun voidInvoice(id: Int): Result<Unit> = runCatching {
        val res = api.voidInvoice(id)
        if (!res.isSuccessful) error("Void invoice failed: ${res.code()}")
    }

    // ── Notifications ────────────────────────────────────────────────────────

    suspend fun notifyCustomer(repairOrderId: Int, body: SendNotificationRequest): Result<SendNotificationResponse> = runCatching {
        val res = api.notifyCustomer(repairOrderId, body)
        if (!res.isSuccessful) error("Notify failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun getNotificationHistory(repairOrderId: Int): Result<List<NotificationLogEntry>> = runCatching {
        val res = api.getNotificationHistory(repairOrderId)
        if (!res.isSuccessful) error("Notification history failed: ${res.code()}")
        res.body() ?: emptyList()
    }

    // ── Deferred Work ────────────────────────────────────────────────────────

    suspend fun getVehicleDeferredWork(vehicleId: Int): Result<List<DeferredWork>> = runCatching {
        val res = api.getVehicleDeferredWork(vehicleId)
        if (!res.isSuccessful) error("Deferred work load failed: ${res.code()}")
        res.body() ?: emptyList()
    }

    suspend fun getCustomerDeferredWork(customerId: Int): Result<List<DeferredWork>> = runCatching {
        val res = api.getCustomerDeferredWork(customerId)
        if (!res.isSuccessful) error("Deferred work load failed: ${res.code()}")
        res.body() ?: emptyList()
    }

    suspend fun createDeferredWork(body: CreateDeferredWorkRequest): Result<DeferredWork> = runCatching {
        val res = api.createDeferredWork(body)
        if (!res.isSuccessful) error("Create deferred work failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun updateDeferredWork(id: Int, body: UpdateDeferredWorkRequest): Result<DeferredWork> = runCatching {
        val res = api.updateDeferredWork(id, body)
        if (!res.isSuccessful) error("Update deferred work failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    // ── Appointments ─────────────────────────────────────────────────────────

    suspend fun getAppointments(
        from: String? = null,
        to: String? = null,
        status: String? = null,
        customerId: Int? = null,
        vehicleId: Int? = null,
    ): Result<List<Appointment>> = runCatching {
        val res = api.getAppointments(
            from = from, to = to, status = status,
            customerId = customerId, vehicleId = vehicleId,
        )
        if (!res.isSuccessful) error("Appointments load failed: ${res.code()}")
        res.body() ?: emptyList()
    }

    suspend fun getAppointmentCalendar(date: String): Result<AppointmentCalendarDay> = runCatching {
        val res = api.getAppointmentCalendar(date)
        if (!res.isSuccessful) error("Calendar load failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun createAppointment(body: CreateAppointmentRequest): Result<Appointment> = runCatching {
        val res = api.createAppointment(body)
        if (!res.isSuccessful) error("Create appointment failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun getAppointment(id: Int): Result<Appointment> = runCatching {
        val res = api.getAppointment(id)
        if (!res.isSuccessful) error("Appointment load failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun updateAppointment(id: Int, body: UpdateAppointmentRequest): Result<Appointment> = runCatching {
        val res = api.updateAppointment(id, body)
        if (!res.isSuccessful) error("Update appointment failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }

    suspend fun deleteAppointment(id: Int): Result<Unit> = runCatching {
        val res = api.deleteAppointment(id)
        if (!res.isSuccessful && res.code() != 204) error("Delete appointment failed: ${res.code()}")
    }

    suspend fun convertAppointmentToRepairOrder(id: Int): Result<RepairOrder> = runCatching {
        val res = api.convertAppointmentToRepairOrder(id)
        if (!res.isSuccessful) error("Convert to RO failed: ${res.code()}")
        res.body() ?: error("Empty response")
    }
}
