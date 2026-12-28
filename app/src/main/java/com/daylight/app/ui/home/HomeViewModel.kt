package com.daylight.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylight.app.core.permissions.DaylightPermissionState
import com.daylight.app.core.permissions.PermissionChecker
import com.daylight.app.core.preferences.DaylightPreferences
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.PersonalNoteEntity
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.data.repository.PersonalNoteRepository
import com.daylight.app.data.repository.SleepRepository
import com.daylight.app.data.repository.UsageRepository
import com.daylight.app.domain.insights.GoalStreaksSummary
import com.daylight.app.domain.insights.InsightsEngine
import com.daylight.app.domain.sleep.SleepSessionType
import com.daylight.app.domain.usage.UsageMetricsCalculator
import com.daylight.app.system.battery.BatterySnapshot
import com.daylight.app.system.battery.BatteryStatusProvider
import com.daylight.app.system.usage.AppMetadata
import com.daylight.app.system.usage.PackageMetadataResolver
import com.daylight.app.workers.DaylightReconciliationCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

data class HomeUiState(
    val greeting: String = "",
    val formattedDate: String = "",
    val permissionState: DaylightPermissionState = DaylightPermissionState(),
    val latestPrimarySleep: SleepSessionEntity? = null,
    val sleepVsPreviousDeltaMinutes: Int? = null,
    val todayUsage: DailyUsageEntity? = null,
    val yesterdayUsage: DailyUsageEntity? = null,
    val vsYesterdayPercent: Int? = null,
    val weeklyAverageMinutes: Int? = null,
    val topAppsToday: List<Pair<AppUsageEntity, AppMetadata>> = emptyList(),
    val appsUsedCount: Int = 0,
    val dailyInsightText: String? = null,
    val preferences: DaylightPreferences = DaylightPreferences(),
    val recentNotes: List<PersonalNoteEntity> = emptyList(),
    val batterySnapshot: BatterySnapshot = BatterySnapshot(null, null),
    val goalStreaks: GoalStreaksSummary = GoalStreaksSummary(),
    val noteTitleDraft: String = "",
    val noteDraft: String = "",
    val isNoteSheetOpen: Boolean = false,
) {
    val mostUsedApp: Pair<AppUsageEntity, AppMetadata>?
        get() = topAppsToday.firstOrNull()
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val permissionChecker: PermissionChecker,
    private val timeProvider: TimeProvider,
    private val batteryStatusProvider: BatteryStatusProvider,
    preferencesRepository: UserPreferencesRepository,
    sleepRepository: SleepRepository,
    usageRepository: UsageRepository,
    private val personalNoteRepository: PersonalNoteRepository,
    private val coordinator: DaylightReconciliationCoordinator,
    private val packageMetadataResolver: PackageMetadataResolver,
) : ViewModel() {

    private val permissionFlow = MutableStateFlow(permissionChecker.currentState())
    private val batteryFlow = MutableStateFlow(batteryStatusProvider.currentSnapshot())
    private val currentDateFlow = MutableStateFlow(timeProvider.todayDate())
    private val noteTitleFlow = MutableStateFlow("")
    private val noteDraftFlow = MutableStateFlow("")
    private val noteSheetOpenFlow = MutableStateFlow(false)
    private val insightsEngine = InsightsEngine()

    private val recentSleepFlow = currentDateFlow.flatMapLatest { date ->
        sleepRepository.observeActiveSince(date.minusDays(89).toString())
    }
    private val recentDailyFlow = currentDateFlow.flatMapLatest { date ->
        usageRepository.observeDailyUsageSince(date.minusDays(89).toString())
    }
    private val todayAppsFlow = currentDateFlow.flatMapLatest { date ->
        usageRepository.observeAppUsage(date.toString())
    }

    private val dataCombineFlow = combine(
        currentDateFlow,
        recentSleepFlow,
        recentDailyFlow,
        todayAppsFlow,
    ) { activeDate, allSleep, allDaily, todayApps ->
        HomeCombinedData(activeDate, allSleep, allDaily, todayApps)
    }

    private val noteEditorFlow = combine(
        noteTitleFlow,
        noteDraftFlow,
        noteSheetOpenFlow,
    ) { title, content, isOpen ->
        Triple(title, content, isOpen)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        permissionFlow,
        batteryFlow,
        preferencesRepository.preferencesFlow,
        dataCombineFlow,
        personalNoteRepository.observeRecentNotes(limit = 3),
        noteEditorFlow,
    ) { values ->
        val perms = values[0] as DaylightPermissionState
        val battery = values[1] as BatterySnapshot
        val prefs = values[2] as DaylightPreferences
        val data = values[3] as HomeCombinedData
        @Suppress("UNCHECKED_CAST")
        val notes = values[4] as List<PersonalNoteEntity>
        @Suppress("UNCHECKED_CAST")
        val editor = values[5] as Triple<String, String, Boolean>

        val todayDate = data.activeDate
        val todayDateKey = todayDate.toString()
        val yesterdayDateKey = todayDate.minusDays(1).toString()
        val allSleep = data.sleepSessions
        val allDaily = data.dailyUsages
        val todayApps = data.todayApps

        val latestPrimary = allSleep.firstOrNull {
            it.sessionType == SleepSessionType.PRIMARY_SLEEP.storageValue
        }
        val sleepStats = insightsEngine.computeSleepSummary(allSleep, todayDate, timeProvider.zoneId())

        val todayUsage = allDaily.firstOrNull { it.date == todayDateKey }
        val yesterdayUsage = allDaily.firstOrNull { it.date == yesterdayDateKey }
        val pctDelta = if (todayUsage != null) {
            UsageMetricsCalculator.calculatePercentageChange(
                currentMinutes = todayUsage.screenOnMinutes,
                previousMinutes = yesterdayUsage?.screenOnMinutes,
            )
        } else {
            null
        }
        val weeklyAvg = UsageMetricsCalculator.calculateWeeklyAverageMinutes(allDaily)
        val resolvedTopApps = todayApps.take(4).map { it to packageMetadataResolver.resolve(it.packageName) }

        val dailyInsight = buildDailyInsight(
            todayUsage = todayUsage,
            yesterdayUsage = yesterdayUsage,
            pctDelta = pctDelta,
        )

        val localTime = timeProvider.localTimeNow()
        HomeUiState(
            greeting = DaylightFormatters.greetingForHour(localTime.hour),
            formattedDate = DaylightFormatters.formatHeaderDate(todayDate),
            permissionState = perms,
            latestPrimarySleep = latestPrimary,
            sleepVsPreviousDeltaMinutes = sleepStats.lastVsPreviousDeltaMinutes,
            todayUsage = todayUsage,
            yesterdayUsage = yesterdayUsage,
            vsYesterdayPercent = pctDelta,
            weeklyAverageMinutes = weeklyAvg,
            topAppsToday = resolvedTopApps,
            appsUsedCount = todayApps.size,
            dailyInsightText = dailyInsight,
            preferences = prefs,
            recentNotes = notes,
            batterySnapshot = battery,
            goalStreaks = insightsEngine.computeGoalStreaks(
                dailyUsages = allDaily,
                sleepSessions = allSleep,
                dailyScreenGoalMinutes = prefs.dailyScreenTimeGoalMinutes,
                sleepGoalMinutes = prefs.preferredSleepGoalMinutes,
                today = todayDate,
            ),
            noteTitleDraft = editor.first,
            noteDraft = editor.second,
            isNoteSheetOpen = editor.third,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(
            greeting = DaylightFormatters.greetingForHour(timeProvider.localTimeNow().hour),
            formattedDate = DaylightFormatters.formatHeaderDate(timeProvider.todayDate()),
            permissionState = permissionChecker.currentState(),
            batterySnapshot = batteryStatusProvider.currentSnapshot(),
        ),
    )

    private data class HomeCombinedData(
        val activeDate: java.time.LocalDate,
        val sleepSessions: List<SleepSessionEntity>,
        val dailyUsages: List<DailyUsageEntity>,
        val todayApps: List<AppUsageEntity>,
    )

    private fun buildDailyInsight(
        todayUsage: DailyUsageEntity?,
        yesterdayUsage: DailyUsageEntity?,
        pctDelta: Int?,
    ): String? {
        if (todayUsage == null || yesterdayUsage == null || pctDelta == null) return null
        if (todayUsage.screenOnMinutes == 0 && yesterdayUsage.screenOnMinutes == 0) return null
        return when {
            pctDelta < 0 -> "Your phone usage so far is ${abs(pctDelta)}% lower than yesterday."
            pctDelta > 0 -> "Your phone usage so far is $pctDelta% higher than yesterday."
            else -> "Your phone usage matches yesterday's pace."
        }
    }

    fun refreshSystemStatusAndSync() {
        currentDateFlow.value = timeProvider.todayDate()
        permissionFlow.value = permissionChecker.currentState()
        batteryFlow.value = batteryStatusProvider.currentSnapshot()
        if (permissionFlow.value.hasUsageAccess) {
            viewModelScope.launch {
                coordinator.runFullReconciliation(force = false, workerName = "HomeResumeSync")
            }
        }
    }

    fun openNoteSheet() {
        noteSheetOpenFlow.value = true
    }

    fun closeNoteSheet() {
        noteSheetOpenFlow.value = false
    }

    fun onNoteTitleChanged(text: String) {
        noteTitleFlow.update { text.take(80) }
    }

    fun onNoteDraftChanged(text: String) {
        noteDraftFlow.update { text.take(280) }
    }

    fun saveQuickNote() {
        val text = noteDraftFlow.value.trim()
        if (text.isEmpty()) return
        val title = noteTitleFlow.value.trim()
        viewModelScope.launch {
            personalNoteRepository.saveNote(
                title = title,
                content = text,
            )
            noteTitleFlow.value = ""
            noteDraftFlow.value = ""
            noteSheetOpenFlow.value = false
        }
    }

    fun usageAccessIntent() = permissionChecker.createUsageAccessSettingsIntent()

    fun appDetailsIntent() = permissionChecker.createAppDetailsSettingsIntent()
}
