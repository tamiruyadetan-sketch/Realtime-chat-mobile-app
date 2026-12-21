package com.example.myrealtimechatapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myrealtimechatapp.auth.ui.AuthNavigationRoot
import com.example.myrealtimechatapp.auth.viewmodel.AuthViewModel
import com.example.myrealtimechatapp.auth.viewmodel.AuthViewModelFactory
import com.example.myrealtimechatapp.ui.theme.HabeshaChatTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as HabeshaChatApplication
        val factory = AuthViewModelFactory(app.authStateManager)

        setContent {
            HabeshaChatTheme {
                val authViewModel: AuthViewModel = viewModel(factory = factory)
                AuthNavigationRoot(viewModel = authViewModel)
            }
        }
    }
}
