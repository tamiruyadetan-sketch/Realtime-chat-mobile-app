package com.example.myrealtimechatapp.auth.repository

import android.app.Activity
import com.example.myrealtimechatapp.auth.model.AuthProviderType
import com.example.myrealtimechatapp.auth.model.AuthResult
import com.example.myrealtimechatapp.auth.model.AuthUser
import com.example.myrealtimechatapp.auth.model.PhoneVerificationEvent
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Firebase Authentication + Cloud Firestore implementation of [AuthRepository].
 */
class FirebaseAuthRepository(
    private val firebaseAuthProvider: () -> FirebaseAuth = { FirebaseAuth.getInstance() },
    private val firestoreProvider: () -> FirebaseFirestore = { FirebaseFirestore.getInstance() }
) : AuthRepository {

    companion object {
        private const val USERS_COLLECTION = "users"
        private const val OTP_TIMEOUT_SECONDS = 60L
    }

    private fun authOrNull(): FirebaseAuth? = runCatching { firebaseAuthProvider() }.getOrNull()
    private fun firestoreOrNull(): FirebaseFirestore? = runCatching { firestoreProvider() }.getOrNull()

    override fun observeAuthChanges(): Flow<AuthUser?> = callbackFlow {
        val auth = authOrNull()
        if (auth == null) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }

        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.toAuthUser())
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    override fun currentUser(): AuthUser? = authOrNull()?.currentUser?.toAuthUser()

    override suspend fun registerWithEmail(
        displayName: String,
        email: String,
        password: String,
        optionalPhoneNumber: String?
    ): AuthResult<AuthUser> {
        val auth = authOrNull() ?: return firebaseNotConfiguredError()
        return try {
            val cleanName = displayName.trim()
            val cleanEmail = email.trim()
            val result = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val firebaseUser = result.user
                ?: return AuthResult.Error("Account creation succeeded but user record was empty.")

            val profileUpdate = UserProfileChangeRequest.Builder()
                .setDisplayName(cleanName)
                .build()
            firebaseUser.updateProfile(profileUpdate).await()

            // Send initial verification email right after registration; ignore transient errors here
            // because the user can always tap "Resend" on the Email Verification screen.
            runCatching { firebaseUser.sendEmailVerification().await() }

            firebaseUser.reload().await()
            val domainUser = firebaseUser.toAuthUser(
                fallbackDisplayName = cleanName,
                fallbackPhone = optionalPhoneNumber?.takeIf { it.isNotBlank() }
            )
            syncUserProfileToFirestore(domainUser, isNewRegistration = true)
            AuthResult.Success(domainUser)
        } catch (t: Throwable) {
            AuthResult.Error(mapFirebaseError(t), t)
        }
    }

    override suspend fun loginWithEmail(
        email: String,
        password: String
    ): AuthResult<AuthUser> {
        val auth = authOrNull() ?: return firebaseNotConfiguredError()
        return try {
            val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
            val firebaseUser = result.user
                ?: return AuthResult.Error("Unable to retrieve signed-in user.")
            firebaseUser.reload().await()
            val domainUser = firebaseUser.toAuthUser()
            syncUserProfileToFirestore(domainUser, isNewRegistration = false)
            AuthResult.Success(domainUser)
        } catch (t: Throwable) {
            AuthResult.Error(mapFirebaseError(t), t)
        }
    }

    override suspend fun sendEmailVerification(): AuthResult<Unit> {
        val auth = authOrNull() ?: return firebaseNotConfiguredError()
        val user = auth.currentUser
            ?: return AuthResult.Error("No active account found. Please sign in first.")
        return try {
            user.sendEmailVerification().await()
            AuthResult.Success(Unit)
        } catch (t: Throwable) {
            AuthResult.Error(mapFirebaseError(t), t)
        }
    }

    override suspend fun reloadCurrentUser(): AuthResult<AuthUser> {
        val auth = authOrNull() ?: return firebaseNotConfiguredError()
        val user = auth.currentUser
            ?: return AuthResult.Error("No active session found.")
        return try {
            user.reload().await()
            val domainUser = user.toAuthUser()
            syncUserProfileToFirestore(domainUser, isNewRegistration = false)
            AuthResult.Success(domainUser)
        } catch (t: Throwable) {
            AuthResult.Error(mapFirebaseError(t), t)
        }
    }

    override suspend fun sendPasswordResetEmail(email: String): AuthResult<Unit> {
        val auth = authOrNull() ?: return firebaseNotConfiguredError()
        return try {
            auth.sendPasswordResetEmail(email.trim()).await()
            AuthResult.Success(Unit)
        } catch (t: Throwable) {
            AuthResult.Error(mapFirebaseError(t), t)
        }
    }

    override fun sendPhoneOtp(
        activity: Activity,
        phoneNumber: String,
        resendingToken: Any?
    ): Flow<PhoneVerificationEvent> = callbackFlow {
        val auth = authOrNull()
        if (auth == null) {
            trySend(
                PhoneVerificationEvent.Failed(
                    "Firebase is not configured. Add app/google-services.json first."
                )
            )
            close()
            return@callbackFlow
        }

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                trySend(PhoneVerificationEvent.Failed("auto_verify_ready"))
                // Auto-retrieval handled directly via signIn/link in coroutine wrapper below if needed;
                // however Firebase invokes callbacks on main thread, so we complete credential sign-in
                // using a Task listener without blocking the callback thread.
                val current = auth.currentUser
                val task = if (current != null && !current.phoneNumber.isNullOrBlank().not()) {
                    auth.signInWithCredential(credential)
                } else if (current != null && current.phoneNumber.isNullOrBlank()) {
                    current.linkWithCredential(credential)
                } else {
                    auth.signInWithCredential(credential)
                }
                task.addOnSuccessListener { authResult ->
                    val user = authResult.user?.toAuthUser()
                    if (user != null) {
                        trySend(PhoneVerificationEvent.AutoVerified(user))
                    } else {
                        trySend(PhoneVerificationEvent.Failed("Phone verification completed without user."))
                    }
                    close()
                }.addOnFailureListener { error ->
                    trySend(PhoneVerificationEvent.Failed(mapFirebaseError(error)))
                    close()
                }
            }

            override fun onVerificationFailed(exception: FirebaseException) {
                trySend(PhoneVerificationEvent.Failed(mapFirebaseError(exception)))
                close()
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                trySend(
                    PhoneVerificationEvent.CodeSent(
                        phoneNumber = phoneNumber,
                        verificationId = verificationId,
                        resendingToken = token
                    )
                )
            }
        }

        try {
            val builder = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(phoneNumber)
                .setTimeout(OTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)

            if (resendingToken is PhoneAuthProvider.ForceResendingToken) {
                builder.setForceResendingToken(resendingToken)
            }

            PhoneAuthProvider.verifyPhoneNumber(builder.build())
        } catch (t: Throwable) {
            trySend(PhoneVerificationEvent.Failed(mapFirebaseError(t)))
            close()
        }

        awaitClose { }
    }

    override suspend fun verifyPhoneOtp(
        verificationId: String,
        otpCode: String,
        linkToCurrentUser: Boolean
    ): AuthResult<AuthUser> {
        val auth = authOrNull() ?: return firebaseNotConfiguredError()
        return try {
            val credential = PhoneAuthProvider.getCredential(verificationId, otpCode.trim())
            val currentUser = auth.currentUser
            val authResult = if (linkToCurrentUser && currentUser != null) {
                currentUser.linkWithCredential(credential).await()
            } else {
                auth.signInWithCredential(credential).await()
            }
            val firebaseUser = authResult.user
                ?: return AuthResult.Error("OTP verified but user account could not be loaded.")
            val domainUser = firebaseUser.toAuthUser()
            syncUserProfileToFirestore(domainUser, isNewRegistration = false)
            AuthResult.Success(domainUser)
        } catch (t: Throwable) {
            AuthResult.Error(mapFirebaseError(t), t)
        }
    }

    override suspend fun refreshIdToken(forceRefresh: Boolean): AuthResult<String> {
        val auth = authOrNull() ?: return firebaseNotConfiguredError()
        val user = auth.currentUser
            ?: return AuthResult.Error("No authenticated user to refresh session token.")
        return try {
            val tokenResult = user.getIdToken(forceRefresh).await()
            val token = tokenResult.token
                ?: return AuthResult.Error("Firebase returned an empty ID token.")
            AuthResult.Success(token)
        } catch (t: Throwable) {
            AuthResult.Error(mapFirebaseError(t), t)
        }
    }

    override suspend fun updateDisplayName(displayName: String): AuthResult<AuthUser> {
        val auth = authOrNull() ?: return firebaseNotConfiguredError()
        val user = auth.currentUser
            ?: return AuthResult.Error("No authenticated user found.")
        return try {
            val cleanName = displayName.trim()
            val request = UserProfileChangeRequest.Builder()
                .setDisplayName(cleanName)
                .build()
            user.updateProfile(request).await()
            user.reload().await()
            val domainUser = user.toAuthUser(fallbackDisplayName = cleanName)
            syncUserProfileToFirestore(domainUser, isNewRegistration = false)
            AuthResult.Success(domainUser)
        } catch (t: Throwable) {
            AuthResult.Error(mapFirebaseError(t), t)
        }
    }

    override suspend fun logout(): AuthResult<Unit> {
        val auth = authOrNull() ?: return AuthResult.Success(Unit)
        return try {
            val uid = auth.currentUser?.uid
            if (!uid.isNullOrBlank()) {
                runCatching {
                    firestoreOrNull()?.collection(USERS_COLLECTION)?.document(uid)
                        ?.set(
                            mapOf(
                                "isOnline" to false,
                                "lastSeenAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        )?.await()
                }
            }
            auth.signOut()
            AuthResult.Success(Unit)
        } catch (t: Throwable) {
            AuthResult.Error(mapFirebaseError(t), t)
        }
    }

    private suspend fun syncUserProfileToFirestore(
        user: AuthUser,
        isNewRegistration: Boolean
    ) {
        val firestore = firestoreOrNull() ?: return
        runCatching {
            val payload = mutableMapOf<String, Any?>(
                "uid" to user.uid,
                "displayName" to user.displayName,
                "email" to user.email,
                "phoneNumber" to user.phoneNumber,
                "emailVerified" to user.isEmailVerified,
                "phoneVerified" to user.isPhoneVerified,
                "providers" to user.providers.map { it.name },
                "isOnline" to true,
                "lastLoginAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNewRegistration) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            }
            firestore.collection(USERS_COLLECTION)
                .document(user.uid)
                .set(payload, SetOptions.merge())
                .await()
        }
    }

    private fun FirebaseUser.toAuthUser(
        fallbackDisplayName: String = "",
        fallbackPhone: String? = null
    ): AuthUser {
        val providerSet = buildSet {
            providerData.forEach { info ->
                when (info.providerId) {
                    EmailAuthProvider.PROVIDER_ID -> add(AuthProviderType.EMAIL)
                    PhoneAuthProvider.PROVIDER_ID -> add(AuthProviderType.PHONE)
                }
            }
            if (!email.isNullOrBlank()) add(AuthProviderType.EMAIL)
            if (!phoneNumber.isNullOrBlank()) add(AuthProviderType.PHONE)
        }

        val resolvedPhone = phoneNumber?.takeIf { it.isNotBlank() } ?: fallbackPhone
        return AuthUser(
            uid = uid,
            displayName = displayName?.takeIf { it.isNotBlank() } ?: fallbackDisplayName,
            email = email?.takeIf { it.isNotBlank() },
            phoneNumber = resolvedPhone,
            isEmailVerified = isEmailVerified,
            isPhoneVerified = !phoneNumber.isNullOrBlank(),
            providers = providerSet,
            createdAtMillis = metadata?.creationTimestamp ?: 0L,
            lastLoginAtMillis = metadata?.lastSignInTimestamp ?: 0L
        )
    }

    private fun firebaseNotConfiguredError(): AuthResult.Error = AuthResult.Error(
        "Firebase is not initialized. Place your team's google-services.json in app/ and rebuild."
    )

    private fun mapFirebaseError(throwable: Throwable): String {
        return when (throwable) {
            is FirebaseAuthInvalidUserException ->
                "No account found with these credentials, or the account has been disabled."
            is FirebaseAuthInvalidCredentialsException -> when (throwable.errorCode) {
                "ERROR_INVALID_EMAIL" -> "The email address is badly formatted."
                "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                    "Incorrect email or password. Please check and try again."
                "ERROR_INVALID_VERIFICATION_CODE" ->
                    "Invalid OTP code. Please check the 6-digit code and try again."
                "ERROR_SESSION_EXPIRED" ->
                    "This OTP code has expired. Please request a new code."
                else -> throwable.localizedMessage ?: "Invalid credentials provided."
            }
            is FirebaseAuthUserCollisionException ->
                "An account already exists with this email or phone number."
            is FirebaseTooManyRequestsException ->
                "Too many attempts. Please wait a moment before trying again."
            is FirebaseNetworkException ->
                "Network error. Please check your internet connection and try again."
            is FirebaseAuthException ->
                throwable.localizedMessage ?: "Authentication failed (${throwable.errorCode})."
            is IllegalStateException ->
                throwable.message ?: "Firebase is not initialized."
            else -> throwable.localizedMessage ?: "An unexpected authentication error occurred."
        }
    }
}
