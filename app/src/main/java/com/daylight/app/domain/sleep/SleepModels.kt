package com.daylight.app.domain.sleep

import com.daylight.app.data.entities.ScreenEventEntity

enum class SleepSessionType(val storageValue: String) {
    PRIMARY_SLEEP("PRIMARY_SLEEP"),
    NAP("NAP"),
    ;

    companion object {
        fun fromStorage(value: String): SleepSessionType =
            entries.firstOrNull { it.storageValue == value } ?: PRIMARY_SLEEP
    }
}

enum class SleepSegmentType(val storageValue: String, val wireTag: String) {
    SLEEP("SLEEP", "S"),
    AWAKE_PHONE("AWAKE_PHONE", "A"),
    ;

    companion object {
        fun fromStorage(value: String): SleepSegmentType =
            entries.firstOrNull { it.storageValue == value } ?: SLEEP

        fun fromWireTag(tag: String): SleepSegmentType? =
            entries.firstOrNull { it.wireTag == tag }
    }
}

data class SleepTimelineSegment(
    val startTime: Long,
    val endTime: Long,
    val type: SleepSegmentType,
) {
    val durationMinutes: Int
        get() = ((endTime - startTime).coerceAtLeast(0L) / 60_000L).toInt()
}

enum class DataCompleteness(val storageValue: String) {
    COMPLETE("COMPLETE"),
    PARTIAL("PARTIAL"),
    INTERRUPTED("INTERRUPTED"),
    INSUFFICIENT_HISTORY("INSUFFICIENT_HISTORY"),
    ;

    companion object {
        fun fromStorage(value: String): DataCompleteness =
            entries.firstOrNull { it.storageValue == value } ?: PARTIAL
    }
}

/**
 * Deterministic initial detection configuration per PRD Section 6.2.3 & confirmed refinements,
 * extended with conservative overnight split-sleep merging across mid-night phone activity.
 */
data class SleepDetectionConfig(
    val minCandidateMinutes: Int = 180,
    val maxCandidateMinutes: Int = 840,
    val preferredWindowStartHour: Int = 19,
    val preferredWindowEndHour: Int = 12,
    val briefTransientWakeMaxSeconds: Int = 30,
    val shortInterruptionMaxMinutes: Int = 5,
    val cumulativeInterruptionBudgetMinutes: Int = 10,
    val minSplitBoutMinutes: Int = 90,
    val midNightWakeMaxMinutes: Int = 45,
    val extendedNightWakeMaxMinutes: Int = 90,
    val maxOvernightWakeBudgetMinutes: Int = 90,
    val reconciliationWindowHours: Int = 48,
)

/**
 * Compact, dependency-free serializer ("S:start-end;A:start-end;...") and historical fallback builder
 * for per-session sleep/awake timeline reconstruction.
 */
object SleepTimelineCodec {
    private const val MAX_SEGMENTS = 64
    private const val MIN_VISIBLE_AWAKE_MS = 30_000L

    fun encode(segments: List<SleepTimelineSegment>): String {
        if (segments.isEmpty()) return ""
        return coalesce(segments)
            .take(MAX_SEGMENTS)
            .joinToString(";") { seg -> "${seg.type.wireTag}:${seg.startTime}-${seg.endTime}" }
    }

    fun decode(raw: String?): List<SleepTimelineSegment> {
        if (raw.isNullOrBlank()) return emptyList()
        val parsed = mutableListOf<SleepTimelineSegment>()
        for (token in raw.split(';')) {
            if (parsed.size >= MAX_SEGMENTS) break
            val colonIdx = token.indexOf(':')
            val dashIdx = if (colonIdx > 0) token.indexOf('-', colonIdx + 1) else -1
            if (colonIdx <= 0 || dashIdx <= colonIdx + 1) continue
            val type = SleepSegmentType.fromWireTag(token.substring(0, colonIdx)) ?: continue
            val start = token.substring(colonIdx + 1, dashIdx).toLongOrNull() ?: continue
            val end = token.substring(dashIdx + 1).toLongOrNull() ?: continue
            if (start > 0L && end > start) {
                parsed += SleepTimelineSegment(startTime = start, endTime = end, type = type)
            }
        }
        return coalesce(parsed.sortedBy { it.startTime })
    }

