package com.example.feature.tracker

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.common.PrayerFormatter
import com.example.core.designsystem.SalahSlMonoStyles
import com.example.core.designsystem.SalahSlTheme
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.DerivedPrayerSlotState
import com.example.domain.model.PrayerLogStatus
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import com.example.domain.usecase.PeriodPrayerReport
import com.example.domain.usecase.PrayerStreakSummary
import com.example.domain.usecase.SelectedDayStreakSummary
import com.example.domain.usecase.TrackerAnalyticsEngine
import com.example.feature.TrackerReportTab
import com.example.feature.TrackerUiState
import com.example.feature.common.PrayerStatusBottomSheet
import java.time.LocalDate

@Composable
fun TrackerScreen(
    state: TrackerUiState,
    formatter: PrayerFormatter,
    onSetPrayerLogStatus: (LocalDate, PrayerSlot, PrayerLogStatus?) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onStepDate: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onStepWeek: (Int) -> Unit,
    onStepMonth: (Int) -> Unit,
    onSelectReportTab: (TrackerReportTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val haptics = LocalHapticFeedback.current
    val showTodayShortcut = state.selectedDate != state.todayDate ||
        state.monthlyReport.yearMonth != java.time.YearMonth.from(state.todayDate)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        val horizontalPadding = if (maxWidth >= 600.dp) 24.dp else 16.dp
        val isTwoColumn = maxWidth >= 720.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1040.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Editorial Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.tracker_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.foreground,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                )
                if (showTodayShortcut) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onJumpToToday()
                            }
                            .testTag("tracker_today_shortcut"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.accentFill,
                            border = BorderStroke(0.75.dp, colors.accentBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Today,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.label_today_badge),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.accent,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            val leftColumn: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    HeroStreakAndTodayCard(
                        selectedDate = state.selectedDate,
                        todayDate = state.todayDate,
                        streaks = state.streaks,
                        selectedDaySummary = state.selectedDaySummary,
                        selectedDateSlotStates = state.selectedDateSlotStates,
                        formatter = formatter,
                    )

                    SelectedDatePrayerLoggerCard(
                        selectedDate = state.selectedDate,
                        todayDate = state.todayDate,
                        canStepNext = state.canStepSelectedDateNext,
                        schedule = state.selectedDateSchedule,
                        slotStates = state.selectedDateSlotStates,
                        allowedStatusesBySlot = state.selectedDateAllowedStatuses,
                        isMissingTodaySchedule = state.isMissingSelectedTodaySchedule,
                        timeFormat = state.userPrefs.timeFormat,
                        formatter = formatter,
                        onStepDate = { delta ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onStepDate(delta)
                        },
                        onSelectStatus = { slot, status ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSetPrayerLogStatus(state.selectedDate, slot, status)
                        },
                    )
                }
            }

            val rightColumn: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ReportModeSwitcher(
                        selected = state.selectedReportTab,
                        onSelect = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectReportTab(it)
                        },
                    )

                    when (state.selectedReportTab) {
                        TrackerReportTab.WEEKLY -> WeeklyReportSection(
                            state = state,
                            formatter = formatter,
                            onStepWeek = { delta ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onStepWeek(delta)
                            },
                            onSelectDate = { date ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDate(date)
                            },
                        )
                        TrackerReportTab.MONTHLY -> MonthlyReportSection(
                            state = state,
                            formatter = formatter,
                            onStepMonth = { delta ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onStepMonth(delta)
                            },
                            onSelectDate = { date ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDate(date)
                            },
                        )
                    }
                }
            }

            if (isTwoColumn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(modifier = Modifier.weight(1f)) { leftColumn() }
                    Box(modifier = Modifier.weight(1.15f)) { rightColumn() }
                }
            } else {
                leftColumn()
                rightColumn()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroStreakAndTodayCard(
    selectedDate: LocalDate,
    todayDate: LocalDate,
    streaks: PrayerStreakSummary,
    selectedDaySummary: SelectedDayStreakSummary?,
    selectedDateSlotStates: Map<PrayerSlot, DerivedPrayerSlotState>,
    formatter: PrayerFormatter,
) {
    val colors = SalahSlTheme.colors
    val fontScale = LocalDensity.current.fontScale
    val isSelectedToday = selectedDate == todayDate
    val summary = selectedDaySummary ?: if (isSelectedToday) {
        SelectedDayStreakSummary(
            date = todayDate,
            isToday = true,
            streakDays = streaks.currentStreakDays,
            bestStreakDays = streaks.bestStreakDays,
            prayedCount = streaks.todayPrayedCount,
            loggedCount = streaks.todayLoggedCount,
            onTimeCount = streaks.todayOnTimeCount,
            hasExplicitMissed = streaks.todayHasExplicitMissed,
        )
    } else {
        val prayed = PrayerSlot.obligatoryEntries.count { slot ->
            val st = selectedDateSlotStates[slot]
            st == DerivedPrayerSlotState.ON_TIME || st == DerivedPrayerSlotState.LATE
        }
        val logged = PrayerSlot.obligatoryEntries.count { slot ->
            val st = selectedDateSlotStates[slot]
            st == DerivedPrayerSlotState.ON_TIME ||
                st == DerivedPrayerSlotState.LATE ||
                st == DerivedPrayerSlotState.MISSED
        }
        val onTime = PrayerSlot.obligatoryEntries.count { slot ->
            selectedDateSlotStates[slot] == DerivedPrayerSlotState.ON_TIME
        }
        val hasMissed = PrayerSlot.obligatoryEntries.any { slot ->
            selectedDateSlotStates[slot] == DerivedPrayerSlotState.MISSED
        }
        SelectedDayStreakSummary(
            date = selectedDate,
            isToday = false,
            streakDays = if (prayed >= PrayerSlot.obligatoryEntries.size) 1 else 0,
            bestStreakDays = streaks.bestStreakDays,
            prayedCount = prayed,
            loggedCount = logged,
            onTimeCount = onTime,
            hasExplicitMissed = hasMissed,
        )
    }

    val selectedDateChipLabel = when (summary.date) {
        todayDate.minusDays(1) -> stringResource(R.string.tracker_yesterday_short)
        else -> formatter.formatShortDate(summary.date)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tracker_streak_hero_card"),
        shape = RoundedCornerShape(18.dp),
        color = colors.accentFill,
        border = BorderStroke(1.dp, colors.accentBorder),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            val stackRing = maxWidth < 300.dp || fontScale > 1.3f
            val streakDetails: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocalFireDepartment,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.tracker_streak_label),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accent,
                        )
                    }

                    Text(
                        text = pluralStringResource(
                            R.plurals.streak_days_count,
                            summary.streakDays,
                            summary.streakDays,
                        ),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.foreground,
                        modifier = Modifier.testTag("tracker_current_streak_text"),
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.align(Alignment.CenterVertically),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Verified,
                                contentDescription = null,
                                tint = colors.mutedForeground,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.tracker_best_streak, summary.bestStreakDays),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mutedForeground,
                            )
                        }
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.mutedForeground,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        Text(
                            text = if (summary.isToday) {
                                stringResource(R.string.tracker_on_time_today, summary.onTimeCount)
                            } else {
                                stringResource(
                                    R.string.tracker_on_time_for_date,
                                    summary.onTimeCount,
                                    selectedDateChipLabel,
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.accent,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }

                    when {
                        summary.isAllPrayed -> {
                            Text(
                                text = if (summary.isToday) {
                                    stringResource(R.string.tracker_all_prayed_banner)
                                } else {
                                    stringResource(R.string.tracker_all_prayed_for_date_banner, selectedDateChipLabel)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = colors.accent,
                            )
                        }
                        summary.isAllRecorded && summary.hasExplicitMissed -> {
                            Text(
                                text = if (summary.isToday) {
                                    stringResource(R.string.tracker_all_recorded_missed_banner)
                                } else {
                                    stringResource(
                                        R.string.tracker_all_recorded_missed_for_date_banner,
                                        selectedDateChipLabel,
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.warningText,
                            )
                        }
                        summary.hasExplicitMissed -> {
                            Text(
                                text = if (summary.isToday) {
                                    stringResource(R.string.tracker_missed_note_banner)
                                } else {
                                    stringResource(R.string.tracker_missed_note_for_date_banner, selectedDateChipLabel)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.warningText,
                            )
                        }
                    }
                }
            }

            if (stackRing) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    streakDetails(Modifier.fillMaxWidth())
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        DailyPrayerProgressRing(
                            slotStates = selectedDateSlotStates,
                            prayedCount = summary.prayedCount,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    streakDetails(
                        Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                    )
                    DailyPrayerProgressRing(
                        slotStates = selectedDateSlotStates,
                        prayedCount = summary.prayedCount,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedDatePrayerLoggerCard(
    selectedDate: LocalDate,
    todayDate: LocalDate,
    canStepNext: Boolean,
    schedule: DailyPrayerTimes?,
    slotStates: Map<PrayerSlot, DerivedPrayerSlotState>,
    allowedStatusesBySlot: Map<PrayerSlot, Set<PrayerLogStatus>>,
    isMissingTodaySchedule: Boolean,
    timeFormat: TimeFormat,
    formatter: PrayerFormatter,
    onStepDate: (Int) -> Unit,
    onSelectStatus: (PrayerSlot, PrayerLogStatus?) -> Unit,
) {
    val colors = SalahSlTheme.colors
    var sheetSlot by remember(selectedDate) { mutableStateOf<PrayerSlot?>(null) }

    val dateTitle = when (selectedDate) {
        todayDate -> stringResource(R.string.tracker_date_today, formatter.formatShortDate(selectedDate))
        todayDate.minusDays(1) -> stringResource(R.string.tracker_date_yesterday, formatter.formatShortDate(selectedDate))
        else -> formatter.formatEditorialDate(selectedDate)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tracker_daily_logger_card"),
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(0.75.dp, colors.border),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Date stepper header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { onStepDate(-1) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("tracker_date_prev"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.tracker_date_prev_desc),
                        tint = colors.foreground,
                    )
                }

                Text(
                    text = dateTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.foreground,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                )

                IconButton(
                    onClick = { if (canStepNext) onStepDate(1) },
                    enabled = canStepNext,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("tracker_date_next"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.tracker_date_next_desc),
                        tint = if (canStepNext) colors.foreground else colors.mutedForeground.copy(alpha = 0.3f),
                    )
                }
            }

            if (isMissingTodaySchedule && selectedDate == todayDate) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("tracker_missing_schedule_banner"),
                    shape = RoundedCornerShape(10.dp),
                    color = colors.warningFill,
                    border = BorderStroke(0.75.dp, colors.warningBorder),
                ) {
                    Text(
                        text = stringResource(R.string.tracker_missing_today_schedule_banner),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.warningText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }

            HorizontalDivider(color = colors.border, thickness = 0.75.dp)

            PrayerSlot.obligatoryEntries.forEachIndexed { index, slot ->
                val state = slotStates[slot] ?: DerivedPrayerSlotState.UNLOGGED
                val allowedStatuses = when {
                    state == DerivedPrayerSlotState.UPCOMING -> emptySet()
                    allowedStatusesBySlot.containsKey(slot) -> allowedStatusesBySlot[slot].orEmpty()
                    selectedDate.isBefore(todayDate) -> setOf(
                        PrayerLogStatus.ON_TIME,
                        PrayerLogStatus.LATE,
                        PrayerLogStatus.MISSED,
                    )
                    isMissingTodaySchedule -> emptySet()
                    else -> setOf(
                        PrayerLogStatus.ON_TIME,
                        PrayerLogStatus.LATE,
                        PrayerLogStatus.MISSED,
                    )
                }
                val isLogged = state == DerivedPrayerSlotState.ON_TIME ||
                    state == DerivedPrayerSlotState.LATE ||
                    state == DerivedPrayerSlotState.MISSED
                val canLog = state != DerivedPrayerSlotState.UPCOMING &&
                    (allowedStatuses.isNotEmpty() || isLogged)
                val isSheetOpen = canLog && sheetSlot == slot
                val formattedTime = schedule?.timeFor(slot)?.let { formatter.formatTime(it, timeFormat) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isSheetOpen) Modifier.background(colors.secondary.copy(alpha = 0.5f)) else Modifier,
                        )
                        .then(
                            if (canLog) {
                                Modifier.clickable {
                                    sheetSlot = slot
                                }
                            } else {
                                Modifier
                            },
                        )
                        .testTag("tracker_row_${slot.key}"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .semantics(mergeDescendants = true) {
                                contentDescription = buildString {
                                    append(slot.label)
                                    if (formattedTime != null) append(" at $formattedTime")
                                    when (state) {
                                        DerivedPrayerSlotState.ON_TIME -> append(", marked On Time (Jamath)")
                                        DerivedPrayerSlotState.LATE -> append(", marked Late (Qaza)")
                                        DerivedPrayerSlotState.MISSED -> append(", marked Missed")
                                        DerivedPrayerSlotState.UNLOGGED -> {
                                            if (canLog) append(", unmarked, tap to mark") else append(", unmarked")
                                        }
                                        DerivedPrayerSlotState.UPCOMING -> append(", upcoming")
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = slot.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.foreground,
                            )
                            if (formattedTime != null) {
                                Text(
                                    text = formattedTime,
                                    style = SalahSlMonoStyles.LiveClock,
                                    color = colors.mutedForeground,
                                )
                            }
                        }

                        TrackerSlotStatusPill(
                            state = state,
                            isExpanded = isSheetOpen,
                        )
                    }
                }

                if (index < PrayerSlot.obligatoryEntries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.75.dp,
                        color = colors.border,
                    )
                }
            }
        }
    }

    sheetSlot?.let { activeSheetSlot ->
        val slotState = slotStates[activeSheetSlot] ?: DerivedPrayerSlotState.UNLOGGED
        val sheetAllowed = when {
            slotState == DerivedPrayerSlotState.UPCOMING -> emptySet()
            allowedStatusesBySlot.containsKey(activeSheetSlot) -> allowedStatusesBySlot[activeSheetSlot].orEmpty()
            selectedDate.isBefore(todayDate) -> setOf(
                PrayerLogStatus.ON_TIME,
                PrayerLogStatus.LATE,
                PrayerLogStatus.MISSED,
            )
            isMissingTodaySchedule -> emptySet()
            else -> setOf(
                PrayerLogStatus.ON_TIME,
                PrayerLogStatus.LATE,
                PrayerLogStatus.MISSED,
            )
        }
        val sheetLogged = slotState == DerivedPrayerSlotState.ON_TIME ||
            slotState == DerivedPrayerSlotState.LATE ||
            slotState == DerivedPrayerSlotState.MISSED
        val sheetTime = schedule?.timeFor(activeSheetSlot)?.let { formatter.formatTime(it, timeFormat) }
        PrayerStatusBottomSheet(
            slot = activeSheetSlot,
            formattedTime = sheetTime,
            dateLabel = dateTitle,
            currentState = slotState,
            allowedStatuses = sheetAllowed,
            isLogged = sheetLogged,
            onSelectStatus = { status ->
                onSelectStatus(activeSheetSlot, status)
                sheetSlot = null
            },
            onDismiss = { sheetSlot = null },
        )
    }
}

