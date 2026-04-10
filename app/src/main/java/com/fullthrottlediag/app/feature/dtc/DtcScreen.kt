package com.fullthrottlediag.app.feature.dtc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.DtcLookupResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DtcScreen(
    viewModel: DtcViewModel = hiltViewModel(),
) {
    val query    by viewModel.query.collectAsState()
    val uiState  by viewModel.result.collectAsState()
    val focusManager = LocalFocusManager.current

    Scaffold(
        topBar = { TopAppBar(title = { Text("DTC Lookup") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
                .imePadding(),
        ) {
            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value         = query,
                onValueChange = viewModel::onQueryChange,
                label         = { Text("Enter DTC Code (e.g. P0301)") },
                singleLine    = true,
                modifier      = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction      = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    viewModel.lookup()
                }),
                trailingIcon = {
                    IconButton(onClick = { focusManager.clearFocus(); viewModel.lookup() }) {
                        Icon(Icons.Filled.Search, "Look up")
                    }
                },
            )

            Spacer(Modifier.height(16.dp))

            when (val state = uiState) {
                is DtcUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                is DtcUiState.Found -> {
                    DtcResultCard(state.result)
                }
                is DtcUiState.Error -> {
                    Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                is DtcUiState.Idle -> {}
            }
        }
    }
}

@Composable
private fun DtcResultCard(result: DtcLookupResult) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    result.code,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color      = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                )
                result.severity?.let {
                    val severityColor = when (it.lowercase()) {
                        "high"   -> MaterialTheme.colorScheme.error
                        "medium" -> MaterialTheme.colorScheme.secondary
                        else     -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        it.replaceFirstChar { c -> c.uppercase() },
                        style = MaterialTheme.typography.labelMedium.copy(color = severityColor),
                    )
                }
            }

            if (!result.description.isNullOrBlank()) {
                Text(result.description, style = MaterialTheme.typography.bodyMedium)
            }

            if (result.possibleCauses.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Possible Causes",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                result.possibleCauses.forEach { cause ->
                    Text("• $cause", style = MaterialTheme.typography.bodySmall)
                }
            }

            if (!result.aiAnalysis.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "AI Analysis",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color      = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                Text(result.aiAnalysis, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
