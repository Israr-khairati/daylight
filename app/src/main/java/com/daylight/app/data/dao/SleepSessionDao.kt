package com.daylight.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.daylight.app.data.entities.SleepSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SleepSessionDao {
    @Query(
        """
        SELECT * FROM sleep_sessions
        WHERE isDeleted = 0
        ORDER BY endTime DESC
        """,
    )
    fun observeAllActive(): Flow<List<SleepSessionEntity>>

    @Query(
        """
        SELECT * FROM sleep_sessions
        WHERE isDeleted = 0 AND wakeDate >= :startDate
        ORDER BY endTime DESC
        """,
    )
    fun observeActiveSince(startDate: String): Flow<List<SleepSessionEntity>>

    @Query(
        """
        SELECT * FROM sleep_sessions
        WHERE isDeleted = 0 AND sessionType = :sessionType
        ORDER BY endTime DESC
        LIMIT 1
        """,
    )
    fun observeLatestByType(sessionType: String): Flow<SleepSessionEntity?>

    @Query("SELECT * FROM sleep_sessions WHERE id = :id AND isDeleted = 0")
    fun observeById(id: Long): Flow<SleepSessionEntity?>

    @Query("SELECT * FROM sleep_sessions WHERE id = :id")
    suspend fun getById(id: Long): SleepSessionEntity?

    /**
     * Returns ALL sessions (including deleted tombstones) overlapping [rangeStart, rangeEnd]
     * so reconciliation never resurrects user-deleted sleep windows.
     */
    @Query(
        """
        SELECT * FROM sleep_sessions
        WHERE startTime <= :rangeEnd AND endTime >= :rangeStart
        """,
    )
    suspend fun getOverlappingIncludingDeleted(
        rangeStart: Long,
        rangeEnd: Long,
    ): List<SleepSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: SleepSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sessions: List<SleepSessionEntity>)

    @Query(
        """
        UPDATE sleep_sessions
        SET isDeleted = 1, deletedAt = :deletedAt
        WHERE id = :id
        """,
    )
    suspend fun softDeleteById(id: Long, deletedAt: Long)

    @Query("SELECT COUNT(*) FROM sleep_sessions WHERE isDeleted = 0")
    fun observeActiveCount(): Flow<Int>

    @Query("DELETE FROM sleep_sessions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM sleep_sessions")
    suspend fun deleteAll()
}
