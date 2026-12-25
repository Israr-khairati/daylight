package com.daylight.app

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.daylight.app.core.database.DaylightDatabase
import com.daylight.app.core.preferences.DataStoreUserPreferencesRepository
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.repository.RoomDiagnosticRepository
import com.daylight.app.domain.usage.RawUsageEvent
import com.daylight.app.domain.usage.UsageEventTypes
import com.daylight.app.domain.usage.UsageSyncEngine
import com.daylight.app.domain.usage.UsageSyncOutcome
import com.daylight.app.system.usage.UsageEventsDataSource
import com.daylight.app.system.usage.UsageEventsQueryResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class UsageSyncEngineTest {

    private lateinit var database: DaylightDatabase
    private val zone = ZoneId.of("Asia/Kolkata")
    private val nowMillis = ZonedDateTime.of(2026, 12, 23, 14, 0, 0, 0, zone).toInstant().toEpochMilli()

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

    @Test
    fun syncRecentUsage_persistsEventsSummariesAndPreservesHistoryWhenPermissionRevoked() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = DataStoreUserPreferencesRepository(
            PreferenceDataStoreFactory.create {
                context.filesDir.resolve("sync_test_${System.nanoTime()}.preferences_pb")
            },
        )
        val diagRepo = RoomDiagnosticRepository(database.diagnosticLogDao())

        val tStart = ZonedDateTime.of(2026, 12, 23, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val tEnd = ZonedDateTime.of(2026, 12, 23, 10, 35, 0, 0, zone).toInstant().toEpochMilli()

        var permissionGranted = true
        val fakeSource = object : UsageEventsDataSource {
            override fun queryEvents(beginTimeMillis: Long, endTimeMillis: Long): UsageEventsQueryResult {
                if (!permissionGranted) return UsageEventsQueryResult.PermissionDenied
                return UsageEventsQueryResult.Success(
                    events = listOf(
                        RawUsageEvent(tStart, UsageEventTypes.SCREEN_INTERACTIVE, "android"),
                        RawUsageEvent(tStart, UsageEventTypes.ACTIVITY_RESUMED, "com.example.missing_meta"),
                        RawUsageEvent(tEnd, UsageEventTypes.ACTIVITY_PAUSED, "com.example.missing_meta"),
                        RawUsageEvent(tEnd, UsageEventTypes.SCREEN_NON_INTERACTIVE, "android"),
                    ),
                    queriedFromMillis = beginTimeMillis,
                    queriedToMillis = endTimeMillis,
                )
            }

            override fun resolveDefaultLauncherPackage(): String? = "com.oppo.launcher"
        }

        val syncEngine = UsageSyncEngine(
            database = database,
            screenEventDao = database.screenEventDao(),
            dailyUsageDao = database.dailyUsageDao(),
            hourlyUsageDao = database.hourlyUsageDao(),
            appUsageDao = database.appUsageDao(),
            usageEventsDataSource = fakeSource,
            preferencesRepository = prefs,
            diagnosticRepository = diagRepo,
            timeProvider = timeProvider,
        )

        val firstOutcome = syncEngine.syncRecentUsage(force = true)
        assertTrue(firstOutcome is UsageSyncOutcome.Success)

        val storedDaily = database.dailyUsageDao().observeByDate("2026-12-23").first()
        assertNotNull(storedDaily)
        assertEquals(35, storedDaily?.screenOnMinutes)

        val storedApps = database.appUsageDao().observeByDate("2026-12-23").first()
        assertEquals(1, storedApps.size)
        assertEquals("com.example.missing_meta", storedApps.first().packageName)
        assertEquals(35, storedApps.first().foregroundMinutes)

        val storedEvents = database.screenEventDao().getBetween(0L, Long.MAX_VALUE)
        assertEquals(2, storedEvents.size)

        val prefsAfterSync = prefs.preferencesFlow.first()
        assertEquals(nowMillis, prefsAfterSync.lastProcessedTimestamp)

        // Now simulate Usage Access permission revoked: existing records MUST remain preserved!
        permissionGranted = false
        val secondOutcome = syncEngine.syncRecentUsage(force = true)
        assertEquals(UsageSyncOutcome.SkippedNoPermission, secondOutcome)

        val preservedDaily = database.dailyUsageDao().observeByDate("2026-12-23").first()
        assertNotNull(preservedDaily)
        assertEquals(35, preservedDaily?.screenOnMinutes)

        val latestLog = diagRepo.observeLatestLog().first()
        assertEquals("SKIPPED_NO_PERMISSION", latestLog?.status)
        assertNull(latestLog?.errorMessage)
    }

    @Test
    fun syncRecentUsage_sanitizesUnexpectedExceptionDetailsInOutcomeAndDiagnosticLog() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = DataStoreUserPreferencesRepository(
            PreferenceDataStoreFactory.create {
                context.filesDir.resolve("sync_err_${System.nanoTime()}.preferences_pb")
            },
        )
        val diagRepo = RoomDiagnosticRepository(database.diagnosticLogDao())
        val failingSource = object : UsageEventsDataSource {
            override fun queryEvents(beginTimeMillis: Long, endTimeMillis: Long): UsageEventsQueryResult {
                return UsageEventsQueryResult.Success(
                    events = listOf(RawUsageEvent(nowMillis - 60_000L, UsageEventTypes.SCREEN_INTERACTIVE, "android")),
                    queriedFromMillis = beginTimeMillis,
                    queriedToMillis = endTimeMillis,
                )
            }

            override fun resolveDefaultLauncherPackage(): String? =
                throw IllegalStateException("internal sensitive path /data/user/0/com.daylight.app/db")
        }

        val syncEngine = UsageSyncEngine(
            database = database,
            screenEventDao = database.screenEventDao(),
            dailyUsageDao = database.dailyUsageDao(),
            hourlyUsageDao = database.hourlyUsageDao(),
            appUsageDao = database.appUsageDao(),
            usageEventsDataSource = failingSource,
            preferencesRepository = prefs,
            diagnosticRepository = diagRepo,
            timeProvider = timeProvider,
        )

        val outcome = syncEngine.syncRecentUsage(force = true)
        assertTrue(outcome is UsageSyncOutcome.Failed)
        val failed = outcome as UsageSyncOutcome.Failed
        assertEquals("System usage stream unavailable", failed.reason)
        assertTrue(!failed.reason.contains("/data/user/0"))

        val latestLog = diagRepo.observeLatestLog().first()
        assertEquals("FAILED", latestLog?.status)
        assertEquals("System usage stream unavailable", latestLog?.errorMessage)
    }
}
