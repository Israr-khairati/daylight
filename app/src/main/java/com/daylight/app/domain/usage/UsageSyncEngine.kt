package com.daylight.app.domain.usage

import androidx.room.withTransaction
import com.daylight.app.core.database.DaylightDatabase
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.AppUsageDao
import com.daylight.app.data.dao.DailyUsageDao
import com.daylight.app.data.dao.HourlyUsageDao
import com.daylight.app.data.dao.ScreenEventDao
import com.daylight.app.data.entities.DiagnosticLogEntity
import com.daylight.app.data.entities.ScreenEventEntity
import com.daylight.app.data.repository.DiagnosticRepository
import com.daylight.app.system.usage.UsageEventsDataSource
import com.daylight.app.system.usage.UsageEventsQueryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

sealed interface UsageSyncOutcome {
    data class Success(
        val eventsIngested: Int,
        val daysUpdated: Int,
        val appActivityEvents: List<RawUsageEvent> = emptyList(),
        val defaultLauncherPackage: String? = null,
    ) : UsageSyncOutcome
    data object SkippedNoPermission : UsageSyncOutcome
    data object Throttled : UsageSyncOutcome
    data class Failed(val reason: String) : UsageSyncOutcome
}

@Singleton
class UsageSyncEngine @Inject constructor(
    private val database: DaylightDatabase,
    private val screenEventDao: ScreenEventDao,
    private val dailyUsageDao: DailyUsageDao,
    private val hourlyUsageDao: HourlyUsageDao,
    private val appUsageDao: AppUsageDao,
    private val usageEventsDataSource: UsageEventsDataSource,
    private val preferencesRepository: UserPreferencesRepository,
    private val diagnosticRepository: DiagnosticRepository,
    private val timeProvider: TimeProvider,
) {
    private val calculationEngine = UsageCalculationEngine()
    private val syncMutex = Mutex()

    suspend fun syncRecentUsage(
        force: Boolean = false,
        workerName: String = "ForegroundUsageSync",
    ): UsageSyncOutcome = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val startTime = timeProvider.nowMillis()
            val prefs = preferencesRepository.preferencesFlow.first()

            if (!force && prefs.lastEventRetrievalTimestamp != null) {
                val elapsed = startTime - prefs.lastEventRetrievalTimestamp
                if (elapsed in 0 until FOREGROUND_THROTTLE_MS) {
                    return@withContext UsageSyncOutcome.Throttled
                }
            }

            val zoneId = timeProvider.zoneId()
            val today = timeProvider.todayDate()
            val lastCheckpoint = prefs.lastProcessedTimestamp

            val reconcileFrom = if (lastCheckpoint == null) {
                startTime - INITIAL_BACKFILL_MS
            } else {
                max(
                    startTime - INITIAL_BACKFILL_MS,
                    lastCheckpoint - OVERLAP_RECONCILE_MS,
                )
            }

            // Include a 12h lookback before the first target calendar day so midnight-crossing intervals are intact
            val firstTargetDate = Instant.ofEpochMilli(reconcileFrom).atZone(zoneId).toLocalDate()
            val lookbackStart = firstTargetDate.atStartOfDay(zoneId).toInstant().toEpochMilli() - MIDNIGHT_LOOKBACK_MS
            val queryStart = minOf(reconcileFrom, lookbackStart)

            when (val result = usageEventsDataSource.queryEvents(queryStart, startTime)) {
                UsageEventsQueryResult.PermissionDenied -> {
                    diagnosticRepository.logRun(
                        DiagnosticLogEntity(
                            timestamp = startTime,
                            workerName = workerName,
                            status = "SKIPPED_NO_PERMISSION",
                            eventsProcessed = 0,
                            windowStart = queryStart,
                            windowEnd = startTime,
                            errorMessage = null,
                            durationMs = (timeProvider.nowMillis() - startTime).coerceAtLeast(0L),
                        ),
                    )
                    UsageSyncOutcome.SkippedNoPermission
                }

                is UsageEventsQueryResult.Error -> {
                    diagnosticRepository.logRun(
                        DiagnosticLogEntity(
                            timestamp = startTime,
                            workerName = workerName,
                            status = "FAILED",
                            eventsProcessed = 0,
                            windowStart = queryStart,
                            windowEnd = startTime,
                            errorMessage = result.message,
                            durationMs = (timeProvider.nowMillis() - startTime).coerceAtLeast(0L),
                        ),
                    )
                    UsageSyncOutcome.Failed(result.message)
                }

                is UsageEventsQueryResult.Success -> {
                    try {
                        val launcherPkg = usageEventsDataSource.resolveDefaultLauncherPackage()
                        val excludedPackages = buildSet {
                            addAll(UsageCalculationEngine.DEFAULT_EXCLUDED_PACKAGES)
                            if (launcherPkg != null) add(launcherPkg)
                        }

                        val targetDates = generateSequence(firstTargetDate) { d ->
                            val next = d.plusDays(1)
                            if (next.isAfter(today)) null else next
                        }.toList()

                        val screenEntities = result.events.mapNotNull { raw ->
                            val typeName = eventTypeNameForStorage(raw.eventType) ?: return@mapNotNull null
                            ScreenEventEntity(
                                timestamp = raw.timestamp,
                                eventType = typeName,
                                source = raw.packageName.ifBlank { "android" },
                            )
                        }

                        val computed = calculationEngine.calculate(
                            rawEvents = result.events,
                            targetDates = targetDates,
                            zoneId = zoneId,
                            nowMillis = startTime,
                            excludedPackages = excludedPackages,
                        )

                        database.withTransaction {
                            if (screenEntities.isNotEmpty()) {
                                screenEventDao.insertIgnoreDuplicates(screenEntities)
                            }
                            if (computed.dailyUsages.isNotEmpty()) {
                                dailyUsageDao.upsertAll(computed.dailyUsages)
                            }
                            if (computed.hourlyUsages.isNotEmpty()) {
                                hourlyUsageDao.upsertAll(computed.hourlyUsages)
                            }
                            val groupedApps = computed.appUsages.groupBy { it.date }
                            for (daily in computed.dailyUsages) {
                                appUsageDao.deleteByDate(daily.date)
                                val dayApps = groupedApps[daily.date].orEmpty()
                                if (dayApps.isNotEmpty()) {
                                    appUsageDao.upsertAll(dayApps)
                                }
                            }
                        }

                        preferencesRepository.updateProcessingCheckpoints(
                            lastProcessedTimestamp = startTime,
                            lastEventRetrievalTimestamp = startTime,
                        )

                        diagnosticRepository.logRun(
                            DiagnosticLogEntity(
                                timestamp = startTime,
                                workerName = workerName,
                                status = "SUCCESS",
                                eventsProcessed = result.events.size,
                                windowStart = queryStart,
                                windowEnd = startTime,
                                errorMessage = null,
                                durationMs = (timeProvider.nowMillis() - startTime).coerceAtLeast(0L),
                            ),
                        )

                        val appEvents = result.events.filter {
                            (it.eventType == UsageEventTypes.ACTIVITY_RESUMED ||
                                it.eventType == UsageEventTypes.KEYGUARD_HIDDEN) &&
                                it.packageName.isNotBlank()
                        }
                        UsageSyncOutcome.Success(
                            eventsIngested = result.events.size,
                            daysUpdated = computed.dailyUsages.size,
                            appActivityEvents = appEvents,
                            defaultLauncherPackage = launcherPkg,
                        )
                    } catch (t: Throwable) {
                        val safeMessage = sanitizeSyncError(t)
                        diagnosticRepository.logRun(
                            DiagnosticLogEntity(
                                timestamp = startTime,
                                workerName = workerName,
                                status = "FAILED",
                                eventsProcessed = result.events.size,
                                windowStart = queryStart,
                                windowEnd = startTime,
                                errorMessage = safeMessage,
                                durationMs = (timeProvider.nowMillis() - startTime).coerceAtLeast(0L),
                            ),
                        )
                        UsageSyncOutcome.Failed(safeMessage)
                    }
                }
            }
        }
    }

    private fun eventTypeNameForStorage(eventType: Int): String? = when (eventType) {
        UsageEventTypes.SCREEN_INTERACTIVE -> "SCREEN_INTERACTIVE"
        UsageEventTypes.SCREEN_NON_INTERACTIVE -> "SCREEN_NON_INTERACTIVE"
        UsageEventTypes.KEYGUARD_SHOWN -> "KEYGUARD_SHOWN"
        UsageEventTypes.KEYGUARD_HIDDEN -> "KEYGUARD_HIDDEN"
        UsageEventTypes.USER_INTERACTION -> "USER_INTERACTION"
        UsageEventTypes.DEVICE_SHUTDOWN -> "DEVICE_SHUTDOWN"
        UsageEventTypes.DEVICE_STARTUP -> "DEVICE_STARTUP"
        else -> null
    }

    private fun sanitizeSyncError(t: Throwable): String = when (t) {
        is SecurityException -> "Usage Access permission revoked or unavailable"
        is android.database.sqlite.SQLiteException -> "Local database write failed"
        is IllegalStateException -> "System usage stream unavailable"
        is IllegalArgumentException -> "Invalid sync window requested"
        else -> "Local usage sync interrupted"
    }

    private companion object {
        const val FOREGROUND_THROTTLE_MS = 60_000L
        const val INITIAL_BACKFILL_MS = 7L * 24L * 60L * 60L * 1000L
        const val OVERLAP_RECONCILE_MS = 48L * 60L * 60L * 1000L
        const val MIDNIGHT_LOOKBACK_MS = 12L * 60L * 60L * 1000L
    }
}
