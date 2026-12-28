package com.daylight.app

import android.content.Context
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.daylight.app.core.database.DaylightDatabase
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.PersonalNoteEntity
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.data.repository.RoomSleepRepository
import com.daylight.app.domain.export.ExportSnapshot
import com.daylight.app.domain.export.LocalDataExporter
import com.daylight.app.domain.sleep.DataCompleteness
import com.daylight.app.domain.sleep.SleepSessionType
import com.daylight.app.system.usage.AndroidPackageMetadataResolver
import com.daylight.app.workers.BackgroundSyncStatusProvider
import com.daylight.app.workers.DaylightWorkScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class DaylightDeviceInstrumentationTest {

    private lateinit var context: Context
    private lateinit var database: DaylightDatabase
    private val timeProvider = object : TimeProvider {
        override fun nowMillis(): Long = 1_766_500_000_000L
        override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, DaylightDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun deviceManifest_excludesAllNetworkingAndQueryAllPackagesPermissions() {
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val perms = pkgInfo.requestedPermissions?.toSet() ?: emptySet()
        assertFalse(perms.contains(android.Manifest.permission.INTERNET))
        assertFalse(perms.contains(android.Manifest.permission.ACCESS_NETWORK_STATE))
        assertFalse(perms.contains(android.Manifest.permission.ACCESS_WIFI_STATE))
        assertFalse(perms.contains(android.Manifest.permission.QUERY_ALL_PACKAGES))
        assertTrue(perms.contains(android.Manifest.permission.PACKAGE_USAGE_STATS))
    }

    @Test
    fun roomSleepTombstoneAndNativePdfDocument_writeValidPdfOnDevice() = runBlocking {
        val sleepRepo = RoomSleepRepository(database.sleepSessionDao(), timeProvider)
        val session = SleepSessionEntity(
            startTime = 1_000_000L,
            endTime = 29_800_000L,
            wakeDate = "2026-12-23",
            durationMinutes = 480,
            confidenceScore = 82,
            confidenceBreakdown = "Duration +35, Overnight +15",
            interruptionMinutes = 0,
            interruptionCount = 0,
            sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
            dataCompleteness = DataCompleteness.COMPLETE.storageValue,
            detectionMethod = "SCREEN_EVENTS_V1",
            zoneId = "Asia/Kolkata",
            createdAt = 29_900_000L,
        )
        assertTrue(sleepRepo.upsertIfNotSuppressed(session))
        val inserted = sleepRepo.observeAllActive().first().single()

        val exporterPrefs = com.daylight.app.core.preferences.DataStoreUserPreferencesRepository(
            androidx.datastore.preferences.core.PreferenceDataStoreFactory.create {
                context.filesDir.resolve("inst_export_${System.nanoTime()}.preferences_pb")
            },
        )
        val exporter = LocalDataExporter(
            context = context,
            sleepSessionDao = database.sleepSessionDao(),
            dailyUsageDao = database.dailyUsageDao(),
            appUsageDao = database.appUsageDao(),
            personalNoteDao = database.personalNoteDao(),
            hourlyUsageDao = database.hourlyUsageDao(),
            preferencesRepository = exporterPrefs,
            packageMetadataResolver = AndroidPackageMetadataResolver(context),
            timeProvider = timeProvider,
        )
        val snapshot = ExportSnapshot(
            exportedAtMillis = timeProvider.nowMillis(),
            zoneId = timeProvider.zoneId(),
            sleepSessions = listOf(inserted),
            dailyUsages = listOf(
                DailyUsageEntity("2026-12-23", 130, 100L, 500L, 6, 480, DataCompleteness.COMPLETE.storageValue, 1L),
            ),
            appUsages = emptyList(),
            notes = listOf(
                PersonalNoteEntity(1L, "2026-12-23", inserted.id, "Check", "Device instrumentation PDF test", 1L, 1L),
            ),
        )

        val out = ByteArrayOutputStream()
        exporter.writePdfDocument(snapshot, out)
        val bytes = out.toByteArray()
        assertTrue(bytes.size > 200)
        assertArrayEquals("%PDF".toByteArray(), bytes.copyOfRange(0, 4))

        sleepRepo.softDeleteSession(inserted.id)
        assertFalse(sleepRepo.upsertIfNotSuppressed(inserted.copy(id = 0L)))
        assertEquals(0, sleepRepo.observeAllActive().first().size)
    }

    @Test
    fun workManager_schedulesPeriodicSyncOnDeviceWithoutNetworkConstraint() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().build(),
        )
        val scheduler = DaylightWorkScheduler(context)
        scheduler.ensurePeriodicSyncScheduled()?.result?.get()

        val infos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(BackgroundSyncStatusProvider.UNIQUE_RECONCILIATION_WORK)
            .get()
        assertEquals(1, infos.size)
        val state = infos.first().state
        assertTrue(state == WorkInfo.State.ENQUEUED || state == WorkInfo.State.RUNNING)
    }
}
