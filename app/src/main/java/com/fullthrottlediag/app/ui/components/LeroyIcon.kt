package com.fullthrottlediag.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fullthrottlediag.app.R

/**
 * Drop-in replacement for the sparkle/AutoAwesome icon used across the app.
 * Renders the Leroy logo (the app's AI agent brand) at the requested size.
 *
 * @param tint When non-null, the logo is rendered as a single-color silhouette —
 *   use this everywhere we previously called `Icon(Icons.Filled.AutoAwesome, tint = ...)`.
 *   When null, the full-color logo is shown (use on splash / hero placements).
 */
@Composable
fun LeroyIcon(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color? = null,
    contentDescription: String? = null,
) {
    Image(
        painter = painterResource(id = R.drawable.leroy_logo),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        colorFilter = tint?.let { ColorFilter.tint(it) },
    )
}
