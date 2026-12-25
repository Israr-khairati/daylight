package com.daylight.app.core.preferences

enum class ThemeMode(val storageValue: String, val displayName: String) {
    CLOUD_MIST("CLOUD_MIST", "Cloud Mist"),
    MIDNIGHT_SLATE("MIDNIGHT_SLATE", "Midnight Slate"),
    AMOLED_BLACK("AMOLED_BLACK", "True Black AMOLED"),
    ;

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: CLOUD_MIST
    }
}

data class DaylightPreferences(
    val themeMode: ThemeMode = ThemeMode.CLOUD_MIST,
    val onboardingCompleted: Boolean = false,
    val backgroundSyncEnabled: Boolean = false,
    val dailyScreenTimeGoalMinutes: Int? = null,
    val preferredSleepGoalMinutes: Int? = null,
    val preferredBedtimeMinutes: Int? = null,
    val preferredWakeTimeMinutes: Int? = null,
    val notificationsEnabled: Boolean = false,
    val screenGoalAlertEnabled: Boolean = false,
    val sleepReminderEnabled: Boolean = false,
    val weeklySummaryEnabled: Boolean = false,
    val lastProcessedTimestamp: Long? = null,
    val lastEventRetrievalTimestamp: Long? = null,
    val rawEventRetentionDays: Int = DEFAULT_RAW_EVENT_RETENTION_DAYS,
    val lastScreenGoalNotifiedDate: String? = null,
    val lastSleepReminderNotifiedDate: String? = null,
    val lastWeeklySummaryNotifiedWeek: String? = null,
) {
    companion object {
        const val DEFAULT_RAW_EVENT_RETENTION_DAYS = 30
    }
}
