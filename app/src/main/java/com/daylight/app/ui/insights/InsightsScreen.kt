package com.daylight.app.ui.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.daylight.app.R
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.repository.SleepRepository
import com.daylight.app.data.repository.UsageRepository
import com.daylight.app.domain.insights.InsightCategory
import com.daylight.app.domain.insights.InsightItem
import com.daylight.app.domain.insights.InsightsEngine
import com.daylight.app.system.usage.PackageMetadataResolver
import com.daylight.app.ui.components.DaylightDivider
import com.daylight.app.ui.components.DaylightGroupedSection
import com.daylight.app.ui.components.DaylightScreenBackground
import com.daylight.app.ui.components.DaylightSectionHeader
import com.daylight.app.ui.components.EmptyStateCard
import com.daylight.app.ui.theme.LocalDaylightColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class InsightsUiState(
    val recordedSleepCount: Int = 0,
    val recordedUsageDays: Int = 0,
    val insights: List<InsightItem> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class InsightsViewModel @Inject constructor(
    sleepRepository: SleepRepository,
    usageRepository: UsageRepository,
    private val packageMetadataResolver: PackageMetadataResolver,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val insightsEngine = InsightsEngine()
    private val currentDateFlow = MutableStateFlow(timeProvider.todayDate())

    private val recentAppsFlow = currentDateFlow.flatMapLatest { today ->
        usageRepository.observeAppUsageSince(today.minusDays(6).toString())
    }

    val uiState: StateFlow<InsightsUiState> = combine(
        currentDateFlow,
        sleepRepository.observeAllActive(),
        usageRepository.observeAllDailyUsage(),
        usageRepository.observeAllHourlyUsage(),
        recentAppsFlow,
    ) { today, sleepSessions, dailyUsages, hourlyUsages, recentApps ->
        val topAppPair = recentApps
            .groupBy { it.packageName }
            .mapValues { (_, rows) -> rows.sumOf { it.foregroundMinutes } }
            .maxByOrNull { it.value }
        val topAppName = topAppPair?.key?.let { packageMetadataResolver.resolve(it).displayName }

        val items = insightsEngine.generateInsights(
            sleepSessions = sleepSessions,
            dailyUsages = dailyUsages,
            hourlyUsages = hourlyUsages,
            topWeeklyAppName = topAppName,
            topWeeklyAppMinutes = topAppPair?.value,
            today = today,
            zoneId = timeProvider.zoneId(),
        )

        InsightsUiState(
            recordedSleepCount = sleepSessions.size,
            recordedUsageDays = dailyUsages.size,
            insights = items,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = InsightsUiState(),
    )

    fun refreshDate() {
        currentDateFlow.value = timeProvider.todayDate()
    }
}

@Composable
fun InsightsScreen(
    viewModel: InsightsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    LifecycleResumeEffect(Unit) {
        viewModel.refreshDate()
        onPauseOrDispose { }
    }

    val available = uiState.insights.filter { it.isAvailable }
    val pending = uiState.insights.filter { !it.isAvailable }

    DaylightScreenBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topInset + 16.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.nav_insights),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                val usageDaysLabel = pluralStringResource(
                    R.plurals.insights_usage_days_count,
                    uiState.recordedUsageDays,
                    uiState.recordedUsageDays,
                )
                val sleepRecordsLabel = pluralStringResource(
                    R.plurals.insights_sleep_records_count,
                    uiState.recordedSleepCount,
                    uiState.recordedSleepCount,
                )
                Text(
                    text = stringResource(
                        R.string.insights_summary,
                        available.size,
                        uiState.insights.size,
                        usageDaysLabel,
                        sleepRecordsLabel,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }

        if (available.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DaylightSectionHeader(title = stringResource(R.string.insights_current_observations))
                    DaylightGroupedSection {
                        available.forEachIndexed { idx, insight ->
                            if (idx > 0) DaylightDivider()
                            val accent = when (insight.category) {
                                InsightCategory.SLEEP -> colors.sleepAccent
                                InsightCategory.WELLBEING -> colors.primaryAccent
                                InsightCategory.ROUTINE -> colors.primaryAccent
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = insight.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = accent,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = insight.headlineValue,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.textPrimary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = insight.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (pending.isNotEmpty()) {
            if (available.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Insights,
                        title = stringResource(R.string.insights_empty_title),
                        message = InsightsEngine.INSUFFICIENT_DATA_MESSAGE,
                    )
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DaylightSectionHeader(
                        title = stringResource(
                            if (available.isEmpty()) {
                                R.string.insights_awaiting_baseline
                            } else {
                                R.string.insights_needs_more_days
                            },
                        ),
                    )
                    DaylightGroupedSection {
                        pending.forEachIndexed { idx, insight ->
                            if (idx > 0) DaylightDivider()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    text = insight.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = insight.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
