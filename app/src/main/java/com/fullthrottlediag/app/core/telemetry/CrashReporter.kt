package com.fullthrottlediag.app.core.telemetry

import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.api.CrashBreadcrumb
import com.fullthrottlediag.app.core.api.CrashReportMetadata
import com.fullthrottlediag.app.core.api.CrashReportRequest
import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.db.dao.CrashReportDao
import com.fullthrottlediag.app.core.db.entity.CrashReportEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import org.json.JSONArray
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Captures uncaught exceptions, persists them to a Room queue, and drains the
 * queue to the backend at `POST /api/telemetry/crash` on every reasonable
 * opportunity (app launch + after every successful login).
 *
 * Why a dedicated reporter (instead of just using OTLP/Loki):
 *  - We want every crash to land in the admin Crashes panel as a structured
 *    row (with stack trace, breadcrumbs, build number, screen, user) so an
 *    operator can triage / acknowledge / annotate it.
 *  - We need the crash to survive process death even when offline. Room
 *    persists synchronously inside the failing thread; OTLP doesn't.
 *  - The Loki path is still preserved for engineering log search.
 *
 * Why [Provider] for the API service: we install the capture hook from
 * `FtdApplication.onCreate()`, before Hilt has finished bringing up the
 * Retrofit graph in some cold-start orderings. Lazily resolving the API
 * sidesteps that.
 */
