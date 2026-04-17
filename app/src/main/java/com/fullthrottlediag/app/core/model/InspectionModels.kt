package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Inspection(
    val id: Int,
    val shopId: Int,
    val repairOrderId: Int? = null,
    val vehicleId: Int? = null,
    val customerId: Int? = null,
    val templateId: String? = null,
    val status: String = "in_progress",
    val inspectorId: Int? = null,
    val completedAt: String? = null,
    val sentAt: String? = null,
    val publicToken: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class InspectionMedia(
    val id: Int,
    val shopId: Int,
    val inspectionId: Int,
    val findingId: Int? = null,
    val mediaType: String = "photo",
    val storageKey: String,
    val thumbnailKey: String? = null,
    val caption: String? = null,
    val url: String? = null,
    val thumbnailUrl: String? = null,
    val uploadUrl: String? = null,
    val createdAt: String? = null,
)

@Serializable
data class InspectionDetail(
    val inspection: Inspection,
    val findings: List<DiagnosticFinding> = emptyList(),
    val media: List<InspectionMedia> = emptyList(),
)

@Serializable
data class CreateInspectionRequest(
    val repairOrderId: Int? = null,
    val vehicleId: Int? = null,
    val customerId: Int? = null,
    val templateId: String? = null,
)

@Serializable
data class UpdateInspectionRequest(
    val status: String? = null,
    val templateId: String? = null,
)

@Serializable
data class CreateInspectionFindingRequest(
    val category: String? = null,
    val severity: String = "monitor",
    val title: String,
    val description: String? = null,
)

@Serializable
data class CreateInspectionMediaRequest(
    val findingId: Int? = null,
    val mediaType: String = "photo",
    val filename: String? = null,
    val caption: String? = null,
    val dataBase64: String? = null,
)

@Serializable
data class SendInspectionRequest(
    val phone: String? = null,
    val email: String? = null,
    val customerName: String? = null,
    val vehicleDescription: String? = null,
)

@Serializable
data class SendInspectionResponse(
    val status: String,
    val delivery: DeliveryResult? = null,
    val reportUrl: String? = null,
)
