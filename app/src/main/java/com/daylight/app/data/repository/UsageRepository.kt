package com.daylight.app.data.repository

import com.daylight.app.data.dao.AppUsageDao
import com.daylight.app.data.dao.DailyUsageDao
import com.daylight.app.data.dao.HourlyUsageDao
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.HourlyUsageEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

interface UsageRepository {
    fun observeDailyUsage(date: String): Flow<DailyUsageEntity?>
    fun observeAllDailyUsage(): Flow<List<DailyUsageEntity>>
    fun observeAllHourlyUsage(): Flow<List<HourlyUsageEntity>>
    fun observeHourlyUsage(date: String): Flow<List<HourlyUsageEntity>>
    fun observeAppUsage(date: String): Flow<List<AppUsageEntity>>
    fun observeAppUsageSince(startDate: String): Flow<List<AppUsageEntity>>
    fun observePackageUsageRange(
        packageName: String,
        startDate: String,
        endDate: String,
    ): Flow<List<AppUsageEntity>>
    fun observeDailyCount(): Flow<Int>
    suspend fun deleteAllUsageData()
}

@Singleton
class RoomUsageRepository @Inject constructor(
    private val dailyUsageDao: DailyUsageDao,
    private val hourlyUsageDao: HourlyUsageDao,
    private val appUsageDao: AppUsageDao,
) : UsageRepository {

    override fun observeDailyUsage(date: String): Flow<DailyUsageEntity?> =
        dailyUsageDao.observeByDate(date)

    override fun observeAllDailyUsage(): Flow<List<DailyUsageEntity>> =
        dailyUsageDao.observeAll()

    override fun observeAllHourlyUsage(): Flow<List<HourlyUsageEntity>> =
        hourlyUsageDao.observeAll()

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

    override fun observeDailyCount(): Flow<Int> =
        dailyUsageDao.observeCount()

    override suspend fun deleteAllUsageData() {
        appUsageDao.deleteAll()
        hourlyUsageDao.deleteAll()
        dailyUsageDao.deleteAll()
    }
}
