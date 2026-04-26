package com.fullthrottlediag.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Drop-in replacement for the static Leroy logo used across the app.
 *
 * Now renders the animated [LeroyPulseBadge] — a live HUD badge with a rotating radar
 * sweep, pulsing heartbeat trace, and expanding ring. The signature is preserved so
 * existing call sites don't need changes.
 *
 * @param tint Kept for source compatibility with the previous tinted-silhouette variant.
 *   The pulse badge renders its own palette, so the value is ignored.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun LeroyIcon(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color? = null,
    contentDescription: String? = null,
) {
    LeroyPulseBadge(
        modifier = modifier,
        size = size,
        contentDescription = contentDescription,
    )
}
