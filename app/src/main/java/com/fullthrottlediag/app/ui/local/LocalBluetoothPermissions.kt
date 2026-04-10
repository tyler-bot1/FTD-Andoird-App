package com.fullthrottlediag.app.ui.local

import androidx.compose.runtime.staticCompositionLocalOf

data class BluetoothPermissionActions(
    val bluetoothReady: Boolean,
    val requestPermissions: () -> Unit,
)

val LocalBluetoothPermissionActions = staticCompositionLocalOf {
    BluetoothPermissionActions(bluetoothReady = false, requestPermissions = {})
}
