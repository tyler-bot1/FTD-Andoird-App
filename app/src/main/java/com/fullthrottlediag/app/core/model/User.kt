package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class User(
    val id: Int,
    val shopId: Int?,
    val shopName: String? = null,
    val username: String,
    val displayName: String?,
    // Canonical role strings issued by the backend. Keep in sync with
    // docs/identity-contract.md and artifacts/api-server/src/lib/roles.ts.
    val role: String,  // "super_admin" | "subscription_admin" | "shop_admin" | "technician" | "web_prospect"
    val shopFeatures: ShopFeatures = ShopFeatures(),
) {
    val isSuperAdmin        get() = role == "super_admin"
    val isSubscriptionAdmin get() = role == "subscription_admin"
    val isShopAdmin         get() = role == "shop_admin"
    val isTechnician        get() = role == "technician"
    // Convenience: any role that can edit shop-scoped data on the tablet.
    // subscription_admin is intentionally INCLUDED for permission checks but
    // is gated to a soft-block screen at navigation time because they have no shopId.
    val isAdmin             get() = isSuperAdmin || isSubscriptionAdmin || isShopAdmin
    val hasScanner          get() = shopFeatures.scanner_enabled || isSuperAdmin || isShopAdmin
    val hasShop             get() = shopFeatures.shop_enabled || isSuperAdmin || isShopAdmin
}
