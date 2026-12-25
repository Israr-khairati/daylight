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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.domain.sleep.SleepSessionType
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
import com.daylight.app.ui.theme.LocalDaylightColors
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
                        text = "Sleep",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Estimated from phone inactivity, not medical sleep.",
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
                        title = "No sleep sessions recorded",
                        message = "Prolonged inactivity windows (3h to 14h) appear once screen events are processed.",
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
                                        text = "Latest sleep window",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.sleepAccent,
                                    )
                                    stats.lastVsPreviousDeltaMinutes?.let { delta ->
                                        val label = when {
                                            delta > 0 -> "+${DaylightFormatters.formatDuration(delta)}"
                                            delta < 0 -> "-${DaylightFormatters.formatDuration(abs(delta))}"
                                            else -> "Same"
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
                                    centerPrimary = "$pct%",
                                    centerSecondary = "of goal",
                                    size = 78.dp,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        SleepTimelineIndicator(
                            totalMinutes = latest.durationMinutes,
                            interruptionMinutes = latest.interruptionMinutes,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val confLabel = when {
                                latest.confidenceScore >= 80 -> "High"
                                latest.confidenceScore >= 55 -> "Medium"
                                else -> "Low"
                            }
                            Text(
                                text = "Confidence: $confLabel (${latest.confidenceScore})",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            Text(
                                text = if (latest.interruptionCount > 0) {
                                    "${latest.interruptionCount} brief wake (${latest.interruptionMinutes}m)"
                                } else {
                                    "Uninterrupted"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            DaylightFormatters.formatSleepBatterySummary(
                                latest.batteryLevelStart,
                                latest.batteryLevelEnd,
                                latest.durationMinutes,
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
                                text = "Last 7 nights",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            if (sleepGoal != null) {
                                Text(
                                    text = "Goal ${DaylightFormatters.formatDuration(sleepGoal)}",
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
                    Column(
                        modifier = Modifier.padding(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DaylightSectionHeader(title = "Schedule & averages")
                        DaylightGroupedSection {
                            DaylightKeyValueRow(
                                label = "7-day average",
                                value = stats.averageDurationMinutes?.let {
                                    DaylightFormatters.formatDuration(it)
                                } ?: "Need 2+ nights",
                                valueColor = if (stats.averageDurationMinutes != null) colors.textPrimary else colors.textMuted,
                            )
                            DaylightDivider()
                            DaylightKeyValueRow(
                                label = "Sleep goal",
                                value = sleepGoal?.let { DaylightFormatters.formatDuration(it) } ?: "Not set",
                                valueColor = if (sleepGoal != null) colors.textPrimary else colors.textMuted,
                            )
                            DaylightDivider()
                            DaylightKeyValueRow(
                                label = "Bedtime consistency",
                                supportingText = stats.averageBedtimeMinutes?.let {
                                    "Average ${DaylightFormatters.formatMinutesFromMidnight(it)}"
                                } ?: "Needs 3+ primary nights",
                                value = stats.bedtimeConsistencyLabel ?: "Insufficient data",
                                valueColor = if (stats.bedtimeConsistencyLabel != null) colors.textPrimary else colors.textMuted,
                            )
                            DaylightDivider()
                            DaylightKeyValueRow(
                                label = "Wake-up consistency",
                                supportingText = stats.averageWakeMinutes?.let {
                                    "Average ${DaylightFormatters.formatMinutesFromMidnight(it)}"
                                } ?: "Needs 3+ primary nights",
                                value = stats.wakeConsistencyLabel ?: "Insufficient data",
                                valueColor = if (stats.wakeConsistencyLabel != null) colors.textPrimary else colors.textMuted,
                            )
                        }
                    }
                }

                item {
                    DaylightSectionHeader(
                        title = "Recorded sessions",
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
                                        text = if (isNap) "Daytime nap" else "Primary sleep",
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
                                        text = "${session.wakeDate}, conf. ${session.confidenceScore}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                SleepTimelineIndicator(
                                    totalMinutes = session.durationMinutes,
                                    interruptionMinutes = session.interruptionMinutes,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = "Session details",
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

    DaylightScreenBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Sleep window details", style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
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
                            title = "Session unavailable",
                            message = "This sleep record could not be found or was deleted locally.",
                        )
                    }
                } else {
                    item {
                        DaylightHeroCard(accentColor = colors.sleepAccent) {
                            Text(
                                text = "Estimated sleep window based on phone activity",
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
                                text = "${DaylightFormatters.formatTimestamp(session.startTime)} – ${DaylightFormatters.formatTimestamp(session.endTime)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            SleepTimelineIndicator(
                                totalMinutes = session.durationMinutes,
                                interruptionMinutes = session.interruptionMinutes,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            ConfidenceBadge(score = session.confidenceScore)
                        }
                    }

                    item {
                        DaylightGroupedSection {
                            DaylightKeyValueRow(
                                label = "Interruptions",
                                supportingText = "${session.interruptionMinutes}m total",
                                value = "${session.interruptionCount}",
                            )
                            DaylightDivider()
                            DaylightKeyValueRow(
                                label = "Data completeness",
                                supportingText = session.sessionType,
                                value = session.dataCompleteness,
                            )
                            DaylightFormatters.formatSleepBatterySummary(
                                startPercent = session.batteryLevelStart,
                                endPercent = session.batteryLevelEnd,
                                durationMinutes = session.durationMinutes,
                            )?.let { battery ->
                                DaylightDivider()
                                DaylightKeyValueRow(
                                    label = "Observed battery",
                                    supportingText = battery.detailText,
                                    value = battery.primaryText,
                                )
                            }
                            DaylightDivider()
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = "Confidence breakdown",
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
                                text = "Session note",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = uiState.noteDraft,
                                onValueChange = viewModel::onNoteDraftChanged,
                                placeholder = { Text("Add a personal note") },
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
                                Text("Save note")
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
                            Text("Delete sleep record")
                        }
                    }
                }
            }
        }
    }
}
