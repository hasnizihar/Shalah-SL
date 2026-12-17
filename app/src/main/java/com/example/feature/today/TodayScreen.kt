package com.example.feature.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Brightness4
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.common.PrayerFormatter
import com.example.core.designsystem.SalahSlMonoStyles
import com.example.core.designsystem.SalahSlTheme
import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.DerivedPrayerSlotState
import com.example.domain.model.GpsFailure
import com.example.domain.model.NextPrayerStatus
import com.example.domain.model.PrayerLogStatus
import com.example.domain.model.PrayerSlot
import com.example.domain.model.PrayerWindowProgress
import com.example.domain.model.TimeFormat
import com.example.domain.usecase.PrayerStreakSummary
import com.example.domain.usecase.TrackerAnalyticsEngine
import com.example.feature.TodayUiState
import com.example.feature.common.PrayerStatusBottomSheet
import kotlinx.coroutines.delay

@Composable
fun TodayScreen(
    state: TodayUiState,
    formatter: PrayerFormatter,
    timeEngine: ColomboTimeEngine,
    onOpenLocationPicker: () -> Unit,
    onRequestGpsDetect: () -> Unit,
    onDismissGpsFailure: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onToggleTimeFormat: (TimeFormat) -> Unit = {},
    onCopyDayTimes: (String) -> Unit,
    onShareDayTimes: (String) -> Unit,
    onShareDayCard: ((DailyPrayerTimes) -> Unit)? = null,
    onRetrySync: () -> Unit,
    onBrowseMonthlyArchive: () -> Unit,
    onSetPrayerLogStatus: (PrayerSlot, PrayerLogStatus?) -> Unit = { _, _ -> },
    onOpenTrackerTab: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val haptics = LocalHapticFeedback.current
    var justCopied by remember { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(2_000L)
            justCopied = false
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        val horizontalPadding = if (maxWidth >= 600.dp) 24.dp else 16.dp
        val sectionGap = if (maxWidth >= 600.dp) 18.dp else 14.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(sectionGap),
        ) {
            // 1. Streamlined Editorial Header + Merged Location/GPS Pill
            TodayHeaderSection(
                state = state,
                formatter = formatter,
                onOpenLocationPicker = onOpenLocationPicker,
                onRequestGpsDetect = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRequestGpsDetect()
                },
                onRetrySync = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRetrySync()
                },
            )

            // 2. Contextual GPS Failure Notice (only when triggered)
            AnimatedVisibility(
                visible = state.gpsFailure != null,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(150)),
            ) {
                state.gpsFailure?.let { failure ->
                    GpsFailureNoticeBanner(
                        failure = failure,
                        onChooseRegion = onOpenLocationPicker,
                        onRetryGps = onRequestGpsDetect,
                        onOpenAppSettings = onOpenAppSettings,
                        onOpenLocationSettings = onOpenLocationSettings,
                        onDismiss = onDismissGpsFailure,
                    )
                }
            }

            // 3. Elevated Hero Countdown Card + Utility Row + Unified 6-Prayer Container
            if (state.todaySchedule != null) {
                NextPrayerHeroBanner(
                    nextPrayer = state.nextPrayer,
                    progress = state.prayerProgress,
                    timeFormat = state.userPrefs.timeFormat,
                    formatter = formatter,
                    isTodayAllPrayed = state.streakSummary.isTodayAllPrayed,
                    onBrowseMonthlyArchive = onBrowseMonthlyArchive,
                )

                QuickActionStrip(
                    justCopied = justCopied,
                    onCopy = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val text = formatter.formatDailyPrayerTimesText(
                            locationName = state.userPrefs.displayLocationName,
                            districtBadge = state.userPrefs.resolutionBadge,
                            schedule = state.todaySchedule,
                            format = state.userPrefs.timeFormat,
                        )
                        onCopyDayTimes(text)
                        justCopied = true
                    },
                    onShare = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (onShareDayCard != null) {
                            onShareDayCard(state.todaySchedule)
                        } else {
                            val text = formatter.formatDailyPrayerTimesText(
                                locationName = state.userPrefs.displayLocationName,
                                districtBadge = state.userPrefs.resolutionBadge,
                                schedule = state.todaySchedule,
                                format = state.userPrefs.timeFormat,
                            )
                            onShareDayTimes(text)
                        }
                    },
                )

                TodayTrackerSummaryStrip(
                    streakSummary = state.streakSummary,
                    onOpenTracker = onOpenTrackerTab,
                )

                UnifiedPrayerScheduleCard(
                    schedule = state.todaySchedule,
                    nextPrayer = state.nextPrayer,
                    currentPrayer = state.currentPrayer,
                    nowColombo = state.nowColombo,
                    timeFormat = state.userPrefs.timeFormat,
                    timeEngine = timeEngine,
                    formatter = formatter,
                    slotStates = state.todaySlotStates,
                    allowedStatusesBySlot = state.todayAllowedStatuses,
                    onSelectStatus = { slot, status ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSetPrayerLogStatus(slot, status)
                    },
                )
            } else if (state.isSyncing) {
                LoadingScheduleSkeleton()
            } else {
                MissingScheduleCard(
                    isDataNotAvailable = state.isDataNotAvailable,
                    errorMessage = state.scheduleError,
                    onRetry = onRetrySync,
                    onBrowseMonthly = onBrowseMonthlyArchive,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "ACJU",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedForeground.copy(alpha = 0.45f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayHeaderSection(
    state: TodayUiState,
    formatter: PrayerFormatter,
    onOpenLocationPicker: () -> Unit,
    onRequestGpsDetect: () -> Unit,
    onRetrySync: () -> Unit,
) {
    val colors = SalahSlTheme.colors

    val syncAge = state.currentMonthMeta?.lastSyncedAt?.let { formatter.formatRelativeSyncAge(it) }
    val metadataLine = buildList {
        add(formatter.formatEditorialDate(state.todayDate))
        when {
            state.isOfflineCachedMode && !syncAge.isNullOrBlank() -> add("Cached · $syncAge")
            state.isOfflineCachedMode -> add("Offline")
            !syncAge.isNullOrBlank() -> add("Synced $syncAge")
        }
    }.joinToString(" · ")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Editorial Title + Live SLT Clock + Refresh Action
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.foreground,
                    maxLines = 1,
                )

                // Single subtle metadata line (Gregorian · Synced)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.testTag("sync_freshness_indicator"),
                ) {
                    if (state.isOfflineCachedMode) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = colors.warningText,
                            modifier = Modifier.size(12.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(colors.accentSolid, CircleShape),
                        )
                    }
                    Text(
                        text = metadataLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.isOfflineCachedMode) colors.warningText else colors.mutedForeground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = onRetrySync,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("refresh_today_button"),
            ) {
                if (state.isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_today_schedule),
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Merged Location Picker Pill with Integrated GPS Target Button on Right Edge
        MergedLocationPill(
            locationName = state.userPrefs.displayLocationName,
            isGpsResolved = state.userPrefs.isGpsResolved,
            isGpsDetecting = state.isGpsDetecting,
            onOpenPicker = onOpenLocationPicker,
            onRequestGps = onRequestGpsDetect,
        )
    }
}

