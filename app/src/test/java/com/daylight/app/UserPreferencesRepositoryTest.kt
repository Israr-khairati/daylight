package com.daylight.app

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.core.app.ApplicationProvider
import com.daylight.app.core.preferences.DataStoreUserPreferencesRepository
import com.daylight.app.core.preferences.DaylightPreferences
import com.daylight.app.core.preferences.ThemeMode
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
class UserPreferencesRepositoryTest {

    private fun createRepo(): DataStoreUserPreferencesRepository {
        val file = ApplicationProvider.getApplicationContext<android.content.Context>()
            .filesDir.resolve("prefs_test_${System.nanoTime()}.preferences_pb")
        return DataStoreUserPreferencesRepository(
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                produceFile = { file },
            ),
        )
    }

    @Test
    fun defaults_matchPrdExpectations() = runTest {
        val repo = createRepo()
        val prefs = repo.preferencesFlow.first()

        assertEquals(ThemeMode.CLOUD_MIST, prefs.themeMode)
        assertFalse(prefs.onboardingCompleted)
        assertFalse(prefs.backgroundSyncEnabled)
        assertNull(prefs.dailyScreenTimeGoalMinutes)
        assertNull(prefs.preferredSleepGoalMinutes)
        assertFalse(prefs.notificationsEnabled)
        assertEquals(DaylightPreferences.DEFAULT_RAW_EVENT_RETENTION_DAYS, prefs.rawEventRetentionDays)
    }

    @Test
    fun updatesAndCheckpointReset_persistCorrectly() = runTest {
        val repo = createRepo()
        repo.setThemeMode(ThemeMode.AMOLED_BLACK)
        repo.setBackgroundSyncEnabled(true)
        repo.setDailyScreenTimeGoalMinutes(240)
        repo.setPreferredSleepGoalMinutes(480)
        repo.setPreferredSleepWindow(1380, 420)
        repo.setRawEventRetentionDays(60)
        repo.updateProcessingCheckpoints(100_000L, 100_500L)

        val updated = repo.preferencesFlow.first()
        assertEquals(ThemeMode.AMOLED_BLACK, updated.themeMode)
        assertTrue(updated.backgroundSyncEnabled)
        assertEquals(240, updated.dailyScreenTimeGoalMinutes)
        assertEquals(480, updated.preferredSleepGoalMinutes)
        assertEquals(1380, updated.preferredBedtimeMinutes)
        assertEquals(420, updated.preferredWakeTimeMinutes)
        assertEquals(60, updated.rawEventRetentionDays)
        assertEquals(100_000L, updated.lastProcessedTimestamp)
        assertEquals(100_500L, updated.lastEventRetrievalTimestamp)

        repo.resetProcessingCheckpoints()
        val afterReset = repo.preferencesFlow.first()
        assertNull(afterReset.lastProcessedTimestamp)
        assertNull(afterReset.lastEventRetrievalTimestamp)
        assertTrue(afterReset.dailyScreenTimeGoalMinutes == 240)
    }

    @Test
    fun corruptedFile_recoversCleanlyOnReadAndEdit() = runTest {
        val file = ApplicationProvider.getApplicationContext<android.content.Context>()
            .filesDir.resolve("corrupt_prefs_${System.nanoTime()}.preferences_pb")
        file.writeBytes(byteArrayOf(0x7F, 0x01, 0x02, 0x03, 0x04, 0x05))

        val repo = DataStoreUserPreferencesRepository(
            PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                produceFile = { file },
            ),
        )

        val recovered = repo.preferencesFlow.first()
        assertEquals(ThemeMode.CLOUD_MIST, recovered.themeMode)

        repo.setThemeMode(ThemeMode.AMOLED_BLACK)
        repo.setOnboardingCompleted(true)
        val afterEdit = repo.preferencesFlow.first()
        assertEquals(ThemeMode.AMOLED_BLACK, afterEdit.themeMode)
        assertTrue(afterEdit.onboardingCompleted)
    }
}
