package com.daylight.app.data.repository

import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.SleepSessionDao
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.domain.sleep.SleepSessionType
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

interface SleepRepository {
    fun observeAllActive(): Flow<List<SleepSessionEntity>>
    fun observeLatestPrimarySleep(): Flow<SleepSessionEntity?>
    fun observeSessionById(id: Long): Flow<SleepSessionEntity?>
    fun observeActiveCount(): Flow<Int>

    suspend fun softDeleteSession(id: Long)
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

    override fun observeLatestPrimarySleep(): Flow<SleepSessionEntity?> =
        sleepSessionDao.observeLatestByType(SleepSessionType.PRIMARY_SLEEP.storageValue)

    override fun observeSessionById(id: Long): Flow<SleepSessionEntity?> =
        sleepSessionDao.observeById(id)

    override fun observeActiveCount(): Flow<Int> =
        sleepSessionDao.observeActiveCount()

    override suspend fun softDeleteSession(id: Long) {
        sleepSessionDao.softDeleteById(id = id, deletedAt = timeProvider.nowMillis())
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
