package com.daylight.app.core.database

import android.content.Context
import androidx.room.Room
import com.daylight.app.data.dao.AppLimitDao
import com.daylight.app.data.dao.AppUsageDao
import com.daylight.app.data.dao.BatterySampleDao
import com.daylight.app.data.dao.DailyUsageDao
import com.daylight.app.data.dao.DiagnosticLogDao
import com.daylight.app.data.dao.HourlyUsageDao
import com.daylight.app.data.dao.PersonalNoteDao
import com.daylight.app.data.dao.ScreenEventDao
import com.daylight.app.data.dao.SleepSessionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDaylightDatabase(
        @ApplicationContext context: Context,
    ): DaylightDatabase =
        Room.databaseBuilder(
            context,
            DaylightDatabase::class.java,
            DaylightDatabase.DATABASE_NAME,
        )
            .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
            .build()

    @Provides
    fun provideSleepSessionDao(database: DaylightDatabase): SleepSessionDao =
        database.sleepSessionDao()

    @Provides
    fun provideDailyUsageDao(database: DaylightDatabase): DailyUsageDao =
        database.dailyUsageDao()

    @Provides
    fun provideHourlyUsageDao(database: DaylightDatabase): HourlyUsageDao =
        database.hourlyUsageDao()

    @Provides
    fun provideAppUsageDao(database: DaylightDatabase): AppUsageDao =
        database.appUsageDao()

    @Provides
    fun provideAppLimitDao(database: DaylightDatabase): AppLimitDao =
        database.appLimitDao()

    @Provides
    fun provideScreenEventDao(database: DaylightDatabase): ScreenEventDao =
        database.screenEventDao()

    @Provides
    fun provideBatterySampleDao(database: DaylightDatabase): BatterySampleDao =
        database.batterySampleDao()

    @Provides
    fun providePersonalNoteDao(database: DaylightDatabase): PersonalNoteDao =
        database.personalNoteDao()

    @Provides
    fun provideDiagnosticLogDao(database: DaylightDatabase): DiagnosticLogDao =
        database.diagnosticLogDao()
}
