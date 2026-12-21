package com.example.myrealtimechatapp.auth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.myrealtimechatapp.auth.viewmodel.AuthUiState
import com.example.myrealtimechatapp.auth.viewmodel.AuthViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    uiState: AuthUiState,
    viewModel: AuthViewModel,
    onNavigateBackToLogin: () -> Unit,
    onNavigateToPhoneAuth: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Create Account") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBackToLogin) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Login"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AuthHeader(
                title = "Join HabeshaChat",
                subtitle = "Create your account. We will send an email verification link before full access."
            )

            AuthStatusBanner(
                errorMessage = uiState.errorMessage,
                infoMessage = uiState.infoMessage
            )

            OutlinedTextField(
                value = uiState.registerName,
                onValueChange = viewModel::onRegisterNameChanged,
                label = { Text("Full Name") },
                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                singleLine = true,
                isError = uiState.registerNameError != null,
                supportingText = uiState.registerNameError?.let { { Text(it) } },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = uiState.registerEmail,
                onValueChange = viewModel::onRegisterEmailChanged,
                label = { Text("Email Address") },
                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                isError = uiState.registerEmailError != null,
                supportingText = uiState.registerEmailError?.let { { Text(it) } },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            CountryPhoneField(
                selectedCountry = uiState.selectedCountry,
                onCountrySelected = viewModel::onCountryCodeSelected,
                phoneNumber = uiState.registerPhone,
                onPhoneNumberChanged = viewModel::onRegisterPhoneChanged,
                errorMessage = uiState.registerPhoneError,
                label = "Phone Number (Optional)"
            )

            PasswordTextField(
                value = uiState.registerPassword,
                onValueChange = viewModel::onRegisterPasswordChanged,
                label = "Password",
                errorMessage = uiState.registerPasswordError,
                supportingText = "At least 8 chars with uppercase, lowercase, and a number."
            )

            PasswordTextField(
                value = uiState.registerConfirmPassword,
                onValueChange = viewModel::onRegisterConfirmPasswordChanged,
                label = "Confirm Password",
                errorMessage = uiState.registerConfirmPasswordError
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = uiState.rememberMe,
                    onCheckedChange = viewModel::onRememberMeChanged
                )
                Text(
                    text = "Keep me signed in on this device",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            PrimaryLoadingButton(
                text = "Register Account",
                isLoading = uiState.isLoading,
                onClick = viewModel::submitRegistration
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onNavigateBackToLogin) {
                    Text("Already have an account? Sign In")
                }
                TextButton(onClick = onNavigateToPhoneAuth) {
                    Text("Use Phone Only")
                }
            }
        }
    }
}
