package com.daylight.app.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daylight.app.BuildConfig
import com.daylight.app.core.preferences.ThemeMode
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.ui.components.DaylightCard
import com.daylight.app.ui.components.DaylightDivider
import com.daylight.app.ui.components.DaylightGroupedSection
import com.daylight.app.ui.components.EmptyStateCard
import com.daylight.app.ui.theme.LocalDaylightColors

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenPreferences: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onReplayOnboarding: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current
    val context = LocalContext.current

    SettingsScaffold(title = "Settings", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                DaylightGroupedSection {
                    SettingsListRow(
                        icon = Icons.Outlined.Flag,
                        title = "Goals",
                        subtitle = "Daily screen-time and sleep schedule goals",
                        onClick = onOpenGoals,
                    )
                    DaylightDivider()
                    SettingsListRow(
                        icon = Icons.Outlined.Palette,
                        title = "Preferences",
                        subtitle = "${uiState.preferences.themeMode.displayName}, ${uiState.preferences.rawEventRetentionDays}d retention",
                        onClick = onOpenPreferences,
                    )
                    DaylightDivider()
                    SettingsListRow(
                        icon = Icons.Outlined.Notifications,
                        title = "Notifications",
                        subtitle = if (uiState.preferences.notificationsEnabled) "Local reminders enabled" else "Local reminders disabled",
                        onClick = onOpenNotifications,
                    )
                    DaylightDivider()
                    SettingsListRow(
                        icon = Icons.Outlined.EditNote,
                        title = "Local notes",
                        subtitle = "${uiState.notes.size} saved locally",
                        onClick = onOpenNotes,
                    )
                    DaylightDivider()
                    SettingsListRow(
                        icon = Icons.Outlined.Security,
                        title = "Privacy & data management",
                        subtitle = "Permissions, local export, and deletion",
                        onClick = onOpenPrivacy,
                    )
                    DaylightDivider()
                    SettingsListRow(
                        icon = Icons.Outlined.BugReport,
                        title = "Diagnostics",
                        subtitle = "Permission, battery, and reconciliation status",
                        onClick = onOpenDiagnostics,
                    )
                    DaylightDivider()
                    SettingsListRow(
                        icon = Icons.Outlined.SystemUpdate,
                        title = "Updates & releases",
                        subtitle = "v${BuildConfig.VERSION_NAME} (app stays offline, opens browser / Obtainium)",
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/Israr-khairati/daylight/releases/latest"),
                                    ),
                                )
                            }
                        },
                    )
                }
            }

            item {
                OutlinedButton(
                    onClick = onReplayOnboarding,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.cardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.sheetSurface,
                        contentColor = colors.textPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Review onboarding & permissions", color = colors.textPrimary)
                }
            }
        }
    }
}

