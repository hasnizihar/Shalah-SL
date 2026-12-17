package com.example.feature.monthly

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.common.PrayerFormatter
import com.example.core.designsystem.SalahSlMonoStyles
import com.example.core.designsystem.SalahSlTheme
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import com.example.feature.MonthlyUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

private val FIVE_OBLIGATORY_SLOTS = listOf(
    PrayerSlot.FAJR,
    PrayerSlot.DHUHR,
    PrayerSlot.ASR,
    PrayerSlot.MAGHRIB,
    PrayerSlot.ISHA,
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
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
    onShareRowCard: ((DailyPrayerTimes) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showSunriseColumn by rememberSaveable { mutableStateOf(false) }
    var selectedDayForDrawer by remember { mutableStateOf<DailyPrayerTimes?>(null) }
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
    val todayIndex = remember(state.days, todayStr) {
        state.days.indexOfFirst { it.date == todayStr }
    }

    // Auto-scroll to today on current month load
    LaunchedEffect(state.selectedYear, state.selectedMonth, state.days.size) {
        if (isCurrentMonth && todayIndex >= 0) {
            listState.scrollToItem((todayIndex - 2).coerceAtLeast(0))
        }
    }

    // Show floating "Jump to Today" pill when user scrolls away from today's row (or views another month)
    val showJumpToTodayPill by remember(isCurrentMonth, todayIndex, state.days.size) {
        derivedStateOf {
            if (state.days.isEmpty()) {
                false
            } else if (!isCurrentMonth) {
                true
            } else if (todayIndex < 0) {
                false
            } else {
                val visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index }
                visibleIndices.isNotEmpty() && todayIndex !in visibleIndices
            }
        }
    }

    val visibleSlots = remember(showSunriseColumn) {
        if (showSunriseColumn) PrayerSlot.entries else FIVE_OBLIGATORY_SLOTS
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        val horizontalPadding = if (maxWidth >= 600.dp) 24.dp else 14.dp
        val isCompactWidth = maxWidth < 380.dp
        val fontScale = LocalDensity.current.fontScale
        val useCompactTable = showSunriseColumn || isCompactWidth || fontScale > 1.15f
        val useUltraCompactTable = showSunriseColumn && (isCompactWidth || fontScale > 1.15f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 980.dp)
                .padding(horizontal = horizontalPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Tight Top Header: Title + Location Chip + Inline PDF Action (wraps gracefully on narrow/scaled screens)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.nav_monthly),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.foreground,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(end = 8.dp),
                )

                Row(
                    modifier = Modifier.align(Alignment.CenterVertically),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    state.metadata?.sourcePdfUrl?.takeIf { it.isNotBlank() }?.let { pdfUrl ->
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenPdf(pdfUrl)
                                }
                                .testTag("open_monthly_pdf_button"),
                            shape = RoundedCornerShape(10.dp),
                            color = colors.secondary,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = stringResource(R.string.action_open_pdf),
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "PDF",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.foreground,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenLocationPicker)
                            .testTag("monthly_location_button"),
                        shape = RoundedCornerShape(10.dp),
                        color = colors.secondary,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = state.userPrefs.displayLocationName,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = if (isCompactWidth) 116.dp else 160.dp),
                            )
                        }
                    }
                }
            }

            // Compact Month Stepper + Toggleable "+ Sunrise" Chip
            MonthControlsBar(
                selectedYear = state.selectedYear,
                selectedMonth = state.selectedMonth,
                availableYears = state.availableYears,
                showSunriseColumn = showSunriseColumn,
                isLoading = state.isLoading,
                formatter = formatter,
                onSelectMonth = { y, m ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectMonth(y, m)
                },
                onStepMonth = { delta ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onStepMonth(delta)
                },
                onToggleSunrise = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showSunriseColumn = !showSunriseColumn
                },
            )

            // Main Zero-Horizontal-Scroll Unified Timetable
            if (state.days.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("monthly_timetable_surface"),
                        shape = RoundedCornerShape(16.dp),
                        color = colors.card,
                        border = BorderStroke(0.75.dp, colors.border),
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Sticky Column Header (Combined Date/Day + 5 or 6 Prayers — Zero Horizontal Scroll)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.secondary)
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Date",
                                    style = SalahSlMonoStyles.TableHeader,
                                    color = colors.mutedForeground,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .weight(1.28f)
                                        .padding(start = 4.dp),
                                )
                                visibleSlots.forEach { slot ->
                                    val amPmHint = when {
                                        state.userPrefs.timeFormat == TimeFormat.H24 -> null
                                        slot == PrayerSlot.FAJR || slot == PrayerSlot.SUNRISE -> "AM"
                                        else -> "PM"
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = shortHeaderLabel(slot, useUltraCompactTable),
                                            style = SalahSlMonoStyles.TableHeader,
                                            color = if (slot == PrayerSlot.SUNRISE) colors.mutedForeground.copy(alpha = 0.8f) else colors.foreground,
                                            maxLines = 1,
                                            softWrap = false,
                                            textAlign = TextAlign.Center,
                                        )
                                        if (amPmHint != null) {
                                            Text(
                                                text = amPmHint,
                                                fontSize = 9.sp,
                                                lineHeight = 10.sp,
                                                color = colors.mutedForeground.copy(alpha = 0.65f),
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = colors.border, thickness = 0.75.dp)

                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .weight(1f),
                                contentPadding = PaddingValues(bottom = 72.dp),
                            ) {
                                items(state.days, key = { it.date }) { day ->
                                    val parsedDate = day.localDateOrNull()
                                    val isToday = day.date == todayStr
                                    val isFriday = parsedDate?.dayOfWeek == DayOfWeek.FRIDAY

                                    ZeroScrollMonthlyRow(
                                        day = day,
                                        parsedDate = parsedDate,
                                        visibleSlots = visibleSlots,
                                        isToday = isToday,
                                        isFriday = isFriday,
                                        isCompact = useCompactTable,
                                        timeFormat = state.userPrefs.timeFormat,
                                        formatter = formatter,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedDayForDrawer = day
                                        },
                                    )
                                    HorizontalDivider(
                                        color = colors.border,
                                        thickness = 0.5.dp,
                                    )
                                }
                            }
                        }
                    }

                    // Floating "Jump to Today" Pill when scrolled away from Today
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showJumpToTodayPill,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!isCurrentMonth) {
                                        onJumpToCurrentMonth()
                                    } else if (todayIndex >= 0) {
                                        scope.launch {
                                            listState.animateScrollToItem((todayIndex - 2).coerceAtLeast(0))
                                        }
                                    }
                                }
                                .testTag("current_month_shortcut_button"),
                            shape = CircleShape,
                            color = colors.primaryButtonBg,
                            shadowElevation = 6.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Today,
                                    contentDescription = null,
                                    tint = colors.primaryButtonFg,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.monthly_jump_to_today),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primaryButtonFg,
                                )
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

    // Tap-any-row Daily Summary Bottom Sheet (shows Sunrise, all 6 prayers, Copy & Share)
    selectedDayForDrawer?.let { day ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val parsed = day.localDateOrNull()
        val isCopied = copiedDate == day.date

        ModalBottomSheet(
            onDismissRequest = { selectedDayForDrawer = null },
            sheetState = sheetState,
            containerColor = colors.popover,
            contentColor = colors.foreground,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = parsed?.let { formatter.formatFullDate(it) } ?: day.date,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.foreground,
                        )
                        Text(
                            text = state.userPrefs.displayLocationName,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.accent,
                        )
                    }
                    IconButton(
                        onClick = { selectedDayForDrawer = null },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close day summary",
                            tint = colors.mutedForeground,
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.card,
                    border = BorderStroke(0.75.dp, colors.border),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        PrayerSlot.entries.forEachIndexed { idx, slot ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = slot.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (slot == PrayerSlot.SUNRISE) colors.mutedForeground else colors.foreground,
                                )
                                Text(
                                    text = formatter.formatTime(day.timeFor(slot), state.userPrefs.timeFormat),
                                    style = SalahSlMonoStyles.CardTime,
                                    color = if (slot == PrayerSlot.SUNRISE) colors.mutedForeground else colors.accent,
                                )
                            }
                            if (idx < PrayerSlot.entries.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = colors.border,
                                    thickness = 0.5.dp,
                                )
                            }
                        }
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackActions = maxWidth < 280.dp || LocalDensity.current.fontScale > 1.35f

                    val copyBtn: @Composable (Modifier) -> Unit = { m ->
                        Surface(
                            modifier = m
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val text = formatter.formatDailyPrayerTimesText(
                                        locationName = state.userPrefs.displayLocationName,
                                        districtBadge = state.userPrefs.resolutionBadge,
                                        schedule = day,
                                        format = state.userPrefs.timeFormat,
                                    )
                                    onCopyRowTimes(text)
                                    copiedDate = day.date
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCopied) colors.accentFill else colors.secondary,
                            border = if (isCopied) BorderStroke(1.dp, colors.accentBorder) else null,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (isCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    tint = if (isCopied) colors.accent else colors.foreground,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isCopied) "Copied!" else "Copy Day",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isCopied) colors.accent else colors.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    val shareBtn: @Composable (Modifier) -> Unit = { m ->
                        if (onShareRowCard != null) {
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onShareRowCard(day)
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonBg,
                                    contentColor = colors.primaryButtonFg,
                                ),
                                modifier = m.heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_share_card),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (stackActions) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            copyBtn(Modifier.fillMaxWidth())
                            shareBtn(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            copyBtn(Modifier.weight(1f))
                            shareBtn(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

private fun shortHeaderLabel(slot: PrayerSlot, ultraCompact: Boolean): String = when (slot) {
    PrayerSlot.FAJR -> if (ultraCompact) "Faj" else "Fajr"
    PrayerSlot.SUNRISE -> if (ultraCompact) "Shr" else "Sunr"
    PrayerSlot.DHUHR -> if (ultraCompact) "Dhu" else "Dhuhr"
    PrayerSlot.ASR -> "Asr"
    PrayerSlot.MAGHRIB -> if (ultraCompact) "Mag" else "Magh"
    PrayerSlot.ISHA -> if (ultraCompact) "Ish" else "Isha"
}

@Composable
private fun MonthControlsBar(
    selectedYear: Int,
    selectedMonth: Int,
    availableYears: List<Int>,
    showSunriseColumn: Boolean,
    isLoading: Boolean,
    formatter: PrayerFormatter,
    onSelectMonth: (Int, Int) -> Unit,
    onStepMonth: (Int) -> Unit,
    onToggleSunrise: () -> Unit,
) {
    val colors = SalahSlTheme.colors
    var showMonthMenu by remember { mutableStateOf(false) }
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackControls = maxWidth < 340.dp || fontScale > 1.25f

        val stepperPill: @Composable (Modifier) -> Unit = { mod ->
            Surface(
                modifier = mod.heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                color = colors.card,
                border = BorderStroke(0.75.dp, colors.border),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clickable { onStepMonth(-1) }
                            .testTag("prev_month_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                            contentDescription = "Previous month",
                            tint = colors.foreground,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { showMonthMenu = true }
                                .padding(horizontal = 6.dp)
                                .testTag("month_dropdown_button"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = formatter.formatMonthYear(selectedYear, selectedMonth),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.KeyboardArrowDown,
                                    contentDescription = "Pick month",
                                    tint = colors.mutedForeground,
                                    modifier = Modifier.size(16.dp),
                                )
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

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clickable { onStepMonth(1) }
                            .testTag("next_month_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = "Next month",
                            tint = colors.foreground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        val sunriseChip: @Composable (Modifier) -> Unit = { mod ->
            Surface(
                modifier = mod
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleSunrise)
                    .testTag("toggle_sunrise_column_chip"),
                shape = RoundedCornerShape(12.dp),
                color = if (showSunriseColumn) colors.accentFill else colors.secondary,
                border = if (showSunriseColumn) BorderStroke(1.dp, colors.accentBorder) else null,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WbTwilight,
                        contentDescription = null,
                        tint = if (showSunriseColumn) colors.accent else colors.mutedForeground,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (showSunriseColumn) {
                            stringResource(R.string.monthly_sunrise_chip_active)
                        } else {
                            stringResource(R.string.monthly_sunrise_chip_inactive)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (showSunriseColumn) colors.accent else colors.foreground,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        if (stackControls) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stepperPill(Modifier.fillMaxWidth())
                sunriseChip(Modifier.align(Alignment.End))
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                stepperPill(Modifier.weight(1f))
                sunriseChip(Modifier)
            }
        }
    }
}

@Composable
private fun ZeroScrollMonthlyRow(
    day: DailyPrayerTimes,
    parsedDate: LocalDate?,
    visibleSlots: List<PrayerSlot>,
    isToday: Boolean,
    isFriday: Boolean,
    isCompact: Boolean,
    timeFormat: TimeFormat,
    formatter: PrayerFormatter,
    onClick: () -> Unit,
) {
    val colors = SalahSlTheme.colors

    val rowBg = when {
        isToday -> colors.accentFill
        isFriday -> colors.fridayWash
        else -> Color.Transparent
    }

    val dayNum = parsedDate?.dayOfMonth?.toString()?.padStart(2, '0') ?: day.date.takeLast(2)
    val weekday = parsedDate?.let { formatter.formatWeekdayShort(it) } ?: "--"
    val fullDateText = parsedDate?.let { formatter.formatFullDate(it) } ?: day.date
    val rowAccessibilityDesc = if (isFriday) {
        stringResource(R.string.monthly_jumuah_cd, fullDateText)
    } else {
        fullDateText
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .height(IntrinsicSize.Min)
            .heightIn(min = 48.dp)
            .background(rowBg)
            .semantics { contentDescription = rowAccessibilityDesc }
            .clickable(onClick = onClick)
            .testTag(if (isToday) "monthly_row_today" else "monthly_row_${day.date}"),
    ) {
        // Left indicator bar for Today (emerald) or Friday Jumu'ah (warm gold)
        if (isToday || isFriday) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(if (isToday) colors.accentSolid else colors.fridayIndicator),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Single Combined Date + Day column (no duplicate Fri column!)
            Row(
                modifier = Modifier
                    .weight(1.28f)
                    .padding(start = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = dayNum,
                    style = if (isCompact) SalahSlMonoStyles.CompactTableCell else SalahSlMonoStyles.TableCell,
                    fontWeight = if (isToday || isFriday) FontWeight.Bold else FontWeight.Medium,
                    color = when {
                        isToday -> colors.accent
                        isFriday -> colors.fridayIndicator
                        else -> colors.foreground
                    },
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = weekday,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isToday || isFriday) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        isToday -> colors.accent
                        isFriday -> colors.fridayIndicator
                        else -> colors.mutedForeground
                    },
                    maxLines = 1,
                    softWrap = false,
                )
            }

            // All 5 (or 6) Prayer Times fitting inside 100% width with zero AM/PM clutter
            visibleSlots.forEach { slot ->
                val formatted = formatter.formatTableTimeNoSuffix(day.timeFor(slot), slot, timeFormat)
                Text(
                    text = formatted,
                    style = if (isCompact) SalahSlMonoStyles.CompactTableCell else SalahSlMonoStyles.TableCell,
                    fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        isToday && slot != PrayerSlot.SUNRISE -> colors.accent
                        slot == PrayerSlot.SUNRISE -> colors.mutedForeground.copy(alpha = 0.75f)
                        isFriday -> colors.foreground
                        else -> colors.foreground.copy(alpha = 0.92f)
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f),
                )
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
            shape = RoundedCornerShape(16.dp),
            color = colors.card,
            border = BorderStroke(0.75.dp, colors.border),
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
                    text = "No cached data for ${formatter.formatMonthYear(year, month)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.foreground,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = errorMessage ?: "Sync online to view this month.",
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
                        shape = RoundedCornerShape(10.dp),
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
                        shape = RoundedCornerShape(10.dp),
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
