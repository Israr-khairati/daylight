package com.daylight.app.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_limits")
data class AppLimitEntity(
    @PrimaryKey
    val packageName: String,
    val dailyLimitMinutes: Int,
    val updatedAt: Long,
)
