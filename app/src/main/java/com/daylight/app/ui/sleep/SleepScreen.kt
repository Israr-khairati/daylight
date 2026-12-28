package com.daylight.app.ui.sleep

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daylight.app.R
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.domain.sleep.SleepSessionType
import com.daylight.app.domain.sleep.SleepTimelineCodec
import com.daylight.app.ui.components.CircularGaugeRing
import com.daylight.app.ui.components.ConfidenceBadge
import com.daylight.app.ui.components.DaylightCard
import com.daylight.app.ui.components.DaylightDivider
import com.daylight.app.ui.components.DaylightGroupedSection
import com.daylight.app.ui.components.DaylightHeroCard
import com.daylight.app.ui.components.DaylightKeyValueRow
import com.daylight.app.ui.components.DaylightScreenBackground
import com.daylight.app.ui.components.DaylightSectionHeader
import com.daylight.app.ui.components.DaylightVirtualizedGroupRow
import com.daylight.app.ui.components.EmptyStateCard
import com.daylight.app.ui.components.SleepDurationBarChart
import com.daylight.app.ui.components.SleepTimelineIndicator
import com.daylight.app.ui.components.SleepTimelineLegend
import com.daylight.app.ui.components.SleepTimelineList
import com.daylight.app.ui.theme.LocalDaylightColors
import java.time.ZoneId
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepScreen(
    onOpenSleepDetails: (Long) -> Unit,
    viewModel: SleepViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current
    val stats = uiState.statsSummary
    val latest = uiState.latestPrimarySleep
    val sleepGoal = uiState.preferences.preferredSleepGoalMinutes
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    LifecycleResumeEffect(Unit) {
        viewModel.refreshDate()
        onPauseOrDispose { }
    }

    DaylightScreenBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topInset + 16.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.Top,
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.nav_sleep),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.sleep_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }

            // Focal Frosted Hero Card: Latest Primary Sleep
            item {
                val modifierWithGap = Modifier.padding(bottom = 16.dp)
                if (latest == null) {
                    EmptyStateCard(
                        icon = Icons.Outlined.Bedtime,
                        title = stringResource(R.string.sleep_empty_title),
                        message = stringResource(R.string.sleep_empty_message),
                        modifier = modifierWithGap,
                    )
                } else {
                    DaylightHeroCard(
                        accentColor = colors.sleepAccent,
                        onClick = { onOpenSleepDetails(latest.id) },
                        modifier = modifierWithGap,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.sleep_latest_window),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.sleepAccent,
                                    )
                                    stats.lastVsPreviousDeltaMinutes?.let { delta ->
                                        val label = when {
                                            delta > 0 -> stringResource(
                                                R.string.sleep_delta_plus,
                                                DaylightFormatters.formatDuration(delta),
                                            )
                                            delta < 0 -> stringResource(
                                                R.string.sleep_delta_minus,
                                                DaylightFormatters.formatDuration(abs(delta)),
                                            )
                                            else -> stringResource(R.string.sleep_delta_same)
                                        }
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (delta >= 0) colors.positiveAccent else colors.warning,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = DaylightFormatters.formatDuration(latest.durationMinutes),
                                    style = MaterialTheme.typography.displayMedium,
                                    color = colors.textPrimary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${DaylightFormatters.formatTimeOnly(latest.startTime)} – ${DaylightFormatters.formatTimeOnly(latest.endTime)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                )
                            }

                            if (sleepGoal != null && sleepGoal > 0) {
                                Spacer(modifier = Modifier.width(12.dp))
                                val pct = ((latest.durationMinutes.toFloat() / sleepGoal.toFloat()) * 100f).toInt()
                                CircularGaugeRing(
                                    progress = latest.durationMinutes.toFloat() / sleepGoal.toFloat(),
                                    accentColor = if (colors.isDark) colors.sleepAccent else colors.buttonPrimaryContainer,
                                    centerPrimary = stringResource(R.string.common_percent_value, pct),
                                    centerSecondary = stringResource(R.string.common_percent_of_goal),
                                    size = 78.dp,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        val latestSegments = remember(latest.timelineSegments) {
                            SleepTimelineCodec.decode(latest.timelineSegments)
                        }
                        SleepTimelineIndicator(
                            totalMinutes = latest.durationMinutes,
                            interruptionMinutes = latest.interruptionMinutes,
                            segments = latestSegments,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val confLabel = stringResource(
                                when {
                                    latest.confidenceScore >= 80 -> R.string.common_confidence_high
                                    latest.confidenceScore >= 55 -> R.string.common_confidence_medium
                                    else -> R.string.common_confidence_low
                                },
                            )
                            Text(
                                text = stringResource(
                                    R.string.sleep_confidence_badge,
                                    confLabel,
                                    latest.confidenceScore,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            Text(
                                text = if (latest.interruptionCount > 0) {
                                    pluralStringResource(
                                        R.plurals.sleep_wakes_summary,
                                        latest.interruptionCount,
                                        latest.interruptionCount,
                                        DaylightFormatters.formatDuration(latest.interruptionMinutes),
                                    )
                                } else {
                                    stringResource(R.string.sleep_uninterrupted)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            val spanMinutes = ((latest.endTime - latest.startTime).coerceAtLeast(0L) / 60_000L).toInt()
                            DaylightFormatters.formatSleepBatterySummary(
                                latest.batteryLevelStart,
                                latest.batteryLevelEnd,
                                spanMinutes.coerceAtLeast(latest.durationMinutes),
                            )?.compactBadgeText?.let { batteryLabel ->
                                Text(
                                    text = batteryLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.sessions.isNotEmpty()) {
                item {
                    DaylightCard(modifier = Modifier.padding(bottom = 16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.sleep_last_7_nights),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            if (sleepGoal != null) {
                                Text(
                                    text = stringResource(
                                        R.string.sleep_goal_badge,
                                        DaylightFormatters.formatDuration(sleepGoal),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.primaryAccent,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        SleepDurationBarChart(
                            entries = uiState.weeklyChartEntries,
                            goalMinutes = sleepGoal,
                        )
                    }
                }

                item {
                    val insufficientDataText = stringResource(R.string.common_insufficient_data)
                    val needsThreeNightsText = stringResource(R.string.sleep_needs_3_nights)
                    Column(
                        modifier = Modifier.padding(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DaylightSectionHeader(title = stringResource(R.string.sleep_schedule_averages))
                        DaylightGroupedSection {
                            DaylightKeyValueRow(
                                label = stringResource(R.string.sleep_7_day_avg),
                                value = stats.averageDurationMinutes?.let {
                                    DaylightFormatters.formatDuration(it)
                                } ?: stringResource(R.string.sleep_need_2_nights),
                                valueColor = if (stats.averageDurationMinutes != null) colors.textPrimary else colors.textMuted,
                            )
                            DaylightDivider()
                            DaylightKeyValueRow(
                                label = stringResource(R.string.sleep_goal),
                                value = sleepGoal?.let { DaylightFormatters.formatDuration(it) }
                                    ?: stringResource(R.string.common_not_set),
                                valueColor = if (sleepGoal != null) colors.textPrimary else colors.textMuted,
                            )
                            DaylightDivider()
                            DaylightKeyValueRow(
                                label = stringResource(R.string.sleep_bedtime_consistency),
                                supportingText = stats.averageBedtimeMinutes?.let {
                                    stringResource(
                                        R.string.sleep_average_time,
                                        DaylightFormatters.formatMinutesFromMidnight(it),
                                    )
                                } ?: needsThreeNightsText,
                                value = stats.bedtimeConsistencyLabel ?: insufficientDataText,
                                valueColor = if (stats.bedtimeConsistencyLabel != null) colors.textPrimary else colors.textMuted,
                            )
                            DaylightDivider()
                            DaylightKeyValueRow(
                                label = stringResource(R.string.sleep_wake_consistency),
                                supportingText = stats.averageWakeMinutes?.let {
                                    stringResource(
                                        R.string.sleep_average_time,
                                        DaylightFormatters.formatMinutesFromMidnight(it),
                                    )
                                } ?: needsThreeNightsText,
                                value = stats.wakeConsistencyLabel ?: insufficientDataText,
                                valueColor = if (stats.wakeConsistencyLabel != null) colors.textPrimary else colors.textMuted,
                            )
                        }
                    }
                }

                item {
                    DaylightSectionHeader(
                        title = stringResource(R.string.sleep_recorded_sessions),
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                itemsIndexed(
                    items = uiState.sessions,
                    key = { _, session -> session.id },
                ) { idx, session ->
                    val isNap = session.sessionType == SleepSessionType.NAP.storageValue
                    DaylightVirtualizedGroupRow(
                        index = idx,
                        totalCount = uiState.sessions.size,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 64.dp)
                                .clickable { onOpenSleepDetails(session.id) }
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (isNap) R.string.sleep_daytime_nap else R.string.sleep_primary_sleep,
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isNap) colors.primaryAccent else colors.sleepAccent,
                                    )
                                    Text(
                                        text = DaylightFormatters.formatDuration(session.durationMinutes),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary,
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${DaylightFormatters.formatTimeOnly(session.startTime)} – ${DaylightFormatters.formatTimeOnly(session.endTime)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.sleep_session_meta,
                                            session.wakeDate,
                                            session.confidenceScore,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                val rowSegments = remember(session.timelineSegments) {
                                    SleepTimelineCodec.decode(session.timelineSegments)
                                }
                                SleepTimelineIndicator(
                                    totalMinutes = session.durationMinutes,
                                    interruptionMinutes = session.interruptionMinutes,
                                    segments = rowSegments,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = stringResource(R.string.sleep_session_details_cd),
                                tint = colors.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepDetailsScreen(
    onBack: () -> Unit,
    viewModel: SleepDetailsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current

    var showEditDialog by remember { mutableStateOf(false) }

    val session = uiState.session
    if (showEditDialog && session != null) {
        EditSleepTimesDialog(
            session = session,
            onDismiss = { showEditDialog = false },
            onSave = { newStart, newEnd ->
                viewModel.updateSleepTimes(newStart, newEnd)
                showEditDialog = false
            },
        )
    }

    DaylightScreenBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.sleep_details_title), style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.common_back),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = colors.textPrimary,
                        navigationIconContentColor = colors.textPrimary,
                    ),
                )
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .imePadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val session = uiState.session
                if (session == null) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.Bedtime,
                            title = stringResource(R.string.sleep_session_unavailable),
                            message = stringResource(R.string.sleep_session_unavailable_msg),
                        )
                    }
                } else {
                    val sessionZone = runCatching { ZoneId.of(session.zoneId) }
                        .getOrDefault(ZoneId.systemDefault())
                    val totalSpanMinutes = ((session.endTime - session.startTime).coerceAtLeast(0L) / 60_000L).toInt()
                    item {
                        DaylightHeroCard(accentColor = colors.sleepAccent) {
                            Text(
                                text = stringResource(R.string.sleep_details_disclaimer),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.sleepAccent,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = DaylightFormatters.formatDuration(session.durationMinutes),
                                style = MaterialTheme.typography.displayMedium,
                                color = colors.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${DaylightFormatters.formatTimestamp(session.startTime, sessionZone)} – ${DaylightFormatters.formatTimestamp(session.endTime, sessionZone)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                            if (session.interruptionMinutes > 0) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(
                                        R.string.sleep_window_span_summary,
                                        DaylightFormatters.formatDuration(totalSpanMinutes),
                                        DaylightFormatters.formatDuration(session.interruptionMinutes),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            SleepTimelineIndicator(
                                totalMinutes = session.durationMinutes,
                                interruptionMinutes = session.interruptionMinutes,
                                segments = uiState.timelineSegments,
                                barHeight = 10.dp,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = DaylightFormatters.formatTimeOnly(session.startTime, sessionZone),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted,
                                )
                                Text(
                                    text = DaylightFormatters.formatTimeOnly(session.endTime, sessionZone),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted,
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ConfidenceBadge(score = session.confidenceScore)
                                OutlinedButton(
                                    onClick = { showEditDialog = true },
                                    shape = RoundedCornerShape(50),
                                ) {
                                    Text(text = stringResource(R.string.sleep_edit_times))
                                }
                            }
                            if (session.isManuallyEdited) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.sleep_manually_adjusted),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.sleepAccent,
                                )
                            }
                        }
                    }

                    if (uiState.timelineSegments.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                DaylightSectionHeader(title = stringResource(R.string.sleep_timeline_title))
                                DaylightCard {
                                    SleepTimelineLegend()
                                    Spacer(modifier = Modifier.height(10.dp))
                                    DaylightDivider()
                                    Spacer(modifier = Modifier.height(8.dp))
                                    SleepTimelineList(
                                        segments = uiState.timelineSegments,
                                        zoneId = sessionZone,
                                    )
                                }
                            }
                        }
                    }

                    item {
                        DaylightGroupedSection {
                            DaylightKeyValueRow(
                                label = stringResource(R.string.sleep_interruptions),
                                supportingText = stringResource(
                                    R.string.sleep_interruptions_total,
                                    DaylightFormatters.formatDuration(session.interruptionMinutes),
                                ),
                                value = "${session.interruptionCount}",
                            )
                            DaylightDivider()
                            DaylightKeyValueRow(
                                label = stringResource(R.string.sleep_data_completeness),
                                supportingText = session.sessionType,
                                value = session.dataCompleteness,
                            )
                            DaylightFormatters.formatSleepBatterySummary(
                                startPercent = session.batteryLevelStart,
                                endPercent = session.batteryLevelEnd,
                                durationMinutes = totalSpanMinutes.coerceAtLeast(session.durationMinutes),
                            )?.let { battery ->
                                DaylightDivider()
                                DaylightKeyValueRow(
                                    label = stringResource(R.string.sleep_observed_battery),
                                    supportingText = battery.detailText,
                                    value = battery.primaryText,
                                )
                            }
                            uiState.lastPreSleepAppName?.let { appName ->
                                DaylightDivider()
                                DaylightKeyValueRow(
                                    label = stringResource(R.string.sleep_last_app_before_bed),
                                    value = appName,
                                )
                            }
                            session.morningPickupDelayMinutes?.let { delay ->
                                DaylightDivider()
                                val firstApp = uiState.firstPostWakeAppName
                                DaylightKeyValueRow(
                                    label = stringResource(R.string.sleep_morning_first_pickup),
                                    value = if (firstApp != null) {
                                        stringResource(R.string.sleep_pickup_delay_app, delay, firstApp)
                                    } else {
                                        stringResource(R.string.sleep_pickup_delay_only, delay)
                                    },
                                )
                            }
                            DaylightDivider()
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = stringResource(R.string.sleep_confidence_breakdown),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = session.confidenceBreakdown,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }

                    item {
                        DaylightCard {
                            Text(
                                text = stringResource(R.string.sleep_session_note),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = uiState.noteDraft,
                                onValueChange = viewModel::onNoteDraftChanged,
                                placeholder = { Text(stringResource(R.string.sleep_add_personal_note)) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.buttonPrimaryContainer,
                                    unfocusedBorderColor = colors.cardBorder,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary,
                                ),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = viewModel::addLinkedNote,
                                enabled = uiState.noteDraft.isNotBlank(),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.buttonPrimaryContainer,
                                    contentColor = colors.buttonPrimaryContent,
                                ),
                            ) {
                                Text(stringResource(R.string.common_save_note))
                            }
                            if (uiState.linkedNotes.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                DaylightDivider()
                                Spacer(modifier = Modifier.height(8.dp))
                                uiState.linkedNotes.forEach { note ->
                                    Text(
                                        text = note.content,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = { viewModel.deleteSession(onBack) },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.sheetSurface,
                                contentColor = colors.error,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.sleep_delete_record))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditSleepTimesDialog(
    session: SleepSessionEntity,
    onDismiss: () -> Unit,
    onSave: (Long, Long) -> Unit,
) {
    val colors = LocalDaylightColors.current
    val zone = remember(session.zoneId) {
        runCatching { ZoneId.of(session.zoneId) }.getOrDefault(ZoneId.systemDefault())
    }
    var editedStart by remember(session.id, session.startTime) {
        mutableLongStateOf(session.startTime)
    }
    var editedEnd by remember(session.id, session.endTime) {
        mutableLongStateOf(session.endTime)
    }
    val stepMs = 15L * 60_000L
    val fineMs = 5L * 60_000L
    val minSpanMs = 15L * 60_000L
    val maxSpanMs = 24L * 3_600_000L

    fun shiftStart(deltaMs: Long) {
        val candidate = editedStart + deltaMs
        val span = editedEnd - candidate
        if (span in minSpanMs..maxSpanMs) {
            editedStart = candidate
        }
    }

    fun shiftEnd(deltaMs: Long) {
        val candidate = editedEnd + deltaMs
        val span = candidate - editedStart
        if (span in minSpanMs..maxSpanMs) {
            editedEnd = candidate
        }
    }

    val spanMinutes = ((editedEnd - editedStart + 30_000L) / 60_000L).toInt().coerceAtLeast(1)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.sheetSurface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textPrimary,
        title = { Text(stringResource(R.string.sleep_edit_times_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.sleep_edit_bedtime),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = DaylightFormatters.formatTimestamp(editedStart, zone),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(onClick = { shiftStart(-stepMs) }) { Text("-15m") }
                        OutlinedButton(onClick = { shiftStart(-fineMs) }) { Text("-5m") }
                        OutlinedButton(onClick = { shiftStart(+fineMs) }) { Text("+5m") }
                        OutlinedButton(onClick = { shiftStart(+stepMs) }) { Text("+15m") }
                    }
                }
                DaylightDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.sleep_edit_wake_time),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = DaylightFormatters.formatTimestamp(editedEnd, zone),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(onClick = { shiftEnd(-stepMs) }) { Text("-15m") }
                        OutlinedButton(onClick = { shiftEnd(-fineMs) }) { Text("-5m") }
                        OutlinedButton(onClick = { shiftEnd(+fineMs) }) { Text("+5m") }
                        OutlinedButton(onClick = { shiftEnd(+stepMs) }) { Text("+15m") }
                    }
                }
                Text(
                    text = stringResource(
                        R.string.sleep_edit_duration_preview,
                        DaylightFormatters.formatDuration(spanMinutes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.sleepAccent,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(editedStart, editedEnd) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.buttonPrimaryContainer,
                    contentColor = colors.buttonPrimaryContent,
                ),
            ) {
                Text(stringResource(R.string.sleep_edit_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        },
    )
}
