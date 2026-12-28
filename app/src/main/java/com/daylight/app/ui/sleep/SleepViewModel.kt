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
import com.daylight.app.data.dao.ScreenEventDao
import com.daylight.app.domain.sleep.SleepSessionType
import com.daylight.app.domain.sleep.SleepTimelineCodec
import com.daylight.app.domain.sleep.SleepTimelineSegment
import com.daylight.app.system.usage.PackageMetadataResolver
import com.daylight.app.ui.navigation.DaylightRoutes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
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

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SleepViewModel @Inject constructor(
    sleepRepository: SleepRepository,
    preferencesRepository: UserPreferencesRepository,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val insightsEngine = InsightsEngine()
    private val currentDateFlow = MutableStateFlow(timeProvider.todayDate())
    private val recentSleepFlow = currentDateFlow.flatMapLatest { today ->
        sleepRepository.observeActiveSince(today.minusDays(89).toString())
    }

    val uiState: StateFlow<SleepUiState> = combine(
        currentDateFlow,
        recentSleepFlow,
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
    val timelineSegments: List<SleepTimelineSegment> = emptyList(),
    val linkedNotes: List<PersonalNoteEntity> = emptyList(),
    val noteDraft: String = "",
    val lastPreSleepAppName: String? = null,
    val firstPostWakeAppName: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SleepDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val sleepRepository: SleepRepository,
    private val personalNoteRepository: PersonalNoteRepository,
    private val screenEventDao: ScreenEventDao,
    private val packageMetadataResolver: PackageMetadataResolver,
) : ViewModel() {

    private val sessionId: Long = savedStateHandle.get<Long>(DaylightRoutes.SLEEP_DETAILS_ARG) ?: -1L
    private val noteDraftFlow = MutableStateFlow("")

    private val sessionFlow = sleepRepository.observeSessionById(sessionId)

    private val timelineFlow: Flow<List<SleepTimelineSegment>> = sessionFlow.flatMapLatest { session ->
        flow {
            if (session == null) {
                emit(emptyList())
            } else {
                val persisted = SleepTimelineCodec.decode(session.timelineSegments)
                if (persisted.isNotEmpty()) {
                    emit(persisted)
                } else {
                    val events = runCatching {
                        screenEventDao.getBetween(
                            startTimestamp = session.startTime - 60_000L,
                            endTimestamp = session.endTime + 60_000L,
                        )
                    }.getOrDefault(emptyList())
                    emit(
                        SleepTimelineCodec.reconstructFromEvents(
                            events = events,
                            sessionStart = session.startTime,
                            sessionEnd = session.endTime,
                        ),
                    )
                }
            }
        }
    }

    val uiState: StateFlow<SleepDetailsUiState> = combine(
        sessionFlow,
        timelineFlow,
        personalNoteRepository.observeNotesForSleepSession(sessionId),
        noteDraftFlow,
    ) { session, timeline, notes, draft ->
        SleepDetailsUiState(
            session = session,
            timelineSegments = timeline,
            linkedNotes = notes,
            noteDraft = draft,
            lastPreSleepAppName = session?.lastPreSleepAppPackage?.let {
                packageMetadataResolver.resolve(it).displayName
            },
            firstPostWakeAppName = session?.firstPostWakeAppPackage?.let {
                packageMetadataResolver.resolve(it).displayName
            },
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

    fun updateSleepTimes(newStartMillis: Long, newEndMillis: Long) {
        if (sessionId <= 0L) return
        viewModelScope.launch {
            sleepRepository.updateManualSleepTimes(
                id = sessionId,
                newStartMillis = newStartMillis,
                newEndMillis = newEndMillis,
            )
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
