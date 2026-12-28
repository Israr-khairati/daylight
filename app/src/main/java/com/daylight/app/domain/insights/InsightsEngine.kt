package com.daylight.app.domain.insights

import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.HourlyUsageEntity
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.domain.sleep.SleepSessionType
import com.daylight.app.domain.usage.UsageMetricsCalculator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class InsightItem(
    val id: String,
    val category: InsightCategory,
    val title: String,
    val headlineValue: String,
    val detail: String,
    val isAvailable: Boolean,
)

enum class InsightCategory { SLEEP, WELLBEING, ROUTINE }

data class GoalStreaksSummary(
    val screenGoalStreakDays: Int = 0,
    val sleepGoalStreakNights: Int = 0,
)

data class SleepStatsSummary(
    val averageDurationMinutes: Int? = null,
    val averageBedtimeMinutes: Int? = null,
    val averageWakeMinutes: Int? = null,
    val bedtimeConsistencyLabel: String? = null,
    val wakeConsistencyLabel: String? = null,
    val lastVsPreviousDeltaMinutes: Int? = null,
    val weeklyChangeMinutes: Int? = null,
)

/**
 * Pure Kotlin deterministic rule engine generating local insights.
 * Never fabricates or extrapolates insights when minimum historical thresholds aren't met.
 */
class InsightsEngine {

    fun computeSleepSummary(
        allActiveSessions: List<SleepSessionEntity>,
        today: LocalDate,
        zoneId: ZoneId,
    ): SleepStatsSummary {
        val primary = allActiveSessions
            .filter { !it.isDeleted && it.sessionType == SleepSessionType.PRIMARY_SLEEP.storageValue }
            .sortedByDescending { it.endTime }

        if (primary.isEmpty()) return SleepStatsSummary()

        val lastVsPrev = if (primary.size >= 2) {
            primary[0].durationMinutes - primary[1].durationMinutes
        } else {
            null
        }

        val weekStart = today.minusDays(6).toString()
        val prevWeekStart = today.minusDays(13).toString()
        val prevWeekEnd = today.minusDays(7).toString()

        val currentWeek = primary.filter { it.wakeDate >= weekStart }
        val previousWeek = primary.filter { it.wakeDate in prevWeekStart..prevWeekEnd }

        val avgDuration = if (currentWeek.size >= 2) {
            currentWeek.sumOf { it.durationMinutes } / currentWeek.size
        } else {
            null
        }

        val weeklyChange = if (currentWeek.size >= 2 && previousWeek.size >= 2) {
            (currentWeek.sumOf { it.durationMinutes } / currentWeek.size) -
                (previousWeek.sumOf { it.durationMinutes } / previousWeek.size)
        } else {
            null
        }

        val recentForSchedule = primary.take(14)
        val bedMinutes = recentForSchedule.map { minutesFromMidnight(it.startTime, zoneId) }
        val wakeMinutes = recentForSchedule.map { minutesFromMidnight(it.endTime, zoneId) }

        val avgBed = if (recentForSchedule.size >= 2) circularMeanMinutes(bedMinutes) else null
        val avgWake = if (recentForSchedule.size >= 2) circularMeanMinutes(wakeMinutes) else null
        val bedConsistency = if (recentForSchedule.size >= 3) consistencyLabel(bedMinutes) else null
        val wakeConsistency = if (recentForSchedule.size >= 3) consistencyLabel(wakeMinutes) else null

        return SleepStatsSummary(
            averageDurationMinutes = avgDuration,
            averageBedtimeMinutes = avgBed,
            averageWakeMinutes = avgWake,
            bedtimeConsistencyLabel = bedConsistency,
            wakeConsistencyLabel = wakeConsistency,
            lastVsPreviousDeltaMinutes = lastVsPrev,
            weeklyChangeMinutes = weeklyChange,
        )
    }

