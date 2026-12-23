package com.daylight.app.domain.usage

import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.HourlyUsageEntity
import com.daylight.app.domain.sleep.DataCompleteness
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

/**
 * Platform-independent representation of a UsageEvents.Event entry.
 */
data class RawUsageEvent(
    val timestamp: Long,
    val eventType: Int,
    val packageName: String,
    val className: String? = null,
)

object UsageEventTypes {
    const val ACTIVITY_RESUMED = 1
    const val ACTIVITY_PAUSED = 2
    const val USER_INTERACTION = 7
    const val SCREEN_INTERACTIVE = 15
    const val SCREEN_NON_INTERACTIVE = 16
    const val KEYGUARD_SHOWN = 17
    const val KEYGUARD_HIDDEN = 18
    const val ACTIVITY_STOPPED = 23
    const val DEVICE_SHUTDOWN = 26
    const val DEVICE_STARTUP = 27
}

data class DailyUsageComputationResult(
    val dailyUsages: List<DailyUsageEntity>,
    val hourlyUsages: List<HourlyUsageEntity>,
    val appUsages: List<AppUsageEntity>,
)

/**
 * Pure Kotlin deterministic engine that reconstructs screen-interactive periods,
 * phone-free durations, hourly distribution, and per-app foreground durations
 * clipped accurately to local calendar day boundaries.
 */
class UsageCalculationEngine {

    private data class TimeInterval(
        val startMillis: Long,
        val endMillis: Long,
    )

    private data class AppInterval(
        val packageName: String,
        val startMillis: Long,
        val endMillis: Long,
    )