@Composable
private fun TrackerSlotStatusPill(
    state: DerivedPrayerSlotState,
    isExpanded: Boolean,
) {
    val colors = SalahSlTheme.colors
    val (label, bg, fg, border) = when (state) {
        DerivedPrayerSlotState.UPCOMING -> PillPalette(
            stringResource(R.string.tracker_status_upcoming),
            Color.Transparent,
            colors.mutedForeground.copy(alpha = 0.65f),
            colors.border.copy(alpha = 0.45f),
        )
        DerivedPrayerSlotState.UNLOGGED -> PillPalette(
            stringResource(R.string.tracker_status_log),
            if (isExpanded) colors.accentFill else colors.secondary,
            if (isExpanded) colors.accent else colors.foreground,
            if (isExpanded) colors.accentBorder else colors.border,
        )
        DerivedPrayerSlotState.ON_TIME -> PillPalette(
            stringResource(R.string.tracker_status_on_time_badge),
            colors.accentFill,
            colors.accent,
            colors.accentBorder,
        )
        DerivedPrayerSlotState.LATE -> PillPalette(
            stringResource(R.string.tracker_status_late_short),
            colors.warningFill,
            colors.warningText,
            colors.warningBorder,
        )
        DerivedPrayerSlotState.MISSED -> PillPalette(
            stringResource(R.string.tracker_status_missed),
            colors.error.copy(alpha = 0.14f),
            colors.error,
            colors.error.copy(alpha = 0.45f),
        )
    }

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(0.75.dp, border, CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg,
        )
    }
}

