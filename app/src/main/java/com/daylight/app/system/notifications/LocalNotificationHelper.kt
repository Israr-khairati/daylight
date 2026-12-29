package com.daylight.app.system.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.daylight.app.MainActivity
import com.daylight.app.R
import com.daylight.app.core.permissions.PermissionChecker
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.AppLimitDao
import com.daylight.app.data.dao.AppUsageDao
import com.daylight.app.data.dao.DailyUsageDao
import com.daylight.app.system.usage.PackageMetadataResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class LocalNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun ensureChannelsCreated() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_WELLBEING_GOALS,
                "Daily screen-time reminders",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Local notifications when daily screen-time or app limits are reached."
            },
            NotificationChannel(
                CHANNEL_SLEEP_SCHEDULE,
                "Sleep schedule reminders",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Optional local reminders around your preferred bedtime window."
            },
            NotificationChannel(
                CHANNEL_WEEKLY_SUMMARY,
                "Weekly local summaries",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Weekly personal insights calculated completely on your device."
            },
        )
        manager.createNotificationChannels(channels)
    }

    fun showLocalNotification(
        notificationId: Int,
        channelId: String,
        title: String,
        body: String,
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        ensureChannelsCreated()

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(notificationId, notification)
    }

    fun notifySleepSchedule(title: String, message: String) {
        showLocalNotification(
            notificationId = ID_SLEEP_REMINDER,
            channelId = CHANNEL_SLEEP_SCHEDULE,
            title = title,
            body = message,
        )
    }

    fun wasAppLimitNotified(dateKey: String, packageName: String): Boolean {
        val prefs = context.getSharedPreferences(ALERT_STATE_PREFS, Context.MODE_PRIVATE)
        val storedDate = prefs.getString(KEY_APP_LIMIT_DATE, null)
        if (storedDate != dateKey) return false
        val notified = prefs.getStringSet(KEY_APP_LIMIT_PKGS, emptySet()) ?: emptySet()
        return packageName in notified
    }

    fun markAppLimitNotified(dateKey: String, packageName: String) {
        val prefs = context.getSharedPreferences(ALERT_STATE_PREFS, Context.MODE_PRIVATE)
        val existingDate = prefs.getString(KEY_APP_LIMIT_DATE, null)
        val updatedSet = if (existingDate == dateKey) {
            (prefs.getStringSet(KEY_APP_LIMIT_PKGS, emptySet()) ?: emptySet()) + packageName
        } else {
            setOf(packageName)
        }
        prefs.edit()
            .putString(KEY_APP_LIMIT_DATE, dateKey)
            .putStringSet(KEY_APP_LIMIT_PKGS, updatedSet)
            .apply()
    }

    companion object {
        const val CHANNEL_WELLBEING_GOALS = "daylight_wellbeing_goals"
        const val CHANNEL_SLEEP_SCHEDULE = "daylight_sleep_schedule"
        const val CHANNEL_WEEKLY_SUMMARY = "daylight_weekly_summary"

        const val ID_SCREEN_GOAL = 1001
        const val ID_SLEEP_REMINDER = 1002
        const val ID_WEEKLY_SUMMARY = 1003
        const val ID_APP_LIMIT_BASE = 2000

        private const val ALERT_STATE_PREFS = "daylight_local_alert_state"
        private const val KEY_APP_LIMIT_DATE = "app_limit_date"
        private const val KEY_APP_LIMIT_PKGS = "app_limit_pkgs"
    }
}