@Singleton
class CrashReporter @Inject constructor(
    private val crashDao: CrashReportDao,
    private val apiProvider: Provider<FtdApiService>,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val drainLock = Mutex()

    private val isoFormatter: SimpleDateFormat by lazy {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    /**
     * Install the synchronous capture hook on [FtdTelemetry] and kick off an
     * initial drain attempt. Call this from `FtdApplication.onCreate()` after
     * `FtdTelemetry.init(...)`.
     */
    fun install() {
        FtdTelemetry.crashCapture = { thread, throwable, breadcrumbs ->
            captureSync(thread, throwable, breadcrumbs)
        }
        // Don't try to send during cold start — wait until the user is online
        // and the auth state has settled. App will trigger drainNow() after
        // login or whenever it deems appropriate. We still attempt a drain a
        // few seconds after launch in case the user is already authed.
        scope.launch {
            try {
                kotlinx.coroutines.delay(5_000)
                drainNow()
            } catch (e: Throwable) {
                Timber.tag("CrashReporter").w(e, "initial drain failed")
            }
        }
    }

    /**
     * Persist a crash to Room synchronously. Runs on the failing thread inside
     * the uncaught-exception handler, so it must NEVER throw and must complete
     * before the process is torn down.
     */
    private fun captureSync(thread: Thread, throwable: Throwable, breadcrumbs: List<FtdTelemetry.Breadcrumb>) {
        try {
            val entity = CrashReportEntity(
                crashedAt          = System.currentTimeMillis(),
                threadName         = thread.name,
                exceptionClass     = throwable.javaClass.name,
                exceptionMessage   = throwable.message?.take(4_000),
                stackTrace         = throwable.stackTraceToString().take(64_000),
                breadcrumbsJson    = FtdTelemetry.breadcrumbsToJson(breadcrumbs),
                appVersion         = FtdTelemetry.appVersionName,
                buildNumber        = FtdTelemetry.buildNumberName,
                applicationId      = FtdTelemetry.applicationIdName,
                deviceLabel        = FtdTelemetry.deviceLabelForLogs,
                deviceManufacturer = FtdTelemetry.deviceManufacturer,
                deviceModel        = FtdTelemetry.deviceModelName,
                deviceId           = FtdTelemetry.deviceIdentifier,
                osVersion          = FtdTelemetry.osVersion,
                userId             = FtdTelemetry.currentUserId,
                shopId             = FtdTelemetry.currentShopId.toIntOrNull(),
                username           = FtdTelemetry.currentUser.takeIf { it.isNotBlank() && it != "anonymous" },
                currentScreen      = FtdTelemetry.currentScreen,
                sessionId          = null,
            )
            // Blocking insert is intentional — we're in the crash path and the
            // process dies the moment we return.
            crashDao.insertBlocking(entity)
        } catch (_: Throwable) {
            // Last-ditch — swallow everything; the FATAL OTLP log line is
            // still in flight.
        }
    }

    /**
     * Drain every pending crash report to the backend. Safe to call multiple
     * times concurrently; only one drain runs at once.
     */
    suspend fun drainNow() {
        if (!drainLock.tryLock()) return
        try {
            val pending = crashDao.pending()
            if (pending.isEmpty()) return
            Timber.tag("CrashReporter").i("draining ${pending.size} pending crash report(s)")

            val api = try {
                apiProvider.get()
            } catch (e: Throwable) {
                Timber.tag("CrashReporter").w(e, "FtdApiService not yet available")
                return
            }

            for (row in pending) {
                try {
                    crashDao.markAttempt(row.id, System.currentTimeMillis())
                    val response = api.reportCrash(row.toRequest())
                    if (response.isSuccessful) {
                        crashDao.delete(row.id)
                    } else {
                        Timber.tag("CrashReporter").w("crash upload failed id=${row.id} status=${response.code()}")
                    }
                } catch (e: Throwable) {
                    Timber.tag("CrashReporter").w(e, "crash upload error id=${row.id}")
                    // Leave the row in place; we'll retry on next drain.
                }
            }

            // Best-effort cleanup of anything older than 7 days that already
            // got sent (defense-in-depth — we delete on success above).
            crashDao.pruneSent(System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000)
        } finally {
            drainLock.unlock()
        }
    }

    /** Fire-and-forget convenience used from non-suspending call sites. */
    fun drainAsync() {
        scope.launch {
            try { drainNow() }
            catch (e: Throwable) { Timber.tag("CrashReporter").w(e, "drain failed") }
        }
    }

    /**
     * Test-only helper. Crashes the app on the next main-loop tick. Hidden
     * behind BuildConfig.DEBUG so it can never be triggered in release.
     */
    @Suppress("TooGenericExceptionThrown")
    fun forceCrashForTesting(message: String = "Forced test crash") {
        if (!BuildConfig.DEBUG) return
        Thread {
            Thread.sleep(100)
            throw RuntimeException(message)
        }.apply { name = "ftd-test-crash"; isDaemon = false }.start()
    }

    private fun CrashReportEntity.toRequest(): CrashReportRequest {
        val crumbs: List<CrashBreadcrumb> = try {
            val arr = JSONArray(breadcrumbsJson)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CrashBreadcrumb(
                    ts       = o.optLong("ts"),
                    severity = o.optString("severity"),
                    tag      = o.optString("tag"),
                    screen   = o.optString("screen"),
                    body     = o.optString("body"),
                )
            }
        } catch (_: Throwable) { emptyList() }

        return CrashReportRequest(
            crashedAt        = isoFormatter.format(Date(crashedAt)),
            threadName       = threadName,
            exceptionClass   = exceptionClass,
            exceptionMessage = exceptionMessage,
            stackTrace       = stackTrace,
            breadcrumbs      = crumbs,
            appVersion       = appVersion,
            buildNumber      = buildNumber,
            applicationId    = applicationId,
            deviceLabel      = deviceLabel,
            deviceManufacturer = deviceManufacturer,
            deviceModel      = deviceModel,
            deviceId         = deviceId,
            osVersion        = osVersion,
            userId           = userId,
            shopId           = shopId,
            username         = username,
            currentScreen    = currentScreen,
            sessionId        = sessionId,
            metadata         = CrashReportMetadata(
                attemptCount = attemptCount + 1,
                queuedForMs  = System.currentTimeMillis() - crashedAt,
            ),
        )
    }
}