@Composable
private fun MergedLocationPill(
    locationName: String,
    isGpsResolved: Boolean,
    isGpsDetecting: Boolean,
    onOpenPicker: () -> Unit,
    onRequestGps: () -> Unit,
) {
    val colors = SalahSlTheme.colors
    val shape = RoundedCornerShape(14.dp)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = colors.card,
        border = BorderStroke(0.75.dp, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Main clickable region selector area
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(onClick = onOpenPicker)
                    .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)
                    .testTag("location_selector_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = locationName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isGpsResolved) {
                            Box(
                                modifier = Modifier
                                    .background(colors.accentFill, CircleShape)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.label_gps_resolved),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.cd_change_acju_region),
                    tint = colors.mutedForeground,
                    modifier = Modifier.size(18.dp),
                )
            }

            // Subtle inset hairline divider
            VerticalDivider(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .fillMaxHeight(),
                thickness = 1.dp,
                color = colors.border,
            )

            // Integrated GPS target action on the right edge of the pill
            Box(
                modifier = Modifier
                    .width(52.dp)
                    .fillMaxHeight()
                    .clickable(enabled = !isGpsDetecting, onClick = onRequestGps)
                    .testTag("gps_detect_button"),
                contentAlignment = Alignment.Center,
            ) {
                if (isGpsDetecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.MyLocation,
                        contentDescription = stringResource(R.string.action_use_gps),
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GpsFailureNoticeBanner(
    failure: GpsFailure,
    onChooseRegion: () -> Unit,
    onRetryGps: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = SalahSlTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gps_failure_banner"),
        shape = RoundedCornerShape(14.dp),
        color = colors.warningFill,
        border = BorderStroke(1.dp, colors.warningBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = colors.warningText,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = failure.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.warningText,
                        )
                        Text(
                            text = failure.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.foreground.copy(alpha = 0.85f),
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_dismiss),
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = onChooseRegion,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_choose_region),
                        color = colors.warningText,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                when (failure) {
                    GpsFailure.PermissionDenied -> {
                        TextButton(
                            onClick = onOpenAppSettings,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_open_settings),
                                color = colors.foreground,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    GpsFailure.LocationServicesDisabled -> {
                        TextButton(
                            onClick = onOpenLocationSettings,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_location_settings),
                                color = colors.foreground,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    GpsFailure.LocationUnavailable,
                    GpsFailure.NetworkUnavailable,
                    is GpsFailure.ServiceError,
                    -> {
                        TextButton(
                            onClick = onRetryGps,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_retry),
                                color = colors.foreground,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    GpsFailure.OutsideSriLanka, GpsFailure.AcjuZoneUnresolved -> Unit
                }
            }
        }
    }
}

@Composable
private fun NextPrayerHeroBanner(
    nextPrayer: NextPrayerStatus?,
    progress: PrayerWindowProgress?,
    timeFormat: TimeFormat,
    formatter: PrayerFormatter,
    isTodayAllPrayed: Boolean,
    onBrowseMonthlyArchive: () -> Unit,
) {
    val colors = SalahSlTheme.colors
    val fontScale = LocalDensity.current.fontScale
    val infiniteTransition = rememberInfiniteTransition(label = "live_dot")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dot_alpha",
    )

    val glowColor = colors.accentSolid.copy(alpha = if (colors.isDark) 0.18f else 0.12f)
    val animatedProgress by animateFloatAsState(
        targetValue = progress?.progress ?: 0f,
        animationSpec = tween(durationMillis = 500),
        label = "prayer_window_progress",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("next_prayer_hero_card"),
        shape = RoundedCornerShape(18.dp),
        color = colors.accentFill,
        border = BorderStroke(1.dp, colors.accentBorder),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    // Soft top-right radial emerald ambient glow behind the countdown
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor, Color.Transparent),
                            center = Offset(size.width * 0.88f, size.height * 0.14f),
                            radius = size.width * 0.65f,
                        ),
                    )
                }
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            val stackCountdown = maxWidth < 280.dp || fontScale > 1.25f

            when (nextPrayer) {
                is NextPrayerStatus.UpcomingToday -> {
                    HeroCountdownContent(
                        dotAlpha = dotAlpha,
                        caption = stringResource(R.string.hero_next_salah),
                        prayerName = nextPrayer.slot.label,
                        formattedTime = formatter.formatTime(nextPrayer.rawTime, timeFormat),
                        countdown = formatter.formatCountdown(nextPrayer.remainingSeconds),
                        progress = progress,
                        animatedProgress = animatedProgress,
                        stackVertically = stackCountdown,
                    )
                }

                is NextPrayerStatus.TomorrowFajr -> {
                    HeroCountdownContent(
                        dotAlpha = dotAlpha,
                        caption = stringResource(
                            R.string.hero_tomorrow_fajr_caption,
                            formatter.formatShortDate(nextPrayer.tomorrowDate).uppercase(),
                        ),
                        prayerName = PrayerSlot.FAJR.label,
                        formattedTime = formatter.formatTime(nextPrayer.rawFajrTime, timeFormat),
                        countdown = formatter.formatCountdown(nextPrayer.remainingSeconds),
                        progress = progress,
                        animatedProgress = animatedProgress,
                        stackVertically = stackCountdown,
                    )
                }

                is NextPrayerStatus.TomorrowUnavailable -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isTodayAllPrayed) {
                                stringResource(R.string.label_post_isha_header)
                            } else {
                                stringResource(R.string.hero_tomorrow_unavailable_header)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.accent,
                        )
                        Text(
                            text = stringResource(
                                R.string.hero_tomorrow_unavailable_body,
                                formatter.formatShortDate(nextPrayer.tomorrowDate),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.mutedForeground,
                        )
                        OutlinedButton(
                            onClick = onBrowseMonthlyArchive,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.accentBorder),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_browse_monthly_archive),
                                color = colors.foreground,
                            )
                        }
                    }
                }

                null -> Unit
            }
        }
    }
}

