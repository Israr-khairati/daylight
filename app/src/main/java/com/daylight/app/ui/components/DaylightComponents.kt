package com.daylight.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daylight.app.R
import com.daylight.app.ui.theme.LocalDaylightColors

/**
 * Airy sky-mist gradient canvas on Cloud Mist; clean flat obsidian/slate surface on dark themes.
 */
@Composable
fun DaylightScreenBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalDaylightColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .drawBehind {
                if (!colors.isDark) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to colors.atmosphereTop,
                                0.36f to colors.background,
                                1.0f to colors.atmosphereBottom,
                            ),
                        ),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.72f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.22f, size.height * 0.14f),
                            radius = size.width * 0.65f,
                        ),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.atmosphereBloomSky.copy(alpha = 0.55f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.10f),
                            radius = size.width * 0.7f,
                        ),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.atmosphereBloomPeach.copy(alpha = 0.38f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.78f, size.height * 0.32f),
                            radius = size.width * 0.52f,
                        ),
                    )
                }
            },
        content = content,
    )
}

@Composable
fun DaylightCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    backgroundColor: Color = LocalDaylightColors.current.sheetSurface,
    borderColor: Color = LocalDaylightColors.current.cardBorder,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = backgroundColor,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = backgroundColor,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    }
}

/**
 * Frosted pearl hero card with subtle corner sky-peach sheen on Cloud Mist, matching the
 * focal balance/card container aesthetic cleanly without blurry shadow noise.
 */
@Composable
fun DaylightHeroCard(
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalDaylightColors.current
    val shape = RoundedCornerShape(22.dp)
    val rimColor = if (colors.isDark) colors.cardBorder else Color.White
    val baseFill = if (colors.isDark) colors.cardBackground else Color(0xECFFFFFF)

    val cardModifier = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(baseFill)
        .drawBehind {
            if (!colors.isDark) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.atmosphereBloomSky.copy(alpha = 0.42f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.15f, size.height * 0.18f),
                        radius = size.width * 0.65f,
                    ),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.atmosphereBloomPeach.copy(alpha = 0.62f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.46f),
                        radius = size.width * 0.58f,
                    ),
                )
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.25f),
                        radius = size.width * 0.6f,
                    ),
                )
            }
        }

    Surface(
        modifier = cardModifier.let {
            if (onClick != null) it.clickable(onClick = onClick) else it
        },
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(if (colors.isDark) 1.dp else 1.5.dp, rimColor),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            content = content,
        )
    }
}

/**
 * Grouped surface sheet where child rows are separated cleanly by 1dp hairlines
 * instead of wrapping every single row in a heavy bordered card.
 */
@Composable
fun DaylightGroupedSection(
    modifier: Modifier = Modifier,
    backgroundColor: Color = LocalDaylightColors.current.sheetSurface,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalDaylightColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, colors.cardBorder),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content,
        )
    }
}

/**
 * Single virtualizable row matching DaylightGroupedSection's border radius and 1dp hairline border
 * so large history lists use LazyColumn itemsIndexed cleanly.
 */
@Composable
fun DaylightVirtualizedGroupRow(
    index: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
    backgroundColor: Color = LocalDaylightColors.current.sheetSurface,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalDaylightColors.current
    val isFirst = index == 0
    val isLast = index == totalCount - 1
    val shape = RoundedCornerShape(
        topStart = if (isFirst) 22.dp else 0.dp,
        topEnd = if (isFirst) 22.dp else 0.dp,
        bottomStart = if (isLast) 22.dp else 0.dp,
        bottomEnd = if (isLast) 22.dp else 0.dp,
    )

    if (isFirst && isLast) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = backgroundColor,
            border = BorderStroke(1.dp, colors.cardBorder),
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
        return
    }

    val borderColor = colors.cardBorder
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(backgroundColor)
            .drawBehind {
                val strokePx = 1.dp.toPx()
                val inset = strokePx / 2f
                val r = 22.dp.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
                val right = size.width - inset
                val bottom = size.height
                when {
                    isFirst -> {
                        val path = Path().apply {
                            moveTo(inset, bottom)
                            lineTo(inset, inset + r)
                            quadraticTo(inset, inset, inset + r, inset)
                            lineTo(right - r, inset)
                            quadraticTo(right, inset, right, inset + r)
                            lineTo(right, bottom)
                        }
                        drawPath(path, color = borderColor, style = Stroke(width = strokePx))
                    }
                    isLast -> {
                        val b = bottom - inset
                        val path = Path().apply {
                            moveTo(inset, 0f)
                            lineTo(inset, b - r)
                            quadraticTo(inset, b, inset + r, b)
                            lineTo(right - r, b)
                            quadraticTo(right, b, right, b - r)
                            lineTo(right, 0f)
                        }
                        drawPath(path, color = borderColor, style = Stroke(width = strokePx))
                    }
                    else -> {
                        drawLine(borderColor, Offset(inset, 0f), Offset(inset, bottom), strokeWidth = strokePx)
                        drawLine(borderColor, Offset(right, 0f), Offset(right, bottom), strokeWidth = strokePx)
                    }
                }
            },
    ) {
        if (!isFirst) {
            DaylightDivider()
        }
        content()
    }
}