    fun calculate(
        rawEvents: List<RawUsageEvent>,
        targetDates: List<LocalDate>,
        zoneId: ZoneId,
        nowMillis: Long,
        excludedPackages: Set<String> = DEFAULT_EXCLUDED_PACKAGES,
    ): DailyUsageComputationResult {
        if (targetDates.isEmpty()) {
            return DailyUsageComputationResult(emptyList(), emptyList(), emptyList())
        }

        val sortedEvents = deduplicateAndSort(rawEvents)
            .filter { it.timestamp <= nowMillis }

        if (sortedEvents.isEmpty()) {
            return DailyUsageComputationResult(emptyList(), emptyList(), emptyList())
        }

        val earliestEventMillis = sortedEvents.first().timestamp

        val interactiveIntervals = mutableListOf<TimeInterval>()
        val phoneFreeIntervals = mutableListOf<TimeInterval>()
        val appIntervals = mutableListOf<AppInterval>()
        val powerEventTimestamps = mutableListOf<Long>()
        val unlockTimestamps = mutableListOf<Long>()
        val userInteractionTimestamps = mutableListOf<Long>()

        var isScreenInteractive: Boolean? = null
        var interactiveStart: Long? = null
        var nonInteractiveStart: Long? = null
        var inPowerOffGap = false
        val activeApps = linkedMapOf<String, Long>()

        fun closeOpenAppsAt(timestamp: Long) {
            if (activeApps.isEmpty()) return
            activeApps.forEach { (pkg, start) ->
                if (timestamp > start) {
                    appIntervals += AppInterval(pkg, start, timestamp)
                }
            }
            activeApps.clear()
        }

        for (event in sortedEvents) {
            val ts = event.timestamp
            when (event.eventType) {
                UsageEventTypes.SCREEN_INTERACTIVE -> {
                    if (isScreenInteractive == false && nonInteractiveStart != null && !inPowerOffGap) {
                        if (ts > nonInteractiveStart) {
                            phoneFreeIntervals += TimeInterval(nonInteractiveStart, ts)
                        }
                    }
                    nonInteractiveStart = null
                    inPowerOffGap = false
                    if (isScreenInteractive != true) {
                        interactiveStart = ts
                        isScreenInteractive = true
                    }
                }

                UsageEventTypes.SCREEN_NON_INTERACTIVE -> {
                    if (isScreenInteractive == true && interactiveStart != null && ts > interactiveStart) {
                        interactiveIntervals += TimeInterval(interactiveStart, ts)
                    }
                    closeOpenAppsAt(ts)
                    interactiveStart = null
                    if (isScreenInteractive != false) {
                        nonInteractiveStart = ts
                        isScreenInteractive = false
                    }
                }

                UsageEventTypes.KEYGUARD_HIDDEN -> {
                    unlockTimestamps += ts
                }

                UsageEventTypes.USER_INTERACTION -> {
                    userInteractionTimestamps += ts
                }

                UsageEventTypes.ACTIVITY_RESUMED -> {
                    val pkg = event.packageName
                    if (pkg.isNotBlank() && pkg !in excludedPackages && isScreenInteractive != false) {
                        if (!activeApps.containsKey(pkg)) {
                            activeApps[pkg] = ts
                        }
                    }
                }

                UsageEventTypes.ACTIVITY_PAUSED,
                UsageEventTypes.ACTIVITY_STOPPED,
                -> {
                    val pkg = event.packageName
                    val start = activeApps.remove(pkg)
                    if (start != null && ts > start) {
                        appIntervals += AppInterval(pkg, start, ts)
                    }
                }

                UsageEventTypes.DEVICE_SHUTDOWN -> {
                    powerEventTimestamps += ts
                    if (isScreenInteractive == true && interactiveStart != null && ts > interactiveStart) {
                        interactiveIntervals += TimeInterval(interactiveStart, ts)
                    }
                    closeOpenAppsAt(ts)
                    interactiveStart = null
                    nonInteractiveStart = null
                    isScreenInteractive = false
                    inPowerOffGap = true
                }

                UsageEventTypes.DEVICE_STARTUP -> {
                    powerEventTimestamps += ts
                    closeOpenAppsAt(ts)
                    interactiveStart = null
                    nonInteractiveStart = ts
                    isScreenInteractive = false
                    inPowerOffGap = false
                }
            }
        }

        // Cap any open interval cleanly at nowMillis
        if (isScreenInteractive == true && interactiveStart != null && nowMillis > interactiveStart) {
            interactiveIntervals += TimeInterval(interactiveStart, nowMillis)
            closeOpenAppsAt(nowMillis)
        } else if (isScreenInteractive == false && nonInteractiveStart != null && !inPowerOffGap && nowMillis > nonInteractiveStart) {
            phoneFreeIntervals += TimeInterval(nonInteractiveStart, nowMillis)
        }

        val dailyList = mutableListOf<DailyUsageEntity>()
        val hourlyList = mutableListOf<HourlyUsageEntity>()
        val appList = mutableListOf<AppUsageEntity>()

        for (date in targetDates.distinct().sorted()) {
            val dayStart = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val rawDayEnd = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val dayEnd = min(rawDayEnd, nowMillis)

            if (dayEnd <= dayStart) continue
            // Never fabricate days prior to the earliest available historical event
            if (dayEnd <= earliestEventMillis) continue

            val dayInteractive = interactiveIntervals.mapNotNull { interval ->
                val s = max(interval.startMillis, dayStart)
                val e = min(interval.endMillis, dayEnd)
                if (e > s) TimeInterval(s, e) else null
            }

            val dayPhoneFree = phoneFreeIntervals.mapNotNull { interval ->
                val s = max(interval.startMillis, dayStart)
                val e = min(interval.endMillis, dayEnd)
                if (e > s) TimeInterval(s, e) else null
            }

            val totalScreenMs = dayInteractive.sumOf { it.endMillis - it.startMillis }
            val screenOnMinutes = msToMinutesRounded(totalScreenMs)

            val longestPhoneFreeMs = dayPhoneFree.maxOfOrNull { it.endMillis - it.startMillis } ?: 0L
            val phoneFreeMinutes = (longestPhoneFreeMs / 60_000L).toInt()

            val dayTouches = userInteractionTimestamps.filter { it in dayStart until dayEnd }
            val firstInteraction = listOfNotNull(
                dayInteractive.minOfOrNull { it.startMillis },
                dayTouches.minOrNull(),
            ).minOrNull()
            val lastInteraction = listOfNotNull(
                dayInteractive.maxOfOrNull { it.endMillis },
                dayTouches.maxOrNull(),
            ).maxOrNull()

            val hasPowerDiscontinuity = powerEventTimestamps.any { it in dayStart until dayEnd }
            val startsMidStreamWithoutHistory = earliestEventMillis > dayStart
            val completeness = when {
                hasPowerDiscontinuity -> DataCompleteness.PARTIAL.storageValue
                startsMidStreamWithoutHistory -> DataCompleteness.PARTIAL.storageValue
                else -> DataCompleteness.COMPLETE.storageValue
            }

            dailyList += DailyUsageEntity(
                date = date.toString(),
                screenOnMinutes = screenOnMinutes,
                firstInteraction = firstInteraction,
                lastInteraction = lastInteraction,
                sessionCount = dayInteractive.size,
                phoneFreeMinutes = phoneFreeMinutes,
                dataCompleteness = completeness,
                updatedAt = nowMillis,
            )

            // 24-hour distribution using actual zone transitions (handles 23/25h DST days accurately)
            val dayZonedStart = date.atStartOfDay(zoneId)
            val dateStr = date.toString()
            for (hour in 0..23) {
                val hStart = dayZonedStart.plusHours(hour.toLong()).toInstant().toEpochMilli()
                val hEnd = min(dayZonedStart.plusHours((hour + 1).toLong()).toInstant().toEpochMilli(), dayEnd)
                val hourMs = if (hEnd > hStart) {
                    dayInteractive.sumOf { interval ->
                        val s = max(interval.startMillis, hStart)
                        val e = min(interval.endMillis, hEnd)
                        if (e > s) e - s else 0L
                    }
                } else {
                    0L
                }
                val hourUnlocks = if (hEnd > hStart) {
                    val keyguardUnlocks = unlockTimestamps.count { it in hStart until hEnd }
                    if (keyguardUnlocks > 0) {
                        keyguardUnlocks
                    } else {
                        dayInteractive.count { it.startMillis in hStart until hEnd }
                    }
                } else {
                    0
                }
                hourlyList += HourlyUsageEntity(
                    date = dateStr,
                    hourOfDay = hour,
                    screenOnMinutes = msToMinutesRounded(hourMs),
                    unlockCount = hourUnlocks,
                )
            }

            // Per-app foreground durations clipped to [dayStart, dayEnd]
            val perPackageMs = linkedMapOf<String, Long>()
            for (appInterval in appIntervals) {
                val s = max(appInterval.startMillis, dayStart)
                val e = min(appInterval.endMillis, dayEnd)
                if (e > s) {
                    perPackageMs[appInterval.packageName] =
                        (perPackageMs[appInterval.packageName] ?: 0L) + (e - s)
                }
            }

            perPackageMs.entries
                .mapNotNull { (pkg, durationMs) ->
                    val minutes = msToMinutesRounded(durationMs)
                    if (minutes >= 1) {
                        AppUsageEntity(
                            date = dateStr,
                            packageName = pkg,
                            foregroundMinutes = minutes,
                        )
                    } else {
                        null
                    }
                }
                .sortedByDescending { it.foregroundMinutes }
                .forEach { appList += it }
        }

        return DailyUsageComputationResult(
            dailyUsages = dailyList,
            hourlyUsages = hourlyList,
            appUsages = appList,
        )
    }

