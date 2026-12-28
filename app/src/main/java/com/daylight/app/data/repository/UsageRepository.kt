package com.daylight.app.data.repository

import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.AppLimitDao
import com.daylight.app.data.dao.AppUsageDao
import com.daylight.app.data.dao.DailyUsageDao
import com.daylight.app.data.dao.HourlyUsageDao
import com.daylight.app.data.entities.AppLimitEntity
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.HourlyUsageEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

interface UsageRepository {
    fun observeDailyUsage(date: String): Flow<DailyUsageEntity?>
    fun observeAllDailyUsage(): Flow<List<DailyUsageEntity>>
    fun observeDailyUsageSince(startDate: String): Flow<List<DailyUsageEntity>> = observeAllDailyUsage()
    fun observeAllHourlyUsage(): Flow<List<HourlyUsageEntity>>
    fun observeHourlyUsageSince(startDate: String): Flow<List<HourlyUsageEntity>> = observeAllHourlyUsage()
    fun observeHourlyUsage(date: String): Flow<List<HourlyUsageEntity>>
    fun observeAppUsage(date: String): Flow<List<AppUsageEntity>>
    fun observeAppUsageSince(startDate: String): Flow<List<AppUsageEntity>>
    fun observePackageUsageRange(
        packageName: String,
        startDate: String,
        endDate: String,
    ): Flow<List<AppUsageEntity>>
    fun observeAppLimits(): Flow<List<AppLimitEntity>> = flowOf(emptyList())
    fun observeAppLimit(packageName: String): Flow<AppLimitEntity?> = flowOf(null)
    suspend fun setAppLimit(packageName: String, dailyLimitMinutes: Int?) = Unit
    fun observeDailyCount(): Flow<Int>
    suspend fun deleteAllUsageData()
}

@Singleton
class RoomUsageRepository @Inject constructor(
    private val dailyUsageDao: DailyUsageDao,
    private val hourlyUsageDao: HourlyUsageDao,
    private val appUsageDao: AppUsageDao,
    private val appLimitDao: AppLimitDao,
    private val timeProvider: TimeProvider,
) : UsageRepository {

    override fun observeDailyUsage(date: String): Flow<DailyUsageEntity?> =
        dailyUsageDao.observeByDate(date)

    override fun observeAllDailyUsage(): Flow<List<DailyUsageEntity>> =
        dailyUsageDao.observeAll()

    override fun observeDailyUsageSince(startDate: String): Flow<List<DailyUsageEntity>> =
        dailyUsageDao.observeSince(startDate)

    override fun observeAllHourlyUsage(): Flow<List<HourlyUsageEntity>> =
        hourlyUsageDao.observeAll()

    override fun observeHourlyUsageSince(startDate: String): Flow<List<HourlyUsageEntity>> =
        hourlyUsageDao.observeSince(startDate)

    override fun observeHourlyUsage(date: String): Flow<List<HourlyUsageEntity>> =
        hourlyUsageDao.observeByDate(date)

    override fun observeAppUsage(date: String): Flow<List<AppUsageEntity>> =
        appUsageDao.observeByDate(date)

    override fun observeAppUsageSince(startDate: String): Flow<List<AppUsageEntity>> =
        appUsageDao.observeSince(startDate)

    override fun observePackageUsageRange(
        packageName: String,
        startDate: String,
        endDate: String,
    ): Flow<List<AppUsageEntity>> =
        appUsageDao.observePackageRange(packageName, startDate, endDate)

    override fun observeAppLimits(): Flow<List<AppLimitEntity>> =
        appLimitDao.observeAll()

    override fun observeAppLimit(packageName: String): Flow<AppLimitEntity?> =
        appLimitDao.observeForPackage(packageName)

    override suspend fun setAppLimit(packageName: String, dailyLimitMinutes: Int?) {
        if (dailyLimitMinutes == null || dailyLimitMinutes <= 0) {
            appLimitDao.deleteByPackage(packageName)
        } else {
            appLimitDao.upsert(
                AppLimitEntity(
                    packageName = packageName,
                    dailyLimitMinutes = dailyLimitMinutes.coerceIn(5, 720),
                    updatedAt = timeProvider.nowMillis(),
                ),
            )
        }
    }

    override fun observeDailyCount(): Flow<Int> =
        dailyUsageDao.observeCount()

    override suspend fun deleteAllUsageData() {
        appUsageDao.deleteAll()
        hourlyUsageDao.deleteAll()
        dailyUsageDao.deleteAll()
    }
}
