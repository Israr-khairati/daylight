package com.daylight.app.data.entities

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "hourly_usage",
    primaryKeys = ["date", "hourOfDay"],
    indices = [
        Index(value = ["date"]),
    ],
)
data class HourlyUsageEntity(
    val date: String,
    val hourOfDay: Int,
    val screenOnMinutes: Int,
    val unlockCount: Int,
)
