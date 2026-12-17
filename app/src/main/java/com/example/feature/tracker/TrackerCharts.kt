package com.example.feature.tracker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.designsystem.SalahSlMonoStyles
import com.example.core.designsystem.SalahSlTheme
import com.example.domain.model.DerivedPrayerSlotState
import com.example.domain.model.PrayerSlot
import com.example.domain.usecase.MonthlyCalendarDay
import com.example.domain.usecase.MonthlyDayHeatmapState
import com.example.domain.usecase.MonthlyPrayerReport
import com.example.domain.usecase.PeriodPrayerReport
import com.example.domain.usecase.PrayerSlotBreakdown
import com.example.domain.usecase.TrackerAnalyticsEngine
import com.example.domain.usecase.WeeklyDaySummary
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun DailyPrayerProgressRing(
    slotStates: Map<PrayerSlot, DerivedPrayerSlotState>,
    prayedCount: Int,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val onTimeColor = colors.accentSolid
    val lateColor = colors.fridayIndicator
    val missedColor = colors.error
    val emptyTrack = colors.foreground.copy(alpha = if (colors.isDark) 0.09f else 0.12f)

    val ringDescription = stringResource(R.string.cd_daily_progress_ring, prayedCount)

    Box(
        modifier = modifier.size(88.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = ringDescription
                },
        ) {
            val strokePx = 9.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val gapDeg = 8f
            val sweepDeg = (360f - gapDeg * 5f) / 5f

            PrayerSlot.obligatoryEntries.forEachIndexed { idx, slot ->
                val startAngle = -90f + idx * (sweepDeg + gapDeg) + gapDeg / 2f
                val segColor = when (slotStates[slot]) {
                    DerivedPrayerSlotState.ON_TIME -> onTimeColor
                    DerivedPrayerSlotState.LATE -> lateColor
                    DerivedPrayerSlotState.MISSED -> missedColor
                    else -> emptyTrack
                }
                drawArc(
                    color = segColor,
                    startAngle = startAngle,
                    sweepAngle = sweepDeg,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$prayedCount/5",
                style = SalahSlMonoStyles.CardTime,
                fontWeight = FontWeight.Bold,
                color = colors.foreground,
            )
            Text(
                text = stringResource(R.string.tracker_ring_label),
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedForeground,
            )
        }
    }
}

