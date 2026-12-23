package com.daylight.app.domain.sleep

import com.daylight.app.data.entities.ScreenEventEntity
import com.daylight.app.data.entities.SleepSessionEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class DetectedSleepCandidate(
    val startTime: Long,
    val endTime: Long,
    val wakeDate: String,
    val durationMinutes: Int,
    val interruptionMinutes: Int,
    val interruptionCount: Int,
    val sessionType: SleepSessionType,
    val confidenceScore: Int,
    val confidenceBreakdown: String,
    val dataCompleteness: DataCompleteness,
    val detectionMethod: String,
    val zoneId: String,
)

/**
 * Pure Kotlin deterministic sleep window estimation engine based on phone inactivity.
 * Never claims confirmed or medical sleep; treats power-off / battery depletion gaps
 * and missing events conservatively as incomplete/non-sleep.
 */
class SleepDetectionEngine(
    private val config: SleepDetectionConfig = SleepDetectionConfig(),
) {

    private data class ScreenSegment(
        val startTime: Long,
        val endTime: Long,
        val isInteractive: Boolean,
        val endsAtPowerGap: Boolean = false,
        val startsAfterPowerGap: Boolean = false,
        val hasObservedOnset: Boolean = true,
        val hadKeyguardLock: Boolean = false,
        val hadKeyguardUnlock: Boolean = false,
        val hadUserInteraction: Boolean = false,
    )

    private data class MergedCandidate(
        val startTime: Long,
        val endTime: Long,
        val interruptionMinutes: Int,
        val interruptionCount: Int,
        val completeness: DataCompleteness,
        val hadKeyguardLockEvidence: Boolean,
    )

    fun detectSleepWindows(
        screenEvents: List<ScreenEventEntity>,
        historicalPrimarySessions: List<SleepSessionEntity>,
        zoneId: ZoneId,
        nowMillis: Long,
    ): List<DetectedSleepCandidate> {
        val sorted = screenEvents
            .distinctBy { Triple(it.timestamp, it.eventType, it.source) }
            .filter { it.timestamp <= nowMillis }
            .sortedWith(
                compareBy<ScreenEventEntity> { it.timestamp }
                    .thenBy { eventPriority(it.eventType) },
            )

        if (sorted.size < 2) return emptyList()

        val deviceSupportsKeyguardEvents = sorted.any {
            it.eventType == EVENT_KEYGUARD_SHOWN || it.eventType == EVENT_KEYGUARD_HIDDEN
        }

        val segments = reconstructSegments(sorted)
        val nonInteractiveBlocks = segments.filter { !it.isInteractive }
        if (nonInteractiveBlocks.isEmpty()) return emptyList()

        val candidates = mergeCandidates(
            allSegments = segments,
            deviceSupportsKeyguardEvents = deviceSupportsKeyguardEvents,
        )

        if (candidates.isEmpty()) return emptyList()

        // Group candidates by wakeDate so the longest nocturnal candidate per wakeDate becomes PRIMARY_SLEEP
        val candidatesWithDate = candidates.map { candidate ->
            val wakeDate = Instant.ofEpochMilli(candidate.endTime)
                .atZone(zoneId)
                .toLocalDate()
                .toString()
            candidate to wakeDate
        }

        val primaryKeys = mutableSetOf<Pair<Long, Long>>()
        candidatesWithDate
            .groupBy { it.second }
            .forEach { (_, dayCandidates) ->
                val nocturnal = dayCandidates.filter { (c, _) ->
                    isOvernightOverlap(c.startTime, c.endTime, zoneId) != OvernightOverlap.NONE
                }
                val best = nocturnal.maxByOrNull { (c, _) ->
                    val netSleep = (c.endTime - c.startTime) - c.interruptionMinutes * 60_000L
                    netSleep
                }
                if (best != null) {
                    primaryKeys += best.first.startTime to best.first.endTime
                }
            }

        val results = mutableListOf<DetectedSleepCandidate>()
        for ((candidate, wakeDate) in candidatesWithDate) {
            val totalMinutes = ((candidate.endTime - candidate.startTime) / 60_000L).toInt()
            if (totalMinutes !in config.minCandidateMinutes..config.maxCandidateMinutes) continue

            val type = if ((candidate.startTime to candidate.endTime) in primaryKeys) {
                SleepSessionType.PRIMARY_SLEEP
            } else {
                SleepSessionType.NAP
            }

            // Exclude sessions overlapping or newer than candidate when computing historical baseline
            val priorPrimary = historicalPrimarySessions.filter {
                !it.isDeleted &&
                    it.sessionType == SleepSessionType.PRIMARY_SLEEP.storageValue &&
                    it.endTime < candidate.startTime
            }

            val scoreResult = computeConfidenceScore(
                candidate = candidate,
                totalMinutes = totalMinutes,
                sessionType = type,
                priorPrimarySessions = priorPrimary,
                zoneId = zoneId,
            )

            results += DetectedSleepCandidate(
                startTime = candidate.startTime,
                endTime = candidate.endTime,
                wakeDate = wakeDate,
                durationMinutes = totalMinutes,
                interruptionMinutes = candidate.interruptionMinutes,
                interruptionCount = candidate.interruptionCount,
                sessionType = type,
                confidenceScore = scoreResult.first,
                confidenceBreakdown = scoreResult.second,
                dataCompleteness = candidate.completeness,
                detectionMethod = "SCREEN_INACTIVITY_V1",
                zoneId = zoneId.id,
            )
        }

        return results.sortedByDescending { it.endTime }
    }

    private fun reconstructSegments(sorted: List<ScreenEventEntity>): List<ScreenSegment> {
        val segments = mutableListOf<ScreenSegment>()

        var isInteractive: Boolean? = null
        var segmentStart = sorted.first().timestamp
        var hasObservedOnset = false
        var inPowerOffGap = false
        var justExitedPowerGap = false
        var sawKeyguardShown = false
        var sawKeyguardHidden = false
        var sawUserInteraction = false

        for (event in sorted) {
            val ts = event.timestamp
            when (event.eventType) {
                EVENT_SCREEN_NON_INTERACTIVE -> {
                    if (isInteractive == true && ts > segmentStart) {
                        segments += ScreenSegment(
                            startTime = segmentStart,
                            endTime = ts,
                            isInteractive = true,
                            hadKeyguardLock = sawKeyguardShown,
                            hadKeyguardUnlock = sawKeyguardHidden,
                            hadUserInteraction = sawUserInteraction,
                        )
                    }
                    if (isInteractive != false) {
                        segmentStart = ts
                        isInteractive = false
                        hasObservedOnset = true
                        inPowerOffGap = false
                        sawKeyguardShown = false
                        sawKeyguardHidden = false
                        sawUserInteraction = false
                    }
                }

                EVENT_SCREEN_INTERACTIVE -> {
                    if (isInteractive == false && ts > segmentStart && !inPowerOffGap) {
                        segments += ScreenSegment(
                            startTime = segmentStart,
                            endTime = ts,
                            isInteractive = false,
                            startsAfterPowerGap = justExitedPowerGap,
                            hasObservedOnset = hasObservedOnset,
                            hadKeyguardLock = sawKeyguardShown,
                            hadKeyguardUnlock = sawKeyguardHidden,
                            hadUserInteraction = sawUserInteraction,
                        )
                    }
                    justExitedPowerGap = false
                    inPowerOffGap = false
                    if (isInteractive != true) {
                        segmentStart = ts
                        isInteractive = true
                        hasObservedOnset = true
                        sawKeyguardShown = false
                        sawKeyguardHidden = false
                        sawUserInteraction = false
                    }
                }

                EVENT_DEVICE_SHUTDOWN -> {
                    if (isInteractive == true && ts > segmentStart) {
                        segments += ScreenSegment(
                            startTime = segmentStart,
                            endTime = ts,
                            isInteractive = true,
                            endsAtPowerGap = true,
                            hadKeyguardLock = sawKeyguardShown,
                            hadKeyguardUnlock = sawKeyguardHidden,
                            hadUserInteraction = sawUserInteraction,
                        )
                    } else if (isInteractive == false && ts > segmentStart && !inPowerOffGap) {
                        // Preserve inactivity BEFORE shutdown only if already substantial; never include shutdown-to-startup
                        segments += ScreenSegment(
                            startTime = segmentStart,
                            endTime = ts,
                            isInteractive = false,
                            endsAtPowerGap = true,
                            hasObservedOnset = hasObservedOnset,
                            hadKeyguardLock = sawKeyguardShown,
                            hadKeyguardUnlock = sawKeyguardHidden,
                            hadUserInteraction = sawUserInteraction,
                        )
                    }
                    isInteractive = null
                    inPowerOffGap = true
                    sawKeyguardShown = false
                    sawKeyguardHidden = false
                    sawUserInteraction = false
                }

                EVENT_DEVICE_STARTUP -> {
                    // Abrupt battery depletion may emit DEVICE_STARTUP with NO prior DEVICE_SHUTDOWN!
                    // Discard any unclosed pre-startup period spanning power-off to prevent false sleep claims.
                    isInteractive = false
                    segmentStart = ts
                    inPowerOffGap = false
                    justExitedPowerGap = true
                    hasObservedOnset = true
                    sawKeyguardShown = false
                    sawKeyguardHidden = false
                    sawUserInteraction = false
                }

                EVENT_KEYGUARD_SHOWN -> {
                    sawKeyguardShown = true
                }

                EVENT_KEYGUARD_HIDDEN -> {
                    sawKeyguardHidden = true
                }

                EVENT_USER_INTERACTION -> {
                    sawUserInteraction = true
                }
            }
        }

        return segments
    }

    private fun mergeCandidates(
        allSegments: List<ScreenSegment>,
        deviceSupportsKeyguardEvents: Boolean,
    ): List<MergedCandidate> {
        val result = mutableListOf<MergedCandidate>()
        var i = 0
        while (i < allSegments.size) {
            val first = allSegments[i]
            if (first.isInteractive) {
                i++
                continue
            }

            var windowStart = first.startTime
            var windowEnd = first.endTime
            var totalInterruptionMs = 0L
            var interruptionCount = 0
            var completeness = when {
                first.endsAtPowerGap || first.startsAfterPowerGap -> DataCompleteness.INTERRUPTED
                !first.hasObservedOnset -> DataCompleteness.PARTIAL
                else -> DataCompleteness.COMPLETE
            }
            var hadKeyguardEvidence = first.hadKeyguardLock

            var cursor = i
            while (cursor + 2 < allSegments.size) {
                val activeGap = allSegments[cursor + 1]
                val nextInactive = allSegments[cursor + 2]
                if (!activeGap.isInteractive || nextInactive.isInteractive) break

                // Never merge across a power-off / reboot gap
                if (activeGap.endsAtPowerGap || nextInactive.startsAfterPowerGap) break

                val gapMs = activeGap.endTime - activeGap.startTime
                val nextInactiveMs = nextInactive.endTime - nextInactive.startTime
                if (gapMs <= 0L || nextInactiveMs < MIN_FLANKING_INACTIVITY_MS) break

                val isEvidenceBasedTransientWake = deviceSupportsKeyguardEvents &&
                    gapMs < config.briefTransientWakeMaxSeconds * 1000L &&
                    !activeGap.hadKeyguardUnlock &&
                    !activeGap.hadUserInteraction

                val maxSingleInterruptionMs = config.shortInterruptionMaxMinutes * 60_000L
                val maxCumulativeBudgetMs = config.cumulativeInterruptionBudgetMinutes * 60_000L

                if (isEvidenceBasedTransientWake) {
                    // Transient passive wake supported by keyguard evidence: merge without consuming interruption budget
                    windowEnd = nextInactive.endTime
                    if (nextInactive.endsAtPowerGap) completeness = DataCompleteness.INTERRUPTED
                    hadKeyguardEvidence = hadKeyguardEvidence || nextInactive.hadKeyguardLock
                    cursor += 2
                } else if (gapMs <= maxSingleInterruptionMs &&
                    totalInterruptionMs + gapMs <= maxCumulativeBudgetMs
                ) {
                    // Short interruption within budget: preserve interruption counts cleanly
                    totalInterruptionMs += gapMs
                    interruptionCount += 1
                    windowEnd = nextInactive.endTime
                    if (nextInactive.endsAtPowerGap) completeness = DataCompleteness.INTERRUPTED
                    hadKeyguardEvidence = hadKeyguardEvidence || nextInactive.hadKeyguardLock
                    cursor += 2
                } else {
                    break
                }
            }

            val totalWindowMinutes = ((windowEnd - windowStart) / 60_000L).toInt()
            val netInactiveMinutes = (((windowEnd - windowStart) - totalInterruptionMs) / 60_000L).toInt()

            if (totalWindowMinutes in config.minCandidateMinutes..config.maxCandidateMinutes &&
                netInactiveMinutes >= config.minCandidateMinutes
            ) {
                result += MergedCandidate(
                    startTime = windowStart,
                    endTime = windowEnd,
                    interruptionMinutes = (totalInterruptionMs / 60_000L).toInt(),
                    interruptionCount = interruptionCount,
                    completeness = completeness,
                    hadKeyguardLockEvidence = hadKeyguardEvidence,
                )
            }

            i = cursor + 1
        }
        return result
    }

    private enum class OvernightOverlap { FULL, PARTIAL, NONE }

    private fun isOvernightOverlap(
        startMillis: Long,
        endMillis: Long,
        zoneId: ZoneId,
    ): OvernightOverlap {
        val startZdt = Instant.ofEpochMilli(startMillis).atZone(zoneId)
        val endZdt = Instant.ofEpochMilli(endMillis).atZone(zoneId)
        val startHour = startZdt.hour + startZdt.minute / 60.0
        val endHour = endZdt.hour + endZdt.minute / 60.0

        val startsEveningOrNight = startHour >= config.preferredWindowStartHour || startHour < 6.0
        val endsMorningOrNoon = endHour <= config.preferredWindowEndHour || endHour >= 22.0

        return when {
            startsEveningOrNight && endsMorningOrNoon -> OvernightOverlap.FULL
            startsEveningOrNight || (endZdt.toLocalDate() > startZdt.toLocalDate()) -> OvernightOverlap.PARTIAL
            else -> OvernightOverlap.NONE
        }
    }

    private fun computeConfidenceScore(
        candidate: MergedCandidate,
        totalMinutes: Int,
        sessionType: SleepSessionType,
        priorPrimarySessions: List<SleepSessionEntity>,
        zoneId: ZoneId,
    ): Pair<Int, String> {
        val breakdown = mutableListOf<String>()

        // 1. Long inactivity period (max 35)
        val baseDurationScore = when (totalMinutes) {
            in 360..600 -> 35
            in 270..359, in 601..720 -> 28
            else -> 18
        }
        val interruptionPenalty = (candidate.interruptionCount * 3).coerceAtMost(8)
        val durationScore = (baseDurationScore - interruptionPenalty).coerceAtLeast(0)
        breakdown += "Inactivity duration: $durationScore/35"

        // 2 & 3. Historical bedtime & wake consistency (max 20 + 20; 0 if < 3 historical sessions!)
        val recentHistory = priorPrimarySessions.take(14)
        val bedtimeScore: Int
        val wakeScore: Int
        if (recentHistory.size >= 3 && sessionType == SleepSessionType.PRIMARY_SLEEP) {
            val candidateStartMin = minutesFromMidnight(candidate.startTime, zoneId)
            val candidateEndMin = minutesFromMidnight(candidate.endTime, zoneId)

            val medianBedMin = circularMedianMinutes(
                recentHistory.map { minutesFromMidnight(it.startTime, zoneId) },
            )
            val medianWakeMin = circularMedianMinutes(
                recentHistory.map { minutesFromMidnight(it.endTime, zoneId) },
            )

            val bedDiff = circularDistanceMinutes(candidateStartMin, medianBedMin)
            val wakeDiff = circularDistanceMinutes(candidateEndMin, medianWakeMin)

            bedtimeScore = consistencyPoints(bedDiff)
            wakeScore = consistencyPoints(wakeDiff)
            breakdown += "Bedtime consistency: $bedtimeScore/20 (±${bedDiff}m vs baseline)"
            breakdown += "Wake consistency: $wakeScore/20 (±${wakeDiff}m vs baseline)"
        } else {
            bedtimeScore = 0
            wakeScore = 0
            breakdown += if (sessionType == SleepSessionType.NAP) {
                "Schedule consistency: 0/40 (daytime/nap window)"
            } else {
                "Schedule consistency: 0/40 (needs 3+ baseline nights)"
            }
        }

        // 4. Overnight timing (max 15)
        val overnightScore = when (isOvernightOverlap(candidate.startTime, candidate.endTime, zoneId)) {
            OvernightOverlap.FULL -> 15
            OvernightOverlap.PARTIAL -> 8
            OvernightOverlap.NONE -> 0
        }
        breakdown += "Overnight timing: $overnightScore/15"

        // 5. Supporting device signals (max 10; missing signals NEVER treated as positive evidence)
        var supportingScore = 0
        if (candidate.hadKeyguardLockEvidence) supportingScore += 5
        if (candidate.completeness == DataCompleteness.COMPLETE) supportingScore += 5
        breakdown += "Supporting signals: $supportingScore/10"

        val total = (durationScore + bedtimeScore + wakeScore + overnightScore + supportingScore)
            .coerceIn(0, 100)

        val explanation = buildString {
            append("Estimated sleep window based on phone activity (not medical sleep). ")
            append(breakdown.joinToString(" • "))
            if (candidate.completeness != DataCompleteness.COMPLETE) {
                append(" • Data completeness: ${candidate.completeness.storageValue}")
            }
        }
        return total to explanation
    }

    private fun consistencyPoints(diffMinutes: Int): Int = when {
        diffMinutes <= 30 -> 20
        diffMinutes <= 60 -> 15
        diffMinutes <= 90 -> 10
        diffMinutes <= 120 -> 5
        else -> 0
    }

    private fun minutesFromMidnight(epochMillis: Long, zoneId: ZoneId): Int {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return zdt.hour * 60 + zdt.minute
    }

    private fun circularDistanceMinutes(a: Int, b: Int): Int {
        val diff = abs(a - b)
        return minOf(diff, 1440 - diff)
    }

    private fun circularMedianMinutes(values: List<Int>): Int {
        if (values.isEmpty()) return 0
        val avgSin = values.map { sin(it * 2.0 * Math.PI / 1440.0) }.average()
        val avgCos = values.map { cos(it * 2.0 * Math.PI / 1440.0) }.average()
        var angle = atan2(avgSin, avgCos)
        if (angle < 0) angle += 2.0 * Math.PI
        return ((angle / (2.0 * Math.PI)) * 1440.0).roundToInt() % 1440
    }

    private fun eventPriority(eventType: String): Int = when (eventType) {
        EVENT_DEVICE_SHUTDOWN -> 0
        EVENT_SCREEN_NON_INTERACTIVE -> 1
        EVENT_KEYGUARD_SHOWN -> 2
        EVENT_DEVICE_STARTUP -> 3
        EVENT_SCREEN_INTERACTIVE -> 4
        EVENT_KEYGUARD_HIDDEN -> 5
        EVENT_USER_INTERACTION -> 6
        else -> 7
    }

    companion object {
        const val EVENT_SCREEN_INTERACTIVE = "SCREEN_INTERACTIVE"
        const val EVENT_SCREEN_NON_INTERACTIVE = "SCREEN_NON_INTERACTIVE"
        const val EVENT_KEYGUARD_SHOWN = "KEYGUARD_SHOWN"
        const val EVENT_KEYGUARD_HIDDEN = "KEYGUARD_HIDDEN"
        const val EVENT_USER_INTERACTION = "USER_INTERACTION"
        const val EVENT_DEVICE_SHUTDOWN = "DEVICE_SHUTDOWN"
        const val EVENT_DEVICE_STARTUP = "DEVICE_STARTUP"

        private const val MIN_FLANKING_INACTIVITY_MS = 15L * 60_000L
    }
}
