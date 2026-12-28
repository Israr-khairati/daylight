package com.daylight.app.data.repository

import androidx.room.withTransaction
import com.daylight.app.core.database.DaylightDatabase
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.data.dao.AppUsageDao
import com.daylight.app.data.dao.BatterySampleDao
import com.daylight.app.data.dao.DailyUsageDao
import com.daylight.app.data.dao.DiagnosticLogDao
import com.daylight.app.data.dao.HourlyUsageDao
import com.daylight.app.data.dao.PersonalNoteDao
import com.daylight.app.data.dao.ScreenEventDao
import com.daylight.app.data.dao.SleepSessionDao
import com.daylight.app.data.entities.DiagnosticLogEntity
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

data class LocalDataSummary(
    val sleepSessionCount: Int = 0,
    val dailyUsageCount: Int = 0,
    val hourlyUsageCount: Int = 0,
    val appUsageCount: Int = 0,
    val screenEventCount: Int = 0,
    val personalNoteCount: Int = 0,
    val diagnosticLogCount: Int = 0,
) {
    val totalRecords: Int
        get() = sleepSessionCount +
            dailyUsageCount +
            hourlyUsageCount +
            appUsageCount +
            screenEventCount +
            personalNoteCount
}

interface DiagnosticRepository {
    fun observeRecentLogs(limit: Int = 50): Flow<List<DiagnosticLogEntity>>
    fun observeLatestLog(): Flow<DiagnosticLogEntity?>
    suspend fun logRun(entry: DiagnosticLogEntity)
}

@Singleton
class RoomDiagnosticRepository @Inject constructor(
    private val diagnosticLogDao: DiagnosticLogDao,
) : DiagnosticRepository {

    override fun observeRecentLogs(limit: Int): Flow<List<DiagnosticLogEntity>> =
        diagnosticLogDao.observeRecent(limit)

    override fun observeLatestLog(): Flow<DiagnosticLogEntity?> =
        diagnosticLogDao.observeLatest()

    override suspend fun logRun(entry: DiagnosticLogEntity) {
        diagnosticLogDao.insertBounded(entry, maxEntries = MAX_DIAGNOSTIC_LOGS)
    }

    private companion object {
        const val MAX_DIAGNOSTIC_LOGS = 100
    }
}

interface DataManagementRepository {
    fun observeLocalDataSummary(): Flow<LocalDataSummary>
    suspend fun clearUsageRecords()
    suspend fun clearSleepRecords()
    suspend fun clearAllApplicationData(preserveOnboarding: Boolean = true)
}

@Singleton
class RoomDataManagementRepository @Inject constructor(
    private val database: DaylightDatabase,
    private val sleepSessionDao: SleepSessionDao,
    private val dailyUsageDao: DailyUsageDao,
    private val hourlyUsageDao: HourlyUsageDao,
    private val appUsageDao: AppUsageDao,
    private val screenEventDao: ScreenEventDao,
    private val batterySampleDao: BatterySampleDao,
    private val personalNoteDao: PersonalNoteDao,
    private val diagnosticLogDao: DiagnosticLogDao,
    private val preferencesRepository: UserPreferencesRepository,
) : DataManagementRepository {

    override fun observeLocalDataSummary(): Flow<LocalDataSummary> {
        val primaryCounts = combine(
            sleepSessionDao.observeActiveCount(),
            dailyUsageDao.observeCount(),
            hourlyUsageDao.observeCount(),
            appUsageDao.observeCount(),
        ) { sleepCount, dailyCount, hourlyCount, appCount ->
            arrayOf(sleepCount, dailyCount, hourlyCount, appCount)
        }
        val secondaryCounts = combine(
            screenEventDao.observeCount(),
            personalNoteDao.observeCount(),
            diagnosticLogDao.observeCount(),
        ) { eventCount, noteCount, diagCount ->
            arrayOf(eventCount, noteCount, diagCount)
        }
        return combine(primaryCounts, secondaryCounts) { primary, secondary ->
            LocalDataSummary(
                sleepSessionCount = primary[0],
                dailyUsageCount = primary[1],
                hourlyUsageCount = primary[2],
                appUsageCount = primary[3],
                screenEventCount = secondary[0],
                personalNoteCount = secondary[1],
                diagnosticLogCount = secondary[2],
            )
        }
    }

    override suspend fun clearUsageRecords() {
        database.withTransaction {
            appUsageDao.deleteAll()
            hourlyUsageDao.deleteAll()
            dailyUsageDao.deleteAll()
            screenEventDao.deleteAll()
            batterySampleDao.deleteAll()
        }
        preferencesRepository.resetProcessingCheckpoints()
    }

    override suspend fun clearSleepRecords() {
        database.withTransaction {
            sleepSessionDao.deleteAll()
        }
    }

    override suspend fun clearAllApplicationData(preserveOnboarding: Boolean) {
        database.withTransaction {
            personalNoteDao.deleteAll()
            sleepSessionDao.deleteAll()
            appUsageDao.deleteAll()
            hourlyUsageDao.deleteAll()
            dailyUsageDao.deleteAll()
            screenEventDao.deleteAll()
            batterySampleDao.deleteAll()
            diagnosticLogDao.deleteAll()
            database.appLimitDao().deleteAll()
        }
        preferencesRepository.resetAllPreferencesPreservingOnboarding(preserveOnboarding)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindSleepRepository(impl: RoomSleepRepository): SleepRepository

    @Binds
    @Singleton
    abstract fun bindUsageRepository(impl: RoomUsageRepository): UsageRepository

    @Binds
    @Singleton
    abstract fun bindPersonalNoteRepository(impl: RoomPersonalNoteRepository): PersonalNoteRepository

    @Binds
    @Singleton
    abstract fun bindDiagnosticRepository(impl: RoomDiagnosticRepository): DiagnosticRepository

    @Binds
    @Singleton
    abstract fun bindDataManagementRepository(
        impl: RoomDataManagementRepository,
    ): DataManagementRepository
}
