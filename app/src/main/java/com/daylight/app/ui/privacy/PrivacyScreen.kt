package com.daylight.app.ui.privacy

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.repository.DataManagementRepository
import com.daylight.app.data.repository.LocalDataSummary
import com.daylight.app.domain.export.ExportRange
import com.daylight.app.domain.export.LocalBackupManager
import com.daylight.app.domain.export.LocalDataExporter
import androidx.compose.material3.FilterChip
import com.daylight.app.ui.components.DaylightCard
import com.daylight.app.ui.components.DaylightDivider
import com.daylight.app.ui.components.DaylightGroupedSection
import com.daylight.app.ui.components.DaylightKeyValueRow
import com.daylight.app.ui.components.DaylightSectionHeader
import com.daylight.app.ui.components.PermissionExplanationCard
import com.daylight.app.ui.settings.SettingsScaffold
import com.daylight.app.ui.theme.LocalDaylightColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PrivacyUiState(
    val permissionState: DaylightPermissionState = DaylightPermissionState(),
    val summary: LocalDataSummary = LocalDataSummary(),
    val preferences: DaylightPreferences = DaylightPreferences(),
    val confirmClearAllOpen: Boolean = false,
    val exportRange: ExportRange = ExportRange.LAST_30_DAYS,
    val exportStatusMessage: String? = null,
    val suggestedExportDate: String = "",
)

