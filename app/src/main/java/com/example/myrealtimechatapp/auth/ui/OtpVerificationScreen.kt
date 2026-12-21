package com.example.myrealtimechatapp.auth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.myrealtimechatapp.auth.model.AuthState
import com.example.myrealtimechatapp.auth.viewmodel.AuthUiState
import com.example.myrealtimechatapp.auth.viewmodel.AuthViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtpVerificationScreen(
    otpState: AuthState.OtpRequired,
    uiState: AuthUiState,
    viewModel: AuthViewModel
) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("OTP Verification") },
                navigationIcon = {
                    IconButton(onClick = viewModel::cancelOtpFlow) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Cancel OTP"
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
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            AuthHeader(
                title = "Enter 6-Digit Code",
                subtitle = "Sent to ${otpState.phoneNumber}"
            )

            AuthStatusBanner(
                errorMessage = uiState.errorMessage,
                infoMessage = uiState.infoMessage
            )

            OtpCodeInput(
                otpCode = uiState.otpCode,
                onOtpCodeChanged = viewModel::onOtpCodeChanged,
                isError = uiState.otpError != null
            )

            if (uiState.otpError != null) {
                Text(
                    text = uiState.otpError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            PrimaryLoadingButton(
                text = if (otpState.isLinking) "Verify & Link Number" else "Verify & Sign In",
                isLoading = uiState.isLoading,
                onClick = viewModel::submitOtpCode,
                enabled = uiState.otpCode.length == 6
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        val activity = context.findActivity()
                        if (activity != null) {
                            viewModel.resendOtpCode(activity)
                        }
                    },
                    enabled = uiState.otpResendCooldownSeconds == 0 && !uiState.isLoading
                ) {
                    val label = if (uiState.otpResendCooldownSeconds > 0) {
                        "Resend in ${uiState.otpResendCooldownSeconds}s"
                    } else {
                        "Resend OTP"
                    }
                    Text(label)
                }

                TextButton(onClick = viewModel::cancelOtpFlow) {
                    Text("Change Phone Number")
                }
            }
        }
    }
}