    fun computeGoalStreaks(
        dailyUsages: List<DailyUsageEntity>,
        sleepSessions: List<SleepSessionEntity>,
        dailyScreenGoalMinutes: Int?,
        sleepGoalMinutes: Int?,
        today: LocalDate,
    ): GoalStreaksSummary {
        val screenStreak = if (dailyScreenGoalMinutes != null && dailyScreenGoalMinutes > 0) {
            val byDate = dailyUsages.mapNotNull { day ->
                runCatching { LocalDate.parse(day.date) }.getOrNull()?.let { it to day }
            }.toMap()
            val startAnchor = if (byDate.containsKey(today)) today else today.minusDays(1)
            var count = 0
            var cursor = startAnchor
            while (count < 365) {
                val usage = byDate[cursor] ?: break
                if (usage.screenOnMinutes <= dailyScreenGoalMinutes) {
                    count++
                    cursor = cursor.minusDays(1)
                } else {
                    break
                }
            }
            count
        } else {
            0
        }

        val sleepStreak = if (sleepGoalMinutes != null && sleepGoalMinutes > 0) {
            val primaryByDate = sleepSessions
                .asSequence()
                .filter { !it.isDeleted && it.sessionType == SleepSessionType.PRIMARY_SLEEP.storageValue }
                .groupBy { runCatching { LocalDate.parse(it.wakeDate) }.getOrNull() }
                .mapNotNull { (date, rows) ->
                    date?.let { it to rows.maxOf { r -> r.durationMinutes } }
                }
                .toMap()
            val startAnchor = if (primaryByDate.containsKey(today)) today else today.minusDays(1)
            var count = 0
            var cursor = startAnchor
            while (count < 365) {
                val slept = primaryByDate[cursor] ?: break
                if (slept >= sleepGoalMinutes) {
                    count++
                    cursor = cursor.minusDays(1)
                } else {
                    break
                }
            }
            count
        } else {
            0
        }

        return GoalStreaksSummary(
            screenGoalStreakDays = screenStreak,
            sleepGoalStreakNights = sleepStreak,
        )
    }

