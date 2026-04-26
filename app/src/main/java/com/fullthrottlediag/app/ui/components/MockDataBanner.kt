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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * Bright banner shown whenever mock data mode is active.
 * Composes at the top of any screen that uses live OBD data.
 *
 * Reacts instantly to the admin toggle in [AdminScreen] via
 * [MockDataViewModel] → [MockDataManager] → [MockObdConfig].
 */
@Composable
fun MockDataBanner(modifier: Modifier = Modifier) {
    val viewModel: MockDataViewModel = hiltViewModel()
    val isMockEnabled by viewModel.isMockEnabled.collectAsState()
    if (!isMockEnabled) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF0F2A33))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Science,
            contentDescription = null,
            tint = Color(0xFF31D8F0),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "MOCK DATA — Simulated OBD. Toggle off in Admin \u2192 Mock Data to use real hardware.",
            color = Color(0xFFB4BCCA),
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            modifier = Modifier.weight(1f),
        )
    }
}
