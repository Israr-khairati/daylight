package com.daylight.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.daylight.app.core.preferences.ThemeMode
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.ui.navigation.DaylightNavHost
import com.daylight.app.ui.navigation.DaylightRoutes
import com.daylight.app.ui.theme.DaylightTheme
import com.daylight.app.ui.theme.LocalDaylightColors
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface MainUiState {
    data object Loading : MainUiState
    data class Ready(
        val themeMode: ThemeMode,
        val onboardingCompleted: Boolean,
    ) : MainUiState
}

@HiltViewModel
class MainViewModel @Inject constructor(
    preferencesRepository: UserPreferencesRepository,
) : ViewModel() {
    val uiState: StateFlow<MainUiState> = preferencesRepository.preferencesFlow
        .map { prefs ->
            MainUiState.Ready(
                themeMode = prefs.themeMode,
                onboardingCompleted = prefs.onboardingCompleted,
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = MainUiState.Loading,
        )
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val viewModel: MainViewModel = hiltViewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            val activeTheme = when (val current = state) {
                is MainUiState.Ready -> current.themeMode
                MainUiState.Loading -> ThemeMode.MIDNIGHT_SLATE
            }

            DaylightTheme(themeMode = activeTheme) {
                val colors = LocalDaylightColors.current
                when (val current = state) {
                    MainUiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.background),
                        )
                    }
                    is MainUiState.Ready -> {
                        DaylightNavHost(
                            startDestination = if (current.onboardingCompleted) {
                                DaylightRoutes.HOME
                            } else {
                                DaylightRoutes.ONBOARDING
                            },
                        )
                    }
                }
            }
        }
    }
}
