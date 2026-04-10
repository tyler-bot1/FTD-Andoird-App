package com.fullthrottlediag.app.core.bt.receiver

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.fullthrottlediag.app.di.ObdBluetoothEntryPoint
import dagger.hilt.android.EntryPointAccessors

class BluetoothAclReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
        val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val entry = EntryPointAccessors.fromApplication(
            context.applicationContext,
            ObdBluetoothEntryPoint::class.java,
        )
        entry.obdBluetoothService().onAclDisconnected(dev?.address)
    }
}
