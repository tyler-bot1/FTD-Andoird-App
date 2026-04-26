package com.fullthrottlediag.app.core.telemetry

/**
 * Builds OTLP JSON log export bodies matching what Grafana Alloy's OTLP HTTP
 * receiver expects. Shared with [FtdTelemetry] and unit-tested.
 */
data class OtlpResourceMeta(
    val appVersion: String,
    val deviceId: String,
    val deviceModel: String,
    val osVersion: String,
    val deviceLabel: String,
)

data class OtlpLogLine(
    val timeNs: Long,
    val severity: Int,
    val severityText: String,
    val body: String,
    val tag: String,
    val screen: String,
    val user: String,
    /** Extra OTLP log record attributes (e.g. AI usage tags). */
    val attributes: Map<String, String> = emptyMap(),
)

object OtlpJsonBuilder {

    fun build(meta: OtlpResourceMeta, lines: List<OtlpLogLine>): String {
        val resourceAttrs = buildString {
            append("""{"key":"service.name","value":{"stringValue":"ftd-android"}},""")
            append("""{"key":"service.version","value":{"stringValue":"${meta.appVersion.esc()}"}},""")
            append("""{"key":"device.id","value":{"stringValue":"${meta.deviceId.esc()}"}},""")
            append("""{"key":"device.model","value":{"stringValue":"${meta.deviceModel.esc()}"}},""")
            append("""{"key":"device.label","value":{"stringValue":"${meta.deviceLabel.esc()}"}},""")
            append("""{"key":"os.version","value":{"stringValue":"${meta.osVersion.esc()}"}}""")
        }

        val logRecords = lines.joinToString(",") { r ->
            buildString {
                append("""{"timeUnixNano":"${r.timeNs}",""")
                append(""""severityNumber":${r.severity},""")
                append(""""severityText":"${r.severityText}",""")
                append(""""body":{"stringValue":"${r.body.esc()}"},""")
                append(""""attributes":[""")
                append("""{"key":"tag","value":{"stringValue":"${r.tag.esc()}"}},""")
                append("""{"key":"screen","value":{"stringValue":"${r.screen.esc()}"}},""")
                append("""{"key":"user","value":{"stringValue":"${r.user.esc()}"}}""")
                for ((k, v) in r.attributes.entries.sortedBy { it.key }) {
                    append(""",{"key":"${k.esc()}","value":{"stringValue":"${v.esc()}"}}""")
                }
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
}
