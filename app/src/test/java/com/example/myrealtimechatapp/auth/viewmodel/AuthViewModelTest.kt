package com.example.myrealtimechatapp.auth.viewmodel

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
import com.example.myrealtimechatapp.auth.state.AuthStateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class ViewModelTestSessionStore : SessionStore {
    private val state = MutableStateFlow<UserSession?>(null)
    override val sessionFlow: Flow<UserSession?> = state
    override suspend fun saveSession(session: UserSession) {
        state.value = session
    }

    override suspend fun clearSession() {
        state.value = null
    }
}

private class ViewModelTestAuthRepo : AuthRepository {
    val flow = MutableStateFlow<AuthUser?>(null)
    override fun observeAuthChanges(): Flow<AuthUser?> = flow
    override fun currentUser(): AuthUser? = flow.value

    override suspend fun registerWithEmail(
        displayName: String,
        email: String,
        password: String,
        optionalPhoneNumber: String?
    ): AuthResult<AuthUser> {
        val user = AuthUser(
            uid = "vm-uid-1",
            displayName = displayName,
            email = email,
            isEmailVerified = false,
            providers = setOf(AuthProviderType.EMAIL)
        )
        flow.value = user
        return AuthResult.Success(user)
    }

    override suspend fun loginWithEmail(email: String, password: String): AuthResult<AuthUser> {
        val user = AuthUser(
            uid = "vm-uid-2",
            displayName = "Lensa",
            email = email,
            isEmailVerified = true,
            providers = setOf(AuthProviderType.EMAIL)
        )
        flow.value = user
        return AuthResult.Success(user)
    }

    override suspend fun sendEmailVerification(): AuthResult<Unit> = AuthResult.Success(Unit)
    override suspend fun reloadCurrentUser(): AuthResult<AuthUser> {
        val current = flow.value ?: return AuthResult.Error("No user")
        val updated = current.copy(isEmailVerified = true)
        flow.value = updated
        return AuthResult.Success(updated)
    }

    override suspend fun sendPasswordResetEmail(email: String): AuthResult<Unit> = AuthResult.Success(Unit)
    override fun sendPhoneOtp(
        activity: Activity,
        phoneNumber: String,
        resendingToken: Any?
    ): Flow<PhoneVerificationEvent> = flowOf()

    override suspend fun verifyPhoneOtp(
        verificationId: String,
        otpCode: String,
        linkToCurrentUser: Boolean
    ): AuthResult<AuthUser> = AuthResult.Error("Unused")

    override suspend fun refreshIdToken(forceRefresh: Boolean): AuthResult<String> =
        AuthResult.Success("token")

    override suspend fun updateDisplayName(displayName: String): AuthResult<AuthUser> {
        val updated = (flow.value ?: return AuthResult.Error("No user")).copy(displayName = displayName)
        flow.value = updated
        return AuthResult.Success(updated)
    }

    override suspend fun logout(): AuthResult<Unit> {
        flow.value = null
        return AuthResult.Success(Unit)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `submitEmailLogin validates invalid inputs before calling repository`() = runTest {
        val stateManager = AuthStateManager(
            ViewModelTestAuthRepo(),
            SessionManager(ViewModelTestSessionStore()),
            TestScope(testDispatcher)
        )
        val viewModel = AuthViewModel(stateManager)

        viewModel.onLoginEmailChanged("invalid-email")
        viewModel.onLoginPasswordChanged("")
        viewModel.submitEmailLogin()

        assertNotNull(viewModel.uiState.value.loginEmailError)
        assertNotNull(viewModel.uiState.value.loginPasswordError)
        assertEquals(AuthState.Unauthenticated, viewModel.authState.value)
    }

    @Test
    fun `submitEmailLogin transitions state to Authenticated and clears password`() = runTest {
        val stateManager = AuthStateManager(
            ViewModelTestAuthRepo(),
            SessionManager(ViewModelTestSessionStore()),
            TestScope(testDispatcher)
        )
        val viewModel = AuthViewModel(stateManager)

        viewModel.onLoginEmailChanged("lensa@habeshachat.com")
        viewModel.onLoginPasswordChanged("Secret123")
        viewModel.submitEmailLogin()

        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals("", viewModel.uiState.value.loginPassword)
        assertTrue(viewModel.authState.value is AuthState.Authenticated)
    }

    @Test
    fun `confirmLogout signs user out and resets UI state`() = runTest {
        val stateManager = AuthStateManager(
            ViewModelTestAuthRepo(),
            SessionManager(ViewModelTestSessionStore()),
            TestScope(testDispatcher)
        )
        val viewModel = AuthViewModel(stateManager)

        viewModel.onLoginEmailChanged("lensa@habeshachat.com")
        viewModel.onLoginPasswordChanged("Secret123")
        viewModel.submitEmailLogin()
        assertTrue(viewModel.authState.value is AuthState.Authenticated)

        viewModel.requestLogout()
        assertTrue(viewModel.uiState.value.showLogoutConfirmDialog)

        viewModel.confirmLogout()
        assertEquals(AuthState.Unauthenticated, viewModel.authState.value)
        assertEquals("You have been signed out safely.", viewModel.uiState.value.infoMessage)
    }
}
