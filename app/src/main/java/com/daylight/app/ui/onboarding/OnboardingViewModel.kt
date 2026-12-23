package com.daylight.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylight.app.core.permissions.DaylightPermissionState
import com.daylight.app.core.permissions.PermissionChecker
import com.daylight.app.core.preferences.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val currentStep: Int = 0,
    val totalSteps: Int = 5,
    val permissionState: DaylightPermissionState = DaylightPermissionState(),
    val restrictedSettingsHelpExpanded: Boolean = false,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val permissionChecker: PermissionChecker,
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        OnboardingUiState(permissionState = permissionChecker.currentState()),
    )
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun refreshPermissions() {
        _uiState.update { it.copy(permissionState = permissionChecker.currentState()) }
    }

    fun nextStep() {
        _uiState.update { state ->
            state.copy(currentStep = (state.currentStep + 1).coerceAtMost(state.totalSteps - 1))
        }
    }

    fun previousStep() {
        _uiState.update { state ->
            state.copy(currentStep = (state.currentStep - 1).coerceAtLeast(0))
        }
    }

    fun toggleRestrictedSettingsHelp() {
        _uiState.update { it.copy(restrictedSettingsHelpExpanded = !it.restrictedSettingsHelpExpanded) }
    }

    fun usageAccessIntent() = permissionChecker.createUsageAccessSettingsIntent()

    fun appDetailsIntent() = permissionChecker.createAppDetailsSettingsIntent()

    fun completeOnboarding(onCompleted: () -> Unit) {
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(true)
            onCompleted()
        }
    }
}
