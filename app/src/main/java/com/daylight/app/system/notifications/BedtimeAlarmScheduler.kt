package com.daylight.app.system.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.daylight.app.core.permissions.PermissionChecker
import com.daylight.app.core.preferences.DaylightPreferences
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.core.utilities.TimeProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BedtimeAlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timeProvider: TimeProvider,
) {
    fun syncBedtimeAlarm(preferences: DaylightPreferences) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent()
        val bedtimeMinutes = preferences.preferredBedtimeMinutes
        if (!preferences.notificationsEnabled || !preferences.sleepReminderEnabled || bedtimeMinutes == null) {
            runCatching { alarmManager.cancel(pendingIntent) }
            return
        }

        val reminderMinute = ((bedtimeMinutes - REMINDER_LEAD_MINUTES) % 1440 + 1440) % 1440
        val nowMillis = timeProvider.nowMillis()
        val zone = timeProvider.zoneId()
        val nowZoned = Instant.ofEpochMilli(nowMillis).atZone(zone)
        var targetDateTime: ZonedDateTime = nowZoned
            .toLocalDate()
            .atTime(reminderMinute / 60, reminderMinute % 60)
            .atZone(zone)
        if (!targetDateTime.toInstant().toEpochMilli().let { it > nowMillis + 30_000L }) {
            targetDateTime = targetDateTime.plusDays(1)
        }
        val triggerMillis = targetDateTime.toInstant().toEpochMilli()

        runCatching {
            alarmManager.setWindow(
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                ALARM_WINDOW_MS,
                pendingIntent,
            )
        }
    }

    private fun buildAlarmPendingIntent(): PendingIntent {
        val intent = Intent(context, BedtimeAlarmReceiver::class.java).apply {
            action = ACTION_BEDTIME_REMINDER
        }
        return PendingIntent.getBroadcast(
            context,
            BEDTIME_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_BEDTIME_REMINDER = "com.daylight.app.action.BEDTIME_REMINDER"
        private const val BEDTIME_ALARM_REQUEST_CODE = 9411
        private const val REMINDER_LEAD_MINUTES = 15
        private const val ALARM_WINDOW_MS = 10L * 60_000L
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BedtimeAlarmEntryPoint {
    fun preferencesRepository(): UserPreferencesRepository
    fun permissionChecker(): PermissionChecker
    fun notificationHelper(): LocalNotificationHelper
    fun timeProvider(): TimeProvider
    fun bedtimeAlarmScheduler(): BedtimeAlarmScheduler
}

class BedtimeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != BedtimeAlarmScheduler.ACTION_BEDTIME_REMINDER) return
        val appContext = context.applicationContext
        val entryPoint = runCatching {
            EntryPointAccessors.fromApplication(appContext, BedtimeAlarmEntryPoint::class.java)
        }.getOrNull() ?: return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefsRepo = entryPoint.preferencesRepository()
                val prefs = prefsRepo.preferencesFlow.first()
                if (prefs.notificationsEnabled &&
                    prefs.sleepReminderEnabled &&
                    entryPoint.permissionChecker().hasNotificationPermission() &&
                    prefs.preferredBedtimeMinutes != null
                ) {
                    val todayKey = LocalDate.now(entryPoint.timeProvider().zoneId()).toString()
                    if (prefs.lastSleepReminderNotifiedDate != todayKey) {
                        val bedtimeHour = prefs.preferredBedtimeMinutes / 60
                        val bedtimeMinute = prefs.preferredBedtimeMinutes % 60
                        val period = if (bedtimeHour < 12) "AM" else "PM"
                        val hour12 = when {
                            bedtimeHour == 0 -> 12
                            bedtimeHour > 12 -> bedtimeHour - 12
                            else -> bedtimeHour
                        }
                        val formatted = "%d:%02d %s".format(hour12, bedtimeMinute, period)
                        entryPoint.notificationHelper().notifySleepSchedule(
                            title = "Approaching bedtime",
                            message = "Preferred bedtime ($formatted) is coming up soon.",
                        )
                        prefsRepo.markSleepReminderNotified(todayKey)
                    }
                }
                entryPoint.bedtimeAlarmScheduler().syncBedtimeAlarm(prefsRepo.preferencesFlow.first())
            } finally {
                pendingResult.finish()
            }
        }
    }
}
