package com.example.feature.monthly

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwipeLeft
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.common.PrayerFormatter
import com.example.core.designsystem.SalahSlMonoStyles
import com.example.core.designsystem.SalahSlTheme
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import com.example.feature.MonthlyUiState
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

private val DAY_COL_WIDTH = 52.dp
private val TIME_COL_WIDTH = 86.dp
private val COPY_COL_WIDTH = 48.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthlyScreen(
    state: MonthlyUiState,
    formatter: PrayerFormatter,
    onOpenLocationPicker: () -> Unit,
    onSelectMonth: (year: Int, month: Int) -> Unit,
    onStepMonth: (Int) -> Unit,
    onJumpToCurrentMonth: () -> Unit,
    onRetrySync: () -> Unit,
    onOpenPdf: (String) -> Unit,
    onCopyRowTimes: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val listState = rememberLazyListState()
    val horizontalScrollState = rememberScrollState()
    var copiedDate by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedDate) {
        if (copiedDate != null) {
            delay(2_000L)
            copiedDate = null
        }
    }

    val todayStr = state.todayDate.toString()
    val isCurrentMonth = state.selectedYear == state.todayDate.year &&
        state.selectedMonth == state.todayDate.monthValue

    LaunchedEffect(state.selectedYear, state.selectedMonth, state.days.size) {
        if (isCurrentMonth && state.days.isNotEmpty()) {
            val todayIndex = state.days.indexOfFirst { it.date == todayStr }
            if (todayIndex >= 0) {
                listState.scrollToItem((todayIndex - 2).coerceAtLeast(0))
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isWideTable = maxWidth >= 800.dp
        val isCompactMobile = maxWidth < 400.dp
        val pinnedDateColWidth = if (isCompactMobile) 84.dp else 96.dp
        val horizontalPadding = if (maxWidth >= 600.dp) 24.dp else 16.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
                .padding(horizontal = horizontalPadding, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Responsive Header + Location Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                ) {
                    Text(
                        text = "Monthly Timetable",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.metadata?.let {
                            "${it.dayCount}/${it.expectedDays} days cached · Synced ${formatter.formatRelativeSyncAge(it.lastSyncedAt)}"
                        } ?: "Official ACJU Sri Lanka monthly schedule",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedForeground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Surface(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenLocationPicker)
                        .testTag("monthly_location_button"),
                    shape = RoundedCornerShape(8.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = state.userPrefs.locationName,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.foreground,
                            maxLines = 1,
                        )
                    }
                }
            }

            MonthControlsBar(
                selectedYear = state.selectedYear,
                selectedMonth = state.selectedMonth,
                availableYears = state.availableYears,
                isCurrentMonth = isCurrentMonth,
                sourcePdfUrl = state.metadata?.sourcePdfUrl,
                isLoading = state.isLoading,
                showScrollHint = !isWideTable && state.days.isNotEmpty(),
                formatter = formatter,
                onSelectMonth = onSelectMonth,
                onStepMonth = onStepMonth,
                onJumpToCurrentMonth = onJumpToCurrentMonth,
                onOpenPdf = onOpenPdf,
            )

            // Main Responsive Table (Pinned Horizontal Scroll on Mobile, Full-Width Proportional on Wide Screens)
            if (state.days.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("monthly_timetable_surface"),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Layer 1: Sticky Top Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.secondary)
                                .height(IntrinsicSize.Min),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(pinnedDateColWidth)
                                    .background(colors.secondary)
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = "Date",
                                    style = SalahSlMonoStyles.TableHeader,
                                    color = colors.foreground,
                                )
                            }
                            VerticalDivider(color = colors.border, thickness = 1.dp)

                            if (isWideTable) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    WeightedHeaderCell("Day", 0.7f)
                                    PrayerSlot.entries.forEach { slot ->
                                        WeightedHeaderCell(slot.label, 1f)
                                    }
                                    WeightedHeaderCell("Copy", 0.6f)
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(horizontalScrollState)
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FixedHeaderCell("Day", DAY_COL_WIDTH)
                                    PrayerSlot.entries.forEach { slot ->
                                        FixedHeaderCell(slot.label, TIME_COL_WIDTH)
                                    }
                                    FixedHeaderCell("Copy", COPY_COL_WIDTH)
                                }
                            }
                        }

                        HorizontalDivider(color = colors.border, thickness = 1.dp)

                        // Layer 2: Synchronized Vertical LazyColumn with Opaque Pinned Left Date Column
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f),
                        ) {
                            items(state.days, key = { it.date }) { day ->
                                val parsedDate = day.localDateOrNull()
                                val isToday = day.date == todayStr
                                val isFriday = parsedDate?.dayOfWeek == DayOfWeek.FRIDAY
                                val isRowCopied = copiedDate == day.date

                                MonthlyTableRow(
                                    day = day,
                                    parsedDate = parsedDate,
                                    isToday = isToday,
                                    isFriday = isFriday,
                                    isRowCopied = isRowCopied,
                                    isWideTable = isWideTable,
                                    pinnedDateColWidth = pinnedDateColWidth,
                                    timeFormat = state.userPrefs.timeFormat,
                                    formatter = formatter,
                                    horizontalScrollState = horizontalScrollState,
                                    onCopyClick = {
                                        val text = formatter.formatDailyPrayerTimesText(
                                            locationName = state.userPrefs.locationName,
                                            districtBadge = state.userPrefs.resolutionBadge,
                                            schedule = day,
                                            format = state.userPrefs.timeFormat,
                                        )
                                        onCopyRowTimes(text)
                                        copiedDate = day.date
                                    },
                                )
                                HorizontalDivider(color = colors.border.copy(alpha = 0.7f), thickness = 0.5.dp)
                            }
                        }
                    }
                }
            } else if (state.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = colors.accent,
                        )
                        Text(
                            text = "Loading ${formatter.formatMonthYear(state.selectedYear, state.selectedMonth)}…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedForeground,
                        )
                    }
                }
            } else {
                MonthlyEmptyOrErrorState(
                    year = state.selectedYear,
                    month = state.selectedMonth,
                    isDataNotAvailable = state.isDataNotAvailable,
                    errorMessage = state.errorMessage,
                    formatter = formatter,
                    onRetry = onRetrySync,
                    onJumpToCurrentMonth = onJumpToCurrentMonth,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthControlsBar(
    selectedYear: Int,
    selectedMonth: Int,
    availableYears: List<Int>,
    isCurrentMonth: Boolean,
    sourcePdfUrl: String?,
    isLoading: Boolean,
    showScrollHint: Boolean,
    formatter: PrayerFormatter,
    onSelectMonth: (Int, Int) -> Unit,
    onStepMonth: (Int) -> Unit,
    onJumpToCurrentMonth: () -> Unit,
    onOpenPdf: (String) -> Unit,
) {
    val colors = SalahSlTheme.colors
    var showMonthMenu by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onStepMonth(-1) }
                    .testTag("prev_month_button"),
                shape = RoundedCornerShape(8.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.border),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = "Previous month",
                        tint = colors.foreground,
                    )
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showMonthMenu = true }
                        .testTag("month_dropdown_button"),
                    shape = RoundedCornerShape(8.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatter.formatMonthYear(selectedYear, selectedMonth),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent,
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = "Pick month",
                                tint = colors.mutedForeground,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                DropdownMenu(
                    expanded = showMonthMenu,
                    onDismissRequest = { showMonthMenu = false },
                    modifier = Modifier
                        .background(colors.popover)
                        .heightIn(max = 360.dp),
                ) {
                    val yearsToShow = availableYears.ifEmpty { listOf(selectedYear) }
                    yearsToShow.forEach { yr ->
                        for (m in 1..12) {
                            val monthName = Month.of(m).getDisplayName(TextStyle.FULL, Locale.US)
                            val isSelected = yr == selectedYear && m == selectedMonth
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "$monthName $yr",
                                        color = if (isSelected) colors.accent else colors.foreground,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    showMonthMenu = false
                                    onSelectMonth(yr, m)
                                },
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onStepMonth(1) }
                    .testTag("next_month_button"),
                shape = RoundedCornerShape(8.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.border),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = "Next month",
                        tint = colors.foreground,
                    )
                }
            }
        }

        // Responsive wrapping chips bar
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!isCurrentMonth) {
                OutlinedButton(
                    onClick = onJumpToCurrentMonth,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, colors.accentBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .testTag("current_month_shortcut_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_current_month),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent,
                    )
                }
            }

            if (!sourcePdfUrl.isNullOrBlank()) {
                OutlinedButton(
                    onClick = { onOpenPdf(sourcePdfUrl) },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, colors.border),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .testTag("open_monthly_pdf_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PictureAsPdf,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_open_pdf),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.foreground,
                    )
                }
            }

            if (showScrollHint) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SwipeLeft,
                        contentDescription = null,
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Swipe horizontally for all prayers",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedForeground,
                    )
                }
            }
        }
    }
}

