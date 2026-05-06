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
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Lightweight telemetry sink that batches structured log records and ships them
 * to a Grafana Alloy OTLP HTTP endpoint (/v1/logs).  All routing to Loki happens
 * inside Alloy — this object only deals with the OTLP JSON wire format.
 *
 * Call [init] once in Application.onCreate, then use [log] anywhere.
 * Timber wires into this via [FtdTimberTree].
 *
 * Crash capture: an uncaught-exception handler is installed in [init]. It logs
 * the crash as FATAL (so Loki sees it), invokes the optional [crashCapture]
 * hook (used by `CrashReporter` to persist the report to Room synchronously
 * before the process dies), flushes the OTLP batch synchronously, then
 * delegates to the previous handler so AndroidRuntime can produce its standard
 * crash dialog / tombstone.
 */
object FtdTelemetry {

    // OTLP severity numbers (https://opentelemetry.io/docs/specs/otel/logs/data-model/#field-severitynumber)
    const val SEVERITY_DEBUG = 5
    const val SEVERITY_INFO  = 9
    const val SEVERITY_WARN  = 13
    const val SEVERITY_ERROR = 17
    const val SEVERITY_FATAL = 21

    private const val MAX_BUFFER          = 200
    private const val FLUSH_INTERVAL_MS   = 5_000L
    /** Number of recent log records kept in-memory for breadcrumb attachment to a crash report. */
    private const val BREADCRUMB_CAPACITY = 50

    private var logsEndpoint = ""
    private var deviceId     = ""
    private var deviceModel  = ""
    private var deviceLabel  = ""
    private var appVersion   = ""
    private var buildNumber  = ""
    private var applicationId = ""
    private var enabled      = false

    /** Updated by the nav listener in MainActivity whenever the user navigates. */
    @Volatile var currentScreen: String = "unknown"

    /** Updated by AuthRepository on login/logout. */
    @Volatile var currentUser: String = "anonymous"

    /** Shop / org from the signed-in user (for AI usage attribution). */
    @Volatile var currentShopId: String = ""

    @Volatile var currentShopName: String = ""

    /** Numeric user id, kept in lock-step with [currentUser]. Used by the crash reporter. */
    @Volatile var currentUserId: Int? = null

    /** Same value passed to [init] as device label (e.g. store tablet name from build config). */
    @Volatile var deviceLabelForLogs: String = ""
        private set

    val deviceManufacturer: String get() = Build.MANUFACTURER
    val deviceModelName: String get() = Build.MODEL
    val osVersion: String get() = Build.VERSION.RELEASE
    val deviceIdentifier: String get() = deviceId
    val appVersionName: String get() = appVersion
    val buildNumberName: String get() = buildNumber
    val applicationIdName: String get() = applicationId

    /**
     * Snapshot of recent log records, oldest first, suitable for serializing
     * into a crash report's breadcrumbs field.
     */
    data class Breadcrumb(
        val ts:       Long,
        val severity: String,
        val tag:      String,
        val screen:   String,
        val body:     String,
    )

    /**
     * Optional hook installed by the CrashReporter at app startup. Runs
     * synchronously on the failing thread immediately before the OTLP flush
     * so the crash can be persisted to Room before the process dies.
     */
    @Volatile var crashCapture: ((thread: Thread, throwable: Throwable, breadcrumbs: List<Breadcrumb>) -> Unit)? = null

    private data class PendingLog(
        val timeNs:       Long,
        val severity:     Int,
        val severityText: String,
        val body:         String,
        val tag:          String,
        val screen:       String,
        val user:         String,
        val attributes:   Map<String, String>,
    )

    private val buffer = ArrayDeque<PendingLog>()
    private val lock   = Any()
    private val scope  = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // Ring buffer of the last [BREADCRUMB_CAPACITY] log lines, used for crash context.
    private val breadcrumbs = ArrayDeque<Breadcrumb>(BREADCRUMB_CAPACITY)
    private val breadcrumbsLock = Any()

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun init(
        context: Context,
        endpointBase: String,
        appVersion: String,
        deviceLabel: String = "",
        buildNumber: String = "",
        applicationId: String = "",
    ) {
        // We always want the resource metadata + crash handler installed even
        // if the OTLP endpoint is blank — crash capture must work in mock /
        // offline builds.
        deviceId         = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
        deviceModel      = "${Build.MANUFACTURER} ${Build.MODEL}"
        this.deviceLabel = deviceLabel
        deviceLabelForLogs = deviceLabel
        this.appVersion  = appVersion
        this.buildNumber = buildNumber
        this.applicationId = applicationId

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val crumbs = snapshotBreadcrumbs()
                // Log first so the FATAL line is in the OTLP batch we're about
                // to flush.
                log(SEVERITY_FATAL, "CRASH", "Uncaught exception on '${thread.name}': ${throwable.message}", throwable)
                // Persist to Room (best-effort; never throw — we're already
                // on the way to a process kill).
                try {
                    crashCapture?.invoke(thread, throwable, crumbs)
                } catch (_: Throwable) { /* swallow */ }
                if (enabled) {
                    runBlocking(Dispatchers.IO) { flush() }
                }
            } catch (_: Throwable) {
                // Never let our own crash-handler crash itself.
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }

