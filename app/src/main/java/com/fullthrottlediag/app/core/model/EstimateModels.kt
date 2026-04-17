package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Estimate(
    val id: Int,
    val shopId: Int,
    val repairOrderId: Int? = null,
    val vehicleId: Int? = null,
    val customerId: Int? = null,
    val status: String = "draft",
    val laborLines: List<LaborLine> = emptyList(),
    val partLines: List<PartLine> = emptyList(),
    val taxRate: Double = 0.0,
    val shopSupplyFeeCents: Int = 0,
    val discountCents: Int = 0,
    val notes: String? = null,
    val subtotalCents: Int = 0,
    val taxCents: Int = 0,
    val totalCents: Int = 0,
    val customerPhone: String? = null,
    val customerEmail: String? = null,
    val customerName: String? = null,
    val publicToken: String? = null,
    val sentAt: String? = null,
    val approvedAt: String? = null,
    val declinedAt: String? = null,
    val expiresAt: String? = null,
    val signatureData: String? = null,
    val approvedByName: String? = null,
    val createdBy: Int? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
) {
    val totalFormatted: String get() = "$${totalCents / 100}.${"%02d".format(totalCents % 100)}"
}

@Serializable
data class CreateEstimateRequest(
    val laborLines: List<LaborLine> = emptyList(),
    val partLines: List<PartLine> = emptyList(),
    val taxRate: Double = 0.0,
    val shopSupplyFeeCents: Int = 0,
    val discountCents: Int = 0,
    val notes: String? = null,
    val customerPhone: String? = null,
    val customerEmail: String? = null,
    val customerName: String? = null,
    val expiresAt: String? = null,
)

@Serializable
data class UpdateEstimateRequest(
    val laborLines: List<LaborLine>? = null,
    val partLines: List<PartLine>? = null,
    val taxRate: Double? = null,
    val shopSupplyFeeCents: Int? = null,
    val discountCents: Int? = null,
    val notes: String? = null,
    val customerPhone: String? = null,
    val customerEmail: String? = null,
    val customerName: String? = null,
    val expiresAt: String? = null,
)

@Serializable
data class SendEstimateResponse(
    val status: String,
    val delivery: DeliveryResult? = null,
    val estimateUrl: String? = null,
)
