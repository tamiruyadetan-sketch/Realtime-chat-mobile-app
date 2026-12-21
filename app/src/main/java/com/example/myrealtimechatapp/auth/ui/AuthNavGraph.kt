package com.example.myrealtimechatapp.auth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.myrealtimechatapp.auth.model.AuthState
import com.example.myrealtimechatapp.auth.viewmodel.AuthViewModel

object AuthRoutes {
    const val LOGIN = "auth/login"
    const val REGISTER = "auth/register"
    const val PHONE_AUTH = "auth/phone"
    const val ACCOUNT_HOME = "auth/account"
    const val LINK_PHONE = "auth/link_phone"
}

/**
 * Top-level state-driven navigation root for Authentication & Account Management.
 *
 * Team integration note: when [AuthState] becomes [AuthState.Authenticated],
 * the main chat navigation (ChatScreen, GroupScreen, Calls) can be hosted directly
 * in place of or alongside [AccountSessionScreen].
 */
@Composable
fun AuthNavigationRoot(
    viewModel: AuthViewModel,
    unauthenticatedNavController: NavHostController = rememberNavController(),
    authenticatedNavController: NavHostController = rememberNavController()
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        when (val state = authState) {
            AuthState.Loading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "Checking HabeshaChat session...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            is AuthState.OtpRequired -> {
                OtpVerificationScreen(
                    otpState = state,
                    uiState = uiState,
                    viewModel = viewModel
                )
            }

            is AuthState.EmailVerificationRequired -> {
                EmailVerificationScreen(
                    verificationState = state,
                    uiState = uiState,
                    viewModel = viewModel
                )
            }

            AuthState.Unauthenticated -> {
                NavHost(
                    navController = unauthenticatedNavController,
                    startDestination = AuthRoutes.LOGIN
                ) {
                    composable(AuthRoutes.LOGIN) {
                        LoginScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            onNavigateToRegister = {
                                viewModel.clearMessages()
                                unauthenticatedNavController.navigate(AuthRoutes.REGISTER)
                            }
                        )
                    }
                    composable(AuthRoutes.REGISTER) {
                        RegisterScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            onNavigateBackToLogin = {
                                viewModel.clearMessages()
                                unauthenticatedNavController.popBackStack()
                            },
                            onNavigateToPhoneAuth = {
                                viewModel.clearMessages()
                                unauthenticatedNavController.navigate(AuthRoutes.PHONE_AUTH)
                            }
                        )
                    }
                    composable(AuthRoutes.PHONE_AUTH) {
                        PhoneAuthScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            isLinking = false,
                            onNavigateBack = {
                                viewModel.clearMessages()
                                unauthenticatedNavController.popBackStack()
                            }
                        )
                    }
                }
            }

            is AuthState.Authenticated -> {
                NavHost(
                    navController = authenticatedNavController,
                    startDestination = AuthRoutes.ACCOUNT_HOME
                ) {
                    composable(AuthRoutes.ACCOUNT_HOME) {
                        AccountSessionScreen(
                            authState = state,
                            uiState = uiState,
                            viewModel = viewModel,
                            onLinkPhoneNumber = {
                                viewModel.clearMessages()
                                authenticatedNavController.navigate(AuthRoutes.LINK_PHONE)
                            }
                        )
                    }
                    composable(AuthRoutes.LINK_PHONE) {
                        PhoneAuthScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            isLinking = true,
                            onNavigateBack = {
                                viewModel.clearMessages()
                                authenticatedNavController.popBackStack()
                            }
                        )
                    }
                }
            }
        }
    }
}