@Composable
private fun FixedHeaderCell(label: String, width: Dp) {
    val colors = SalahSlTheme.colors
    Box(
        modifier = Modifier
            .width(width)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = SalahSlMonoStyles.TableHeader,
            color = colors.mutedForeground,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.WeightedHeaderCell(label: String, weight: Float) {
    val colors = SalahSlTheme.colors
    Box(
        modifier = Modifier
            .weight(weight)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = SalahSlMonoStyles.TableHeader,
            color = colors.mutedForeground,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun MonthlyTableRow(
    day: DailyPrayerTimes,
    parsedDate: LocalDate?,
    isToday: Boolean,
    isFriday: Boolean,
    isRowCopied: Boolean,
    isWideTable: Boolean,
    pinnedDateColWidth: Dp,
    timeFormat: TimeFormat,
    formatter: PrayerFormatter,
    horizontalScrollState: ScrollState,
    onCopyClick: () -> Unit,
) {
    val colors = SalahSlTheme.colors

    val pinnedBg = when {
        isToday -> colors.stickyTodayBg
        isFriday -> colors.fridayWash
        else -> colors.card
    }

    val rowBg = when {
        isToday -> colors.accentFill
        isFriday -> colors.fridayWash
        else -> colors.card
    }

    val dayNumberLabel = parsedDate?.dayOfMonth?.toString()?.padStart(2, '0') ?: day.date.takeLast(2)
    val weekdayLabel = parsedDate?.let { formatter.formatWeekdayShort(it) } ?: "--"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .height(IntrinsicSize.Min)
            .heightIn(min = 48.dp)
            .testTag(if (isToday) "monthly_row_today" else "monthly_row_${day.date}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Fixed opaque left Date cell
        Row(
            modifier = Modifier
                .width(pinnedDateColWidth)
                .fillMaxHeight()
                .background(pinnedBg)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = dayNumberLabel,
                style = SalahSlMonoStyles.TableCell,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                color = if (isToday) colors.accent else colors.foreground,
            )
            if (isToday) {
                Box(
                    modifier = Modifier
                        .background(colors.accent.copy(alpha = 0.2f), CircleShape)
                        .border(1.dp, colors.accentBorder, CircleShape)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = stringResource(R.string.label_today_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                        maxLines = 1,
                    )
                }
            } else if (isFriday) {
                Text(
                    text = "Fri",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedForeground,
                    maxLines = 1,
                )
            }
        }

        VerticalDivider(color = colors.border, thickness = 1.dp)

        if (isWideTable) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.weight(0.7f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = weekdayLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isFriday || isToday) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            isToday -> colors.accent
                            isFriday -> colors.foreground
                            else -> colors.mutedForeground
                        },
                    )
                }
                PrayerSlot.entries.forEach { slot ->
                    val formatted = formatter.formatCompactTableTime(day.timeFor(slot), timeFormat)
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = formatted,
                            style = SalahSlMonoStyles.TableCell,
                            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                isToday && slot != PrayerSlot.SUNRISE -> colors.accent
                                slot == PrayerSlot.SUNRISE -> colors.mutedForeground
                                else -> colors.foreground
                            },
                            maxLines = 1,
                        )
                    }
                }
                Box(
                    modifier = Modifier.weight(0.6f),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(
                        onClick = onCopyClick,
                        modifier = Modifier
                            .size(40.dp)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = if (isRowCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = "Copy prayer times for ${day.date}",
                            tint = if (isRowCopied) colors.accent else colors.mutedForeground,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(horizontalScrollState)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(DAY_COL_WIDTH)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = weekdayLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isFriday || isToday) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            isToday -> colors.accent
                            isFriday -> colors.foreground
                            else -> colors.mutedForeground
                        },
                    )
                }

                PrayerSlot.entries.forEach { slot ->
                    val formatted = formatter.formatCompactTableTime(day.timeFor(slot), timeFormat)
                    Box(
                        modifier = Modifier
                            .width(TIME_COL_WIDTH)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = formatted,
                            style = SalahSlMonoStyles.TableCell,
                            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                isToday && slot != PrayerSlot.SUNRISE -> colors.accent
                                slot == PrayerSlot.SUNRISE -> colors.mutedForeground
                                else -> colors.foreground
                            },
                            maxLines = 1,
                        )
                    }
                }

                Box(
                    modifier = Modifier.width(COPY_COL_WIDTH),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(
                        onClick = onCopyClick,
                        modifier = Modifier
                            .size(40.dp)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = if (isRowCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = "Copy prayer times for ${day.date}",
                            tint = if (isRowCopied) colors.accent else colors.mutedForeground,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyEmptyOrErrorState(
    year: Int,
    month: Int,
    isDataNotAvailable: Boolean,
    errorMessage: String?,
    formatter: PrayerFormatter,
    onRetry: () -> Unit,
    onJumpToCurrentMonth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.border),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(32.dp),
                )
                Text(
                    text = if (isDataNotAvailable) {
                        "${formatter.formatMonthYear(year, month)} is not published yet"
                    } else {
                        "No cached data for ${formatter.formatMonthYear(year, month)}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.foreground,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = errorMessage ?: "Try syncing again when online, or browse your cached months.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedForeground,
                    textAlign = TextAlign.Center,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonBg,
                            contentColor = colors.primaryButtonFg,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_retry))
                    }
                    OutlinedButton(
                        onClick = onJumpToCurrentMonth,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_current_month),
                            color = colors.foreground,
                        )
                    }
                }
            }
        }
    }
}