@Composable
private fun HeroCountdownContent(
    dotAlpha: Float,
    caption: String,
    prayerName: String,
    formattedTime: String,
    countdown: String,
    progress: PrayerWindowProgress?,
    animatedProgress: Float,
    stackVertically: Boolean,
) {
    val colors = SalahSlTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(dotAlpha)
                    .background(colors.indicatorDot, CircleShape),
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (stackVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = prayerName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.foreground,
                    )
                    Text(
                        text = formattedTime,
                        style = SalahSlMonoStyles.CardTime,
                        color = colors.accent,
                    )
                }
                Text(
                    text = countdown,
                    style = SalahSlMonoStyles.HeroCountdown,
                    color = colors.foreground,
                    modifier = Modifier.testTag("hero_countdown_text"),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = prayerName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formattedTime,
                        style = SalahSlMonoStyles.CardTime,
                        color = colors.accent,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                // Single focal countdown metric — no redundant "in 4h 53m" caption above
                Text(
                    text = countdown,
                    style = SalahSlMonoStyles.HeroCountdown,
                    color = colors.foreground,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("hero_countdown_text"),
                )
            }
        }

        // Slim elapsed-window progress bar
        if (progress != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(
                        if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.accentSolid.copy(alpha = 0.16f),
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress.coerceIn(0.03f, 1f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(colors.accentSolid),
                )
            }
        }
    }
}

