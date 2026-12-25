package com.daylight.app.system.battery

import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.BatterySampleDao
import com.daylight.app.data.entities.BatterySampleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Passively records lightweight battery percentage checkpoints strictly during
 * existing foreground lifecycle hooks or explicit sync runs without spawning
 * background alarms, receivers, sensors, or polling loops.
 */
@Singleton
class BatteryCheckpointTracker @Inject constructor(
    private val batterySampleDao: BatterySampleDao,
    private val batteryStatusProvider: BatteryStatusProvider,
    private val timeProvider: TimeProvider,
) {
    private val mutex = Mutex()

    suspend fun capturePassiveSample(source: String): BatterySampleEntity? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val snapshot = batteryStatusProvider.currentSnapshot()
            val level = snapshot.levelPercent ?: return@withContext null
            val now = timeProvider.nowMillis()
            val latest = batterySampleDao.getLatest()
            if (latest != null &&
                (now - latest.timestamp) in 0L until MIN_SAMPLE_INTERVAL_MS &&
                latest.levelPercent == level &&
                latest.isCharging == snapshot.isCharging
            ) {
                return@withContext latest
            }

            val sample = BatterySampleEntity(
                timestamp = now,
                levelPercent = level,
                isCharging = snapshot.isCharging,
                source = source,
            )
            batterySampleDao.insertIgnore(sample)
            sample
        }
    }

    private companion object {
        const val MIN_SAMPLE_INTERVAL_MS = 5L * 60L * 1000L
    }
}
