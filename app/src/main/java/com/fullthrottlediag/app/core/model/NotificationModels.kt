package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class NotificationLogEntry(
    val id: Int,
    val shopId: Int,
    val repairOrderId: Int? = null,
    val customerId: Int? = null,
    val channel: String,
    val template: String,
    val recipient: String,
    val status: String,
    val error: String? = null,
    val createdAt: String? = null,
)

@Serializable
data class SendNotificationRequest(
    val template: String,
    val channel: String? = null,
    val message: String? = null,
)

@Serializable
data class SendNotificationResponse(
    val delivery: DeliveryResult,
)