@Composable
fun DaylightDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = LocalDaylightColors.current.cardBorder.copy(alpha = 0.72f),
    )
}

/**
 * Scannable key-value row with a left label/caption and right-aligned tabular value.
 * Wraps gracefully if needed at high Android font scales.
 */
@Composable
fun DaylightKeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    valueColor: Color = LocalDaylightColors.current.textPrimary,
    leadingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalDaylightColors.current
    val baseModifier = modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = 48.dp)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(horizontal = 18.dp, vertical = 13.dp)

    Row(
        modifier = baseModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.cardElevated.copy(alpha = if (colors.isDark) 0.8f else 0.7f),
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
            )
            if (!supportingText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            color = valueColor,
        )
    }
}

@Composable
fun DaylightSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val colors = LocalDaylightColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
fun DaylightPill(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDaylightColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = if (colors.isDark) 0.14f else 0.12f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/**
 * Compact pill tooltip badge matching Zenvest's black value callouts on charts and cards.
 */
@Composable
fun DaylightCalloutBadge(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDaylightColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = colors.buttonPrimaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = colors.buttonPrimaryContent,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun StatisticTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color = LocalDaylightColors.current.primaryAccent,
    caption: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalDaylightColors.current
    val tileContent: @Composable ColumnScope.() -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!caption.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(18.dp),
            color = colors.sheetSurface,
            border = BorderStroke(1.dp, colors.cardBorder),
        ) {
            Column(modifier = Modifier.padding(14.dp), content = tileContent)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(18.dp),
            color = colors.sheetSurface,
            border = BorderStroke(1.dp, colors.cardBorder),
        ) {
            Column(modifier = Modifier.padding(14.dp), content = tileContent)
        }
    }
}

@Composable
fun ConfidenceBadge(
    score: Int?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDaylightColors.current
    val (label, tint) = when {
        score == null -> stringResource(R.string.component_confidence_unavailable) to colors.textSecondary
        score >= 80 -> stringResource(R.string.component_confidence_high_score, score) to colors.positiveAccent
        score >= 55 -> stringResource(R.string.component_confidence_medium_score, score) to colors.sleepAccent
        else -> stringResource(R.string.component_confidence_low_score, score) to colors.warning
    }
    DaylightPill(text = label, tint = tint, modifier = modifier)
}

@Composable
fun DaylightProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = LocalDaylightColors.current.buttonPrimaryContainer,
) {
    val colors = LocalDaylightColors.current
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(4.dp)),
        color = color,
        trackColor = colors.cardElevated,
        strokeCap = StrokeCap.Round,
    )
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    accentColor: Color = LocalDaylightColors.current.primaryAccent,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    val colors = LocalDaylightColors.current
    DaylightCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onActionClick,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, colors.cardBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.sheetSurface,
                    contentColor = colors.textPrimary,
                ),
            ) {
                Text(text = actionLabel, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermissionExplanationCard(
    hasUsageAccess: Boolean,
    onOpenUsageSettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDaylightColors.current
    val statusTint = if (hasUsageAccess) colors.positiveAccent else colors.warning
    DaylightCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (hasUsageAccess) Icons.Outlined.Shield else Icons.Outlined.Lock,
                contentDescription = null,
                tint = statusTint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(
                    if (hasUsageAccess) {
                        R.string.component_usage_access_active
                    } else {
                        R.string.component_usage_access_needed
                    },
                ),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (hasUsageAccess) {
                    R.string.component_usage_access_active_desc
                } else {
                    R.string.component_usage_access_needed_desc
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        if (!hasUsageAccess) {
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onOpenUsageSettings,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.buttonPrimaryContainer,
                        contentColor = colors.buttonPrimaryContent,
                    ),
                ) {
                    Text(stringResource(R.string.component_grant_access), fontWeight = FontWeight.Medium)
                }
                OutlinedButton(
                    onClick = onOpenAppInfo,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.cardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.sheetSurface,
                        contentColor = colors.textPrimary,
                    ),
                ) {
                    Text(stringResource(R.string.component_app_info))
                }
            }
        }
    }
}

data class BottomNavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun DaylightBottomNavBar(
    destinations: List<BottomNavDestination>,
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDaylightColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = colors.cardBorder)
        NavigationBar(
            containerColor = colors.sheetSurface,
            tonalElevation = 0.dp,
        ) {
            destinations.forEach { destination ->
                val selected = currentRoute == destination.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { onNavigate(destination.route) },
                    icon = {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = destination.label,
                            modifier = Modifier.size(21.dp),
                        )
                    },
                    label = {
                        Text(
                            text = destination.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = if (colors.isDark) colors.primaryAccent else colors.buttonPrimaryContainer,
                        selectedTextColor = if (colors.isDark) colors.textPrimary else colors.buttonPrimaryContainer,
                        indicatorColor = if (colors.isDark) colors.cardElevated else colors.cardElevated.copy(alpha = 0.7f),
                        unselectedIconColor = colors.textMuted,
                        unselectedTextColor = colors.textSecondary,
                    ),
                )
            }
        }
    }
}