    private fun deduplicateAndSort(rawEvents: List<RawUsageEvent>): List<RawUsageEvent> {
        return rawEvents
            .distinctBy { Triple(it.timestamp, it.eventType, it.packageName) }
            .sortedWith(
                compareBy<RawUsageEvent> { it.timestamp }
                    .thenBy { eventPriority(it.eventType) }
                    .thenBy { it.packageName },
            )
    }

    private fun eventPriority(eventType: Int): Int = when (eventType) {
        UsageEventTypes.ACTIVITY_PAUSED,
        UsageEventTypes.ACTIVITY_STOPPED,
        -> 0
        UsageEventTypes.SCREEN_NON_INTERACTIVE -> 1
        UsageEventTypes.DEVICE_SHUTDOWN -> 2
        UsageEventTypes.DEVICE_STARTUP -> 3
        UsageEventTypes.SCREEN_INTERACTIVE -> 4
        UsageEventTypes.KEYGUARD_SHOWN -> 5
        UsageEventTypes.KEYGUARD_HIDDEN -> 6
        UsageEventTypes.ACTIVITY_RESUMED -> 7
        else -> 8
    }

    private fun msToMinutesRounded(millis: Long): Int {
        if (millis <= 0L) return 0
        return ((millis + 30_000L) / 60_000L).toInt()
    }

    companion object {
        val DEFAULT_EXCLUDED_PACKAGES = setOf(
            "android",
            "com.android.systemui",
        )
    }
}
