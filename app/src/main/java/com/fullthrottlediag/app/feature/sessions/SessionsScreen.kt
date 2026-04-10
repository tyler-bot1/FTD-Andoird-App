package com.fullthrottlediag.app.feature.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.ui.components.SessionWebCardStyle
import com.fullthrottlediag.app.ui.components.WebSessionCard
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdMutedText
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsScreen(
    onSessionClick: (Int) -> Unit,
    onNewSessionClick: () -> Unit,
    viewModel: SessionsViewModel = hiltViewModel(),
) {
    val sessions by viewModel.sessions.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val isLoading = uiState is SessionsUiState.Loading
    var search by remember { mutableStateOf("") }
    var seeding by remember { mutableStateOf(false) }

    val filtered = sessions.filter { s ->
        if (search.isBlank()) true
        else {
            val q = search.lowercase()
            s.title.lowercase().contains(q) ||
                s.vehicleMake.lowercase().contains(q) ||
                s.vehicleModel.lowercase().contains(q) ||
                s.id.toString().contains(q)
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewSessionClick,
                containerColor = FtdAmber,
                shape = RoundedCornerShape(50),
            ) {
                Icon(Icons.Filled.Add, "New session")
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .widthIn(max = 900.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .border(1.dp, FtdNavyBorder, RoundedCornerShape(8.dp))
                        .background(FtdNavyCard, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.History, null, tint = FtdAmber, modifier = Modifier.size(22.dp))
                }
                Column {
                    Text(
                        "Session History",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        if (isLoading) "LOADING..." else "${sessions.size} RECORDS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            color = FtdMutedText,
                        ),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search make, model, title...") },
                    leadingIcon = { Icon(Icons.Filled.Search, null, tint = FtdMutedText) },
                    trailingIcon = if (search.isNotEmpty()) {
                        {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Filled.Close, "Clear")
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FtdAmber,
                        unfocusedBorderColor = FtdNavyBorder,
                        focusedContainerColor = FtdNavyCard,
                        unfocusedContainerColor = FtdNavyCard,
                    ),
                    shape = RoundedCornerShape(10.dp),
                )
                OutlinedButton(
                    onClick = {
                        seeding = true
                        viewModel.demoSeed { seeding = false }
                    },
                    enabled = !seeding,
                    border = androidx.compose.foundation.BorderStroke(1.dp, FtdAmber.copy(alpha = 0.3f)),
                ) {
                    if (seeding) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = FtdAmber)
                    } else {
                        Icon(Icons.Filled.Science, null, Modifier.size(16.dp), tint = FtdAmber)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("DEMO CASES", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace))
                }
            }

            when {
                isLoading && sessions.isEmpty() -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(4) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(130.dp)
                                    .background(FtdNavyCard, RoundedCornerShape(12.dp))
                                    .border(1.dp, FtdNavyBorder, RoundedCornerShape(12.dp)),
                            )
                        }
                    }
                }
                filtered.isEmpty() -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .border(2.dp, FtdNavyBorder, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Search, null, tint = FtdMutedText.copy(alpha = 0.4f), modifier = Modifier.size(32.dp))
                            Text(
                                "NO RECORDS MATCHING QUERY",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = FtdMutedText,
                            )
                        }
                    }
                }
                else -> {
                    filtered.chunked(2).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            row.forEach { session ->
                                WebSessionCard(
                                    session = session,
                                    style = SessionWebCardStyle.HistoryList,
                                    onClick = { onSessionClick(session.id) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(72.dp))
        }
    }
}
