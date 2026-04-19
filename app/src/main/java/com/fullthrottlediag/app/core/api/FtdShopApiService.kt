package com.fullthrottlediag.app.core.api

import com.fullthrottlediag.app.core.model.BoardSummary
import com.fullthrottlediag.app.core.model.ChangeStatusRequest
import com.fullthrottlediag.app.core.model.CreateCustomerRequest
import com.fullthrottlediag.app.core.model.CreateFindingRequest
import com.fullthrottlediag.app.core.model.CreateRepairOrderRequest
import com.fullthrottlediag.app.core.model.CreateVehicleRequest
import com.fullthrottlediag.app.core.model.Customer
import com.fullthrottlediag.app.core.model.CustomerHistoryResponse
import com.fullthrottlediag.app.core.model.CustomerListResponse
import com.fullthrottlediag.app.core.model.DiagnosticFinding
import com.fullthrottlediag.app.core.model.ImportAiFindingsRequest
import com.fullthrottlediag.app.core.model.ImportAiFindingsResponse
import com.fullthrottlediag.app.core.model.RepairOrder
import com.fullthrottlediag.app.core.model.RepairOrderDetail
import com.fullthrottlediag.app.core.model.RepairOrderMedia
import com.fullthrottlediag.app.core.model.RepairOrderSummary
import com.fullthrottlediag.app.core.model.CreateRepairOrderMediaRequest
import com.fullthrottlediag.app.core.model.UpdateRepairOrderMediaRequest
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
import com.fullthrottlediag.app.core.model.StatusResponse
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
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface FtdShopApiService {

    // Repair Orders
    @GET("repair-orders")
    suspend fun getRepairOrders(
        @Query("status") status: String? = null,
        @Query("techId") techId: Int? = null,
        @Query("advisorId") advisorId: Int? = null,
        @Query("sessionId") sessionId: Int? = null,
        @Query("limit") limit: Int? = null,
    ): Response<List<RepairOrderSummary>>

    @GET("repair-orders-board/summary")
    suspend fun getBoardSummary(): Response<BoardSummary>

    @POST("repair-orders")
    suspend fun createRepairOrder(@Body body: CreateRepairOrderRequest): Response<RepairOrder>

    @GET("repair-orders/{id}")
    suspend fun getRepairOrder(@Path("id") id: Int): Response<RepairOrderDetail>

    @PATCH("repair-orders/{id}")
    suspend fun updateRepairOrder(
        @Path("id") id: Int,
        @Body body: UpdateRepairOrderRequest,
    ): Response<RepairOrder>

    @PATCH("repair-orders/{id}/status")
    suspend fun changeRepairOrderStatus(
        @Path("id") id: Int,
        @Body body: ChangeStatusRequest,
    ): Response<RepairOrder>

    @DELETE("repair-orders/{id}")
    suspend fun deleteRepairOrder(@Path("id") id: Int): Response<GenericOkResponse>

    @POST("repair-orders/{id}/findings/from-ai")
    suspend fun importAiFindings(
        @Path("id") repairOrderId: Int,
        @Body body: ImportAiFindingsRequest,
    ): Response<ImportAiFindingsResponse>

    // Repair Order Media (photos/videos attached directly to the RO)
    @GET("repair-orders/{id}/media")
    suspend fun getRepairOrderMedia(@Path("id") repairOrderId: Int): Response<List<RepairOrderMedia>>

    @POST("repair-orders/{id}/media")
    suspend fun addRepairOrderMedia(
        @Path("id") repairOrderId: Int,
        @Body body: CreateRepairOrderMediaRequest,
    ): Response<RepairOrderMedia>

    @PATCH("repair-orders/{id}/media/{mediaId}")
    suspend fun updateRepairOrderMedia(
        @Path("id") repairOrderId: Int,
        @Path("mediaId") mediaId: Int,
        @Body body: UpdateRepairOrderMediaRequest,
    ): Response<RepairOrderMedia>

    @DELETE("repair-orders/{id}/media/{mediaId}")
    suspend fun deleteRepairOrderMedia(
        @Path("id") repairOrderId: Int,
        @Path("mediaId") mediaId: Int,
    ): Response<GenericOkResponse>

    // Customers
    @GET("customers")
    suspend fun getCustomers(
        @Query("q") q: String? = null,
        @Query("limit") limit: Int? = null,
    ): Response<CustomerListResponse>

    @POST("customers")
    suspend fun createCustomer(@Body body: CreateCustomerRequest): Response<Customer>

    @GET("customers/{id}")
    suspend fun getCustomer(@Path("id") id: Int): Response<Customer>

    @PATCH("customers/{id}")
    suspend fun updateCustomer(
        @Path("id") id: Int,
        @Body body: UpdateCustomerRequest,
    ): Response<Customer>

    @DELETE("customers/{id}")
    suspend fun deleteCustomer(@Path("id") id: Int): Response<GenericOkResponse>

    @GET("customers/{id}/vehicles")
    suspend fun getCustomerVehicles(@Path("id") id: Int): Response<List<Vehicle>>

    @GET("customers/{id}/history")
    suspend fun getCustomerHistory(@Path("id") id: Int): Response<CustomerHistoryResponse>

    // Vehicles
    @GET("vehicles")
    suspend fun getVehicles(
        @Query("q") q: String? = null,
        @Query("customerId") customerId: Int? = null,
        @Query("limit") limit: Int? = null,
    ): Response<List<Vehicle>>

    @POST("vehicles")
    suspend fun createVehicle(@Body body: CreateVehicleRequest): Response<Vehicle>

    @GET("vehicles/{id}")
    suspend fun getVehicle(@Path("id") id: Int): Response<Vehicle>

    @PATCH("vehicles/{id}")
    suspend fun updateVehicle(
        @Path("id") id: Int,
        @Body body: CreateVehicleRequest,
    ): Response<Vehicle>

    @DELETE("vehicles/{id}")
    suspend fun deleteVehicle(@Path("id") id: Int): Response<GenericOkResponse>

    @GET("vehicles/{id}/history")
    suspend fun getVehicleHistory(@Path("id") id: Int): Response<VehicleHistoryResponse>

    @GET("vehicles/lookup/vin/{vin}")
    suspend fun lookupVehicleByVin(@Path("vin") vin: String): Response<List<Vehicle>>

    // Findings
    @GET("findings")
    suspend fun getFindings(
        @Query("repairOrderId") repairOrderId: Int? = null,
        @Query("sessionId") sessionId: Int? = null,
    ): Response<List<DiagnosticFinding>>

    @POST("findings")
    suspend fun createFinding(@Body body: CreateFindingRequest): Response<DiagnosticFinding>

    @PATCH("findings/{id}")
    suspend fun updateFinding(
        @Path("id") id: Int,
        @Body body: UpdateFindingRequest,
    ): Response<DiagnosticFinding>

    @DELETE("findings/{id}")
    suspend fun deleteFinding(@Path("id") id: Int): Response<GenericOkResponse>

    // Inspections
    @POST("inspections")
    suspend fun createInspection(@Body body: CreateInspectionRequest): Response<Inspection>

    @GET("inspections/{id}")
    suspend fun getInspection(@Path("id") id: Int): Response<InspectionDetail>

    @PATCH("inspections/{id}")
    suspend fun updateInspection(
        @Path("id") id: Int,
        @Body body: UpdateInspectionRequest,
    ): Response<Inspection>

    @POST("inspections/{id}/findings")
    suspend fun addInspectionFinding(
        @Path("id") inspectionId: Int,
        @Body body: CreateInspectionFindingRequest,
    ): Response<DiagnosticFinding>

    @POST("inspections/{id}/media")
    suspend fun addInspectionMedia(
        @Path("id") inspectionId: Int,
        @Body body: CreateInspectionMediaRequest,
    ): Response<InspectionMedia>

    @POST("inspections/{id}/send")
    suspend fun sendInspection(
        @Path("id") id: Int,
        @Body body: SendInspectionRequest,
    ): Response<SendInspectionResponse>

    // Estimates
    @POST("repair-orders/{id}/estimates")
    suspend fun createEstimate(
        @Path("id") repairOrderId: Int,
        @Body body: CreateEstimateRequest,
    ): Response<Estimate>

    @GET("estimates/{id}")
    suspend fun getEstimate(@Path("id") id: Int): Response<Estimate>

    @PATCH("estimates/{id}")
    suspend fun updateEstimate(
        @Path("id") id: Int,
        @Body body: UpdateEstimateRequest,
    ): Response<Estimate>

    @POST("estimates/{id}/send")
    suspend fun sendEstimate(@Path("id") id: Int): Response<SendEstimateResponse>

    @DELETE("estimates/{id}")
    suspend fun deleteEstimate(@Path("id") id: Int): Response<GenericOkResponse>

    // Invoices
    @POST("repair-orders/{id}/invoices")
    suspend fun createInvoice(
        @Path("id") repairOrderId: Int,
        @Body body: CreateInvoiceRequest,
    ): Response<Invoice>

    @GET("invoices/{id}")
    suspend fun getInvoice(@Path("id") id: Int): Response<Invoice>

    @PATCH("invoices/{id}")
    suspend fun updateInvoice(
        @Path("id") id: Int,
        @Body body: UpdateInvoiceRequest,
    ): Response<Invoice>

    @POST("invoices/{id}/finalize")
    suspend fun finalizeInvoice(@Path("id") id: Int): Response<StatusResponse>

    @POST("invoices/{id}/pay")
    suspend fun payInvoice(
        @Path("id") id: Int,
        @Body body: PayInvoiceRequest,
    ): Response<StatusResponse>

    @POST("invoices/{id}/send")
    suspend fun sendInvoice(
        @Path("id") id: Int,
        @Body body: SendInspectionRequest,
    ): Response<SendNotificationResponse>

    @POST("invoices/{id}/void")
    suspend fun voidInvoice(@Path("id") id: Int): Response<StatusResponse>

    // Notifications
    @POST("repair-orders/{id}/notify")
    suspend fun notifyCustomer(
        @Path("id") repairOrderId: Int,
        @Body body: SendNotificationRequest,
    ): Response<SendNotificationResponse>

    @GET("repair-orders/{id}/notifications")
    suspend fun getNotificationHistory(
        @Path("id") repairOrderId: Int,
    ): Response<List<NotificationLogEntry>>

    // Deferred Work
    @GET("vehicles/{id}/deferred-work")
    suspend fun getVehicleDeferredWork(@Path("id") vehicleId: Int): Response<List<DeferredWork>>

    @GET("customers/{id}/deferred-work")
    suspend fun getCustomerDeferredWork(@Path("id") customerId: Int): Response<List<DeferredWork>>

    @POST("deferred-work")
    suspend fun createDeferredWork(@Body body: CreateDeferredWorkRequest): Response<DeferredWork>

    @PATCH("deferred-work/{id}")
    suspend fun updateDeferredWork(
        @Path("id") id: Int,
        @Body body: UpdateDeferredWorkRequest,
    ): Response<DeferredWork>

    // Appointments
    @GET("appointments")
    suspend fun getAppointments(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
        @Query("status") status: String? = null,
        @Query("bayNumber") bayNumber: String? = null,
        @Query("customerId") customerId: Int? = null,
        @Query("vehicleId") vehicleId: Int? = null,
        @Query("limit") limit: Int? = null,
    ): Response<List<Appointment>>

    @GET("appointments/calendar")
    suspend fun getAppointmentCalendar(
        @Query("date") date: String,
    ): Response<AppointmentCalendarDay>

    @POST("appointments")
    suspend fun createAppointment(@Body body: CreateAppointmentRequest): Response<Appointment>

    @GET("appointments/{id}")
    suspend fun getAppointment(@Path("id") id: Int): Response<Appointment>

    @PATCH("appointments/{id}")
    suspend fun updateAppointment(
        @Path("id") id: Int,
        @Body body: UpdateAppointmentRequest,
    ): Response<Appointment>

    @DELETE("appointments/{id}")
    suspend fun deleteAppointment(@Path("id") id: Int): Response<GenericOkResponse>

    @POST("appointments/{id}/convert-to-ro")
    suspend fun convertAppointmentToRepairOrder(
        @Path("id") id: Int,
    ): Response<com.fullthrottlediag.app.core.model.RepairOrder>

    // Health
    @GET("health")
    suspend fun health(): Response<GenericOkResponse>
}