@HiltViewModel
class PrivacyViewModel @Inject constructor(
    private val permissionChecker: PermissionChecker,
    private val dataManagementRepository: DataManagementRepository,
    private val localDataExporter: LocalDataExporter,
    private val localBackupManager: LocalBackupManager,
    private val timeProvider: TimeProvider,
    preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val permissionFlow = MutableStateFlow(permissionChecker.currentState())
    private val confirmClearFlow = MutableStateFlow(false)
    private val exportRangeFlow = MutableStateFlow(ExportRange.LAST_30_DAYS)
    private val exportStatusFlow = MutableStateFlow<String?>(null)

    private data class PrivacyStatusBundle(
        val permissionState: DaylightPermissionState,
        val summary: LocalDataSummary,
        val preferences: DaylightPreferences,
        val confirmOpen: Boolean,
        val exportRange: ExportRange,
    )

    private val statusBundleFlow = combine(
        permissionFlow,
        dataManagementRepository.observeLocalDataSummary(),
        preferencesRepository.preferencesFlow,
        confirmClearFlow,
        exportRangeFlow,
    ) { perms, summary, prefs, confirmOpen, range ->
        PrivacyStatusBundle(perms, summary, prefs, confirmOpen, range)
    }

    val uiState: StateFlow<PrivacyUiState> = combine(
        statusBundleFlow,
        exportStatusFlow,
    ) { bundle, exportStatus ->
        PrivacyUiState(
            permissionState = bundle.permissionState,
            summary = bundle.summary,
            preferences = bundle.preferences,
            confirmClearAllOpen = bundle.confirmOpen,
            exportRange = bundle.exportRange,
            exportStatusMessage = exportStatus,
            suggestedExportDate = timeProvider.todayDate().toString(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PrivacyUiState(
            permissionState = permissionChecker.currentState(),
            suggestedExportDate = timeProvider.todayDate().toString(),
        ),
    )

    fun refreshPermissions() {
        permissionFlow.value = permissionChecker.currentState()
    }

    fun selectExportRange(range: ExportRange) {
        exportRangeFlow.value = range
    }

    fun requestClearAllDialog(open: Boolean) {
        confirmClearFlow.value = open
    }

    fun clearUsageRecords() {
        viewModelScope.launch {
            dataManagementRepository.clearUsageRecords()
            exportStatusFlow.value = "Deleted local usage records."
        }
    }

    fun clearSleepRecords() {
        viewModelScope.launch {
            dataManagementRepository.clearSleepRecords()
            exportStatusFlow.value = "Deleted local sleep records."
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            dataManagementRepository.clearAllApplicationData(preserveOnboarding = true)
            confirmClearFlow.value = false
            exportStatusFlow.value = "Cleared all local application data."
        }
    }

    fun exportCsv(uri: Uri) {
        viewModelScope.launch {
            localDataExporter.exportCsvToUri(uri, exportRangeFlow.value)
                .onSuccess { count ->
                    exportStatusFlow.value = "Saved CSV locally ($count primary records)."
                }
                .onFailure { err ->
                    exportStatusFlow.value = "CSV export failed: ${err.message ?: "unknown"}"
                }
        }
    }

    fun exportPdf(uri: Uri) {
        viewModelScope.launch {
            localDataExporter.exportPdfToUri(uri, exportRangeFlow.value)
                .onSuccess { count ->
                    exportStatusFlow.value = "Saved PDF locally ($count primary records)."
                }
                .onFailure { err ->
                    exportStatusFlow.value = "PDF export failed: ${err.message ?: "unknown"}"
                }
        }
    }

    fun exportJsonBackup(uri: Uri) {
        viewModelScope.launch {
            localBackupManager.exportJsonBackupToUri(uri)
                .onSuccess {
                    exportStatusFlow.value = "Saved local JSON backup."
                }
                .onFailure { err ->
                    exportStatusFlow.value = "Backup export failed: ${err.message ?: "unknown"}"
                }
        }
    }

    fun importJsonBackup(uri: Uri) {
        viewModelScope.launch {
            localBackupManager.importJsonBackupFromUri(uri)
                .onSuccess { summary ->
                    exportStatusFlow.value =
                        "Restored ${summary.totalRestored} records (${summary.skippedDuplicatesOrDeleted} skipped)."
                }
                .onFailure { err ->
                    exportStatusFlow.value = "Backup restore failed: ${err.message ?: "unknown"}"
                }
        }
    }

    fun usageAccessIntent() = permissionChecker.createUsageAccessSettingsIntent()
    fun appDetailsIntent() = permissionChecker.createAppDetailsSettingsIntent()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrivacyScreen(
    onBack: () -> Unit,
    viewModel: PrivacyViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDaylightColors.current
    val context = LocalContext.current

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) viewModel.exportCsv(uri)
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri != null) viewModel.exportPdf(uri)
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) viewModel.exportJsonBackup(uri)
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importJsonBackup(uri)
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissions()
        onPauseOrDispose { }
    }

    if (uiState.confirmClearAllOpen) {
        AlertDialog(
            onDismissRequest = { viewModel.requestClearAllDialog(false) },
            title = { Text(stringResource(R.string.privacy_clear_all_dialog_title)) },
            text = {
                Text(stringResource(R.string.privacy_clear_all_dialog_message))
            },
            confirmButton = {
                TextButton(onClick = viewModel::clearAllData) {
                    Text(stringResource(R.string.privacy_clear_all_confirm), color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.requestClearAllDialog(false) }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    SettingsScaffold(title = stringResource(R.string.privacy_title), onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                PermissionExplanationCard(
                    hasUsageAccess = uiState.permissionState.hasUsageAccess,
                    onOpenUsageSettings = { context.startActivity(viewModel.usageAccessIntent()) },
                    onOpenAppInfo = { context.startActivity(viewModel.appDetailsIntent()) },
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DaylightSectionHeader(
                        title = stringResource(R.string.privacy_records_title),
                        subtitle = pluralStringResource(
                            R.plurals.privacy_records_subtitle,
                            uiState.preferences.rawEventRetentionDays,
                            uiState.preferences.rawEventRetentionDays,
                        ),
                    )
                    DaylightGroupedSection {
                        DaylightKeyValueRow(
                            label = stringResource(R.string.privacy_sleep_sessions),
                            value = uiState.summary.sleepSessionCount.toString(),
                        )
                        DaylightDivider()
                        DaylightKeyValueRow(
                            label = stringResource(R.string.privacy_usage_days),
                            value = uiState.summary.dailyUsageCount.toString(),
                        )
                        DaylightDivider()
                        DaylightKeyValueRow(
                            label = stringResource(R.string.privacy_screen_events),
                            value = uiState.summary.screenEventCount.toString(),
                        )
                        DaylightDivider()
                        DaylightKeyValueRow(
                            label = stringResource(R.string.privacy_personal_notes),
                            value = uiState.summary.personalNoteCount.toString(),
                        )
                    }
                }
            }

            item {
                DaylightCard {
                    Text(
                        text = stringResource(R.string.privacy_export_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.privacy_export_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.privacy_export_range_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            ExportRange.LAST_7_DAYS to R.string.privacy_range_7d,
                            ExportRange.LAST_30_DAYS to R.string.privacy_range_30d,
                            ExportRange.ALL_HISTORY to R.string.privacy_range_all,
                        ).forEach { (range, labelRes) ->
                            FilterChip(
                                selected = uiState.exportRange == range,
                                onClick = { viewModel.selectExportRange(range) },
                                label = { Text(stringResource(labelRes)) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { csvLauncher.launch("daylight-export-${uiState.suggestedExportDate}.csv") },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.buttonPrimaryContainer,
                                contentColor = colors.buttonPrimaryContent,
                            ),
                        ) {
                            Text(stringResource(R.string.privacy_export_csv))
                        }
                        OutlinedButton(
                            onClick = { pdfLauncher.launch("daylight-export-${uiState.suggestedExportDate}.pdf") },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.cardBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.sheetSurface,
                                contentColor = colors.textPrimary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(stringResource(R.string.privacy_export_pdf), color = colors.textPrimary)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                backupExportLauncher.launch("daylight-backup-${uiState.suggestedExportDate}.json")
                            },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.cardBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.sheetSurface,
                                contentColor = colors.textPrimary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(stringResource(R.string.privacy_export_backup), color = colors.textPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                backupImportLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.cardBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.sheetSurface,
                                contentColor = colors.textPrimary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(stringResource(R.string.privacy_restore_backup), color = colors.textPrimary)
                        }
                    }
                    if (!uiState.exportStatusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = uiState.exportStatusMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.positiveAccent,
                        )
                    }
                }
            }

            item {
                DaylightCard {
                    Text(
                        text = stringResource(R.string.privacy_manage_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = viewModel::clearSleepRecords,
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
                        Text(stringResource(R.string.privacy_delete_sleep), color = colors.textPrimary)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = viewModel::clearUsageRecords,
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
                        Text(stringResource(R.string.privacy_delete_usage), color = colors.textPrimary)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.requestClearAllDialog(true) },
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
                        Text(stringResource(R.string.privacy_clear_all_button))
                    }
                }
            }
        }
    }
}
