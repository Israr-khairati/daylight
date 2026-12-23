package com.daylight.app.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_usage")
data class DailyUsageEntity(
    @PrimaryKey
    val date: String,
    val screenOnMinutes: Int,
    val firstInteraction: Long? = null,
    val lastInteraction: Long? = null,
    val sessionCount: Int,
    val phoneFreeMinutes: Int,
    val dataCompleteness: String,
    val updatedAt: Long,
)
