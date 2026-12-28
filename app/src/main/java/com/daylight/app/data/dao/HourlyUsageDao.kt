package com.daylight.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.daylight.app.data.entities.HourlyUsageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HourlyUsageDao {
    @Query("SELECT * FROM hourly_usage ORDER BY date DESC, hourOfDay ASC")
    fun observeAll(): Flow<List<HourlyUsageEntity>>

    @Query("SELECT * FROM hourly_usage WHERE date >= :startDate ORDER BY date DESC, hourOfDay ASC")
    fun observeSince(startDate: String): Flow<List<HourlyUsageEntity>>

    @Query("SELECT * FROM hourly_usage WHERE date = :date ORDER BY hourOfDay ASC")
    fun observeByDate(date: String): Flow<List<HourlyUsageEntity>>

    @Query("SELECT * FROM hourly_usage WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC, hourOfDay ASC")
    fun observeRange(startDate: String, endDate: String): Flow<List<HourlyUsageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<HourlyUsageEntity>)

    @Query("SELECT COUNT(*) FROM hourly_usage")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM hourly_usage WHERE date = :date")
    suspend fun deleteByDate(date: String)

    @Query("DELETE FROM hourly_usage")
    suspend fun deleteAll()
}
