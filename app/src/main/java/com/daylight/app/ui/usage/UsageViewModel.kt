package com.daylight.app.ui.usage

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylight.app.core.permissions.PermissionChecker
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.HourlyUsageEntity
import com.daylight.app.data.repository.UsageRepository
import com.daylight.app.domain.usage.UsageMetricsCalculator
import com.daylight.app.system.usage.AppMetadata
import com.daylight.app.system.usage.PackageMetadataResolver
import com.daylight.app.ui.navigation.DaylightRoutes
import com.daylight.app.workers.DaylightReconciliationCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class AppUsageDisplayItem(
    val entity: AppUsageEntity,
    val metadata: AppMetadata,
    val percentageOfApps: Int,
)

data class UsageUiState(
    val hasUsageAccess: Boolean = false,
    val selectedDate: String = "",
    val referenceToday: LocalDate = LocalDate.now(),
    val availableHistory: List<DailyUsageEntity> = emptyList(),
    val selectedDayUsage: DailyUsageEntity? = null,
    val previousDayDeltaPercent: Int? = null,
    val weeklyAverageMinutes: Int? = null,
    val monthlyTotalMinutes: Int? = null,
    val nightTimeMinutes: Int = 0,
    val hourlyUsages: List<HourlyUsageEntity> = emptyList(),
    val appUsages: List<AppUsageDisplayItem> = emptyList(),
    val isRefreshing: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UsageViewModel @Inject constructor(
    private val permissionChecker: PermissionChecker,
    private val timeProvider: TimeProvider,
    private val usageRepository: UsageRepository,
    private val coordinator: DaylightReconciliationCoordinator,
    private val packageMetadataResolver: PackageMetadataResolver,
) : ViewModel() {

    private var latestObservedToday: LocalDate = timeProvider.todayDate()
    private val permissionFlow = MutableStateFlow(permissionChecker.hasUsageAccess())
    private val referenceTodayFlow = MutableStateFlow(latestObservedToday)
    private val selectedDateFlow = MutableStateFlow(latestObservedToday.toString())
    private val refreshingFlow = MutableStateFlow(false)

    private val selectedHourlyFlow = selectedDateFlow.flatMapLatest { date ->
        usageRepository.observeHourlyUsage(date)
    }
    private val selectedAppsFlow = selectedDateFlow.flatMapLatest { date ->
        usageRepository.observeAppUsage(date)
    }

    val uiState: StateFlow<UsageUiState> = combine(
        permissionFlow,
        referenceTodayFlow,
        selectedDateFlow,
        usageRepository.observeAllDailyUsage(),
        selectedHourlyFlow,
        selectedAppsFlow,
        refreshingFlow,
    ) { values ->
        val hasAccess = values[0] as Boolean
        val referenceToday = values[1] as LocalDate
        val selectedDate = values[2] as String
        @Suppress("UNCHECKED_CAST")
        val allHistory = values[3] as List<DailyUsageEntity>
        @Suppress("UNCHECKED_CAST")
        val hourly = values[4] as List<HourlyUsageEntity>
        @Suppress("UNCHECKED_CAST")
        val apps = values[5] as List<AppUsageEntity>
        val isRefreshing = values[6] as Boolean

        val selectedDaily = allHistory.firstOrNull { it.date == selectedDate }
        val prevDate = runCatching { LocalDate.parse(selectedDate).minusDays(1).toString() }.getOrNull()
        val prevDaily = prevDate?.let { d -> allHistory.firstOrNull { it.date == d } }
        val delta = if (selectedDaily != null) {
            UsageMetricsCalculator.calculatePercentageChange(
                currentMinutes = selectedDaily.screenOnMinutes,
                previousMinutes = prevDaily?.screenOnMinutes,
            )
        } else {
            null
        }

        val totalAppMinutes = apps.sumOf { it.foregroundMinutes }.coerceAtLeast(1)
        val appItems = apps.map { entity ->
            val pct = ((entity.foregroundMinutes * 100.0) / totalAppMinutes.toDouble())
                .toInt()
                .coerceIn(if (entity.foregroundMinutes > 0) 1 else 0, 100)
            AppUsageDisplayItem(
                entity = entity,
                metadata = packageMetadataResolver.resolve(entity.packageName),
                percentageOfApps = pct,
            )
        }

        UsageUiState(
            hasUsageAccess = hasAccess,
            selectedDate = selectedDate,
            referenceToday = referenceToday,
            availableHistory = allHistory,
            selectedDayUsage = selectedDaily,
            previousDayDeltaPercent = delta,
            weeklyAverageMinutes = UsageMetricsCalculator.calculateWeeklyAverageMinutes(allHistory),
            monthlyTotalMinutes = UsageMetricsCalculator.calculateMonthlyTotalMinutes(allHistory),
            nightTimeMinutes = UsageMetricsCalculator.calculateNightTimeUsage(hourly).totalMinutes,
            hourlyUsages = hourly,
            appUsages = appItems,
            isRefreshing = isRefreshing,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = UsageUiState(
            hasUsageAccess = permissionChecker.hasUsageAccess(),
            selectedDate = latestObservedToday.toString(),
            referenceToday = latestObservedToday,
        ),
    )

    fun selectDate(date: String) {
        selectedDateFlow.value = date
    }

    fun refreshPermissionAndSync(force: Boolean = false) {
        val currentToday = timeProvider.todayDate()
        if (currentToday != latestObservedToday) {
            if (selectedDateFlow.value == latestObservedToday.toString()) {
                selectedDateFlow.value = currentToday.toString()
            }
            latestObservedToday = currentToday
            referenceTodayFlow.value = currentToday
        }
        val granted = permissionChecker.hasUsageAccess()
        permissionFlow.value = granted
        if (!granted) return
        viewModelScope.launch {
            refreshingFlow.value = true
            try {
                coordinator.runFullReconciliation(force = force, workerName = "UsageScreenSync")
            } finally {
                refreshingFlow.value = false
            }
        }
    }

    fun usageAccessIntent() = permissionChecker.createUsageAccessSettingsIntent()
    fun appDetailsIntent() = permissionChecker.createAppDetailsSettingsIntent()
}

data class AppDetailsUiState(
    val packageName: String = "",
    val metadata: AppMetadata = AppMetadata("", ""),
    val referenceToday: LocalDate = LocalDate.now(),
    val todayMinutes: Int = 0,
    val weeklyMinutes: Int = 0,
    val monthlyMinutes: Int = 0,
    val activeDaysCount: Int = 0,
    val dailyHistory: List<AppUsageEntity> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AppDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val timeProvider: TimeProvider,
    usageRepository: UsageRepository,
    packageMetadataResolver: PackageMetadataResolver,
) : ViewModel() {

    private val rawArg: String = savedStateHandle.get<String>(DaylightRoutes.APP_DETAILS_ARG).orEmpty()
    private val packageName: String = android.net.Uri.decode(rawArg)
    private val currentDateFlow = MutableStateFlow(timeProvider.todayDate())
    private val resolvedMetadata = packageMetadataResolver.resolve(packageName)

    val uiState: StateFlow<AppDetailsUiState> = currentDateFlow
        .flatMapLatest { today ->
            val todayKey = today.toString()
            val weekAgoKey = today.minusDays(6).toString()
            val monthAgoKey = today.minusDays(29).toString()
            usageRepository.observePackageUsageRange(
                packageName = packageName,
                startDate = monthAgoKey,
                endDate = todayKey,
            ).combine(MutableStateFlow(resolvedMetadata)) { rows, meta ->
                val todayMins = rows.firstOrNull { it.date == todayKey }?.foregroundMinutes ?: 0
                val weeklyMins = rows.filter { it.date >= weekAgoKey }.sumOf { it.foregroundMinutes }
                val monthlyMins = rows.sumOf { it.foregroundMinutes }
                AppDetailsUiState(
                    packageName = packageName,
                    metadata = meta,
                    referenceToday = today,
                    todayMinutes = todayMins,
                    weeklyMinutes = weeklyMins,
                    monthlyMinutes = monthlyMins,
                    activeDaysCount = rows.count { it.foregroundMinutes > 0 },
                    dailyHistory = rows.sortedByDescending { it.date },
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AppDetailsUiState(
                packageName = packageName,
                metadata = resolvedMetadata,
                referenceToday = timeProvider.todayDate(),
            ),
        )

    fun refreshDate() {
        currentDateFlow.value = timeProvider.todayDate()
    }
}
