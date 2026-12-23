package com.daylight.app.data.repository

import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.PersonalNoteDao
import com.daylight.app.data.entities.PersonalNoteEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

interface PersonalNoteRepository {
    fun observeAllNotes(): Flow<List<PersonalNoteEntity>>
    fun observeRecentNotes(limit: Int = 3): Flow<List<PersonalNoteEntity>>
    fun observeNotesForSleepSession(sleepSessionId: Long): Flow<List<PersonalNoteEntity>>
    fun observeCount(): Flow<Int>

    suspend fun saveNote(
        title: String,
        content: String,
        sleepSessionId: Long? = null,
        existingId: Long? = null,
    ): Long

    suspend fun deleteNote(id: Long)
    suspend fun deleteAllNotes()
}

@Singleton
class RoomPersonalNoteRepository @Inject constructor(
    private val personalNoteDao: PersonalNoteDao,
    private val timeProvider: TimeProvider,
) : PersonalNoteRepository {

    override fun observeAllNotes(): Flow<List<PersonalNoteEntity>> =
        personalNoteDao.observeAll()

    override fun observeRecentNotes(limit: Int): Flow<List<PersonalNoteEntity>> =
        personalNoteDao.observeRecent(limit)

    override fun observeNotesForSleepSession(sleepSessionId: Long): Flow<List<PersonalNoteEntity>> =
        personalNoteDao.observeBySleepSession(sleepSessionId)

    override fun observeCount(): Flow<Int> =
        personalNoteDao.observeCount()

    override suspend fun saveNote(
        title: String,
        content: String,
        sleepSessionId: Long?,
        existingId: Long?,
    ): Long {
        val now = timeProvider.nowMillis()
        val trimmedContent = content.trim()
        val trimmedTitle = title.trim().ifEmpty {
            trimmedContent.lineSequence().firstOrNull()?.take(40).orEmpty().ifEmpty { "Note" }
        }
        val existing = existingId?.let { personalNoteDao.getById(it) }
        val entity = if (existing != null) {
            existing.copy(
                title = trimmedTitle,
                content = trimmedContent,
                sleepSessionId = sleepSessionId ?: existing.sleepSessionId,
                updatedAt = now,
            )
        } else {
            PersonalNoteEntity(
                date = timeProvider.todayDate().toString(),
                sleepSessionId = sleepSessionId,
                title = trimmedTitle,
                content = trimmedContent,
                createdAt = now,
                updatedAt = now,
            )
        }
        return personalNoteDao.insert(entity)
    }

    override suspend fun deleteNote(id: Long) {
        personalNoteDao.deleteById(id)
    }

    override suspend fun deleteAllNotes() {
        personalNoteDao.deleteAll()
    }
}
