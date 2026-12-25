package com.daylight.app.core.utilities

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

interface TimeProvider {
    fun nowMillis(): Long
    fun zoneId(): ZoneId
    fun todayDate(): LocalDate = Instant.ofEpochMilli(nowMillis()).atZone(zoneId()).toLocalDate()
    fun localTimeNow(): LocalTime = Instant.ofEpochMilli(nowMillis()).atZone(zoneId()).toLocalTime()
}

@Singleton
class SystemTimeProvider @Inject constructor() : TimeProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()
    override fun zoneId(): ZoneId = ZoneId.systemDefault()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class TimeProviderModule {
    @Binds
    @Singleton
    abstract fun bindTimeProvider(impl: SystemTimeProvider): TimeProvider
}

object DaylightFormatters {
    private fun headerDateFormatter() = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())
    private fun shortDateFormatter() = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    private fun timeFormatter() = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private fun dateTimeFormatter() = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.getDefault())

    fun greetingForHour(hourOfDay: Int): String = when (hourOfDay) {
        in 5..11 -> "Good morning."
        in 12..16 -> "Good afternoon."
        in 17..20 -> "Good evening."
        else -> "Good night."
    }

    fun formatHeaderDate(date: LocalDate): String = date.format(headerDateFormatter())

    fun formatShortDateLabel(dateString: String, today: LocalDate): String {
        val parsed = runCatching { LocalDate.parse(dateString) }.getOrNull() ?: return dateString
        return when (parsed) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> parsed.format(shortDateFormatter())
        }
    }

    fun formatDuration(totalMinutes: Int): String {
        val safeMinutes = totalMinutes.coerceAtLeast(0)
        val hours = safeMinutes / 60
        val minutes = safeMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    fun formatMinutesFromMidnight(minutesFromMidnight: Int): String {
        val normalized = ((minutesFromMidnight % 1440) + 1440) % 1440
        val time = LocalTime.of(normalized / 60, normalized % 60)
        return time.format(timeFormatter())
    }

    fun formatTimeOnly(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return zdt.format(timeFormatter())
    }

    fun formatTimestamp(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return zdt.format(dateTimeFormatter())
    }

    fun formatSleepBatterySummary(
        startPercent: Int?,
        endPercent: Int?,
        durationMinutes: Int,
    ): SleepBatterySummary? {
        if (startPercent == null && endPercent == null) return null
        if (startPercent != null && endPercent != null) {
            val delta = endPercent - startPercent
            val primary = when {
                delta < 0 -> "$startPercent% → $endPercent% (${-delta}% used)"
                delta > 0 -> "$startPercent% → $endPercent% (+$delta% charged)"
                else -> "$startPercent% → $endPercent% (0% change)"
            }
            val detail = when {
                delta < 0 && durationMinutes >= 60 -> {
                    val perHour = (-delta).toDouble() / (durationMinutes.toDouble() / 60.0)
                    String.format(Locale.getDefault(), "%.1f%%/hr overnight drain", perHour)
                }
                else -> "Over ${formatDuration(durationMinutes)}"
            }
            val compact = when {
                delta < 0 -> "${-delta}% battery used"
                delta > 0 -> "+$delta% charged"
                else -> "0% battery change"
            }
            return SleepBatterySummary(
                primaryText = primary,
                detailText = detail,
                compactBadgeText = compact,
            )
        }
        if (endPercent != null) {
            return SleepBatterySummary(
                primaryText = "— → $endPercent%",
                detailText = "Bedtime % missing (open Daylight within 60m before sleep in zero-background mode)",
                compactBadgeText = null,
            )
        }
        return SleepBatterySummary(
            primaryText = "$startPercent% → —",
            detailText = "Wake % missing (only recorded if synced within 45m after waking)",
            compactBadgeText = null,
        )
    }
}

data class SleepBatterySummary(
    val primaryText: String,
    val detailText: String? = null,
    val compactBadgeText: String? = null,
)
