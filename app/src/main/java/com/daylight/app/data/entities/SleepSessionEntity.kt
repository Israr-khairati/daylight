package com.daylight.app.data.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sleep_sessions",
    indices = [
        Index(value = ["wakeDate"]),
        Index(value = ["startTime", "endTime"]),
        Index(value = ["isDeleted"]),
    ],
)
data class SleepSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val startTime: Long,
    val endTime: Long,
    val wakeDate: String,
    val durationMinutes: Int,
    val confidenceScore: Int,
    val confidenceBreakdown: String,
    val interruptionMinutes: Int,
    val interruptionCount: Int,
    val sessionType: String,
    val dataCompleteness: String,
    val detectionMethod: String,
    val batteryLevelStart: Int? = null,
    val batteryLevelEnd: Int? = null,
    val zoneId: String,
    val isManuallyEdited: Boolean = false,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "''")
    val timelineSegments: String = "",
    val lastPreSleepAppPackage: String? = null,
    val firstPostWakeAppPackage: String? = null,
    val morningPickupDelayMinutes: Int? = null,
)

