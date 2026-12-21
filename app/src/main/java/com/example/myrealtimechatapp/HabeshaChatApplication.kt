package com.example.myrealtimechatapp

import android.app.Application
import com.example.myrealtimechatapp.auth.repository.AuthRepository
import com.example.myrealtimechatapp.auth.repository.FirebaseAuthRepository
import com.example.myrealtimechatapp.auth.session.DataStoreSessionStore
import com.example.myrealtimechatapp.auth.session.SessionManager
import com.example.myrealtimechatapp.auth.state.AuthStateManager
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Application entry point holding shared authentication, session, and state management dependencies.
 */
class HabeshaChatApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var sessionManager: SessionManager
        private set

    lateinit var authRepository: AuthRepository
        private set

    lateinit var authStateManager: AuthStateManager
        private set

    override fun onCreate() {
        super.onCreate()
        // Safely attempt Firebase initialization if google-services.json was bundled.
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }

        val sessionStore = DataStoreSessionStore(applicationContext)
        sessionManager = SessionManager(sessionStore)
        authRepository = FirebaseAuthRepository()
        authStateManager = AuthStateManager(
            authRepository = authRepository,
            sessionManager = sessionManager,
            scope = appScope
        )
    }
}
