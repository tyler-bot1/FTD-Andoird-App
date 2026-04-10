package com.fullthrottlediag.app.core.telemetry

import android.content.Context
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Lightweight telemetry sink that batches structured log records and ships them
 * to a Grafana Alloy OTLP HTTP endpoint (/v1/logs).  All routing to Loki happens
 * inside Alloy — this object only deals with the OTLP JSON wire format.
 *
 * Call [init] once in Application.onCreate, then use [log] anywhere.
 * Timber wires into this via [FtdTimberTree].
 */
object FtdTelemetry {

    // OTLP severity numbers (https://opentelemetry.io/docs/specs/otel/logs/data-model/#field-severitynumber)
    const val SEVERITY_DEBUG = 5
    const val SEVERITY_INFO  = 9
    const val SEVERITY_WARN  = 13
    const val SEVERITY_ERROR = 17
    const val SEVERITY_FATAL = 21

    private const val MAX_BUFFER        = 200
    private const val FLUSH_INTERVAL_MS = 5_000L

    private var logsEndpoint = ""
    private var deviceId     = ""
    private var deviceModel  = ""
    private var appVersion   = ""
    private var enabled      = false

    /** Updated by the nav listener in MainActivity whenever the user navigates. */
    @Volatile var currentScreen: String = "unknown"

    /** Updated by AuthRepository on login/logout. */
    @Volatile var currentUser: String = "anonymous"

    private data class PendingLog(
        val timeNs:       Long,
        val severity:     Int,
        val severityText: String,
        val body:         String,
        val tag:          String,
        val screen:       String,
        val user:         String,
    )

    private val buffer = ArrayDeque<PendingLog>()
    private val lock   = Any()
    private val scope  = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun init(context: Context, endpointBase: String, appVersion: String) {
        if (endpointBase.isBlank()) return
        val base         = endpointBase.trimEnd('/')
        logsEndpoint     = "$base/v1/logs"
        deviceId         = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
        deviceModel      = "${Build.MANUFACTURER} ${Build.MODEL}"
        this.appVersion  = appVersion
        enabled          = true

        scope.launch {
            while (isActive) {
                delay(FLUSH_INTERVAL_MS)
                flush()
            }
        }

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            log(SEVERITY_FATAL, "CRASH", "Uncaught exception on '${thread.name}': ${throwable.message}", throwable)
            runBlocking(Dispatchers.IO) { flush() }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun log(severity: Int, tag: String, message: String, throwable: Throwable? = null) {
        if (!enabled) return
        val body = if (throwable != null) "$message\n${throwable.stackTraceToString()}" else message
        val record = PendingLog(
            timeNs       = System.currentTimeMillis() * 1_000_000L,
            severity     = severity,
            severityText = severityText(severity),
            body         = body,
            tag          = tag,
            screen       = currentScreen,
            user         = currentUser,
        )
        synchronized(lock) {
            buffer.addLast(record)
            if (buffer.size >= MAX_BUFFER) scope.launch { flush() }
        }
    }

    suspend fun flush() {
        val batch = synchronized(lock) {
            if (buffer.isEmpty()) return
            val list = buffer.toList()
            buffer.clear()
            list
        }
        val json = buildOtlpJson(batch)
        try {
            val body    = json.toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url(logsEndpoint).post(body).build()
            http.newCall(request).execute().use { /* consume and close */ }
        } catch (_: Exception) {
            // Never block or crash the app for telemetry failures
        }
    }

    private fun buildOtlpJson(records: List<PendingLog>): String {
        val resourceAttrs = buildString {
            append("""{"key":"service.name","value":{"stringValue":"ftd-android"}},""")
            append("""{"key":"service.version","value":{"stringValue":"${appVersion.esc()}"}},""")
            append("""{"key":"device.id","value":{"stringValue":"${deviceId.esc()}"}},""")
            append("""{"key":"device.model","value":{"stringValue":"${deviceModel.esc()}"}},""")
            append("""{"key":"os.version","value":{"stringValue":"${Build.VERSION.RELEASE.esc()}"}}""")
        }

        val logRecords = records.joinToString(",") { r ->
            buildString {
                append("""{"timeUnixNano":"${r.timeNs}",""")
                append(""""severityNumber":${r.severity},""")
                append(""""severityText":"${r.severityText}",""")
                append(""""body":{"stringValue":"${r.body.esc()}"},""")
                append(""""attributes":[""")
                append("""{"key":"tag","value":{"stringValue":"${r.tag.esc()}"}},""")
                append("""{"key":"screen","value":{"stringValue":"${r.screen.esc()}"}},""")
                append("""{"key":"user","value":{"stringValue":"${r.user.esc()}"}}""")
                append("]}")
            }
        }

        return """{"resourceLogs":[{"resource":{"attributes":[$resourceAttrs]},"scopeLogs":[{"scope":{"name":"ftd.android"},"logRecords":[$logRecords]}]}]}"""
    }

    private fun String.esc() = this
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")

    private fun severityText(severity: Int) = when (severity) {
        SEVERITY_DEBUG -> "DEBUG"
        SEVERITY_INFO  -> "INFO"
        SEVERITY_WARN  -> "WARN"
        SEVERITY_ERROR -> "ERROR"
        SEVERITY_FATAL -> "FATAL"
        else           -> "INFO"
    }
}
