package com.fullthrottlediag.app.core.bt

import com.fullthrottlediag.app.core.bt.discovery.TransportKind
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Facade for OBD Bluetooth: delegates to [ObdConnectionManager] for market-style discovery UX elsewhere.
 */
@Singleton
class ObdBluetoothService @Inject constructor(
    private val connectionManager: ObdConnectionManager,
) {

    enum class BtState {
        Disconnected,
        Connecting,
        Reconnecting,
        Connected,
        Error,
    }

    val state: StateFlow<BtState> = connectionManager.state
    val frameFlow: SharedFlow<ObdFrame> = connectionManager.frameFlow
    val lastError: StateFlow<String?> = connectionManager.lastError

    suspend fun connect(deviceAddress: String, transportHint: TransportKind? = null) {
        connectionManager.connect(deviceAddress, transportHint ?: TransportKind.AUTO)
    }

    suspend fun tryAutoConnect() {
        connectionManager.tryAutoConnect()
    }

    suspend fun disconnect() {
        connectionManager.disconnect()
    }

    fun setDisplayNameForNextConnect(name: String?) {
        connectionManager.setDisplayNameForNextConnect(name)
    }

    fun onAclDisconnected(deviceAddress: String?) {
        connectionManager.onAclDisconnected(deviceAddress)
    }
}
