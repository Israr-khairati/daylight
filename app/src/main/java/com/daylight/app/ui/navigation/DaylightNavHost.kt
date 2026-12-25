package com.daylight.app.ui.navigation

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.daylight.app.R
import com.daylight.app.ui.components.BottomNavDestination
import com.daylight.app.ui.components.DaylightBottomNavBar
import com.daylight.app.ui.diagnostics.DiagnosticsScreen
import com.daylight.app.ui.home.HomeScreen
import com.daylight.app.ui.insights.InsightsScreen
import com.daylight.app.ui.onboarding.OnboardingScreen
import com.daylight.app.ui.privacy.PrivacyScreen
import com.daylight.app.ui.settings.GoalsScreen
import com.daylight.app.ui.settings.NotesManagementScreen
import com.daylight.app.ui.settings.NotificationsScreen
import com.daylight.app.ui.settings.PreferencesScreen
import com.daylight.app.ui.settings.SettingsScreen
import com.daylight.app.ui.sleep.SleepDetailsScreen
import com.daylight.app.ui.sleep.SleepScreen
import com.daylight.app.ui.theme.LocalDaylightColors
import com.daylight.app.ui.usage.AppDetailsScreen
import com.daylight.app.ui.usage.UsageScreen

@Composable
fun DaylightNavHost(
    startDestination: String,
    modifier: Modifier = Modifier,
) {
    val primaryDestinations = listOf(
        BottomNavDestination(DaylightRoutes.HOME, stringResource(R.string.nav_home), Icons.Outlined.Home),
        BottomNavDestination(DaylightRoutes.SLEEP, stringResource(R.string.nav_sleep), Icons.Outlined.Bedtime),
        BottomNavDestination(DaylightRoutes.USAGE, stringResource(R.string.nav_usage), Icons.Outlined.BarChart),
        BottomNavDestination(DaylightRoutes.INSIGHTS, stringResource(R.string.nav_insights), Icons.Outlined.Insights),
    )
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = primaryDestinations.any { it.route == currentRoute }
    val colors = LocalDaylightColors.current

    // Zero outer contentWindowInsets so secondary screens with TopAppBar don't get double status-bar padding!
    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                DaylightBottomNavBar(
                    destinations = primaryDestinations,
                    currentRoute = currentRoute,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()),
            enterTransition = { fadeIn(animationSpec = tween(160)) },
            exitTransition = { fadeOut(animationSpec = tween(130)) },
            popEnterTransition = { fadeIn(animationSpec = tween(160)) },
            popExitTransition = { fadeOut(animationSpec = tween(130)) },
        ) {
            composable(DaylightRoutes.ONBOARDING) {
                OnboardingScreen(
                    onFinished = {
                        navController.navigate(DaylightRoutes.HOME) {
                            popUpTo(DaylightRoutes.ONBOARDING) { inclusive = true }
                        }
                    },
                )
            }

            composable(DaylightRoutes.HOME) {
                HomeScreen(
                    onOpenSettings = { navController.navigate(DaylightRoutes.SETTINGS) },
                    onOpenSleepDetails = { sessionId ->
                        navController.navigate(DaylightRoutes.sleepDetails(sessionId))
                    },
                    onOpenNotesManagement = {
                        navController.navigate(DaylightRoutes.SETTINGS_NOTES)
                    },
                    onOpenUsage = {
                        navController.navigate(DaylightRoutes.USAGE) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenSleep = {
                        navController.navigate(DaylightRoutes.SLEEP) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }

            composable(DaylightRoutes.SLEEP) {
                SleepScreen(
                    onOpenSleepDetails = { sessionId ->
                        navController.navigate(DaylightRoutes.sleepDetails(sessionId))
                    },
                )
            }

            composable(DaylightRoutes.USAGE) {
                UsageScreen(
                    onOpenAppDetails = { packageName ->
                        navController.navigate(
                            DaylightRoutes.appDetails(Uri.encode(packageName)),
                        )
                    },
                )
            }

            composable(DaylightRoutes.INSIGHTS) {
                InsightsScreen()
            }

            composable(
                route = DaylightRoutes.SLEEP_DETAILS,
                arguments = listOf(
                    navArgument(DaylightRoutes.SLEEP_DETAILS_ARG) { type = NavType.LongType },
                ),
            ) {
                SleepDetailsScreen(onBack = { navController.popBackStack() })
            }

            composable(
                route = DaylightRoutes.APP_DETAILS,
                arguments = listOf(
                    navArgument(DaylightRoutes.APP_DETAILS_ARG) { type = NavType.StringType },
                ),
            ) {
                AppDetailsScreen(onBack = { navController.popBackStack() })
            }

            composable(DaylightRoutes.SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenGoals = { navController.navigate(DaylightRoutes.SETTINGS_GOALS) },
                    onOpenPreferences = { navController.navigate(DaylightRoutes.SETTINGS_PREFERENCES) },
                    onOpenNotifications = { navController.navigate(DaylightRoutes.SETTINGS_NOTIFICATIONS) },
                    onOpenNotes = { navController.navigate(DaylightRoutes.SETTINGS_NOTES) },
                    onOpenPrivacy = { navController.navigate(DaylightRoutes.SETTINGS_PRIVACY) },
                    onOpenDiagnostics = { navController.navigate(DaylightRoutes.SETTINGS_DIAGNOSTICS) },
                    onReplayOnboarding = { navController.navigate(DaylightRoutes.ONBOARDING) },
                )
            }

            composable(DaylightRoutes.SETTINGS_GOALS) {
                GoalsScreen(onBack = { navController.popBackStack() })
            }
            composable(DaylightRoutes.SETTINGS_PREFERENCES) {
                PreferencesScreen(onBack = { navController.popBackStack() })
            }
            composable(DaylightRoutes.SETTINGS_NOTIFICATIONS) {
                NotificationsScreen(onBack = { navController.popBackStack() })
            }
            composable(DaylightRoutes.SETTINGS_NOTES) {
                NotesManagementScreen(onBack = { navController.popBackStack() })
            }
            composable(DaylightRoutes.SETTINGS_PRIVACY) {
                PrivacyScreen(onBack = { navController.popBackStack() })
            }
            composable(DaylightRoutes.SETTINGS_DIAGNOSTICS) {
                DiagnosticsScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
