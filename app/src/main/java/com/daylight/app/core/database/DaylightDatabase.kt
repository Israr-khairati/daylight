package com.daylight.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.daylight.app.data.dao.AppUsageDao
import com.daylight.app.data.dao.BatterySampleDao
import com.daylight.app.data.dao.DailyUsageDao
import com.daylight.app.data.dao.DiagnosticLogDao
import com.daylight.app.data.dao.HourlyUsageDao
import com.daylight.app.data.dao.PersonalNoteDao
import com.daylight.app.data.dao.ScreenEventDao
import com.daylight.app.data.dao.SleepSessionDao
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.BatterySampleEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.DiagnosticLogEntity
import com.daylight.app.data.entities.HourlyUsageEntity
import com.daylight.app.data.entities.PersonalNoteEntity
import com.daylight.app.data.entities.ScreenEventEntity
import com.daylight.app.data.entities.SleepSessionEntity

import com.daylight.app.data.dao.AppLimitDao
import com.daylight.app.data.entities.AppLimitEntity

@Database(
    entities = [
        SleepSessionEntity::class,
        DailyUsageEntity::class,
        HourlyUsageEntity::class,
        AppUsageEntity::class,
        ScreenEventEntity::class,
        BatterySampleEntity::class,
        PersonalNoteEntity::class,
        DiagnosticLogEntity::class,
        AppLimitEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class DaylightDatabase : RoomDatabase() {
    abstract fun sleepSessionDao(): SleepSessionDao
    abstract fun dailyUsageDao(): DailyUsageDao
    abstract fun hourlyUsageDao(): HourlyUsageDao
    abstract fun appUsageDao(): AppUsageDao
    abstract fun screenEventDao(): ScreenEventDao
    abstract fun batterySampleDao(): BatterySampleDao
    abstract fun personalNoteDao(): PersonalNoteDao
    abstract fun diagnosticLogDao(): DiagnosticLogDao
    abstract fun appLimitDao(): AppLimitDao

    companion object {
        const val DATABASE_NAME = "daylight.db"
    }
}
