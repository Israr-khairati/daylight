package com.daylight.app.data.repository

import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.SleepSessionDao
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.domain.sleep.SleepSegmentType
import com.daylight.app.domain.sleep.SleepSessionType
import com.daylight.app.domain.sleep.SleepTimelineCodec
import com.daylight.app.domain.sleep.SleepTimelineSegment
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

interface SleepRepository {
    fun observeAllActive(): Flow<List<SleepSessionEntity>>
    fun observeActiveSince(startDate: String): Flow<List<SleepSessionEntity>> = observeAllActive()
    fun observeLatestPrimarySleep(): Flow<SleepSessionEntity?>
    fun observeSessionById(id: Long): Flow<SleepSessionEntity?>
    fun observeActiveCount(): Flow<Int>

    suspend fun softDeleteSession(id: Long)
    suspend fun updateManualSleepTimes(id: Long, newStartMillis: Long, newEndMillis: Long): Boolean = false
    suspend fun isSuppressedByTombstone(startTime: Long, endTime: Long): Boolean
    suspend fun upsertIfNotSuppressed(session: SleepSessionEntity): Boolean
    suspend fun deleteAllSessions()
}

@Singleton
class RoomSleepRepository @Inject constructor(
    private val sleepSessionDao: SleepSessionDao,
    private val timeProvider: TimeProvider,
) : SleepRepository {

    override fun observeAllActive(): Flow<List<SleepSessionEntity>> =
        sleepSessionDao.observeAllActive()

    override fun observeActiveSince(startDate: String): Flow<List<SleepSessionEntity>> =
        sleepSessionDao.observeActiveSince(startDate)

    override fun observeLatestPrimarySleep(): Flow<SleepSessionEntity?> =
        sleepSessionDao.observeLatestByType(SleepSessionType.PRIMARY_SLEEP.storageValue)

    override fun observeSessionById(id: Long): Flow<SleepSessionEntity?> =
        sleepSessionDao.observeById(id)

    override fun observeActiveCount(): Flow<Int> =
        sleepSessionDao.observeActiveCount()

    override suspend fun softDeleteSession(id: Long) {
        sleepSessionDao.softDeleteById(id = id, deletedAt = timeProvider.nowMillis())
    }

    override suspend fun updateManualSleepTimes(
        id: Long,
        newStartMillis: Long,
        newEndMillis: Long,
    ): Boolean {
        val existing = sleepSessionDao.getById(id) ?: return false
        if (existing.isDeleted || newEndMillis <= newStartMillis) return false
        val totalSpanMinutes = ((newEndMillis - newStartMillis + 30_000L) / 60_000L).toInt()
        if (totalSpanMinutes !in 15..1440) return false

        val decodedAwake = SleepTimelineCodec.decode(existing.timelineSegments)
            .filter { it.type == SleepSegmentType.AWAKE_PHONE }
            .mapNotNull { seg ->
                val clippedStart = max(seg.startTime, newStartMillis)
                val clippedEnd = min(seg.endTime, newEndMillis)
                if (clippedEnd > clippedStart) clippedStart to clippedEnd else null
            }
            .sortedBy { it.first }

        val mergedAwake = mutableListOf<Pair<Long, Long>>()
        for (interval in decodedAwake) {
            val prev = mergedAwake.lastOrNull()
            if (prev != null && interval.first <= prev.second) {
                mergedAwake[mergedAwake.lastIndex] = prev.first to max(prev.second, interval.second)
            } else {
                mergedAwake += interval
            }
        }

        val rebuiltSegments = mutableListOf<SleepTimelineSegment>()
        var cursor = newStartMillis
        var awakeMillis = 0L
        for ((awakeStart, awakeEnd) in mergedAwake) {
            if (awakeStart > cursor) {
                rebuiltSegments += SleepTimelineSegment(cursor, awakeStart, SleepSegmentType.SLEEP)
            }
            rebuiltSegments += SleepTimelineSegment(awakeStart, awakeEnd, SleepSegmentType.AWAKE_PHONE)
            awakeMillis += (awakeEnd - awakeStart)
            cursor = max(cursor, awakeEnd)
        }
        if (cursor < newEndMillis) {
            rebuiltSegments += SleepTimelineSegment(cursor, newEndMillis, SleepSegmentType.SLEEP)
        }
        if (rebuiltSegments.isEmpty()) {
            rebuiltSegments += SleepTimelineSegment(newStartMillis, newEndMillis, SleepSegmentType.SLEEP)
        }

        val awakeMinutes = ((awakeMillis + 30_000L) / 60_000L).toInt()
        val netSleepMinutes = (totalSpanMinutes - awakeMinutes).coerceAtLeast(1)
        val zone = runCatching { ZoneId.of(existing.zoneId) }.getOrElse { timeProvider.zoneId() }
        val updatedWakeDate = Instant.ofEpochMilli(newEndMillis).atZone(zone).toLocalDate().toString()

        sleepSessionDao.upsert(
            existing.copy(
                startTime = newStartMillis,
                endTime = newEndMillis,
                wakeDate = updatedWakeDate,
                durationMinutes = netSleepMinutes,
                interruptionMinutes = awakeMinutes,
                interruptionCount = mergedAwake.size,
                isManuallyEdited = true,
                timelineSegments = SleepTimelineCodec.encode(rebuiltSegments),
            ),
        )
        return true
    }

    override suspend fun isSuppressedByTombstone(startTime: Long, endTime: Long): Boolean {
        val candidateDuration = (endTime - startTime).coerceAtLeast(1L)
        val overlapping = sleepSessionDao.getOverlappingIncludingDeleted(startTime, endTime)
        return overlapping.any { existing ->
            if (!existing.isDeleted) return@any false
            val overlapStart = max(startTime, existing.startTime)
            val overlapEnd = min(endTime, existing.endTime)
            val overlapDuration = (overlapEnd - overlapStart).coerceAtLeast(0L)
            val existingDuration = (existing.endTime - existing.startTime).coerceAtLeast(1L)
            val overlapRatioCandidate = overlapDuration.toDouble() / candidateDuration.toDouble()
            val overlapRatioExisting = overlapDuration.toDouble() / existingDuration.toDouble()
            overlapRatioCandidate >= TOMBSTONE_OVERLAP_THRESHOLD ||
                overlapRatioExisting >= TOMBSTONE_OVERLAP_THRESHOLD
        }
    }

    override suspend fun upsertIfNotSuppressed(session: SleepSessionEntity): Boolean {
        if (isSuppressedByTombstone(session.startTime, session.endTime)) {
            return false
        }
        sleepSessionDao.upsert(session)
        return true
    }

    override suspend fun deleteAllSessions() {
        sleepSessionDao.deleteAll()
    }

    private companion object {
        const val TOMBSTONE_OVERLAP_THRESHOLD = 0.50
    }
}