@Composable
fun WeeklyDotMatrixChart(
    days: List<WeeklyDaySummary>,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val slotInitials = listOf("F", "D", "A", "M", "I")

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            // Left prayer row labels synchronized dynamically with day-header height at any fontScale
            Column(
                modifier = Modifier.padding(end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                    Text(
                        text = "",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
                slotInitials.forEach { initial ->
                    Box(
                        modifier = Modifier.height(18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedForeground,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // 7 Mon-Sun interactive columns
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                days.forEach { day ->
                    val isSelected = day.date == selectedDate
                    val dayLetter = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.US)
                    val beforeTrackingLabel = stringResource(R.string.heatmap_legend_before_tracking)
                    val futureLabel = stringResource(R.string.heatmap_legend_future)
                    val columnDescription = when {
                        day.isFuture -> "${day.date}: $futureLabel"
                        day.isBeforeTracking && !day.isToday -> "${day.date}: $beforeTrackingLabel"
                        else -> "${day.date}: ${day.prayedCount} of 5 prayers prayed"
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .then(
                                if (!day.isFuture) {
                                    Modifier.clickable { onSelectDate(day.date) }
                                } else {
                                    Modifier
                                },
                            )
                            .semantics(mergeDescendants = true) {
                                contentDescription = columnDescription
                            }
                            .testTag("weekly_day_col_${day.date}"),
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isSelected -> colors.accentFill
                            day.isToday -> colors.secondary.copy(alpha = 0.65f)
                            else -> Color.Transparent
                        },
                        border = when {
                            isSelected -> BorderStroke(1.dp, colors.accentBorder)
                            day.isToday -> BorderStroke(0.75.dp, colors.border)
                            else -> null
                        },
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = dayLetter,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (day.isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        day.isFuture -> colors.mutedForeground.copy(alpha = 0.45f)
                                        isSelected || day.isToday -> colors.accent
                                        else -> colors.mutedForeground
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Text(
                                    text = day.date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (day.isFuture) {
                                        colors.mutedForeground.copy(alpha = 0.35f)
                                    } else {
                                        colors.mutedForeground
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            PrayerSlot.obligatoryEntries.forEach { slot ->
                                val state = day.slotStates[slot] ?: DerivedPrayerSlotState.UPCOMING
                                SlotStatusDot(
                                    state = state,
                                    isMuted = day.isFuture,
                                    isBeforeTracking = day.isBeforeTracking && !day.isToday,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotStatusDot(
    state: DerivedPrayerSlotState,
    isMuted: Boolean,
    isBeforeTracking: Boolean = false,
) {
    val colors = SalahSlTheme.colors
    val dotColor = when {
        isMuted || state == DerivedPrayerSlotState.UPCOMING -> colors.border.copy(alpha = 0.4f)
        state == DerivedPrayerSlotState.ON_TIME -> colors.accentSolid
        state == DerivedPrayerSlotState.LATE -> colors.fridayIndicator
        state == DerivedPrayerSlotState.MISSED -> colors.error
        isBeforeTracking -> colors.border.copy(alpha = 0.35f)
        else -> colors.secondary
    }
    val borderColor = when {
        state == DerivedPrayerSlotState.UNLOGGED && !isMuted && !isBeforeTracking ->
            colors.mutedForeground.copy(alpha = 0.45f)
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier.height(18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(dotColor)
                .border(0.75.dp, borderColor, CircleShape),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthlyHeatmapCalendar(
    report: MonthlyPrayerReport,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val weekHeaders = listOf("M", "T", "W", "T", "F", "S", "S")

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Monday-first weekday headers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            weekHeaders.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.mutedForeground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Build padded 7-column rows
        val paddedCells: List<MonthlyCalendarDay?> = buildList {
            repeat(report.leadingEmptyCells) { add(null) }
            addAll(report.calendarDays)
            while (size % 7 != 0) add(null)
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            paddedCells.chunked(7).forEach { weekRow ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    weekRow.forEach { day ->
                        if (day == null) {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f),
                            )
                        } else {
                            HeatmapDayCell(
                                day = day,
                                isSelected = day.date == selectedDate,
                                onClick = { if (!day.isFuture) onSelectDate(day.date) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // 7-State Heatmap Legend
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HeatmapLegendChip(
                label = stringResource(R.string.heatmap_legend_all_on_time),
                fill = colors.accentSolid.copy(alpha = 0.28f),
                border = colors.accentSolid,
            )
            HeatmapLegendChip(
                label = stringResource(R.string.heatmap_legend_all_qaza),
                fill = colors.accentFill,
                border = colors.fridayIndicator,
            )
            HeatmapLegendChip(
                label = stringResource(R.string.heatmap_legend_partial),
                fill = colors.secondary,
                border = colors.accentBorder,
            )
            HeatmapLegendChip(
                label = stringResource(R.string.heatmap_legend_missed),
                fill = colors.error.copy(alpha = 0.16f),
                border = colors.error.copy(alpha = 0.7f),
            )
            HeatmapLegendChip(
                label = stringResource(R.string.heatmap_legend_unmarked),
                fill = colors.secondary.copy(alpha = 0.65f),
                border = colors.border,
            )
            HeatmapLegendChip(
                label = stringResource(R.string.heatmap_legend_before_tracking),
                fill = colors.background.copy(alpha = 0.45f),
                border = colors.border.copy(alpha = 0.35f),
            )
            HeatmapLegendChip(
                label = stringResource(R.string.heatmap_legend_future),
                fill = Color.Transparent,
                border = colors.border.copy(alpha = 0.4f),
            )
        }
    }
}

@Composable
private fun HeatmapDayCell(
    day: MonthlyCalendarDay,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val (bg, borderColor, textColor, dotColor) = when (day.heatmapState) {
        MonthlyDayHeatmapState.ALL_ON_TIME -> QuadColors(
            colors.accentSolid.copy(alpha = 0.26f),
            colors.accentSolid,
            colors.foreground,
            colors.accentSolid,
        )
        MonthlyDayHeatmapState.ALL_PRAYED_WITH_QAZA -> QuadColors(
            colors.accentFill,
            colors.fridayIndicator,
            colors.foreground,
            colors.fridayIndicator,
        )
        MonthlyDayHeatmapState.PARTIAL -> QuadColors(
            colors.secondary,
            colors.accentBorder,
            colors.foreground,
            colors.accent,
        )
        MonthlyDayHeatmapState.MISSED_RECORDED -> QuadColors(
            colors.error.copy(alpha = 0.16f),
            colors.error.copy(alpha = 0.7f),
            colors.foreground,
            colors.error,
        )
        MonthlyDayHeatmapState.UNLOGGED -> QuadColors(
            colors.secondary.copy(alpha = 0.65f),
            colors.border,
            colors.foreground.copy(alpha = 0.85f),
            colors.mutedForeground.copy(alpha = 0.55f),
        )
        MonthlyDayHeatmapState.BEFORE_TRACKING -> QuadColors(
            colors.background.copy(alpha = if (colors.isDark) 0.45f else 0.75f),
            colors.border.copy(alpha = if (colors.isDark) 0.30f else 0.55f),
            colors.mutedForeground.copy(alpha = 0.55f),
            null,
        )
        MonthlyDayHeatmapState.FUTURE -> QuadColors(
            Color.Transparent,
            colors.border.copy(alpha = 0.35f),
            colors.mutedForeground.copy(alpha = 0.4f),
            null,
        )
    }

    val stateLabel = when (day.heatmapState) {
        MonthlyDayHeatmapState.ALL_ON_TIME -> stringResource(R.string.heatmap_legend_all_on_time)
        MonthlyDayHeatmapState.ALL_PRAYED_WITH_QAZA -> stringResource(R.string.heatmap_legend_all_qaza)
        MonthlyDayHeatmapState.PARTIAL -> stringResource(R.string.heatmap_legend_partial)
        MonthlyDayHeatmapState.MISSED_RECORDED -> stringResource(R.string.heatmap_legend_missed)
        MonthlyDayHeatmapState.UNLOGGED -> stringResource(R.string.heatmap_legend_unmarked)
        MonthlyDayHeatmapState.BEFORE_TRACKING -> stringResource(R.string.heatmap_legend_before_tracking)
        MonthlyDayHeatmapState.FUTURE -> stringResource(R.string.heatmap_legend_future)
    }

    val effectiveBorder = when {
        isSelected -> colors.foreground
        day.isToday -> colors.accent
        else -> borderColor
    }
    val borderWidth = if (isSelected || day.isToday) 1.5.dp else 0.75.dp

    val fontScale = LocalDensity.current.fontScale
    val cellSizingModifier = if (fontScale > 1.2f) {
        modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
    } else {
        modifier
            .minimumInteractiveComponentSize()
            .aspectRatio(1f)
    }

    Surface(
        modifier = cellSizingModifier
            .clip(RoundedCornerShape(9.dp))
            .then(
                if (!day.isFuture) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .semantics {
                contentDescription = "${day.date}: ${day.prayedCount} of 5 prayers prayed, $stateLabel"
            }
            .testTag("heatmap_day_${day.date}"),
        shape = RoundedCornerShape(9.dp),
        color = bg,
        border = BorderStroke(borderWidth, effectiveBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = day.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (day.isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                softWrap = false,
            )
            if (dotColor != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(dotColor, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun HeatmapLegendChip(
    label: String,
    fill: Color,
    border: Color,
) {
    val colors = SalahSlTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(fill)
                .border(0.75.dp, border, RoundedCornerShape(3.dp)),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedForeground,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusDistributionBar(
    summary: PeriodPrayerReport,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val fontScale = LocalDensity.current.fontScale
    val onTimeColor = colors.accentSolid
    val lateColor = colors.fridayIndicator
    val missedColor = colors.error
    val unloggedColor = colors.secondary

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape),
        ) {
            val total = summary.eligibleOpportunities.coerceAtLeast(0)
            if (total == 0) {
                drawRoundRect(
                    color = unloggedColor,
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                )
                return@Canvas
            }
            val segments = listOf(
                summary.onTimeCount to onTimeColor,
                summary.lateCount to lateColor,
                summary.missedCount to missedColor,
                summary.unloggedCount to unloggedColor,
            ).filter { it.first > 0 }

            var startX = 0f
            segments.forEach { (count, segColor) ->
                val width = (count.toFloat() / total.toFloat()) * size.width
                drawRect(
                    color = segColor,
                    topLeft = Offset(startX, 0f),
                    size = Size(width, size.height),
                )
                startX += width
            }
        }

        val onTimeLabel = stringResource(R.string.tracker_status_on_time)
        val qazaLabel = stringResource(R.string.tracker_status_late_short)
        val missedLabel = stringResource(R.string.tracker_status_missed)
        val unmarkedLabel = stringResource(R.string.tracker_status_unmarked)

        if (fontScale > 1.2f) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CountLegendItem(onTimeLabel, summary.onTimeCount, onTimeColor)
                CountLegendItem(qazaLabel, summary.lateCount, lateColor)
                CountLegendItem(missedLabel, summary.missedCount, missedColor)
                CountLegendItem(unmarkedLabel, summary.unloggedCount, colors.mutedForeground)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CountLegendItem(onTimeLabel, summary.onTimeCount, onTimeColor, Modifier.weight(1f))
                CountLegendItem(qazaLabel, summary.lateCount, lateColor, Modifier.weight(1f))
                CountLegendItem(missedLabel, summary.missedCount, missedColor, Modifier.weight(1f))
                CountLegendItem(unmarkedLabel, summary.unloggedCount, colors.mutedForeground, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CountLegendItem(
    label: String,
    count: Int,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape),
            )
            Text(
                text = count.toString(),
                style = SalahSlMonoStyles.CardTime,
                fontWeight = FontWeight.SemiBold,
                color = colors.foreground,
                maxLines = 1,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedForeground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PerPrayerBreakdownList(
    breakdowns: List<PrayerSlotBreakdown>,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        breakdowns.forEach { item ->
            val fraction = ((item.completionRatePercent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
            val rateLabel = TrackerAnalyticsEngine.formatRatePercent(item.completionRatePercent)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.slot.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.foreground,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Text(
                        text = if (item.eligibleCount > 0) {
                            stringResource(
                                R.string.tracker_breakdown_stat,
                                rateLabel,
                                item.onTimeCount,
                                item.lateCount,
                            )
                        } else {
                            "—"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedForeground,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(colors.secondary),
                ) {
                    if (item.eligibleCount > 0 && item.prayedCount > 0) {
                        val onTimeFrac = (item.onTimeCount.toFloat() / item.eligibleCount.toFloat()).coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth(fraction.coerceAtLeast(0.03f))
                                .fillMaxHeight()
                                .clip(CircleShape),
                        ) {
                            if (item.onTimeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(onTimeFrac.coerceAtLeast(0.01f))
                                        .fillMaxHeight()
                                        .background(colors.accentSolid),
                                )
                            }
                            if (item.lateCount > 0) {
                                val lateFrac = (item.lateCount.toFloat() / item.eligibleCount.toFloat()).coerceAtLeast(0.01f)
                                Box(
                                    modifier = Modifier
                                        .weight(lateFrac)
                                        .fillMaxHeight()
                                        .background(colors.fridayIndicator),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class QuadColors(
    val bg: Color,
    val border: Color,
    val text: Color,
    val dot: Color?,
)
