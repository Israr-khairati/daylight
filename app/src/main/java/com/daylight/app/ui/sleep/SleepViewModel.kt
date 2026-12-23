package com.daylight.app.ui.sleep

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylight.app.core.preferences.DaylightPreferences
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.entities.PersonalNoteEntity
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.data.repository.PersonalNoteRepository
import com.daylight.app.data.repository.SleepRepository
import com.daylight.app.domain.insights.InsightsEngine
import com.daylight.app.domain.insights.SleepStatsSummary
import com.daylight.app.domain.sleep.SleepSessionType
import com.daylight.app.ui.navigation.DaylightRoutes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SleepUiState(
    val sessions: List<SleepSessionEntity> = emptyList(),
    val latestPrimarySleep: SleepSessionEntity? = null,
    val weeklyChartEntries: List<Pair<String, Int>> = emptyList(),
    val statsSummary: SleepStatsSummary = SleepStatsSummary(),
    val preferences: DaylightPreferences = DaylightPreferences(),
)

@HiltViewModel
class SleepViewModel @Inject constructor(
    sleepRepository: SleepRepository,
    preferencesRepository: UserPreferencesRepository,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val insightsEngine = InsightsEngine()
    private val currentDateFlow = MutableStateFlow(timeProvider.todayDate())

    val uiState: StateFlow<SleepUiState> = combine(
        currentDateFlow,
        sleepRepository.observeAllActive(),
        sleepRepository.observeLatestPrimarySleep(),
        preferencesRepository.preferencesFlow,
    ) { today, sessions, latestPrimary, prefs ->
        val zone = timeProvider.zoneId()
        val summary = insightsEngine.computeSleepSummary(sessions, today, zone)

        val primaryByDate = sessions
            .filter { it.sessionType == SleepSessionType.PRIMARY_SLEEP.storageValue }
            .groupBy { it.wakeDate }
            .mapValues { (_, list) -> list.maxOf { it.durationMinutes } }

        val chartEntries = (6 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val key = date.toString()
            key to (primaryByDate[key] ?: 0)
        }

        SleepUiState(
            sessions = sessions,
            latestPrimarySleep = latestPrimary,
            weeklyChartEntries = chartEntries,
            statsSummary = summary,
            preferences = prefs,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SleepUiState(),
    )

    fun refreshDate() {
        currentDateFlow.value = timeProvider.todayDate()
    }
}

data class SleepDetailsUiState(
    val session: SleepSessionEntity? = null,
    val linkedNotes: List<PersonalNoteEntity> = emptyList(),
    val noteDraft: String = "",
)

@HiltViewModel
class SleepDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val sleepRepository: SleepRepository,
    private val personalNoteRepository: PersonalNoteRepository,
) : ViewModel() {

    private val sessionId: Long = savedStateHandle.get<Long>(DaylightRoutes.SLEEP_DETAILS_ARG) ?: -1L
    private val noteDraftFlow = MutableStateFlow("")

    val uiState: StateFlow<SleepDetailsUiState> = combine(
        sleepRepository.observeSessionById(sessionId),
        personalNoteRepository.observeNotesForSleepSession(sessionId),
        noteDraftFlow,
    ) { session, notes, draft ->
        SleepDetailsUiState(
            session = session,
            linkedNotes = notes,
            noteDraft = draft,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SleepDetailsUiState(),
    )

    fun onNoteDraftChanged(value: String) {
        noteDraftFlow.update { value.take(280) }
    }

    fun addLinkedNote() {
        val text = noteDraftFlow.value.trim()
        if (text.isEmpty() || sessionId <= 0L) return
        viewModelScope.launch {
            personalNoteRepository.saveNote(
                title = "",
                content = text,
                sleepSessionId = sessionId,
            )
            noteDraftFlow.value = ""
        }
    }

    fun deleteSession(onDeleted: () -> Unit) {
        if (sessionId <= 0L) return
        viewModelScope.launch {
            sleepRepository.softDeleteSession(sessionId)
            onDeleted()
        }
    }
}
