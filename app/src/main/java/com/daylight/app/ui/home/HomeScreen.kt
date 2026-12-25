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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.domain.insights.InsightsEngine
import com.daylight.app.ui.components.AppIconBadge
import com.daylight.app.ui.components.CircularGaugeRing
import com.daylight.app.ui.components.DaylightCard
import com.daylight.app.ui.components.DaylightDivider
import com.daylight.app.ui.components.DaylightGroupedSection
import com.daylight.app.ui.components.DaylightHeroCard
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
                    text = "New local note",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Saved privately in your local database.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = uiState.noteTitleDraft,
                    onValueChange = viewModel::onNoteTitleChanged,
                    label = { Text("Title (optional)") },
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
                    label = { Text("Observation or routine note") },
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
                    Text("Save note", fontWeight = FontWeight.Medium)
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
                                contentDescription = "Settings",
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

            // Focal Frosted Hero Card 1: Last Night Sleep
            item {
                val sleep = uiState.latestPrimarySleep
                if (sleep == null) {
                    EmptyStateCard(
                        icon = Icons.Outlined.Bedtime,
                        title = "Last night sleep",
                        message = if (uiState.permissionState.hasUsageAccess) {
                            "No prolonged overnight inactivity window detected yet."
                        } else {
                            "Enable Usage Access so Daylight can estimate overnight inactivity locally."
                        },
                        actionLabel = "Open Sleep",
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
                                text = "Last night",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.sleepAccent,
                            )
                            uiState.sleepVsPreviousDeltaMinutes?.let { delta ->
                                val deltaLabel = when {
                                    delta > 0 -> "+${DaylightFormatters.formatDuration(delta)} vs previous"
                                    delta < 0 -> "-${DaylightFormatters.formatDuration(abs(delta))} vs previous"
                                    else -> "Same as previous"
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
                        SleepTimelineIndicator(
                            totalMinutes = sleep.durationMinutes,
                            interruptionMinutes = sleep.interruptionMinutes,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Bedtime ${DaylightFormatters.formatTimeOnly(sleep.startTime)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            Text(
                                text = "Wake ${DaylightFormatters.formatTimeOnly(sleep.endTime)}",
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
                            val confWord = when {
                                sleep.confidenceScore >= 80 -> "High"
                                sleep.confidenceScore >= 55 -> "Medium"
                                else -> "Low"
                            }
                            val batterySummary = DaylightFormatters.formatSleepBatterySummary(
                                sleep.batteryLevelStart,
                                sleep.batteryLevelEnd,
                                sleep.durationMinutes,
                            )
                            val confLabel = buildString {
                                append("Estimated sleep window ($confWord confidence, ${sleep.confidenceScore})")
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
                                contentDescription = "View sleep details",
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
                        title = "Screen time today",
                        message = if (uiState.permissionState.hasUsageAccess) {
                            "No screen-on events recorded for today yet."
                        } else {
                            "Enable Usage Access to track today's screen time locally."
                        },
                        actionLabel = "Open Usage",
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
                                    text = "Screen time today",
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
                                        delta < 0 -> "${abs(delta)}% lower vs yesterday"
                                        delta > 0 -> "+$delta% higher vs yesterday"
                                        else -> "Same as yesterday"
                                    }
                                    Text(
                                        text = deltaText,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = if (delta <= 0) colors.positiveAccent else colors.warning,
                                    )
                                } else if (goalMinutes != null) {
                                    Text(
                                        text = "Daily goal ${DaylightFormatters.formatDuration(goalMinutes)}",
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
                                centerPrimary = "$ringPct%",
                                centerSecondary = if (goalMinutes != null) "of goal" else "of avg",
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
                        Text("Sleep")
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
                        Text("Usage")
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
                        Text("Add note")
                    }
                }
            }

            // Crisp White Grouped Activity Sheet
            item {
                val usage = uiState.todayUsage
                val topApp = uiState.mostUsedApp
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DaylightSectionHeader(title = "Today's activity")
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
                                    text = "Most-used app",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = if (uiState.appsUsedCount > 0) {
                                        "${uiState.appsUsedCount} apps used today"
                                    } else {
                                        "Waiting for app activity"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = topApp?.let {
                                    "${it.second.displayName} (${DaylightFormatters.formatDuration(it.first.foregroundMinutes)})"
                                } ?: "No data",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (topApp != null) colors.textPrimary else colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        DaylightDivider()

                        DaylightKeyValueRow(
                            label = "Longest phone-free break",
                            supportingText = if (usage != null) "${usage.sessionCount} unlocks today" else null,
                            value = usage?.let { DaylightFormatters.formatDuration(it.phoneFreeMinutes) } ?: "No data",
                            valueColor = if (usage != null) colors.textPrimary else colors.textMuted,
                            leadingIcon = Icons.Outlined.Timer,
                        )

                        DaylightDivider()

                        DaylightKeyValueRow(
                            label = "First pickup",
                            supportingText = usage?.lastInteraction?.let {
                                "Last activity ${DaylightFormatters.formatTimeOnly(it)}"
                            },
                            value = usage?.firstInteraction?.let {
                                DaylightFormatters.formatTimeOnly(it)
                            } ?: "No data",
                            valueColor = if (usage?.firstInteraction != null) colors.textPrimary else colors.textMuted,
                            leadingIcon = Icons.Outlined.Schedule,
                        )

                        if (uiState.batterySnapshot.levelPercent != null) {
                            DaylightDivider()
                            val level = uiState.batterySnapshot.levelPercent!!
                            val chargingLabel = when (uiState.batterySnapshot.isCharging) {
                                true -> "Charging"
                                false -> "Discharging"
                                null -> null
                            }
                            DaylightKeyValueRow(
                                label = "Battery",
                                supportingText = chargingLabel,
                                value = "$level%",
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
                                    text = "Daily insight",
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
                            text = "Notes",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = viewModel::openNoteSheet) {
                                Text("Add note", color = colors.textPrimary)
                            }
                            TextButton(onClick = onOpenNotesManagement) {
                                Text("View all", color = colors.textSecondary)
                            }
                        }
                    }

                    DaylightGroupedSection {
                        if (uiState.recentNotes.isEmpty()) {
                            Text(
                                text = "No notes saved yet. Record sleep observations or routine changes locally.",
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
