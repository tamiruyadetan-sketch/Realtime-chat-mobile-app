package com.example.myrealtimechatapp.auth.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.myrealtimechatapp.auth.model.AuthProviderType
import com.example.myrealtimechatapp.auth.model.UserSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.authSessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "habeshachat_auth_session"
)

/**
 * Jetpack DataStore Preferences implementation of [SessionStore].
 */
class DataStoreSessionStore(
    private val context: Context
) : SessionStore {

    private object Keys {
        val USER_ID = stringPreferencesKey("user_id")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val EMAIL = stringPreferencesKey("email")
        val PHONE_NUMBER = stringPreferencesKey("phone_number")
        val AUTH_PROVIDER = stringPreferencesKey("auth_provider")
        val IS_EMAIL_VERIFIED = booleanPreferencesKey("is_email_verified")
        val IS_PHONE_VERIFIED = booleanPreferencesKey("is_phone_verified")
        val SESSION_STARTED_AT = longPreferencesKey("session_started_at")
        val LAST_ACTIVE_AT = longPreferencesKey("last_active_at")
        val LAST_TOKEN_REFRESH_AT = longPreferencesKey("last_token_refresh_at")
        val REMEMBER_ME = booleanPreferencesKey("remember_me")
        val SESSION_TIMEOUT_MILLIS = longPreferencesKey("session_timeout_millis")
    }

    override val sessionFlow: Flow<UserSession?> = context.authSessionDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val userId = prefs[Keys.USER_ID]
            if (userId.isNullOrBlank()) {
                null
            } else {
                val provider = prefs[Keys.AUTH_PROVIDER]
                    ?.let { raw -> AuthProviderType.entries.firstOrNull { it.name == raw } }
                    ?: AuthProviderType.EMAIL
                val rememberMe = prefs[Keys.REMEMBER_ME] ?: true
                val defaultTimeout = if (rememberMe) {
                    UserSession.DEFAULT_REMEMBERED_TIMEOUT_MILLIS
                } else {
                    UserSession.DEFAULT_SHORT_TIMEOUT_MILLIS
                }
                UserSession(
                    userId = userId,
                    displayName = prefs[Keys.DISPLAY_NAME].orEmpty(),
                    email = prefs[Keys.EMAIL],
                    phoneNumber = prefs[Keys.PHONE_NUMBER],
                    authProvider = provider,
                    isEmailVerified = prefs[Keys.IS_EMAIL_VERIFIED] ?: false,
                    isPhoneVerified = prefs[Keys.IS_PHONE_VERIFIED] ?: false,
                    sessionStartedAtMillis = prefs[Keys.SESSION_STARTED_AT] ?: 0L,
                    lastActiveAtMillis = prefs[Keys.LAST_ACTIVE_AT] ?: 0L,
                    lastTokenRefreshAtMillis = prefs[Keys.LAST_TOKEN_REFRESH_AT] ?: 0L,
                    rememberMe = rememberMe,
                    sessionTimeoutMillis = prefs[Keys.SESSION_TIMEOUT_MILLIS] ?: defaultTimeout
                )
            }
        }

    override suspend fun saveSession(session: UserSession) {
        context.authSessionDataStore.edit { prefs ->
            prefs[Keys.USER_ID] = session.userId
            prefs[Keys.DISPLAY_NAME] = session.displayName
            if (session.email != null) {
                prefs[Keys.EMAIL] = session.email
            } else {
                prefs.remove(Keys.EMAIL)
            }
            if (session.phoneNumber != null) {
                prefs[Keys.PHONE_NUMBER] = session.phoneNumber
            } else {
                prefs.remove(Keys.PHONE_NUMBER)
            }
            prefs[Keys.AUTH_PROVIDER] = session.authProvider.name
            prefs[Keys.IS_EMAIL_VERIFIED] = session.isEmailVerified
            prefs[Keys.IS_PHONE_VERIFIED] = session.isPhoneVerified
            prefs[Keys.SESSION_STARTED_AT] = session.sessionStartedAtMillis
            prefs[Keys.LAST_ACTIVE_AT] = session.lastActiveAtMillis
            prefs[Keys.LAST_TOKEN_REFRESH_AT] = session.lastTokenRefreshAtMillis
            prefs[Keys.REMEMBER_ME] = session.rememberMe
            prefs[Keys.SESSION_TIMEOUT_MILLIS] = session.sessionTimeoutMillis
        }
    }

    override suspend fun clearSession() {
        context.authSessionDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
