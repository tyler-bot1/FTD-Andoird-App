package com.fullthrottlediag.app.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray800
import com.fullthrottlediag.app.ui.theme.FtdGray900
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdOrange

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val isLoading = uiState is AuthUiState.Loading

    LaunchedEffect(uiState) {
        if (uiState is AuthUiState.Success) {
            onLoginSuccess()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(FtdGray950, FtdGray900, FtdGray800),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Logo / wordmark
            Text(
                "FTD",
                fontSize = 48.sp,
                fontWeight = FontWeight.ExtraBold,
                color = FtdOrange,
                letterSpacing = 4.sp,
            )
            Text(
                "DIAGNOSTIC COMMAND CENTER",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = FtdGray400,
                letterSpacing = 3.sp,
            )

            Spacer(Modifier.height(48.dp))

            // Username field
            OutlinedTextField(
                value = username,
                onValueChange = {
                    username = it
                    if (uiState is AuthUiState.Error) viewModel.clearError()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) keyboardController?.show() },
                label = { Text("Username", color = FtdGray400) },
                leadingIcon = {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = FtdGray400)
                },
                singleLine = true,
                enabled = !isLoading,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = FtdGray100,
                    unfocusedTextColor = FtdGray100,
                    focusedBorderColor = FtdOrange,
                    unfocusedBorderColor = FtdBorder,
                    focusedContainerColor = FtdCardBg,
                    unfocusedContainerColor = FtdCardBg,
                    cursorColor = FtdOrange,
                ),
                shape = RoundedCornerShape(8.dp),
            )

            Spacer(Modifier.height(12.dp))

            // Password field
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    if (uiState is AuthUiState.Error) viewModel.clearError()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) keyboardController?.show() },
                label = { Text("Password", color = FtdGray400) },
                leadingIcon = {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = FtdGray400)
                },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (showPassword) "Hide password" else "Show password",
                            tint = FtdGray400,
                        )
                    }
                },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                enabled = !isLoading,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        viewModel.login(username, password)
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = FtdGray100,
                    unfocusedTextColor = FtdGray100,
                    focusedBorderColor = FtdOrange,
                    unfocusedBorderColor = FtdBorder,
                    focusedContainerColor = FtdCardBg,
                    unfocusedContainerColor = FtdCardBg,
                    cursorColor = FtdOrange,
                ),
                shape = RoundedCornerShape(8.dp),
            )

            // Error message
            if (uiState is AuthUiState.Error) {
                Spacer(Modifier.height(8.dp))
                Text(
                    (uiState as AuthUiState.Error).message,
                    color = FtdError,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(24.dp))

            // Sign in button
            Button(
                onClick = {
                    focusManager.clearFocus()
                    viewModel.login(username, password)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                enabled = !isLoading && username.isNotBlank() && password.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
                shape = RoundedCornerShape(8.dp),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = FtdGray100,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        "Sign In",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = FtdGray100,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                "Full Throttle Diagnostics",
                fontSize = 10.sp,
                color = FtdAmber.copy(alpha = 0.5f),
                letterSpacing = 1.sp,
            )
        }
    }
}
