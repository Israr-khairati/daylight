package com.daylight.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daylight.app.R
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.data.entities.HourlyUsageEntity
import com.daylight.app.ui.theme.LocalDaylightColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max

private fun trendReadoutFormatter(): DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())

@Composable
fun CircularGaugeRing(
    progress: Float,
    accentColor: Color,
    centerPrimary: String,
    centerSecondary: String? = null,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    strokeWidth: Dp = 6.dp,
) {
    val colors = LocalDaylightColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 360),
        label = "ring_progress",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = colors.cardElevated,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerPrimary,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
            )
            if (!centerSecondary.isNullOrBlank()) {
                Text(
                    text = centerSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun AppIconBadge(
    icon: Drawable?,
    displayName: String,
    packageName: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val colors = LocalDaylightColors.current
    val bitmap: ImageBitmap? = remember(packageName, icon) {
        icon?.toSafeImageBitmap()
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = displayName,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp)),
        )
    } else {
        val letter = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.cardElevated),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = letter,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textSecondary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProportionalAppBreakdownBar(
    segments: List<Pair<String, Int>>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDaylightColors.current
    val palette = listOf(
        colors.buttonPrimaryContainer,
        colors.primaryAccent,
        colors.sleepAccent,
        colors.barInactive,
    )
    val total = segments.sumOf { it.second }.coerceAtLeast(1)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(colors.cardElevated),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            segments.forEachIndexed { idx, (_, mins) ->
                if (mins > 0) {
                    val weight = (mins.toFloat() / total.toFloat()).coerceAtLeast(0.03f)
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            .background(palette[idx % palette.size]),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            segments.take(3).forEachIndexed { idx, (name, mins) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(10.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(palette[idx % palette.size]),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = DaylightFormatters.formatDuration(mins),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun ApplicationUsageRow(
    displayName: String,
    packageName: String,
    icon: Drawable?,
    foregroundMinutes: Int,
    percentageOfRecordedApps: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dailyLimitMinutes: Int? = null,
) {
    val colors = LocalDaylightColors.current
    val isOverLimit = dailyLimitMinutes != null && foregroundMinutes > dailyLimitMinutes
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconBadge(
            icon = icon,
            displayName = displayName,
            packageName = packageName,
            size = 38.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = DaylightFormatters.formatDuration(foregroundMinutes),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isOverLimit) colors.warning else colors.textPrimary,
                )
            }
            if (dailyLimitMinutes != null) {
                Spacer(modifier = Modifier.height(2.dp))
                val limitText = if (isOverLimit) {
                    stringResource(
                        R.string.usage_app_limit_exceeded,
                        DaylightFormatters.formatDuration(foregroundMinutes),
                        DaylightFormatters.formatDuration(dailyLimitMinutes),
                    )
                } else {
                    val left = (dailyLimitMinutes - foregroundMinutes).coerceAtLeast(0)
                    "${stringResource(R.string.usage_app_limit_value, DaylightFormatters.formatDuration(dailyLimitMinutes))} · ${
                        stringResource(R.string.usage_app_limit_left, DaylightFormatters.formatDuration(left))
                    }"
                }
                Text(
                    text = limitText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOverLimit) colors.warning else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DaylightProgressIndicator(
                    progress = percentageOfRecordedApps / 100f,
                    color = when {
                        isOverLimit -> colors.warning
                        colors.isDark -> colors.primaryAccent
                        else -> colors.buttonPrimaryContainer
                    },
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.common_percent_value, percentageOfRecordedApps),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun HourlyUsageBarChart(
    hourlyUsages: List<HourlyUsageEntity>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDaylightColors.current
    val byHour = remember(hourlyUsages) {
        val map = hourlyUsages.associateBy { it.hourOfDay }
        (0..23).map { h -> map[h] ?: HourlyUsageEntity("", h, 0, 0) }
    }
    val maxMinutes = remember(byHour) {
        max(15, byHour.maxOfOrNull { it.screenOnMinutes } ?: 15)
    }
    var selectedHour by remember(hourlyUsages) {
        mutableStateOf(byHour.maxByOrNull { it.screenOnMinutes }?.takeIf { it.screenOnMinutes > 0 }?.hourOfDay)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        val activeInfo = selectedHour?.let { byHour.getOrNull(it) }
        if (activeInfo != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.component_hourly_range,
                        DaylightFormatters.formatMinutesFromMidnight(activeInfo.hourOfDay * 60),
                        DaylightFormatters.formatMinutesFromMidnight(((activeInfo.hourOfDay + 1) % 24) * 60),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
                DaylightCalloutBadge(
                    text = pluralStringResource(
                        R.plurals.component_hourly_summary,
                        activeInfo.unlockCount,
                        DaylightFormatters.formatDuration(activeInfo.screenOnMinutes),
                        activeInfo.unlockCount,
                    ),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val midY = size.height * 0.5f
                drawLine(
                    color = colors.cardBorder,
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = colors.cardBorder,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                val selectedDayColor = if (colors.isDark) colors.primaryAccent else colors.buttonPrimaryContainer
                val selectedNightColor = colors.sleepAccent
                byHour.forEach { entry ->
                    val isNight = entry.hourOfDay == 23 || entry.hourOfDay in 0..5
                    val isSelected = selectedHour == entry.hourOfDay
                    val barColor = when {
                        entry.screenOnMinutes == 0 -> colors.cardBorder
                        isSelected && isNight -> selectedNightColor
                        isSelected -> selectedDayColor
                        isNight -> colors.sleepAccent.copy(alpha = 0.35f)
                        else -> colors.barInactive
                    }
                    val fraction = if (entry.screenOnMinutes > 0) {
                        (entry.screenOnMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.06f, 1f)
                    } else {
                        0.03f
                    }
                    val hourRangeLabel = stringResource(
                        R.string.component_hourly_range_spoken,
                        DaylightFormatters.formatMinutesFromMidnight(entry.hourOfDay * 60),
                        DaylightFormatters.formatMinutesFromMidnight(((entry.hourOfDay + 1) % 24) * 60),
                    )
                    val hourAccessLabel = pluralStringResource(
                        R.plurals.component_hourly_a11y,
                        entry.unlockCount,
                        hourRangeLabel,
                        DaylightFormatters.formatDuration(entry.screenOnMinutes),
                        entry.unlockCount,
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                selected = isSelected
                                contentDescription = hourAccessLabel
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { selectedHour = entry.hourOfDay },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(fraction)
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                .background(barColor),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            stringArrayResource(R.array.usage_hourly_axis_labels).forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

/**
 * Smooth Zenvest-style Bezier trend curve with soft vertical gradient fill, active focus
 * crosshair + dot marker, floating pill badge, and accessible column hit targets.
 */
@Composable
fun DailyTrendBarChart(
    entries: List<Pair<String, Int>>,
    modifier: Modifier = Modifier,
    accentColor: Color = LocalDaylightColors.current.buttonPrimaryContainer,
) {
    val colors = LocalDaylightColors.current
    val strokeTint = if (colors.isDark && accentColor == colors.buttonPrimaryContainer) {
        colors.primaryAccent
    } else {
        accentColor
    }
    val maxVal = remember(entries) {
        max(15, entries.maxOfOrNull { it.second } ?: 15)
    }
    var selectedIndex by remember(entries) {
        val lastActive = entries.indexOfLast { it.second > 0 }
        mutableIntStateOf(if (lastActive >= 0) lastActive else entries.lastIndex)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        val selectedEntry = entries.getOrNull(selectedIndex)
        if (selectedEntry != null) {
            val parsedDate = remember(selectedEntry.first) {
                runCatching { LocalDate.parse(selectedEntry.first) }.getOrNull()
            }
            val dateText = parsedDate?.format(trendReadoutFormatter()) ?: selectedEntry.first
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                DaylightCalloutBadge(
                    text = if (selectedEntry.second > 0) {
                        DaylightFormatters.formatDuration(selectedEntry.second)
                    } else {
                        stringResource(R.string.component_chart_zero_minutes)
                    },
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val midY = size.height * 0.5f
                drawLine(
                    color = colors.cardBorder,
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = colors.cardBorder,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx(),
                )

                if (entries.size >= 2) {
                    val stepW = size.width / entries.size.toFloat()
                    val topPad = 10.dp.toPx()
                    val usableH = (size.height - topPad).coerceAtLeast(1f)
                    val points = entries.mapIndexed { idx, (_, mins) ->
                        val x = stepW * (idx + 0.5f)
                        val norm = (mins.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                        val y = size.height - norm * usableH
                        Offset(x, y)
                    }

                    val curvePath = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 0 until points.lastIndex) {
                            val p0 = points[i]
                            val p1 = points[i + 1]
                            val ctrlX = (p0.x + p1.x) / 2f
                            cubicTo(ctrlX, p0.y, ctrlX, p1.y, p1.x, p1.y)
                        }
                    }

                    val fillPath = Path().apply {
                        addPath(curvePath)
                        lineTo(points.last().x, size.height)
                        lineTo(points.first().x, size.height)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                colors.atmosphereBloomSky.copy(alpha = if (colors.isDark) 0.25f else 0.42f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    drawPath(
                        path = curvePath,
                        color = strokeTint,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )

                    val activePoint = points.getOrNull(selectedIndex)
                    if (activePoint != null) {
                        drawLine(
                            color = strokeTint.copy(alpha = 0.45f),
                            start = Offset(activePoint.x, activePoint.y),
                            end = Offset(activePoint.x, size.height),
                            strokeWidth = 1.dp.toPx(),
                        )
                        drawCircle(
                            color = colors.sheetSurface,
                            radius = 5.5.dp.toPx(),
                            center = activePoint,
                        )
                        drawCircle(
                            color = strokeTint,
                            radius = 3.5.dp.toPx(),
                            center = activePoint,
                        )
                    }
                } else if (entries.size == 1) {
                    val x = size.width / 2f
                    val y = size.height * 0.5f
                    drawCircle(color = strokeTint, radius = 4.dp.toPx(), center = Offset(x, y))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                val barDateFormatter = trendReadoutFormatter()
                entries.forEachIndexed { idx, (rawDate, mins) ->
                    val isSelected = idx == selectedIndex
                    val barDateLabel = runCatching { LocalDate.parse(rawDate).format(barDateFormatter) }
                        .getOrElse { rawDate }
                    val barAccessLabel = stringResource(
                        R.string.component_chart_date_value,
                        barDateLabel,
                        DaylightFormatters.formatDuration(mins),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                selected = isSelected
                                contentDescription = barAccessLabel
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { selectedIndex = idx },
                    )
                }
            }
        }

        if (entries.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                entries.forEachIndexed { idx, (rawLabel, _) ->
                    val parsedDate = remember(rawLabel) {
                        runCatching { LocalDate.parse(rawLabel) }.getOrNull()
                    }
                    val isSelected = idx == selectedIndex
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (parsedDate != null) {
                            Text(
                                text = parsedDate.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) colors.textPrimary else colors.textMuted,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                            Text(
                                text = parsedDate.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) colors.textPrimary else colors.textSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        } else {
                            Text(
                                text = rawLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) colors.textPrimary else colors.textSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Drawable.toSafeImageBitmap(): ImageBitmap? = runCatching {
    if (this is BitmapDrawable && bitmap != null) {
        return@runCatching bitmap.asImageBitmap()
    }
    val width = intrinsicWidth.coerceAtLeast(1).coerceAtMost(128)
    val height = intrinsicHeight.coerceAtLeast(1).coerceAtMost(128)
    val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    setBounds(0, 0, canvas.width, canvas.height)
    draw(canvas)
    output.asImageBitmap()
}.getOrNull()
