package com.daylight.app.domain.sleep

import androidx.room.withTransaction
import com.daylight.app.core.database.DaylightDatabase
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.BatterySampleDao
import com.daylight.app.data.dao.ScreenEventDao
import com.daylight.app.data.dao.SleepSessionDao
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.data.repository.SleepRepository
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

    suspend fun reconcileRecentSleepSessions(): Int = withContext(Dispatchers.IO) {
        val now = timeProvider.nowMillis()
        val zoneId = timeProvider.zoneId()
        val windowStart = now - RECONCILE_LOOKBACK_MS

        val events = screenEventDao.getBetween(windowStart, now)
        if (events.size < 2) return@withContext 0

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

                val overlapping = sleepSessionDao.getOverlappingIncludingDeleted(
                    rangeStart = candidate.startTime,
                    rangeEnd = candidate.endTime,
                ).filter { !it.isDeleted }

                val matchingExisting = overlapping.firstOrNull { existing ->
                    val overlapStart = max(candidate.startTime, existing.startTime)
                    val overlapEnd = min(candidate.endTime, existing.endTime)
                    val overlap = (overlapEnd - overlapStart).coerceAtLeast(0L)
                    val maxLen = max(
                        candidate.endTime - candidate.startTime,
                        existing.endTime - existing.startTime,
                    ).coerceAtLeast(1L)
                    overlap.toDouble() / maxLen.toDouble() >= 0.60
                }

                if (matchingExisting?.isManuallyEdited == true) {
                    continue
                }

                val startSample = batterySampleDao.getNearestAtOrBefore(
                    targetTime = candidate.startTime,
                    minTime = candidate.startTime - START_BATTERY_LOOKBACK_MS,
                ) ?: batterySampleDao.getNearestAfter(
                    targetTime = candidate.startTime,
                    maxTime = candidate.startTime + START_BATTERY_LOOKAHEAD_MS,
                )?.takeIf { it.timestamp < candidate.endTime - START_BATTERY_LOOKBACK_MS }

                val batteryStart = matchingExisting?.batteryLevelStart ?: startSample?.levelPercent

                val endSample = batterySampleDao.getNearestWithinWindow(
                    targetTime = candidate.endTime,
                    minTime = candidate.endTime - RECENT_BATTERY_OBSERVATION_MS,
                    maxTime = candidate.endTime + RECENT_BATTERY_OBSERVATION_MS,
                )
                val isFreshWake = abs(now - candidate.endTime) <= RECENT_BATTERY_OBSERVATION_MS
                val batteryEnd = matchingExisting?.batteryLevelEnd
                    ?: endSample?.levelPercent
                    ?: if (isFreshWake) currentBattery else null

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
                )

                sleepSessionDao.upsert(entity)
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
    }
}
