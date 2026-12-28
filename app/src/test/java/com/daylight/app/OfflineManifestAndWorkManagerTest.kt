package com.daylight.app

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import com.daylight.app.system.usage.AndroidPackageMetadataResolver
import com.daylight.app.workers.BackgroundSyncStatusProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OfflineManifestAndWorkManagerTest {

    @Test
    fun mergedManifest_containsNoForbiddenNetworkingOrBroadPackagePermissions() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val permissions = pkgInfo.requestedPermissions?.toSet() ?: emptySet()

        assertFalse("INTERNET must never be present", permissions.contains(android.Manifest.permission.INTERNET))
        assertFalse(
            "ACCESS_NETWORK_STATE must be stripped",
            permissions.contains(android.Manifest.permission.ACCESS_NETWORK_STATE),
        )
        assertFalse(
            "ACCESS_WIFI_STATE must never be present",
            permissions.contains(android.Manifest.permission.ACCESS_WIFI_STATE),
        )
        assertFalse(
            "QUERY_ALL_PACKAGES must not be declared",
            permissions.contains(android.Manifest.permission.QUERY_ALL_PACKAGES),
        )
        assertTrue(
            "PACKAGE_USAGE_STATS must be declared",
            permissions.contains(android.Manifest.permission.PACKAGE_USAGE_STATS),
        )
    }

    @Test
    fun workManager_initializesSafelyWithoutAccessNetworkState() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        (context.applicationContext as? DaylightApplication)?.startupWorkSyncJob?.join()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder()
                .setExecutor(androidx.work.testing.SynchronousExecutor())
                .build(),
        )
        val provider = BackgroundSyncStatusProvider(context)
        val status = provider.observeStatus().first()
        assertTrue(
            "WorkManager unavailable: ${status.stateLabel}",
            status.isWorkManagerAvailable,
        )
        assertFalse(status.isPeriodicSyncScheduled)
    }

    @Test
    fun packageMetadataResolver_handlesUnavailablePackagesGracefully() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val resolver = AndroidPackageMetadataResolver(context)
        val missing = resolver.resolve("com.nonexistent.hidden_app")

        assertFalse(missing.isMetadataResolved)
        assertEquals("Hidden app", missing.displayName)
        assertNull(missing.icon)
    }

    @Test
    fun packageMetadataResolver_cachesRepeatedLookupsInMemory() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val resolver = AndroidPackageMetadataResolver(context)
        val first = resolver.resolve("com.nonexistent.cached_test")
        val second = resolver.resolve("com.nonexistent.cached_test")
        assertTrue("Repeated resolution should return cached instance", first === second)
        resolver.clearCache()
    }

    @Test
    fun manifest_registersBedtimeAlarmAndWidgetWithoutExactAlarmPermission() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_RECEIVERS,
        )
        val permissions = pkgInfo.requestedPermissions?.toSet() ?: emptySet()
        assertFalse(permissions.contains("android.permission.SCHEDULE_EXACT_ALARM"))
        assertFalse(permissions.contains("android.permission.USE_EXACT_ALARM"))

        val receivers = pkgInfo.receivers?.toList() ?: emptyList()
        val alarmReceiver = receivers.firstOrNull { it.name.endsWith("BedtimeAlarmReceiver") }
        val widgetReceiver = receivers.firstOrNull { it.name.endsWith("DaylightWidgetProvider") }
        assertTrue(alarmReceiver != null)
        assertFalse("BedtimeAlarmReceiver must be non-exported", alarmReceiver!!.exported)
        assertTrue(widgetReceiver != null)
        assertTrue("DaylightWidgetProvider must be exported for launcher updates", widgetReceiver!!.exported)
    }

    @Test
    fun bedtimeAlarmScheduler_schedulesAndCancelsWindowWithoutPermissions() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val fixedTime = object : com.daylight.app.core.utilities.TimeProvider {
            override fun nowMillis(): Long = 1_766_500_000_000L
            override fun zoneId(): java.time.ZoneId = java.time.ZoneId.of("Asia/Kolkata")
        }
        val scheduler = com.daylight.app.system.notifications.BedtimeAlarmScheduler(context, fixedTime)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val shadowAlarm = org.robolectric.Shadows.shadowOf(alarmManager)

        scheduler.syncBedtimeAlarm(
            com.daylight.app.core.preferences.DaylightPreferences(
                notificationsEnabled = true,
                sleepReminderEnabled = true,
                preferredBedtimeMinutes = 23 * 60,
            ),
        )
        assertEquals(1, shadowAlarm.scheduledAlarms.size)

        scheduler.syncBedtimeAlarm(
            com.daylight.app.core.preferences.DaylightPreferences(
                notificationsEnabled = false,
                sleepReminderEnabled = true,
                preferredBedtimeMinutes = 23 * 60,
            ),
        )
        assertEquals(0, shadowAlarm.scheduledAlarms.size)
    }
}
