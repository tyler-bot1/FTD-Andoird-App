package com.fullthrottlediag.app.core.bt

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object BluetoothPermissions {

    fun hasConnectPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun hasScanPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED

    /**
     * Classic inquiry / legacy discovery on API 30 and below often needs location.
     */
    fun hasLegacyDiscoveryPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.R) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun canScanAndConnect(context: Context): Boolean =
        hasConnectPermission(context) && hasScanPermission(context) &&
            (Build.VERSION.SDK_INT > Build.VERSION_CODES.R || hasLegacyDiscoveryPermission(context))

    val requiredPermissions: Array<String>
        get() = buildList {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.BLUETOOTH_SCAN)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.R) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }.toTypedArray()
}
