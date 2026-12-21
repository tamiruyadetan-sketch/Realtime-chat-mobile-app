package com.example.myrealtimechatapp.auth.state

import android.app.Activity
import com.example.myrealtimechatapp.auth.model.AuthResult
import com.example.myrealtimechatapp.auth.model.AuthState
import com.example.myrealtimechatapp.auth.model.AuthUser
import com.example.myrealtimechatapp.auth.model.PhoneVerificationEvent
import com.example.myrealtimechatapp.auth.model.UserSession
import com.example.myrealtimechatapp.auth.repository.AuthRepository
import com.example.myrealtimechatapp.auth.session.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Single source of truth for application-wide Authentication State Management and Session lifecycle.
 *
 * Combines live Firebase auth observations with persisted [UserSession] state so the UI
 * immediately reacts to registration, login, email verification, phone OTP, session expiration,
 * and logout.
 */
class AuthStateManager(
    private val authRepository: AuthRepository,
    private val sessionManager: SessionManager,
    private val scope: CoroutineScope
) {
    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _pendingOtpVerification = MutableStateFlow<PendingOtp?>(null)
    private var rememberMePreference: Boolean = true
    private var lastResendingToken: Any? = null
    private var otpJob: Job? = null

    data class PendingOtp(
        val phoneNumber: String,
        val verificationId: String,
        val isLinking: Boolean
    )

    init {
        observeAuthAndSession()
    }

    private fun observeAuthAndSession() {
        scope.launch {
            authRepository.observeAuthChanges().collectLatest { user ->
                reconcileState(user)
            }
        }
    }

    private suspend fun reconcileState(user: AuthUser?) {
        val pendingOtp = _pendingOtpVerification.value
        if (pendingOtp != null) {
            _authState.value = AuthState.OtpRequired(
                phoneNumber = pendingOtp.phoneNumber,
                verificationId = pendingOtp.verificationId,
                isLinking = pendingOtp.isLinking
            )
            return
        }

        if (user == null) {
            sessionManager.clearSession()
            _authState.value = AuthState.Unauthenticated
            return
        }

        val existingSession = sessionManager.currentSession()
        if (existingSession != null &&
            existingSession.userId == user.uid &&
            !sessionManager.isSessionValid(existingSession)
        ) {
            // Session exceeded configured inactivity timeout; sign out cleanly.
            authRepository.logout()
            sessionManager.clearSession()
            _authState.value = AuthState.Unauthenticated
            return
        }

        val session = if (existingSession != null && existingSession.userId == user.uid) {
            sessionManager.syncWithUser(user)
        } else {
            sessionManager.startSession(user = user, rememberMe = rememberMePreference)
        }

        _authState.value = if (!user.hasVerifiedAccess) {
            AuthState.EmailVerificationRequired(user = user)
        } else {
            AuthState.Authenticated(user = user, session = session)
        }
    }

    suspend fun registerWithEmail(
        displayName: String,
        email: String,
        password: String,
        optionalPhoneNumber: String? = null,
        rememberMe: Boolean = true
    ): AuthResult<AuthUser> {
        rememberMePreference = rememberMe
        val result = authRepository.registerWithEmail(
            displayName = displayName,
            email = email,
            password = password,
            optionalPhoneNumber = optionalPhoneNumber
        )
        if (result is AuthResult.Success) {
            val session = sessionManager.startSession(
                user = result.data,
                rememberMe = rememberMe
            )
            _authState.value = if (!result.data.hasVerifiedAccess) {
                AuthState.EmailVerificationRequired(result.data)
            } else {
                AuthState.Authenticated(result.data, session)
            }
        }
        return result
    }

    suspend fun loginWithEmail(
        email: String,
        password: String,
        rememberMe: Boolean = true
    ): AuthResult<AuthUser> {
        rememberMePreference = rememberMe
        val result = authRepository.loginWithEmail(email = email, password = password)
        if (result is AuthResult.Success) {
            val session = sessionManager.startSession(
                user = result.data,
                rememberMe = rememberMe
            )
            _authState.value = if (!result.data.hasVerifiedAccess) {
                AuthState.EmailVerificationRequired(result.data)
            } else {
                AuthState.Authenticated(result.data, session)
            }
        }
        return result
    }

    suspend fun sendEmailVerification(): AuthResult<Unit> {
        return authRepository.sendEmailVerification()
    }

    suspend fun checkEmailVerificationStatus(): AuthResult<AuthUser> {
        val result = authRepository.reloadCurrentUser()
        if (result is AuthResult.Success) {
            val session = sessionManager.syncWithUser(result.data)
            _authState.value = if (!result.data.hasVerifiedAccess) {
                AuthState.EmailVerificationRequired(result.data)
            } else {
                AuthState.Authenticated(result.data, session)
            }
        }
        return result
    }

    suspend fun sendPasswordResetEmail(email: String): AuthResult<Unit> {
        return authRepository.sendPasswordResetEmail(email)
    }

    fun startPhoneOtpVerification(
        activity: Activity,
        phoneNumber: String,
        isLinking: Boolean = false,
        isResend: Boolean = false,
        rememberMe: Boolean = true,
        onError: (String) -> Unit,
        onCodeDispatched: () -> Unit = {}
    ) {
        rememberMePreference = rememberMe
        otpJob?.cancel()
        otpJob = scope.launch {
            val tokenToUse = if (isResend) lastResendingToken else null
            authRepository.sendPhoneOtp(
                activity = activity,
                phoneNumber = phoneNumber,
                resendingToken = tokenToUse
            ).collect { event ->
                when (event) {
                    is PhoneVerificationEvent.CodeSent -> {
                        lastResendingToken = event.resendingToken
                        _pendingOtpVerification.value = PendingOtp(
                            phoneNumber = event.phoneNumber,
                            verificationId = event.verificationId,
                            isLinking = isLinking
                        )
                        _authState.value = AuthState.OtpRequired(
                            phoneNumber = event.phoneNumber,
                            verificationId = event.verificationId,
                            isLinking = isLinking
                        )
                        onCodeDispatched()
                    }
                    is PhoneVerificationEvent.AutoVerified -> {
                        _pendingOtpVerification.value = null
                        val session = sessionManager.startSession(
                            user = event.user,
                            rememberMe = rememberMePreference
                        )
                        _authState.value = AuthState.Authenticated(event.user, session)
                    }
                    is PhoneVerificationEvent.Failed -> {
                        if (event.message != "auto_verify_ready") {
                            onError(event.message)
                        }
                    }
                }
            }
        }
    }

    suspend fun verifyOtpCode(
        verificationId: String,
        otpCode: String,
        isLinking: Boolean = false
    ): AuthResult<AuthUser> {
        val result = authRepository.verifyPhoneOtp(
            verificationId = verificationId,
            otpCode = otpCode,
            linkToCurrentUser = isLinking
        )
        if (result is AuthResult.Success) {
            _pendingOtpVerification.value = null
            lastResendingToken = null
            val session = sessionManager.startSession(
                user = result.data,
                rememberMe = rememberMePreference
            )
            _authState.value = if (!result.data.hasVerifiedAccess) {
                AuthState.EmailVerificationRequired(result.data)
            } else {
                AuthState.Authenticated(result.data, session)
            }
        }
        return result
    }

    suspend fun cancelOtpFlow() {
        otpJob?.cancel()
        _pendingOtpVerification.value = null
        lastResendingToken = null
        reconcileState(authRepository.currentUser())
    }

    suspend fun refreshSessionToken(): AuthResult<UserSession> {
        val tokenResult = authRepository.refreshIdToken(forceRefresh = true)
        return when (tokenResult) {
            is AuthResult.Success -> {
                val user = when (val reload = authRepository.reloadCurrentUser()) {
                    is AuthResult.Success -> reload.data
                    is AuthResult.Error -> authRepository.currentUser()
                }
                val updatedSession = sessionManager.recordTokenRefresh()
                    ?: user?.let { sessionManager.startSession(it, rememberMe = rememberMePreference) }
                if (user != null && updatedSession != null) {
                    _authState.value = if (!user.hasVerifiedAccess) {
                        AuthState.EmailVerificationRequired(user)
                    } else {
                        AuthState.Authenticated(user, updatedSession)
                    }
                    AuthResult.Success(updatedSession)
                } else {
                    AuthResult.Error("Unable to refresh active session.")
                }
            }
            is AuthResult.Error -> AuthResult.Error(tokenResult.message, tokenResult.cause)
        }
    }

    suspend fun touchSessionActivity() {
        val updated = sessionManager.touchActivity() ?: return
        val current = _authState.value
        if (current is AuthState.Authenticated) {
            _authState.value = current.copy(session = updated)
        }
    }

    suspend fun updateDisplayName(newName: String): AuthResult<AuthUser> {
        val result = authRepository.updateDisplayName(newName)
        if (result is AuthResult.Success) {
            val session = sessionManager.syncWithUser(result.data)
            _authState.value = if (!result.data.hasVerifiedAccess) {
                AuthState.EmailVerificationRequired(result.data)
            } else {
                AuthState.Authenticated(result.data, session)
            }
        }
        return result
    }

    suspend fun logout(): AuthResult<Unit> {
        otpJob?.cancel()
        _pendingOtpVerification.value = null
        lastResendingToken = null
        val result = authRepository.logout()
        sessionManager.clearSession()
        _authState.value = AuthState.Unauthenticated
        return result
    }
}
