package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.remote.authStateFlow
import com.example.data.remote.configureAppCheck
import com.example.data.repository.CricketRepository
import com.example.ui.PitchPulseApp
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.PitchPulseTheme
import com.example.viewmodel.AiCoachViewModel
import com.example.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            PitchPulseTheme {
                val auth = remember { Firebase.auth }
                val firebaseUser by remember(auth) { auth.authStateFlow() }
                    .collectAsStateWithLifecycle(initialValue = auth.currentUser)

                val user = firebaseUser
                if (user == null) {
                    AuthScreen()
                } else {
                    key(user.uid) {
                        val mainViewModel: MainViewModel = viewModel(
                            key = user.uid,
                            factory = viewModelFactory {
                                initializer {
                                    val app = checkNotNull(this[APPLICATION_KEY])
                                    MainViewModel(
                                        repository = CricketRepository.create(app),
                                        currentUserId = user.uid,
                                        currentUserEmail = user.email.orEmpty()
                                    )
                                }
                            }
                        )
                        val aiCoachViewModel: AiCoachViewModel = viewModel(key = "coach_${user.uid}")

                        PitchPulseApp(
                            firebaseUser = user,
                            viewModel = mainViewModel,
                            coachViewModel = aiCoachViewModel
                        )
                    }
                }
            }
        }
    }
}
