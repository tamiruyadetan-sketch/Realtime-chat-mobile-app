package com.example.myrealtimechatapp.auth.repository

import android.app.Activity
import com.example.myrealtimechatapp.auth.model.AuthResult
import com.example.myrealtimechatapp.auth.model.AuthUser
import com.example.myrealtimechatapp.auth.model.PhoneVerificationEvent
import kotlinx.coroutines.flow.Flow

/**
 * Contract for all authentication, verification, token, and account profile operations.
 */
interface AuthRepository {
    fun observeAuthChanges(): Flow<AuthUser?>
    fun currentUser(): AuthUser?

    suspend fun registerWithEmail(
        displayName: String,
        email: String,
        password: String,
        optionalPhoneNumber: String? = null
    ): AuthResult<AuthUser>

    suspend fun loginWithEmail(
        email: String,
        password: String
    ): AuthResult<AuthUser>

    suspend fun sendEmailVerification(): AuthResult<Unit>

    suspend fun reloadCurrentUser(): AuthResult<AuthUser>

    suspend fun sendPasswordResetEmail(email: String): AuthResult<Unit>

    fun sendPhoneOtp(
        activity: Activity,
        phoneNumber: String,
        resendingToken: Any? = null
    ): Flow<PhoneVerificationEvent>

    suspend fun verifyPhoneOtp(
        verificationId: String,
        otpCode: String,
        linkToCurrentUser: Boolean = false
    ): AuthResult<AuthUser>

    suspend fun refreshIdToken(forceRefresh: Boolean = true): AuthResult<String>

    suspend fun updateDisplayName(displayName: String): AuthResult<AuthUser>

    suspend fun logout(): AuthResult<Unit>
}
