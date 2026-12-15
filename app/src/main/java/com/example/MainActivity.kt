package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.PitchPulseDatabase
import com.example.data.remote.configureAppCheck
import com.example.data.repository.CricketRepository
import com.example.data.repository.SessionManager
import com.example.ui.PitchPulseApp
import com.example.ui.theme.PitchPulseTheme
import com.example.viewmodel.AiCoachViewModel
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase AI calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            PitchPulseTheme {
                val mainViewModel: MainViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val dao = PitchPulseDatabase.getInstance(app).dao()
                            val sessionManager = SessionManager(app)
                            MainViewModel(CricketRepository(dao, sessionManager))
                        }
                    }
                )
                val aiCoachViewModel: AiCoachViewModel = viewModel()

                PitchPulseApp(
                    viewModel = mainViewModel,
                    coachViewModel = aiCoachViewModel
                )
            }
        }
    }
}
