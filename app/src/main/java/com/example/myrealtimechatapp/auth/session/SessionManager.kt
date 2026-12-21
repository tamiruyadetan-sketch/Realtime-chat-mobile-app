package com.example.myrealtimechatapp.auth.session

import com.example.myrealtimechatapp.auth.model.AuthProviderType
import com.example.myrealtimechatapp.auth.model.AuthUser
import com.example.myrealtimechatapp.auth.model.UserSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * Coordinates local session lifecycle: creation, verification updates, activity tracking,
 * timeout validation, and cleanup on logout.
 */
class SessionManager(
    private val store: SessionStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    val sessionFlow: Flow<UserSession?> = store.sessionFlow

    suspend fun currentSession(): UserSession? = store.sessionFlow.first()

    suspend fun startSession(
        user: AuthUser,
        provider: AuthProviderType = user.primaryProvider,
        rememberMe: Boolean = true
    ): UserSession {
        val now = clock()
        val timeout = if (rememberMe) {
            UserSession.DEFAULT_REMEMBERED_TIMEOUT_MILLIS
        } else {
            UserSession.DEFAULT_SHORT_TIMEOUT_MILLIS
        }
        val session = UserSession(
            userId = user.uid,
            displayName = user.displayName,
            email = user.email,
            phoneNumber = user.phoneNumber,
            authProvider = provider,
            isEmailVerified = user.isEmailVerified,
            isPhoneVerified = user.isPhoneVerified,
            sessionStartedAtMillis = now,
            lastActiveAtMillis = now,
            lastTokenRefreshAtMillis = now,
            rememberMe = rememberMe,
            sessionTimeoutMillis = timeout
        )
        store.saveSession(session)
        return session
    }

    suspend fun syncWithUser(user: AuthUser): UserSession {
        val existing = currentSession()
        val now = clock()
        val updated = if (existing != null && existing.userId == user.uid) {
            existing.copy(
                displayName = user.displayName.ifBlank { existing.displayName },
                email = user.email ?: existing.email,
                phoneNumber = user.phoneNumber ?: existing.phoneNumber,
                authProvider = user.primaryProvider,
                isEmailVerified = user.isEmailVerified,
                isPhoneVerified = user.isPhoneVerified,
                lastActiveAtMillis = now
            )
        } else {
            return startSession(user = user, provider = user.primaryProvider, rememberMe = true)
        }
        store.saveSession(updated)
        return updated
    }

    suspend fun touchActivity(): UserSession? {
        val existing = currentSession() ?: return null
        val updated = existing.copy(lastActiveAtMillis = clock())
        store.saveSession(updated)
        return updated
    }

    suspend fun recordTokenRefresh(): UserSession? {
        val existing = currentSession() ?: return null
        val now = clock()
        val updated = existing.copy(
            lastActiveAtMillis = now,
            lastTokenRefreshAtMillis = now
        )
        store.saveSession(updated)
        return updated
    }

    fun isSessionValid(session: UserSession?, nowMillis: Long = clock()): Boolean {
        if (session == null || session.userId.isBlank()) return false
        if (session.sessionTimeoutMillis <= 0L) return false
        val elapsedSinceActivity = nowMillis - session.lastActiveAtMillis
        return elapsedSinceActivity in 0..session.sessionTimeoutMillis
    }

    fun remainingSessionMillis(session: UserSession?, nowMillis: Long = clock()): Long {
        if (session == null) return 0L
        val elapsed = (nowMillis - session.lastActiveAtMillis).coerceAtLeast(0L)
        return (session.sessionTimeoutMillis - elapsed).coerceAtLeast(0L)
    }

    suspend fun clearSession() {
        store.clearSession()
    }
}
