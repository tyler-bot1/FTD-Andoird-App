package com.fullthrottlediag.app.core.telemetry

import com.fullthrottlediag.app.core.db.entity.SessionEntity
import com.fullthrottlediag.app.core.model.LlmTokenUsage

/**
 * Structured AI / LLM interaction logs for Grafana Loki (via OTLP → Alloy).
 * Includes vehicle and shop context where available; token counts when the API returns them,
 * otherwise character-based estimates and explicit [USAGE_SOURCE] tags.
 */
object AiUsageTelemetry {

    const val TAG = "AiUsage"

    const val OP_ANALYZE_BATCH = "analyze_batch"
    const val OP_ANALYZE_STREAM = "analyze_stream"
    const val OP_DTC_LOOKUP = "dtc_lookup"

    private const val USAGE_REPORTED = "reported"
    private const val USAGE_ESTIMATED_CHARS = "estimated_chars"

    fun logAnalyzeBatch(
        sessionId: Int,
        session: SessionEntity?,
        httpStatus: Int,
        durationMs: Long,
        analysisChars: Int,
        usage: LlmTokenUsage?,
        error: String?,
    ) {
        val body = buildString {
            append("AI $OP_ANALYZE_BATCH session=$sessionId http=$httpStatus ${durationMs}ms")
            if (error != null) append(" error=").append(error.take(200))
            else append(" analysisChars=").append(analysisChars)
            usage?.totalTokens?.let { append(" totalTokens=").append(it) }
        }
        FtdTelemetry.log(
            severity = if (error != null && httpStatus >= 500) FtdTelemetry.SEVERITY_ERROR
            else if (error != null || httpStatus >= 400) FtdTelemetry.SEVERITY_WARN
            else FtdTelemetry.SEVERITY_INFO,
            tag = TAG,
            message = body,
            throwable = null,
            attributes = baseAttrs(OP_ANALYZE_BATCH, session) + mapOf(
                "ai.session_id" to sessionId.toString(),
                "http.status" to httpStatus.toString(),
                "http.duration_ms" to durationMs.toString(),
                "llm.output_chars" to analysisChars.toString(),
            ) + usageAttrs(usage, analysisChars) + resultAttrs(error),
        )
    }

    fun logAnalyzeStream(
        sessionId: Int,
        session: SessionEntity?,
        httpStatus: Int,
        durationMs: Long,
        requestBodyChars: Int,
        outputChars: Int,
        usage: LlmTokenUsage?,
        error: String?,
    ) {
        val body = buildString {
            append("AI $OP_ANALYZE_STREAM session=$sessionId http=$httpStatus ${durationMs}ms")
            append(" outChars=").append(outputChars)
            if (error != null) append(" error=").append(error.take(200))
            usage?.totalTokens?.let { append(" totalTokens=").append(it) }
        }
        FtdTelemetry.log(
            severity = if (error != null && httpStatus >= 500) FtdTelemetry.SEVERITY_ERROR
            else if (error != null || httpStatus >= 400) FtdTelemetry.SEVERITY_WARN
            else FtdTelemetry.SEVERITY_INFO,
            tag = TAG,
            message = body,
            throwable = null,
            attributes = baseAttrs(OP_ANALYZE_STREAM, session) + mapOf(
                "ai.session_id" to sessionId.toString(),
                "http.status" to httpStatus.toString(),
                "http.duration_ms" to durationMs.toString(),
                "llm.request_chars" to requestBodyChars.toString(),
                "llm.output_chars" to outputChars.toString(),
            ) + usageAttrs(usage, outputChars, requestBodyChars) + resultAttrs(error),
        )
    }

