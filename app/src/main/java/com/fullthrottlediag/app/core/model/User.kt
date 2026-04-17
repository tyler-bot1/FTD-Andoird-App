package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class User(
    val id: Int,
    val shopId: Int?,
    val shopName: String? = null,
    val username: String,
    val displayName: String?,
    val role: String,  // "super_admin" | "admin" | "tech"
    val shopFeatures: ShopFeatures = ShopFeatures(),
) {
    val isSuperAdmin get() = role == "super_admin"
    val isAdmin      get() = role == "admin" || isSuperAdmin
    val hasScanner   get() = shopFeatures.scanner_enabled || isSuperAdmin
    val hasShop      get() = shopFeatures.shop_enabled || isSuperAdmin
}