@Singleton
class NotificationEvaluator @Inject constructor(
    private val permissionChecker: PermissionChecker,
    private val preferencesRepository: UserPreferencesRepository,
    private val dailyUsageDao: DailyUsageDao,
    private val appUsageDao: AppUsageDao,
    private val appLimitDao: AppLimitDao,
    private val packageMetadataResolver: PackageMetadataResolver,
    private val timeProvider: TimeProvider,
    private val notificationHelper: LocalNotificationHelper,
) {
    suspend fun evaluateAndNotify() {
        val prefs = preferencesRepository.preferencesFlow.first()
        if (!prefs.notificationsEnabled) return
        if (!permissionChecker.hasNotificationPermission()) return

        val today = timeProvider.todayDate()
        val todayKey = today.toString()
        val localTime = timeProvider.localTimeNow()
        val nowMinutes = localTime.hour * 60 + localTime.minute

        // 1. Daily Screen-Time Goal Reached
        val screenGoal = prefs.dailyScreenTimeGoalMinutes
        if (prefs.screenGoalAlertEnabled &&
            screenGoal != null &&
            prefs.lastScreenGoalNotifiedDate != todayKey
        ) {
            val todayUsage = dailyUsageDao.observeByDate(todayKey).first()
            if (todayUsage != null && todayUsage.screenOnMinutes >= screenGoal) {
                notificationHelper.showLocalNotification(
                    notificationId = LocalNotificationHelper.ID_SCREEN_GOAL,
                    channelId = LocalNotificationHelper.CHANNEL_WELLBEING_GOALS,
                    title = "Daily screen-time goal reached",
                    body = "You've reached ${DaylightFormatters.formatDuration(todayUsage.screenOnMinutes)} today (goal: ${DaylightFormatters.formatDuration(screenGoal)}).",
                )
                preferencesRepository.markScreenGoalNotified(todayKey)
            }
        }

        // 2. Per-App Daily Limits Reached
        val limits = appLimitDao.getAll()
        if (limits.isNotEmpty()) {
            val todayApps = appUsageDao.observeByDate(todayKey).first().associateBy { it.packageName }
            limits.forEach { limit ->
                val used = todayApps[limit.packageName]?.foregroundMinutes ?: 0
                if (used >= limit.dailyLimitMinutes &&
                    !notificationHelper.wasAppLimitNotified(todayKey, limit.packageName)
                ) {
                    val appName = packageMetadataResolver.resolve(limit.packageName).displayName
                    notificationHelper.showLocalNotification(
                        notificationId = LocalNotificationHelper.ID_APP_LIMIT_BASE +
                            (limit.packageName.hashCode() and 0x0FFF),
                        channelId = LocalNotificationHelper.CHANNEL_WELLBEING_GOALS,
                        title = "$appName limit reached",
                        body = "Used ${DaylightFormatters.formatDuration(used)} today (daily limit: ${DaylightFormatters.formatDuration(limit.dailyLimitMinutes)}).",
                    )
                    notificationHelper.markAppLimitNotified(todayKey, limit.packageName)
                }
            }
        }

        // 3. Sleep Schedule Reminder (within 30m before/after preferred bedtime)
        val bedtime = prefs.preferredBedtimeMinutes
        if (prefs.sleepReminderEnabled &&
            bedtime != null &&
            prefs.lastSleepReminderNotifiedDate != todayKey
        ) {
            val diff = abs(nowMinutes - bedtime).let { minOf(it, 1440 - it) }
            if (diff <= 30) {
                notificationHelper.notifySleepSchedule(
                    title = "Bedtime window approaching",
                    message = "Your preferred bedtime (${DaylightFormatters.formatMinutesFromMidnight(bedtime)}) is near.",
                )
                preferencesRepository.markSleepReminderNotified(todayKey)
            }
        }

        // 4. Weekly Summary (Sunday evening or Monday when >= 3 days exist)
        if (prefs.weeklySummaryEnabled &&
            (today.dayOfWeek == DayOfWeek.SUNDAY || today.dayOfWeek == DayOfWeek.MONDAY)
        ) {
            val weekFields = WeekFields.of(Locale.getDefault())
            val weekKey = "${today.year}-W${today.get(weekFields.weekOfWeekBasedYear())}"
            if (prefs.lastWeeklySummaryNotifiedWeek != weekKey) {
                val recent = dailyUsageDao.observeAll().first().take(7)
                if (recent.size >= 3) {
                    val avg = recent.sumOf { it.screenOnMinutes } / recent.size
                    notificationHelper.showLocalNotification(
                        notificationId = LocalNotificationHelper.ID_WEEKLY_SUMMARY,
                        channelId = LocalNotificationHelper.CHANNEL_WEEKLY_SUMMARY,
                        title = "Weekly Daylight summary ready",
                        body = "Average screen time over the last ${recent.size} days: ${DaylightFormatters.formatDuration(avg)}/day.",
                    )
                    preferencesRepository.markWeeklySummaryNotified(weekKey)
                }
            }
        }
    }
}
