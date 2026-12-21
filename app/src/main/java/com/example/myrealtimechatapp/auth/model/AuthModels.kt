package com.example.myrealtimechatapp.auth.model

/**
 * Supported authentication providers for a HabeshaChat account.
 */
enum class AuthProviderType {
    EMAIL,
    PHONE,
    EMAIL_AND_PHONE
}

/**
 * Normalized domain representation of an authenticated or partially verified user.
 */
data class AuthUser(
    val uid: String,
    val displayName: String = "",
    val email: String? = null,
    val phoneNumber: String? = null,
    val isEmailVerified: Boolean = false,
    val isPhoneVerified: Boolean = false,
    val providers: Set<AuthProviderType> = emptySet(),
    val createdAtMillis: Long = 0L,
    val lastLoginAtMillis: Long = 0L
) {
    val primaryProvider: AuthProviderType
        get() = when {
            providers.contains(AuthProviderType.EMAIL) && providers.contains(AuthProviderType.PHONE) ->
                AuthProviderType.EMAIL_AND_PHONE
            providers.contains(AuthProviderType.PHONE) -> AuthProviderType.PHONE
            else -> AuthProviderType.EMAIL
        }

    val hasVerifiedAccess: Boolean
        get() = when {
            !email.isNullOrBlank() && !isEmailVerified -> false
            else -> true
        }
}

/**
 * Persisted local session metadata managed by [com.example.myrealtimechatapp.auth.session.SessionManager].
 */
data class UserSession(
    val userId: String,
    val displayName: String = "",
    val email: String? = null,
    val phoneNumber: String? = null,
    val authProvider: AuthProviderType = AuthProviderType.EMAIL,
    val isEmailVerified: Boolean = false,
    val isPhoneVerified: Boolean = false,
    val sessionStartedAtMillis: Long,
    val lastActiveAtMillis: Long,
    val lastTokenRefreshAtMillis: Long,
    val rememberMe: Boolean = true,
    val sessionTimeoutMillis: Long = DEFAULT_REMEMBERED_TIMEOUT_MILLIS
) {
    companion object {
        const val DEFAULT_REMEMBERED_TIMEOUT_MILLIS: Long = 30L * 24 * 60 * 60 * 1000 // 30 days
        const val DEFAULT_SHORT_TIMEOUT_MILLIS: Long = 24L * 60 * 60 * 1000 // 24 hours
    }
}

/**
 * Reactive authentication state observed by the application root and navigation graph.
 */
sealed interface AuthState {
    data object Loading : AuthState
    data object Unauthenticated : AuthState

    data class EmailVerificationRequired(
        val user: AuthUser
    ) : AuthState

    data class OtpRequired(
        val phoneNumber: String,
        val verificationId: String,
        val isLinking: Boolean = false
    ) : AuthState

    data class Authenticated(
        val user: AuthUser,
        val session: UserSession
    ) : AuthState
}

/**
 * Generic operation result wrapper used across authentication repositories.
 */
sealed class AuthResult<out T> {
    data class Success<T>(val data: T) : AuthResult<T>()
    data class Error(
        val message: String,
        val cause: Throwable? = null
    ) : AuthResult<Nothing>()
}

/**
 * Events emitted while initiating phone number verification / OTP dispatch.
 */
sealed interface PhoneVerificationEvent {
    data class CodeSent(
        val phoneNumber: String,
        val verificationId: String,
        val resendingToken: Any? = null
    ) : PhoneVerificationEvent

    data class AutoVerified(val user: AuthUser) : PhoneVerificationEvent
    data class Failed(val message: String) : PhoneVerificationEvent
}

/**
 * Country dialing code option for the Phone Number Authentication flow.
 */
data class CountryDialCode(
    val countryName: String,
    val isoCode: String,
    val dialCode: String
) {
    companion object {
        val defaults: List<CountryDialCode> = listOf(
            CountryDialCode("Ethiopia", "ET", "+251"),
            CountryDialCode("Kenya", "KE", "+254"),
            CountryDialCode("United States", "US", "+1"),
            CountryDialCode("United Kingdom", "GB", "+44"),
            CountryDialCode("Germany", "DE", "+49"),
            CountryDialCode("United Arab Emirates", "AE", "+971")
        )
    }
}
