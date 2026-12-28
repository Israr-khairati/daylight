package com.daylight.app

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.daylight.app.core.permissions.DaylightPermissionState
import com.daylight.app.core.permissions.PermissionChecker
import com.daylight.app.core.preferences.DaylightPreferences
import com.daylight.app.core.preferences.ThemeMode
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.entities.HourlyUsageEntity
import com.daylight.app.data.entities.PersonalNoteEntity
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.data.repository.PersonalNoteRepository
import com.daylight.app.data.repository.SleepRepository
import com.daylight.app.domain.sleep.SleepSessionType
import com.daylight.app.ui.components.BottomNavDestination
import com.daylight.app.ui.components.DailyTrendBarChart
import com.daylight.app.ui.components.DaylightBottomNavBar
import com.daylight.app.ui.components.DaylightCalloutBadge
import com.daylight.app.ui.components.DaylightDivider
import com.daylight.app.ui.components.DaylightGroupedSection
import com.daylight.app.ui.components.DaylightHeroCard
import com.daylight.app.ui.components.DaylightKeyValueRow
import com.daylight.app.ui.components.DaylightPill
import com.daylight.app.ui.components.DaylightScreenBackground
import com.daylight.app.ui.components.HourlyUsageBarChart
import com.daylight.app.ui.components.ProportionalAppBreakdownBar
import com.daylight.app.ui.components.SleepDurationBarChart
import com.daylight.app.ui.components.StatisticTile
import com.daylight.app.ui.onboarding.OnboardingScreen
import com.daylight.app.ui.onboarding.OnboardingViewModel
import com.daylight.app.ui.settings.GoalsScreen
import com.daylight.app.ui.settings.SettingsViewModel
import com.daylight.app.ui.sleep.SleepScreen
import com.daylight.app.ui.sleep.SleepViewModel
import com.daylight.app.ui.theme.DaylightTheme
import com.daylight.app.ui.theme.LocalDaylightColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class ComposeOnboardingAndThemeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun onboardingFlow_advancesThroughAllStepsAndPersistsCompletion() {
        val fakePrefs = FakeUserPreferencesRepository()
        val viewModel = OnboardingViewModel(FakePermissionChecker(), fakePrefs)
        var completed = false

        composeRule.setContent {
            DaylightTheme(themeMode = ThemeMode.MIDNIGHT_SLATE) {
                OnboardingScreen(
                    onFinished = { completed = true },
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithText("Welcome to Daylight").assertIsDisplayed()
        composeRule.onNodeWithText("Continue").performClick()

        composeRule.onNodeWithText("How Sleep Estimation Works").assertIsDisplayed()
        composeRule.onNodeWithText("Continue").performClick()

        composeRule.onNodeWithText("Built to Stay Offline").assertIsDisplayed()
        composeRule.onNodeWithText("Continue").performClick()

        composeRule.onNodeWithText("Usage Access Permission").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Toggle greyed out on Android 13–15?").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Skip for now").performClick()

        composeRule.onNodeWithText("Limited Mode Selected").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Open Dashboard").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) { completed }
        assertTrue(completed)
        assertTrue(fakePrefs.state.value.onboardingCompleted)
    }

    @Test
    fun bottomNavBar_displaysAllFourDestinationsInAmoledTheme() {
        val destinations = listOf(
            BottomNavDestination("home", "Home", Icons.Outlined.Home),
            BottomNavDestination("sleep", "Sleep", Icons.Outlined.Bedtime),
            BottomNavDestination("usage", "Usage", Icons.Outlined.BarChart),
            BottomNavDestination("insights", "Insights", Icons.Outlined.Insights),
        )
        var selectedRoute = "home"

        composeRule.setContent {
            DaylightTheme(themeMode = ThemeMode.AMOLED_BLACK) {
                DaylightBottomNavBar(
                    destinations = destinations,
                    currentRoute = selectedRoute,
                    onNavigate = { selectedRoute = it },
                )
            }
        }

        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Sleep").assertIsDisplayed()
        composeRule.onNodeWithText("Usage").assertIsDisplayed()
        composeRule.onNodeWithText("Insights").assertIsDisplayed()
        composeRule.onNodeWithText("Sleep").performClick()
        assertTrue(selectedRoute == "sleep")
    }

    @Test
    fun goalsScreen_rendersFlowRowChipsAndUpdatesGoalsInMidnightSlate() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val fakePrefs = FakeUserPreferencesRepository()
        val settingsViewModel = SettingsViewModel(
            preferencesRepository = fakePrefs,
            permissionChecker = FakePermissionChecker(),
            personalNoteRepository = FakePersonalNoteRepository(),
            backgroundSyncScheduler = object : com.daylight.app.workers.BackgroundSyncScheduler {
                override fun syncSchedule(enabled: Boolean) = Unit
            },
            bedtimeAlarmScheduler = com.daylight.app.system.notifications.BedtimeAlarmScheduler(
                context,
                object : TimeProvider {
                    override fun nowMillis() = 1_766_500_000_000L
                    override fun zoneId() = ZoneId.of("Asia/Kolkata")
                },
            ),
            usageRepository = FakeNoOpUsageRepository(),
            packageMetadataResolver = com.daylight.app.system.usage.AndroidPackageMetadataResolver(context),
        )

        composeRule.setContent {
            DaylightTheme(themeMode = ThemeMode.MIDNIGHT_SLATE) {
                GoalsScreen(
                    onBack = {},
                    viewModel = settingsViewModel,
                )
            }
        }

        composeRule.onNodeWithText("3h").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("8h").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("11 PM – 7 AM").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("3h").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            fakePrefs.state.value.dailyScreenTimeGoalMinutes == 180
        }

        composeRule.onNodeWithText("8h").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            fakePrefs.state.value.preferredSleepGoalMinutes == 480
        }

        composeRule.onNodeWithText("11 PM – 7 AM").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            fakePrefs.state.value.preferredBedtimeMinutes == 1380 &&
                fakePrefs.state.value.preferredWakeTimeMinutes == 420
        }
    }

    @Test
    fun settingsScreen_showsOfflineUpdatesAndReleasesRow() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val fakePrefs = FakeUserPreferencesRepository()
        val settingsViewModel = SettingsViewModel(
            preferencesRepository = fakePrefs,
            permissionChecker = FakePermissionChecker(),
            personalNoteRepository = FakePersonalNoteRepository(),
            backgroundSyncScheduler = object : com.daylight.app.workers.BackgroundSyncScheduler {
                override fun syncSchedule(enabled: Boolean) = Unit
            },
            bedtimeAlarmScheduler = com.daylight.app.system.notifications.BedtimeAlarmScheduler(
                context,
                object : TimeProvider {
                    override fun nowMillis() = 1_766_500_000_000L
                    override fun zoneId() = ZoneId.of("Asia/Kolkata")
                },
            ),
            usageRepository = FakeNoOpUsageRepository(),
            packageMetadataResolver = com.daylight.app.system.usage.AndroidPackageMetadataResolver(context),
        )

        composeRule.setContent {
            DaylightTheme {
                com.daylight.app.ui.settings.SettingsScreen(
                    onBack = {},
                    onOpenGoals = {},
                    onOpenPreferences = {},
                    onOpenNotifications = {},
                    onOpenNotes = {},
                    onOpenPrivacy = {},
                    onOpenDiagnostics = {},
                    onReplayOnboarding = {},
                    viewModel = settingsViewModel,
                )
            }
        }

        composeRule.onNodeWithText("Updates & releases").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("opens browser / Obtainium", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun sleepScreen_andHeroComponentsRenderWithoutErrorsInAmoledBlack() {
        val zone = ZoneId.of("UTC")
        val wake = ZonedDateTime.of(2026, 12, 23, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        val start = ZonedDateTime.of(2026, 12, 22, 23, 35, 0, 0, zone).toInstant().toEpochMilli()
        val sampleSession = SleepSessionEntity(
            id = 1L,
            startTime = start,
            endTime = wake,
            wakeDate = "2026-12-23",
            durationMinutes = 445,
            confidenceScore = 76,
            confidenceBreakdown = "Duration +32, Overnight +15",
            interruptionMinutes = 2,
            interruptionCount = 1,
            sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
            dataCompleteness = "COMPLETE",
            detectionMethod = "SCREEN_INACTIVITY",
            zoneId = zone.id,
            createdAt = wake,
        )
        val fakePrefs = FakeUserPreferencesRepository()
        val fakeSleepRepo = FakeSleepRepository(listOf(sampleSession))
        val fixedTimeProvider = object : TimeProvider {
            override fun nowMillis(): Long = wake + 3_600_000L
            override fun zoneId(): ZoneId = zone
            override fun todayDate(): LocalDate = LocalDate.of(2026, 12, 23)
        }
        val sleepViewModel = SleepViewModel(fakeSleepRepo, fakePrefs, fixedTimeProvider)

        composeRule.setContent {
            DaylightTheme(themeMode = ThemeMode.AMOLED_BLACK) {
                val colors = LocalDaylightColors.current
                Column {
                    DaylightHeroCard(accentColor = colors.sleepAccent) {
                        DaylightPill(text = "Estimated Window", tint = colors.sleepAccent)
                        StatisticTile(
                            label = "Bedtime",
                            value = "11:35 PM",
                            icon = Icons.Outlined.Bedtime,
                            accentColor = colors.sleepAccent,
                        )
                        Text("Hero container active")
                    }
                    SleepScreen(
                        onOpenSleepDetails = {},
                        viewModel = sleepViewModel,
                    )
                }
            }
        }

        composeRule.onNodeWithText("Estimated Window").assertIsDisplayed()
        composeRule.onNodeWithText("11:35 PM").assertIsDisplayed()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("7h 25m", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onAllNodesWithText("7h 25m", substring = true)[0].assertIsDisplayed()
    }

    @Test
    fun mobileFitAndFontScaling_chartsAndGroupedRowsRenderWithoutClipping() {
        val trendEntries = listOf(
            "2026-12-17" to 190,
            "2026-12-18" to 210,
            "2026-12-19" to 175,
            "2026-12-20" to 225,
            "2026-12-21" to 160,
            "2026-12-22" to 250,
            "2026-12-23" to 205,
        )
        val sleepEntries = listOf(
            "2026-12-17" to 420,
            "2026-12-18" to 450,
            "2026-12-19" to 405,
            "2026-12-20" to 480,
            "2026-12-21" to 430,
            "2026-12-22" to 415,
            "2026-12-23" to 445,
        )
        val hourlyEntries = listOf(
            HourlyUsageEntity("2026-12-23", 9, 25, 4),
            HourlyUsageEntity("2026-12-23", 14, 48, 7),
            HourlyUsageEntity("2026-12-23", 23, 18, 3),
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                DaylightTheme(themeMode = ThemeMode.MIDNIGHT_SLATE) {
                    Box(
                        modifier = Modifier
                            .width(360.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Column {
                            ProportionalAppBreakdownBar(
                                segments = listOf(
                                    "Google Chrome" to 95,
                                    "WhatsApp Messenger" to 55,
                                    "YouTube" to 42,
                                ),
                            )
                            DaylightGroupedSection {
                                DaylightKeyValueRow(
                                    label = "Night usage (11 PM to 6 AM)",
                                    value = "35m",
                                )
                                DaylightDivider()
                                DaylightKeyValueRow(
                                    label = "7-day daily average",
                                    value = "4h 05m",
                                )
                            }
                            HourlyUsageBarChart(hourlyUsages = hourlyEntries)
                            DailyTrendBarChart(entries = trendEntries)
                            SleepDurationBarChart(entries = sleepEntries, goalMinutes = 480)
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithText("Google Chrome").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("WhatsApp Messenger").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Night usage (11 PM to 6 AM)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("35m").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("4h 05m").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("3h 25m").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("7h 25m").performScrollTo().assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithContentDescription("7h 25m", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            composeRule.onAllNodesWithContentDescription("48m, 7 unlocks", substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun cloudMistDefaultTheme_rendersHeroCalloutBadgeAndTrendCurve() {
        composeRule.setContent {
            DaylightTheme(themeMode = ThemeMode.CLOUD_MIST) {
                val colors = LocalDaylightColors.current
                DaylightScreenBackground {
                    Column {
                        DaylightHeroCard(accentColor = colors.sleepAccent) {
                            DaylightCalloutBadge(text = if (!colors.isDark) "Cloud Mist Active" else "Dark Active")
                            StatisticTile(
                                label = "Bedtime",
                                value = "11:35 PM",
                                icon = Icons.Outlined.Bedtime,
                                accentColor = colors.sleepAccent,
                            )
                        }
                        DailyTrendBarChart(
                            entries = listOf(
                                "2026-12-21" to 160,
                                "2026-12-22" to 215,
                                "2026-12-23" to 190,
                            ),
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("Cloud Mist Active").assertIsDisplayed()
        composeRule.onNodeWithText("11:35 PM").assertIsDisplayed()
        composeRule.onNodeWithText("3h 10m").assertIsDisplayed()
    }

    @Test
    fun sleepScreen_rendersPrimarySleepHeroInCloudMistDefaultTheme() {
        val zone = ZoneId.of("UTC")
        val wake = ZonedDateTime.of(2026, 12, 23, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        val start = ZonedDateTime.of(2026, 12, 22, 23, 35, 0, 0, zone).toInstant().toEpochMilli()
        val sampleSession = SleepSessionEntity(
            id = 2L,
            startTime = start,
            endTime = wake,
            wakeDate = "2026-12-23",
            durationMinutes = 445,
            confidenceScore = 82,
            confidenceBreakdown = "Duration +35, Overnight +15",
            interruptionMinutes = 0,
            interruptionCount = 0,
            sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
            dataCompleteness = "COMPLETE",
            detectionMethod = "SCREEN_INACTIVITY",
            zoneId = zone.id,
            createdAt = wake,
        )
        val fakePrefs = FakeUserPreferencesRepository()
        val fakeSleepRepo = FakeSleepRepository(listOf(sampleSession))
        val fixedTimeProvider = object : TimeProvider {
            override fun nowMillis(): Long = wake + 3_600_000L
            override fun zoneId(): ZoneId = zone
            override fun todayDate(): LocalDate = LocalDate.of(2026, 12, 23)
        }
        val sleepViewModel = SleepViewModel(fakeSleepRepo, fakePrefs, fixedTimeProvider)

        composeRule.setContent {
            DaylightTheme {
                SleepScreen(
                    onOpenSleepDetails = {},
                    viewModel = sleepViewModel,
                )
            }
        }

        composeRule.onNodeWithText("Estimated from phone inactivity, not medical sleep.").assertIsDisplayed()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("7h 25m", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onAllNodesWithText("7h 25m", substring = true)[0].assertIsDisplayed()
    }

    @Test
    fun zeroBackgroundAndBatteryDelta_renderInPreferencesAndSleepScreen() {
        val zone = ZoneId.of("UTC")
        val wake = ZonedDateTime.of(2026, 12, 23, 8, 36, 0, 0, zone).toInstant().toEpochMilli()
        val start = ZonedDateTime.of(2026, 12, 23, 2, 19, 0, 0, zone).toInstant().toEpochMilli()
        val sampleSession = SleepSessionEntity(
            id = 5L,
            startTime = start,
            endTime = wake,
            wakeDate = "2026-12-23",
            durationMinutes = 377,
            confidenceScore = 100,
            confidenceBreakdown = "Duration +35",
            interruptionMinutes = 0,
            interruptionCount = 0,
            sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
            dataCompleteness = "COMPLETE",
            detectionMethod = "SCREEN_INACTIVITY",
            batteryLevelStart = 53,
            batteryLevelEnd = 41,
            zoneId = zone.id,
            createdAt = wake,
        )
        val fakePrefs = FakeUserPreferencesRepository()
        val fakeSleepRepo = FakeSleepRepository(listOf(sampleSession))
        val fixedTimeProvider = object : TimeProvider {
            override fun nowMillis(): Long = wake + 3_600_000L
            override fun zoneId(): ZoneId = zone
            override fun todayDate(): LocalDate = LocalDate.of(2026, 12, 23)
        }
        val sleepViewModel = SleepViewModel(fakeSleepRepo, fakePrefs, fixedTimeProvider)

        composeRule.setContent {
            DaylightTheme {
                SleepScreen(
                    onOpenSleepDetails = {},
                    viewModel = sleepViewModel,
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("12% battery used", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onNodeWithText("12% battery used").assertIsDisplayed()
    }

    @Test
    fun sleepDetailsScreen_rendersCalculatedTotalHoursAndChronologicalNightTimeline() {
        val zone = ZoneId.of("UTC")
        val sleep1Start = ZonedDateTime.of(2026, 12, 22, 23, 30, 0, 0, zone).toInstant().toEpochMilli()
        val wake1Start = ZonedDateTime.of(2026, 12, 23, 2, 0, 0, 0, zone).toInstant().toEpochMilli()
        val sleep2Start = ZonedDateTime.of(2026, 12, 23, 2, 25, 0, 0, zone).toInstant().toEpochMilli()
        val wakeFinal = ZonedDateTime.of(2026, 12, 23, 7, 0, 0, 0, zone).toInstant().toEpochMilli()

        val encodedTimeline = com.daylight.app.domain.sleep.SleepTimelineCodec.encode(
            listOf(
                com.daylight.app.domain.sleep.SleepTimelineSegment(
                    sleep1Start,
                    wake1Start,
                    com.daylight.app.domain.sleep.SleepSegmentType.SLEEP,
                ),
                com.daylight.app.domain.sleep.SleepTimelineSegment(
                    wake1Start,
                    sleep2Start,
                    com.daylight.app.domain.sleep.SleepSegmentType.AWAKE_PHONE,
                ),
                com.daylight.app.domain.sleep.SleepTimelineSegment(
                    sleep2Start,
                    wakeFinal,
                    com.daylight.app.domain.sleep.SleepSegmentType.SLEEP,
                ),
            ),
        )
        val session = SleepSessionEntity(
            id = 9L,
            startTime = sleep1Start,
            endTime = wakeFinal,
            wakeDate = "2026-12-23",
            durationMinutes = 425,
            confidenceScore = 72,
            confidenceBreakdown = "Net sleep 7h 5m across 7h 30m window",
            interruptionMinutes = 25,
            interruptionCount = 1,
            sessionType = SleepSessionType.PRIMARY_SLEEP.storageValue,
            dataCompleteness = "COMPLETE",
            detectionMethod = "SCREEN_INACTIVITY_V2",
            zoneId = zone.id,
            createdAt = wakeFinal,
            timelineSegments = encodedTimeline,
        )
        val savedStateHandle = androidx.lifecycle.SavedStateHandle(
            mapOf(com.daylight.app.ui.navigation.DaylightRoutes.SLEEP_DETAILS_ARG to 9L),
        )
        val detailsViewModel = com.daylight.app.ui.sleep.SleepDetailsViewModel(
            savedStateHandle = savedStateHandle,
            sleepRepository = FakeSleepRepository(listOf(session)),
            personalNoteRepository = FakePersonalNoteRepository(),
            screenEventDao = FakeEmptyScreenEventDao(),
            packageMetadataResolver = com.daylight.app.system.usage.AndroidPackageMetadataResolver(
                androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            ),
        )

        composeRule.setContent {
            DaylightTheme {
                Box(modifier = Modifier.width(360.dp)) {
                    com.daylight.app.ui.sleep.SleepDetailsScreen(
                        onBack = {},
                        viewModel = detailsViewModel,
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("7h 5m", substring = false)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onNodeWithText("7h 5m").assertIsDisplayed()
        composeRule.onNodeWithText("7h 30m night span · 25m awake on phone").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Night timeline"))
        composeRule.onNodeWithText("Night timeline").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("2h 30m"))
        composeRule.onNodeWithText("2h 30m").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("25m"))
        composeRule.onNodeWithText("25m").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("4h 35m"))
        composeRule.onNodeWithText("4h 35m").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Edit times"))
        composeRule.onNodeWithText("Edit times").performClick()
        composeRule.onNodeWithText("Adjust sleep window").assertIsDisplayed()
        composeRule.onNodeWithText("Save times").performClick()
    }

    private class FakeEmptyScreenEventDao : com.daylight.app.data.dao.ScreenEventDao {
        override suspend fun insertIgnoreDuplicates(events: List<com.daylight.app.data.entities.ScreenEventEntity>) =
            emptyList<Long>()

        override suspend fun getBetween(startTimestamp: Long, endTimestamp: Long) =
            emptyList<com.daylight.app.data.entities.ScreenEventEntity>()

        override fun observeCount() = flowOf(0)
        override fun observeEarliestTimestamp() = flowOf<Long?>(null)
        override fun observeLatestTimestamp() = flowOf<Long?>(null)
        override suspend fun deleteOlderThan(cutoffTimestamp: Long) = 0
        override suspend fun deleteAll() = Unit
    }

    private class FakePermissionChecker : PermissionChecker {
        override fun currentState() = DaylightPermissionState(
            hasUsageAccess = false,
            hasNotificationPermission = false,
            requiresRuntimeNotificationPermission = true,
            supportsRestrictedSettingsUnlock = true,
        )

        override fun hasUsageAccess() = false
        override fun hasNotificationPermission() = false
        override fun createUsageAccessSettingsIntent() = Intent()
        override fun createAppDetailsSettingsIntent() = Intent()
    }

    private class FakePersonalNoteRepository : PersonalNoteRepository {
        private val notesFlow = MutableStateFlow<List<PersonalNoteEntity>>(emptyList())
        override fun observeAllNotes(): Flow<List<PersonalNoteEntity>> = notesFlow
        override fun observeRecentNotes(limit: Int): Flow<List<PersonalNoteEntity>> = notesFlow
        override fun observeNotesForSleepSession(sleepSessionId: Long): Flow<List<PersonalNoteEntity>> = flowOf(emptyList())
        override fun observeCount(): Flow<Int> = flowOf(0)
        override suspend fun saveNote(
            title: String,
            content: String,
            sleepSessionId: Long?,
            existingId: Long?,
        ): Long = 1L

        override suspend fun deleteNote(id: Long) = Unit
        override suspend fun deleteAllNotes() = Unit
    }

    private class FakeSleepRepository(sessions: List<SleepSessionEntity>) : SleepRepository {
        private val sessionsFlow = MutableStateFlow(sessions)
        override fun observeAllActive(): Flow<List<SleepSessionEntity>> = sessionsFlow
        override fun observeLatestPrimarySleep(): Flow<SleepSessionEntity?> =
            flowOf(sessionsFlow.value.firstOrNull { it.sessionType == SleepSessionType.PRIMARY_SLEEP.storageValue })

        override fun observeSessionById(id: Long): Flow<SleepSessionEntity?> =
            flowOf(sessionsFlow.value.firstOrNull { it.id == id })

        override fun observeActiveCount(): Flow<Int> = flowOf(sessionsFlow.value.size)
        override suspend fun softDeleteSession(id: Long) = Unit
        override suspend fun isSuppressedByTombstone(startTime: Long, endTime: Long): Boolean = false
        override suspend fun upsertIfNotSuppressed(session: SleepSessionEntity): Boolean = true
        override suspend fun deleteAllSessions() = Unit
    }

    private class FakeUserPreferencesRepository : UserPreferencesRepository {
        val state = MutableStateFlow(DaylightPreferences())
        override val preferencesFlow: Flow<DaylightPreferences> = state

        override suspend fun setThemeMode(themeMode: ThemeMode) {
            state.update { it.copy(themeMode = themeMode) }
        }

        override suspend fun setOnboardingCompleted(completed: Boolean) {
            state.update { it.copy(onboardingCompleted = completed) }
        }

        override suspend fun setBackgroundSyncEnabled(enabled: Boolean) {
            state.update { it.copy(backgroundSyncEnabled = enabled) }
        }

        override suspend fun setDailyScreenTimeGoalMinutes(minutes: Int?) {
            state.update { it.copy(dailyScreenTimeGoalMinutes = minutes) }
        }

        override suspend fun setPreferredSleepGoalMinutes(minutes: Int?) {
            state.update { it.copy(preferredSleepGoalMinutes = minutes) }
        }

        override suspend fun setPreferredSleepWindow(bedtimeMinutes: Int?, wakeTimeMinutes: Int?) {
            state.update {
                it.copy(
                    preferredBedtimeMinutes = bedtimeMinutes,
                    preferredWakeTimeMinutes = wakeTimeMinutes,
                )
            }
        }

        override suspend fun setNotificationsEnabled(enabled: Boolean) {
            state.update { it.copy(notificationsEnabled = enabled) }
        }

        override suspend fun setScreenGoalAlertEnabled(enabled: Boolean) {
            state.update { it.copy(screenGoalAlertEnabled = enabled) }
        }

        override suspend fun setSleepReminderEnabled(enabled: Boolean) {
            state.update { it.copy(sleepReminderEnabled = enabled) }
        }

        override suspend fun setWeeklySummaryEnabled(enabled: Boolean) {
            state.update { it.copy(weeklySummaryEnabled = enabled) }
        }

        override suspend fun setRawEventRetentionDays(days: Int) {
            state.update { it.copy(rawEventRetentionDays = days) }
        }

        override suspend fun markScreenGoalNotified(date: String) {
            state.update { it.copy(lastScreenGoalNotifiedDate = date) }
        }

        override suspend fun markSleepReminderNotified(date: String) {
            state.update { it.copy(lastSleepReminderNotifiedDate = date) }
        }

        override suspend fun markWeeklySummaryNotified(weekKey: String) {
            state.update { it.copy(lastWeeklySummaryNotifiedWeek = weekKey) }
        }

        override suspend fun updateProcessingCheckpoints(
            lastProcessedTimestamp: Long?,
            lastEventRetrievalTimestamp: Long?,
        ) {
            state.update {
                it.copy(
                    lastProcessedTimestamp = lastProcessedTimestamp ?: it.lastProcessedTimestamp,
                    lastEventRetrievalTimestamp = lastEventRetrievalTimestamp ?: it.lastEventRetrievalTimestamp,
                )
            }
        }

        override suspend fun resetProcessingCheckpoints() {
            state.update {
                it.copy(lastProcessedTimestamp = null, lastEventRetrievalTimestamp = null)
            }
        }

        override suspend fun resetAllPreferencesPreservingOnboarding(preserveOnboarding: Boolean) {
            val keep = if (preserveOnboarding) state.value.onboardingCompleted else false
            state.value = DaylightPreferences(onboardingCompleted = keep)
        }
    }

    private class FakeNoOpUsageRepository : com.daylight.app.data.repository.UsageRepository {
        override fun observeDailyUsage(date: String) = flowOf(null)
        override fun observeAllDailyUsage() = flowOf(emptyList<com.daylight.app.data.entities.DailyUsageEntity>())
        override fun observeAllHourlyUsage() = flowOf(emptyList<HourlyUsageEntity>())
        override fun observeHourlyUsage(date: String) = flowOf(emptyList<HourlyUsageEntity>())
        override fun observeAppUsage(date: String) = flowOf(emptyList<com.daylight.app.data.entities.AppUsageEntity>())
        override fun observeAppUsageSince(startDate: String) = flowOf(emptyList<com.daylight.app.data.entities.AppUsageEntity>())
        override fun observePackageUsageRange(packageName: String, startDate: String, endDate: String) =
            flowOf(emptyList<com.daylight.app.data.entities.AppUsageEntity>())
        override fun observeDailyCount() = flowOf(0)
        override suspend fun deleteAllUsageData() = Unit
    }
}
