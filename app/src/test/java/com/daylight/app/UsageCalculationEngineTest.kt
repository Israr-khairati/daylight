package com.daylight.app

import com.daylight.app.domain.sleep.DataCompleteness
import com.daylight.app.domain.usage.RawUsageEvent
import com.daylight.app.domain.usage.UsageCalculationEngine
import com.daylight.app.domain.usage.UsageEventTypes
import com.daylight.app.domain.usage.UsageMetricsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class UsageCalculationEngineTest {

    private val engine = UsageCalculationEngine()
    private val istZone = ZoneId.of("Asia/Kolkata")

    private fun epoch(year: Int, month: Int, day: Int, hour: Int, minute: Int, zone: ZoneId = istZone): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun dailyAndAppUsage_calculatesMetricsAndClampsAppAtScreenOff() {
        val day = LocalDate.of(2026, 12, 23)
        val events = listOf(
            // Session 1: 09:00 - 09:30 (30m screen on), YouTube 20m, SystemUI 2m (excluded)
            RawUsageEvent(epoch(2026, 12, 23, 9, 0), UsageEventTypes.SCREEN_INTERACTIVE, "android"),
            RawUsageEvent(epoch(2026, 12, 23, 9, 0), UsageEventTypes.KEYGUARD_HIDDEN, "android"),
            RawUsageEvent(epoch(2026, 12, 23, 9, 0), UsageEventTypes.ACTIVITY_RESUMED, "com.android.systemui"),
            RawUsageEvent(epoch(2026, 12, 23, 9, 2), UsageEventTypes.ACTIVITY_PAUSED, "com.android.systemui"),
            RawUsageEvent(epoch(2026, 12, 23, 9, 5), UsageEventTypes.ACTIVITY_RESUMED, "com.google.android.youtube"),
            RawUsageEvent(epoch(2026, 12, 23, 9, 25), UsageEventTypes.ACTIVITY_PAUSED, "com.google.android.youtube"),
            RawUsageEvent(epoch(2026, 12, 23, 9, 30), UsageEventTypes.SCREEN_NON_INTERACTIVE, "android"),
            // Phone-free break: 09:30 - 12:00 (150m)
            // Session 2: 12:00 - 12:15 (15m screen on), WhatsApp starts at 12:02 without ACTIVITY_PAUSED -> clamped at 12:15!
            RawUsageEvent(epoch(2026, 12, 23, 12, 0), UsageEventTypes.SCREEN_INTERACTIVE, "android"),
            RawUsageEvent(epoch(2026, 12, 23, 12, 2), UsageEventTypes.ACTIVITY_RESUMED, "com.whatsapp"),
            RawUsageEvent(epoch(2026, 12, 23, 12, 15), UsageEventTypes.SCREEN_NON_INTERACTIVE, "android"),
        )
        val now = epoch(2026, 12, 23, 13, 0)

        val result = engine.calculate(events, listOf(day), istZone, now)

        assertEquals(1, result.dailyUsages.size)
        val daily = result.dailyUsages.first()
        assertEquals(45, daily.screenOnMinutes)
        assertEquals(2, daily.sessionCount)
        assertEquals(150, daily.phoneFreeMinutes)
        assertEquals(epoch(2026, 12, 23, 9, 0), daily.firstInteraction)
        assertEquals(epoch(2026, 12, 23, 12, 15), daily.lastInteraction)

        // SystemUI excluded, YouTube = 20m, WhatsApp clamped = 13m (distinct from 45m screen-on!)
        assertEquals(2, result.appUsages.size)
        assertEquals("com.google.android.youtube", result.appUsages[0].packageName)
        assertEquals(20, result.appUsages[0].foregroundMinutes)
        assertEquals("com.whatsapp", result.appUsages[1].packageName)
        assertEquals(13, result.appUsages[1].foregroundMinutes)

        // Hourly breakdown
        val h9 = result.hourlyUsages.first { it.hourOfDay == 9 }
        val h12 = result.hourlyUsages.first { it.hourOfDay == 12 }
        assertEquals(30, h9.screenOnMinutes)
        assertEquals(1, h9.unlockCount)
        assertEquals(15, h12.screenOnMinutes)
    }

    @Test
    fun midnightBoundary_splitsScreenAndAppIntervalsCleanlyAcrossDays() {
        val day1 = LocalDate.of(2026, 12, 22)
        val day2 = LocalDate.of(2026, 12, 23)
        val events = listOf(
            RawUsageEvent(epoch(2026, 12, 22, 23, 45), UsageEventTypes.SCREEN_INTERACTIVE, "android"),
            RawUsageEvent(epoch(2026, 12, 22, 23, 45), UsageEventTypes.ACTIVITY_RESUMED, "com.android.chrome"),
            RawUsageEvent(epoch(2026, 12, 23, 0, 20), UsageEventTypes.ACTIVITY_PAUSED, "com.android.chrome"),
            RawUsageEvent(epoch(2026, 12, 23, 0, 20), UsageEventTypes.SCREEN_NON_INTERACTIVE, "android"),
        )
        val now = epoch(2026, 12, 23, 8, 0)

        val result = engine.calculate(events, listOf(day1, day2), istZone, now)
        assertEquals(2, result.dailyUsages.size)

        val d1 = result.dailyUsages.first { it.date == "2026-12-22" }
        val d2 = result.dailyUsages.first { it.date == "2026-12-23" }
        assertEquals(15, d1.screenOnMinutes)
        assertEquals(20, d2.screenOnMinutes)

        val d1App = result.appUsages.first { it.date == "2026-12-22" }
        val d2App = result.appUsages.first { it.date == "2026-12-23" }
        assertEquals(15, d1App.foregroundMinutes)
        assertEquals(20, d2App.foregroundMinutes)

        val nightSummary = UsageMetricsCalculator.calculateNightTimeUsage(
            result.hourlyUsages.filter { it.date == "2026-12-23" },
        )
        assertEquals(20, nightSummary.totalMinutes)
    }

    @Test
    fun duplicateEvents_areDeduplicatedWithoutInflatingDurations() {
        val day = LocalDate.of(2026, 12, 23)
        val singleEventStart = RawUsageEvent(epoch(2026, 12, 23, 10, 0), UsageEventTypes.SCREEN_INTERACTIVE, "android")
        val singleAppStart = RawUsageEvent(epoch(2026, 12, 23, 10, 0), UsageEventTypes.ACTIVITY_RESUMED, "org.example.reader")
        val singleAppEnd = RawUsageEvent(epoch(2026, 12, 23, 10, 25), UsageEventTypes.ACTIVITY_PAUSED, "org.example.reader")
        val singleEventEnd = RawUsageEvent(epoch(2026, 12, 23, 10, 25), UsageEventTypes.SCREEN_NON_INTERACTIVE, "android")

        val duplicated = listOf(
            singleEventStart,
            singleEventStart,
            singleAppStart,
            singleAppStart,
            singleAppEnd,
            singleAppEnd,
            singleEventEnd,
            singleEventEnd,
        )

        val result = engine.calculate(duplicated, listOf(day), istZone, epoch(2026, 12, 23, 11, 0))
        assertEquals(25, result.dailyUsages.first().screenOnMinutes)
        assertEquals(25, result.appUsages.first().foregroundMinutes)
        assertEquals(1, result.dailyUsages.first().sessionCount)
    }

    @Test
    fun dstTimezoneChange_handles23HourSpringForwardDayAccurately() {
        val laZone = ZoneId.of("America/Los_Angeles")
        // March 8, 2026 is US DST spring-forward (01:59 -> 03:00)
        val dstDay = LocalDate.of(2026, 3, 8)
        val start = ZonedDateTime.of(2026, 3, 8, 1, 30, 0, 0, laZone).toInstant().toEpochMilli()
        val end = start + 60L * 60_000L // 60 real minutes later = 03:30 PDT!

        val events = listOf(
            RawUsageEvent(start, UsageEventTypes.SCREEN_INTERACTIVE, "android"),
            RawUsageEvent(end, UsageEventTypes.SCREEN_NON_INTERACTIVE, "android"),
        )
        val now = end + 60_000L

        val result = engine.calculate(events, listOf(dstDay), laZone, now)
        assertEquals(60, result.dailyUsages.first().screenOnMinutes)

        val hourly = result.hourlyUsages.filter { it.screenOnMinutes > 0 }
        assertEquals(60, hourly.sumOf { it.screenOnMinutes })
    }

    @Test
    fun missingHistoricalDaysAndPowerShutdown_neverFabricatedAndMarkedPartial() {
        val priorDayWithoutEvents = LocalDate.of(2026, 12, 21)
        val dayWithShutdown = LocalDate.of(2026, 12, 22)

        val events = listOf(
            RawUsageEvent(epoch(2026, 12, 22, 10, 0), UsageEventTypes.SCREEN_INTERACTIVE, "android"),
            RawUsageEvent(epoch(2026, 12, 22, 10, 10), UsageEventTypes.DEVICE_SHUTDOWN, "android"),
            RawUsageEvent(epoch(2026, 12, 22, 14, 0), UsageEventTypes.DEVICE_STARTUP, "android"),
            RawUsageEvent(epoch(2026, 12, 22, 15, 0), UsageEventTypes.SCREEN_INTERACTIVE, "android"),
            RawUsageEvent(epoch(2026, 12, 22, 15, 20), UsageEventTypes.SCREEN_NON_INTERACTIVE, "android"),
        )

        val result = engine.calculate(
            rawEvents = events,
            targetDates = listOf(priorDayWithoutEvents, dayWithShutdown),
            zoneId = istZone,
            nowMillis = epoch(2026, 12, 22, 16, 0),
        )

        // Prior day completely before earliest event must NOT be fabricated as 0m
        assertEquals(1, result.dailyUsages.size)
        val daily = result.dailyUsages.first()
        assertEquals("2026-12-22", daily.date)
        assertEquals(30, daily.screenOnMinutes)
        assertEquals(DataCompleteness.PARTIAL.storageValue, daily.dataCompleteness)
        // Shutdown window 10:10-14:00 is NOT counted as phone-free! Only 14:00-15:00 (60m) + 15:20-16:00 (40m)
        assertEquals(60, daily.phoneFreeMinutes)
    }

    @Test
    fun usageMetricsCalculator_handlesInsufficientAndMultiDayTrends() {
        assertNull(UsageMetricsCalculator.calculatePercentageChange(30, null))
        assertNull(UsageMetricsCalculator.calculatePercentageChange(30, 0))
        assertEquals(-25, UsageMetricsCalculator.calculatePercentageChange(75, 100))
        assertEquals(50, UsageMetricsCalculator.calculatePercentageChange(150, 100))
        assertFalse(UsageMetricsCalculator.calculateWeeklyAverageMinutes(emptyList()) != null)
        assertTrue(UsageMetricsCalculator.calculateMonthlyTotalMinutes(emptyList()) == null)
    }
}
