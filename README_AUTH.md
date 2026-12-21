# HabeshaChat — Authentication & Account Management Module

Implemented for `com.example.myrealtimechatapp` (Android / Kotlin / Jetpack Compose / Firebase Auth + Cloud Firestore / DataStore).

## Implemented Features
1. **User Registration**: `RegisterScreen`, `AuthViewModel.submitRegistration`, `FirebaseAuthRepository.registerWithEmail` (creates Firebase user, sets display name, sends initial email verification, syncs `users/{uid}` in Firestore).
2. **User Login**: `LoginScreen` (Email & Password + Remember Me + Password Reset dialog + Phone OTP switch), `AuthViewModel.submitEmailLogin`.
3. **Phone Number Authentication**: `PhoneAuthScreen` & `CountryPhoneField`, E.164 normalization (`+251`, `+254`, etc.), `FirebaseAuthRepository.sendPhoneOtp` (`PhoneAuthOptions` + auto-retrieval + `ForceResendingToken`). Supports both direct sign-in and linking a phone number to an existing email account.
4. **Email Verification**: `EmailVerificationScreen`, reload/status verification check (`reloadCurrentUser`), 60-second resend cooldown (`sendEmailVerification`), Firestore `emailVerified` sync.
5. **OTP Verification**: `OtpVerificationScreen` with 6-digit segmented input (`OtpCodeInput`), 60s resend countdown, `verifyPhoneOtp`, and cancel/change number flow.
6. **Logout**: Confirmation dialog on `AccountSessionScreen`, updates Firestore `isOnline = false` & `lastSeenAt`, calls `FirebaseAuth.signOut()`, clears local DataStore session, resets `AuthState` to `Unauthenticated`.
7. **Session Management**: `SessionManager` + `DataStoreSessionStore` (`habeshachat_auth_session`), tracks `sessionStartedAtMillis`, `lastActiveAtMillis`, `lastTokenRefreshAtMillis`, configurable inactivity expiry (30 days with Remember Me / 24h without), and Firebase ID token refresh (`refreshIdToken`).
8. **Authentication State Management**: `AuthStateManager` exposes `StateFlow<AuthState>` (`Loading`, `Unauthenticated`, `OtpRequired`, `EmailVerificationRequired`, `Authenticated`) driving `AuthNavigationRoot`.

## Firebase Setup (Team Integration)
- Do **not** commit real Firebase credentials to Git (`app/google-services.json` is in `.gitignore`).
- Copy `app/google-services.json.template` to `app/google-services.json` and fill in your Firebase project values (or obtain `google-services.json` from the project owner).
- `app/build.gradle.kts` automatically applies `com.google.gms.google-services` whenever `app/google-services.json` is present.
- To integrate with the rest of the 8-member team's screens (`ChatScreen`, `CallScreen`, etc.), plug the main app navigation inside the `is AuthState.Authenticated` branch of `AuthNavigationRoot` (`auth/ui/AuthNavGraph.kt`).
