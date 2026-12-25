package com.daylight.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylight.app.core.permissions.DaylightPermissionState
import com.daylight.app.core.permissions.PermissionChecker
import com.daylight.app.core.preferences.DaylightPreferences
import com.daylight.app.core.preferences.ThemeMode
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.data.entities.PersonalNoteEntity
import com.daylight.app.data.repository.PersonalNoteRepository
import com.daylight.app.workers.BackgroundSyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val preferences: DaylightPreferences = DaylightPreferences(),
    val permissionState: DaylightPermissionState = DaylightPermissionState(),
    val notes: List<PersonalNoteEntity> = emptyList(),
    val editingNoteId: Long? = null,
    val noteTitleDraft: String = "",
    val noteContentDraft: String = "",
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val permissionChecker: PermissionChecker,
    private val personalNoteRepository: PersonalNoteRepository,
    private val backgroundSyncScheduler: BackgroundSyncScheduler,
) : ViewModel() {

    private val permissionFlow = MutableStateFlow(permissionChecker.currentState())
    private val editingIdFlow = MutableStateFlow<Long?>(null)
    private val noteTitleFlow = MutableStateFlow("")
    private val noteContentFlow = MutableStateFlow("")

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferencesFlow,
        permissionFlow,
        personalNoteRepository.observeAllNotes(),
        editingIdFlow,
        noteTitleFlow,
        noteContentFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        SettingsUiState(
            preferences = values[0] as DaylightPreferences,
            permissionState = values[1] as DaylightPermissionState,
            notes = values[2] as List<PersonalNoteEntity>,
            editingNoteId = values[3] as Long?,
            noteTitleDraft = values[4] as String,
            noteContentDraft = values[5] as String,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(permissionState = permissionChecker.currentState()),
    )

    fun refreshPermissions() {
        permissionFlow.value = permissionChecker.currentState()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setBackgroundSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBackgroundSyncEnabled(enabled)
            backgroundSyncScheduler.syncSchedule(enabled)
        }
    }

    fun setRawEventRetentionDays(days: Int) {
        viewModelScope.launch {
            preferencesRepository.setRawEventRetentionDays(days)
        }
    }

    fun setDailyScreenGoal(minutes: Int?) {
        viewModelScope.launch {
            preferencesRepository.setDailyScreenTimeGoalMinutes(minutes)
        }
    }

    fun setPreferredSleepGoal(minutes: Int?) {
        viewModelScope.launch {
            preferencesRepository.setPreferredSleepGoalMinutes(minutes)
        }
    }

    fun setPreferredSleepWindow(bedtimeMinutes: Int?, wakeTimeMinutes: Int?) {
        viewModelScope.launch {
            preferencesRepository.setPreferredSleepWindow(bedtimeMinutes, wakeTimeMinutes)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationsEnabled(enabled)
        }
    }

    fun setScreenGoalAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setScreenGoalAlertEnabled(enabled)
        }
    }

    fun setSleepReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSleepReminderEnabled(enabled)
        }
    }

    fun setWeeklySummaryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setWeeklySummaryEnabled(enabled)
        }
    }

    fun onNoteTitleChanged(title: String) {
        noteTitleFlow.update { title.take(80) }
    }

    fun onNoteContentChanged(content: String) {
        noteContentFlow.update { content.take(500) }
    }

    fun startEditingNote(note: PersonalNoteEntity) {
        editingIdFlow.value = note.id
        noteTitleFlow.value = note.title
        noteContentFlow.value = note.content
    }

    fun clearNoteEditor() {
        editingIdFlow.value = null
        noteTitleFlow.value = ""
        noteContentFlow.value = ""
    }

    fun saveNote() {
        val content = noteContentFlow.value.trim()
        if (content.isEmpty()) return
        val title = noteTitleFlow.value.trim()
        val existingId = editingIdFlow.value
        viewModelScope.launch {
            personalNoteRepository.saveNote(
                title = title,
                content = content,
                existingId = existingId,
            )
            clearNoteEditor()
        }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch {
            personalNoteRepository.deleteNote(id)
            if (editingIdFlow.value == id) {
                clearNoteEditor()
            }
        }
    }

    fun usageAccessIntent() = permissionChecker.createUsageAccessSettingsIntent()

    fun appDetailsIntent() = permissionChecker.createAppDetailsSettingsIntent()
}
