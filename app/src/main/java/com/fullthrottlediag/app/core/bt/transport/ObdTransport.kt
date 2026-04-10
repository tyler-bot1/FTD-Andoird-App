package com.fullthrottlediag.app.core.bt.transport

/**
 * Byte stream to an ELM327-compatible adapter (Classic SPP or BLE UART).
 * Implementations must serialize [sendLine] calls — ELM expects request/response pairs.
 */
interface ObdTransport {
    val isActive: Boolean

    /**
     * Sends a command line (without CR; implementation adds terminator) and reads until ELM prompt `>`
     * or [timeoutMs] elapses.
     */
    suspend fun sendLine(command: String, timeoutMs: Long = 2000L): String?

    fun close()
}
