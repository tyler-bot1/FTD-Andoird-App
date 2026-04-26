package com.fullthrottlediag.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// NOTE: field names here are camelCase (no @SerialName) because the backend
// stores labor/part lines in JSONB using TypeScript's camelCase property names
// (rateCents, unitPriceCents, partNumber, partType). @SerialName snake_case
// aliases would cause "required field missing" parse failures on responses.
// The backend's normalizeLaborLines/normalizePartLines accepts both cases for
// incoming requests, so camelCase works in both directions.
@Serializable
data class LaborLine(
    val description: String,
    val hours: Double,
    val rateCents: Int,
    val procedureCode: String? = null,
    val status: String = "confirmed", // confirmed | provisional
)

@Serializable
data class PartLine(
    val description: String,
    val partNumber: String? = null,
    val quantity: Int = 1,
    val unitPriceCents: Int,
    val partType: String? = null, // oem | aftermarket | remanufactured
    val status: String = "confirmed",
    // Client-side generated link to a parts vendor search (e.g. RockAuto) so the
    // estimate UI can render a tappable link preview card. Sent back through the
    // server as JSON blob (estimates store lines as JSONB) so it round-trips.
    val searchUrl: String? = null,
)

@Serializable
data class RepairQuote(
    @SerialName("labor_lines") val laborLines: List<LaborLine> = emptyList(),
    @SerialName("part_lines") val partLines: List<PartLine> = emptyList(),
    @SerialName("tax_rate") val taxRate: Double = 0.0,
    @SerialName("shop_supply_fee_cents") val shopSupplyFeeCents: Int = 0,
    val notes: String? = null,
) {
    val laborTotalCents: Int
        get() = laborLines.sumOf { (it.hours * it.rateCents).toInt() }

    val partsTotalCents: Int
        get() = partLines.sumOf { it.quantity * it.unitPriceCents }

    val subtotalCents: Int
        get() = laborTotalCents + partsTotalCents + shopSupplyFeeCents

    val taxCents: Int
        get() = (partsTotalCents * taxRate).toInt()

    val totalCents: Int
        get() = subtotalCents + taxCents
}

@Serializable
data class CreateAuthorizationRequest(
    val quote: RepairQuote,
    @SerialName("leroy_id") val leroyId: String? = null,
    @SerialName("customer_phone") val customerPhone: String? = null,
    @SerialName("customer_email") val customerEmail: String? = null,
    @SerialName("customer_name") val customerName: String? = null,
)

@Serializable
data class CreateAuthorizationResponse(
    val id: Int,
    val status: String,
    @SerialName("public_token") val publicToken: String,
    @SerialName("authorize_url") val authorizeUrl: String,
)

@Serializable
data class UpdateAuthorizationRequest(
    val quote: RepairQuote? = null,
    @SerialName("customer_phone") val customerPhone: String? = null,
    @SerialName("customer_email") val customerEmail: String? = null,
    @SerialName("customer_name") val customerName: String? = null,
)

@Serializable
data class SendAuthorizationResponse(
    val id: Int,
    val status: String,
    val delivery: DeliveryResult? = null,
    @SerialName("authorize_url") val authorizeUrl: String? = null,
)

@Serializable
data class DeliveryResult(
    val sms: Boolean = false,
    val email: Boolean = false,
)

@Serializable
data class AuthorizationSummary(
    val id: Int,
    val status: String,
    @SerialName("customer_name") val customerName: String? = null,
    @SerialName("customer_phone") val customerPhone: String? = null,
    @SerialName("customer_email") val customerEmail: String? = null,
    @SerialName("approved_total_cents") val approvedTotalCents: Int? = null,
    @SerialName("sent_at") val sentAt: String? = null,
    @SerialName("viewed_at") val viewedAt: String? = null,
    @SerialName("approved_at") val approvedAt: String? = null,
    @SerialName("declined_at") val declinedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class AuthorizationDetail(
    val id: Int,
    @SerialName("session_id") val sessionId: Int,
    @SerialName("leroy_id") val leroyId: String? = null,
    val status: String,
    val quote: RepairQuote? = null,
    @SerialName("customer_name") val customerName: String? = null,
    @SerialName("customer_phone") val customerPhone: String? = null,
    @SerialName("customer_email") val customerEmail: String? = null,
    @SerialName("approved_total_cents") val approvedTotalCents: Int? = null,
    @SerialName("shopware_ro_id") val shopwareRoId: String? = null,
    @SerialName("sent_at") val sentAt: String? = null,
    @SerialName("viewed_at") val viewedAt: String? = null,
    @SerialName("approved_at") val approvedAt: String? = null,
    @SerialName("declined_at") val declinedAt: String? = null,
    @SerialName("signature_png") val signaturePng: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)
