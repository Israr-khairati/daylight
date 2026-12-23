package com.daylight.app.system.battery

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

data class BatterySnapshot(
    val levelPercent: Int?,
    val isCharging: Boolean?,
)

interface BatteryStatusProvider {
    fun currentSnapshot(): BatterySnapshot
}

@Singleton
class AndroidBatteryStatusProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : BatteryStatusProvider {

    override fun currentSnapshot(): BatterySnapshot {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val stickyIntent = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )

        val levelFromSticky = stickyIntent?.let { intent ->
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) (level * 100) / scale else null
        }

        val capacityFromManager = batteryManager
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 }

        val chargingFromSticky = stickyIntent?.let { intent ->
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            when (status) {
                BatteryManager.BATTERY_STATUS_CHARGING,
                BatteryManager.BATTERY_STATUS_FULL,
                -> true
                BatteryManager.BATTERY_STATUS_DISCHARGING,
                BatteryManager.BATTERY_STATUS_NOT_CHARGING,
                -> false
                else -> null
            }
        }

        val isCharging = chargingFromSticky ?: batteryManager?.isCharging
        return BatterySnapshot(
            levelPercent = capacityFromManager ?: levelFromSticky,
            isCharging = isCharging,
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BatteryModule {
    @Binds
    @Singleton
    abstract fun bindBatteryStatusProvider(
        impl: AndroidBatteryStatusProvider,
    ): BatteryStatusProvider
}
