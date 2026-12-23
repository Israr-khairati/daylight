package com.daylight.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.daylight.app.data.entities.ScreenEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScreenEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreDuplicates(events: List<ScreenEventEntity>): List<Long>

    @Query(
        """
        SELECT * FROM screen_events
        WHERE timestamp BETWEEN :startTimestamp AND :endTimestamp
        ORDER BY timestamp ASC
        """,
    )
    suspend fun getBetween(startTimestamp: Long, endTimestamp: Long): List<ScreenEventEntity>

    @Query("SELECT COUNT(*) FROM screen_events")
    fun observeCount(): Flow<Int>

    @Query("SELECT MIN(timestamp) FROM screen_events")
    fun observeEarliestTimestamp(): Flow<Long?>

    @Query("SELECT MAX(timestamp) FROM screen_events")
    fun observeLatestTimestamp(): Flow<Long?>

    @Query("DELETE FROM screen_events WHERE timestamp < :cutoffTimestamp")
    suspend fun deleteOlderThan(cutoffTimestamp: Long): Int

    @Query("DELETE FROM screen_events")
    suspend fun deleteAll()
}