    fun generateInsights(
        sleepSessions: List<SleepSessionEntity>,
        dailyUsages: List<DailyUsageEntity>,
        hourlyUsages: List<HourlyUsageEntity>,
        topWeeklyAppName: String?,
        topWeeklyAppMinutes: Int?,
        today: LocalDate,
        zoneId: ZoneId,
        resolveAppName: (String) -> String = { it },
    ): List<InsightItem> {
        val items = mutableListOf<InsightItem>()
        val sleepStats = computeSleepSummary(sleepSessions, today, zoneId)

        // Sleep Insights
        if (sleepStats.averageDurationMinutes != null) {
            val changeText = sleepStats.weeklyChangeMinutes?.let { delta ->
                when {
                    delta > 0 -> " (+${DaylightFormatters.formatDuration(delta)} vs previous week)"
                    delta < 0 -> " (-${DaylightFormatters.formatDuration(abs(delta))} vs previous week)"
                    else -> " (unchanged vs previous week)"
                }
            }.orEmpty()
            items += InsightItem(
                id = "sleep_weekly_avg",
                category = InsightCategory.SLEEP,
                title = "Weekly Estimated Sleep",
                headlineValue = DaylightFormatters.formatDuration(sleepStats.averageDurationMinutes),
                detail = "Average estimated primary sleep this week$changeText.",
                isAvailable = true,
            )
        } else {
            items += insufficient("sleep_weekly_avg", InsightCategory.SLEEP, "Weekly Estimated Sleep")
        }

        if (sleepStats.bedtimeConsistencyLabel != null &&
            sleepStats.averageBedtimeMinutes != null &&
            sleepStats.averageWakeMinutes != null
        ) {
            items += InsightItem(
                id = "sleep_consistency",
                category = InsightCategory.SLEEP,
                title = "Sleep Schedule Consistency",
                headlineValue = "${sleepStats.bedtimeConsistencyLabel} bedtime",
                detail = "Average window: ${DaylightFormatters.formatMinutesFromMidnight(sleepStats.averageBedtimeMinutes)} – ${DaylightFormatters.formatMinutesFromMidnight(sleepStats.averageWakeMinutes)} (Wake consistency: ${sleepStats.wakeConsistencyLabel}).",
                isAvailable = true,
            )
        } else {
            items += insufficient("sleep_consistency", InsightCategory.SLEEP, "Sleep Schedule Consistency")
        }

        // Digital Wellbeing Insights
        val sortedUsage = dailyUsages.sortedByDescending { it.date }
        val weeklyAvg = UsageMetricsCalculator.calculateWeeklyAverageMinutes(sortedUsage)
        if (weeklyAvg != null) {
            items += InsightItem(
                id = "wellbeing_daily_avg",
                category = InsightCategory.WELLBEING,
                title = "Daily Screen-Time Average",
                headlineValue = DaylightFormatters.formatDuration(weeklyAvg),
                detail = "Calculated across your last ${sortedUsage.take(7).size} recorded days.",
                isAvailable = true,
            )
        } else {
            items += insufficient("wellbeing_daily_avg", InsightCategory.WELLBEING, "Daily Screen-Time Average")
        }

        val todayKey = today.toString()
        val yesterdayKey = today.minusDays(1).toString()
        val todayUsage = sortedUsage.firstOrNull { it.date == todayKey }
        val yesterdayUsage = sortedUsage.firstOrNull { it.date == yesterdayKey }
        val pctDelta = if (todayUsage != null) {
            UsageMetricsCalculator.calculatePercentageChange(todayUsage.screenOnMinutes, yesterdayUsage?.screenOnMinutes)
        } else {
            null
        }
        if (pctDelta != null) {
            val detail = when {
                pctDelta < 0 -> "Your phone usage is ${abs(pctDelta)}% lower than yesterday."
                pctDelta > 0 -> "Your phone usage is $pctDelta% higher than yesterday."
                else -> "Your phone usage matches yesterday."
            }
            items += InsightItem(
                id = "wellbeing_vs_yesterday",
                category = InsightCategory.WELLBEING,
                title = "Today vs Yesterday",
                headlineValue = if (pctDelta > 0) "+$pctDelta%" else "$pctDelta%",
                detail = detail,
                isAvailable = true,
            )
        } else {
            items += insufficient("wellbeing_vs_yesterday", InsightCategory.WELLBEING, "Today vs Yesterday")
        }

        if (topWeeklyAppName != null && topWeeklyAppMinutes != null && topWeeklyAppMinutes > 0) {
            items += InsightItem(
                id = "wellbeing_top_app",
                category = InsightCategory.WELLBEING,
                title = "Most-Used Application",
                headlineValue = topWeeklyAppName,
                detail = "${DaylightFormatters.formatDuration(topWeeklyAppMinutes)} recorded across recent days.",
                isAvailable = true,
            )
        } else {
            items += insufficient("wellbeing_top_app", InsightCategory.WELLBEING, "Most-Used Application")
        }

        val peakHour = hourlyUsages
            .groupBy { it.hourOfDay }
            .mapValues { (_, list) -> list.sumOf { it.screenOnMinutes } }
            .maxByOrNull { it.value }
        if (peakHour != null && peakHour.value > 0) {
            val startLabel = DaylightFormatters.formatMinutesFromMidnight(peakHour.key * 60)
            val endLabel = DaylightFormatters.formatMinutesFromMidnight(((peakHour.key + 1) % 24) * 60)
            val nightTotal = UsageMetricsCalculator.calculateNightTimeUsage(hourlyUsages).totalMinutes
            items += InsightItem(
                id = "wellbeing_peak_hour",
                category = InsightCategory.WELLBEING,
                title = "Most Active Period",
                headlineValue = "$startLabel – $endLabel",
                detail = "Night-time phone usage (11 PM – 6 AM) across recorded days: ${DaylightFormatters.formatDuration(nightTotal)}.",
                isAvailable = true,
            )
        } else {
            items += insufficient("wellbeing_peak_hour", InsightCategory.WELLBEING, "Most Active Period")
        }

        // Routine Insights
        val longestBreak = sortedUsage.take(7).maxByOrNull { it.phoneFreeMinutes }
        if (longestBreak != null && longestBreak.phoneFreeMinutes > 0) {
            items += InsightItem(
                id = "routine_phone_free",
                category = InsightCategory.ROUTINE,
                title = "Longest Phone-Free Period",
                headlineValue = DaylightFormatters.formatDuration(longestBreak.phoneFreeMinutes),
                detail = "Recorded on ${longestBreak.date} during continuous screen inactivity.",
                isAvailable = true,
            )
        } else {
            items += insufficient("routine_phone_free", InsightCategory.ROUTINE, "Longest Phone-Free Period")
        }

        val firstInteractions = sortedUsage.take(7).mapNotNull { it.firstInteraction }
        if (firstInteractions.size >= 3) {
            val mins = firstInteractions.map { minutesFromMidnight(it, zoneId) }
            val avgFirst = circularMeanMinutes(mins)
            val consistency = consistencyLabel(mins)
            items += InsightItem(
                id = "routine_first_pickup",
                category = InsightCategory.ROUTINE,
                title = "First Daily Interaction",
                headlineValue = DaylightFormatters.formatMinutesFromMidnight(avgFirst),
                detail = "Morning phone pickup consistency is $consistency across ${firstInteractions.size} days.",
                isAvailable = true,
            )
        } else {
            items += insufficient("routine_first_pickup", InsightCategory.ROUTINE, "First Daily Interaction")
        }

        val monthlyDays = sortedUsage.take(30)
        if (monthlyDays.size >= 7) {
            val avgMonthly = monthlyDays.sumOf { it.screenOnMinutes } / monthlyDays.size
            items += InsightItem(
                id = "routine_monthly",
                category = InsightCategory.ROUTINE,
                title = "Monthly Wellbeing Snapshot",
                headlineValue = "${DaylightFormatters.formatDuration(avgMonthly)}/day",
                detail = "Averaged across ${monthlyDays.size} locally stored days (up to 30 days).",
                isAvailable = true,
            )
        } else {
            items += insufficient("routine_monthly", InsightCategory.ROUTINE, "Monthly Wellbeing Snapshot")
        }

        items += buildMorningPickupInsight(sleepSessions, today, resolveAppName)
        items += buildPreSleepAppInsight(sleepSessions, today, resolveAppName)
        return items
    }

