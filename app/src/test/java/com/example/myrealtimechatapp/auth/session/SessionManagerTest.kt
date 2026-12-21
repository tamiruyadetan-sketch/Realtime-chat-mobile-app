package com.example.myrealtimechatapp.auth.session

import com.example.myrealtimechatapp.auth.model.AuthProviderType
import com.example.myrealtimechatapp.auth.model.AuthUser
import com.example.myrealtimechatapp.auth.model.UserSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeSessionStore : SessionStore {
    private val state = MutableStateFlow<UserSession?>(null)
    override val sessionFlow: Flow<UserSession?> = state

    override suspend fun saveSession(session: UserSession) {
        state.value = session
    }

    override suspend fun clearSession() {
        state.value = null
    }
}

class SessionManagerTest {

    private var currentTime = 1_000_000L
    private val store = FakeSessionStore()
    private val manager = SessionManager(store = store, clock = { currentTime })

    private val sampleUser = AuthUser(
        uid = "user-123",
        displayName = "Beka Tadesse",
        email = "beka@example.com",
        phoneNumber = "+251911223344",
        isEmailVerified = true,
        isPhoneVerified = true,
        providers = setOf(AuthProviderType.EMAIL, AuthProviderType.PHONE)
    )

    @Test
    fun `startSession persists session with expected timeout`() = runTest {
        val session = manager.startSession(sampleUser, rememberMe = true)
        assertEquals("user-123", session.userId)
        assertEquals(UserSession.DEFAULT_REMEMBERED_TIMEOUT_MILLIS, session.sessionTimeoutMillis)
        assertEquals(currentTime, session.sessionStartedAtMillis)
        assertTrue(manager.isSessionValid(session, currentTime))

        val shortSession = manager.startSession(sampleUser, rememberMe = false)
        assertEquals(UserSession.DEFAULT_SHORT_TIMEOUT_MILLIS, shortSession.sessionTimeoutMillis)
    }

    @Test
    fun `isSessionValid returns false when inactivity exceeds timeout`() = runTest {
        val session = manager.startSession(sampleUser, rememberMe = false)
        val justBeforeExpiry = currentTime + UserSession.DEFAULT_SHORT_TIMEOUT_MILLIS - 1
        val afterExpiry = currentTime + UserSession.DEFAULT_SHORT_TIMEOUT_MILLIS + 1

        assertTrue(manager.isSessionValid(session, justBeforeExpiry))
        assertFalse(manager.isSessionValid(session, afterExpiry))
    }

    @Test
    fun `touchActivity and recordTokenRefresh advance timestamps`() = runTest {
        manager.startSession(sampleUser)
        currentTime += 5_000L
        val touched = manager.touchActivity()
        assertNotNull(touched)
        assertEquals(1_005_000L, touched?.lastActiveAtMillis)

        currentTime += 10_000L
        val refreshed = manager.recordTokenRefresh()
        assertNotNull(refreshed)
        assertEquals(1_015_000L, refreshed?.lastTokenRefreshAtMillis)
    }

    @Test
    fun `clearSession removes persisted session`() = runTest {
        manager.startSession(sampleUser)
        assertNotNull(manager.currentSession())
        manager.clearSession()
        assertNull(manager.currentSession())
    }
}
