package com.example.myrealtimechatapp.auth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.myrealtimechatapp.auth.viewmodel.AuthUiState
import com.example.myrealtimechatapp.auth.viewmodel.AuthViewModel

@Composable
fun LoginScreen(
    uiState: AuthUiState,
    viewModel: AuthViewModel,
    onNavigateToRegister: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Email, 1 = Phone
    val context = LocalContext.current

    if (uiState.showPasswordResetDialog) {
        PasswordResetDialog(
            email = uiState.passwordResetEmail,
            errorMessage = uiState.passwordResetError,
            isLoading = uiState.isLoading,
            onEmailChanged = viewModel::onPasswordResetEmailChanged,
            onDismiss = viewModel::dismissPasswordResetDialog,
            onSubmit = viewModel::submitPasswordReset
        )
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            AuthHeader(
                title = "Welcome back",
                subtitle = "Sign in to continue your HabeshaChat conversations."
            )

            AuthStatusBanner(
                errorMessage = uiState.errorMessage,
                infoMessage = uiState.infoMessage
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        viewModel.clearMessages()
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Text("Email & Password")
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        viewModel.clearMessages()
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) {
                    Text("Phone OTP")
                }
            }

            if (selectedTab == 0) {
                OutlinedTextField(
                    value = uiState.loginEmail,
                    onValueChange = viewModel::onLoginEmailChanged,
                    label = { Text("Email Address") },
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    isError = uiState.loginEmailError != null,
                    supportingText = uiState.loginEmailError?.let { { Text(it) } },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                PasswordTextField(
                    value = uiState.loginPassword,
                    onValueChange = viewModel::onLoginPasswordChanged,
                    label = "Password",
                    errorMessage = uiState.loginPasswordError
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = uiState.rememberMe,
                            onCheckedChange = viewModel::onRememberMeChanged
                        )
                        Text(
                            text = "Keep session active",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    TextButton(onClick = viewModel::openPasswordResetDialog) {
                        Text("Forgot password?")
                    }
                }

                PrimaryLoadingButton(
                    text = "Sign In",
                    isLoading = uiState.isLoading,
                    onClick = viewModel::submitEmailLogin
                )
            } else {
                CountryPhoneField(
                    selectedCountry = uiState.selectedCountry,
                    onCountrySelected = viewModel::onCountryCodeSelected,
                    phoneNumber = uiState.phoneInput,
                    onPhoneNumberChanged = viewModel::onPhoneInputChanged,
                    errorMessage = uiState.phoneError
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = uiState.rememberMe,
                        onCheckedChange = viewModel::onRememberMeChanged
                    )
                    Text(
                        text = "Keep session active (30 days)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                PrimaryLoadingButton(
                    text = "Send OTP Code",
                    isLoading = uiState.isLoading,
                    onClick = {
                        val activity = context.findActivity()
                        if (activity != null) {
                            viewModel.submitPhoneNumber(activity = activity, isLinking = false)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = onNavigateToRegister,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Create a New Account")
            }
        }
    }
}

@Composable
private fun PasswordResetDialog(
    email: String,
    errorMessage: String?,
    isLoading: Boolean,
    onEmailChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset Password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter your registered email address and we will send a password reset link.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = onEmailChanged,
                    label = { Text("Email Address") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSubmit, enabled = !isLoading) {
                Text("Send Link")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