    private fun buildPreSleepAppInsight(
        sleepSessions: List<SleepSessionEntity>,
        today: LocalDate,
        resolveAppName: (String) -> String,
    ): InsightItem {
        val recentCutoff = today.minusDays(13).toString()
        val withPreSleepApp = sleepSessions.filter {
            !it.isDeleted &&
                it.sessionType == SleepSessionType.PRIMARY_SLEEP.storageValue &&
                it.wakeDate >= recentCutoff &&
                !it.lastPreSleepAppPackage.isNullOrBlank()
        }
        if (withPreSleepApp.size < 3) {
            return InsightItem(
                id = "wellbeing_presleep_app",
                category = InsightCategory.WELLBEING,
                title = "Last app before bed",
                headlineValue = "Needs more nights",
                detail = INSUFFICIENT_DATA_MESSAGE,
                isAvailable = false,
            )
        }
        val counts = withPreSleepApp.groupingBy { it.lastPreSleepAppPackage!! }.eachCount()
        val (topPkg, topCount) = counts.maxBy { it.value }
        val appName = resolveAppName(topPkg)
        return InsightItem(
            id = "wellbeing_presleep_app",
            category = InsightCategory.WELLBEING,
            title = "Last app before bed",
            headlineValue = appName,
            detail = "Most common final app within 45m before sleeping ($topCount of ${withPreSleepApp.size} recent nights).",
            isAvailable = true,
        )
    }

    private fun buildMorningPickupInsight(
        sleepSessions: List<SleepSessionEntity>,
        today: LocalDate,
        resolveAppName: (String) -> String,
    ): InsightItem {
        val recentCutoff = today.minusDays(13).toString()
        val withDelay = sleepSessions.filter {
            !it.isDeleted &&
                it.sessionType == SleepSessionType.PRIMARY_SLEEP.storageValue &&
                it.wakeDate >= recentCutoff &&
                it.morningPickupDelayMinutes != null
        }
        if (withDelay.size < 3) {
            return InsightItem(
                id = "sleep_morning_pickup",
                category = InsightCategory.SLEEP,
                title = "Morning first pickup",
                headlineValue = "Needs more mornings",
                detail = INSUFFICIENT_DATA_MESSAGE,
                isAvailable = false,
            )
        }
        val avgDelay = (withDelay.sumOf { it.morningPickupDelayMinutes!! }.toDouble() / withDelay.size).toInt()
        val topMorningPkg = withDelay
            .mapNotNull { it.firstPostWakeAppPackage }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
        val appNote = topMorningPkg?.let { " First opened: ${resolveAppName(it)}." } ?: ""
        return InsightItem(
            id = "sleep_morning_pickup",
            category = InsightCategory.SLEEP,
            title = "Morning first pickup",
            headlineValue = "${avgDelay}m wait",
            detail = "Average delay from waking to first unlocked app across ${withDelay.size} recent mornings.$appNote",
            isAvailable = true,
        )
    }

    private fun insufficient(id: String, category: InsightCategory, title: String): InsightItem =
        InsightItem(
            id = id,
            category = category,
            title = title,
            headlineValue = "Insufficient data",
            detail = INSUFFICIENT_DATA_MESSAGE,
            isAvailable = false,
        )

    private fun minutesFromMidnight(epochMillis: Long, zoneId: ZoneId): Int {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return zdt.hour * 60 + zdt.minute
    }

    private fun circularMeanMinutes(values: List<Int>): Int {
        val avgSin = values.map { sin(it * 2.0 * Math.PI / 1440.0) }.average()
        val avgCos = values.map { cos(it * 2.0 * Math.PI / 1440.0) }.average()
        var angle = atan2(avgSin, avgCos)
        if (angle < 0) angle += 2.0 * Math.PI
        return ((angle / (2.0 * Math.PI)) * 1440.0).roundToInt() % 1440
    }

    private fun consistencyLabel(values: List<Int>): String {
        val mean = circularMeanMinutes(values)
        val rmsDeviation = sqrt(
            values.map { v ->
                val raw = abs(v - mean)
                val diff = minOf(raw, 1440 - raw).toDouble()
                diff * diff
            }.average(),
        )
        return when {
            rmsDeviation <= 30.0 -> "High"
            rmsDeviation <= 65.0 -> "Moderate"
            else -> "Variable"
        }
    }

    companion object {
        const val INSUFFICIENT_DATA_MESSAGE =
            "More activity data is needed before we can calculate this insight."
    }
}
