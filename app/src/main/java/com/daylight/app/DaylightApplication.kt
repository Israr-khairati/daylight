package com.daylight.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.system.notifications.BedtimeAlarmScheduler
import com.daylight.app.system.notifications.LocalNotificationHelper
import com.daylight.app.workers.DaylightWorkScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class DaylightApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var localNotificationHelper: LocalNotificationHelper

    @Inject
    lateinit var bedtimeAlarmScheduler: BedtimeAlarmScheduler

    @Inject
    lateinit var workScheduler: DaylightWorkScheduler

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var startupWorkSyncJob: Job? = null
        private set

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        localNotificationHelper.ensureChannelsCreated()
        startupWorkSyncJob = applicationScope.launch {
            val prefs = runCatching {
                preferencesRepository.preferencesFlow.first()
            }.getOrNull()
            if (!isActive) return@launch
            if (prefs != null) {
                bedtimeAlarmScheduler.syncBedtimeAlarm(prefs)
            }
            val enabled = prefs?.backgroundSyncEnabled ?: false
            if (!isActive) return@launch
            if (enabled) {
                workScheduler.ensurePeriodicSyncScheduled()
            } else {
                val hasActiveWork = runCatching {
                    androidx.work.WorkManager.getInstance(this@DaylightApplication)
                        .getWorkInfosForUniqueWork(
                            com.daylight.app.workers.BackgroundSyncStatusProvider.UNIQUE_RECONCILIATION_WORK,
                        )
                        .get()
                        .any { !it.state.isFinished }
                }.getOrDefault(false)
                if (isActive && hasActiveWork) {
                    workScheduler.cancelPeriodicSync()
                }
            }
        }
    }

    override fun onTerminate() {
        applicationScope.cancel()
        super.onTerminate()
    }
}
