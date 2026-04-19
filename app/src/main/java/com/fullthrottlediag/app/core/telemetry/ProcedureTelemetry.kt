package com.fullthrottlediag.app.core.telemetry

import com.fullthrottlediag.app.core.model.ProcedureStep
import com.fullthrottlediag.app.core.model.ProcedureStepLogEntry

/**
 * Structured telemetry for OBDLink MX+ Service Procedure execution.
 *
 * All events use the shared `Procedure` Loki tag so the Grafana dashboard
 * can slice by procedure slug, NRC, adapter, and shop without needing to
 * dig into free-form log bodies.
 *
 * Event taxonomy:
 *   - `procedure.start`   — engine entered Run state
 *   - `procedure.step`    — single step finished (success / nrc / timeout)
 *   - `procedure.finish`  — terminal event (success | failed | cancelled)
 *
 * The `procedure.step` events carry per-step duration so we can build
 * heatmaps of slow steps (e.g. ECU Mode 0x27 retries on Ford BCMs).
 */
object ProcedureTelemetry {

    const val TAG = "Procedure"

    const val OP_START = "procedure.start"
    const val OP_STEP = "procedure.step"
    const val OP_FINISH = "procedure.finish"

    fun logStart(
        slug: String,
        procedureId: Int,
        runId: Int?,
        sessionId: Int?,
        totalSteps: Int,
        adapterModel: String,
        appVersion: String,
        mock: Boolean,
    ) {
        FtdTelemetry.log(
            severity = FtdTelemetry.SEVERITY_INFO,
            tag = TAG,
            message = "Procedure start slug=$slug runId=${runId ?: "?"} steps=$totalSteps adapter=$adapterModel mock=$mock",
            attributes = baseAttrs(slug, procedureId, runId, sessionId, adapterModel, appVersion, mock) + mapOf(
                "procedure.event" to OP_START,
                "procedure.total_steps" to totalSteps.toString(),
            ),
        )
    }

    fun logStep(
        slug: String,
        procedureId: Int,
        runId: Int?,
        sessionId: Int?,
        adapterModel: String,
        appVersion: String,
        mock: Boolean,
        step: ProcedureStep,
        entry: ProcedureStepLogEntry,
    ) {
        val severity = when (entry.status) {
            "ok", "branch", "skipped" -> FtdTelemetry.SEVERITY_DEBUG
            "nrc" -> FtdTelemetry.SEVERITY_WARN
            "timeout" -> FtdTelemetry.SEVERITY_WARN
            else -> FtdTelemetry.SEVERITY_INFO
        }
        val nrcSuffix = entry.nrc?.let { " nrc=$it" } ?: ""
        FtdTelemetry.log(
            severity = severity,
            tag = TAG,
            message = "Procedure step slug=$slug idx=${entry.index} kind=${entry.kind} status=${entry.status}$nrcSuffix dur=${entry.durationMs}ms",
            attributes = baseAttrs(slug, procedureId, runId, sessionId, adapterModel, appVersion, mock) + buildMap {
                put("procedure.event", OP_STEP)
                put("procedure.step_index", entry.index.toString())
                put("procedure.step_kind", entry.kind)
                put("procedure.step_status", entry.status)
                put("procedure.step_duration_ms", entry.durationMs.toString())
                step.label?.let { put("procedure.step_label", it.take(120)) }
                entry.nrc?.let { put("procedure.nrc", it) }
                step.targetEcuHex?.let { put("procedure.ecu", it) }
            },
        )
    }

    fun logFinish(
        slug: String,
        procedureId: Int,
        runId: Int?,
        sessionId: Int?,
        adapterModel: String,
        appVersion: String,
        mock: Boolean,
        status: String,
        finalNrc: String?,
        totalDurationMs: Long,
        stepCount: Int,
    ) {
        val severity = when (status) {
            "success" -> FtdTelemetry.SEVERITY_INFO
            "cancelled" -> FtdTelemetry.SEVERITY_INFO
            else -> FtdTelemetry.SEVERITY_WARN
        }
        FtdTelemetry.log(
            severity = severity,
            tag = TAG,
            message = "Procedure finish slug=$slug status=$status nrc=${finalNrc ?: "-"} steps=$stepCount dur=${totalDurationMs}ms",
            attributes = baseAttrs(slug, procedureId, runId, sessionId, adapterModel, appVersion, mock) + buildMap {
                put("procedure.event", OP_FINISH)
                put("procedure.status", status)
                put("procedure.steps_executed", stepCount.toString())
                put("procedure.total_duration_ms", totalDurationMs.toString())
                finalNrc?.let { put("procedure.final_nrc", it) }
            },
        )
    }

    private fun baseAttrs(
        slug: String,
        procedureId: Int,
        runId: Int?,
        sessionId: Int?,
        adapterModel: String,
        appVersion: String,
        mock: Boolean,
    ): Map<String, String> = buildMap {
        put("procedure.slug", slug)
        put("procedure.id", procedureId.toString())
        runId?.let { put("procedure.run_id", it.toString()) }
        sessionId?.let { put("procedure.session_id", it.toString()) }
        put("procedure.adapter", adapterModel)
        put("procedure.mock", mock.toString())
        put("app.version", appVersion)
        put("shop.id", FtdTelemetry.currentShopId)
        put("shop.name", FtdTelemetry.currentShopName)
        put("device.store_label", FtdTelemetry.deviceLabelForLogs)
    }
}
