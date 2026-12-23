package com.daylight.app.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "diagnostic_logs",
    indices = [
        Index(value = ["timestamp"]),
    ],
)
data class DiagnosticLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestamp: Long,
    val workerName: String,
    val status: String,
    val eventsProcessed: Int,
    val windowStart: Long? = null,
    val windowEnd: Long? = null,
    val errorMessage: String? = null,
    val durationMs: Long,
)
