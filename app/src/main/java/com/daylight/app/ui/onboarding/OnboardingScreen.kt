package com.daylight.app.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daylight.app.ui.components.DaylightCard
import com.daylight.app.ui.components.DaylightDivider
import com.daylight.app.ui.components.DaylightGroupedSection
import com.daylight.app.ui.theme.LocalDaylightColors

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = LocalDaylightColors.current

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissions()
        onPauseOrDispose { }
    }

    com.daylight.app.ui.components.DaylightScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(uiState.totalSteps) { index ->
                val active = index <= uiState.currentStep
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            if (active) colors.buttonPrimaryContainer else colors.barInactive,
                        ),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Step ${uiState.currentStep + 1} of ${uiState.totalSteps}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )

        Spacer(modifier = Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            AnimatedContent(
                targetState = uiState.currentStep,
                transitionSpec = {
                    fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                },
                label = "onboarding_step",
            ) { step ->
                Column {
                    when (step) {
                        0 -> WelcomeStep()
                        1 -> SleepEstimationStep()
                        2 -> PrivacyStep()
                        3 -> UsageAccessStep(
                            hasUsageAccess = uiState.permissionState.hasUsageAccess,
                            supportsRestrictedSettings = uiState.permissionState.supportsRestrictedSettingsUnlock,
                            helpExpanded = uiState.restrictedSettingsHelpExpanded,
                            onOpenUsageSettings = {
                                context.startActivity(viewModel.usageAccessIntent())
                            },
                            onToggleRestrictedHelp = viewModel::toggleRestrictedSettingsHelp,
                            onOpenAppDetails = {
                                context.startActivity(viewModel.appDetailsIntent())
                            },
                        )
                        else -> InitialAnalysisStep(
                            hasUsageAccess = uiState.permissionState.hasUsageAccess,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (uiState.currentStep > 0) {
                TextButton(
                    onClick = viewModel::previousStep,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Back", color = colors.textSecondary)
                }
            } else {
                Spacer(modifier = Modifier.width(64.dp))
            }

            if (uiState.currentStep < uiState.totalSteps - 1) {
                val primaryLabel = if (uiState.currentStep == 3 && !uiState.permissionState.hasUsageAccess) {
                    "Skip for now"
                } else {
                    "Continue"
                }
                Button(
                    onClick = viewModel::nextStep,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.buttonPrimaryContainer,
                        contentColor = colors.buttonPrimaryContent,
                    ),
                ) {
                    Text(
                        primaryLabel,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            } else {
                Button(
                    onClick = { viewModel.completeOnboarding(onFinished) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.buttonPrimaryContainer,
                        contentColor = colors.buttonPrimaryContent,
                    ),
                ) {
                    Text(
                        "Open Dashboard",
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun WelcomeStep() {
    val colors = LocalDaylightColors.current
    DaylightHorizonMark(modifier = Modifier.padding(bottom = 16.dp))
    Text(
        text = "Welcome to Daylight",
        style = MaterialTheme.typography.headlineMedium,
        color = colors.textPrimary,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "An offline-first personal dashboard for screen habits and estimated rest windows.",
        style = MaterialTheme.typography.bodyLarge,
        color = colors.textSecondary,
    )
    Spacer(modifier = Modifier.height(20.dp))
    DaylightGroupedSection {
        OnboardingFactRow("Automatic daily screen-time and app usage summaries")
        DaylightDivider()
        OnboardingFactRow("Estimated sleep windows inferred from phone inactivity")
        DaylightDivider()
        OnboardingFactRow("Deterministic weekly and routine insights computed locally")
    }
}

@Composable
private fun SleepEstimationStep() {
    val colors = LocalDaylightColors.current
    OnboardingStepHeader(
        icon = Icons.Outlined.Bedtime,
        accent = colors.sleepAccent,
        title = "How Sleep Estimation Works",
        subtitle = "Daylight analyses device interactive and non-interactive events automatically, with no manual timers.",
    )
    Spacer(modifier = Modifier.height(20.dp))
    DaylightCard {
        Text(
            text = "Important limitations",
            style = MaterialTheme.typography.titleSmall,
            color = colors.sleepAccent,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Phone inactivity is not proof of sleep and is not a medical measurement. Reading a physical book, watching TV, or powering off your phone can look similar to sleep.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Every estimate includes a transparent confidence score and explanation.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun PrivacyStep() {
    val colors = LocalDaylightColors.current
    OnboardingStepHeader(
        icon = Icons.Outlined.VerifiedUser,
        accent = colors.primaryAccent,
        title = "Built to Stay Offline",
        subtitle = "Everything Daylight processes stays inside private local storage on your device.",
    )
    Spacer(modifier = Modifier.height(20.dp))
    DaylightGroupedSection {
        OnboardingFactRow("Zero internet permission. The app cannot contact external servers.")
        DaylightDivider()
        OnboardingFactRow("No user accounts, cloud backups, or third-party analytics.")
        DaylightDivider()
        OnboardingFactRow("No access to messages, notification content, or browsing history.")
        DaylightDivider()
        OnboardingFactRow("Delete individual sessions or clear all records anytime.")
    }
}

@Composable
private fun UsageAccessStep(
    hasUsageAccess: Boolean,
    supportsRestrictedSettings: Boolean,
    helpExpanded: Boolean,
    onOpenUsageSettings: () -> Unit,
    onToggleRestrictedHelp: () -> Unit,
    onOpenAppDetails: () -> Unit,
) {
    val colors = LocalDaylightColors.current
    OnboardingStepHeader(
        icon = if (hasUsageAccess) Icons.Outlined.CheckCircle else Icons.Outlined.Lock,
        accent = if (hasUsageAccess) colors.primaryAccent else colors.warning,
        title = "Usage Access Permission",
        subtitle = "Android requires Usage Access so Daylight can read historical screen transitions and app usage durations.",
    )
    Spacer(modifier = Modifier.height(20.dp))

    DaylightCard {
        Text(
            text = if (hasUsageAccess) "Status: Usage Access Granted" else "Status: Not Granted Yet",
            style = MaterialTheme.typography.titleSmall,
            color = if (hasUsageAccess) colors.primaryAccent else colors.warning,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (hasUsageAccess) {
                "You are ready to proceed. Daylight checks permissions automatically whenever you return from Settings."
            } else {
                "Open Android Usage Access settings, select Daylight, and enable \"Permit usage access\"."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        if (!hasUsageAccess) {
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onOpenUsageSettings,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.buttonPrimaryContainer,
                    contentColor = colors.buttonPrimaryContent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Open Usage Access Settings", fontWeight = FontWeight.Medium)
            }
        }
    }

    if (supportsRestrictedSettings && !hasUsageAccess) {
        Spacer(modifier = Modifier.height(14.dp))
        Surface(
            onClick = onToggleRestrictedHelp,
            shape = RoundedCornerShape(14.dp),
            color = colors.sheetSurface,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Toggle greyed out on Android 13–15?",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (helpExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = colors.textSecondary,
                    )
                }
                AnimatedVisibility(visible = helpExpanded) {
                    Column {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Standalone APKs on Android 13–15 (including OxygenOS on OnePlus Nord 4) restrict Usage Access by default:\n1. Open Daylight App Info below.\n2. Tap the top-right three-dot menu.\n3. Choose \"Allow restricted settings\".\n4. Return and enable Usage Access.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onOpenAppDetails,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.cardBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.sheetSurface,
                                contentColor = colors.textPrimary,
                            ),
                        ) {
                            Text("Open App Info")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InitialAnalysisStep(
    hasUsageAccess: Boolean,
) {
    val colors = LocalDaylightColors.current
    OnboardingStepHeader(
        icon = Icons.Outlined.Shield,
        accent = if (hasUsageAccess) colors.primaryAccent else colors.warning,
        title = if (hasUsageAccess) "Ready for Local Analysis" else "Limited Mode Selected",
        subtitle = if (hasUsageAccess) {
            "Usage Access is active. Daylight never invents missing history; real statistics appear once activity is processed."
        } else {
            "You can explore Daylight in limited mode without Usage Access and grant permission anytime from Home or Settings."
        },
    )
    Spacer(modifier = Modifier.height(20.dp))
    DaylightCard {
        Text(
            text = if (hasUsageAccess) "Local engine ready" else "Permission needed for automatic tracking",
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (hasUsageAccess) {
                "Your local SQLite database, DataStore preferences, and background reconciliation are ready. Historical UsageEvents will be analysed upon entering the dashboard."
            } else {
                "Until Usage Access is enabled, Sleep and Screen Time cards honestly show empty states instead of fabricated numbers."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    }
}

/** Flat horizon mark echoing the Daylight launcher emblem, without gradient glows. */
@Composable
private fun DaylightHorizonMark(modifier: Modifier = Modifier) {
    val colors = LocalDaylightColors.current
    Canvas(modifier = modifier.size(52.dp)) {
        val w = size.width
        val h = size.height
        drawArc(
            color = colors.sleepAccent,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.14f, h * 0.24f),
            size = Size(w * 0.72f, h * 0.72f),
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
        )
        drawCircle(
            color = colors.primaryAccent,
            radius = w * 0.13f,
            center = Offset(w * 0.5f, h * 0.44f),
        )
        drawLine(
            color = colors.textPrimary,
            start = Offset(w * 0.1f, h * 0.66f),
            end = Offset(w * 0.9f, h * 0.66f),
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun OnboardingStepHeader(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
) {
    val colors = LocalDaylightColors.current
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(26.dp),
    )
    Spacer(modifier = Modifier.height(14.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = colors.textPrimary,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyLarge,
        color = colors.textSecondary,
    )
}

@Composable
private fun OnboardingFactRow(text: String) {
    val colors = LocalDaylightColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(2.dp)
                .background(colors.primaryAccent, RoundedCornerShape(1.dp)),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
        )
    }
}
