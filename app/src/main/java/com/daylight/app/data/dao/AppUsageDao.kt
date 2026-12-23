package com.daylight.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.daylight.app.data.entities.AppUsageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppUsageDao {
    @Query("SELECT * FROM app_usage ORDER BY date DESC, foregroundMinutes DESC")
    fun observeAll(): Flow<List<AppUsageEntity>>

    @Query("SELECT * FROM app_usage WHERE date >= :startDate ORDER BY date DESC, foregroundMinutes DESC")
    fun observeSince(startDate: String): Flow<List<AppUsageEntity>>

    @Query(
        """
        SELECT * FROM app_usage
        WHERE date = :date
        ORDER BY foregroundMinutes DESC, packageName ASC
        """,
    )
    fun observeByDate(date: String): Flow<List<AppUsageEntity>>

    @Query(
        """
        SELECT * FROM app_usage
        WHERE packageName = :packageName AND date BETWEEN :startDate AND :endDate
        ORDER BY date ASC
        """,
    )
    fun observePackageRange(
        packageName: String,
        startDate: String,
        endDate: String,
    ): Flow<List<AppUsageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AppUsageEntity>)

    @Query("SELECT COUNT(*) FROM app_usage")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM app_usage WHERE date = :date")
    suspend fun deleteByDate(date: String)

    @Query("DELETE FROM app_usage")
    suspend fun deleteAll()
}