@Composable
fun GoalsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current
    val screenGoal = uiState.preferences.dailyScreenTimeGoalMinutes
    val sleepGoal = uiState.preferences.preferredSleepGoalMinutes

    SettingsScaffold(title = "Goals", onBack = onBack) { padding ->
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
                        text = "Daily screen-time goal (optional)",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = screenGoal?.let { DaylightFormatters.formatDuration(it) } ?: "Not set",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.primaryAccent,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    DaylightChipFlowRow {
                        listOf(null to "Off", 180 to "3h", 240 to "4h", 300 to "5h").forEach { (mins, label) ->
                            FilterChip(
                                selected = screenGoal == mins,
                                onClick = { viewModel.setDailyScreenGoal(mins) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            item {
                DaylightCard {
                    Text(
                        text = "Preferred sleep duration goal (optional)",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = sleepGoal?.let { DaylightFormatters.formatDuration(it) } ?: "Not set",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.sleepAccent,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    DaylightChipFlowRow {
                        listOf(null to "Off", 420 to "7h", 480 to "8h", 540 to "9h").forEach { (mins, label) ->
                            FilterChip(
                                selected = sleepGoal == mins,
                                onClick = { viewModel.setPreferredSleepGoal(mins) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            item {
                val bedtime = uiState.preferences.preferredBedtimeMinutes
                val wake = uiState.preferences.preferredWakeTimeMinutes
                DaylightCard {
                    Text(
                        text = "Preferred sleep window (optional)",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (bedtime != null && wake != null) {
                            "${DaylightFormatters.formatMinutesFromMidnight(bedtime)} – ${DaylightFormatters.formatMinutesFromMidnight(wake)}"
                        } else {
                            "Not configured (automatic detection works without a preset window)"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    DaylightChipFlowRow {
                        FilterChip(
                            selected = bedtime == null && wake == null,
                            onClick = { viewModel.setPreferredSleepWindow(null, null) },
                            label = { Text("Unset") },
                        )
                        FilterChip(
                            selected = bedtime == 1380 && wake == 420,
                            onClick = { viewModel.setPreferredSleepWindow(1380, 420) },
                            label = { Text("11 PM – 7 AM") },
                        )
                        FilterChip(
                            selected = bedtime == 0 && wake == 480,
                            onClick = { viewModel.setPreferredSleepWindow(0, 480) },
                            label = { Text("12 AM – 8 AM") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PreferencesScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current

    SettingsScaffold(title = "Preferences", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    DaylightGroupedSection {
                        ThemeMode.entries.forEachIndexed { idx, mode ->
                            if (idx > 0) DaylightDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .clickable(role = Role.RadioButton) {
                                        viewModel.setThemeMode(mode)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = uiState.preferences.themeMode == mode,
                                    onClick = null,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.displayName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = colors.textPrimary,
                                    )
                                    Text(
                                        text = when (mode) {
                                            ThemeMode.CLOUD_MIST -> "Soft sky mist & frosted pearl cards (Default)"
                                            ThemeMode.MIDNIGHT_SLATE -> "Deep slate surface (#0B1018)"
                                            ThemeMode.AMOLED_BLACK -> "True black (#000000) for AMOLED displays"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                DaylightCard {
                    Text(
                        text = "Raw event retention",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Controls how long raw screen events remain in local SQLite. Daily and sleep summaries stay until deleted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    DaylightChipFlowRow {
                        listOf(14, 30, 60, 90).forEach { days ->
                            FilterChip(
                                selected = uiState.preferences.rawEventRetentionDays == days,
                                onClick = { viewModel.setRawEventRetentionDays(days) },
                                label = { Text("${days}d") },
                            )
                        }
                    }
                }
            }

            item {
                DaylightCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Periodic background sync",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Off by default for zero background battery use. History still refreshes when you open Daylight.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = uiState.preferences.backgroundSyncEnabled,
                            onCheckedChange = viewModel::setBackgroundSyncEnabled,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (uiState.preferences.backgroundSyncEnabled) {
                            "Enabled: OS-scheduled 45-minute reconciliation runs when Android permits."
                        } else {
                            "Strict zero-background mode: bedtime battery % is only logged if Daylight was opened within 60m before sleeping."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current
    val context = LocalContext.current

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshPermissions()
        viewModel.setNotificationsEnabled(granted)
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissions()
        onPauseOrDispose { }
    }

    SettingsScaffold(title = "Notifications", onBack = onBack) { padding ->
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Local reminders",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Generated on-device via Android NotificationManager.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = uiState.preferences.notificationsEnabled,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !uiState.permissionState.hasNotificationPermission
                                ) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.setNotificationsEnabled(enable)
                                }
                            },
                        )
                    }
                    if (uiState.permissionState.requiresRuntimeNotificationPermission &&
                        !uiState.permissionState.hasNotificationPermission
                    ) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Notification permission is not granted on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.warning,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(onClick = { context.startActivity(viewModel.appDetailsIntent()) }) {
                            Text("Open App Info", color = colors.textPrimary)
                        }
                    }
                    if (uiState.preferences.notificationsEnabled && !uiState.preferences.backgroundSyncEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Periodic background sync is Off, so reminders only check when Daylight opens unless enabled in Preferences.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                }
            }

            item {
                DaylightGroupedSection {
                    ToggleRow(
                        title = "Screen-time goal reached",
                        enabled = uiState.preferences.notificationsEnabled,
                        checked = uiState.preferences.screenGoalAlertEnabled,
                        onCheckedChange = viewModel::setScreenGoalAlertEnabled,
                    )
                    DaylightDivider()
                    ToggleRow(
                        title = "Sleep schedule reminder",
                        enabled = uiState.preferences.notificationsEnabled,
                        checked = uiState.preferences.sleepReminderEnabled,
                        onCheckedChange = viewModel::setSleepReminderEnabled,
                    )
                    DaylightDivider()
                    ToggleRow(
                        title = "Weekly personal summary",
                        enabled = uiState.preferences.notificationsEnabled,
                        checked = uiState.preferences.weeklySummaryEnabled,
                        onCheckedChange = viewModel::setWeeklySummaryEnabled,
                    )
                }
            }
        }
    }
}

@Composable
fun NotesManagementScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current

    SettingsScaffold(title = "Local notes", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                DaylightCard {
                    Text(
                        text = if (uiState.editingNoteId == null) "New local note" else "Edit local note",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = uiState.noteTitleDraft,
                        onValueChange = viewModel::onNoteTitleChanged,
                        label = { Text("Title (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primaryAccent,
                            unfocusedBorderColor = colors.cardBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                        ),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = uiState.noteContentDraft,
                        onValueChange = viewModel::onNoteContentChanged,
                        label = { Text("Observation or routine note") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primaryAccent,
                            unfocusedBorderColor = colors.cardBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                        ),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = viewModel::saveNote,
                            enabled = uiState.noteContentDraft.isNotBlank(),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.buttonPrimaryContainer,
                                contentColor = colors.buttonPrimaryContent,
                            ),
                        ) {
                            Text(if (uiState.editingNoteId == null) "Save note" else "Update note")
                        }
                        if (uiState.editingNoteId != null) {
                            OutlinedButton(
                                onClick = viewModel::clearNoteEditor,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }

            if (uiState.notes.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.EditNote,
                        title = "No local notes saved",
                        message = "Notes added from Home, Sleep details, or here stay inside your private database.",
                    )
                }
            } else {
                item {
                    DaylightGroupedSection {
                        uiState.notes.forEachIndexed { idx, note ->
                            if (idx > 0) DaylightDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = note.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${note.date}, ${DaylightFormatters.formatTimestamp(note.updatedAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = note.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary,
                                    )
                                }
                                Row {
                                    IconButton(onClick = { viewModel.startEditingNote(note) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "Edit note",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(onClick = { viewModel.deleteNote(note.id) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete note",
                                            tint = colors.error,
                                            modifier = Modifier.size(18.dp),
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    val colors = LocalDaylightColors.current
    com.daylight.app.ui.components.DaylightScreenBackground {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.atmosphereTop.copy(alpha = 0.92f),
                        titleContentColor = colors.textPrimary,
                        navigationIconContentColor = colors.textPrimary,
                    ),
                )
            },
            content = content,
        )
    }
}

@Composable
private fun SettingsListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = LocalDaylightColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    enabled: Boolean,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalDaylightColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) colors.textPrimary else colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked && enabled,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DaylightChipFlowRow(
    content: @Composable () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}