    /** Client-side cache hit: no network / no new token usage from the provider. */
    fun logDtcLookupCacheHit(code: String, responseChars: Int, hasAiAnalysis: Boolean) {
        val body = "AI $OP_DTC_LOOKUP cache_hit code=$code responseChars=$responseChars hasAiAnalysis=$hasAiAnalysis"
        FtdTelemetry.log(
            severity = FtdTelemetry.SEVERITY_INFO,
            tag = TAG,
            message = body,
            throwable = null,
            attributes = baseAttrs(OP_DTC_LOOKUP, null) + mapOf(
                "ai.dtc_code" to code,
                "llm.response_chars" to responseChars.toString(),
                "ai.has_ai_analysis" to hasAiAnalysis.toString(),
                "result" to "cache_hit",
                "llm.usage_source" to "client_cache",
            ),
        )
    }

    fun logDtcLookup(
        code: String,
        httpStatus: Int,
        durationMs: Long,
        responseChars: Int,
        usage: LlmTokenUsage?,
        hasAiAnalysis: Boolean,
        error: String?,
    ) {
        val body = buildString {
            append("AI $OP_DTC_LOOKUP code=$code http=$httpStatus ${durationMs}ms")
            append(" responseChars=").append(responseChars)
            append(" hasAiAnalysis=").append(hasAiAnalysis)
            if (error != null) append(" error=").append(error.take(200))
            usage?.totalTokens?.let { append(" totalTokens=").append(it) }
        }
        FtdTelemetry.log(
            severity = if (error != null && httpStatus >= 500) FtdTelemetry.SEVERITY_ERROR
            else if (error != null || httpStatus >= 400) FtdTelemetry.SEVERITY_WARN
            else FtdTelemetry.SEVERITY_INFO,
            tag = TAG,
            message = body,
            throwable = null,
            attributes = baseAttrs(OP_DTC_LOOKUP, null) + mapOf(
                "ai.dtc_code" to code,
                "http.status" to httpStatus.toString(),
                "http.duration_ms" to durationMs.toString(),
                "llm.response_chars" to responseChars.toString(),
                "ai.has_ai_analysis" to hasAiAnalysis.toString(),
            ) + usageAttrs(usage, responseChars) + resultAttrs(error),
        )
    }

    private fun baseAttrs(operation: String, session: SessionEntity?): Map<String, String> {
        val vin = session?.vehicleVin?.trim().orEmpty()
        val vinSuffix = when {
            vin.length >= 4 -> vin.takeLast(4)
            vin.isNotEmpty() -> vin
            else -> ""
        }
        return buildMap {
            put("ai.operation", operation)
            put("shop.id", FtdTelemetry.currentShopId)
            put("shop.name", FtdTelemetry.currentShopName)
            put("device.store_label", FtdTelemetry.deviceLabelForLogs)
            session?.let { s ->
                put("vehicle.make", s.vehicleMake)
                put("vehicle.model", s.vehicleModel)
                put("vehicle.year", s.vehicleYear.toString())
                if (vinSuffix.isNotEmpty()) put("vehicle.vin_suffix", vinSuffix)
            }
        }
    }

    private fun usageAttrs(
        usage: LlmTokenUsage?,
        outputChars: Int,
        requestChars: Int = 0,
    ): Map<String, String> {
        val reported = usage != null && (
            usage.promptTokens != null || usage.completionTokens != null || usage.totalTokens != null
            )
        return buildMap {
            if (reported) {
                put("llm.usage_source", USAGE_REPORTED)
                usage?.promptTokens?.let { put("llm.prompt_tokens", it.toString()) }
                usage?.completionTokens?.let { put("llm.completion_tokens", it.toString()) }
                usage?.totalTokens?.let { put("llm.total_tokens", it.toString()) }
            } else {
                put("llm.usage_source", USAGE_ESTIMATED_CHARS)
                // Rough token proxy (~4 chars/token) for dashboards when the API omits usage
                val estOut = (outputChars + 3) / 4
                put("llm.est_output_tokens", estOut.toString())
                if (requestChars > 0) {
                    val estIn = (requestChars + 3) / 4
                    put("llm.est_prompt_tokens", estIn.toString())
                    put("llm.est_total_tokens", (estIn + estOut).toString())
                }
            }
        }
    }

    private fun resultAttrs(error: String?): Map<String, String> =
        if (error == null) mapOf("result" to "success")
        else mapOf("result" to "error", "error.message" to error.take(500))
}
