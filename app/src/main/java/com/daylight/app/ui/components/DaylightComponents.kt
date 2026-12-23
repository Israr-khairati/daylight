package com.daylight.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daylight.app.ui.theme.LocalDaylightColors

@Composable
fun DaylightCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    backgroundColor: Color = LocalDaylightColors.current.cardBackground,
    borderColor: Color = LocalDaylightColors.current.cardBorder,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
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

@Composable
fun DaylightHeroCard(
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalDaylightColors.current
    DaylightCard(
        modifier = modifier,
        onClick = onClick,
        backgroundColor = colors.cardBackground,
        borderColor = colors.cardBorder,
        contentPadding = 16.dp,
        content = content,
    )
}

/**
 * Grouped Android surface block where child rows are separated cleanly by 1dp hairlines
 * instead of wrapping every single row in a heavy bordered card.
 */
@Composable
fun DaylightGroupedSection(
    modifier: Modifier = Modifier,
    backgroundColor: Color = LocalDaylightColors.current.cardBackground,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalDaylightColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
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
    backgroundColor: Color = LocalDaylightColors.current.cardBackground,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalDaylightColors.current
    val isFirst = index == 0
    val isLast = index == totalCount - 1
    val shape = RoundedCornerShape(
        topStart = if (isFirst) 16.dp else 0.dp,
        topEnd = if (isFirst) 16.dp else 0.dp,
        bottomStart = if (isLast) 16.dp else 0.dp,
        bottomEnd = if (isLast) 16.dp else 0.dp,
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
                val r = 16.dp.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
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
        color = LocalDaylightColors.current.cardBorder,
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
        .padding(horizontal = 16.dp, vertical = 12.dp)

    Row(
        modifier = baseModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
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
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = tint.copy(alpha = 0.12f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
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
            shape = RoundedCornerShape(14.dp),
            color = colors.cardBackground,
            border = BorderStroke(1.dp, colors.cardBorder),
        ) {
            Column(modifier = Modifier.padding(14.dp), content = tileContent)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(14.dp),
            color = colors.cardBackground,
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
        score == null -> "Confidence unavailable" to colors.textSecondary
        score >= 80 -> "High confidence ($score)" to colors.primaryAccent
        score >= 55 -> "Medium confidence ($score)" to colors.sleepAccent
        else -> "Low confidence ($score)" to colors.warning
    }
    DaylightPill(text = label, tint = tint, modifier = modifier)
}

@Composable
fun DaylightProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = LocalDaylightColors.current.primaryAccent,
) {
    val colors = LocalDaylightColors.current
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(4.dp)),
        color = color,
        trackColor = colors.secondaryBackground,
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
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, colors.cardBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
            ) {
                Text(text = actionLabel)
            }
        }
    }
}

@Composable
fun PermissionExplanationCard(
    hasUsageAccess: Boolean,
    onOpenUsageSettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDaylightColors.current
    val statusTint = if (hasUsageAccess) colors.primaryAccent else colors.warning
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
                text = if (hasUsageAccess) "Usage Access active" else "Usage Access needed",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (hasUsageAccess) {
                "Daylight reads screen and app activity strictly on-device with zero internet access."
            } else {
                "Enable Usage Access so Daylight can analyse screen time and overnight inactivity locally. Existing data stays intact."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        if (!hasUsageAccess) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenUsageSettings,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.textPrimary,
                        contentColor = colors.background,
                    ),
                ) {
                    Text("Grant Access", fontWeight = FontWeight.Medium)
                }
                OutlinedButton(
                    onClick = onOpenAppInfo,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, colors.cardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textSecondary),
                ) {
                    Text("App Info")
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
            containerColor = colors.secondaryBackground,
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
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    label = {
                        Text(
                            text = destination.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.primaryAccent,
                        selectedTextColor = colors.textPrimary,
                        indicatorColor = colors.cardElevated,
                        unselectedIconColor = colors.textSecondary,
                        unselectedTextColor = colors.textSecondary,
                    ),
                )
            }
        }
    }
}
