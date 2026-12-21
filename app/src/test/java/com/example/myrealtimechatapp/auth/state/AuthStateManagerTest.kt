package com.example.myrealtimechatapp.auth.state

import android.app.Activity
import com.example.myrealtimechatapp.auth.model.AuthProviderType
import com.example.myrealtimechatapp.auth.model.AuthResult
import com.example.myrealtimechatapp.auth.model.AuthState
import com.example.myrealtimechatapp.auth.model.AuthUser
import com.example.myrealtimechatapp.auth.model.PhoneVerificationEvent
import com.example.myrealtimechatapp.auth.model.UserSession
import com.example.myrealtimechatapp.auth.repository.AuthRepository
import com.example.myrealtimechatapp.auth.session.SessionManager
import com.example.myrealtimechatapp.auth.session.SessionStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemorySessionStore : SessionStore {
    private val state = MutableStateFlow<UserSession?>(null)
    override val sessionFlow: Flow<UserSession?> = state
    override suspend fun saveSession(session: UserSession) {
        state.value = session
    }

    override suspend fun clearSession() {
        state.value = null
    }
}

private class FakeAuthRepository : AuthRepository {
    val authUserFlow = MutableStateFlow<AuthUser?>(null)
    var nextEmailVerifiedAfterReload: Boolean = true
    var shouldFailNextOtp: Boolean = false
    var logoutCalled: Boolean = false

    override fun observeAuthChanges(): Flow<AuthUser?> = authUserFlow
    override fun currentUser(): AuthUser? = authUserFlow.value

    override suspend fun registerWithEmail(
        displayName: String,
        email: String,
        password: String,
        optionalPhoneNumber: String?
    ): AuthResult<AuthUser> {
        val user = AuthUser(
            uid = "uid-reg-1",
            displayName = displayName,
            email = email,
            phoneNumber = optionalPhoneNumber,
            isEmailVerified = false,
            isPhoneVerified = false,
            providers = setOf(AuthProviderType.EMAIL)
        )
        authUserFlow.value = user
        return AuthResult.Success(user)
    }

    override suspend fun loginWithEmail(email: String, password: String): AuthResult<AuthUser> {
        val user = AuthUser(
            uid = "uid-login-1",
            displayName = "Chaltu",
            email = email,
            isEmailVerified = true,
            providers = setOf(AuthProviderType.EMAIL)
        )
        authUserFlow.value = user
        return AuthResult.Success(user)
    }

    override suspend fun sendEmailVerification(): AuthResult<Unit> = AuthResult.Success(Unit)

    override suspend fun reloadCurrentUser(): AuthResult<AuthUser> {
        val current = authUserFlow.value ?: return AuthResult.Error("No user")
        val updated = current.copy(isEmailVerified = nextEmailVerifiedAfterReload)
        authUserFlow.value = updated
        return AuthResult.Success(updated)
    }

    override suspend fun sendPasswordResetEmail(email: String): AuthResult<Unit> = AuthResult.Success(Unit)

    override fun sendPhoneOtp(
        activity: Activity,
        phoneNumber: String,
        resendingToken: Any?
    ): Flow<PhoneVerificationEvent> = flowOf(
        PhoneVerificationEvent.CodeSent(phoneNumber = phoneNumber, verificationId = "verif-123")
    )

    override suspend fun verifyPhoneOtp(
        verificationId: String,
        otpCode: String,
        linkToCurrentUser: Boolean
    ): AuthResult<AuthUser> {
        if (shouldFailNextOtp) {
            return AuthResult.Error("Invalid OTP code.")
        }
        val current = authUserFlow.value
        val user = if (linkToCurrentUser && current != null) {
            current.copy(
                phoneNumber = "+251911223344",
                isPhoneVerified = true,
                providers = current.providers + AuthProviderType.PHONE
            )
        } else {
            AuthUser(
                uid = "uid-phone-1",
                displayName = "Phone User",
                phoneNumber = "+251911223344",
                isPhoneVerified = true,
                providers = setOf(AuthProviderType.PHONE)
            )
        }
        authUserFlow.value = user
        return AuthResult.Success(user)
    }

