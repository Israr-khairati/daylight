package com.daylight.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.daylight.app.data.entities.DailyUsageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyUsageDao {
    @Query("SELECT * FROM daily_usage ORDER BY date DESC")
    fun observeAll(): Flow<List<DailyUsageEntity>>

    @Query("SELECT * FROM daily_usage WHERE date >= :startDate ORDER BY date DESC")
    fun observeSince(startDate: String): Flow<List<DailyUsageEntity>>

    @Query("SELECT * FROM daily_usage WHERE date = :date")
    fun observeByDate(date: String): Flow<DailyUsageEntity?>

    @Query("SELECT * FROM daily_usage WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC")
    fun observeRange(startDate: String, endDate: String): Flow<List<DailyUsageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(dailyUsage: DailyUsageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DailyUsageEntity>)

    @Query("SELECT COUNT(*) FROM daily_usage")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM daily_usage WHERE date = :date")
    suspend fun deleteByDate(date: String)

    @Query("DELETE FROM daily_usage")
    suspend fun deleteAll()
}
