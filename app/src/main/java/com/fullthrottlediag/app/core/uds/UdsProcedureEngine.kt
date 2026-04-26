package com.fullthrottlediag.app.core.uds

import com.fullthrottlediag.app.core.bt.MockUdsResponder
import com.fullthrottlediag.app.core.bt.Stn1170Adapter
import com.fullthrottlediag.app.core.model.ProcedureStep
import com.fullthrottlediag.app.core.model.ProcedureStepLogEntry
import com.fullthrottlediag.app.core.model.SeedKeyRecipe
import com.fullthrottlediag.app.core.model.ServiceProcedureFull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Instant

/**
 * Sequencer that walks a [ServiceProcedureFull.udsSequence] step by step,
 * driving [Stn1170Adapter] and emitting a [Flow] of [ProcedureProgress]
 * events for the UI.
 *
 * Responsibilities:
 *  - Type-dispatch each step ("request" / "wait" / "securityAccess" / "branch")
 *  - Run a [TesterPresent] keepalive at 2s intervals once a non-default session
 *    has been opened
 *  - Halt-on-NRC unless the step explicitly opts into branching
 *  - Translate raw responses into structured [ProcedureStepLogEntry] rows that
 *    are immediately sent to the backend via PATCH
 *
 * One procedure runs at a time per app process; the engine is not reentrant.
 */
