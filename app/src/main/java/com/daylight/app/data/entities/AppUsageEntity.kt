package com.daylight.app.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "app_usage",
    indices = [
        Index(value = ["date", "packageName"], unique = true),
        Index(value = ["packageName"]),
    ],
)
data class AppUsageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val date: String,
    val packageName: String,
    val foregroundMinutes: Int,
)
