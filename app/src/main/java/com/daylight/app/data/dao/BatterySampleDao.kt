package com.daylight.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.daylight.app.data.entities.BatterySampleEntity

@Dao
interface BatterySampleDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(sample: BatterySampleEntity): Long

    @Query("SELECT * FROM battery_samples ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatest(): BatterySampleEntity?

    @Query(
        """
        SELECT * FROM battery_samples
        WHERE timestamp BETWEEN :minTime AND :targetTime
        ORDER BY timestamp DESC
        LIMIT 1
        """,
    )
    suspend fun getNearestAtOrBefore(targetTime: Long, minTime: Long): BatterySampleEntity?

    @Query(
        """
        SELECT * FROM battery_samples
        WHERE timestamp BETWEEN :targetTime AND :maxTime
        ORDER BY timestamp ASC
        LIMIT 1
        """,
    )
    suspend fun getNearestAfter(targetTime: Long, maxTime: Long): BatterySampleEntity?

    @Query(
        """
        SELECT * FROM battery_samples
        WHERE timestamp BETWEEN :minTime AND :maxTime
        ORDER BY ABS(timestamp - :targetTime) ASC
        LIMIT 1
        """,
    )
    suspend fun getNearestWithinWindow(
        targetTime: Long,
        minTime: Long,
        maxTime: Long,
    ): BatterySampleEntity?

    @Query("DELETE FROM battery_samples WHERE timestamp < :cutoffTimestamp")
    suspend fun deleteOlderThan(cutoffTimestamp: Long): Int

    @Query("DELETE FROM battery_samples")
    suspend fun deleteAll()
}