    override suspend fun refreshIdToken(forceRefresh: Boolean): AuthResult<String> {
        return AuthResult.Success("fresh-jwt-token")
    }

    override suspend fun updateDisplayName(displayName: String): AuthResult<AuthUser> {
        val current = authUserFlow.value ?: return AuthResult.Error("No user")
        val updated = current.copy(displayName = displayName)
        authUserFlow.value = updated
        return AuthResult.Success(updated)
    }

    override suspend fun logout(): AuthResult<Unit> {
        logoutCalled = true
        authUserFlow.value = null
        return AuthResult.Success(Unit)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AuthStateManagerTest {

    @Test
    fun `registration moves to EmailVerificationRequired and verification unlocks Authenticated`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val repo = FakeAuthRepository()
        val sessionManager = SessionManager(InMemorySessionStore())
        val stateManager = AuthStateManager(repo, sessionManager, scope)

        assertEquals(AuthState.Unauthenticated, stateManager.authState.value)

        val regResult = stateManager.registerWithEmail(
            displayName = "Tola Gemechu",
            email = "tola@example.com",
            password = "Password123"
        )
        assertTrue(regResult is AuthResult.Success)
        assertTrue(stateManager.authState.value is AuthState.EmailVerificationRequired)

        repo.nextEmailVerifiedAfterReload = true
        val verifyCheck = stateManager.checkEmailVerificationStatus()
        assertTrue(verifyCheck is AuthResult.Success)
        assertTrue(stateManager.authState.value is AuthState.Authenticated)
    }

    @Test
    fun `OTP verification authenticates phone user and logout clears state and session`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val repo = FakeAuthRepository()
        val sessionManager = SessionManager(InMemorySessionStore())
        val stateManager = AuthStateManager(repo, sessionManager, scope)

        val otpResult = stateManager.verifyOtpCode(
            verificationId = "verif-123",
            otpCode = "123456",
            isLinking = false
        )
        assertTrue(otpResult is AuthResult.Success)
        val state = stateManager.authState.value
        assertTrue(state is AuthState.Authenticated)
        assertEquals("+251911223344", (state as AuthState.Authenticated).user.phoneNumber)

        val refreshResult = stateManager.refreshSessionToken()
        assertTrue(refreshResult is AuthResult.Success)

        stateManager.logout()
        assertTrue(repo.logoutCalled)
        assertNull(sessionManager.currentSession())
        assertEquals(AuthState.Unauthenticated, stateManager.authState.value)
    }

    @Test
    fun `expired local session signs user out during reconciliation`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        var clockMillis = 10_000L
        val sessionStore = InMemorySessionStore()
        val expiredSession = UserSession(
            userId = "uid-expired",
            displayName = "Expired User",
            email = "expired@example.com",
            isEmailVerified = true,
            sessionStartedAtMillis = 1_000L,
            lastActiveAtMillis = 1_000L,
            lastTokenRefreshAtMillis = 1_000L,
            rememberMe = false,
            sessionTimeoutMillis = 5_000L
        )
        sessionStore.saveSession(expiredSession)

        clockMillis = 20_000L // past timeout
        val sessionManager = SessionManager(sessionStore, clock = { clockMillis })
        val repo = FakeAuthRepository()
        repo.authUserFlow.value = AuthUser(
            uid = "uid-expired",
            displayName = "Expired User",
            email = "expired@example.com",
            isEmailVerified = true,
            providers = setOf(AuthProviderType.EMAIL)
        )

        val stateManager = AuthStateManager(repo, sessionManager, scope)
        assertEquals(AuthState.Unauthenticated, stateManager.authState.value)
        assertTrue(repo.logoutCalled)
        assertNull(sessionManager.currentSession())
    }
}
