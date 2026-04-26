package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Invoice(
    val id: Int,
    val shopId: Int,
    val repairOrderId: Int,
    val estimateId: Int? = null,
    val invoiceNumber: Int,
    val status: String = "draft",
    val laborLines: List<LaborLine> = emptyList(),
    val partLines: List<PartLine> = emptyList(),
    val taxRate: Double = 0.0,
    val shopSupplyFeeCents: Int = 0,
    val discountCents: Int = 0,
    val subtotalCents: Int = 0,
    val taxCents: Int = 0,
    val totalCents: Int = 0,
    val paymentMethod: String? = null,
    val paidAt: String? = null,
    val paymentReference: String? = null,
    val notes: String? = null,
    val createdBy: Int? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
) {
    val totalFormatted: String get() = "$${totalCents / 100}.${"%02d".format(totalCents % 100)}"
}

object InvoiceStatus {
    const val DRAFT = "draft"
    const val FINALIZED = "finalized"
    const val PAID = "paid"
    const val VOID = "void"

    fun displayName(s: String): String = when (s) {
        DRAFT -> "Draft"
        FINALIZED -> "Finalized"
        PAID -> "Paid"
        VOID -> "Void"
        else -> s.replaceFirstChar { it.uppercase() }
    }
}

object PaymentMethod {
    const val CASH = "cash"
    const val CREDIT = "credit"
    const val CHECK = "check"
    const val FINANCING = "financing"
    const val WARRANTY = "warranty"
    const val OTHER = "other"

    val all = listOf(CASH, CREDIT, CHECK, FINANCING, WARRANTY, OTHER)

    fun displayName(s: String): String = when (s) {
        CASH -> "Cash"
        CREDIT -> "Credit/Debit"
        CHECK -> "Check"
        FINANCING -> "Financing"
        WARRANTY -> "Warranty"
        OTHER -> "Other"
        else -> s.replaceFirstChar { it.uppercase() }
    }
}

@Serializable
data class CreateInvoiceRequest(
    val estimateId: Int? = null,
    val laborLines: List<LaborLine>? = null,
    val partLines: List<PartLine>? = null,
    val taxRate: Double? = null,
    val shopSupplyFeeCents: Int? = null,
    val discountCents: Int? = null,
    val notes: String? = null,
)

@Serializable
data class UpdateInvoiceRequest(
    val laborLines: List<LaborLine>? = null,
    val partLines: List<PartLine>? = null,
    val taxRate: Double? = null,
    val shopSupplyFeeCents: Int? = null,
    val discountCents: Int? = null,
    val notes: String? = null,
)

@Serializable
data class PayInvoiceRequest(
    val paymentMethod: String,
    val paymentReference: String? = null,
)

@Serializable
data class StatusResponse(
    val status: String,
)
