package com.daylight.app.system.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.daylight.app.core.permissions.PermissionChecker
import com.daylight.app.domain.usage.RawUsageEvent
import com.daylight.app.domain.usage.UsageEventTypes
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

sealed interface UsageEventsQueryResult {
    data class Success(
        val events: List<RawUsageEvent>,
        val queriedFromMillis: Long,
        val queriedToMillis: Long,
    ) : UsageEventsQueryResult

    data object PermissionDenied : UsageEventsQueryResult
    data class Error(val message: String) : UsageEventsQueryResult
}

interface UsageEventsDataSource {
    fun queryEvents(beginTimeMillis: Long, endTimeMillis: Long): UsageEventsQueryResult
    fun resolveDefaultLauncherPackage(): String?
}

@Singleton
class AndroidUsageEventsDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissionChecker: PermissionChecker,
) : UsageEventsDataSource {

    override fun queryEvents(beginTimeMillis: Long, endTimeMillis: Long): UsageEventsQueryResult {
        if (!permissionChecker.hasUsageAccess()) {
            return UsageEventsQueryResult.PermissionDenied
        }
        if (endTimeMillis <= beginTimeMillis) {
            return UsageEventsQueryResult.Success(
                events = emptyList(),
                queriedFromMillis = beginTimeMillis,
                queriedToMillis = endTimeMillis,
            )
        }

        return runCatching {
            val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return UsageEventsQueryResult.Error("UsageStatsManager service unavailable")

            val usageEvents = manager.queryEvents(beginTimeMillis, endTimeMillis)
                ?: return UsageEventsQueryResult.Success(
                    events = emptyList(),
                    queriedFromMillis = beginTimeMillis,
                    queriedToMillis = endTimeMillis,
                )

            val collected = mutableListOf<RawUsageEvent>()
            val reusableEvent = UsageEvents.Event()
            while (usageEvents.hasNextEvent()) {
                if (!usageEvents.getNextEvent(reusableEvent)) break
                val type = reusableEvent.eventType
                if (type in TRACKED_EVENT_TYPES) {
                    collected += RawUsageEvent(
                        timestamp = reusableEvent.timeStamp,
                        eventType = type,
                        packageName = reusableEvent.packageName.orEmpty(),
                        className = reusableEvent.className,
                    )
                }
            }
            UsageEventsQueryResult.Success(
                events = collected,
                queriedFromMillis = beginTimeMillis,
                queriedToMillis = endTimeMillis,
            )
        }.getOrElse { throwable ->
            UsageEventsQueryResult.Error(throwable.message ?: "Failed to query UsageEvents")
        }
    }

    override fun resolveDefaultLauncherPackage(): String? {
        return runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.resolveActivity(
                    homeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.resolveActivity(
                    homeIntent,
                    PackageManager.MATCH_DEFAULT_ONLY,
                )
            }
            resolved?.activityInfo?.packageName?.takeIf { it != "android" }
        }.getOrNull()
    }

    private companion object {
        val TRACKED_EVENT_TYPES = setOf(
            UsageEventTypes.ACTIVITY_RESUMED,
            UsageEventTypes.ACTIVITY_PAUSED,
            UsageEventTypes.ACTIVITY_STOPPED,
            UsageEventTypes.USER_INTERACTION,
            UsageEventTypes.SCREEN_INTERACTIVE,
            UsageEventTypes.SCREEN_NON_INTERACTIVE,
            UsageEventTypes.KEYGUARD_SHOWN,
            UsageEventTypes.KEYGUARD_HIDDEN,
            UsageEventTypes.DEVICE_SHUTDOWN,
            UsageEventTypes.DEVICE_STARTUP,
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class UsageDataSourceModule {
    @Binds
    @Singleton
    abstract fun bindUsageEventsDataSource(
        impl: AndroidUsageEventsDataSource,
    ): UsageEventsDataSource
}
