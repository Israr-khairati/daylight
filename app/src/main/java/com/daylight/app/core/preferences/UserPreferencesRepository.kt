package com.daylight.app.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.daylightDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "daylight_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

interface UserPreferencesRepository {
    val preferencesFlow: Flow<DaylightPreferences>

    suspend fun setThemeMode(themeMode: ThemeMode)
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setBackgroundSyncEnabled(enabled: Boolean)
    suspend fun setDailyScreenTimeGoalMinutes(minutes: Int?)
    suspend fun setPreferredSleepGoalMinutes(minutes: Int?)
    suspend fun setPreferredSleepWindow(bedtimeMinutes: Int?, wakeTimeMinutes: Int?)
    suspend fun setNotificationsEnabled(enabled: Boolean)
    suspend fun setScreenGoalAlertEnabled(enabled: Boolean)
    suspend fun setSleepReminderEnabled(enabled: Boolean)
    suspend fun setWeeklySummaryEnabled(enabled: Boolean)
    suspend fun setRawEventRetentionDays(days: Int)
    suspend fun markScreenGoalNotified(date: String)
    suspend fun markSleepReminderNotified(date: String)
    suspend fun markWeeklySummaryNotified(weekKey: String)
    suspend fun updateProcessingCheckpoints(
        lastProcessedTimestamp: Long?,
        lastEventRetrievalTimestamp: Long?,
    )
    suspend fun resetProcessingCheckpoints()
    suspend fun resetAllPreferencesPreservingOnboarding(preserveOnboarding: Boolean = true)
}

@Singleton
class DataStoreUserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {

    override val preferencesFlow: Flow<DaylightPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            DaylightPreferences(
                themeMode = ThemeMode.fromStorage(prefs[Keys.THEME_MODE]),
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                backgroundSyncEnabled = prefs[Keys.BACKGROUND_SYNC_ENABLED] ?: false,
                dailyScreenTimeGoalMinutes = prefs[Keys.DAILY_SCREEN_GOAL_MINUTES],
                preferredSleepGoalMinutes = prefs[Keys.PREFERRED_SLEEP_GOAL_MINUTES],
                preferredBedtimeMinutes = prefs[Keys.PREFERRED_BEDTIME_MINUTES],
                preferredWakeTimeMinutes = prefs[Keys.PREFERRED_WAKE_TIME_MINUTES],
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: false,
                screenGoalAlertEnabled = prefs[Keys.SCREEN_GOAL_ALERT_ENABLED] ?: false,
                sleepReminderEnabled = prefs[Keys.SLEEP_REMINDER_ENABLED] ?: false,
                weeklySummaryEnabled = prefs[Keys.WEEKLY_SUMMARY_ENABLED] ?: false,
                lastProcessedTimestamp = prefs[Keys.LAST_PROCESSED_TIMESTAMP],
                lastEventRetrievalTimestamp = prefs[Keys.LAST_EVENT_RETRIEVAL_TIMESTAMP],
                rawEventRetentionDays = prefs[Keys.RAW_EVENT_RETENTION_DAYS]
                    ?: DaylightPreferences.DEFAULT_RAW_EVENT_RETENTION_DAYS,
                lastScreenGoalNotifiedDate = prefs[Keys.LAST_SCREEN_GOAL_NOTIFIED_DATE],
                lastSleepReminderNotifiedDate = prefs[Keys.LAST_SLEEP_REMINDER_NOTIFIED_DATE],
                lastWeeklySummaryNotifiedWeek = prefs[Keys.LAST_WEEKLY_SUMMARY_NOTIFIED_WEEK],
            )
        }

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = themeMode.storageValue }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    override suspend fun setBackgroundSyncEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BACKGROUND_SYNC_ENABLED] = enabled }
    }

    override suspend fun setDailyScreenTimeGoalMinutes(minutes: Int?) {
        dataStore.edit { prefs ->
            if (minutes == null) {
                prefs.remove(Keys.DAILY_SCREEN_GOAL_MINUTES)
            } else {
                prefs[Keys.DAILY_SCREEN_GOAL_MINUTES] = minutes.coerceIn(15, 1440)
            }
        }
    }

    override suspend fun setPreferredSleepGoalMinutes(minutes: Int?) {
        dataStore.edit { prefs ->
            if (minutes == null) {
                prefs.remove(Keys.PREFERRED_SLEEP_GOAL_MINUTES)
            } else {
                prefs[Keys.PREFERRED_SLEEP_GOAL_MINUTES] = minutes.coerceIn(180, 840)
            }
        }
    }

    override suspend fun setPreferredSleepWindow(bedtimeMinutes: Int?, wakeTimeMinutes: Int?) {
        dataStore.edit { prefs ->
            if (bedtimeMinutes == null) {
                prefs.remove(Keys.PREFERRED_BEDTIME_MINUTES)
            } else {
                prefs[Keys.PREFERRED_BEDTIME_MINUTES] = bedtimeMinutes.coerceIn(0, 1439)
            }
            if (wakeTimeMinutes == null) {
                prefs.remove(Keys.PREFERRED_WAKE_TIME_MINUTES)
            } else {
                prefs[Keys.PREFERRED_WAKE_TIME_MINUTES] = wakeTimeMinutes.coerceIn(0, 1439)
            }
        }
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    override suspend fun setScreenGoalAlertEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SCREEN_GOAL_ALERT_ENABLED] = enabled }
    }

    override suspend fun setSleepReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SLEEP_REMINDER_ENABLED] = enabled }
    }

    override suspend fun setWeeklySummaryEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.WEEKLY_SUMMARY_ENABLED] = enabled }
    }

    override suspend fun setRawEventRetentionDays(days: Int) {
        dataStore.edit { it[Keys.RAW_EVENT_RETENTION_DAYS] = days.coerceIn(7, 365) }
    }

    override suspend fun markScreenGoalNotified(date: String) {
        dataStore.edit { it[Keys.LAST_SCREEN_GOAL_NOTIFIED_DATE] = date }
    }

    override suspend fun markSleepReminderNotified(date: String) {
        dataStore.edit { it[Keys.LAST_SLEEP_REMINDER_NOTIFIED_DATE] = date }
    }

    override suspend fun markWeeklySummaryNotified(weekKey: String) {
        dataStore.edit { it[Keys.LAST_WEEKLY_SUMMARY_NOTIFIED_WEEK] = weekKey }
    }

    override suspend fun updateProcessingCheckpoints(
        lastProcessedTimestamp: Long?,
        lastEventRetrievalTimestamp: Long?,
    ) {
        dataStore.edit { prefs ->
            if (lastProcessedTimestamp != null) {
                prefs[Keys.LAST_PROCESSED_TIMESTAMP] = lastProcessedTimestamp
            }
            if (lastEventRetrievalTimestamp != null) {
                prefs[Keys.LAST_EVENT_RETRIEVAL_TIMESTAMP] = lastEventRetrievalTimestamp
            }
        }
    }

    override suspend fun resetProcessingCheckpoints() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.LAST_PROCESSED_TIMESTAMP)
            prefs.remove(Keys.LAST_EVENT_RETRIEVAL_TIMESTAMP)
        }
    }

    override suspend fun resetAllPreferencesPreservingOnboarding(preserveOnboarding: Boolean) {
        dataStore.edit { prefs ->
            val wasCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false
            prefs.clear()
            if (preserveOnboarding && wasCompleted) {
                prefs[Keys.ONBOARDING_COMPLETED] = true
            }
        }
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val BACKGROUND_SYNC_ENABLED = booleanPreferencesKey("background_sync_enabled")
        val DAILY_SCREEN_GOAL_MINUTES = intPreferencesKey("daily_screen_goal_minutes")
        val PREFERRED_SLEEP_GOAL_MINUTES = intPreferencesKey("preferred_sleep_goal_minutes")
        val PREFERRED_BEDTIME_MINUTES = intPreferencesKey("preferred_bedtime_minutes")
        val PREFERRED_WAKE_TIME_MINUTES = intPreferencesKey("preferred_wake_time_minutes")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val SCREEN_GOAL_ALERT_ENABLED = booleanPreferencesKey("screen_goal_alert_enabled")
        val SLEEP_REMINDER_ENABLED = booleanPreferencesKey("sleep_reminder_enabled")
        val WEEKLY_SUMMARY_ENABLED = booleanPreferencesKey("weekly_summary_enabled")
        val LAST_PROCESSED_TIMESTAMP = longPreferencesKey("last_processed_timestamp")
        val LAST_EVENT_RETRIEVAL_TIMESTAMP = longPreferencesKey("last_event_retrieval_timestamp")
        val RAW_EVENT_RETENTION_DAYS = intPreferencesKey("raw_event_retention_days")
        val LAST_SCREEN_GOAL_NOTIFIED_DATE = stringPreferencesKey("last_screen_goal_notified_date")
        val LAST_SLEEP_REMINDER_NOTIFIED_DATE = stringPreferencesKey("last_sleep_reminder_notified_date")
        val LAST_WEEKLY_SUMMARY_NOTIFIED_WEEK = stringPreferencesKey("last_weekly_summary_notified_week")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object PreferencesProvisionModule {
    @Provides
    @Singleton
    fun provideDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.daylightDataStore
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PreferencesBindingModule {
    @Binds
    @Singleton
    abstract fun bindUserPreferencesRepository(
        impl: DataStoreUserPreferencesRepository,
    ): UserPreferencesRepository
}
