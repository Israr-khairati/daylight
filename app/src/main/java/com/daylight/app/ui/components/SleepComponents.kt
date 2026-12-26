package com.daylight.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daylight.app.R
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.domain.sleep.SleepSegmentType
import com.daylight.app.domain.sleep.SleepTimelineSegment
import com.daylight.app.ui.theme.LocalDaylightColors
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max

private fun chartReadoutDateFormatter(): DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())

@Composable
fun SleepDurationBarChart(
    entries: List<Pair<String, Int>>,
    modifier: Modifier = Modifier,
    goalMinutes: Int? = null,
) {
    val colors = LocalDaylightColors.current
    val maxMinutes = remember(entries, goalMinutes) {
        max(600, max(entries.maxOfOrNull { it.second } ?: 0, goalMinutes ?: 0))
    }
    var selectedIndex by remember(entries) {
        val lastActive = entries.indexOfLast { it.second > 0 }
        mutableIntStateOf(if (lastActive >= 0) lastActive else entries.lastIndex)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        val activeEntry = entries.getOrNull(selectedIndex)
        if (activeEntry != null) {
            val parsedDate = remember(activeEntry.first) {
                runCatching { LocalDate.parse(activeEntry.first) }.getOrNull()
            }
            val dateText = parsedDate?.format(chartReadoutDateFormatter()) ?: activeEntry.first
            val durationText = if (activeEntry.second > 0) {
                DaylightFormatters.formatDuration(activeEntry.second)
            } else {
                stringResource(R.string.component_chart_no_session)
            }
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
                DaylightCalloutBadge(text = durationText)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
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
                if (goalMinutes != null && goalMinutes > 0) {
                    val goalY = size.height - ((goalMinutes.toFloat() / maxMinutes.toFloat()) * size.height)
                    drawLine(
                        color = colors.sleepAccent.copy(alpha = 0.72f),
                        start = Offset(0f, goalY),
                        end = Offset(size.width, goalY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                val readoutFormatter = chartReadoutDateFormatter()
                entries.forEachIndexed { idx, (rawDate, mins) ->
                    val isSelected = idx == selectedIndex
                    val barDateLabel = runCatching { LocalDate.parse(rawDate).format(readoutFormatter) }
                        .getOrElse { rawDate }
                    val barDurationLabel = if (mins > 0) {
                        DaylightFormatters.formatDuration(mins)
                    } else {
                        stringResource(R.string.component_chart_no_sleep_session)
                    }
                    val barAccessibilityText = stringResource(
                        R.string.component_chart_date_value,
                        barDateLabel,
                        barDurationLabel,
                    )
                    val fraction = if (mins > 0) {
                        (mins.toFloat() / maxMinutes.toFloat()).coerceIn(0.08f, 1f)
                    } else {
                        0.04f
                    }
                    val activeBarColor = if (colors.isDark) colors.sleepAccent else colors.buttonPrimaryContainer
                    val barColor = when {
                        mins <= 0 -> colors.cardBorder
                        isSelected -> activeBarColor
                        else -> colors.barInactive
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                selected = isSelected
                                contentDescription = barAccessibilityText
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { selectedIndex = idx },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.52f)
                                .fillMaxHeight(fraction)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(barColor),
                        )
                    }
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

@Composable
fun SleepTimelineIndicator(
    totalMinutes: Int,
    interruptionMinutes: Int,
    modifier: Modifier = Modifier,
    segments: List<SleepTimelineSegment> = emptyList(),
    barHeight: Dp = 6.dp,
) {
    val colors = LocalDaylightColors.current
    val trackColor = if (colors.isDark) colors.sleepAccent else colors.buttonPrimaryContainer
    val awakeColor = colors.warning
    val baseTrackColor = colors.barInactive.copy(alpha = 0.45f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight),
    ) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        val firstStart = segments.firstOrNull()?.startTime
        val lastEnd = segments.lastOrNull()?.endTime

        if (firstStart != null && lastEnd != null && lastEnd > firstStart) {
            val totalSpanMs = lastEnd - firstStart
            drawRoundRect(
                color = baseTrackColor,
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
                cornerRadius = radius,
            )
            segments
                .filter { it.type == SleepSegmentType.SLEEP }
                .forEach { seg ->
                    val startX = ((seg.startTime - firstStart).toFloat() / totalSpanMs.toFloat()) * size.width
                    val segW = (((seg.endTime - seg.startTime).toFloat() / totalSpanMs.toFloat()) * size.width)
                        .coerceAtLeast(2.dp.toPx())
                        .coerceAtMost(size.width - startX)
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(startX, 0f),
                        size = Size(segW, size.height),
                        cornerRadius = radius,
                    )
                }
            val minAwakePx = 4.dp.toPx()
            segments
                .filter { it.type == SleepSegmentType.AWAKE_PHONE }
                .forEach { seg ->
                    val rawX = ((seg.startTime - firstStart).toFloat() / totalSpanMs.toFloat()) * size.width
                    val rawW = (((seg.endTime - seg.startTime).toFloat() / totalSpanMs.toFloat()) * size.width)
                        .coerceIn(minAwakePx, size.width * 0.45f)
                    val clampedX = rawX.coerceIn(0f, (size.width - rawW).coerceAtLeast(0f))
                    drawRoundRect(
                        color = awakeColor,
                        topLeft = Offset(clampedX, 0f),
                        size = Size(rawW, size.height),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    )
                }
        } else {
            drawRoundRect(
                color = trackColor,
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
                cornerRadius = radius,
            )
            if (interruptionMinutes > 0 && totalMinutes > 0) {
                val denom = (totalMinutes + interruptionMinutes).coerceAtLeast(1)
                val interruptWidth = ((interruptionMinutes.toFloat() / denom.toFloat()) * size.width)
                    .coerceIn(4.dp.toPx(), size.width * 0.35f)
                val centerX = (size.width - interruptWidth) / 2f
                drawRoundRect(
                    color = awakeColor,
                    topLeft = Offset(centerX, 0f),
                    size = Size(interruptWidth, size.height),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
fun SleepTimelineLegend(modifier: Modifier = Modifier) {
    val colors = LocalDaylightColors.current
    val sleepColor = if (colors.isDark) colors.sleepAccent else colors.buttonPrimaryContainer
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(sleepColor),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.sleep_timeline_legend_sleep),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.warning),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.sleep_timeline_legend_awake),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
fun SleepTimelineList(
    segments: List<SleepTimelineSegment>,
    zoneId: ZoneId,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDaylightColors.current
    val sleepDotColor = if (colors.isDark) colors.sleepAccent else colors.buttonPrimaryContainer
    val sleepPhaseLabel = stringResource(R.string.sleep_timeline_phase_sleep)
    val sleepPhaseSub = stringResource(R.string.sleep_timeline_phase_sleep_sub)
    val awakePhaseLabel = stringResource(R.string.sleep_timeline_phase_awake)
    val awakePhaseSub = stringResource(R.string.sleep_timeline_phase_awake_sub)
    val underOneMin = stringResource(R.string.sleep_timeline_under_1m)

    Column(modifier = modifier.fillMaxWidth()) {
        segments.forEachIndexed { idx, seg ->
            val isSleep = seg.type == SleepSegmentType.SLEEP
            val phaseTitle = if (isSleep) sleepPhaseLabel else awakePhaseLabel
            val phaseSub = if (isSleep) sleepPhaseSub else awakePhaseSub
            val startLabel = DaylightFormatters.formatTimeOnly(seg.startTime, zoneId)
            val endLabel = DaylightFormatters.formatTimeOnly(seg.endTime, zoneId)
            val durLabel = if (seg.durationMinutes > 0) {
                DaylightFormatters.formatDuration(seg.durationMinutes)
            } else {
                underOneMin
            }
            val dotColor = if (isSleep) sleepDotColor else colors.warning
            val showTopLine = idx > 0
            val showBottomLine = idx < segments.lastIndex

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .height(IntrinsicSize.Min)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "$phaseTitle, $startLabel to $endLabel, $durLabel"
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Canvas(
                    modifier = Modifier
                        .width(20.dp)
                        .fillMaxHeight()
                        .padding(end = 8.dp),
                ) {
                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val dotRadius = if (isSleep) 4.5.dp.toPx() else 4.dp.toPx()
                    val strokeW = 2.dp.toPx()
                    if (showTopLine) {
                        drawLine(
                            color = colors.cardBorder,
                            start = Offset(centerX, 0f),
                            end = Offset(centerX, (centerY - dotRadius - 2.dp.toPx()).coerceAtLeast(0f)),
                            strokeWidth = strokeW,
                        )
                    }
                    if (showBottomLine) {
                        drawLine(
                            color = colors.cardBorder,
                            start = Offset(centerX, (centerY + dotRadius + 2.dp.toPx()).coerceAtMost(size.height)),
                            end = Offset(centerX, size.height),
                            strokeWidth = strokeW,
                        )
                    }
                    drawCircle(
                        color = dotColor,
                        radius = dotRadius,
                        center = Offset(centerX, centerY),
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 8.dp),
                ) {
                    Text(
                        text = "$startLabel – $endLabel",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isSleep) colors.textPrimary else colors.warning,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$phaseTitle · $phaseSub",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = durLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isSleep) colors.textPrimary else colors.warning,
                    modifier = Modifier.padding(start = 12.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

