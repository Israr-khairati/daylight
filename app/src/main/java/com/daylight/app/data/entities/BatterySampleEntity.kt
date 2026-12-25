package com.daylight.app.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "battery_samples",
    indices = [
        Index(value = ["timestamp"], unique = true),
    ],
)
data class BatterySampleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestamp: Long,
    val levelPercent: Int,
    val isCharging: Boolean? = null,
    val source: String,
)
