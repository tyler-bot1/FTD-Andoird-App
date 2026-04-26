package com.fullthrottlediag.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import com.fullthrottlediag.app.core.util.AiMarkdownPreprocessor
import com.mikepenz.markdown.compose.Markdown
import com.mikepenz.markdown.model.DefaultMarkdownColors
import com.mikepenz.markdown.model.DefaultMarkdownTypography

/**
 * Renders markdown (headings, lists, code) for AI text.
 * @param aiDiagnosticLayout When true, conviction/threshold lines are moved to a compact block at the top
 *   and percentages are shown with 2 decimal places (session / streaming analysis).
 */
@Composable
fun FtdMarkdown(
    content: String,
    modifier: Modifier = Modifier,
    aiDiagnosticLayout: Boolean = false,
) {
    val processed = remember(content, aiDiagnosticLayout) {
        AiMarkdownPreprocessor.forDisplay(content, reorderConviction = aiDiagnosticLayout)
    }
    val scheme = MaterialTheme.colorScheme
    val typo = MaterialTheme.typography
    val colors = DefaultMarkdownColors(
        text = scheme.onSurface,
        codeText = scheme.onSurface,
        inlineCodeText = scheme.primary,
        linkText = scheme.primary,
        codeBackground = scheme.surfaceContainerHigh,
        inlineCodeBackground = scheme.surfaceContainerHigh,
        dividerColor = scheme.outline,
        tableText = scheme.onSurface,
        tableBackground = scheme.surfaceContainerLow,
    )
    val linkStyle = TextLinkStyles(style = SpanStyle(color = scheme.primary))
    val typography = DefaultMarkdownTypography(
        h1 = typo.headlineSmall,
        h2 = typo.titleLarge,
        h3 = typo.titleMedium,
        h4 = typo.titleSmall,
        h5 = typo.titleSmall,
        h6 = typo.labelLarge,
        text = typo.bodyMedium,
        code = typo.bodySmall,
        inlineCode = typo.bodySmall,
        quote = typo.bodyMedium,
        paragraph = typo.bodyMedium,
        ordered = typo.bodyMedium,
        bullet = typo.bodyMedium,
        list = typo.bodyMedium,
        link = typo.bodyMedium.copy(color = scheme.primary),
        textLink = linkStyle,
    )
    Markdown(
        content = processed,
        modifier = modifier,
        colors = colors,
        typography = typography,
    )
}
