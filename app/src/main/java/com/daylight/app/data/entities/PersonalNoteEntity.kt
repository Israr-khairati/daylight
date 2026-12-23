package com.daylight.app.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "personal_notes",
    foreignKeys = [
        ForeignKey(
            entity = SleepSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sleepSessionId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["date"]),
        Index(value = ["sleepSessionId"]),
        Index(value = ["updatedAt"]),
    ],
)
data class PersonalNoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val date: String,
    val sleepSessionId: Long? = null,
    val title: String,
    val content: String,
    val createdAt: Long,
    val updatedAt: Long,
)
