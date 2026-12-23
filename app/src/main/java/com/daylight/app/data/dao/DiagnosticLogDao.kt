package com.daylight.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.daylight.app.data.entities.DiagnosticLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DiagnosticLogDao {
    @Query("SELECT * FROM diagnostic_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<DiagnosticLogEntity>>

    @Query("SELECT * FROM diagnostic_logs ORDER BY timestamp DESC LIMIT 1")
    fun observeLatest(): Flow<DiagnosticLogEntity?>

    @Insert
    suspend fun insert(entry: DiagnosticLogEntity): Long

    @Query(
        """
        DELETE FROM diagnostic_logs
        WHERE id NOT IN (
            SELECT id FROM diagnostic_logs
            ORDER BY timestamp DESC
            LIMIT :keepCount
        )
        """,
    )
    suspend fun trimOlderThanLatest(keepCount: Int)

    @Transaction
    suspend fun insertBounded(entry: DiagnosticLogEntity, maxEntries: Int = 100): Long {
        val insertedId = insert(entry)
        trimOlderThanLatest(maxEntries)
        return insertedId
    }

    @Query("SELECT COUNT(*) FROM diagnostic_logs")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM diagnostic_logs")
    suspend fun deleteAll()
}
