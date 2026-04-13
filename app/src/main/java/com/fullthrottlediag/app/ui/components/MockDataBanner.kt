package com.fullthrottlediag.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fullthrottlediag.app.core.bt.MockObdConfig

/**
 * Bright banner shown whenever mock OBD data mode is active.
 * Composed at the top of any screen that uses live OBD data.
 *
 * To disable mock mode: set MOCK_OBD=false in app/build.gradle.kts (debug block).
 */
@Composable
fun MockDataBanner(modifier: Modifier = Modifier) {
    if (!MockObdConfig.enabled) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFFFF6600))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Science,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "MOCK DATA — No real OBD adapter. Set MOCK_OBD=false in build.gradle.kts to use hardware.",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            modifier = Modifier.weight(1f),
        )
    }
}
