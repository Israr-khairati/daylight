package com.daylight.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daylight.app.R
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.domain.insights.InsightsEngine
import com.daylight.app.domain.sleep.SleepTimelineCodec
import com.daylight.app.ui.components.AppIconBadge
import com.daylight.app.ui.components.CircularGaugeRing
import com.daylight.app.ui.components.DaylightCard
import com.daylight.app.ui.components.DaylightDivider
import com.daylight.app.ui.components.DaylightGroupedSection
import com.daylight.app.ui.components.DaylightHeroCard
import com.daylight.app.ui.components.DaylightPill
import com.daylight.app.ui.components.DaylightKeyValueRow
import com.daylight.app.ui.components.DaylightScreenBackground
import com.daylight.app.ui.components.DaylightSectionHeader
import com.daylight.app.ui.components.EmptyStateCard
import com.daylight.app.ui.components.PermissionExplanationCard
import com.daylight.app.ui.components.ProportionalAppBreakdownBar
import com.daylight.app.ui.components.SleepTimelineIndicator
import com.daylight.app.ui.theme.LocalDaylightColors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenSleepDetails: (Long) -> Unit,
    onOpenNotesManagement: () -> Unit,
    onOpenUsage: () -> Unit = {},
    onOpenSleep: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = LocalDaylightColors.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    LifecycleResumeEffect(Unit) {
        viewModel.refreshSystemStatusAndSync()
        onPauseOrDispose { }
    }

    if (uiState.isNoteSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = viewModel::closeNoteSheet,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.sheetSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_note_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.home_note_sheet_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = uiState.noteTitleDraft,
                    onValueChange = viewModel::onNoteTitleChanged,
                    label = { Text(stringResource(R.string.common_note_title_label)) },
                    singleLine = true,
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
                OutlinedTextField(
                    value = uiState.noteDraft,
                    onValueChange = viewModel::onNoteDraftChanged,
                    label = { Text(stringResource(R.string.common_note_content_label)) },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.buttonPrimaryContainer,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = viewModel::saveQuickNote,
                    enabled = uiState.noteDraft.isNotBlank(),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.buttonPrimaryContainer,
                        contentColor = colors.buttonPrimaryContent,
                    ),
                ) {
                    Text(stringResource(R.string.common_save_note), fontWeight = FontWeight.Medium)
                }
            }
        }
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Airy Zenvest-inspired Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.formattedDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = uiState.greeting,
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary,
                        )
                    }
                    Surface(
                        onClick = onOpenSettings,
                        shape = CircleShape,
                        color = colors.sheetSurface,
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.home_settings_cd),
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (!uiState.permissionState.hasUsageAccess) {
                item {
                    PermissionExplanationCard(
                        hasUsageAccess = false,
                        onOpenUsageSettings = { context.startActivity(viewModel.usageAccessIntent()) },
                        onOpenAppInfo = { context.startActivity(viewModel.appDetailsIntent()) },
                    )
                }
            }

            if (uiState.goalStreaks.screenGoalStreakDays > 0 || uiState.goalStreaks.sleepGoalStreakNights > 0) {
                item {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (uiState.goalStreaks.screenGoalStreakDays > 0) {
                            DaylightPill(
                                text = pluralStringResource(
                                    R.plurals.streaks_screen_goal_days,
                                    uiState.goalStreaks.screenGoalStreakDays,
                                    uiState.goalStreaks.screenGoalStreakDays,
                                ),
                                tint = colors.primaryAccent,
                            )
                        }
                        if (uiState.goalStreaks.sleepGoalStreakNights > 0) {
                            DaylightPill(
                                text = pluralStringResource(
                                    R.plurals.streaks_sleep_goal_nights,
                                    uiState.goalStreaks.sleepGoalStreakNights,
                                    uiState.goalStreaks.sleepGoalStreakNights,
                                ),
                                tint = colors.sleepAccent,
                            )
                        }
                    }
                }
            }

            // Focal Frosted Hero Card 1: Last Night Sleep
            item {
                val sleep = uiState.latestPrimarySleep
                if (sleep == null) {
                    EmptyStateCard(
                        icon = Icons.Outlined.Bedtime,
                        title = stringResource(R.string.home_sleep_empty_title),
                        message = stringResource(
                            if (uiState.permissionState.hasUsageAccess) {
                                R.string.home_sleep_empty_granted
                            } else {
                                R.string.home_sleep_empty_missing
                            },
                        ),
                        actionLabel = stringResource(R.string.home_open_sleep),
                        onActionClick = onOpenSleep,
                    )
                } else {
                    DaylightHeroCard(
                        accentColor = colors.sleepAccent,
                        onClick = { onOpenSleepDetails(sleep.id) },
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.home_last_night),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.sleepAccent,
                            )
                            uiState.sleepVsPreviousDeltaMinutes?.let { delta ->
                                val deltaLabel = when {
                                    delta > 0 -> stringResource(
                                        R.string.home_delta_plus_previous,
                                        DaylightFormatters.formatDuration(delta),
                                    )
                                    delta < 0 -> stringResource(
                                        R.string.home_delta_minus_previous,
                                        DaylightFormatters.formatDuration(abs(delta)),
                                    )
                                    else -> stringResource(R.string.common_same_as_previous)
                                }
                                Text(
                                    text = deltaLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = if (delta >= 0) colors.positiveAccent else colors.warning,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = DaylightFormatters.formatDuration(sleep.durationMinutes),
                            style = MaterialTheme.typography.displayMedium,
                            color = colors.textPrimary,
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        val sleepSegments = remember(sleep.timelineSegments) {
                            SleepTimelineCodec.decode(sleep.timelineSegments)
                        }
                        SleepTimelineIndicator(
                            totalMinutes = sleep.durationMinutes,
                            interruptionMinutes = sleep.interruptionMinutes,
                            segments = sleepSegments,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.home_bedtime_label,
                                    DaylightFormatters.formatTimeOnly(sleep.startTime),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            Text(
                                text = stringResource(
                                    R.string.home_wake_label,
                                    DaylightFormatters.formatTimeOnly(sleep.endTime),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        DaylightDivider()
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val confWord = stringResource(
                                when {
                                    sleep.confidenceScore >= 80 -> R.string.common_confidence_high
                                    sleep.confidenceScore >= 55 -> R.string.common_confidence_medium
                                    else -> R.string.common_confidence_low
                                },
                            )
                            val spanMinutes = ((sleep.endTime - sleep.startTime).coerceAtLeast(0L) / 60_000L).toInt()
                            val batterySummary = DaylightFormatters.formatSleepBatterySummary(
                                sleep.batteryLevelStart,
                                sleep.batteryLevelEnd,
                                spanMinutes.coerceAtLeast(sleep.durationMinutes),
                            )
                            val awakeBadge = if (sleep.interruptionMinutes > 0) {
                                stringResource(
                                    R.string.home_sleep_awake_badge,
                                    DaylightFormatters.formatDuration(sleep.interruptionMinutes),
                                )
                            } else {
                                null
                            }
                            val confSummaryBase = stringResource(
                                R.string.home_sleep_confidence_summary,
                                confWord,
                                sleep.confidenceScore,
                            )
                            val confLabel = buildString {
                                append(confSummaryBase)
                                awakeBadge?.let {
                                    append(" · ")
                                    append(it)
                                }
                                batterySummary?.compactBadgeText?.let {
                                    append(" · ")
                                    append(it)
                                }
                            }
                            Text(
                                text = confLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = stringResource(R.string.home_view_sleep_details_cd),
                                tint = colors.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Focal Frosted Hero Card 2: Screen Time Today
            item {
                val usage = uiState.todayUsage
                val goalMinutes = uiState.preferences.dailyScreenTimeGoalMinutes
                if (usage == null) {
                    EmptyStateCard(
                        icon = Icons.Outlined.PhoneAndroid,
                        title = stringResource(R.string.home_screen_time_today),
                        message = stringResource(
                            if (uiState.permissionState.hasUsageAccess) {
                                R.string.home_screen_time_empty_granted
                            } else {
                                R.string.home_screen_time_empty_missing
                            },
                        ),
                        actionLabel = stringResource(R.string.home_open_usage),
                        onActionClick = onOpenUsage,
                    )
                } else {
                    DaylightHeroCard(
                        accentColor = colors.primaryAccent,
                        onClick = onOpenUsage,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.home_screen_time_today),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.primaryAccent,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = DaylightFormatters.formatDuration(usage.screenOnMinutes),
                                    style = MaterialTheme.typography.displayMedium,
                                    color = colors.textPrimary,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val delta = uiState.vsYesterdayPercent
                                if (delta != null) {
                                    val deltaText = when {
                                        delta < 0 -> stringResource(R.string.home_delta_lower_yesterday, abs(delta))
                                        delta > 0 -> stringResource(R.string.home_delta_higher_yesterday, delta)
                                        else -> stringResource(R.string.home_delta_same_yesterday)
                                    }
                                    Text(
                                        text = deltaText,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = if (delta <= 0) colors.positiveAccent else colors.warning,
                                    )
                                } else if (goalMinutes != null) {
                                    Text(
                                        text = stringResource(
                                            R.string.home_daily_goal_value,
                                            DaylightFormatters.formatDuration(goalMinutes),
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            val ringTarget = goalMinutes ?: uiState.weeklyAverageMinutes ?: 240
                            val ringProgress = usage.screenOnMinutes.toFloat() / ringTarget.coerceAtLeast(1).toFloat()
                            val ringPct = (ringProgress * 100f).toInt().coerceAtLeast(0)
                            val ringTint = when {
                                goalMinutes != null && usage.screenOnMinutes > goalMinutes -> colors.warning
                                colors.isDark -> colors.primaryAccent
                                else -> colors.buttonPrimaryContainer
                            }
                            CircularGaugeRing(
                                progress = ringProgress,
                                accentColor = ringTint,
                                centerPrimary = stringResource(R.string.common_percent_value, ringPct),
                                centerSecondary = stringResource(
                                    if (goalMinutes != null) R.string.common_percent_of_goal else R.string.home_of_avg,
                                ),
                            )
                        }

                        if (uiState.topAppsToday.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            val segments = uiState.topAppsToday.take(3).map { (entity, meta) ->
                                meta.displayName to entity.foregroundMinutes
                            }
                            ProportionalAppBreakdownBar(segments = segments)
                        }
                    }
                }
            }

            // Zenvest-style Capsule Action Strip (Sleep / Usage / + Note)
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenSleep,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.cardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.sheetSurface,
                            contentColor = colors.textPrimary,
                        ),
                    ) {
                        Icon(Icons.Outlined.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.nav_sleep))
                    }
                    OutlinedButton(
                        onClick = onOpenUsage,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.cardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.sheetSurface,
                            contentColor = colors.textPrimary,
                        ),
                    ) {
                        Icon(Icons.Outlined.BarChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.nav_usage))
                    }
                    Button(
                        onClick = viewModel::openNoteSheet,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.buttonPrimaryContainer,
                            contentColor = colors.buttonPrimaryContent,
                        ),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.home_add_note))
                    }
                }
            }

            // Crisp White Grouped Activity Sheet
            item {
                val usage = uiState.todayUsage
                val topApp = uiState.mostUsedApp
                val noDataLabel = stringResource(R.string.common_no_data)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DaylightSectionHeader(title = stringResource(R.string.home_todays_activity))
                    DaylightGroupedSection {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .clickable(onClick = onOpenUsage)
                                .padding(horizontal = 18.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (topApp != null) {
                                AppIconBadge(
                                    icon = topApp.second.icon,
                                    displayName = topApp.second.displayName,
                                    packageName = topApp.first.packageName,
                                    size = 34.dp,
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.cardElevated.copy(alpha = if (colors.isDark) 0.8f else 0.7f),
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhoneAndroid,
                                            contentDescription = null,
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.home_most_used_app),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = if (uiState.appsUsedCount > 0) {
                                        pluralStringResource(
                                            R.plurals.home_apps_used_today,
                                            uiState.appsUsedCount,
                                            uiState.appsUsedCount,
                                        )
                                    } else {
                                        stringResource(R.string.home_waiting_app_activity)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = topApp?.let {
                                    stringResource(
                                        R.string.home_app_duration_format,
                                        it.second.displayName,
                                        DaylightFormatters.formatDuration(it.first.foregroundMinutes),
                                    )
                                } ?: noDataLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (topApp != null) colors.textPrimary else colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        DaylightDivider()

                        DaylightKeyValueRow(
                            label = stringResource(R.string.home_longest_break),
                            supportingText = if (usage != null) {
                                pluralStringResource(
                                    R.plurals.home_unlocks_today,
                                    usage.sessionCount,
                                    usage.sessionCount,
                                )
                            } else {
                                null
                            },
                            value = usage?.let { DaylightFormatters.formatDuration(it.phoneFreeMinutes) } ?: noDataLabel,
                            valueColor = if (usage != null) colors.textPrimary else colors.textMuted,
                            leadingIcon = Icons.Outlined.Timer,
                        )

                        DaylightDivider()

                        DaylightKeyValueRow(
                            label = stringResource(R.string.home_first_pickup),
                            supportingText = usage?.lastInteraction?.let {
                                stringResource(R.string.home_last_activity, DaylightFormatters.formatTimeOnly(it))
                            },
                            value = usage?.firstInteraction?.let {
                                DaylightFormatters.formatTimeOnly(it)
                            } ?: noDataLabel,
                            valueColor = if (usage?.firstInteraction != null) colors.textPrimary else colors.textMuted,
                            leadingIcon = Icons.Outlined.Schedule,
                        )

                        if (uiState.batterySnapshot.levelPercent != null) {
                            DaylightDivider()
                            val level = uiState.batterySnapshot.levelPercent!!
                            val chargingLabel = when (uiState.batterySnapshot.isCharging) {
                                true -> stringResource(R.string.common_charging)
                                false -> stringResource(R.string.common_discharging)
                                null -> null
                            }
                            DaylightKeyValueRow(
                                label = stringResource(R.string.home_battery),
                                supportingText = chargingLabel,
                                value = stringResource(R.string.common_percent_value, level),
                                leadingIcon = if (uiState.batterySnapshot.isCharging == true) {
                                    Icons.Outlined.BatteryChargingFull
                                } else {
                                    Icons.Outlined.BatteryStd
                                },
                            )
                        }

                        DaylightDivider()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.cardElevated.copy(alpha = if (colors.isDark) 0.8f else 0.7f),
                                modifier = Modifier.size(34.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Insights,
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.home_daily_insight),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = uiState.dailyInsightText ?: InsightsEngine.INSUFFICIENT_DATA_MESSAGE,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (uiState.dailyInsightText != null) colors.textPrimary else colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }

            // Local Notes White Sheet Section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.home_notes_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = viewModel::openNoteSheet) {
                                Text(stringResource(R.string.home_add_note), color = colors.textPrimary)
                            }
                            TextButton(onClick = onOpenNotesManagement) {
                                Text(stringResource(R.string.home_view_all), color = colors.textSecondary)
                            }
                        }
                    }

                    DaylightGroupedSection {
                        if (uiState.recentNotes.isEmpty()) {
                            Text(
                                text = stringResource(R.string.home_notes_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(18.dp),
                            )
                        } else {
                            val notesToShow = uiState.recentNotes.take(2)
                            notesToShow.forEachIndexed { idx, note ->
                                if (idx > 0) DaylightDivider()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onOpenNotesManagement)
                                        .padding(horizontal = 18.dp, vertical = 13.dp),
                                ) {
                                    Text(
                                        text = note.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = note.content,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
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
