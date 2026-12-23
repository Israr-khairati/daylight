package com.daylight.app.ui.navigation

object DaylightRoutes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val SLEEP = "sleep"
    const val USAGE = "usage"
    const val INSIGHTS = "insights"

    const val SLEEP_DETAILS_ARG = "sessionId"
    const val SLEEP_DETAILS = "sleep_details/{$SLEEP_DETAILS_ARG}"
    fun sleepDetails(sessionId: Long): String = "sleep_details/$sessionId"

    const val APP_DETAILS_ARG = "packageName"
    const val APP_DETAILS = "app_details/{$APP_DETAILS_ARG}"
    fun appDetails(packageName: String): String = "app_details/$packageName"

    const val SETTINGS = "settings"
    const val SETTINGS_GOALS = "settings/goals"
    const val SETTINGS_PREFERENCES = "settings/preferences"
    const val SETTINGS_NOTIFICATIONS = "settings/notifications"
    const val SETTINGS_NOTES = "settings/notes"
    const val SETTINGS_PRIVACY = "settings/privacy"
    const val SETTINGS_DIAGNOSTICS = "settings/diagnostics"
}