@Composable
private fun QuickActionStrip(
    justCopied: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    val colors = SalahSlTheme.colors
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackButtons = maxWidth < 280.dp || fontScale > 1.35f

        val copyButton: @Composable (Modifier) -> Unit = { m ->
            Surface(
                modifier = m
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onCopy)
                    .testTag("copy_times_button"),
                shape = RoundedCornerShape(12.dp),
                color = if (justCopied) colors.accentFill else colors.secondary,
                border = if (justCopied) BorderStroke(1.dp, colors.accentBorder) else null,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (justCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        tint = if (justCopied) colors.accent else colors.foreground,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = if (justCopied) stringResource(R.string.action_copied) else stringResource(R.string.action_copy_times),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (justCopied) colors.accent else colors.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        val shareButton: @Composable (Modifier) -> Unit = { m ->
            Surface(
                modifier = m
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onShare)
                    .testTag("share_times_button"),
                shape = RoundedCornerShape(12.dp),
                color = colors.secondary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = stringResource(R.string.action_share_card),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (stackButtons) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                copyButton(Modifier.fillMaxWidth())
                shareButton(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                copyButton(Modifier.weight(1f))
                shareButton(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayTrackerSummaryStrip(
    streakSummary: PrayerStreakSummary,
    onOpenTracker: () -> Unit,
) {
    val colors = SalahSlTheme.colors
    val obligatoryTotal = PrayerSlot.obligatoryEntries.size
    val headlineText = if (streakSummary.isTodayAllPrayed) {
        stringResource(R.string.today_tracker_summary_all_prayed, streakSummary.todayPrayedCount, obligatoryTotal)
    } else {
        stringResource(R.string.today_tracker_summary_progress, streakSummary.todayPrayedCount, obligatoryTotal)
    }
    val subtitleText: String? = when {
        streakSummary.isTodayAllRecorded && streakSummary.todayHasExplicitMissed ->
            stringResource(R.string.today_tracker_all_recorded_with_missed, obligatoryTotal)
        streakSummary.todayHasExplicitMissed -> stringResource(R.string.today_tracker_missed_hint)
        else -> null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenTracker)
            .testTag("today_tracker_summary_card"),
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        border = BorderStroke(0.75.dp, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .background(colors.accentFill, CircleShape)
                        .border(0.75.dp, colors.accentBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalFireDepartment,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = headlineText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (streakSummary.isTodayAllPrayed) colors.accent else colors.foreground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        if (streakSummary.currentStreakDays > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .background(colors.accentFill, CircleShape)
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.today_tracker_streak_badge,
                                        streakSummary.currentStreakDays,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                    if (subtitleText != null) {
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.mutedForeground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(start = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.tracker_open_reports),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.cd_open_my_salah),
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun UnifiedPrayerScheduleCard(
    schedule: DailyPrayerTimes,
    nextPrayer: NextPrayerStatus?,
    currentPrayer: PrayerSlot?,
    nowColombo: java.time.ZonedDateTime,
    timeFormat: TimeFormat,
    timeEngine: ColomboTimeEngine,
    formatter: PrayerFormatter,
    slotStates: Map<PrayerSlot, DerivedPrayerSlotState>,
    allowedStatusesBySlot: Map<PrayerSlot, Set<PrayerLogStatus>>,
    onSelectStatus: (PrayerSlot, PrayerLogStatus?) -> Unit,
) {
    val colors = SalahSlTheme.colors
    val activeSlot = (nextPrayer as? NextPrayerStatus.UpcomingToday)?.slot
    val slots = PrayerSlot.entries
    var sheetSlot by remember(schedule.date) { mutableStateOf<PrayerSlot?>(null) }
    val analyticsFallback = remember(timeEngine) { TrackerAnalyticsEngine(timeEngine) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("unified_prayer_list_card"),
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(0.75.dp, colors.border),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            slots.forEachIndexed { index, slot ->
                val isNext = slot == activeSlot
                val isCurrent = slot == currentPrayer && !isNext
                val isPassed = timeEngine.isSlotPassed(schedule, slot, nowColombo)
                val formattedTime = formatter.formatTime(schedule.timeFor(slot), timeFormat)
                val derivedState = if (slot.isObligatory) {
                    slotStates[slot] ?: if (isPassed) DerivedPrayerSlotState.UNLOGGED else DerivedPrayerSlotState.UPCOMING
                } else {
                    null
                }
                val allowedStatuses = if (slot.isObligatory) {
                    allowedStatusesBySlot[slot] ?: if (derivedState != DerivedPrayerSlotState.UPCOMING) {
                        analyticsFallback.allowedStatusesForSlot(
                            targetDate = schedule.localDateOrNull() ?: nowColombo.toLocalDate(),
                            slot = slot,
                            scheduleForDate = schedule,
                            nowColombo = nowColombo,
                        )
                    } else {
                        emptySet()
                    }
                } else {
                    emptySet()
                }
                val isLogged = derivedState == DerivedPrayerSlotState.ON_TIME ||
                    derivedState == DerivedPrayerSlotState.LATE ||
                    derivedState == DerivedPrayerSlotState.MISSED
                val canLog = derivedState != null &&
                    derivedState != DerivedPrayerSlotState.UPCOMING &&
                    (allowedStatuses.isNotEmpty() || isLogged)
                val isSheetOpen = canLog && sheetSlot == slot

                UnifiedPrayerRow(
                    slot = slot,
                    formattedTime = formattedTime,
                    isNext = isNext,
                    isCurrent = isCurrent,
                    isPassed = isPassed,
                    derivedState = derivedState,
                    canLog = canLog,
                    isSheetOpen = isSheetOpen,
                    onOpenPicker = {
                        if (canLog) {
                            sheetSlot = slot
                        }
                    },
                )

                if (index < slots.lastIndex) {
                    val nextIsHighlighted = slots[index + 1] == activeSlot
                    if (!isNext && !nextIsHighlighted) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.75.dp,
                            color = colors.border,
                        )
                    }
                }
            }
        }
    }

    sheetSlot?.let { activeSheetSlot ->
        val isPassed = timeEngine.isSlotPassed(schedule, activeSheetSlot, nowColombo)
        val sheetDerivedState = slotStates[activeSheetSlot]
            ?: if (isPassed) DerivedPrayerSlotState.UNLOGGED else DerivedPrayerSlotState.UPCOMING
        val sheetAllowed = allowedStatusesBySlot[activeSheetSlot]
            ?: if (sheetDerivedState != DerivedPrayerSlotState.UPCOMING) {
                analyticsFallback.allowedStatusesForSlot(
                    targetDate = schedule.localDateOrNull() ?: nowColombo.toLocalDate(),
                    slot = activeSheetSlot,
                    scheduleForDate = schedule,
                    nowColombo = nowColombo,
                )
            } else {
                emptySet()
            }
        val sheetLogged = sheetDerivedState == DerivedPrayerSlotState.ON_TIME ||
            sheetDerivedState == DerivedPrayerSlotState.LATE ||
            sheetDerivedState == DerivedPrayerSlotState.MISSED
        val sheetTime = formatter.formatTime(schedule.timeFor(activeSheetSlot), timeFormat)
        val sheetDate = schedule.localDateOrNull()?.let { formatter.formatEditorialDate(it) }

        PrayerStatusBottomSheet(
            slot = activeSheetSlot,
            formattedTime = sheetTime,
            dateLabel = sheetDate,
            currentState = sheetDerivedState,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedPrayerRow(
    slot: PrayerSlot,
    formattedTime: String,
    isNext: Boolean,
    isCurrent: Boolean,
    isPassed: Boolean,
    derivedState: DerivedPrayerSlotState?,
    canLog: Boolean,
    isSheetOpen: Boolean,
    onOpenPicker: () -> Unit,
) {
    val colors = SalahSlTheme.colors
    val isSunrise = slot == PrayerSlot.SUNRISE
    val isLogged = derivedState == DerivedPrayerSlotState.ON_TIME ||
        derivedState == DerivedPrayerSlotState.LATE ||
        derivedState == DerivedPrayerSlotState.MISSED
    val rowAlpha = if (isPassed && !isNext && !isCurrent && !isLogged && !isSheetOpen) 0.62f else 1f

    val rowBg = when {
        isNext -> colors.accentFill
        isCurrent -> colors.accentFill.copy(alpha = 0.35f)
        isSunrise -> colors.sunriseSurface
        isSheetOpen -> colors.secondary.copy(alpha = 0.55f)
        else -> Color.Transparent
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .then(
                if (canLog) {
                    Modifier.clickable(onClick = onOpenPicker)
                } else {
                    Modifier
                },
            )
            .testTag("prayer_card_${slot.key}"),
    ) {
        val barColor = when {
            isNext -> colors.accentSolid
            isCurrent -> colors.accentSolid.copy(alpha = 0.45f)
            else -> Color.Transparent
        }
        val barWidthDp = if (isNext) 3.dp else 2.dp

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (isNext || isCurrent) {
                        drawRect(
                            color = barColor,
                            topLeft = Offset.Zero,
                            size = Size(barWidthDp.toPx(), size.height),
                        )
                    }
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = buildString {
                        append("${slot.label} at $formattedTime")
                        when {
                            isNext -> append(", next Salah")
                            isCurrent -> append(", current prayer window")
                            isSunrise -> append(", Shuruq, Fajr ends")
                            isPassed -> append(", passed")
                        }
                        when (derivedState) {
                            DerivedPrayerSlotState.ON_TIME -> append(", marked On Time (Jamath)")
                            DerivedPrayerSlotState.LATE -> append(", marked Late (Qaza)")
                            DerivedPrayerSlotState.MISSED -> append(", marked Missed")
                            DerivedPrayerSlotState.UNLOGGED -> append(", unmarked, tap to mark")
                            DerivedPrayerSlotState.UPCOMING -> append(", upcoming")
                            null -> Unit
                        }
                    }
                },
        ) {
            val stackStatusBelowTime = maxWidth < 330.dp || LocalDensity.current.fontScale > 1.25f

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                        .alpha(rowAlpha)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = iconForSlot(slot),
                            contentDescription = null,
                            tint = when {
                                isNext -> colors.accent
                                isCurrent -> colors.accent.copy(alpha = 0.85f)
                                else -> colors.mutedForeground
                            },
                            modifier = Modifier.size(18.dp),
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = slot.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = when {
                                        isNext -> FontWeight.SemiBold
                                        isCurrent -> FontWeight.SemiBold
                                        else -> FontWeight.Medium
                                    },
                                    color = if (isSunrise && !isNext) colors.mutedForeground else colors.foreground,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                )
                                if (isNext) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterVertically)
                                            .background(colors.accentSolid.copy(alpha = 0.18f), CircleShape)
                                            .border(0.75.dp, colors.accentBorder, CircleShape)
                                            .padding(horizontal = 7.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.label_next_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accent,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                } else if (isCurrent) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterVertically)
                                            .background(colors.secondary, CircleShape)
                                            .border(0.75.dp, colors.accentBorder.copy(alpha = 0.7f), CircleShape)
                                            .padding(horizontal = 7.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.label_now_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accent,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                            if (isSunrise) {
                                Text(
                                    text = stringResource(R.string.label_sunrise_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.mutedForeground.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (stackStatusBelowTime && derivedState != null) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = formattedTime,
                                style = SalahSlMonoStyles.CardTime,
                                fontWeight = if (isNext || isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    isNext -> colors.accent
                                    isCurrent -> colors.foreground
                                    isSunrise -> colors.mutedForeground
                                    else -> colors.foreground
                                },
                                maxLines = 1,
                                softWrap = false,
                            )
                            DerivedSlotBadge(
                                state = derivedState,
                                isExpanded = isSheetOpen,
                                modifier = Modifier.testTag("prayer_log_chip_${slot.key}"),
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (derivedState != null) {
                                DerivedSlotBadge(
                                    state = derivedState,
                                    isExpanded = isSheetOpen,
                                    modifier = Modifier.testTag("prayer_log_chip_${slot.key}"),
                                )
                            }
                            Text(
                                text = formattedTime,
                                style = SalahSlMonoStyles.CardTime,
                                fontWeight = if (isNext || isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    isNext -> colors.accent
                                    isCurrent -> colors.foreground
                                    isSunrise -> colors.mutedForeground
                                    else -> colors.foreground
                                },
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
    }
}

@Composable
private fun DerivedSlotBadge(
    state: DerivedPrayerSlotState,
    isExpanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val (label, bg, fg, borderColor) = when (state) {
        DerivedPrayerSlotState.UPCOMING -> Quad(
            stringResource(R.string.tracker_status_upcoming),
            Color.Transparent,
            colors.mutedForeground.copy(alpha = 0.65f),
            colors.border.copy(alpha = 0.5f),
        )
        DerivedPrayerSlotState.UNLOGGED -> Quad(
            stringResource(R.string.tracker_status_log),
            if (isExpanded) colors.accentFill else colors.secondary,
            if (isExpanded) colors.accent else colors.foreground,
            if (isExpanded) colors.accentBorder else colors.border,
        )
        DerivedPrayerSlotState.ON_TIME -> Quad(
            stringResource(R.string.tracker_status_on_time_badge),
            colors.accentFill,
            colors.accent,
            colors.accentBorder,
        )
        DerivedPrayerSlotState.LATE -> Quad(
            stringResource(R.string.tracker_status_late_short),
            colors.warningFill,
            colors.warningText,
            colors.warningBorder,
        )
        DerivedPrayerSlotState.MISSED -> Quad(
            stringResource(R.string.tracker_status_missed),
            colors.error.copy(alpha = 0.14f),
            colors.error,
            colors.error.copy(alpha = 0.4f),
        )
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(0.75.dp, borderColor, CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun iconForSlot(slot: PrayerSlot): ImageVector = when (slot) {
    PrayerSlot.FAJR -> Icons.Outlined.NightsStay
    PrayerSlot.SUNRISE -> Icons.Outlined.WbTwilight
    PrayerSlot.DHUHR -> Icons.Outlined.WbSunny
    PrayerSlot.ASR -> Icons.Outlined.LightMode
    PrayerSlot.MAGHRIB -> Icons.Outlined.Brightness4
    PrayerSlot.ISHA -> Icons.Outlined.DarkMode
}

@Composable
private fun LoadingScheduleSkeleton() {
    val colors = SalahSlTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp),
            shape = RoundedCornerShape(18.dp),
            color = colors.accentFill.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, colors.accentBorder),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent,
                    )
                    Text(
                        text = stringResource(R.string.today_schedule_fetching),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedForeground,
                    )
                }
            }
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp),
            shape = RoundedCornerShape(18.dp),
            color = colors.card,
        ) {}
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MissingScheduleCard(
    isDataNotAvailable: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
    onBrowseMonthly: () -> Unit,
) {
    val colors = SalahSlTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("missing_schedule_card"),
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(0.75.dp, colors.border),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CalendarMonth,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = stringResource(R.string.today_schedule_unavailable_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.foreground,
            )
            Text(
                text = errorMessage ?: stringResource(R.string.today_schedule_unavailable_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedForeground,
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
                    Text(stringResource(R.string.action_retry))
                }
                OutlinedButton(
                    onClick = onBrowseMonthly,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_browse_monthly_archive),
                        color = colors.foreground,
                    )
                }
            }
        }
    }
}
