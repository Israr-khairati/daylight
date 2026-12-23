package com.daylight.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.daylight.app.system.notifications.LocalNotificationHelper
import com.daylight.app.workers.DaylightWorkScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class DaylightApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var localNotificationHelper: LocalNotificationHelper

    @Inject
    lateinit var workScheduler: DaylightWorkScheduler

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        localNotificationHelper.ensureChannelsCreated()
        workScheduler.ensurePeriodicSyncScheduled()
    }
}
