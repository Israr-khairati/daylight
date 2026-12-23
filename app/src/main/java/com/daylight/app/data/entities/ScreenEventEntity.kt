package com.daylight.app.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "screen_events",
    indices = [
        Index(value = ["timestamp", "eventType", "source"], unique = true),
        Index(value = ["timestamp"]),
    ],
)
data class ScreenEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestamp: Long,
    val eventType: String,
    val source: String,
)
