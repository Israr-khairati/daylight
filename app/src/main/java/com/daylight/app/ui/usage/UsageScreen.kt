package com.daylight.app.ui.usage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.ui.components.AppIconBadge
import com.daylight.app.ui.components.ApplicationUsageRow
import com.daylight.app.ui.components.DailyTrendBarChart
import com.daylight.app.ui.components.DaylightCard
import com.daylight.app.ui.components.DaylightDivider
import com.daylight.app.ui.components.DaylightGroupedSection
import com.daylight.app.ui.components.DaylightHeroCard
import com.daylight.app.ui.components.DaylightKeyValueRow
import com.daylight.app.ui.components.DaylightScreenBackground
import com.daylight.app.ui.components.DaylightSectionHeader
import com.daylight.app.ui.components.DaylightVirtualizedGroupRow
import com.daylight.app.ui.components.EmptyStateCard
import com.daylight.app.ui.components.HourlyUsageBarChart
import com.daylight.app.ui.components.PermissionExplanationCard
import com.daylight.app.ui.components.ProportionalAppBreakdownBar
import com.daylight.app.ui.theme.LocalDaylightColors
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UsageScreen(
    onOpenAppDetails: (String) -> Unit,
    viewModel: UsageViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current
    val context = LocalContext.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val today = uiState.referenceToday

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissionAndSync(force = false)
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Screen time",
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Daily usage and launcher-visible apps",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                    Surface(
                        onClick = { if (!uiState.isRefreshing) viewModel.refreshPermissionAndSync(force = true) },
                        shape = CircleShape,
                        color = colors.sheetSurface,
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh usage",
                                tint = if (uiState.isRefreshing) colors.textMuted else colors.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (!uiState.hasUsageAccess) {
                item {
                    PermissionExplanationCard(
                        hasUsageAccess = false,
                        onOpenUsageSettings = { context.startActivity(viewModel.usageAccessIntent()) },
                        onOpenAppInfo = { context.startActivity(viewModel.appDetailsIntent()) },
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }
            }

            if (uiState.availableHistory.isNotEmpty()) {
                item {
                    LazyRow(
                        modifier = Modifier.padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(uiState.availableHistory, key = { it.date }) { day ->
                            val selected = uiState.selectedDate == day.date
                            Surface(
                                onClick = { viewModel.selectDate(day.date) },
                                shape = RoundedCornerShape(50),
                                color = if (selected) colors.buttonPrimaryContainer else colors.sheetSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) colors.buttonPrimaryContainer else colors.cardBorder,
                                ),
                            ) {
                                Text(
                                    text = DaylightFormatters.formatShortDateLabel(day.date, today),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                    ),
                                    color = if (selected) colors.buttonPrimaryContent else colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                val selected = uiState.selectedDayUsage
                val delta = uiState.previousDayDeltaPercent
                val dateLabel = DaylightFormatters.formatShortDateLabel(uiState.selectedDate, today)
                DaylightHeroCard(
                    accentColor = colors.primaryAccent,
                    modifier = Modifier.padding(bottom = 16.dp),
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.primaryAccent,
                        )
                        if (delta != null) {
                            val deltaLabel = when {
                                delta < 0 -> "${abs(delta)}% lower vs previous"
                                delta > 0 -> "+$delta% vs previous"
                                else -> "Same as previous"
                            }
                            Text(
                                text = deltaLabel,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = if (delta <= 0) colors.positiveAccent else colors.warning,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = selected?.let { DaylightFormatters.formatDuration(it.screenOnMinutes) } ?: "No data",
                        style = MaterialTheme.typography.displayMedium,
                        color = colors.textPrimary,
                    )
                    if (selected != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${selected.sessionCount} unlocks, longest break ${DaylightFormatters.formatDuration(selected.phoneFreeMinutes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }

                    if (uiState.appUsages.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        ProportionalAppBreakdownBar(
                            segments = uiState.appUsages.take(4).map {
                                it.metadata.displayName to it.entity.foregroundMinutes
                            },
                        )
                    }
                }
            }

            item {
                val selected = uiState.selectedDayUsage
                DaylightGroupedSection(modifier = Modifier.padding(bottom = 16.dp)) {
                    DaylightKeyValueRow(
                        label = "Night usage (11 PM to 6 AM)",
                        value = if (selected != null) DaylightFormatters.formatDuration(uiState.nightTimeMinutes) else "No data",
                        valueColor = if (selected != null) colors.textPrimary else colors.textMuted,
                    )
                    DaylightDivider()
                    DaylightKeyValueRow(
                        label = "7-day daily average",
                        supportingText = if (uiState.weeklyAverageMinutes == null) "Needs 2+ days of history" else null,
                        value = uiState.weeklyAverageMinutes?.let {
                            DaylightFormatters.formatDuration(it)
                        } ?: "Insufficient data",
                        valueColor = if (uiState.weeklyAverageMinutes != null) colors.textPrimary else colors.textMuted,
                    )
                    DaylightDivider()
                    DaylightKeyValueRow(
                        label = "30-day total",
                        value = uiState.monthlyTotalMinutes?.let {
                            DaylightFormatters.formatDuration(it)
                        } ?: "No data",
                        valueColor = if (uiState.monthlyTotalMinutes != null) colors.textPrimary else colors.textMuted,
                    )
                }
            }

            if (uiState.hourlyUsages.isNotEmpty()) {
                item {
                    DaylightCard(modifier = Modifier.padding(bottom = 16.dp)) {
                        Text(
                            text = "Hourly activity",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Tap any hour to inspect duration and unlocks",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        HourlyUsageBarChart(hourlyUsages = uiState.hourlyUsages)
                    }
                }
            }

            if (uiState.availableHistory.size >= 2) {
                item {
                    val recentReversed = uiState.availableHistory.take(7).reversed()
                    DaylightCard(modifier = Modifier.padding(bottom = 16.dp)) {
                        Text(
                            text = "Recent daily history",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        DailyTrendBarChart(
                            entries = recentReversed.map { it.date to it.screenOnMinutes },
                        )
                    }
                }
            }

            item {
                DaylightSectionHeader(
                    title = "Applications",
                    subtitle = "Foreground duration per app is tracked separately from total screen-on time.",
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }

            if (uiState.appUsages.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Apps,
                        title = "No application usage",
                        message = if (uiState.hasUsageAccess) {
                            val selectedLabel = DaylightFormatters.formatShortDateLabel(uiState.selectedDate, today)
                            "No user-facing app usage recorded for $selectedLabel."
                        } else {
                            "Enable Usage Access so Daylight can retrieve local app durations."
                        },
                    )
                }
            } else {
                itemsIndexed(
                    items = uiState.appUsages,
                    key = { _, item -> item.entity.packageName },
                ) { idx, item ->
                    DaylightVirtualizedGroupRow(
                        index = idx,
                        totalCount = uiState.appUsages.size,
                    ) {
                        ApplicationUsageRow(
                            displayName = item.metadata.displayName,
                            packageName = item.entity.packageName,
                            icon = item.metadata.icon,
                            foregroundMinutes = item.entity.foregroundMinutes,
                            percentageOfRecordedApps = item.percentageOfApps,
                            onClick = { onOpenAppDetails(item.entity.packageName) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailsScreen(
    onBack: () -> Unit,
    viewModel: AppDetailsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current
    val today = uiState.referenceToday

    LifecycleResumeEffect(Unit) {
        viewModel.refreshDate()
        onPauseOrDispose { }
    }

    DaylightScreenBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = uiState.metadata.displayName.ifBlank { "Application details" },
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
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
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.Top,
            ) {
                item {
                    DaylightHeroCard(
                        accentColor = colors.primaryAccent,
                        modifier = Modifier.padding(bottom = 16.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIconBadge(
                                icon = uiState.metadata.icon,
                                displayName = uiState.metadata.displayName,
                                packageName = uiState.packageName,
                                size = 48.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.metadata.displayName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.textPrimary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = uiState.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                item {
                    DaylightGroupedSection(modifier = Modifier.padding(bottom = 16.dp)) {
                        DaylightKeyValueRow(
                            label = "Today",
                            value = DaylightFormatters.formatDuration(uiState.todayMinutes),
                        )
                        DaylightDivider()
                        DaylightKeyValueRow(
                            label = "7-day total",
                            value = DaylightFormatters.formatDuration(uiState.weeklyMinutes),
                        )
                        DaylightDivider()
                        DaylightKeyValueRow(
                            label = "30-day total",
                            value = DaylightFormatters.formatDuration(uiState.monthlyMinutes),
                        )
                        DaylightDivider()
                        DaylightKeyValueRow(
                            label = "Active days recorded",
                            value = "${uiState.activeDaysCount}d",
                        )
                    }
                }

                if (uiState.dailyHistory.size >= 2) {
                    item {
                        val trend = uiState.dailyHistory.take(7).reversed()
                        DaylightCard(modifier = Modifier.padding(bottom = 16.dp)) {
                            Text(
                                text = "Recent usage trend",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            DailyTrendBarChart(
                                entries = trend.map { it.date to it.foregroundMinutes },
                            )
                        }
                    }
                }

                if (uiState.dailyHistory.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.Apps,
                            title = "No historical app usage",
                            message = "More daily records are needed before trends can be displayed.",
                        )
                    }
                } else {
                    item {
                        DaylightSectionHeader(
                            title = "Daily log",
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    itemsIndexed(
                        items = uiState.dailyHistory,
                        key = { _, row -> row.date },
                    ) { idx, row ->
                        DaylightVirtualizedGroupRow(
                            index = idx,
                            totalCount = uiState.dailyHistory.size,
                        ) {
                            DaylightKeyValueRow(
                                label = DaylightFormatters.formatShortDateLabel(row.date, today),
                                supportingText = row.date,
                                value = DaylightFormatters.formatDuration(row.foregroundMinutes),
                                valueColor = colors.textPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}
