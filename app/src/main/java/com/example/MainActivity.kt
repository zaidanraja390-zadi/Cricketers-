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
import com.example.data.repository.CricketRepository
import com.example.data.repository.SessionManager
import com.example.ui.PitchPulseApp
import com.example.ui.theme.PitchPulseTheme
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PitchPulseTheme {
                val vm: MainViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val db = PitchPulseDatabase.getInstance(app)
                            val sessionManager = SessionManager(app)
                            val repository = CricketRepository(db.dao(), sessionManager)
                            MainViewModel(repository)
                        }
                    }
                )
                PitchPulseApp(viewModel = vm)
            }
        }
    }
}
