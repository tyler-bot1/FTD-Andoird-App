package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class DeferredWork(
    val id: Int,
    val shopId: Int,
    val vehicleId: Int? = null,
    val customerId: Int? = null,
    val repairOrderId: Int? = null,
    val estimateId: Int? = null,
    val findingId: Int? = null,
    val category: String? = null,
    val title: String,
    val description: String? = null,
    val severity: String = "monitor",
    val estimatedCostCents: Int? = null,
    val status: String = "deferred",
    val deferredAt: String? = null,
    val scheduledRoId: Int? = null,
    val completedAt: String? = null,
    val notes: String? = null,
    val createdAt: String? = null,
) {
    val costFormatted: String?
        get() = estimatedCostCents?.let { "$${it / 100}.${"%02d".format(it % 100)}" }
}

@Serializable
data class CreateDeferredWorkRequest(
    val vehicleId: Int? = null,
    val customerId: Int? = null,
    val repairOrderId: Int? = null,
    val estimateId: Int? = null,
    val findingId: Int? = null,
    val category: String? = null,
    val title: String,
    val description: String? = null,
    val severity: String = "monitor",
    val estimatedCostCents: Int? = null,
    val notes: String? = null,
)

@Serializable
data class UpdateDeferredWorkRequest(
    val status: String? = null,
    val scheduledRoId: Int? = null,
    val severity: String? = null,
    val estimatedCostCents: Int? = null,
    val notes: String? = null,
)
