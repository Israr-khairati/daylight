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
        var currentBatteryLevel = 82
        val batteryProvider = object : com.daylight.app.system.battery.BatteryStatusProvider {
            override fun currentSnapshot() = BatterySnapshot(currentBatteryLevel, false)
        }
        val batteryTracker = com.daylight.app.system.battery.BatteryCheckpointTracker(
            batterySampleDao = database.batterySampleDao(),
            batteryStatusProvider = batteryProvider,
            timeProvider = timeProvider,
        )
        val sleepSync = SleepSyncEngine(
            database = database,
            screenEventDao = database.screenEventDao(),
            sleepSessionDao = database.sleepSessionDao(),
            batterySampleDao = database.batterySampleDao(),
            sleepRepository = sleepRepo,
            batteryStatusProvider = batteryProvider,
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
            appUsageDao = database.appUsageDao(),
            appLimitDao = database.appLimitDao(),
            packageMetadataResolver = com.daylight.app.system.usage.AndroidPackageMetadataResolver(context),
            timeProvider = timeProvider,
            notificationHelper = LocalNotificationHelper(context),
        )
        val coordinator = DaylightReconciliationCoordinator(
            usageSyncEngine = usageSync,
            sleepSyncEngine = sleepSync,
            screenEventDao = database.screenEventDao(),
            batterySampleDao = database.batterySampleDao(),
            batteryCheckpointTracker = batteryTracker,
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
    fun sleepSyncEngine_matchesStartAndEndBatterySamplesWithoutBackgroundWork() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val sleepStart = ZonedDateTime.of(2026, 12, 23, 2, 19, 0, 0, zone).toInstant().toEpochMilli()
        val wakeEnd = ZonedDateTime.of(2026, 12, 23, 8, 36, 0, 0, zone).toInstant().toEpochMilli()

        // Bedtime foreground checkpoint 12m before sleeping (53%) and morning wake checkpoint (41%)
        database.batterySampleDao().insertIgnore(
            com.daylight.app.data.entities.BatterySampleEntity(
                timestamp = sleepStart - 12L * 60_000L,
                levelPercent = 53,
                isCharging = false,
                source = "ForegroundStop",
            ),
        )
        database.batterySampleDao().insertIgnore(
            com.daylight.app.data.entities.BatterySampleEntity(
                timestamp = wakeEnd + 5L * 60_000L,
                levelPercent = 41,
                isCharging = false,
                source = "ForegroundStart",
            ),
        )
        // Stale sample 3 hours before sleep must NOT be falsely used for another test window
        database.batterySampleDao().insertIgnore(
            com.daylight.app.data.entities.BatterySampleEntity(
                timestamp = sleepStart - 180L * 60_000L,
                levelPercent = 90,
                isCharging = false,
                source = "StaleOpen",
            ),
        )

        val (coordinator, _, sleepRepo) = createCoordinator(context) {
            UsageEventsQueryResult.Success(
                events = listOf(
                    RawUsageEvent(sleepStart, UsageEventTypes.SCREEN_NON_INTERACTIVE, "android"),
                    RawUsageEvent(wakeEnd, UsageEventTypes.SCREEN_INTERACTIVE, "android"),
                ),
                queriedFromMillis = sleepStart,
                queriedToMillis = nowMillis,
            )
        }

        val outcome = coordinator.runFullReconciliation(force = true, workerName = "ForegroundSync")
        assertTrue(outcome is UsageSyncOutcome.Success)

        val session = sleepRepo.observeAllActive().first().single()
        assertEquals(53, session.batteryLevelStart)
        assertEquals(41, session.batteryLevelEnd)

        val summary = com.daylight.app.core.utilities.DaylightFormatters.formatSleepBatterySummary(
            session.batteryLevelStart,
            session.batteryLevelEnd,
            session.durationMinutes,
        )
        assertEquals("53% → 41% (12% used)", summary?.primaryText)
        assertEquals("12% battery used", summary?.compactBadgeText)
    }

    @Test
    fun sleepSyncEngine_consolidatesLegacySplitSessionsAndReassignsNotes() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val sleep1Start = ZonedDateTime.of(2026, 12, 22, 23, 0, 0, 0, zone).toInstant().toEpochMilli()
        val wake1Start = ZonedDateTime.of(2026, 12, 23, 2, 0, 0, 0, zone).toInstant().toEpochMilli()
        val sleep2Start = ZonedDateTime.of(2026, 12, 23, 2, 30, 0, 0, zone).toInstant().toEpochMilli()
        val wakeFinal = ZonedDateTime.of(2026, 12, 23, 7, 0, 0, 0, zone).toInstant().toEpochMilli()

        // Seed legacy v1.0.7 split rows: 11 PM-2 AM saved as NAP and 2:30-7 AM saved as PRIMARY_SLEEP
        val legacyNapId = database.sleepSessionDao().upsert(
            com.daylight.app.data.entities.SleepSessionEntity(
                startTime = sleep1Start,
                endTime = wake1Start,
                wakeDate = "2026-12-23",
                durationMinutes = 180,
                confidenceScore = 50,
                confidenceBreakdown = "Legacy",
                interruptionMinutes = 0,
                interruptionCount = 0,
                sessionType = "NAP",
                dataCompleteness = "COMPLETE",
                detectionMethod = "SCREEN_INACTIVITY_V1",
                batteryLevelStart = 88,
                batteryLevelEnd = 85,
                zoneId = zone.id,
                createdAt = wake1Start,
            ),
        )
        database.sleepSessionDao().upsert(
            com.daylight.app.data.entities.SleepSessionEntity(
                startTime = sleep2Start,
                endTime = wakeFinal,
                wakeDate = "2026-12-23",
                durationMinutes = 270,
                confidenceScore = 60,
                confidenceBreakdown = "Legacy",
                interruptionMinutes = 0,
                interruptionCount = 0,
                sessionType = "PRIMARY_SLEEP",
                dataCompleteness = "COMPLETE",
                detectionMethod = "SCREEN_INACTIVITY_V1",
                batteryLevelStart = 81,
                batteryLevelEnd = 74,
                zoneId = zone.id,
                createdAt = wakeFinal,
            ),
        )
        database.personalNoteDao().insert(
            com.daylight.app.data.entities.PersonalNoteEntity(
                date = "2026-12-23",
                sleepSessionId = legacyNapId,
                title = "Woke for water",
                content = "Checked phone 30m at 2 AM",
                createdAt = wake1Start,
                updatedAt = wake1Start,
            ),
        )

        val (coordinator, _, sleepRepo) = createCoordinator(context) {
            UsageEventsQueryResult.Success(
                events = listOf(
                    RawUsageEvent(sleep1Start, UsageEventTypes.SCREEN_NON_INTERACTIVE, "android"),
                    RawUsageEvent(wake1Start, UsageEventTypes.SCREEN_INTERACTIVE, "android"),
                    RawUsageEvent(sleep2Start, UsageEventTypes.SCREEN_NON_INTERACTIVE, "android"),
                    RawUsageEvent(wakeFinal, UsageEventTypes.SCREEN_INTERACTIVE, "android"),
                ),
                queriedFromMillis = sleep1Start,
                queriedToMillis = nowMillis,
            )
        }

        val outcome = coordinator.runFullReconciliation(force = true, workerName = "ConsolidationSync")
        assertTrue(outcome is UsageSyncOutcome.Success)

        val activeSessions = sleepRepo.observeAllActive().first()
        assertEquals(1, activeSessions.size)
        val merged = activeSessions.single()
        assertEquals("PRIMARY_SLEEP", merged.sessionType)
        assertEquals(450, merged.durationMinutes) // 180 + 270 net across 480m span
        assertEquals(30, merged.interruptionMinutes)
        assertEquals(88, merged.batteryLevelStart)
        assertEquals(74, merged.batteryLevelEnd)
        assertEquals(3, com.daylight.app.domain.sleep.SleepTimelineCodec.decode(merged.timelineSegments).size)

        val migratedNotes = database.personalNoteDao().observeBySleepSession(merged.id).first()
        assertEquals(1, migratedNotes.size)
        assertEquals("Woke for water", migratedNotes.first().title)
    }

    @Test
    fun workScheduler_cancelsBackgroundWorkWhenZeroBackgroundModeActive() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val (coordinator, prefs, _) = createCoordinator(context) {
            UsageEventsQueryResult.PermissionDenied
        }
        prefs.setBackgroundSyncEnabled(true)

        val testFactory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker? = if (workerClassName == DaylightSyncWorker::class.java.name) {
                DaylightSyncWorker(appContext, workerParameters, coordinator, prefs)
            } else {
                null
            }
        }

        (context.applicationContext as? DaylightApplication)?.startupWorkSyncJob?.join()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder()
                .setExecutor(androidx.work.testing.SynchronousExecutor())
                .setWorkerFactory(testFactory)
                .build(),
        )
        val scheduler = DaylightWorkScheduler(context)
        scheduler.ensurePeriodicSyncScheduled()?.result?.get()

        val workManager = WorkManager.getInstance(context)
        val activeInfos = workManager
            .getWorkInfosForUniqueWork(BackgroundSyncStatusProvider.UNIQUE_RECONCILIATION_WORK)
            .get()
        assertEquals(1, activeInfos.size)
        val initialState = activeInfos.first().state
        assertTrue(
            "Expected ENQUEUED or RUNNING but got $initialState",
            initialState == WorkInfo.State.ENQUEUED ||
                initialState == WorkInfo.State.RUNNING,
        )

        // If PeriodicWork fired its first cycle immediately under SynchronousExecutor,
        // wait for that cycle to finish before cancelling and tearing down Room.
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            kotlinx.coroutines.withTimeout(5_000L) {
                while (true) {
                    val state = workManager
                        .getWorkInfosForUniqueWork(BackgroundSyncStatusProvider.UNIQUE_RECONCILIATION_WORK)
                        .get()
                        .firstOrNull()
                        ?.state
                    if (state != WorkInfo.State.RUNNING) break
                    kotlinx.coroutines.delay(10L)
                }
            }
        }

        prefs.setBackgroundSyncEnabled(false)
        scheduler.cancelPeriodicSync()?.result?.get()
        val statusAfterDisable = BackgroundSyncStatusProvider(context).observeStatus().first()
        assertTrue(
            "WorkManager unavailable: ${statusAfterDisable.stateLabel}",
            statusAfterDisable.isWorkManagerAvailable,
        )
        assertEquals(false, statusAfterDisable.isPeriodicSyncScheduled)
        assertEquals("Disabled (Foreground only)", statusAfterDisable.stateLabel)
    }

    @Test
    fun sleepSyncEngine_capturesPreSleepAppAndMorningPickupExcludingLauncher() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val sleepStart = ZonedDateTime.of(2026, 12, 22, 23, 30, 0, 0, zone).toInstant().toEpochMilli()
        val wakeEnd = ZonedDateTime.of(2026, 12, 23, 7, 10, 0, 0, zone).toInstant().toEpochMilli()
        val launcherPkg = "com.oppo.launcher"

        val prefs = DataStoreUserPreferencesRepository(
            PreferenceDataStoreFactory.create {
                context.filesDir.resolve("habit_test_${System.nanoTime()}.preferences_pb")
            },
        )
        val source = object : UsageEventsDataSource {
            override fun queryEvents(beginTimeMillis: Long, endTimeMillis: Long) =
                UsageEventsQueryResult.Success(
                    events = listOf(
                        RawUsageEvent(sleepStart - 15L * 60_000L, UsageEventTypes.ACTIVITY_RESUMED, "com.example.youtube"),
                        RawUsageEvent(sleepStart - 2L * 60_000L, UsageEventTypes.ACTIVITY_RESUMED, launcherPkg),
                        RawUsageEvent(sleepStart, UsageEventTypes.SCREEN_NON_INTERACTIVE, "android"),
                        RawUsageEvent(wakeEnd, UsageEventTypes.SCREEN_INTERACTIVE, "android"),
                        RawUsageEvent(wakeEnd + 2L * 60_000L, UsageEventTypes.ACTIVITY_RESUMED, launcherPkg),
                        RawUsageEvent(wakeEnd + 14L * 60_000L, UsageEventTypes.ACTIVITY_RESUMED, "com.example.whatsapp"),
                    ),
                    queriedFromMillis = beginTimeMillis,
                    queriedToMillis = endTimeMillis,
                )

            override fun resolveDefaultLauncherPackage(): String = launcherPkg
        }
        val sleepRepo = RoomSleepRepository(database.sleepSessionDao(), timeProvider)
        val diagRepo = RoomDiagnosticRepository(database.diagnosticLogDao())
        val usageSync = UsageSyncEngine(
            database, database.screenEventDao(), database.dailyUsageDao(), database.hourlyUsageDao(),
            database.appUsageDao(), source, prefs, diagRepo, timeProvider,
        )
        val batteryProvider = object : BatteryStatusProvider {
            override fun currentSnapshot() = BatterySnapshot(78, false)
        }
        val sleepSync = SleepSyncEngine(
            database, database.screenEventDao(), database.sleepSessionDao(),
            database.batterySampleDao(), sleepRepo, batteryProvider, timeProvider,
        )
        val notifEval = NotificationEvaluator(
            object : PermissionChecker {
                override fun currentState() = DaylightPermissionState()
                override fun hasUsageAccess() = true
                override fun hasNotificationPermission() = false
                override fun createUsageAccessSettingsIntent() = android.content.Intent()
                override fun createAppDetailsSettingsIntent() = android.content.Intent()
            },
            prefs, database.dailyUsageDao(), database.appUsageDao(), database.appLimitDao(),
            com.daylight.app.system.usage.AndroidPackageMetadataResolver(context), timeProvider, LocalNotificationHelper(context),
        )
        val coordinator = DaylightReconciliationCoordinator(
            usageSync, sleepSync, database.screenEventDao(), database.batterySampleDao(),
            com.daylight.app.system.battery.BatteryCheckpointTracker(database.batterySampleDao(), batteryProvider, timeProvider),
            prefs, notifEval, timeProvider,
        )

        coordinator.runFullReconciliation(force = true, workerName = "HabitSync")
        val session = sleepRepo.observeAllActive().first().single()
        assertEquals("com.example.youtube", session.lastPreSleepAppPackage)
        assertEquals("com.example.whatsapp", session.firstPostWakeAppPackage)
        assertEquals(14, session.morningPickupDelayMinutes)

        // Manual time edit preserves enclosed awake segment and prevents auto overwrite
        val updated = sleepRepo.updateManualSleepTimes(
            id = session.id,
            newStartMillis = sleepStart - 15L * 60_000L,
            newEndMillis = wakeEnd + 15L * 60_000L,
        )
        assertTrue(updated)
        val manual = sleepRepo.observeAllActive().first().single()
        assertTrue(manual.isManuallyEdited)
        assertEquals(490, manual.durationMinutes)

        coordinator.runFullReconciliation(force = true, workerName = "PostEditSync")
        val postSync = sleepRepo.observeAllActive().first().single()
        assertEquals(sleepStart - 15L * 60_000L, postSync.startTime)
        assertEquals(wakeEnd + 15L * 60_000L, postSync.endTime)
    }

    @Test
    fun notificationEvaluator_triggersPerAppDailyLimitAlertOncePerDay() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = DataStoreUserPreferencesRepository(
            PreferenceDataStoreFactory.create {
                context.filesDir.resolve("limit_notif_${System.nanoTime()}.preferences_pb")
            },
        )
        prefs.setNotificationsEnabled(true)
        val todayKey = timeProvider.todayDate().toString()
        database.appLimitDao().upsert(
            com.daylight.app.data.entities.AppLimitEntity("com.example.video", 30, nowMillis),
        )
        database.appUsageDao().upsertAll(
            listOf(com.daylight.app.data.entities.AppUsageEntity(date = todayKey, packageName = "com.example.video", foregroundMinutes = 45)),
        )
        val helper = LocalNotificationHelper(context)
        val evaluator = NotificationEvaluator(
            permissionChecker = object : PermissionChecker {
                override fun currentState() = DaylightPermissionState(hasUsageAccess = true, hasNotificationPermission = true)
                override fun hasUsageAccess() = true
                override fun hasNotificationPermission() = true
                override fun createUsageAccessSettingsIntent() = android.content.Intent()
                override fun createAppDetailsSettingsIntent() = android.content.Intent()
            },
            preferencesRepository = prefs,
            dailyUsageDao = database.dailyUsageDao(),
            appUsageDao = database.appUsageDao(),
            appLimitDao = database.appLimitDao(),
            packageMetadataResolver = com.daylight.app.system.usage.AndroidPackageMetadataResolver(context),
            timeProvider = timeProvider,
            notificationHelper = helper,
        )

        evaluator.evaluateAndNotify()
        assertTrue(helper.wasAppLimitNotified(todayKey, "com.example.video"))
        val shadowManager = org.robolectric.Shadows.shadowOf(
            context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager,
        )
        assertEquals(1, shadowManager.allNotifications.size)
        // Second pass on same date must not duplicate alert
        evaluator.evaluateAndNotify()
        assertEquals(1, shadowManager.allNotifications.size)
    }
}
