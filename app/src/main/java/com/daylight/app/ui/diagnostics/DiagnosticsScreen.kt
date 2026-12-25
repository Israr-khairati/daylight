package com.daylight.app.ui.diagnostics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.daylight.app.R
import com.daylight.app.core.permissions.DaylightPermissionState
import com.daylight.app.core.permissions.PermissionChecker
import com.daylight.app.core.preferences.DaylightPreferences
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.data.dao.ScreenEventDao
import com.daylight.app.data.entities.DiagnosticLogEntity
import com.daylight.app.data.repository.DataManagementRepository
import com.daylight.app.data.repository.DiagnosticRepository
import com.daylight.app.data.repository.LocalDataSummary
import com.daylight.app.system.battery.BatterySnapshot
import com.daylight.app.system.battery.BatteryStatusProvider
import com.daylight.app.ui.components.DaylightCard
import com.daylight.app.ui.components.DaylightDivider
import com.daylight.app.ui.components.DaylightGroupedSection
import com.daylight.app.ui.components.DaylightSectionHeader
import com.daylight.app.ui.settings.SettingsScaffold
import com.daylight.app.ui.theme.LocalDaylightColors
import com.daylight.app.workers.BackgroundSyncStatusProvider
import com.daylight.app.workers.BackgroundWorkStatus
import com.daylight.app.workers.DaylightReconciliationCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DiagnosticsUiState(
    val permissionState: DaylightPermissionState = DaylightPermissionState(),
    val preferences: DaylightPreferences = DaylightPreferences(),
    val summary: LocalDataSummary = LocalDataSummary(),
    val workStatus: BackgroundWorkStatus = BackgroundWorkStatus(),
    val batterySnapshot: BatterySnapshot = BatterySnapshot(null, null),
    val earliestEventTimestamp: Long? = null,
    val latestEventTimestamp: Long? = null,
    val recentLogs: List<DiagnosticLogEntity> = emptyList(),
    val isSyncingNow: Boolean = false,
    val onePlusHelpExpanded: Boolean = false,
)

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    private val permissionChecker: PermissionChecker,
    private val batteryStatusProvider: BatteryStatusProvider,
    private val coordinator: DaylightReconciliationCoordinator,
    preferencesRepository: UserPreferencesRepository,
    dataManagementRepository: DataManagementRepository,
    backgroundSyncStatusProvider: BackgroundSyncStatusProvider,
    diagnosticRepository: DiagnosticRepository,
    screenEventDao: ScreenEventDao,
) : ViewModel() {

    private val permissionFlow = MutableStateFlow(permissionChecker.currentState())
    private val batteryFlow = MutableStateFlow(batteryStatusProvider.currentSnapshot())
    private val syncingFlow = MutableStateFlow(false)
    private val helpExpandedFlow = MutableStateFlow(false)

    private val systemStatusCombine = combine(
        permissionFlow,
        batteryFlow,
        preferencesRepository.preferencesFlow,
        dataManagementRepository.observeLocalDataSummary(),
        backgroundSyncStatusProvider.observeStatus(),
    ) { perms, battery, prefs, summary, workStatus ->
        arrayOf<Any?>(perms, battery, prefs, summary, workStatus)
    }

    val uiState: StateFlow<DiagnosticsUiState> = combine(
        systemStatusCombine,
        screenEventDao.observeEarliestTimestamp(),
        screenEventDao.observeLatestTimestamp(),
        diagnosticRepository.observeRecentLogs(limit = 10),
        syncingFlow,
        helpExpandedFlow,
    ) { values ->
        val sys = values[0] as Array<*>
        @Suppress("UNCHECKED_CAST")
        DiagnosticsUiState(
            permissionState = sys[0] as DaylightPermissionState,
            batterySnapshot = sys[1] as BatterySnapshot,
            preferences = sys[2] as DaylightPreferences,
            summary = sys[3] as LocalDataSummary,
            workStatus = sys[4] as BackgroundWorkStatus,
            earliestEventTimestamp = values[1] as Long?,
            latestEventTimestamp = values[2] as Long?,
            recentLogs = values[3] as List<DiagnosticLogEntity>,
            isSyncingNow = values[4] as Boolean,
            onePlusHelpExpanded = values[5] as Boolean,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DiagnosticsUiState(
            permissionState = permissionChecker.currentState(),
            batterySnapshot = batteryStatusProvider.currentSnapshot(),
        ),
    )

    fun refreshLiveSystemState() {
        permissionFlow.value = permissionChecker.currentState()
        batteryFlow.value = batteryStatusProvider.currentSnapshot()
    }

    fun runManualSync() {
        viewModelScope.launch {
            syncingFlow.value = true
            try {
                coordinator.runFullReconciliation(force = true, workerName = "ManualDiagnosticSync")
            } finally {
                syncingFlow.value = false
                refreshLiveSystemState()
            }
        }
    }

    fun toggleOnePlusHelp() {
        helpExpandedFlow.value = !helpExpandedFlow.value
    }

    fun appDetailsIntent() = permissionChecker.createAppDetailsSettingsIntent()
}

@Composable
fun DiagnosticsScreen(
    onBack: () -> Unit,
    viewModel: DiagnosticsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current
    val context = LocalContext.current

    LifecycleResumeEffect(Unit) {
        viewModel.refreshLiveSystemState()
        onPauseOrDispose { }
    }

    val latestError = uiState.recentLogs.firstOrNull { !it.errorMessage.isNullOrBlank() }?.errorMessage

    SettingsScaffold(title = stringResource(R.string.diagnostics_title), onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                DaylightCard {
                    Text(
                        text = if (uiState.permissionState.hasUsageAccess) {
                            pluralStringResource(
                                R.plurals.diagnostics_events_indexed,
                                uiState.summary.screenEventCount,
                                uiState.summary.screenEventCount,
                            )
                        } else {
                            stringResource(R.string.diagnostics_usage_required)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.diagnostics_reconciliation_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = viewModel::runManualSync,
                        enabled = !uiState.isSyncingNow,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.buttonPrimaryContainer,
                            contentColor = colors.buttonPrimaryContent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(
                            stringResource(
                                if (uiState.isSyncingNow) {
                                    R.string.diagnostics_reconciling
                                } else {
                                    R.string.diagnostics_run_now
                                },
                            ),
                        )
                    }
                }
            }

            item {
                DaylightGroupedSection {
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_usage_access_status),
                        value = stringResource(
                            if (uiState.permissionState.hasUsageAccess) {
                                R.string.diagnostics_granted
                            } else {
                                R.string.diagnostics_not_granted
                            },
                        ),
                        valueColor = if (uiState.permissionState.hasUsageAccess) colors.positiveAccent else colors.warning,
                    )
                    DaylightDivider()
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_notification_permission),
                        value = if (uiState.permissionState.hasNotificationPermission) {
                            stringResource(
                                if (uiState.permissionState.requiresRuntimeNotificationPermission) {
                                    R.string.diagnostics_granted_android13
                                } else {
                                    R.string.diagnostics_allowed
                                },
                            )
                        } else {
                            stringResource(R.string.diagnostics_not_granted)
                        },
                        valueColor = if (uiState.permissionState.hasNotificationPermission) colors.primaryAccent else colors.textSecondary,
                    )
                    DaylightDivider()
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_last_processing),
                        value = uiState.preferences.lastProcessedTimestamp?.let {
                            DaylightFormatters.formatTimestamp(it)
                        } ?: stringResource(R.string.diagnostics_never_processed),
                    )
                    DaylightDivider()
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_last_retrieval),
                        value = uiState.preferences.lastEventRetrievalTimestamp?.let {
                            DaylightFormatters.formatTimestamp(it)
                        } ?: stringResource(R.string.diagnostics_no_retrieval),
                    )
                    DaylightDivider()
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_background_work),
                        value = if (uiState.preferences.backgroundSyncEnabled) {
                            uiState.workStatus.stateLabel
                        } else {
                            stringResource(R.string.diagnostics_background_disabled)
                        },
                        valueColor = if (uiState.preferences.backgroundSyncEnabled && !uiState.workStatus.isWorkManagerAvailable) {
                            colors.error
                        } else {
                            colors.positiveAccent
                        },
                    )
                    DaylightDivider()
                    val availability = if (uiState.summary.screenEventCount > 0 && uiState.earliestEventTimestamp != null) {
                        pluralStringResource(
                            R.plurals.diagnostics_availability_summary,
                            uiState.summary.screenEventCount,
                            uiState.summary.screenEventCount,
                            DaylightFormatters.formatTimestamp(uiState.earliestEventTimestamp!!),
                        )
                    } else {
                        stringResource(R.string.diagnostics_no_historical_events)
                    }
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_historical_availability),
                        value = availability,
                    )
                    DaylightDivider()
                    val completenessSummary = when {
                        !uiState.permissionState.hasUsageAccess ->
                            stringResource(R.string.diagnostics_incomplete_missing_access)
                        uiState.summary.dailyUsageCount == 0 && uiState.summary.sleepSessionCount == 0 ->
                            stringResource(R.string.diagnostics_no_analysed_days)
                        else -> {
                            val usageDaysText = pluralStringResource(
                                R.plurals.diagnostics_usage_days_count,
                                uiState.summary.dailyUsageCount,
                                uiState.summary.dailyUsageCount,
                            )
                            val sleepSessionsText = pluralStringResource(
                                R.plurals.diagnostics_sleep_sessions_count,
                                uiState.summary.sleepSessionCount,
                                uiState.summary.sleepSessionCount,
                            )
                            stringResource(
                                R.string.diagnostics_completeness_counts,
                                usageDaysText,
                                sleepSessionsText,
                            )
                        }
                    }
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_data_completeness),
                        value = completenessSummary,
                    )
                    DaylightDivider()
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_last_error),
                        value = latestError ?: stringResource(R.string.diagnostics_none_recorded),
                        valueColor = if (latestError != null) colors.error else colors.textSecondary,
                    )
                    DaylightDivider()
                    val batteryUnavailable = stringResource(R.string.diagnostics_unavailable)
                    val batteryLevelText = uiState.batterySnapshot.levelPercent?.let {
                        stringResource(R.string.common_percent_value, it)
                    } ?: batteryUnavailable
                    val batteryStateSuffix = when (uiState.batterySnapshot.isCharging) {
                        true -> " (${stringResource(R.string.common_charging)})"
                        false -> " (${stringResource(R.string.common_discharging)})"
                        null -> ""
                    }
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_battery_snapshot),
                        value = batteryLevelText + batteryStateSuffix,
                    )
                }
            }

            item {
                DaylightCard(onClick = viewModel::toggleOnePlusHelp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.diagnostics_oneplus_tips_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (uiState.onePlusHelpExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = colors.textSecondary,
                        )
                    }
                    AnimatedVisibility(visible = uiState.onePlusHelpExpanded) {
                        Column {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.diagnostics_oneplus_tips_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { context.startActivity(viewModel.appDetailsIntent()) },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, colors.cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.sheetSurface,
                                    contentColor = colors.textPrimary,
                                ),
                            ) {
                                Text(stringResource(R.string.common_open_app_info), color = colors.textPrimary)
                            }
                        }
                    }
                }
            }

            if (uiState.recentLogs.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DaylightSectionHeader(title = stringResource(R.string.diagnostics_recent_runs))
                        DaylightGroupedSection {
                            uiState.recentLogs.forEachIndexed { idx, log ->
                                if (idx > 0) DaylightDivider()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = log.workerName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary,
                                        )
                                        Text(
                                            text = log.status,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (log.status == "SUCCESS") colors.positiveAccent else colors.warning,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.diagnostics_run_entry,
                                            log.eventsProcessed,
                                            DaylightFormatters.formatTimestamp(log.timestamp),
                                            log.eventsProcessed,
                                            log.durationMs,
                                        ),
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

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    valueColor: Color = LocalDaylightColors.current.textSecondary,
) {
    val colors = LocalDaylightColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
        )
    }
}
