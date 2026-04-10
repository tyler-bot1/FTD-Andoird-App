package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class User(
    val id: Int,
    val shopId: Int?,
    val shopName: String? = null,
    val username: String,
    val displayName: String?,
    val role: String,  // "super_admin" | "shop_admin" | "technician"
) {
    val isSuperAdmin get() = role == "super_admin"
    /** Shop or platform admin — can open native admin / ops surfaces (align with API roles). */
    val isAdmin get() = role == "shop_admin" || isSuperAdmin
}