@Composable
private fun ReportModeSwitcher(
    selected: TrackerReportTab,
    onSelect: (TrackerReportTab) -> Unit,
) {
    val colors = SalahSlTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.secondary, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TrackerReportTab.entries.forEach { tab ->
            val isSelected = tab == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) colors.accentFill else Color.Transparent,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "report_tab_bg",
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) colors.accent else colors.mutedForeground,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "report_tab_fg",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .then(
                        if (isSelected) {
                            Modifier.border(0.75.dp, colors.accentBorder, RoundedCornerShape(9.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelect(tab) }
                    .testTag("tracker_report_tab_${tab.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (tab == TrackerReportTab.WEEKLY) {
                        stringResource(R.string.tracker_tab_weekly)
                    } else {
                        stringResource(R.string.tracker_tab_monthly)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeeklyReportSection(
    state: TrackerUiState,
    formatter: PrayerFormatter,
    onStepWeek: (Int) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    val colors = SalahSlTheme.colors
    val report = state.weeklyReport

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PeriodKpiRow(summary = report.summary)

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("weekly_matrix_card"),
            shape = RoundedCornerShape(16.dp),
            color = colors.card,
            border = BorderStroke(0.75.dp, colors.border),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.tracker_weekly_header),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedForeground,
                        )
                        Text(
                            text = "${formatter.formatShortDate(report.weekStart)} – ${formatter.formatShortDate(report.weekEnd)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.foreground,
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.tracker_period_summary_days,
                            report.summary.completedDays,
                            report.summary.perfectDays,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }

                WeeklyDotMatrixChart(
                    days = report.days,
                    selectedDate = state.selectedDate,
                    onSelectDate = onSelectDate,
                )

                HorizontalDivider(color = colors.border, thickness = 0.75.dp)

                StatusDistributionBar(summary = report.summary)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyReportSection(
    state: TrackerUiState,
    formatter: PrayerFormatter,
    onStepMonth: (Int) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    val colors = SalahSlTheme.colors
    val report = state.monthlyReport

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PeriodKpiRow(summary = report.summary)

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("monthly_heatmap_card"),
            shape = RoundedCornerShape(16.dp),
            color = colors.card,
            border = BorderStroke(0.75.dp, colors.border),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.tracker_monthly_heatmap_header),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedForeground,
                        )
                        Text(
                            text = formatter.formatMonthYear(report.yearMonth.year, report.yearMonth.monthValue),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.foreground,
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.tracker_monthly_summary_subtitle,
                            report.summary.perfectDays,
                            report.summary.completedDays,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
                MonthlyHeatmapCalendar(
                    report = report,
                    selectedDate = state.selectedDate,
                    onSelectDate = onSelectDate,
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = colors.card,
            border = BorderStroke(0.75.dp, colors.border),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.tracker_monthly_breakdown_header),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedForeground,
                )
                StatusDistributionBar(summary = report.summary)
                HorizontalDivider(color = colors.border, thickness = 0.75.dp)
                PerPrayerBreakdownList(breakdowns = report.summary.perPrayer)
            }
        }
    }
}

