package com.example.myrealtimechatapp.auth.viewmodel

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.myrealtimechatapp.auth.model.AuthResult
import com.example.myrealtimechatapp.auth.model.AuthState
import com.example.myrealtimechatapp.auth.model.CountryDialCode
import com.example.myrealtimechatapp.auth.state.AuthStateManager
import com.example.myrealtimechatapp.auth.validation.AuthValidator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI state backing all Authentication & Account Management screens.
 */
data class AuthUiState(
    // Login form
    val loginEmail: String = "",
    val loginPassword: String = "",
    val loginEmailError: String? = null,
    val loginPasswordError: String? = null,
    val rememberMe: Boolean = true,

    // Registration form
    val registerName: String = "",
    val registerEmail: String = "",
    val registerPhone: String = "",
    val registerPassword: String = "",
    val registerConfirmPassword: String = "",
    val registerNameError: String? = null,
    val registerEmailError: String? = null,
    val registerPhoneError: String? = null,
    val registerPasswordError: String? = null,
    val registerConfirmPasswordError: String? = null,

    // Phone & OTP form
    val selectedCountry: CountryDialCode = CountryDialCode.defaults.first(),
    val phoneInput: String = "",
    val phoneError: String? = null,
    val otpCode: String = "",
    val otpError: String? = null,
    val otpResendCooldownSeconds: Int = 0,

    // Email verification & password reset
    val emailResendCooldownSeconds: Int = 0,
    val showPasswordResetDialog: Boolean = false,
    val passwordResetEmail: String = "",
    val passwordResetError: String? = null,

    // Account & session management dialogs
    val showLogoutConfirmDialog: Boolean = false,
    val showEditNameDialog: Boolean = false,
    val editNameInput: String = "",
    val editNameError: String? = null,

    // Shared status
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

/**
 * Coordinates validation, repository calls, countdown timers, and user feedback
 * for Registration, Login, Phone OTP, Email Verification, Logout, and Session Management.
 */
class AuthViewModel(
    private val authStateManager: AuthStateManager
) : ViewModel() {

    val authState: StateFlow<AuthState> = authStateManager.authState

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var emailCooldownJob: Job? = null
    private var otpCooldownJob: Job? = null

    companion object {
        private const val RESEND_COOLDOWN_SECONDS = 60
    }

    // --- Login inputs ---

    fun onLoginEmailChanged(value: String) {
        _uiState.update { it.copy(loginEmail = value, loginEmailError = null, errorMessage = null) }
    }

    fun onLoginPasswordChanged(value: String) {
        _uiState.update { it.copy(loginPassword = value, loginPasswordError = null, errorMessage = null) }
    }

    fun onRememberMeChanged(remember: Boolean) {
        _uiState.update { it.copy(rememberMe = remember) }
    }

    fun submitEmailLogin() {
        val current = _uiState.value
        val emailCheck = AuthValidator.validateEmail(current.loginEmail)
        val passCheck = AuthValidator.validateLoginPassword(current.loginPassword)

        if (!emailCheck.isValid || !passCheck.isValid) {
            _uiState.update {
                it.copy(
                    loginEmailError = emailCheck.errorMessage,
                    loginPasswordError = passCheck.errorMessage
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            when (
                val result = authStateManager.loginWithEmail(
                    email = current.loginEmail.trim(),
                    password = current.loginPassword,
                    rememberMe = current.rememberMe
                )
            ) {
                is AuthResult.Success -> {
                    val info = if (!result.data.hasVerifiedAccess) {
                        "Please verify your email address to activate full access."
                    } else {
                        "Welcome back, ${result.data.displayName.ifBlank { "to HabeshaChat" }}!"
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loginPassword = "",
                            infoMessage = info
                        )
                    }
                }
                is AuthResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    // --- Password Reset ---

    fun openPasswordResetDialog() {
        _uiState.update {
            it.copy(
                showPasswordResetDialog = true,
                passwordResetEmail = it.loginEmail,
                passwordResetError = null
            )
        }
    }

    fun dismissPasswordResetDialog() {
        _uiState.update { it.copy(showPasswordResetDialog = false, passwordResetError = null) }
    }

    fun onPasswordResetEmailChanged(value: String) {
        _uiState.update { it.copy(passwordResetEmail = value, passwordResetError = null) }
    }

    fun submitPasswordReset() {
        val email = _uiState.value.passwordResetEmail
        val check = AuthValidator.validateEmail(email)
        if (!check.isValid) {
            _uiState.update { it.copy(passwordResetError = check.errorMessage) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = authStateManager.sendPasswordResetEmail(email.trim())) {
                is AuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            showPasswordResetDialog = false,
                            infoMessage = "Password reset link sent to ${email.trim()}."
                        )
                    }
                }
                is AuthResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            passwordResetError = result.message
                        )
                    }
                }
            }
        }
    }

    // --- Registration inputs ---

    fun onRegisterNameChanged(value: String) {
        _uiState.update { it.copy(registerName = value, registerNameError = null, errorMessage = null) }
    }

    fun onRegisterEmailChanged(value: String) {
        _uiState.update { it.copy(registerEmail = value, registerEmailError = null, errorMessage = null) }
    }

    fun onRegisterPhoneChanged(value: String) {
        _uiState.update { it.copy(registerPhone = value, registerPhoneError = null, errorMessage = null) }
    }

    fun onRegisterPasswordChanged(value: String) {
        _uiState.update {
            it.copy(
                registerPassword = value,
                registerPasswordError = null,
                errorMessage = null
            )
        }
    }

    fun onRegisterConfirmPasswordChanged(value: String) {
        _uiState.update {
            it.copy(
                registerConfirmPassword = value,
                registerConfirmPasswordError = null,
                errorMessage = null
            )
        }
    }

    fun submitRegistration() {
        val current = _uiState.value
        val nameCheck = AuthValidator.validateDisplayName(current.registerName)
        val emailCheck = AuthValidator.validateEmail(current.registerEmail)
        val passCheck = AuthValidator.validatePassword(current.registerPassword)
        val confirmCheck = AuthValidator.validateConfirmPassword(
            current.registerPassword,
            current.registerConfirmPassword
        )

        val normalizedOptionalPhone = if (current.registerPhone.isNotBlank()) {
            AuthValidator.normalizePhoneNumber(
                current.selectedCountry.dialCode,
                current.registerPhone
            )
        } else {
            null
        }
        val phoneCheck = if (normalizedOptionalPhone != null) {
            AuthValidator.validatePhoneNumber(normalizedOptionalPhone)
        } else {
            com.example.myrealtimechatapp.auth.validation.ValidationResult.valid()
        }

        if (!nameCheck.isValid || !emailCheck.isValid || !passCheck.isValid ||
            !confirmCheck.isValid || !phoneCheck.isValid
        ) {
            _uiState.update {
                it.copy(
                    registerNameError = nameCheck.errorMessage,
                    registerEmailError = emailCheck.errorMessage,
                    registerPasswordError = passCheck.errorMessage,
                    registerConfirmPasswordError = confirmCheck.errorMessage,
                    registerPhoneError = phoneCheck.errorMessage
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            when (
                val result = authStateManager.registerWithEmail(
                    displayName = current.registerName.trim(),
                    email = current.registerEmail.trim(),
                    password = current.registerPassword,
                    optionalPhoneNumber = normalizedOptionalPhone,
                    rememberMe = current.rememberMe
                )
            ) {
                is AuthResult.Success -> {
                    startEmailCooldown()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            registerPassword = "",
                            registerConfirmPassword = "",
                            infoMessage = "Account created! Check ${result.data.email} for your verification link."
                        )
                    }
                }
                is AuthResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    // --- Phone Number Authentication & OTP ---

    fun onCountryCodeSelected(country: CountryDialCode) {
        _uiState.update { it.copy(selectedCountry = country, phoneError = null) }
    }

    fun onPhoneInputChanged(value: String) {
        _uiState.update { it.copy(phoneInput = value, phoneError = null, errorMessage = null) }
    }

    fun submitPhoneNumber(activity: Activity, isLinking: Boolean = false) {
        val current = _uiState.value
        val normalized = AuthValidator.normalizePhoneNumber(
            current.selectedCountry.dialCode,
            current.phoneInput
        )
        val check = AuthValidator.validatePhoneNumber(normalized)
        if (!check.isValid) {
            _uiState.update { it.copy(phoneError = check.errorMessage) }
            return
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null, otpCode = "") }
        authStateManager.startPhoneOtpVerification(
            activity = activity,
            phoneNumber = normalized,
            isLinking = isLinking,
            isResend = false,
            rememberMe = current.rememberMe,
            onCodeDispatched = {
                startOtpCooldown()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        infoMessage = "A 6-digit verification code has been sent to $normalized."
                    )
                }
            },
            onError = { message ->
                _uiState.update { it.copy(isLoading = false, errorMessage = message) }
            }
        )
    }

    fun onOtpCodeChanged(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(6)
        _uiState.update { it.copy(otpCode = digitsOnly, otpError = null, errorMessage = null) }
    }

    fun submitOtpCode() {
        val otpState = authState.value as? AuthState.OtpRequired ?: return
        val code = _uiState.value.otpCode
        val check = AuthValidator.validateOtpCode(code)
        if (!check.isValid) {
            _uiState.update { it.copy(otpError = check.errorMessage) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            when (
                val result = authStateManager.verifyOtpCode(
                    verificationId = otpState.verificationId,
                    otpCode = code,
                    isLinking = otpState.isLinking
                )
            ) {
                is AuthResult.Success -> {
                    otpCooldownJob?.cancel()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            otpCode = "",
                            otpResendCooldownSeconds = 0,
                            infoMessage = "Phone number verified successfully!"
                        )
                    }
                }
                is AuthResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun resendOtpCode(activity: Activity) {
        val otpState = authState.value as? AuthState.OtpRequired ?: return
        if (_uiState.value.otpResendCooldownSeconds > 0) return

        _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
        authStateManager.startPhoneOtpVerification(
            activity = activity,
            phoneNumber = otpState.phoneNumber,
            isLinking = otpState.isLinking,
            isResend = true,
            rememberMe = _uiState.value.rememberMe,
            onCodeDispatched = {
                startOtpCooldown()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        infoMessage = "New OTP code sent to ${otpState.phoneNumber}."
                    )
                }
            },
            onError = { message ->
                _uiState.update { it.copy(isLoading = false, errorMessage = message) }
            }
        )
    }

    fun cancelOtpFlow() {
        otpCooldownJob?.cancel()
        viewModelScope.launch {
            authStateManager.cancelOtpFlow()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    otpCode = "",
                    otpError = null,
                    otpResendCooldownSeconds = 0
                )
            }
        }
    }

    // --- Email Verification ---

    fun resendVerificationEmail() {
        if (_uiState.value.emailResendCooldownSeconds > 0) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            when (val result = authStateManager.sendEmailVerification()) {
                is AuthResult.Success -> {
                    startEmailCooldown()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            infoMessage = "Verification email sent. Please check your inbox and spam folder."
                        )
                    }
                }
                is AuthResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun checkEmailVerified() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            when (val result = authStateManager.checkEmailVerificationStatus()) {
                is AuthResult.Success -> {
                    if (result.data.isEmailVerified) {
                        emailCooldownJob?.cancel()
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                emailResendCooldownSeconds = 0,
                                infoMessage = "Email verified! Welcome to HabeshaChat."
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = "Email is not verified yet. Open the verification link in your inbox, then tap Check Status again."
                            )
                        }
                    }
                }
                is AuthResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    // --- Account & Session Management ---

    fun refreshSession() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            when (val result = authStateManager.refreshSessionToken()) {
                is AuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            infoMessage = "Session and Firebase ID token refreshed."
                        )
                    }
                }
                is AuthResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun touchActivity() {
        viewModelScope.launch {
            authStateManager.touchSessionActivity()
        }
    }

    fun openEditNameDialog(currentName: String) {
        _uiState.update {
            it.copy(
                showEditNameDialog = true,
                editNameInput = currentName,
                editNameError = null
            )
        }
    }

    fun dismissEditNameDialog() {
        _uiState.update { it.copy(showEditNameDialog = false, editNameError = null) }
    }

    fun onEditNameChanged(value: String) {
        _uiState.update { it.copy(editNameInput = value, editNameError = null) }
    }

    fun submitEditName() {
        val name = _uiState.value.editNameInput
        val check = AuthValidator.validateDisplayName(name)
        if (!check.isValid) {
            _uiState.update { it.copy(editNameError = check.errorMessage) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = authStateManager.updateDisplayName(name.trim())) {
                is AuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            showEditNameDialog = false,
                            infoMessage = "Display name updated to ${result.data.displayName}."
                        )
                    }
                }
                is AuthResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            editNameError = result.message
                        )
                    }
                }
            }
        }
    }

    fun requestLogout() {
        _uiState.update { it.copy(showLogoutConfirmDialog = true) }
    }

    fun dismissLogoutDialog() {
        _uiState.update { it.copy(showLogoutConfirmDialog = false) }
    }

    fun confirmLogout() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    showLogoutConfirmDialog = false,
                    errorMessage = null,
                    infoMessage = null
                )
            }
            when (val result = authStateManager.logout()) {
                is AuthResult.Success -> {
                    emailCooldownJob?.cancel()
                    otpCooldownJob?.cancel()
                    _uiState.value = AuthUiState(
                        infoMessage = "You have been signed out safely."
                    )
                }
                is AuthResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    private fun startEmailCooldown() {
        emailCooldownJob?.cancel()
        emailCooldownJob = viewModelScope.launch {
            for (remaining in RESEND_COOLDOWN_SECONDS downTo 1) {
                _uiState.update { it.copy(emailResendCooldownSeconds = remaining) }
                delay(1000L)
            }
            _uiState.update { it.copy(emailResendCooldownSeconds = 0) }
        }
    }

    private fun startOtpCooldown() {
        otpCooldownJob?.cancel()
        otpCooldownJob = viewModelScope.launch {
            for (remaining in RESEND_COOLDOWN_SECONDS downTo 1) {
                _uiState.update { it.copy(otpResendCooldownSeconds = remaining) }
                delay(1000L)
            }
            _uiState.update { it.copy(otpResendCooldownSeconds = 0) }
        }
    }
}

class AuthViewModelFactory(
    private val authStateManager: AuthStateManager
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AuthViewModel::class.java)) {
            return AuthViewModel(authStateManager) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
