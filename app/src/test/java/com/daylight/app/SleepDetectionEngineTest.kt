package com.daylight.app

import com.daylight.app.data.entities.ScreenEventEntity
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.domain.sleep.DataCompleteness
import com.daylight.app.domain.sleep.SleepDetectionEngine
import com.daylight.app.domain.sleep.SleepSessionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SleepDetectionEngineTest {

    private val engine = SleepDetectionEngine()
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun ts(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0, z: ZoneId = zone): Long =
        ZonedDateTime.of(year, month, day, hour, minute, second, 0, z).toInstant().toEpochMilli()

    private fun ev(t: Long, type: String, source: String = "android"): ScreenEventEntity =
        ScreenEventEntity(timestamp = t, eventType = type, source = source)

    @Test
    fun overnightInactivity_11pmTo7am_detectedAsPrimarySleepWithHonestColdStartConfidence() {
        val events = listOf(
            ev(ts(2026, 12, 22, 22, 50), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_KEYGUARD_SHOWN),
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 7, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 23, 7, 0, 5), SleepDetectionEngine.EVENT_KEYGUARD_HIDDEN),
        )
        val result = engine.detectSleepWindows(events, emptyList(), zone, ts(2026, 12, 23, 9, 0))

        assertEquals(1, result.size)
        val s = result.first()
        assertEquals(SleepSessionType.PRIMARY_SLEEP, s.sessionType)
        assertEquals(480, s.durationMinutes)
        assertEquals("2026-12-23", s.wakeDate)
        assertEquals(DataCompleteness.COMPLETE, s.dataCompleteness)
        // Cold start: 35 (duration) + 0 (no history) + 15 (overnight) + 10 (supporting) = 60 (Medium)
        assertEquals(60, s.confidenceScore)
        assertTrue(s.confidenceBreakdown.contains("not medical sleep"))
    }

    @Test
    fun overnightWithBaselineHistory_achievesHighConfidence() {
        val history = listOf(19, 20, 21).map { day ->
            SleepSessionEntity(
                id = day.toLong(),
                startTime = ts(2026, 12, day, 23, 5),
                endTime = ts(2026, 12, day + 1, 7, 5),
                wakeDate = "2026-12-${day + 1}",
                durationMinutes = 480,
                confidenceScore = 60,
                confidenceBreakdown = "",
                interruptionMinutes = 0,
                interruptionCount = 0,
                sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
                dataCompleteness = DataCompleteness.COMPLETE.storageValue,
                detectionMethod = "TEST",
                zoneId = zone.id,
                createdAt = ts(2026, 12, day + 1, 7, 10),
            )
        }
        val events = listOf(
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_KEYGUARD_SHOWN),
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 7, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )

        val result = engine.detectSleepWindows(events, history, zone, ts(2026, 12, 23, 8, 0))
        assertEquals(100, result.first().confidenceScore)
    }

    @Test
    fun shortInterruption2Minutes_mergesIntoEstimatedWindowWhilePreservingCounts() {
        // PRD 6.2.4 exact example: 11:20 PM -> 2:15 AM (175m sleep) + 2m wake + 2:17 AM -> 7:10 AM (293m sleep)
        val events = listOf(
            ev(ts(2026, 12, 22, 23, 20), SleepDetectionEngine.EVENT_KEYGUARD_SHOWN),
            ev(ts(2026, 12, 22, 23, 20), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 2, 15), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 23, 2, 15, 5), SleepDetectionEngine.EVENT_KEYGUARD_HIDDEN),
            ev(ts(2026, 12, 23, 2, 17), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 7, 10), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        val result = engine.detectSleepWindows(events, emptyList(), zone, ts(2026, 12, 23, 8, 0))

        assertEquals(1, result.size)
        val s = result.first()
        assertEquals(ts(2026, 12, 22, 23, 20), s.startTime)
        assertEquals(ts(2026, 12, 23, 7, 10), s.endTime)
        assertEquals(468, s.durationMinutes)
        assertEquals(1, s.interruptionCount)
        assertEquals(2, s.interruptionMinutes)
        assertEquals(3, s.segments.size)
    }

    @Test
    fun transientWakeUnder30s_onlyIgnoredWhenKeyguardEvidenceSupportsIt() {
        // Device emits keyguard events -> 10s screen flash without KEYGUARD_HIDDEN or USER_INTERACTION is ignored cleanly
        val withKeyguardEvidence = listOf(
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_KEYGUARD_SHOWN),
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 1, 30, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 23, 1, 30, 10), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 7, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        val resWithKeyguard = engine.detectSleepWindows(withKeyguardEvidence, emptyList(), zone, ts(2026, 12, 23, 8, 0))
        assertEquals(0, resWithKeyguard.first().interruptionCount)

        // Device WITHOUT any keyguard telemetry in stream -> retains uncertainty (counts as short interruption rather than assuming lockscreen stayed locked)
        val withoutKeyguardEvidence = listOf(
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 1, 30, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 23, 1, 30, 20), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 7, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        val resWithoutKeyguard = engine.detectSleepWindows(withoutKeyguardEvidence, emptyList(), zone, ts(2026, 12, 23, 8, 0))
        assertEquals(1, resWithoutKeyguard.first().interruptionCount)
    }

    @Test
    fun cumulativeInterruptionBudgetOver10Min_stopsMerging() {
        // Three 4-minute interruptions = 12m total (> 10m budget), so final segment stays split
        val events = listOf(
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 1, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 23, 1, 4), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 2, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 23, 2, 4), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 3, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 23, 3, 4), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 7, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        val result = engine.detectSleepWindows(events, emptyList(), zone, ts(2026, 12, 23, 8, 0))
        // First 3 blocks merged = 23:00 to 03:00 (232m net sleep, 8m interrupted); last block 03:04 to 07:00 (236m)
        assertEquals(2, result.size)
        assertTrue(result.all { it.interruptionMinutes <= 10 })
    }

    @Test
    fun extendedNightUsage_doesNotMergeAcross60MinuteActiveSession() {
        val events = listOf(
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 1, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE), // 2h inactive (<3h)
            ev(ts(2026, 12, 23, 2, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE), // 1h active
            ev(ts(2026, 12, 23, 7, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE), // 5h inactive
        )
        val result = engine.detectSleepWindows(events, emptyList(), zone, ts(2026, 12, 23, 8, 0))
        assertEquals(1, result.size)
        assertEquals(300, result.first().durationMinutes)
    }

    @Test
    fun midNightPhoneWake25Minutes_calculatesNetHoursAndPreservesTimeline() {
        // Slept 11:30 PM -> 2:00 AM (150m), used phone 2:00 AM -> 2:25 AM (25m), slept 2:25 AM -> 7:00 AM (275m)
        val events = listOf(
            ev(ts(2026, 12, 22, 23, 30), SleepDetectionEngine.EVENT_KEYGUARD_SHOWN),
            ev(ts(2026, 12, 22, 23, 30), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 2, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 23, 2, 0, 5), SleepDetectionEngine.EVENT_KEYGUARD_HIDDEN),
            ev(ts(2026, 12, 23, 2, 25), SleepDetectionEngine.EVENT_KEYGUARD_SHOWN),
            ev(ts(2026, 12, 23, 2, 25), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 7, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        val result = engine.detectSleepWindows(events, emptyList(), zone, ts(2026, 12, 23, 8, 0))

        assertEquals(1, result.size)
        val session = result.first()
        assertEquals(SleepSessionType.PRIMARY_SLEEP, session.sessionType)
        assertEquals(425, session.durationMinutes) // 150m + 275m = 7h 05m actual net sleep (excludes 25m phone wake)
        assertEquals(25, session.interruptionMinutes)
        assertEquals(1, session.interruptionCount)
        assertEquals(3, session.segments.size)
        assertEquals(150, session.segments[0].durationMinutes)
        assertEquals(com.daylight.app.domain.sleep.SleepSegmentType.AWAKE_PHONE, session.segments[1].type)
        assertEquals(25, session.segments[1].durationMinutes)
        assertEquals(275, session.segments[2].durationMinutes)

        val encoded = com.daylight.app.domain.sleep.SleepTimelineCodec.encode(session.segments)
        assertEquals(session.segments, com.daylight.app.domain.sleep.SleepTimelineCodec.decode(encoded))
    }

    @Test
    fun multipleExtendedMidNightWakes_andFullMorningBreakRespectBoundaries() {
        // Two nocturnal wakes (15m + 20m) within 90m budget -> 5 chronological timeline segments
        val multiWakeEvents = listOf(
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 1, 30), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 23, 1, 45), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 4, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 23, 4, 20), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 7, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        val multiResult = engine.detectSleepWindows(multiWakeEvents, emptyList(), zone, ts(2026, 12, 23, 8, 0))
        assertEquals(1, multiResult.size)
        val multiSession = multiResult.first()
        assertEquals(445, multiSession.durationMinutes) // 150 + 135 + 160
        assertEquals(35, multiSession.interruptionMinutes)
        assertEquals(2, multiSession.interruptionCount)
        assertEquals(5, multiSession.segments.size)

        // Awake 2h in the morning (5:30 -> 7:30 AM) before resting again must NOT merge into 11 PM sleep
        val morningAwakeEvents = listOf(
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 5, 30), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            ev(ts(2026, 12, 23, 7, 30), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 9, 30), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        val morningResult = engine.detectSleepWindows(morningAwakeEvents, emptyList(), zone, ts(2026, 12, 23, 10, 0))
        assertEquals(1, morningResult.size)
        assertEquals(390, morningResult.first().durationMinutes)
    }

    @Test
    fun deviceShutdownAndAbruptBatteryDepletion_neverCountedAsSleep() {
        // Case A: Explicit shutdown 11:30 PM -> startup 7:30 AM
        val shutdownEvents = listOf(
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 22, 23, 30), SleepDetectionEngine.EVENT_DEVICE_SHUTDOWN),
            ev(ts(2026, 12, 23, 7, 30), SleepDetectionEngine.EVENT_DEVICE_STARTUP),
            ev(ts(2026, 12, 23, 7, 31), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        assertTrue(engine.detectSleepWindows(shutdownEvents, emptyList(), zone, ts(2026, 12, 23, 8, 0)).isEmpty())

        // Case B: Abrupt battery depletion (NO DEVICE_SHUTDOWN, only DEVICE_STARTUP at 8 AM)
        val batteryDeadEvents = listOf(
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 8, 0), SleepDetectionEngine.EVENT_DEVICE_STARTUP),
            ev(ts(2026, 12, 23, 8, 1), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        assertTrue(engine.detectSleepWindows(batteryDeadEvents, emptyList(), zone, ts(2026, 12, 23, 9, 0)).isEmpty())
    }

    @Test
    fun deviceRestartMidNight_neverMergesAcrossRebootGap() {
        val events = listOf(
            ev(ts(2026, 12, 22, 23, 0), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 3, 0), SleepDetectionEngine.EVENT_DEVICE_SHUTDOWN),
            ev(ts(2026, 12, 23, 3, 2), SleepDetectionEngine.EVENT_DEVICE_STARTUP),
            ev(ts(2026, 12, 23, 7, 0), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        val result = engine.detectSleepWindows(events, emptyList(), zone, ts(2026, 12, 23, 8, 0))
        // Two separate ~4h blocks marked INTERRUPTED, never merged into an 8h block
        assertEquals(2, result.size)
        assertTrue(result.all { it.dataCompleteness == DataCompleteness.INTERRUPTED })
        assertTrue(result.none { it.durationMinutes > 250 })
    }

    @Test
    fun daytimeNapAndMultipleSessions_separatesPrimarySleepFromNap() {
        val events = listOf(
            // Overnight 11:30 PM -> 6:30 AM (7h)
            ev(ts(2026, 12, 22, 23, 30), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 6, 30), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
            // Daytime nap 1:15 PM -> 4:30 PM (3h 15m = 195m)
            ev(ts(2026, 12, 23, 13, 15), SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(ts(2026, 12, 23, 16, 30), SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        val result = engine.detectSleepWindows(events, emptyList(), zone, ts(2026, 12, 23, 18, 0))

        assertEquals(2, result.size)
        val nap = result.first { it.sessionType == SleepSessionType.NAP }
        val primary = result.first { it.sessionType == SleepSessionType.PRIMARY_SLEEP }
        assertEquals(195, nap.durationMinutes)
        assertEquals(420, primary.durationMinutes)
        assertTrue(primary.confidenceScore > nap.confidenceScore)
    }

    @Test
    fun timezoneTransitionAndMissingEvents_preserveExactDurationAndNeverFabricate() {
        val london = ZoneId.of("Europe/London")
        val startUtc = ts(2026, 12, 22, 23, 0, z = zone) // 17:30 London
        val endUtc = startUtc + 8L * 3_600_000L // 8 hours later
        val events = listOf(
            ev(startUtc, SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE),
            ev(endUtc, SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE),
        )
        val res = engine.detectSleepWindows(events, emptyList(), london, endUtc + 60_000L)
        assertEquals(1, res.size)
        assertEquals(480, res.first().durationMinutes)
        assertEquals("Europe/London", res.first().zoneId)

        // Incomplete single event stream -> empty, never fabricated
        val single = listOf(ev(startUtc, SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE))
        assertTrue(engine.detectSleepWindows(single, emptyList(), zone, endUtc).isEmpty())
    }
}
