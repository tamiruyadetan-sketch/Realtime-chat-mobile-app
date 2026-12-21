package com.example.myrealtimechatapp.auth.session

import com.example.myrealtimechatapp.auth.model.UserSession
import kotlinx.coroutines.flow.Flow

/**
 * Persistence abstraction for local user session data.
 */
interface SessionStore {
    val sessionFlow: Flow<UserSession?>
    suspend fun saveSession(session: UserSession)
    suspend fun clearSession()
}
