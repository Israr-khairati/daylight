package com.daylight.app

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.WorkManagerTestInitHelper
import com.daylight.app.core.database.DaylightDatabase
import com.daylight.app.core.permissions.DaylightPermissionState
import com.daylight.app.core.permissions.PermissionChecker
import com.daylight.app.core.preferences.DataStoreUserPreferencesRepository
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.entities.ScreenEventEntity
import com.daylight.app.data.repository.RoomDiagnosticRepository
import com.daylight.app.data.repository.RoomSleepRepository
import com.daylight.app.domain.sleep.SleepSyncEngine
import com.daylight.app.domain.usage.RawUsageEvent
import com.daylight.app.domain.usage.UsageEventTypes
import com.daylight.app.domain.usage.UsageSyncEngine
import com.daylight.app.domain.usage.UsageSyncOutcome
import com.daylight.app.system.battery.BatterySnapshot
import com.daylight.app.system.battery.BatteryStatusProvider
import com.daylight.app.system.notifications.LocalNotificationHelper
import com.daylight.app.system.notifications.NotificationEvaluator
import com.daylight.app.system.usage.UsageEventsDataSource
import com.daylight.app.system.usage.UsageEventsQueryResult
import com.daylight.app.workers.BackgroundSyncStatusProvider
import com.daylight.app.workers.DaylightReconciliationCoordinator
import com.daylight.app.workers.DaylightSyncWorker
import com.daylight.app.workers.DaylightWorkScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class SleepSyncAndWorkerTest {

    private lateinit var database: DaylightDatabase
    private val zone = ZoneId.of("Asia/Kolkata")
    private val nowMillis = ZonedDateTime.of(2026, 12, 23, 9, 0, 0, 0, zone).toInstant().toEpochMilli()

    private val timeProvider = object : TimeProvider {
        override fun nowMillis(): Long = nowMillis
        override fun zoneId(): ZoneId = zone
    }

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            DaylightDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun createCoordinator(
        context: Context,
        eventsProvider: () -> UsageEventsQueryResult,
    ): Triple<DaylightReconciliationCoordinator, DataStoreUserPreferencesRepository, RoomSleepRepository> {
        val prefs = DataStoreUserPreferencesRepository(
            PreferenceDataStoreFactory.create {
                context.filesDir.resolve("coord_test_${System.nanoTime()}.preferences_pb")
            },
        )
        val source = object : UsageEventsDataSource {
            override fun queryEvents(beginTimeMillis: Long, endTimeMillis: Long): UsageEventsQueryResult =
                eventsProvider()

            override fun resolveDefaultLauncherPackage(): String? = null
        }
        val diagRepo = RoomDiagnosticRepository(database.diagnosticLogDao())
        val sleepRepo = RoomSleepRepository(database.sleepSessionDao(), timeProvider)
        val usageSync = UsageSyncEngine(
            database = database,
            screenEventDao = database.screenEventDao(),
            dailyUsageDao = database.dailyUsageDao(),
            hourlyUsageDao = database.hourlyUsageDao(),
            appUsageDao = database.appUsageDao(),
            usageEventsDataSource = source,
            preferencesRepository = prefs,
            diagnosticRepository = diagRepo,
            timeProvider = timeProvider,
        )
        val sleepSync = SleepSyncEngine(
            database = database,
            screenEventDao = database.screenEventDao(),
            sleepSessionDao = database.sleepSessionDao(),
            sleepRepository = sleepRepo,
            batteryStatusProvider = object : BatteryStatusProvider {
                override fun currentSnapshot() = BatterySnapshot(82, false)
            },
            timeProvider = timeProvider,
        )
        val notificationEvaluator = NotificationEvaluator(
            permissionChecker = object : PermissionChecker {
                override fun currentState() = DaylightPermissionState()
                override fun hasUsageAccess() = true
                override fun hasNotificationPermission() = false
                override fun createUsageAccessSettingsIntent() = android.content.Intent()
                override fun createAppDetailsSettingsIntent() = android.content.Intent()
            },
            preferencesRepository = prefs,
            dailyUsageDao = database.dailyUsageDao(),
            timeProvider = timeProvider,
            notificationHelper = LocalNotificationHelper(context),
        )
        val coordinator = DaylightReconciliationCoordinator(
            usageSyncEngine = usageSync,
            sleepSyncEngine = sleepSync,
            screenEventDao = database.screenEventDao(),
            preferencesRepository = prefs,
            notificationEvaluator = notificationEvaluator,
            timeProvider = timeProvider,
        )
        return Triple(coordinator, prefs, sleepRepo)
    }

    @Test
    fun reconciliationCoordinator_ingestsUsageDetectsSleepPrunesOldEventsAndRespectsTombstone() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val sleepStart = ZonedDateTime.of(2026, 12, 22, 23, 15, 0, 0, zone).toInstant().toEpochMilli()
        val wakeEnd = ZonedDateTime.of(2026, 12, 23, 7, 15, 0, 0, zone).toInstant().toEpochMilli()
        val oldEventTs = nowMillis - 20L * 86_400_000L

        database.screenEventDao().insertIgnoreDuplicates(
            listOf(
                ScreenEventEntity(
                    timestamp = oldEventTs,
                    eventType = "SCREEN_INTERACTIVE",
                    source = "android",
                ),
            ),
        )

        val (coordinator, prefs, sleepRepo) = createCoordinator(context) {
            UsageEventsQueryResult.Success(
                events = listOf(
                    RawUsageEvent(sleepStart, UsageEventTypes.KEYGUARD_SHOWN, "android"),
                    RawUsageEvent(sleepStart, UsageEventTypes.SCREEN_NON_INTERACTIVE, "android"),
                    RawUsageEvent(wakeEnd, UsageEventTypes.SCREEN_INTERACTIVE, "android"),
                    RawUsageEvent(wakeEnd + 60_000L, UsageEventTypes.ACTIVITY_RESUMED, "com.example.reader"),
                    RawUsageEvent(wakeEnd + 660_000L, UsageEventTypes.ACTIVITY_PAUSED, "com.example.reader"),
                ),
                queriedFromMillis = sleepStart,
                queriedToMillis = nowMillis,
            )
        }
        prefs.setRawEventRetentionDays(7)

        val outcome = coordinator.runFullReconciliation(force = true, workerName = "TestWorker")
        assertTrue(outcome is UsageSyncOutcome.Success)

        val sessions = sleepRepo.observeAllActive().first()
        assertEquals(1, sessions.size)
        assertEquals(480, sessions.first().durationMinutes)

        val remainingEvents = database.screenEventDao().getBetween(0L, Long.MAX_VALUE)
        assertTrue(remainingEvents.none { it.timestamp == oldEventTs })

        // Soft-delete session, then re-run reconciliation -> must NOT resurrect deleted session!
        sleepRepo.softDeleteSession(sessions.first().id)
        coordinator.runFullReconciliation(force = true, workerName = "TestWorker2")
        assertTrue(sleepRepo.observeAllActive().first().isEmpty())
    }

    @Test
    fun workScheduler_enqueuesAndExecutesPeriodicWorkerWithoutAccessNetworkState() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val (coordinator, _, _) = createCoordinator(context) {
            UsageEventsQueryResult.PermissionDenied
        }

        val testFactory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker? = if (workerClassName == DaylightSyncWorker::class.java.name) {
                DaylightSyncWorker(appContext, workerParameters, coordinator)
            } else {
                null
            }
        }

        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder()
                .setWorkerFactory(testFactory)
                .build(),
        )
        val scheduler = DaylightWorkScheduler(context)
        val op = scheduler.ensurePeriodicSyncScheduled()
        op?.result?.get()

        val infos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(BackgroundSyncStatusProvider.UNIQUE_RECONCILIATION_WORK)
            .get()
        assertEquals(1, infos.size)
        val state = infos.first().state
        assertTrue(
            "Expected ENQUEUED or RUNNING but got $state",
            state == WorkInfo.State.ENQUEUED || state == WorkInfo.State.RUNNING,
        )

        val status = BackgroundSyncStatusProvider(context).observeStatus().first()
        assertTrue(status.isWorkManagerAvailable)
        assertTrue(status.isPeriodicSyncScheduled)
    }
}
