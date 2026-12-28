package com.daylight.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.daylight.app.core.database.DaylightDatabase
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.HourlyUsageEntity
import com.daylight.app.data.entities.PersonalNoteEntity
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.domain.export.ExportSnapshot
import com.daylight.app.domain.export.LocalDataExporter
import com.daylight.app.domain.insights.InsightsEngine
import com.daylight.app.domain.sleep.DataCompleteness
import com.daylight.app.domain.sleep.SleepSessionType
import com.daylight.app.system.usage.AndroidPackageMetadataResolver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class InsightsAndExportTest {

    private lateinit var database: DaylightDatabase
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 23)
    private val timeProvider = object : TimeProvider {
        override fun nowMillis(): Long =
            ZonedDateTime.of(2026, 12, 23, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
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
    fun localBackupManager_roundTripPreservesDataIsIdempotentAndRespectsTombstones() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val sleepRepo = com.daylight.app.data.repository.RoomSleepRepository(database.sleepSessionDao(), timeProvider)
        val manager = com.daylight.app.domain.export.LocalBackupManager(
            context = context,
            database = database,
            sleepSessionDao = database.sleepSessionDao(),
            sleepRepository = sleepRepo,
            dailyUsageDao = database.dailyUsageDao(),
            hourlyUsageDao = database.hourlyUsageDao(),
            appUsageDao = database.appUsageDao(),
            personalNoteDao = database.personalNoteDao(),
            timeProvider = timeProvider,
        )

        val nightStart = ZonedDateTime.of(2026, 12, 22, 23, 30, 0, 0, zone).toInstant().toEpochMilli()
        val nightEnd = ZonedDateTime.of(2026, 12, 23, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        val encodedSegments = "S:$nightStart-${nightStart + 7_200_000L};A:${nightStart + 7_200_000L}-${nightStart + 8_100_000L};S:${nightStart + 8_100_000L}-$nightEnd"
        val activeSessionId = database.sleepSessionDao().upsert(
            SleepSessionEntity(
                startTime = nightStart,
                endTime = nightEnd,
                wakeDate = "2026-12-23",
                durationMinutes = 435,
                confidenceScore = 84,
                confidenceBreakdown = "Duration +35",
                interruptionMinutes = 15,
                interruptionCount = 1,
                sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
                dataCompleteness = DataCompleteness.COMPLETE.storageValue,
                detectionMethod = "SCREEN_INACTIVITY",
                batteryLevelStart = 88,
                batteryLevelEnd = 82,
                zoneId = zone.id,
                createdAt = nightEnd,
                timelineSegments = encodedSegments,
            ),
        )
        database.dailyUsageDao().upsert(
            DailyUsageEntity("2026-12-23", 180, nightEnd + 60_000L, nightEnd + 3_600_000L, 12, 120, "COMPLETE", nightEnd),
        )
        database.hourlyUsageDao().upsertAll(listOf(HourlyUsageEntity("2026-12-23", 9, 32, 4)))
        database.appUsageDao().upsertAll(listOf(AppUsageEntity(date = "2026-12-23", packageName = "com.whatsapp", foregroundMinutes = 45)))
        database.personalNoteDao().insert(
            PersonalNoteEntity(
                date = "2026-12-23",
                sleepSessionId = activeSessionId,
                title = "Routine",
                content = "Consistent bedtime",
                createdAt = nightEnd,
                updatedAt = nightEnd,
            ),
        )

        val backupJson = manager.buildBackupJson()

        val targetDb = Room.inMemoryDatabaseBuilder(context, DaylightDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val targetSleepRepo = com.daylight.app.data.repository.RoomSleepRepository(targetDb.sleepSessionDao(), timeProvider)
            val targetManager = com.daylight.app.domain.export.LocalBackupManager(
                context = context,
                database = targetDb,
                sleepSessionDao = targetDb.sleepSessionDao(),
                sleepRepository = targetSleepRepo,
                dailyUsageDao = targetDb.dailyUsageDao(),
                hourlyUsageDao = targetDb.hourlyUsageDao(),
                appUsageDao = targetDb.appUsageDao(),
                personalNoteDao = targetDb.personalNoteDao(),
                timeProvider = timeProvider,
            )

            val firstRestore = targetManager.restoreFromJson(backupJson).getOrThrow()
            assertEquals(1, firstRestore.sleepSessionsRestored)
            assertEquals(1, firstRestore.dailyUsageRestored)
            assertEquals(1, firstRestore.hourlyUsageRestored)
            assertEquals(1, firstRestore.appUsageRestored)
            assertEquals(1, firstRestore.notesRestored)
            assertEquals(0, firstRestore.skippedDuplicatesOrDeleted)

            val repeatRestore = targetManager.restoreFromJson(backupJson).getOrThrow()
            assertEquals(0, repeatRestore.totalRestored)
            assertEquals(5, repeatRestore.skippedDuplicatesOrDeleted)

            val restoredSession = targetDb.sleepSessionDao().observeAllActive().first().single()
            assertEquals(encodedSegments, restoredSession.timelineSegments)
            targetSleepRepo.softDeleteSession(restoredSession.id)
            val tombstoneRestore = targetManager.restoreFromJson(backupJson).getOrThrow()
            assertEquals(0, tombstoneRestore.sleepSessionsRestored)
            assertTrue(targetDb.sleepSessionDao().observeAllActive().first().isEmpty())
        } finally {
            targetDb.close()
        }
    }

    @Test
    fun localBackupManager_rejectsMalformedWrongVersionAndOversizedPayloads() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val sleepRepo = com.daylight.app.data.repository.RoomSleepRepository(database.sleepSessionDao(), timeProvider)
        val manager = com.daylight.app.domain.export.LocalBackupManager(
            context = context,
            database = database,
            sleepSessionDao = database.sleepSessionDao(),
            sleepRepository = sleepRepo,
            dailyUsageDao = database.dailyUsageDao(),
            hourlyUsageDao = database.hourlyUsageDao(),
            appUsageDao = database.appUsageDao(),
            personalNoteDao = database.personalNoteDao(),
            timeProvider = timeProvider,
        )

        assertTrue(manager.restoreFromJson("{broken-json").isFailure)
        assertTrue(manager.restoreFromJson("""{"formatVersion":99,"sleepSessions":[]}""").isFailure)
        val oversized = "a".repeat(com.daylight.app.domain.export.LocalBackupManager.MAX_BACKUP_BYTES + 16)
        assertTrue(manager.restoreFromJson(oversized).isFailure)
    }

    @Test
    fun insightsEngine_neverClaimsWeeklyTrendsFromSingleDayAndIgnoresNapsInScheduleConsistency() {
        val engine = InsightsEngine()
        val singleDayUsage = listOf(
            DailyUsageEntity("2026-12-23", 120, null, null, 4, 300, DataCompleteness.COMPLETE.storageValue, 100L),
        )
        val singleNap = listOf(
            SleepSessionEntity(
                id = 1L,
                startTime = ZonedDateTime.of(2026, 12, 23, 13, 0, 0, 0, zone).toInstant().toEpochMilli(),
                endTime = ZonedDateTime.of(2026, 12, 23, 16, 15, 0, 0, zone).toInstant().toEpochMilli(),
                wakeDate = "2026-12-23",
                durationMinutes = 195,
                confidenceScore = 40,
                confidenceBreakdown = "",
                interruptionMinutes = 0,
                interruptionCount = 0,
                sessionType = SleepSessionType.NAP.storageValue,
                dataCompleteness = DataCompleteness.COMPLETE.storageValue,
                detectionMethod = "TEST",
                zoneId = zone.id,
                createdAt = 100L,
            ),
        )

        val items = engine.generateInsights(
            sleepSessions = singleNap,
            dailyUsages = singleDayUsage,
            hourlyUsages = emptyList(),
            topWeeklyAppName = null,
            topWeeklyAppMinutes = null,
            today = today,
            zoneId = zone,
        )

        val weeklySleep = items.first { it.id == "sleep_weekly_avg" }
        val consistency = items.first { it.id == "sleep_consistency" }
        val dailyAvg = items.first { it.id == "wellbeing_daily_avg" }
        assertFalse(weeklySleep.isAvailable)
        assertFalse(consistency.isAvailable)
        assertFalse(dailyAvg.isAvailable)
        assertEquals(InsightsEngine.INSUFFICIENT_DATA_MESSAGE, weeklySleep.detail)
    }

    @Test
    fun insightsEngine_computesMultiDayInsightsDeterministically() {
        val engine = InsightsEngine()
        val sleepSessions = (19..22).map { day ->
            SleepSessionEntity(
                id = day.toLong(),
                startTime = ZonedDateTime.of(2026, 12, day, 23, 0, 0, 0, zone).toInstant().toEpochMilli(),
                endTime = ZonedDateTime.of(2026, 12, day + 1, 7, 0, 0, 0, zone).toInstant().toEpochMilli(),
                wakeDate = "2026-12-${day + 1}",
                durationMinutes = 480,
                confidenceScore = 85,
                confidenceBreakdown = "",
                interruptionMinutes = 0,
                interruptionCount = 0,
                sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
                dataCompleteness = DataCompleteness.COMPLETE.storageValue,
                detectionMethod = "TEST",
                zoneId = zone.id,
                createdAt = 100L,
            )
        }
        val dailies = listOf(
            DailyUsageEntity("2026-12-23", 100, 1_000L, 2_000L, 5, 420, DataCompleteness.COMPLETE.storageValue, 1L),
            DailyUsageEntity("2026-12-22", 200, 1_100L, 2_100L, 8, 300, DataCompleteness.COMPLETE.storageValue, 1L),
        )
        val hourly = listOf(
            HourlyUsageEntity("2026-12-23", 20, 60, 2),
            HourlyUsageEntity("2026-12-23", 23, 25, 1),
        )

        val items = engine.generateInsights(
            sleepSessions = sleepSessions,
            dailyUsages = dailies,
            hourlyUsages = hourly,
            topWeeklyAppName = "YouTube",
            topWeeklyAppMinutes = 95,
            today = today,
            zoneId = zone,
        )

        assertTrue(items.first { it.id == "sleep_weekly_avg" }.isAvailable)
        assertEquals("8h", items.first { it.id == "sleep_weekly_avg" }.headlineValue)
        assertEquals("High bedtime", items.first { it.id == "sleep_consistency" }.headlineValue)
        assertEquals("-50%", items.first { it.id == "wellbeing_vs_yesterday" }.headlineValue)
        assertEquals("YouTube", items.first { it.id == "wellbeing_top_app" }.headlineValue)
    }

    @Test
    fun localDataExporter_generatesSafeCsvAndValidPdfLocally() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = com.daylight.app.core.preferences.DataStoreUserPreferencesRepository(
            androidx.datastore.preferences.core.PreferenceDataStoreFactory.create {
                context.filesDir.resolve("export_test_${System.nanoTime()}.preferences_pb")
            },
        )
        val exporter = LocalDataExporter(
            context = context,
            sleepSessionDao = database.sleepSessionDao(),
            dailyUsageDao = database.dailyUsageDao(),
            appUsageDao = database.appUsageDao(),
            personalNoteDao = database.personalNoteDao(),
            hourlyUsageDao = database.hourlyUsageDao(),
            preferencesRepository = prefs,
            packageMetadataResolver = AndroidPackageMetadataResolver(context),
            timeProvider = timeProvider,
        )

        val snapshot = ExportSnapshot(
            exportedAtMillis = timeProvider.nowMillis(),
            zoneId = zone,
            sleepSessions = listOf(
                SleepSessionEntity(
                    id = 1L,
                    startTime = 1_000L,
                    endTime = 29_800_000L,
                    wakeDate = "2026-12-23",
                    durationMinutes = 480,
                    confidenceScore = 60,
                    confidenceBreakdown = "",
                    interruptionMinutes = 0,
                    interruptionCount = 0,
                    sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
                    dataCompleteness = DataCompleteness.COMPLETE.storageValue,
                    detectionMethod = "TEST",
                    zoneId = zone.id,
                    createdAt = 29_900_000L,
                ),
            ),
            dailyUsages = listOf(
                DailyUsageEntity("2026-12-23", 120, 100L, 200L, 4, 480, DataCompleteness.COMPLETE.storageValue, 300L),
            ),
            appUsages = listOf(
                AppUsageEntity(1L, "2026-12-23", "com.example.app", 45) to "Example App",
            ),
            notes = listOf(
                PersonalNoteEntity(1L, "2026-12-23", 1L, "=FormulaCheck", "Normal note", 100L, 100L),
            ),
        )

        val csv = exporter.buildCsvContent(snapshot)
        assertTrue(csv.contains("\"SLEEP\",\"PRIMARY_SLEEP\""))
        assertTrue(csv.contains("\"DAILY_USAGE\",\"SCREEN_ON\""))
        assertTrue(csv.contains("\"'=FormulaCheck\""))

        val pdfLines = exporter.buildPdfReportLines(snapshot)
        assertTrue(pdfLines.any { it.text.contains("Daylight — Offline Personal Report") })
        assertTrue(pdfLines.any { it.text.contains("not medical diagnoses") })
        assertTrue(pdfLines.any { it.text.contains("PRIMARY_SLEEP") })
        assertTrue(pdfLines.any { it.text.contains("Example App") })
        assertTrue(pdfLines.any { it.text.contains("FormulaCheck") })
    }

    @Test
    fun localDataExporter_neutralizesTabbedAndSpacedFormulasWrapsNotesAndDoesNotDropAt30Rows() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = com.daylight.app.core.preferences.DataStoreUserPreferencesRepository(
            androidx.datastore.preferences.core.PreferenceDataStoreFactory.create {
                context.filesDir.resolve("export_wrap_${System.nanoTime()}.preferences_pb")
            },
        )
        val exporter = LocalDataExporter(
            context = context,
            sleepSessionDao = database.sleepSessionDao(),
            dailyUsageDao = database.dailyUsageDao(),
            appUsageDao = database.appUsageDao(),
            personalNoteDao = database.personalNoteDao(),
            hourlyUsageDao = database.hourlyUsageDao(),
            preferencesRepository = prefs,
            packageMetadataResolver = AndroidPackageMetadataResolver(context),
            timeProvider = timeProvider,
        )

        val longNoteContent = "First line observation about sleeping late after finishing reading " +
            "an unexpectedly long technical book chapter\nSecond line mentions 2x coffee intake at 4 PM."
        val manyDaily = (1..45).map { idx ->
            DailyUsageEntity("2026-11-${idx.toString().padStart(2, '0')}", idx * 3, 100L, 200L, 2, 300, DataCompleteness.COMPLETE.storageValue, 1L)
        }

        val snapshot = ExportSnapshot(
            exportedAtMillis = timeProvider.nowMillis(),
            zoneId = zone,
            sleepSessions = emptyList(),
            dailyUsages = manyDaily,
            appUsages = emptyList(),
            notes = listOf(
                PersonalNoteEntity(1L, "2026-12-23", null, "\t=SUM(A1:A2)", "  +CMD|'/C calc'", 100L, 100L),
                PersonalNoteEntity(2L, "2026-12-23", null, "Long Note", longNoteContent, 200L, 200L),
            ),
        )

        val csv = exporter.buildCsvContent(snapshot)
        assertTrue(csv.contains("\"'\t=SUM(A1:A2)\""))
        assertTrue(csv.contains("\"'  +CMD|'/C calc'\""))

        val pdfLines = exporter.buildPdfReportLines(snapshot)
        assertTrue(pdfLines.any { it.text.contains("2026-11-45") })
        assertTrue(pdfLines.all { it.text.length <= 90 })
        assertTrue(pdfLines.any { it.text.contains("Second line mentions") })
    }

    @Test
    fun insightsEngine_computesStreaksAndHabitInsightsAndExporterProducesSummaryTimelineBars() = runTest {
        val engine = InsightsEngine()
        val dailies = listOf(
            DailyUsageEntity("2026-12-23", 120, 100L, 200L, 5, 300, DataCompleteness.COMPLETE.storageValue, 1L),
            DailyUsageEntity("2026-12-22", 150, 100L, 200L, 6, 300, DataCompleteness.COMPLETE.storageValue, 1L),
            DailyUsageEntity("2026-12-21", 170, 100L, 200L, 4, 300, DataCompleteness.COMPLETE.storageValue, 1L),
            DailyUsageEntity("2026-12-20", 240, 100L, 200L, 8, 200, DataCompleteness.COMPLETE.storageValue, 1L),
        )
        val sessions = (20..22).map { day ->
            SleepSessionEntity(
                id = day.toLong(),
                startTime = ZonedDateTime.of(2026, 12, day, 23, 0, 0, 0, zone).toInstant().toEpochMilli(),
                endTime = ZonedDateTime.of(2026, 12, day + 1, 7, 15, 0, 0, zone).toInstant().toEpochMilli(),
                wakeDate = "2026-12-${day + 1}",
                durationMinutes = 495,
                confidenceScore = 88,
                confidenceBreakdown = "Duration",
                interruptionMinutes = 15,
                interruptionCount = 1,
                sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
                dataCompleteness = DataCompleteness.COMPLETE.storageValue,
                detectionMethod = "SCREEN_INACTIVITY_V2",
                zoneId = zone.id,
                createdAt = 100L,
                timelineSegments = "S:1000-2000;A:2000-2900;S:2900-5000",
                lastPreSleepAppPackage = "com.example.youtube",
                firstPostWakeAppPackage = "com.example.whatsapp",
                morningPickupDelayMinutes = 9,
            )
        }
        val streaks = engine.computeGoalStreaks(
            dailyUsages = dailies,
            sleepSessions = sessions,
            dailyScreenGoalMinutes = 180,
            sleepGoalMinutes = 480,
            today = today,
        )
        assertEquals(3, streaks.screenGoalStreakDays)
        assertEquals(3, streaks.sleepGoalStreakNights)

        val items = engine.generateInsights(
            sleepSessions = sessions,
            dailyUsages = dailies,
            hourlyUsages = emptyList(),
            topWeeklyAppName = "YouTube",
            topWeeklyAppMinutes = 95,
            today = today,
            zoneId = zone,
            resolveAppName = { pkg -> if (pkg.contains("youtube")) "YouTube" else "WhatsApp" },
        )
        val preSleep = items.first { it.id == "wellbeing_presleep_app" }
        val morningPickup = items.first { it.id == "sleep_morning_pickup" }
        assertTrue(preSleep.isAvailable)
        assertEquals("YouTube", preSleep.headlineValue)
        assertTrue(morningPickup.isAvailable)
        assertEquals("9m wait", morningPickup.headlineValue)

        // Backup roundtrip preserves appLimits and habit columns
        val context: Context = ApplicationProvider.getApplicationContext()
        val sleepRepo = com.daylight.app.data.repository.RoomSleepRepository(database.sleepSessionDao(), timeProvider)
        database.sleepSessionDao().upsertAll(sessions)
        database.appLimitDao().upsert(com.daylight.app.data.entities.AppLimitEntity("com.example.youtube", 60, 500L))
        val backupMgr = com.daylight.app.domain.export.LocalBackupManager(
            context, database, database.sleepSessionDao(), sleepRepo, database.dailyUsageDao(),
            database.hourlyUsageDao(), database.appUsageDao(), database.personalNoteDao(), timeProvider,
        )
        val json = backupMgr.buildBackupJson()
        val db2 = Room.inMemoryDatabaseBuilder(context, DaylightDatabase::class.java).allowMainThreadQueries().build()
        try {
            val repo2 = com.daylight.app.data.repository.RoomSleepRepository(db2.sleepSessionDao(), timeProvider)
            val restore2 = com.daylight.app.domain.export.LocalBackupManager(
                context, db2, db2.sleepSessionDao(), repo2, db2.dailyUsageDao(),
                db2.hourlyUsageDao(), db2.appUsageDao(), db2.personalNoteDao(), timeProvider,
            ).restoreFromJson(json).getOrThrow()
            assertEquals(1, restore2.appLimitsRestored)
            assertEquals(60, db2.appLimitDao().observeForPackage("com.example.youtube").first()?.dailyLimitMinutes)
            assertEquals("com.example.youtube", db2.sleepSessionDao().observeAllActive().first().first().lastPreSleepAppPackage)
        } finally {
            db2.close()
        }

        // Range filtering and CSV + PDF structure (Summary, Night timeline, Habit rows, Proportional bars)
        database.sleepSessionDao().upsert(
            SleepSessionEntity(
                startTime = 1_000_000L,
                endTime = 20_000_000L,
                wakeDate = "2026-10-01",
                durationMinutes = 300,
                confidenceScore = 70,
                confidenceBreakdown = "Duration",
                interruptionMinutes = 0,
                interruptionCount = 0,
                sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
                dataCompleteness = DataCompleteness.COMPLETE.storageValue,
                detectionMethod = "OLD",
                zoneId = zone.id,
                createdAt = 100L,
            ),
        )
        val prefs = com.daylight.app.core.preferences.DataStoreUserPreferencesRepository(
            androidx.datastore.preferences.core.PreferenceDataStoreFactory.create {
                context.filesDir.resolve("export_range_${System.nanoTime()}.preferences_pb")
            },
        )
        val exporter = LocalDataExporter(
            context, database.sleepSessionDao(), database.dailyUsageDao(), database.appUsageDao(),
            database.personalNoteDao(), database.hourlyUsageDao(), prefs, AndroidPackageMetadataResolver(context), timeProvider,
        )
        val filtered = exporter.collectSnapshot(com.daylight.app.domain.export.ExportRange.LAST_7_DAYS)
        assertTrue(filtered.sleepSessions.none { it.wakeDate == "2026-10-01" })
        val csv = exporter.buildCsvContent(filtered)
        assertTrue(csv.contains("# Range,\"Last 7 days\""))
        assertTrue(csv.contains("morningPickup=9m"))
        val lines = exporter.buildPdfReportLines(filtered)
        assertTrue(lines.any { it.text.contains("Executive Summary") })
        assertTrue(lines.any { it.text.contains("Last app before bed") })
        assertTrue(lines.any { it.text.contains("Morning pickup: 9m") })
        assertTrue(lines.any { it.text.contains("Night timeline") })
        assertTrue(lines.any { it.barProgress != null })
        assertTrue(lines.all { it.text.length <= 90 })
    }
}
