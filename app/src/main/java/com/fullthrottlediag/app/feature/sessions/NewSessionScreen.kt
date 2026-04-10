package com.fullthrottlediag.app.feature.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.CreateSessionRequest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewSessionScreen(
    onSessionCreated: (Int) -> Unit,
    onBack: () -> Unit,
    viewModel: SessionsViewModel = hiltViewModel(),
) {
    var title           by remember { mutableStateOf("") }
    var vehicleMake     by remember { mutableStateOf("") }
    var vehicleModel    by remember { mutableStateOf("") }
    var vehicleYear     by remember { mutableStateOf("") }
    var vehicleVin      by remember { mutableStateOf("") }
    var concern         by remember { mutableStateOf("") }

    val uiState by viewModel.uiState.collectAsState()
    val isLoading = uiState is SessionsUiState.Loading

    val canSubmit = title.isNotBlank() && vehicleMake.isNotBlank() &&
                    vehicleModel.isNotBlank() && vehicleYear.length == 4

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New Session") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value         = title,
                onValueChange = { title = it },
                label         = { Text("Session Title *") },
                singleLine    = true,
                modifier      = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            OutlinedTextField(
                value         = vehicleMake,
                onValueChange = { vehicleMake = it },
                label         = { Text("Make *") },
                singleLine    = true,
                modifier      = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            OutlinedTextField(
                value         = vehicleModel,
                onValueChange = { vehicleModel = it },
                label         = { Text("Model *") },
                singleLine    = true,
                modifier      = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            OutlinedTextField(
                value         = vehicleYear,
                onValueChange = { if (it.length <= 4) vehicleYear = it },
                label         = { Text("Year *") },
                singleLine    = true,
                modifier      = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedTextField(
                value         = vehicleVin,
                onValueChange = { vehicleVin = it.uppercase() },
                label         = { Text("VIN (optional)") },
                singleLine    = true,
                modifier      = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            )
            OutlinedTextField(
                value         = concern,
                onValueChange = { concern = it },
                label         = { Text("Customer Concern (optional)") },
                modifier      = Modifier.fillMaxWidth().height(120.dp),
                maxLines      = 4,
            )

            if (uiState is SessionsUiState.Error) {
                Text(
                    (uiState as SessionsUiState.Error).message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Button(
                onClick  = {
                    viewModel.createSession(
                        CreateSessionRequest(
                            title        = title.trim(),
                            vehicleMake  = vehicleMake.trim(),
                            vehicleModel = vehicleModel.trim(),
                            vehicleYear  = vehicleYear.toIntOrNull() ?: 0,
                            vehicleVin   = vehicleVin.takeIf { it.isNotBlank() },
                            customerConcern = concern.takeIf { it.isNotBlank() },
                        ),
                        onCreated = onSessionCreated,
                    )
                },
                enabled  = canSubmit && !isLoading,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Create Session")
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
