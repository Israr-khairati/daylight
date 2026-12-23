package com.daylight.app.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.ScreenEventDao
import com.daylight.app.domain.sleep.SleepSyncEngine
import com.daylight.app.domain.usage.UsageSyncEngine
import com.daylight.app.domain.usage.UsageSyncOutcome
import com.daylight.app.system.notifications.NotificationEvaluator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DaylightReconciliationCoordinator @Inject constructor(
    private val usageSyncEngine: UsageSyncEngine,
    private val sleepSyncEngine: SleepSyncEngine,
    private val screenEventDao: ScreenEventDao,
    private val preferencesRepository: UserPreferencesRepository,
    private val notificationEvaluator: NotificationEvaluator,
    private val timeProvider: TimeProvider,
) {
    private val mutex = Mutex()

    suspend fun runFullReconciliation(
        force: Boolean = false,
        workerName: String = "ForegroundSync",
    ): UsageSyncOutcome = mutex.withLock {
        val usageOutcome = usageSyncEngine.syncRecentUsage(force = force, workerName = workerName)
        if (usageOutcome is UsageSyncOutcome.Success) {
            sleepSyncEngine.reconcileRecentSleepSessions()

            val retentionDays = preferencesRepository.preferencesFlow.first().rawEventRetentionDays
            val cutoff = timeProvider.nowMillis() - retentionDays.toLong() * 86_400_000L
            screenEventDao.deleteOlderThan(cutoff)

            notificationEvaluator.evaluateAndNotify()
        }
        usageOutcome
    }
}

@HiltWorker
class DaylightSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val coordinator: DaylightReconciliationCoordinator,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return when (
            coordinator.runFullReconciliation(
                force = true,
                workerName = "DaylightPeriodicWorker",
            )
        ) {
            is UsageSyncOutcome.Success,
            UsageSyncOutcome.SkippedNoPermission,
            UsageSyncOutcome.Throttled,
            -> Result.success()

            is UsageSyncOutcome.Failed -> {
                if (runAttemptCount < 3) Result.retry() else Result.failure()
            }
        }
    }
}

@Singleton
class DaylightWorkScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /**
     * Schedules lightweight periodic reconciliation every 45 minutes using WorkManager
     * without network constraints (offline-compliant). No custom boot receiver needed.
     */
    fun ensurePeriodicSyncScheduled(): androidx.work.Operation? {
        return runCatching {
            val request = PeriodicWorkRequestBuilder<DaylightSyncWorker>(
                45L,
                TimeUnit.MINUTES,
                15L,
                TimeUnit.MINUTES,
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                BackgroundSyncStatusProvider.UNIQUE_RECONCILIATION_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }.getOrNull()
    }
}

data class BackgroundWorkStatus(
    val isWorkManagerAvailable: Boolean = false,
    val isPeriodicSyncScheduled: Boolean = false,
    val stateLabel: String = "Not scheduled",
)

@Singleton
class BackgroundSyncStatusProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun observeStatus(): Flow<BackgroundWorkStatus> {
        return runCatching {
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWorkFlow(UNIQUE_RECONCILIATION_WORK)
                .map { infos ->
                    val latest = infos.firstOrNull()
                    if (latest == null) {
                        BackgroundWorkStatus(
                            isWorkManagerAvailable = true,
                            isPeriodicSyncScheduled = false,
                            stateLabel = "Pending schedule",
                        )
                    } else {
                        val active = latest.state == WorkInfo.State.ENQUEUED ||
                            latest.state == WorkInfo.State.RUNNING
                        BackgroundWorkStatus(
                            isWorkManagerAvailable = true,
                            isPeriodicSyncScheduled = active,
                            stateLabel = "Periodic (45m) • ${latest.state.name}",
                        )
                    }
                }
                .catch { error ->
                    emit(
                        BackgroundWorkStatus(
                            isWorkManagerAvailable = false,
                            isPeriodicSyncScheduled = false,
                            stateLabel = "Unavailable: ${error.message ?: "unknown"}",
                        ),
                    )
                }
        }.getOrElse { error ->
            kotlinx.coroutines.flow.flowOf(
                BackgroundWorkStatus(
                    isWorkManagerAvailable = false,
                    isPeriodicSyncScheduled = false,
                    stateLabel = "Unavailable: ${error.message ?: "unknown"}",
                ),
            )
        }
    }

    companion object {
        const val UNIQUE_RECONCILIATION_WORK = "daylight_periodic_reconciliation"
    }
}