    /**
     * Fallback timeline builder for legacy stored sessions that have raw screen events cached
     * without persisted timeline segments.
     */
    fun reconstructFromEvents(
        events: List<ScreenEventEntity>,
        sessionStart: Long,
        sessionEnd: Long,
    ): List<SleepTimelineSegment> {
        if (sessionEnd <= sessionStart) return emptyList()
        val inWindow = events
            .asSequence()
            .filter { it.timestamp in sessionStart..sessionEnd }
            .sortedBy { it.timestamp }
            .toList()
        if (inWindow.isEmpty()) {
            return listOf(SleepTimelineSegment(sessionStart, sessionEnd, SleepSegmentType.SLEEP))
        }

        val hasKeyguardTelemetry = events.any {
            it.eventType == SleepDetectionEngine.EVENT_KEYGUARD_SHOWN ||
                it.eventType == SleepDetectionEngine.EVENT_KEYGUARD_HIDDEN
        }

        val rawSegments = mutableListOf<SleepTimelineSegment>()
        var cursor = sessionStart
        var activeStart: Long? = null
        var sawUnlockOrInteraction = false

        for (event in inWindow) {
            when (event.eventType) {
                SleepDetectionEngine.EVENT_SCREEN_INTERACTIVE -> {
                    if (activeStart == null && event.timestamp > cursor) {
                        rawSegments += SleepTimelineSegment(cursor, event.timestamp, SleepSegmentType.SLEEP)
                    }
                    if (activeStart == null) {
                        activeStart = event.timestamp
                        sawUnlockOrInteraction = false
                    }
                }

                SleepDetectionEngine.EVENT_KEYGUARD_HIDDEN,
                SleepDetectionEngine.EVENT_USER_INTERACTION,
                -> {
                    if (activeStart != null) sawUnlockOrInteraction = true
                }

                SleepDetectionEngine.EVENT_SCREEN_NON_INTERACTIVE,
                SleepDetectionEngine.EVENT_DEVICE_SHUTDOWN,
                -> {
                    val start = activeStart
                    if (start != null && event.timestamp > start) {
                        val gapMs = event.timestamp - start
                        val isTransient = hasKeyguardTelemetry &&
                            gapMs < MIN_VISIBLE_AWAKE_MS &&
                            !sawUnlockOrInteraction
                        val segType = if (isTransient) SleepSegmentType.SLEEP else SleepSegmentType.AWAKE_PHONE
                        rawSegments += SleepTimelineSegment(start, event.timestamp, segType)
                        cursor = event.timestamp
                    }
                    activeStart = null
                    sawUnlockOrInteraction = false
                }
            }
        }

        if (cursor < sessionEnd) {
            val tailType = if (activeStart != null) SleepSegmentType.AWAKE_PHONE else SleepSegmentType.SLEEP
            rawSegments += SleepTimelineSegment(cursor, sessionEnd, tailType)
        }

        val coalesced = coalesce(rawSegments)
        return if (coalesced.isEmpty()) {
            listOf(SleepTimelineSegment(sessionStart, sessionEnd, SleepSegmentType.SLEEP))
        } else {
            coalesced
        }
    }

    fun coalesce(segments: List<SleepTimelineSegment>): List<SleepTimelineSegment> {
        if (segments.isEmpty()) return emptyList()
        val result = mutableListOf<SleepTimelineSegment>()
        for (seg in segments) {
            if (seg.endTime <= seg.startTime) continue
            val last = result.lastOrNull()
            if (last != null && last.type == seg.type && seg.startTime <= last.endTime) {
                result[result.lastIndex] = last.copy(endTime = maxOf(last.endTime, seg.endTime))
            } else {
                result += seg
            }
        }
        return result
    }
}

