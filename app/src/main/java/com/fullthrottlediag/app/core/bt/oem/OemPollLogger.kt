package com.fullthrottlediag.app.core.bt.oem

import timber.log.Timber
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes one CSV row per OEM DID poll so we can map real ECU behavior:
 * which DIDs respond, how fast, and where the bus time goes.
 *
 * File lands in `filesDir/oem_logs/` — pullable with:
 * `adb pull /data/data/com.fullthrottlediag.app.debug/files/oem_logs/`
 *
 * Thread-safety: all public methods are synchronized. The writer runs on the
 * OBD polling thread so contention is minimal.
 */
class OemPollLogger(private val filesDir: File) {

    private var writer: BufferedWriter? = null
    private var file: File? = null
    private var rowCount = 0

    @Synchronized
    fun startSession(vin: String, providerName: String) {
        endSession()
        val dir = File(filesDir, "oem_logs").also { it.mkdirs() }
        val vinSuffix = vin.takeLast(4).ifBlank { "UNKNOWN" }
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        file = File(dir, "oem_poll_${vinSuffix}_$ts.csv")
        rowCount = 0
        try {
            writer = BufferedWriter(FileWriter(file!!, false))
            writer!!.write(CSV_HEADER)
            writer!!.newLine()
            Timber.tag(TAG).i(
                "OEM poll logger started: ${file!!.absolutePath} provider=$providerName"
            )
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to open OEM poll log")
            writer = null
            file = null
        }
    }

    @Synchronized
    fun log(
        sweep: Int,
        oemKey: String,
        did: String,
        header: String?,
        responseMs: Long,
        success: Boolean,
        value: Double?,
    ) {
        val w = writer ?: return
        try {
            w.write(buildString {
                append(System.currentTimeMillis()).append(',')
                append(sweep).append(',')
                append(csvEscape(oemKey)).append(',')
                append(did).append(',')
                append(header ?: "").append(',')
                append(responseMs).append(',')
                append(success).append(',')
                append(value?.let { "%.4f".format(it) } ?: "")
            })
            w.newLine()
            rowCount++
            if (rowCount % 100 == 0) w.flush()
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to write OEM poll log row")
        }
    }

    /**
     * Flush and close the CSV. Returns the file path (for logcat / adb pull hint)
     * or null if no session was active.
     */
    @Synchronized
    fun endSession(): File? {
        val w = writer ?: return null
        val f = file
        try {
            w.flush()
            w.close()
            Timber.tag(TAG).i(
                "OEM poll log saved: ${f?.absolutePath} ($rowCount rows)"
            )
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to close OEM poll log")
        }
        writer = null
        file = null
        val count = rowCount
        rowCount = 0
        return if (count > 0) f else null
    }

    companion object {
        private const val TAG = "OemPollLog"
        private const val CSV_HEADER =
            "timestamp,sweep,oemKey,did,header,responseMs,success,value"

        private fun csvEscape(s: String): String =
            if (',' in s || '"' in s) "\"${s.replace("\"", "\"\"")}\"" else s
    }
}
