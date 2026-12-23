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
        val exporter = LocalDataExporter(
            context = context,
            sleepSessionDao = database.sleepSessionDao(),
            dailyUsageDao = database.dailyUsageDao(),
            appUsageDao = database.appUsageDao(),
            personalNoteDao = database.personalNoteDao(),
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
        val exporter = LocalDataExporter(
            context = context,
            sleepSessionDao = database.sleepSessionDao(),
            dailyUsageDao = database.dailyUsageDao(),
            appUsageDao = database.appUsageDao(),
            personalNoteDao = database.personalNoteDao(),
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
}
