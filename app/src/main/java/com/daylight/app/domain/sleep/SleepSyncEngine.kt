package com.daylight.app.domain.sleep

import androidx.room.withTransaction
import com.daylight.app.core.database.DaylightDatabase
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.BatterySampleDao
import com.daylight.app.data.dao.ScreenEventDao
import com.daylight.app.data.dao.SleepSessionDao
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.data.repository.SleepRepository
import com.daylight.app.domain.usage.RawUsageEvent
import com.daylight.app.domain.usage.UsageCalculationEngine
import com.daylight.app.domain.usage.UsageEventTypes
import com.daylight.app.system.battery.BatteryStatusProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Singleton
class SleepSyncEngine @Inject constructor(
    private val database: DaylightDatabase,
    private val screenEventDao: ScreenEventDao,
    private val sleepSessionDao: SleepSessionDao,
    private val batterySampleDao: BatterySampleDao,
    private val sleepRepository: SleepRepository,
    private val batteryStatusProvider: BatteryStatusProvider,
    private val timeProvider: TimeProvider,
) {
    private val detectionEngine = SleepDetectionEngine()

    suspend fun reconcileRecentSleepSessions(
        appActivityEvents: List<RawUsageEvent> = emptyList(),
        defaultLauncherPackage: String? = null,
    ): Int = withContext(Dispatchers.IO) {
        val now = timeProvider.nowMillis()
        val zoneId = timeProvider.zoneId()
        val windowStart = now - RECONCILE_LOOKBACK_MS

        val events = screenEventDao.getBetween(windowStart, now)
        if (events.size < 2) return@withContext 0

        val ignoredPackages = buildSet {
            addAll(UsageCalculationEngine.DEFAULT_EXCLUDED_PACKAGES)
            if (!defaultLauncherPackage.isNullOrBlank()) add(defaultLauncherPackage)
        }
        val resumedAppEvents = appActivityEvents
            .asSequence()
            .filter {
                it.eventType == UsageEventTypes.ACTIVITY_RESUMED &&
                    it.packageName.isNotBlank() &&
                    it.packageName !in ignoredPackages
            }
            .sortedBy { it.timestamp }
            .toList()

        val allActive = sleepSessionDao.observeAllActive().first()
        val candidates = detectionEngine.detectSleepWindows(
            screenEvents = events,
            historicalPrimarySessions = allActive,
            zoneId = zoneId,
            nowMillis = now,
        )

        if (candidates.isEmpty()) return@withContext 0

        val currentBattery = batteryStatusProvider.currentSnapshot().levelPercent
        var savedCount = 0

        database.withTransaction {
            for (candidate in candidates) {
                if (sleepRepository.isSuppressedByTombstone(candidate.startTime, candidate.endTime)) {
                    continue
                }

                val overlappingActive = sleepSessionDao.getOverlappingIncludingDeleted(
                    rangeStart = candidate.startTime,
                    rangeEnd = candidate.endTime,
                ).filter { existing ->
                    if (existing.isDeleted) return@filter false
                    val overlapStart = max(candidate.startTime, existing.startTime)
                    val overlapEnd = min(candidate.endTime, existing.endTime)
                    val overlap = (overlapEnd - overlapStart).coerceAtLeast(0L)
                    val candidateLen = (candidate.endTime - candidate.startTime).coerceAtLeast(1L)
                    val existingLen = (existing.endTime - existing.startTime).coerceAtLeast(1L)
                    val ratioCandidate = overlap.toDouble() / candidateLen.toDouble()
                    val ratioExisting = overlap.toDouble() / existingLen.toDouble()
                    ratioCandidate >= 0.50 || ratioExisting >= 0.50
                }

                if (overlappingActive.any { it.isManuallyEdited }) {
                    continue
                }

                val matchingExisting = overlappingActive.firstOrNull {
                    it.sessionType == SleepSessionType.PRIMARY_SLEEP.storageValue
                } ?: overlappingActive.maxByOrNull { it.durationMinutes }

                val startSample = batterySampleDao.getNearestAtOrBefore(
                    targetTime = candidate.startTime,
                    minTime = candidate.startTime - START_BATTERY_LOOKBACK_MS,
                ) ?: batterySampleDao.getNearestAfter(
                    targetTime = candidate.startTime,
                    maxTime = candidate.startTime + START_BATTERY_LOOKAHEAD_MS,
                )?.takeIf { it.timestamp < candidate.endTime - START_BATTERY_LOOKBACK_MS }

                val earliestExistingBatteryStart = overlappingActive
                    .minByOrNull { it.startTime }
                    ?.batteryLevelStart
                val batteryStart = startSample?.levelPercent ?: earliestExistingBatteryStart

                val endSample = batterySampleDao.getNearestWithinWindow(
                    targetTime = candidate.endTime,
                    minTime = candidate.endTime - RECENT_BATTERY_OBSERVATION_MS,
                    maxTime = candidate.endTime + RECENT_BATTERY_OBSERVATION_MS,
                )
                val isFreshWake = abs(now - candidate.endTime) <= RECENT_BATTERY_OBSERVATION_MS
                val latestExistingBatteryEnd = overlappingActive
                    .maxByOrNull { it.endTime }
                    ?.batteryLevelEnd
                val batteryEnd = endSample?.levelPercent
                    ?: latestExistingBatteryEnd
                    ?: if (isFreshWake) currentBattery else null

                val preSleepEvent = resumedAppEvents.lastOrNull {
                    it.timestamp in (candidate.startTime - PRE_SLEEP_APP_WINDOW_MS)..candidate.startTime
                }
                val lastPreSleepApp = preSleepEvent?.packageName
                    ?: overlappingActive.firstNotNullOfOrNull { it.lastPreSleepAppPackage }

                val postWakeEvent = resumedAppEvents.firstOrNull {
                    it.timestamp in candidate.endTime..(candidate.endTime + POST_WAKE_APP_WINDOW_MS)
                }
                val firstPostWakeApp = postWakeEvent?.packageName
                    ?: overlappingActive.firstNotNullOfOrNull { it.firstPostWakeAppPackage }
                val morningPickupDelay = postWakeEvent?.let {
                    ((it.timestamp - candidate.endTime + 30_000L) / 60_000L).toInt().coerceIn(0, 180)
                } ?: overlappingActive.firstNotNullOfOrNull { it.morningPickupDelayMinutes }

                val entity = SleepSessionEntity(
                    id = matchingExisting?.id ?: 0L,
                    startTime = candidate.startTime,
                    endTime = candidate.endTime,
                    wakeDate = candidate.wakeDate,
                    durationMinutes = candidate.durationMinutes,
                    confidenceScore = candidate.confidenceScore,
                    confidenceBreakdown = candidate.confidenceBreakdown,
                    interruptionMinutes = candidate.interruptionMinutes,
                    interruptionCount = candidate.interruptionCount,
                    sessionType = candidate.sessionType.storageValue,
                    dataCompleteness = candidate.dataCompleteness.storageValue,
                    detectionMethod = candidate.detectionMethod,
                    batteryLevelStart = batteryStart,
                    batteryLevelEnd = batteryEnd,
                    zoneId = candidate.zoneId,
                    isManuallyEdited = matchingExisting?.isManuallyEdited ?: false,
                    isDeleted = false,
                    deletedAt = null,
                    createdAt = matchingExisting?.createdAt ?: now,
                    timelineSegments = SleepTimelineCodec.encode(candidate.segments),
                    lastPreSleepAppPackage = lastPreSleepApp,
                    firstPostWakeAppPackage = firstPostWakeApp,
                    morningPickupDelayMinutes = morningPickupDelay,
                )

                val savedId = sleepSessionDao.upsert(entity)
                val supersededIds = overlappingActive.mapNotNull { row ->
                    row.id.takeIf { it > 0L && it != savedId }
                }
                if (supersededIds.isNotEmpty()) {
                    database.personalNoteDao().reassignSleepSession(
                        fromSessionIds = supersededIds,
                        targetSessionId = savedId,
                    )
                    sleepSessionDao.deleteByIds(supersededIds)
                }
                savedCount++
            }
        }

        savedCount
    }

    private companion object {
        const val RECONCILE_LOOKBACK_MS = 8L * 24L * 60L * 60L * 1000L
        const val START_BATTERY_LOOKBACK_MS = 60L * 60L * 1000L
        const val START_BATTERY_LOOKAHEAD_MS = 15L * 60L * 1000L
        const val RECENT_BATTERY_OBSERVATION_MS = 45L * 60L * 1000L
        const val PRE_SLEEP_APP_WINDOW_MS = 45L * 60L * 1000L
        const val POST_WAKE_APP_WINDOW_MS = 180L * 60L * 1000L
    }
}
