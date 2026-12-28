package com.daylight.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.daylight.app.core.database.DaylightDatabase
import com.daylight.app.core.preferences.DataStoreUserPreferencesRepository
import com.daylight.app.core.preferences.ThemeMode
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.DiagnosticLogEntity
import com.daylight.app.data.entities.HourlyUsageEntity
import com.daylight.app.data.entities.PersonalNoteEntity
import com.daylight.app.data.entities.ScreenEventEntity
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.data.repository.RoomDataManagementRepository
import com.daylight.app.data.repository.RoomDiagnosticRepository
import com.daylight.app.data.repository.RoomPersonalNoteRepository
import com.daylight.app.data.repository.RoomSleepRepository
import com.daylight.app.domain.sleep.DataCompleteness
import com.daylight.app.domain.sleep.SleepSessionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class DaylightDatabaseTest {

    private lateinit var database: DaylightDatabase
    private val fixedTime = object : TimeProvider {
        override fun nowMillis(): Long = 1_766_500_000_000L
        override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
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
    fun screenEvents_deduplicateIdenticalTimestampTypeSource() = runTest {
        val dao = database.screenEventDao()
        val firstBatch = listOf(
            ScreenEventEntity(timestamp = 1_000L, eventType = "SCREEN_NON_INTERACTIVE", source = "android"),
            ScreenEventEntity(timestamp = 2_000L, eventType = "SCREEN_INTERACTIVE", source = "android"),
        )
        val overlappingBatch = listOf(
            ScreenEventEntity(timestamp = 2_000L, eventType = "SCREEN_INTERACTIVE", source = "android"),
            ScreenEventEntity(timestamp = 3_000L, eventType = "SCREEN_NON_INTERACTIVE", source = "android"),
        )

        dao.insertIgnoreDuplicates(firstBatch)
        dao.insertIgnoreDuplicates(overlappingBatch)

        val stored = dao.getBetween(0L, 10_000L)
        assertEquals(3, stored.size)
        assertEquals(listOf(1_000L, 2_000L, 3_000L), stored.map { it.timestamp })
    }

    @Test
    fun sleepSession_softDeleteTombstoneBlocksReconciliationRecreation() = runTest {
        val sleepRepo = RoomSleepRepository(database.sleepSessionDao(), fixedTime)
        val session = SleepSessionEntity(
            startTime = 1_000_000L,
            endTime = 29_800_000L,
            wakeDate = "2026-12-23",
            durationMinutes = 480,
            confidenceScore = 72,
            confidenceBreakdown = "Long inactivity: 35; Overnight: 15",
            interruptionMinutes = 2,
            interruptionCount = 1,
            sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
            dataCompleteness = DataCompleteness.COMPLETE.storageValue,
            detectionMethod = "SCREEN_EVENTS_V1",
            zoneId = "Asia/Kolkata",
            createdAt = 29_900_000L,
        )

        assertTrue(sleepRepo.upsertIfNotSuppressed(session))
        val inserted = sleepRepo.observeAllActive().first()
        assertEquals(1, inserted.size)

        // Delete session -> creates tombstone
        sleepRepo.softDeleteSession(inserted.first().id)
        assertTrue(sleepRepo.observeAllActive().first().isEmpty())

        // Reconciled session covering overlapping window must be suppressed
        val recreatedCandidate = session.copy(
            id = 0L,
            startTime = 1_300_000L,
            endTime = 29_500_000L,
        )
        assertFalse(sleepRepo.upsertIfNotSuppressed(recreatedCandidate))
        assertTrue(sleepRepo.observeAllActive().first().isEmpty())
    }

    @Test
    fun diagnosticLogs_stayBoundedToMaxEntries() = runTest {
        val dao = database.diagnosticLogDao()
        repeat(12) { index ->
            dao.insertBounded(
                DiagnosticLogEntity(
                    timestamp = 1_000L + index,
                    workerName = "TestWorker",
                    status = "SUCCESS",
                    eventsProcessed = index,
                    durationMs = 10L,
                ),
                maxEntries = 5,
            )
        }

        val logs = dao.observeRecent(50).first()
        assertEquals(5, logs.size)
        assertEquals(1_011L, logs.first().timestamp)
        assertEquals(1_007L, logs.last().timestamp)
    }

    @Test
    fun personalNotes_crudAndSleepLinkSetNullOnSessionHardDelete() = runTest {
        val sleepDao = database.sleepSessionDao()
        val noteRepo = RoomPersonalNoteRepository(database.personalNoteDao(), fixedTime)
        val sessionId = sleepDao.upsert(
            SleepSessionEntity(
                startTime = 100L,
                endTime = 500L,
                wakeDate = "2026-12-23",
                durationMinutes = 420,
                confidenceScore = 60,
                confidenceBreakdown = "Test",
                interruptionMinutes = 0,
                interruptionCount = 0,
                sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
                dataCompleteness = DataCompleteness.COMPLETE.storageValue,
                detectionMethod = "TEST",
                zoneId = "Asia/Kolkata",
                createdAt = 600L,
            ),
        )

        val noteId = noteRepo.saveNote(
            title = "Late coffee",
            content = "Had espresso at 9 PM",
            sleepSessionId = sessionId,
        )
        assertEquals(1, noteRepo.observeNotesForSleepSession(sessionId).first().size)

        sleepDao.deleteAll()
        val remainingNote = database.personalNoteDao().getById(noteId)
        assertNotNull(remainingNote)
        assertNull(remainingNote?.sleepSessionId)
    }

    @Test
    fun dailyHourlyAndAppUsage_andClearAllData() = runTest {
        database.dailyUsageDao().upsert(
            DailyUsageEntity(
                date = "2026-12-23",
                screenOnMinutes = 140,
                firstInteraction = 100L,
                lastInteraction = 900L,
                sessionCount = 12,
                phoneFreeMinutes = 480,
                dataCompleteness = DataCompleteness.COMPLETE.storageValue,
                updatedAt = 1000L,
            ),
        )
        database.hourlyUsageDao().upsertAll(
            listOf(HourlyUsageEntity(date = "2026-12-23", hourOfDay = 9, screenOnMinutes = 25, unlockCount = 3)),
        )
        database.appUsageDao().upsertAll(
            listOf(AppUsageEntity(date = "2026-12-23", packageName = "com.example.app", foregroundMinutes = 30)),
        )

        val prefsRepo = DataStoreUserPreferencesRepository(
            androidx.datastore.preferences.core.PreferenceDataStoreFactory.create {
                ApplicationProvider.getApplicationContext<android.content.Context>()
                    .filesDir.resolve("test_db_prefs_${System.nanoTime()}.preferences_pb")
            },
        )
        prefsRepo.setOnboardingCompleted(true)
        prefsRepo.setThemeMode(ThemeMode.AMOLED_BLACK)

        val dataManagement = RoomDataManagementRepository(
            database = database,
            sleepSessionDao = database.sleepSessionDao(),
            dailyUsageDao = database.dailyUsageDao(),
            hourlyUsageDao = database.hourlyUsageDao(),
            appUsageDao = database.appUsageDao(),
            screenEventDao = database.screenEventDao(),
            batterySampleDao = database.batterySampleDao(),
            personalNoteDao = database.personalNoteDao(),
            diagnosticLogDao = database.diagnosticLogDao(),
            preferencesRepository = prefsRepo,
        )

        assertEquals(2, dataManagement.observeLocalDataSummary().first().dailyUsageCount + 1)
        dataManagement.clearAllApplicationData(preserveOnboarding = true)

        val summaryAfterClear = dataManagement.observeLocalDataSummary().first()
        assertEquals(0, summaryAfterClear.totalRecords)
        assertTrue(prefsRepo.preferencesFlow.first().onboardingCompleted)
        assertEquals(ThemeMode.CLOUD_MIST, prefsRepo.preferencesFlow.first().themeMode)
    }

    @Test
    fun migration1To2_preservesExistingDataAndCreatesBatterySamplesTable() = runTest {
        val dbName = "migration_1_2_${System.nanoTime()}.db"
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val rawSql = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawSql.execSQL(
            """
            CREATE TABLE `sleep_sessions` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `startTime` INTEGER NOT NULL,
                `endTime` INTEGER NOT NULL,
                `wakeDate` TEXT NOT NULL,
                `durationMinutes` INTEGER NOT NULL,
                `confidenceScore` INTEGER NOT NULL,
                `confidenceBreakdown` TEXT NOT NULL,
                `interruptionMinutes` INTEGER NOT NULL,
                `interruptionCount` INTEGER NOT NULL,
                `sessionType` TEXT NOT NULL,
                `dataCompleteness` TEXT NOT NULL,
                `detectionMethod` TEXT NOT NULL,
                `batteryLevelStart` INTEGER,
                `batteryLevelEnd` INTEGER,
                `zoneId` TEXT NOT NULL,
                `isManuallyEdited` INTEGER NOT NULL,
                `isDeleted` INTEGER NOT NULL,
                `deletedAt` INTEGER,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        rawSql.execSQL("CREATE INDEX `index_sleep_sessions_wakeDate` ON `sleep_sessions` (`wakeDate`)")
        rawSql.execSQL("CREATE INDEX `index_sleep_sessions_startTime_endTime` ON `sleep_sessions` (`startTime`, `endTime`)")
        rawSql.execSQL("CREATE INDEX `index_sleep_sessions_isDeleted` ON `sleep_sessions` (`isDeleted`)")
        rawSql.execSQL(
            """
            CREATE TABLE `daily_usage` (
                `date` TEXT NOT NULL PRIMARY KEY,
                `screenOnMinutes` INTEGER NOT NULL,
                `firstInteraction` INTEGER,
                `lastInteraction` INTEGER,
                `sessionCount` INTEGER NOT NULL,
                `phoneFreeMinutes` INTEGER NOT NULL,
                `dataCompleteness` TEXT NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        rawSql.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `hourly_usage` (
                `date` TEXT NOT NULL,
                `hourOfDay` INTEGER NOT NULL,
                `screenOnMinutes` INTEGER NOT NULL,
                `unlockCount` INTEGER NOT NULL,
                PRIMARY KEY(`date`, `hourOfDay`)
            )
            """.trimIndent(),
        )
        rawSql.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_hourly_usage_date` ON `hourly_usage` (`date`)",
        )
        rawSql.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `app_usage` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `date` TEXT NOT NULL,
                `packageName` TEXT NOT NULL,
                `foregroundMinutes` INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        rawSql.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_app_usage_date_packageName` ON `app_usage` (`date`, `packageName`)",
        )
        rawSql.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_app_usage_packageName` ON `app_usage` (`packageName`)",
        )
        rawSql.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `screen_events` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `eventType` TEXT NOT NULL,
                `source` TEXT NOT NULL
            )
            """.trimIndent(),
        )
        rawSql.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_screen_events_timestamp_eventType_source` ON `screen_events` (`timestamp`, `eventType`, `source`)",
        )
        rawSql.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_screen_events_timestamp` ON `screen_events` (`timestamp`)",
        )
        rawSql.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `personal_notes` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `date` TEXT NOT NULL,
                `sleepSessionId` INTEGER,
                `title` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                FOREIGN KEY(`sleepSessionId`) REFERENCES `sleep_sessions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
            )
            """.trimIndent(),
        )
        rawSql.execSQL("CREATE INDEX IF NOT EXISTS `index_personal_notes_date` ON `personal_notes` (`date`)")
        rawSql.execSQL("CREATE INDEX IF NOT EXISTS `index_personal_notes_sleepSessionId` ON `personal_notes` (`sleepSessionId`)")
        rawSql.execSQL("CREATE INDEX IF NOT EXISTS `index_personal_notes_updatedAt` ON `personal_notes` (`updatedAt`)")
        rawSql.execSQL(
            """
            CREATE TABLE `diagnostic_logs` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `workerName` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `eventsProcessed` INTEGER NOT NULL,
                `windowStart` INTEGER,
                `windowEnd` INTEGER,
                `errorMessage` TEXT,
                `durationMs` INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        rawSql.execSQL("CREATE INDEX `index_diagnostic_logs_timestamp` ON `diagnostic_logs` (`timestamp`)")
        rawSql.execSQL(
            """
            INSERT INTO `sleep_sessions`
            (`startTime`, `endTime`, `wakeDate`, `durationMinutes`, `confidenceScore`, `confidenceBreakdown`,
             `interruptionMinutes`, `interruptionCount`, `sessionType`, `dataCompleteness`, `detectionMethod`,
             `batteryLevelStart`, `batteryLevelEnd`, `zoneId`, `isManuallyEdited`, `isDeleted`, `deletedAt`, `createdAt`)
            VALUES (1000, 20000, '2026-12-23', 420, 80, 'Duration', 0, 0, 'PRIMARY_SLEEP', 'COMPLETE', 'SCREEN', NULL, 41, 'Asia/Kolkata', 0, 0, NULL, 20000)
            """.trimIndent(),
        )
        rawSql.version = 1
        rawSql.close()

        val migratedDb = Room.databaseBuilder(context, DaylightDatabase::class.java, dbName)
            .addMigrations(*com.daylight.app.core.database.DatabaseMigrations.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val sessions = migratedDb.sleepSessionDao().observeAllActive().first()
            assertEquals(1, sessions.size)
            assertEquals(41, sessions.first().batteryLevelEnd)

            migratedDb.batterySampleDao().insertIgnore(
                com.daylight.app.data.entities.BatterySampleEntity(
                    timestamp = 1_766_500_000_000L,
                    levelPercent = 65,
                    isCharging = false,
                    source = "MigrationTest",
                ),
            )
            assertEquals(65, migratedDb.batterySampleDao().getLatest()?.levelPercent)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun migration2To3_addsTimelineSegmentsColumnAndPreservesSessions() = runTest {
        val dbName = "migration_2_3_${System.nanoTime()}.db"
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val rawSql = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawSql.execSQL(
            """
            CREATE TABLE `sleep_sessions` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `startTime` INTEGER NOT NULL,
                `endTime` INTEGER NOT NULL,
                `wakeDate` TEXT NOT NULL,
                `durationMinutes` INTEGER NOT NULL,
                `confidenceScore` INTEGER NOT NULL,
                `confidenceBreakdown` TEXT NOT NULL,
                `interruptionMinutes` INTEGER NOT NULL,
                `interruptionCount` INTEGER NOT NULL,
                `sessionType` TEXT NOT NULL,
                `dataCompleteness` TEXT NOT NULL,
                `detectionMethod` TEXT NOT NULL,
                `batteryLevelStart` INTEGER,
                `batteryLevelEnd` INTEGER,
                `zoneId` TEXT NOT NULL,
                `isManuallyEdited` INTEGER NOT NULL,
                `isDeleted` INTEGER NOT NULL,
                `deletedAt` INTEGER,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        rawSql.execSQL("CREATE INDEX `index_sleep_sessions_wakeDate` ON `sleep_sessions` (`wakeDate`)")
        rawSql.execSQL("CREATE INDEX `index_sleep_sessions_startTime_endTime` ON `sleep_sessions` (`startTime`, `endTime`)")
        rawSql.execSQL("CREATE INDEX `index_sleep_sessions_isDeleted` ON `sleep_sessions` (`isDeleted`)")
        rawSql.execSQL("CREATE TABLE `daily_usage` (`date` TEXT NOT NULL PRIMARY KEY, `screenOnMinutes` INTEGER NOT NULL, `firstInteraction` INTEGER, `lastInteraction` INTEGER, `sessionCount` INTEGER NOT NULL, `phoneFreeMinutes` INTEGER NOT NULL, `dataCompleteness` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)")
        rawSql.execSQL("CREATE TABLE `hourly_usage` (`date` TEXT NOT NULL, `hourOfDay` INTEGER NOT NULL, `screenOnMinutes` INTEGER NOT NULL, `unlockCount` INTEGER NOT NULL, PRIMARY KEY(`date`, `hourOfDay`))")
        rawSql.execSQL("CREATE INDEX `index_hourly_usage_date` ON `hourly_usage` (`date`)")
        rawSql.execSQL("CREATE TABLE `app_usage` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` TEXT NOT NULL, `packageName` TEXT NOT NULL, `foregroundMinutes` INTEGER NOT NULL)")
        rawSql.execSQL("CREATE UNIQUE INDEX `index_app_usage_date_packageName` ON `app_usage` (`date`, `packageName`)")
        rawSql.execSQL("CREATE INDEX `index_app_usage_packageName` ON `app_usage` (`packageName`)")
        rawSql.execSQL("CREATE TABLE `screen_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `eventType` TEXT NOT NULL, `source` TEXT NOT NULL)")
        rawSql.execSQL("CREATE UNIQUE INDEX `index_screen_events_timestamp_eventType_source` ON `screen_events` (`timestamp`, `eventType`, `source`)")
        rawSql.execSQL("CREATE INDEX `index_screen_events_timestamp` ON `screen_events` (`timestamp`)")
        rawSql.execSQL("CREATE TABLE `battery_samples` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `levelPercent` INTEGER NOT NULL, `isCharging` INTEGER, `source` TEXT NOT NULL)")
        rawSql.execSQL("CREATE UNIQUE INDEX `index_battery_samples_timestamp` ON `battery_samples` (`timestamp`)")
        rawSql.execSQL("CREATE TABLE `personal_notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` TEXT NOT NULL, `sleepSessionId` INTEGER, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`sleepSessionId`) REFERENCES `sleep_sessions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        rawSql.execSQL("CREATE INDEX `index_personal_notes_date` ON `personal_notes` (`date`)")
        rawSql.execSQL("CREATE INDEX `index_personal_notes_sleepSessionId` ON `personal_notes` (`sleepSessionId`)")
        rawSql.execSQL("CREATE INDEX `index_personal_notes_updatedAt` ON `personal_notes` (`updatedAt`)")
        rawSql.execSQL("CREATE TABLE `diagnostic_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `workerName` TEXT NOT NULL, `status` TEXT NOT NULL, `eventsProcessed` INTEGER NOT NULL, `windowStart` INTEGER, `windowEnd` INTEGER, `errorMessage` TEXT, `durationMs` INTEGER NOT NULL)")
        rawSql.execSQL("CREATE INDEX `index_diagnostic_logs_timestamp` ON `diagnostic_logs` (`timestamp`)")
        rawSql.execSQL(
            """
            INSERT INTO `sleep_sessions`
            (`startTime`, `endTime`, `wakeDate`, `durationMinutes`, `confidenceScore`, `confidenceBreakdown`,
             `interruptionMinutes`, `interruptionCount`, `sessionType`, `dataCompleteness`, `detectionMethod`,
             `batteryLevelStart`, `batteryLevelEnd`, `zoneId`, `isManuallyEdited`, `isDeleted`, `deletedAt`, `createdAt`)
            VALUES (10000, 29800000, '2026-12-23', 480, 82, 'Duration', 0, 0, 'PRIMARY_SLEEP', 'COMPLETE', 'SCREEN_V1', 90, 82, 'Asia/Kolkata', 0, 0, NULL, 29800000)
            """.trimIndent(),
        )
        rawSql.version = 2
        rawSql.close()

        val migratedDb = Room.databaseBuilder(context, DaylightDatabase::class.java, dbName)
            .addMigrations(*com.daylight.app.core.database.DatabaseMigrations.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val sessions = migratedDb.sleepSessionDao().observeAllActive().first()
            assertEquals(1, sessions.size)
            assertEquals("", sessions.first().timelineSegments)

            migratedDb.sleepSessionDao().upsert(
                SleepSessionEntity(
                    startTime = 100_000L,
                    endTime = 20_000_000L,
                    wakeDate = "2026-12-24",
                    durationMinutes = 300,
                    confidenceScore = 76,
                    confidenceBreakdown = "Duration",
                    interruptionMinutes = 20,
                    interruptionCount = 1,
                    sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
                    dataCompleteness = DataCompleteness.COMPLETE.storageValue,
                    detectionMethod = "SCREEN_INACTIVITY_V2",
                    zoneId = "Asia/Kolkata",
                    createdAt = 20_000_000L,
                    timelineSegments = "S:100000-5000000;A:5000000-6200000;S:6200000-20000000",
                ),
            )
            val all = migratedDb.sleepSessionDao().observeAllActive().first()
            assertEquals(2, all.size)
            assertTrue(all.any { it.timelineSegments.contains("A:5000000-6200000") })
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun migration_3_to_4_addsHabitColumnsAppLimitsAndBoundedQueries() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "migration_3_4_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val rawSql = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawSql.execSQL(
            """
            CREATE TABLE `sleep_sessions` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `startTime` INTEGER NOT NULL,
                `endTime` INTEGER NOT NULL,
                `wakeDate` TEXT NOT NULL,
                `durationMinutes` INTEGER NOT NULL,
                `confidenceScore` INTEGER NOT NULL,
                `confidenceBreakdown` TEXT NOT NULL,
                `interruptionMinutes` INTEGER NOT NULL,
                `interruptionCount` INTEGER NOT NULL,
                `sessionType` TEXT NOT NULL,
                `dataCompleteness` TEXT NOT NULL,
                `detectionMethod` TEXT NOT NULL,
                `batteryLevelStart` INTEGER,
                `batteryLevelEnd` INTEGER,
                `zoneId` TEXT NOT NULL,
                `isManuallyEdited` INTEGER NOT NULL,
                `isDeleted` INTEGER NOT NULL,
                `deletedAt` INTEGER,
                `createdAt` INTEGER NOT NULL,
                `timelineSegments` TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        rawSql.execSQL("CREATE INDEX `index_sleep_sessions_wakeDate` ON `sleep_sessions` (`wakeDate`)")
        rawSql.execSQL("CREATE INDEX `index_sleep_sessions_startTime_endTime` ON `sleep_sessions` (`startTime`, `endTime`)")
        rawSql.execSQL("CREATE INDEX `index_sleep_sessions_isDeleted` ON `sleep_sessions` (`isDeleted`)")
        rawSql.execSQL("CREATE TABLE `daily_usage` (`date` TEXT NOT NULL PRIMARY KEY, `screenOnMinutes` INTEGER NOT NULL, `firstInteraction` INTEGER, `lastInteraction` INTEGER, `sessionCount` INTEGER NOT NULL, `phoneFreeMinutes` INTEGER NOT NULL, `dataCompleteness` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)")
        rawSql.execSQL("CREATE TABLE `hourly_usage` (`date` TEXT NOT NULL, `hourOfDay` INTEGER NOT NULL, `screenOnMinutes` INTEGER NOT NULL, `unlockCount` INTEGER NOT NULL, PRIMARY KEY(`date`, `hourOfDay`))")
        rawSql.execSQL("CREATE INDEX `index_hourly_usage_date` ON `hourly_usage` (`date`)")
        rawSql.execSQL("CREATE TABLE `app_usage` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` TEXT NOT NULL, `packageName` TEXT NOT NULL, `foregroundMinutes` INTEGER NOT NULL)")
        rawSql.execSQL("CREATE UNIQUE INDEX `index_app_usage_date_packageName` ON `app_usage` (`date`, `packageName`)")
        rawSql.execSQL("CREATE INDEX `index_app_usage_packageName` ON `app_usage` (`packageName`)")
        rawSql.execSQL("CREATE TABLE `screen_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `eventType` TEXT NOT NULL, `source` TEXT NOT NULL)")
        rawSql.execSQL("CREATE UNIQUE INDEX `index_screen_events_timestamp_eventType_source` ON `screen_events` (`timestamp`, `eventType`, `source`)")
        rawSql.execSQL("CREATE INDEX `index_screen_events_timestamp` ON `screen_events` (`timestamp`)")
        rawSql.execSQL("CREATE TABLE `battery_samples` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `levelPercent` INTEGER NOT NULL, `isCharging` INTEGER, `source` TEXT NOT NULL)")
        rawSql.execSQL("CREATE UNIQUE INDEX `index_battery_samples_timestamp` ON `battery_samples` (`timestamp`)")
        rawSql.execSQL("CREATE TABLE `personal_notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` TEXT NOT NULL, `sleepSessionId` INTEGER, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`sleepSessionId`) REFERENCES `sleep_sessions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        rawSql.execSQL("CREATE INDEX `index_personal_notes_date` ON `personal_notes` (`date`)")
        rawSql.execSQL("CREATE INDEX `index_personal_notes_sleepSessionId` ON `personal_notes` (`sleepSessionId`)")
        rawSql.execSQL("CREATE INDEX `index_personal_notes_updatedAt` ON `personal_notes` (`updatedAt`)")
        rawSql.execSQL("CREATE TABLE `diagnostic_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `workerName` TEXT NOT NULL, `status` TEXT NOT NULL, `eventsProcessed` INTEGER NOT NULL, `windowStart` INTEGER, `windowEnd` INTEGER, `errorMessage` TEXT, `durationMs` INTEGER NOT NULL)")
        rawSql.execSQL("CREATE INDEX `index_diagnostic_logs_timestamp` ON `diagnostic_logs` (`timestamp`)")
        rawSql.execSQL(
            """
            INSERT INTO `sleep_sessions`
            (`startTime`, `endTime`, `wakeDate`, `durationMinutes`, `confidenceScore`, `confidenceBreakdown`,
             `interruptionMinutes`, `interruptionCount`, `sessionType`, `dataCompleteness`, `detectionMethod`,
             `batteryLevelStart`, `batteryLevelEnd`, `zoneId`, `isManuallyEdited`, `isDeleted`, `deletedAt`, `createdAt`, `timelineSegments`)
            VALUES (10000, 29800000, '2026-12-23', 480, 82, 'Duration', 0, 0, 'PRIMARY_SLEEP', 'COMPLETE', 'SCREEN_V2', 90, 82, 'Asia/Kolkata', 0, 0, NULL, 29800000, 'S:10000-29800000')
            """.trimIndent(),
        )
        rawSql.version = 3
        rawSql.close()

        val migratedDb = Room.databaseBuilder(context, DaylightDatabase::class.java, dbName)
            .addMigrations(*com.daylight.app.core.database.DatabaseMigrations.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val sessions = migratedDb.sleepSessionDao().observeAllActive().first()
            assertEquals(1, sessions.size)
            assertEquals("S:10000-29800000", sessions.first().timelineSegments)
            assertNull(sessions.first().lastPreSleepAppPackage)
            assertNull(sessions.first().morningPickupDelayMinutes)

            migratedDb.appLimitDao().upsert(
                com.daylight.app.data.entities.AppLimitEntity(
                    packageName = "com.example.video",
                    dailyLimitMinutes = 45,
                    updatedAt = 29_900_000L,
                ),
            )
            assertEquals(45, migratedDb.appLimitDao().observeForPackage("com.example.video").first()?.dailyLimitMinutes)

            migratedDb.dailyUsageDao().upsertAll(
                listOf(
                    DailyUsageEntity("2026-09-01", 90, null, null, 4, 200, DataCompleteness.COMPLETE.storageValue, 1L),
                    DailyUsageEntity("2026-12-23", 120, null, null, 6, 300, DataCompleteness.COMPLETE.storageValue, 2L),
                ),
            )
            val boundedDaily = migratedDb.dailyUsageDao().observeSince("2026-10-01").first()
            assertEquals(listOf("2026-12-23"), boundedDaily.map { it.date })
            val boundedSleep = migratedDb.sleepSessionDao().observeActiveSince("2026-12-23").first()
            assertEquals(1, boundedSleep.size)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }
}
