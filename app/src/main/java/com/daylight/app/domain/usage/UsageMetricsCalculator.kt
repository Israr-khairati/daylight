package com.daylight.app.domain.usage

import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.HourlyUsageEntity

data class NightUsageSummary(
    val totalMinutes: Int,
    val isNightActiveWindow: String = "11 PM – 6 AM",
)

object UsageMetricsCalculator {

    private val nightHours = setOf(23, 0, 1, 2, 3, 4, 5)

    fun calculateNightTimeUsage(hourly: List<HourlyUsageEntity>): NightUsageSummary {
        val minutes = hourly
            .filter { it.hourOfDay in nightHours }
            .sumOf { it.screenOnMinutes }
        return NightUsageSummary(totalMinutes = minutes)
    }

    fun calculatePercentageChange(currentMinutes: Int, previousMinutes: Int?): Int? {
        if (previousMinutes == null || previousMinutes <= 0) return null
        val diff = currentMinutes - previousMinutes
        return ((diff * 100.0) / previousMinutes.toDouble()).toInt()
    }

    fun calculateWeeklyAverageMinutes(history: List<DailyUsageEntity>): Int? {
        if (history.size < 2) return null
        val recent = history.take(7)
        return recent.sumOf { it.screenOnMinutes } / recent.size
    }

    fun calculateMonthlyTotalMinutes(history: List<DailyUsageEntity>): Int? {
        if (history.isEmpty()) return null
        return history.take(30).sumOf { it.screenOnMinutes }
    }
}
