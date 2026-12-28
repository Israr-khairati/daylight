package com.daylight.app.system.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.daylight.app.MainActivity
import com.daylight.app.R
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.DailyUsageDao
import com.daylight.app.data.dao.SleepSessionDao
import com.daylight.app.domain.sleep.SleepSessionType
import dagger.Binds
import dagger.Module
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
import javax.inject.Inject
import javax.inject.Singleton

interface WidgetRefresher {
    suspend fun refreshAll()
}

object NoOpWidgetRefresher : WidgetRefresher {
    override suspend fun refreshAll() = Unit
}

@Singleton
class AndroidWidgetRefresher @Inject constructor(
    @ApplicationContext private val context: Context,
) : WidgetRefresher {
    override suspend fun refreshAll() {
        DaylightWidgetProvider.refreshAll(context)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WidgetRefresherModule {
    @Binds
    @Singleton
    abstract fun bindWidgetRefresher(impl: AndroidWidgetRefresher): WidgetRefresher
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DaylightWidgetEntryPoint {
    fun dailyUsageDao(): DailyUsageDao
    fun sleepSessionDao(): SleepSessionDao
    fun preferencesRepository(): UserPreferencesRepository
    fun timeProvider(): TimeProvider
}

class DaylightWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateWidgets(appContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        suspend fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val manager = runCatching { AppWidgetManager.getInstance(appContext) }.getOrNull() ?: return
            val ids = runCatching {
                manager.getAppWidgetIds(ComponentName(appContext, DaylightWidgetProvider::class.java))
            }.getOrNull() ?: return
            if (ids.isEmpty()) return
            updateWidgets(appContext, manager, ids)
        }

        private suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val entryPoint = runCatching {
                EntryPointAccessors.fromApplication(context, DaylightWidgetEntryPoint::class.java)
            }.getOrNull()

            var screenTimeText = "—"
            var goalLabelText = context.getString(R.string.widget_no_goal)
            var sleepText = "—"
            var breakText = "—"
            var progressPercent = 0
            var showProgress = false

            if (entryPoint != null) {
                runCatching {
                    val todayKey = entryPoint.timeProvider().todayDate().toString()
                    val daily = entryPoint.dailyUsageDao().observeByDate(todayKey).first()
                    val latestSleep = entryPoint.sleepSessionDao()
                        .observeLatestByType(SleepSessionType.PRIMARY_SLEEP.storageValue)
                        .first()
                    val prefs = entryPoint.preferencesRepository().preferencesFlow.first()

                    val screenMins = daily?.screenOnMinutes
                    screenTimeText = if (screenMins != null) {
                        DaylightFormatters.formatDuration(screenMins)
                    } else {
                        context.getString(R.string.widget_no_data_short)
                    }

                    val goalMins = prefs.dailyScreenTimeGoalMinutes
                    if (goalMins != null && goalMins > 0) {
                        showProgress = true
                        val currentMins = screenMins ?: 0
                        progressPercent = ((currentMins * 100f) / goalMins).toInt().coerceIn(0, 100)
                        goalLabelText = context.getString(
                            R.string.widget_goal_progress,
                            DaylightFormatters.formatDuration(goalMins),
                        )
                    }

                    sleepText = if (latestSleep != null) {
                        DaylightFormatters.formatDuration(latestSleep.durationMinutes)
                    } else {
                        context.getString(R.string.widget_no_data_short)
                    }

                    val breakMins = daily?.phoneFreeMinutes
                    breakText = if (breakMins != null && breakMins > 0) {
                        DaylightFormatters.formatDuration(breakMins)
                    } else {
                        context.getString(R.string.widget_no_data_short)
                    }
                }
            }

            val launchIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                WIDGET_LAUNCH_REQUEST_CODE,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            appWidgetIds.forEach { appWidgetId ->
                val views = RemoteViews(context.packageName, R.layout.daylight_widget).apply {
                    setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                    setTextViewText(R.id.widget_screen_time_value, screenTimeText)
                    setTextViewText(R.id.widget_goal_label, goalLabelText)
                    setTextViewText(R.id.widget_sleep_value, sleepText)
                    setTextViewText(R.id.widget_break_value, breakText)
                    setViewVisibility(
                        R.id.widget_goal_progress,
                        if (showProgress) View.VISIBLE else View.GONE,
                    )
                    if (showProgress) {
                        setProgressBar(R.id.widget_goal_progress, 100, progressPercent, false)
                    }
                }
                runCatching { appWidgetManager.updateAppWidget(appWidgetId, views) }
            }
        }

        private const val WIDGET_LAUNCH_REQUEST_CODE = 9412
    }
}
