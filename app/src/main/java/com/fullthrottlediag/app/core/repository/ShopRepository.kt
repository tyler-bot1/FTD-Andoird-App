package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.api.FtdShopApiService
import com.fullthrottlediag.app.core.model.Appointment
import com.fullthrottlediag.app.core.model.AppointmentCalendarDay
import com.fullthrottlediag.app.core.model.BoardSummary
import com.fullthrottlediag.app.core.model.ChangeStatusRequest
import com.fullthrottlediag.app.core.model.CreateAppointmentRequest
import com.fullthrottlediag.app.core.model.CreateCustomerRequest
import com.fullthrottlediag.app.core.model.CreateDeferredWorkRequest
import com.fullthrottlediag.app.core.model.CreateEstimateRequest
import com.fullthrottlediag.app.core.model.CreateFindingRequest
import com.fullthrottlediag.app.core.model.CreateInspectionFindingRequest
import com.fullthrottlediag.app.core.model.CreateInspectionMediaRequest
import com.fullthrottlediag.app.core.model.CreateInspectionRequest
import com.fullthrottlediag.app.core.model.CreateInvoiceRequest
import com.fullthrottlediag.app.core.model.CreateRepairOrderMediaRequest
import com.fullthrottlediag.app.core.model.CreateRepairOrderRequest
import com.fullthrottlediag.app.core.model.CreateVehicleRequest
import com.fullthrottlediag.app.core.model.Customer
import com.fullthrottlediag.app.core.model.CustomerHistoryResponse
import com.fullthrottlediag.app.core.model.CustomerListResponse
import com.fullthrottlediag.app.core.model.DeferredWork
import com.fullthrottlediag.app.core.model.DiagnosticFinding
import com.fullthrottlediag.app.core.model.Estimate
import com.fullthrottlediag.app.core.model.ImportAiFindingsRequest
import com.fullthrottlediag.app.core.model.ImportAiFindingsResponse
import com.fullthrottlediag.app.core.model.Inspection
import com.fullthrottlediag.app.core.model.InspectionDetail
import com.fullthrottlediag.app.core.model.InspectionMedia
import com.fullthrottlediag.app.core.model.Invoice
import com.fullthrottlediag.app.core.model.NotificationLogEntry
import com.fullthrottlediag.app.core.model.PayInvoiceRequest
import com.fullthrottlediag.app.core.model.RepairOrder
import com.fullthrottlediag.app.core.model.RepairOrderDetail
import com.fullthrottlediag.app.core.model.RepairOrderMedia
import com.fullthrottlediag.app.core.model.RepairOrderSummary
import com.fullthrottlediag.app.core.model.SendEstimateResponse
import com.fullthrottlediag.app.core.model.SendInspectionRequest
import com.fullthrottlediag.app.core.model.SendInspectionResponse
import com.fullthrottlediag.app.core.model.SendNotificationRequest
import com.fullthrottlediag.app.core.model.SendNotificationResponse
import com.fullthrottlediag.app.core.model.UpdateAppointmentRequest
import com.fullthrottlediag.app.core.model.UpdateCustomerRequest
import com.fullthrottlediag.app.core.model.UpdateDeferredWorkRequest
import com.fullthrottlediag.app.core.model.UpdateEstimateRequest
import com.fullthrottlediag.app.core.model.UpdateFindingRequest
import com.fullthrottlediag.app.core.model.UpdateInspectionRequest
import com.fullthrottlediag.app.core.model.UpdateInvoiceRequest
import com.fullthrottlediag.app.core.model.UpdateRepairOrderMediaRequest
import com.fullthrottlediag.app.core.model.UpdateRepairOrderRequest
import com.fullthrottlediag.app.core.model.Vehicle
import com.fullthrottlediag.app.core.model.VehicleHistoryResponse
import com.fullthrottlediag.app.core.util.FtdResult
import com.fullthrottlediag.app.core.util.safeCall
import javax.inject.Inject
import javax.inject.Singleton

/**
 * All network calls return [FtdResult] — never throw. The repository catches
 * Retrofit/OkHttp exceptions and classifies them into transient (network,
 * server 5xx, auth expired) vs terminal (bad request, not found, unknown
 * state) so call-site UI can choose to retry vs show a hard error.
 *
 * Pagination defaults to the first page with a capped [DEFAULT_PAGE_LIMIT] so
 * the board/customer list screens can't accidentally pull a 10k-row response.
 * See [getCustomers] / [getBoardSummary].
 */
