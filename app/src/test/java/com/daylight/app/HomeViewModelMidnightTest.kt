package com.daylight.app

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.daylight.app.core.database.DaylightDatabase
import com.daylight.app.core.permissions.DaylightPermissionState
import com.daylight.app.core.permissions.PermissionChecker
import com.daylight.app.core.preferences.DataStoreUserPreferencesRepository
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.repository.RoomDiagnosticRepository
import com.daylight.app.data.repository.RoomPersonalNoteRepository
import com.daylight.app.data.repository.RoomSleepRepository
import com.daylight.app.data.repository.RoomUsageRepository
import com.daylight.app.domain.sleep.DataCompleteness
import com.daylight.app.domain.sleep.SleepSyncEngine
import com.daylight.app.domain.usage.UsageSyncEngine
import com.daylight.app.system.battery.BatteryCheckpointTracker
import com.daylight.app.system.battery.BatterySnapshot
import com.daylight.app.system.battery.BatteryStatusProvider
import com.daylight.app.system.notifications.LocalNotificationHelper
import com.daylight.app.system.notifications.NotificationEvaluator
import com.daylight.app.system.usage.AndroidPackageMetadataResolver
import com.daylight.app.system.usage.UsageEventsDataSource
import com.daylight.app.system.usage.UsageEventsQueryResult
import com.daylight.app.ui.home.HomeUiState
import com.daylight.app.ui.home.HomeViewModel
import com.daylight.app.workers.DaylightReconciliationCoordinator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class HomeViewModelMidnightTest {

    private lateinit var database: DaylightDatabase
    private lateinit var viewModelStore: ViewModelStore
    private val zone = ZoneId.of("Asia/Kolkata")
    private var currentMillis = ZonedDateTime.of(2026, 12, 23, 23, 55, 0, 0, zone).toInstant().toEpochMilli()

    private val mutableTimeProvider = object : TimeProvider {
        override fun nowMillis(): Long = currentMillis
        override fun zoneId(): ZoneId = zone
    }

    @Before
    fun setUp() {
        viewModelStore = ViewModelStore()
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            DaylightDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        shadowOf(Looper.getMainLooper()).idle()
        database.close()
    }

    private fun awaitUiState(
        viewModel: HomeViewModel,
        predicate: (HomeUiState) -> Boolean,
    ): HomeUiState = runBlocking {
        val collectorJob = launch {
            viewModel.uiState.collect { }
        }
        try {
            withTimeout(10_000L) {
                while (true) {
                    shadowOf(Looper.getMainLooper()).idle()
                    val current = viewModel.uiState.value
                    if (predicate(current)) {
                        return@withTimeout current
                    }
                    delay(15L)
                }
            }
            @Suppress("UNREACHABLE_CODE")
            viewModel.uiState.value
        } finally {
            collectorJob.cancel()
        }
    }

    @Test
    fun refreshSystemStatusAndSync_switchesActiveDateAcrossMidnight() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        database.dailyUsageDao().upsertAll(
            listOf(
                DailyUsageEntity("2026-12-23", 120, null, null, 5, 240, DataCompleteness.COMPLETE.storageValue, 1L),
                DailyUsageEntity("2026-12-24", 45, null, null, 2, 120, DataCompleteness.COMPLETE.storageValue, 2L),
            ),
        )
        database.appUsageDao().upsertAll(
            listOf(
                AppUsageEntity(date = "2026-12-23", packageName = "com.example.yesterday", foregroundMinutes = 90),
                AppUsageEntity(date = "2026-12-24", packageName = "com.example.today", foregroundMinutes = 30),
            ),
        )

        val prefs = DataStoreUserPreferencesRepository(
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                produceFile = { context.filesDir.resolve("home_vm_test_${System.nanoTime()}.preferences_pb") },
            ),
        )
        val permissionChecker = object : PermissionChecker {
            override fun currentState() = DaylightPermissionState(hasUsageAccess = false)
            override fun hasUsageAccess() = false
            override fun hasNotificationPermission() = false
            override fun createUsageAccessSettingsIntent() = Intent()
            override fun createAppDetailsSettingsIntent() = Intent()
        }
        val diagRepo = RoomDiagnosticRepository(database.diagnosticLogDao())
        val sleepRepo = RoomSleepRepository(database.sleepSessionDao(), mutableTimeProvider)
        val usageRepo = RoomUsageRepository(
            database.dailyUsageDao(),
            database.hourlyUsageDao(),
            database.appUsageDao(),
            database.appLimitDao(),
            mutableTimeProvider,
        )
        val noteRepo = RoomPersonalNoteRepository(database.personalNoteDao(), mutableTimeProvider)
        val emptySource = object : UsageEventsDataSource {
            override fun queryEvents(beginTimeMillis: Long, endTimeMillis: Long) = UsageEventsQueryResult.PermissionDenied
            override fun resolveDefaultLauncherPackage(): String? = null
        }
        val batteryProvider = object : BatteryStatusProvider {
            override fun currentSnapshot() = BatterySnapshot(85, false)
        }
        val batteryTracker = BatteryCheckpointTracker(
            batterySampleDao = database.batterySampleDao(),
            batteryStatusProvider = batteryProvider,
            timeProvider = mutableTimeProvider,
        )
        val coordinator = DaylightReconciliationCoordinator(
            usageSyncEngine = UsageSyncEngine(
                database,
                database.screenEventDao(),
                database.dailyUsageDao(),
                database.hourlyUsageDao(),
                database.appUsageDao(),
                emptySource,
                prefs,
                diagRepo,
                mutableTimeProvider,
            ),
            sleepSyncEngine = SleepSyncEngine(
                database,
                database.screenEventDao(),
                database.sleepSessionDao(),
                database.batterySampleDao(),
                sleepRepo,
                batteryProvider,
                mutableTimeProvider,
            ),
            screenEventDao = database.screenEventDao(),
            batterySampleDao = database.batterySampleDao(),
            batteryCheckpointTracker = batteryTracker,
            preferencesRepository = prefs,
            notificationEvaluator = NotificationEvaluator(
                permissionChecker,
                prefs,
                database.dailyUsageDao(),
                database.appUsageDao(),
                database.appLimitDao(),
                AndroidPackageMetadataResolver(context),
                mutableTimeProvider,
                LocalNotificationHelper(context),
            ),
            timeProvider = mutableTimeProvider,
        )

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = HomeViewModel(
                permissionChecker = permissionChecker,
                timeProvider = mutableTimeProvider,
                batteryStatusProvider = object : BatteryStatusProvider {
                    override fun currentSnapshot() = BatterySnapshot(85, false)
                },
                preferencesRepository = prefs,
                sleepRepository = sleepRepo,
                usageRepository = usageRepo,
                personalNoteRepository = noteRepo,
                coordinator = coordinator,
                packageMetadataResolver = AndroidPackageMetadataResolver(context),
            ) as T
        }
        val viewModel = ViewModelProvider(viewModelStore, factory)[HomeViewModel::class.java]

        val initialLoaded = awaitUiState(viewModel) {
            it.todayUsage?.date == "2026-12-23" && it.topAppsToday.isNotEmpty()
        }
        assertEquals(120, initialLoaded.todayUsage?.screenOnMinutes)
        assertEquals("com.example.yesterday", initialLoaded.topAppsToday.firstOrNull()?.first?.packageName)

        // Advance time past midnight to 2026-12-24 07:10 AM
        currentMillis = ZonedDateTime.of(2026, 12, 24, 7, 10, 0, 0, zone).toInstant().toEpochMilli()
        viewModel.refreshSystemStatusAndSync()

        val rolledOver = awaitUiState(viewModel) {
            it.todayUsage?.date == "2026-12-24" &&
                it.topAppsToday.firstOrNull()?.first?.packageName == "com.example.today"
        }
        assertEquals(45, rolledOver.todayUsage?.screenOnMinutes)
        assertEquals("com.example.today", rolledOver.topAppsToday.firstOrNull()?.first?.packageName)
        assertEquals("2026-12-23", rolledOver.yesterdayUsage?.date)
    }
}