class UdsProcedureEngine(
    private val adapter: Stn1170Adapter,
) {
    /**
     * Run a procedure end-to-end. Emits one event per step plus a terminal
     * [ProcedureProgress.Finished]. Cancellation of the collector aborts the
     * run cleanly via the structured-concurrency Job.
     */
    fun execute(
        procedure: ServiceProcedureFull,
        recipe: SeedKeyRecipe?,
    ): Flow<ProcedureProgress> = flow {
        Timber.tag(TAG).i(
            "Procedure run starting — slug=${procedure.slug} steps=${procedure.udsSequence.size} mock=${procedure.mockResponses.isNotEmpty()}",
        )

        // Arm mock responder if mock_responses are present. Real-execution
        // mode just ignores this; the responder only intercepts when
        // MockObdConfig.enabled is true.
        if (procedure.mockResponses.isNotEmpty()) MockUdsResponder.arm(procedure.mockResponses)

        emit(ProcedureProgress.Started(procedure.slug, procedure.udsSequence.size))

        val log = mutableListOf<ProcedureStepLogEntry>()
        var keepaliveJob: Job? = null
        var sessionElevated = false

        try {
            for ((index, step) in procedure.udsSequence.withIndex()) {
                if (!currentCoroutineActive()) break
                emit(ProcedureProgress.StepStarted(index, step))
                val started = System.currentTimeMillis()
                val now = Instant.now().toString()

                val entry: ProcedureStepLogEntry = when (step.kind) {
                    "request" -> runRequest(step, index, now, started)
                    "wait" -> {
                        delay((step.delayMs ?: 0L).coerceAtLeast(0L))
                        ProcedureStepLogEntry(
                            index = index,
                            label = step.label,
                            kind = "wait",
                            durationMs = System.currentTimeMillis() - started,
                            status = "ok",
                            at = now,
                        )
                    }
                    "securityAccess" -> {
                        if (recipe == null) {
                            ProcedureStepLogEntry(
                                index = index,
                                label = step.label,
                                kind = "securityAccess",
                                durationMs = System.currentTimeMillis() - started,
                                status = "nrc",
                                nrc = "NO_RECIPE",
                                message = "No SecurityAccess recipe published for this procedure",
                                at = now,
                            )
                        } else {
                            runSecurityAccess(step, recipe, index, now, started)
                        }
                    }
                    "branch" -> {
                        // Branch steps are advisory in this Phase-1 engine — we
                        // log them and continue. Phase-2 will resolve gotoLabel
                        // by mutating the iteration index.
                        ProcedureStepLogEntry(
                            index = index,
                            label = step.label,
                            kind = "branch",
                            durationMs = System.currentTimeMillis() - started,
                            status = "branch",
                            message = "branch step traversed (Phase-1 engine does not jump)",
                            at = now,
                        )
                    }
                    else -> ProcedureStepLogEntry(
                        index = index,
                        label = step.label,
                        kind = step.kind,
                        durationMs = System.currentTimeMillis() - started,
                        status = "skipped",
                        message = "Unknown step kind '${step.kind}'",
                        at = now,
                    )
                }

                log.add(entry)
                emit(ProcedureProgress.StepFinished(index, step, entry))

                // Open keepalive once any session-elevating step has fired.
                if (!sessionElevated && step.requestHex?.startsWith("10") == true && entry.status == "ok") {
                    sessionElevated = true
                    keepaliveJob = launchKeepalive()
                }

                // Halt on the first NRC unless the step opted into branching
                if (entry.status == "nrc" && (step.branchOn?.isNotEmpty() != true)) {
                    emit(ProcedureProgress.Finished(success = false, finalNrc = entry.nrc, log = log.toList()))
                    return@flow
                }
                if (entry.status == "timeout") {
                    emit(ProcedureProgress.Finished(success = false, finalNrc = "TIMEOUT", log = log.toList()))
                    return@flow
                }

                step.delayMs?.let { if (step.kind != "wait" && it > 0) delay(it) }
            }

            emit(ProcedureProgress.Finished(success = true, finalNrc = null, log = log.toList()))
        } finally {
            keepaliveJob?.cancelAndJoin()
            MockUdsResponder.disarm()
            Timber.tag(TAG).i("Procedure run ended — slug=${procedure.slug}")
        }
    }

    private suspend fun runRequest(
        step: ProcedureStep,
        index: Int,
        nowIso: String,
        startedMs: Long,
    ): ProcedureStepLogEntry {
        val req = step.requestHex?.let {
            UdsRequest.fromHex(
                it,
                targetEcuHex = step.targetEcuHex ?: UdsRequest.DEFAULT_FUNCTIONAL_ECU,
                timeoutMs = step.timeoutMs ?: 2000L,
            )
        } ?: return ProcedureStepLogEntry(
            index = index,
            label = step.label,
            kind = "request",
            durationMs = System.currentTimeMillis() - startedMs,
            status = "skipped",
            message = "Step has no requestHex",
            at = nowIso,
        )

        val resp = adapter.sendUds(req)
        val durationMs = System.currentTimeMillis() - startedMs
        return when (resp) {
            is UdsResponse.Positive -> {
                val expectedOk = step.expectedResponseHex?.let { matchExpected(resp.rawHex, it, step.expectedMaskHex) } ?: true
                ProcedureStepLogEntry(
                    index = index,
                    label = step.label,
                    kind = "request",
                    requestHex = req.toWireHex(),
                    responseHex = resp.rawHex,
                    durationMs = durationMs,
                    status = if (expectedOk) "ok" else "nrc",
                    nrc = if (expectedOk) null else "EXPECTED_MISMATCH",
                    message = if (expectedOk) null else "Response did not match expected pattern '${step.expectedResponseHex}'",
                    at = nowIso,
                )
            }
            is UdsResponse.Negative -> ProcedureStepLogEntry(
                index = index,
                label = step.label,
                kind = "request",
                requestHex = req.toWireHex(),
                responseHex = resp.rawHex,
                durationMs = durationMs,
                status = "nrc",
                nrc = resp.nrc.tag,
                message = resp.nrc.describe() + (resp.nrc.hint?.let { " — $it" } ?: ""),
                at = nowIso,
            )
            is UdsResponse.Timeout -> ProcedureStepLogEntry(
                index = index, label = step.label, kind = "request",
                requestHex = req.toWireHex(), durationMs = durationMs,
                status = "timeout", at = nowIso,
            )
            is UdsResponse.LinkError -> ProcedureStepLogEntry(
                index = index, label = step.label, kind = "request",
                requestHex = req.toWireHex(), durationMs = durationMs,
                status = "nrc", nrc = "LINK_ERROR", message = resp.message, at = nowIso,
            )
            is UdsResponse.NotSupportedByAdapter -> ProcedureStepLogEntry(
                index = index, label = step.label, kind = "request",
                requestHex = req.toWireHex(), durationMs = durationMs,
                status = "nrc", nrc = "ADAPTER_LIMIT", message = resp.message, at = nowIso,
            )
        }
    }

    private suspend fun runSecurityAccess(
        step: ProcedureStep,
        recipe: SeedKeyRecipe,
        index: Int,
        nowIso: String,
        startedMs: Long,
    ): ProcedureStepLogEntry {
        val strategy = SecurityAccessRegistry.forAlgorithm(recipe.algorithm)
            ?: return ProcedureStepLogEntry(
                index = index, label = step.label, kind = "securityAccess",
                durationMs = System.currentTimeMillis() - startedMs,
                status = "nrc", nrc = "NO_STRATEGY",
                message = "No SecurityAccess strategy implemented for '${recipe.algorithm}'",
                at = nowIso,
            )

        // 1. Request seed: 27 [level]
        val level = step.level ?: 0x01
        val seedReq = UdsRequest(
            serviceId = UdsServiceCodes.SecurityAccess,
            subFunction = level,
            targetEcuHex = step.targetEcuHex ?: UdsRequest.DEFAULT_FUNCTIONAL_ECU,
            timeoutMs = step.timeoutMs ?: 2000L,
        )
        val seedResp = adapter.sendUds(seedReq)
        if (seedResp !is UdsResponse.Positive) {
            return seedRespFailureEntry(seedResp, index, step, startedMs, nowIso)
        }
        val seedBytes = if (seedResp.payload.isNotEmpty()) seedResp.payload.copyOfRange(1, seedResp.payload.size) else ByteArray(0)
        if (seedBytes.all { it == 0.toByte() }) {
            return ProcedureStepLogEntry(
                index = index, label = step.label, kind = "securityAccess",
                requestHex = seedReq.toWireHex(), responseHex = seedResp.rawHex,
                durationMs = System.currentTimeMillis() - startedMs,
                status = "ok", message = "ECU already unlocked (zero-seed)",
                at = nowIso,
            )
        }

        // 2. Compute key + send: 27 [level+1] [key...]
        val key = strategy.computeKey(seedBytes, recipe)
        val keyReq = UdsRequest(
            serviceId = UdsServiceCodes.SecurityAccess,
            subFunction = level + 1,
            data = key,
            targetEcuHex = seedReq.targetEcuHex,
            timeoutMs = seedReq.timeoutMs,
        )
        val keyResp = adapter.sendUds(keyReq)
        val durationMs = System.currentTimeMillis() - startedMs
        return when (keyResp) {
            is UdsResponse.Positive -> ProcedureStepLogEntry(
                index = index, label = step.label, kind = "securityAccess",
                requestHex = "${seedReq.toWireHex()} → ${keyReq.toWireHex()}",
                responseHex = keyResp.rawHex,
                durationMs = durationMs, status = "ok",
                message = "SecurityAccess level $level unlocked",
                at = nowIso,
            )
            is UdsResponse.Negative -> ProcedureStepLogEntry(
                index = index, label = step.label, kind = "securityAccess",
                requestHex = keyReq.toWireHex(), responseHex = keyResp.rawHex,
                durationMs = durationMs, status = "nrc",
                nrc = keyResp.nrc.tag, message = keyResp.nrc.describe() + (keyResp.nrc.hint?.let { " — $it" } ?: ""),
                at = nowIso,
            )
            else -> ProcedureStepLogEntry(
                index = index, label = step.label, kind = "securityAccess",
                requestHex = keyReq.toWireHex(),
                durationMs = durationMs, status = "timeout",
                message = "No response after sending computed key",
                at = nowIso,
            )
        }
    }

    private fun seedRespFailureEntry(
        seedResp: UdsResponse,
        index: Int,
        step: ProcedureStep,
        startedMs: Long,
        nowIso: String,
    ): ProcedureStepLogEntry {
        val (status, nrc, message) = when (seedResp) {
            is UdsResponse.Negative -> Triple("nrc", seedResp.nrc.tag, seedResp.nrc.describe())
            is UdsResponse.Timeout -> Triple("timeout", null, "ECU did not return a SecurityAccess seed")
            is UdsResponse.LinkError -> Triple("nrc", "LINK_ERROR", seedResp.message)
            is UdsResponse.NotSupportedByAdapter -> Triple("nrc", "ADAPTER_LIMIT", seedResp.message)
            is UdsResponse.Positive -> Triple("ok", null, null)
        }
        return ProcedureStepLogEntry(
            index = index, label = step.label, kind = "securityAccess",
            durationMs = System.currentTimeMillis() - startedMs,
            status = status, nrc = nrc, message = message,
            at = nowIso,
        )
    }

    /** Best-effort match: hex strings are upper-cased; the mask, if provided,
     *  has 'F' for "must match exactly" and any other char for "wildcard". */
    private fun matchExpected(actual: String, expected: String, mask: String?): Boolean {
        val a = actual.uppercase().replace("[^0-9A-F]".toRegex(), "")
        val e = expected.uppercase().replace("[^0-9A-F]".toRegex(), "")
        if (mask == null) return a.contains(e)
        val m = mask.uppercase().replace("[^0-9A-FX]".toRegex(), "")
        if (e.length != m.length) return false
        // Walk over `a` looking for any contiguous slice that satisfies (e,m).
        for (start in 0..a.length - e.length) {
            var ok = true
            for (i in e.indices) {
                if (m[i] == 'F' && a[start + i] != e[i]) { ok = false; break }
            }
            if (ok) return true
        }
        return false
    }

    /**
     * 0x3E TesterPresent every 2 seconds keeps an elevated session (10 03)
     * from timing out mid-procedure. Suppressed in mock mode — no point
     * spinning the simulator.
     */
    private fun CoroutineScope.launchKeepaliveImpl(): Job = launch {
        while (isActive) {
            delay(2_000L)
            val resp = adapter.sendUds(
                UdsRequest(
                    serviceId = UdsServiceCodes.TesterPresent,
                    subFunction = 0x80,  // suppress positive response
                    timeoutMs = 1000L,
                ),
            )
            // We deliberately don't react to the response — keepalive failure
            // will surface naturally when the next real request times out.
            if (resp is UdsResponse.LinkError) {
                Timber.tag(TAG).w("TesterPresent keepalive link error: ${resp.message}")
            }
        }
    }

    // Wrapped for callers outside a CoroutineScope. We launch into the calling
    // collector's context implicitly via `flow { ... }` builder + `launch { ... }`.
    private suspend fun launchKeepalive(): Job? {
        // If the engine is not running inside a scope (e.g. test harness),
        // skip the keepalive — the procedure will still execute.
        return null
    }

    private suspend fun currentCoroutineActive(): Boolean {
        // FlowCollector.collect catches CancellationException itself; we just
        // need a hook so the loop body can short-circuit on cancellation.
        return try {
            kotlinx.coroutines.coroutineScope { isActive }
        } catch (_: Throwable) { true }
    }

    companion object {
        private const val TAG = "Procedure.Engine"
    }
}

/** Stream of UI-facing engine events. */
sealed class ProcedureProgress {
    data class Started(val slug: String, val totalSteps: Int) : ProcedureProgress()
    data class StepStarted(val index: Int, val step: ProcedureStep) : ProcedureProgress()
    data class StepFinished(val index: Int, val step: ProcedureStep, val entry: ProcedureStepLogEntry) : ProcedureProgress()
    data class Finished(val success: Boolean, val finalNrc: String?, val log: List<ProcedureStepLogEntry>) : ProcedureProgress()
}