@Singleton
class ShopRepository @Inject constructor(
    private val api: FtdShopApiService,
) {
    // ── Repair Orders ───────────────────────────────────────────────────────

    suspend fun getBoardSummary(): FtdResult<BoardSummary> =
        safeCall("getBoardSummary") { api.getBoardSummary() }

    suspend fun getRepairOrders(
        status: String? = null,
        techId: Int? = null,
        advisorId: Int? = null,
        sessionId: Int? = null,
        limit: Int = DEFAULT_PAGE_LIMIT,
    ): FtdResult<List<RepairOrderSummary>> =
        safeCall("getRepairOrders", emptyBodyFallback = emptyList()) {
            api.getRepairOrders(
                status = status,
                techId = techId,
                advisorId = advisorId,
                sessionId = sessionId,
                limit = limit.coerceIn(1, MAX_PAGE_LIMIT),
            )
        }

    suspend fun findRepairOrderBySessionId(sessionId: Int): FtdResult<RepairOrderSummary?> =
        when (val res = getRepairOrders(sessionId = sessionId, limit = 1)) {
            is FtdResult.Success -> FtdResult.Success(res.data.firstOrNull())
            is FtdResult.Error -> res
            is FtdResult.Loading -> res
        }

    suspend fun createRepairOrder(body: CreateRepairOrderRequest): FtdResult<RepairOrder> =
        safeCall("createRepairOrder") { api.createRepairOrder(body) }

    suspend fun getRepairOrder(id: Int): FtdResult<RepairOrderDetail> =
        safeCall("getRepairOrder") { api.getRepairOrder(id) }

    suspend fun updateRepairOrder(id: Int, body: UpdateRepairOrderRequest): FtdResult<RepairOrder> =
        safeCall("updateRepairOrder") { api.updateRepairOrder(id, body) }

    suspend fun changeStatus(id: Int, status: String, reason: String? = null): FtdResult<RepairOrder> =
        safeCall("changeStatus") {
            api.changeRepairOrderStatus(id, ChangeStatusRequest(status = status, reason = reason))
        }

    suspend fun deleteRepairOrder(id: Int): FtdResult<Unit> =
        safeCall("deleteRepairOrder") { api.deleteRepairOrder(id) }.map { }

    suspend fun importAiFindings(
        repairOrderId: Int,
        body: ImportAiFindingsRequest,
    ): FtdResult<ImportAiFindingsResponse> =
        safeCall("importAiFindings") { api.importAiFindings(repairOrderId, body) }

    // ── Repair Order Media ──────────────────────────────────────────────────

    suspend fun getRepairOrderMedia(repairOrderId: Int): FtdResult<List<RepairOrderMedia>> =
        safeCall("getRepairOrderMedia", emptyBodyFallback = emptyList()) {
            api.getRepairOrderMedia(repairOrderId)
        }

    suspend fun addRepairOrderMedia(
        repairOrderId: Int,
        body: CreateRepairOrderMediaRequest,
    ): FtdResult<RepairOrderMedia> =
        safeCall("addRepairOrderMedia") { api.addRepairOrderMedia(repairOrderId, body) }

    suspend fun updateRepairOrderMediaCaption(
        repairOrderId: Int,
        mediaId: Int,
        caption: String?,
    ): FtdResult<RepairOrderMedia> =
        safeCall("updateRepairOrderMediaCaption") {
            api.updateRepairOrderMedia(
                repairOrderId,
                mediaId,
                UpdateRepairOrderMediaRequest(caption = caption),
            )
        }

    suspend fun deleteRepairOrderMedia(repairOrderId: Int, mediaId: Int): FtdResult<Unit> =
        safeCall("deleteRepairOrderMedia") {
            api.deleteRepairOrderMedia(repairOrderId, mediaId)
        }.map { }

    // ── Customers ───────────────────────────────────────────────────────────

    suspend fun getCustomers(
        query: String? = null,
        limit: Int = DEFAULT_PAGE_LIMIT,
    ): FtdResult<List<Customer>> =
        safeCall("getCustomers", emptyBodyFallback = CustomerListResponse(items = emptyList())) {
            api.getCustomers(q = query, limit = limit.coerceIn(1, MAX_PAGE_LIMIT))
        }.map { it.items }

    suspend fun createCustomer(body: CreateCustomerRequest): FtdResult<Customer> =
        safeCall("createCustomer") { api.createCustomer(body) }

    suspend fun getCustomer(id: Int): FtdResult<Customer> =
        safeCall("getCustomer") { api.getCustomer(id) }

    suspend fun updateCustomer(id: Int, body: UpdateCustomerRequest): FtdResult<Customer> =
        safeCall("updateCustomer") { api.updateCustomer(id, body) }

    suspend fun getCustomerHistory(id: Int): FtdResult<CustomerHistoryResponse> =
        safeCall("getCustomerHistory") { api.getCustomerHistory(id) }

    // ── Vehicles ────────────────────────────────────────────────────────────

    suspend fun getVehicles(query: String? = null, customerId: Int? = null): FtdResult<List<Vehicle>> =
        safeCall("getVehicles", emptyBodyFallback = emptyList()) {
            api.getVehicles(q = query, customerId = customerId)
        }

    suspend fun createVehicle(body: CreateVehicleRequest): FtdResult<Vehicle> =
        safeCall("createVehicle") { api.createVehicle(body) }

    suspend fun getVehicle(id: Int): FtdResult<Vehicle> =
        safeCall("getVehicle") { api.getVehicle(id) }

    suspend fun getVehicleHistory(id: Int): FtdResult<VehicleHistoryResponse> =
        safeCall("getVehicleHistory") { api.getVehicleHistory(id) }

    suspend fun lookupVehicleByVin(vin: String): FtdResult<List<Vehicle>> =
        safeCall("lookupVehicleByVin", emptyBodyFallback = emptyList()) { api.lookupVehicleByVin(vin) }

    // ── Findings ────────────────────────────────────────────────────────────

    suspend fun getFindings(repairOrderId: Int? = null, sessionId: Int? = null): FtdResult<List<DiagnosticFinding>> =
        safeCall("getFindings", emptyBodyFallback = emptyList()) {
            api.getFindings(repairOrderId = repairOrderId, sessionId = sessionId)
        }

    suspend fun createFinding(body: CreateFindingRequest): FtdResult<DiagnosticFinding> =
        safeCall("createFinding") { api.createFinding(body) }

    suspend fun updateFinding(id: Int, body: UpdateFindingRequest): FtdResult<DiagnosticFinding> =
        safeCall("updateFinding") { api.updateFinding(id, body) }

    suspend fun deleteFinding(id: Int): FtdResult<Unit> =
        safeCall("deleteFinding") { api.deleteFinding(id) }.map { }

    // ── Inspections ──────────────────────────────────────────────────────────

    suspend fun createInspection(body: CreateInspectionRequest): FtdResult<Inspection> =
        safeCall("createInspection") { api.createInspection(body) }

    suspend fun getInspection(id: Int): FtdResult<InspectionDetail> =
        safeCall("getInspection") { api.getInspection(id) }

    suspend fun updateInspection(id: Int, body: UpdateInspectionRequest): FtdResult<Inspection> =
        safeCall("updateInspection") { api.updateInspection(id, body) }

    suspend fun addInspectionFinding(
        inspectionId: Int,
        body: CreateInspectionFindingRequest,
    ): FtdResult<DiagnosticFinding> =
        safeCall("addInspectionFinding") { api.addInspectionFinding(inspectionId, body) }

    suspend fun addInspectionMedia(
        inspectionId: Int,
        body: CreateInspectionMediaRequest,
    ): FtdResult<InspectionMedia> =
        safeCall("addInspectionMedia") { api.addInspectionMedia(inspectionId, body) }

    suspend fun sendInspection(id: Int, body: SendInspectionRequest): FtdResult<SendInspectionResponse> =
        safeCall("sendInspection") { api.sendInspection(id, body) }

    // ── Estimates ────────────────────────────────────────────────────────────

    suspend fun createEstimate(repairOrderId: Int, body: CreateEstimateRequest): FtdResult<Estimate> =
        safeCall("createEstimate") { api.createEstimate(repairOrderId, body) }

    suspend fun getEstimate(id: Int): FtdResult<Estimate> =
        safeCall("getEstimate") { api.getEstimate(id) }

    suspend fun updateEstimate(id: Int, body: UpdateEstimateRequest): FtdResult<Estimate> =
        safeCall("updateEstimate") { api.updateEstimate(id, body) }

    suspend fun sendEstimate(id: Int): FtdResult<SendEstimateResponse> =
        safeCall("sendEstimate") { api.sendEstimate(id) }

    suspend fun deleteEstimate(id: Int): FtdResult<Unit> =
        safeCall("deleteEstimate") { api.deleteEstimate(id) }.map { }

    // ── Invoices ─────────────────────────────────────────────────────────────

    suspend fun createInvoice(
        repairOrderId: Int,
        body: CreateInvoiceRequest = CreateInvoiceRequest(),
    ): FtdResult<Invoice> =
        safeCall("createInvoice") { api.createInvoice(repairOrderId, body) }

    suspend fun getInvoice(id: Int): FtdResult<Invoice> =
        safeCall("getInvoice") { api.getInvoice(id) }

    suspend fun updateInvoice(id: Int, body: UpdateInvoiceRequest): FtdResult<Invoice> =
        safeCall("updateInvoice") { api.updateInvoice(id, body) }

    suspend fun finalizeInvoice(id: Int): FtdResult<Unit> =
        safeCall("finalizeInvoice") { api.finalizeInvoice(id) }.map { }

    suspend fun payInvoice(id: Int, body: PayInvoiceRequest): FtdResult<Unit> =
        safeCall("payInvoice") { api.payInvoice(id, body) }.map { }

    suspend fun voidInvoice(id: Int): FtdResult<Unit> =
        safeCall("voidInvoice") { api.voidInvoice(id) }.map { }

    // ── Notifications ────────────────────────────────────────────────────────

    suspend fun notifyCustomer(
        repairOrderId: Int,
        body: SendNotificationRequest,
    ): FtdResult<SendNotificationResponse> =
        safeCall("notifyCustomer") { api.notifyCustomer(repairOrderId, body) }

    suspend fun getNotificationHistory(repairOrderId: Int): FtdResult<List<NotificationLogEntry>> =
        safeCall("getNotificationHistory", emptyBodyFallback = emptyList()) {
            api.getNotificationHistory(repairOrderId)
        }

    // ── Deferred Work ────────────────────────────────────────────────────────

    suspend fun getVehicleDeferredWork(vehicleId: Int): FtdResult<List<DeferredWork>> =
        safeCall("getVehicleDeferredWork", emptyBodyFallback = emptyList()) {
            api.getVehicleDeferredWork(vehicleId)
        }

    suspend fun getCustomerDeferredWork(customerId: Int): FtdResult<List<DeferredWork>> =
        safeCall("getCustomerDeferredWork", emptyBodyFallback = emptyList()) {
            api.getCustomerDeferredWork(customerId)
        }

    suspend fun createDeferredWork(body: CreateDeferredWorkRequest): FtdResult<DeferredWork> =
        safeCall("createDeferredWork") { api.createDeferredWork(body) }

    suspend fun updateDeferredWork(id: Int, body: UpdateDeferredWorkRequest): FtdResult<DeferredWork> =
        safeCall("updateDeferredWork") { api.updateDeferredWork(id, body) }

    // ── Appointments ─────────────────────────────────────────────────────────

    suspend fun getAppointments(
        from: String? = null,
        to: String? = null,
        status: String? = null,
        customerId: Int? = null,
        vehicleId: Int? = null,
    ): FtdResult<List<Appointment>> =
        safeCall("getAppointments", emptyBodyFallback = emptyList()) {
            api.getAppointments(
                from = from, to = to, status = status,
                customerId = customerId, vehicleId = vehicleId,
            )
        }

    suspend fun getAppointmentCalendar(date: String): FtdResult<AppointmentCalendarDay> =
        safeCall("getAppointmentCalendar") { api.getAppointmentCalendar(date) }

    suspend fun createAppointment(body: CreateAppointmentRequest): FtdResult<Appointment> =
        safeCall("createAppointment") { api.createAppointment(body) }

    suspend fun getAppointment(id: Int): FtdResult<Appointment> =
        safeCall("getAppointment") { api.getAppointment(id) }

    suspend fun updateAppointment(id: Int, body: UpdateAppointmentRequest): FtdResult<Appointment> =
        safeCall("updateAppointment") { api.updateAppointment(id, body) }

    suspend fun deleteAppointment(id: Int): FtdResult<Unit> =
        safeCall("deleteAppointment") { api.deleteAppointment(id) }.map { }

    suspend fun convertAppointmentToRepairOrder(id: Int): FtdResult<RepairOrder> =
        safeCall("convertAppointmentToRepairOrder") { api.convertAppointmentToRepairOrder(id) }

    companion object {
        const val DEFAULT_PAGE_LIMIT = 100
        const val MAX_PAGE_LIMIT = 500
    }
}
