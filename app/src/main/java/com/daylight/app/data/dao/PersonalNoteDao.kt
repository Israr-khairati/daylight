package com.daylight.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.daylight.app.data.entities.PersonalNoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonalNoteDao {
    @Query("SELECT * FROM personal_notes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<PersonalNoteEntity>>

    @Query("SELECT * FROM personal_notes ORDER BY updatedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<PersonalNoteEntity>>

    @Query("SELECT * FROM personal_notes WHERE sleepSessionId = :sleepSessionId ORDER BY updatedAt DESC")
    fun observeBySleepSession(sleepSessionId: Long): Flow<List<PersonalNoteEntity>>

    @Query("SELECT * FROM personal_notes WHERE date = :date ORDER BY updatedAt DESC")
    fun observeByDate(date: String): Flow<List<PersonalNoteEntity>>

    @Query("SELECT * FROM personal_notes WHERE id = :id")
    suspend fun getById(id: Long): PersonalNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: PersonalNoteEntity): Long

    @Update
    suspend fun update(note: PersonalNoteEntity)

    @Query("DELETE FROM personal_notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM personal_notes")
    fun observeCount(): Flow<Int>

    @Query("UPDATE personal_notes SET sleepSessionId = :targetSessionId WHERE sleepSessionId IN (:fromSessionIds)")
    suspend fun reassignSleepSession(fromSessionIds: List<Long>, targetSessionId: Long)

    @Query("DELETE FROM personal_notes")
    suspend fun deleteAll()
}