        if (endpointBase.isBlank()) return
        val base         = endpointBase.trimEnd('/')
        logsEndpoint     = "$base/v1/logs"
        enabled          = true

        scope.launch {
            while (isActive) {
                delay(FLUSH_INTERVAL_MS)
                flush()
            }
        }
    }

    fun log(
        severity: Int,
        tag: String,
        message: String,
        throwable: Throwable? = null,
        attributes: Map<String, String> = emptyMap(),
    ) {
        val body = if (throwable != null) "$message\n${throwable.stackTraceToString()}" else message
        // Always capture a breadcrumb regardless of whether OTLP is enabled,
        // so a crash that happens before the endpoint is configured still has
        // context attached.
        addBreadcrumb(severityText(severity), tag, body)

        if (!enabled) return
        val record = PendingLog(
            timeNs       = System.currentTimeMillis() * 1_000_000L,
            severity     = severity,
            severityText = severityText(severity),
            body         = body,
            tag          = tag,
            screen       = currentScreen,
            user         = currentUser,
            attributes   = attributes,
        )
        synchronized(lock) {
            buffer.addLast(record)
            if (buffer.size >= MAX_BUFFER) scope.launch { flush() }
        }
    }

    private fun addBreadcrumb(severity: String, tag: String, body: String) {
        // Trim breadcrumb body — full stack traces are stored separately in
        // the crash report's stack_trace field, no need to duplicate them.
        val trimmedBody = if (body.length > 500) body.substring(0, 500) + "…" else body
        val crumb = Breadcrumb(
            ts       = System.currentTimeMillis(),
            severity = severity,
            tag      = tag,
            screen   = currentScreen,
            body     = trimmedBody,
        )
        synchronized(breadcrumbsLock) {
            if (breadcrumbs.size >= BREADCRUMB_CAPACITY) breadcrumbs.removeFirst()
            breadcrumbs.addLast(crumb)
        }
    }

    fun snapshotBreadcrumbs(): List<Breadcrumb> {
        synchronized(breadcrumbsLock) { return breadcrumbs.toList() }
    }

    /** Serialize a breadcrumbs snapshot to the JSON shape the backend expects. */
    fun breadcrumbsToJson(crumbs: List<Breadcrumb>): String {
        val arr = JSONArray()
        crumbs.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("ts", c.ts)
                    put("severity", c.severity)
                    put("tag", c.tag)
                    put("screen", c.screen)
                    put("body", c.body)
                }
            )
        }
        return arr.toString()
    }

    suspend fun flush() {
        val batch = synchronized(lock) {
            if (buffer.isEmpty()) return
            val list = buffer.toList()
            buffer.clear()
            list
        }
        val meta = OtlpResourceMeta(
            appVersion   = appVersion,
            deviceId     = deviceId,
            deviceModel  = deviceModel,
            deviceLabel  = deviceLabel,
            osVersion    = Build.VERSION.RELEASE,
        )
        val lines = batch.map {
            OtlpLogLine(
                timeNs       = it.timeNs,
                severity     = it.severity,
                severityText = it.severityText,
                body         = it.body,
                tag          = it.tag,
                screen       = it.screen,
                user         = it.user,
                attributes   = it.attributes,
            )
        }
        val json = OtlpJsonBuilder.build(meta, lines)
        try {
            val body    = json.toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url(logsEndpoint).post(body).build()
            http.newCall(request).execute().use { /* consume and close */ }
        } catch (_: Exception) {
            // Never block or crash the app for telemetry failures
        }
    }

    private fun severityText(severity: Int) = when (severity) {
        SEVERITY_DEBUG -> "DEBUG"
        SEVERITY_INFO  -> "INFO"
        SEVERITY_WARN  -> "WARN"
        SEVERITY_ERROR -> "ERROR"
        SEVERITY_FATAL -> "FATAL"
        else           -> "INFO"
    }

    /**
     * Emit a per-DID poll outcome for OEM enhanced PIDs. Structured attributes
     * let the Grafana dashboard slice by make, model, DID, and result class.
     *
     * No raw bytes are included — only the result classification — to stay
     * PII-clean (VIN is truncated to the first 3 chars / WMI).
     */
    fun logOemPollOutcome(
        vinWmi: String,
        make: String,
        model: String,
        year: Int,
        did: String,
        header: String,
        resultClass: String,
        responseMs: Long = -1,
        value: Double? = null,
    ) {
        log(
            severity = SEVERITY_DEBUG,
            tag = "OemPoll",
            message = "DID=$did hdr=$header -> $resultClass ${responseMs}ms",
            attributes = buildMap {
                put("oem.vin_wmi", vinWmi)
                put("oem.make", make)
                put("oem.model", model)
                put("oem.year", year.toString())
                put("oem.did", did)
                put("oem.header", header)
                put("oem.result_class", resultClass)
                if (responseMs >= 0) put("oem.response_ms", responseMs.toString())
                if (value != null) put("oem.value", "%.4f".format(value))
            },
        )
    }
}