@Composable
private fun PeriodKpiRow(summary: PeriodPrayerReport) {
    val fontScale = LocalDensity.current.fontScale
    val prayedTitle = stringResource(R.string.tracker_kpi_prayed)
    val onTimeTitle = stringResource(R.string.tracker_kpi_on_time)
    val recordedTitle = stringResource(R.string.tracker_kpi_recorded)
    val completionSubtitle = if (summary.eligibleOpportunities > 0) {
        stringResource(R.string.tracker_kpi_prayed_sub, summary.prayedCount, summary.eligibleOpportunities)
    } else {
        stringResource(R.string.tracker_kpi_no_logs)
    }
    val onTimeSubtitle = if (summary.prayedCount > 0) {
        stringResource(R.string.tracker_kpi_on_time_sub, summary.onTimeCount, summary.prayedCount)
    } else {
        "—"
    }
    val loggingSubtitle = if (summary.eligibleOpportunities > 0) {
        stringResource(R.string.tracker_kpi_prayed_sub, summary.loggedCount, summary.eligibleOpportunities)
    } else {
        "—"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth < 320.dp || fontScale > 1.35f) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KpiStatCard(
                        title = prayedTitle,
                        value = TrackerAnalyticsEngine.formatRatePercent(summary.completionRatePercent),
                        subtitle = completionSubtitle,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    KpiStatCard(
                        title = onTimeTitle,
                        value = TrackerAnalyticsEngine.formatRatePercent(summary.onTimeRateAmongPrayedPercent),
                        subtitle = onTimeSubtitle,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
                KpiStatCard(
                    title = recordedTitle,
                    value = TrackerAnalyticsEngine.formatRatePercent(summary.loggingRatePercent),
                    subtitle = loggingSubtitle,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KpiStatCard(
                    title = prayedTitle,
                    value = TrackerAnalyticsEngine.formatRatePercent(summary.completionRatePercent),
                    subtitle = completionSubtitle,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                KpiStatCard(
                    title = onTimeTitle,
                    value = TrackerAnalyticsEngine.formatRatePercent(summary.onTimeRateAmongPrayedPercent),
                    subtitle = onTimeSubtitle,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                KpiStatCard(
                    title = recordedTitle,
                    value = TrackerAnalyticsEngine.formatRatePercent(summary.loggingRatePercent),
                    subtitle = loggingSubtitle,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun KpiStatCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        border = BorderStroke(0.75.dp, colors.border),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedForeground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = SalahSlMonoStyles.CardTime,
                fontWeight = FontWeight.Bold,
                color = if (value == "—") colors.mutedForeground else colors.accent,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedForeground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class PillPalette(
    val label: String,
    val bg: Color,
    val fg: Color,
    val border: Color,
)
