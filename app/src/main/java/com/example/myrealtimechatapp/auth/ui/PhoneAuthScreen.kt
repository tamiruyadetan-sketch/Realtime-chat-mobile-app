package com.example.myrealtimechatapp.auth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.myrealtimechatapp.auth.validation.AuthValidator
import com.example.myrealtimechatapp.auth.viewmodel.AuthUiState
import com.example.myrealtimechatapp.auth.viewmodel.AuthViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneAuthScreen(
    uiState: AuthUiState,
    viewModel: AuthViewModel,
    isLinking: Boolean,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val previewE164 = if (uiState.phoneInput.isNotBlank()) {
        AuthValidator.normalizePhoneNumber(uiState.selectedCountry.dialCode, uiState.phoneInput)
    } else {
        null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (isLinking) "Link Phone Number" else "Phone Authentication")
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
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
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            AuthHeader(
                title = if (isLinking) "Verify & Link Phone" else "Sign in with Phone",
                subtitle = "We will send a one-time 6-digit SMS verification code (OTP) to your number."
            )

            AuthStatusBanner(
                errorMessage = uiState.errorMessage,
                infoMessage = uiState.infoMessage
            )

            CountryPhoneField(
                selectedCountry = uiState.selectedCountry,
                onCountrySelected = viewModel::onCountryCodeSelected,
                phoneNumber = uiState.phoneInput,
                onPhoneNumberChanged = viewModel::onPhoneInputChanged,
                errorMessage = uiState.phoneError
            )

            if (previewE164 != null) {
                Text(
                    text = "Formatted number: $previewE164",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            PrimaryLoadingButton(
                text = "Send Verification Code",
                isLoading = uiState.isLoading,
                onClick = {
                    val activity = context.findActivity()
                    if (activity != null) {
                        viewModel.submitPhoneNumber(activity = activity, isLinking = isLinking)
                    }
                }
            )
        }
    }
}
