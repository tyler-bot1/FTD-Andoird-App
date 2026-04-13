package com.fullthrottlediag.app.core.util

import java.util.Locale

/**
 * Normalizes AI diagnostic markdown for display: moves conviction/threshold lines
 * (component + %) to the top, condenses vertical whitespace, and formats percentages to 2 decimals.
 */
object AiMarkdownPreprocessor {

    /** Lines like `* **Canister:** 45%`, `- **Fuel cap:** 12.5 %`, or `**Canister:** 45%` */
    private val convictionLine = Regex(
        "^\\s*(?:[-*+]\\s+)?\\*\\*[^*]+\\*\\*\\s*:\\s*\\d+(?:\\.\\d+)?\\s*%\\s*$",
    )

    private val percentInLine = Regex("(\\d+(?:\\.\\d+)?)\\s*%")

    /**
     * @param reorderConviction if true, extract conviction-style bullets and prepend
     *   "### Conviction (quick view)"; otherwise only whitespace condensing + percent formatting.
     */
    fun forDisplay(markdown: String, reorderConviction: Boolean = true): String {
        val trimmed = markdown.trim().ifBlank { return "" }
        val withPercents = formatPercentagesTwoDecimals(trimmed)
        if (!reorderConviction) return condenseWhitespace(withPercents)

        val lines = withPercents.lines()
        val convLines = lines.filter { convictionLine.matches(it) }.map { it.trim() }
        if (convLines.isEmpty()) return condenseWhitespace(withPercents)

        val rest = lines.filterNot { convictionLine.matches(it) }.joinToString("\n").trim()
        val header = "### Conviction (quick view)\n\n${convLines.joinToString("\n")}"
        return condenseWhitespace(
            if (rest.isBlank()) header else "$header\n\n---\n\n$rest",
        )
    }

    private fun formatPercentagesTwoDecimals(text: String): String {
        return percentInLine.replace(text) { m ->
            val num = m.groupValues[1].toDoubleOrNull() ?: return@replace m.value
            String.format(Locale.US, "%.2f", num) + "%"
        }
    }

    private fun condenseWhitespace(text: String): String {
        return text
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }
}
