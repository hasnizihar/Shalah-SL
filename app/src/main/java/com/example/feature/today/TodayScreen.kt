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
import androidx.compose.material.icons.outlined.Brightness4
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Refresh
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
import com.example.domain.model.GpsFailure
import com.example.domain.model.NextPrayerStatus
import com.example.domain.model.PrayerSlot
import com.example.domain.model.PrayerWindowProgress
import com.example.domain.model.TimeFormat
import com.example.feature.TodayUiState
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
    onShareDayCard: ((DailyPrayerTimes, String?) -> Unit)? = null,
    onRetrySync: () -> Unit,
    onBrowseMonthlyArchive: () -> Unit,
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

    val hijriLabel = remember(state.todayDate, state.userPrefs.showHijriDate, state.userPrefs.hijriOffsetDays) {
        if (state.userPrefs.showHijriDate) {
            formatter.formatHijriDate(
                date = state.todayDate,
                offsetDays = state.userPrefs.hijriOffsetDays,
                includeYear = false,
            ).takeIf { it.isNotBlank() }
        } else {
            null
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
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(sectionGap),
        ) {
            // 1. Streamlined Editorial Header + Merged Location/GPS Pill
            TodayHeaderSection(
                state = state,
                hijriLabel = hijriLabel,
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
                            hijriDateLabel = hijriLabel,
                        )
                        onCopyDayTimes(text)
                        justCopied = true
                    },
                    onShare = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (onShareDayCard != null) {
                            onShareDayCard(state.todaySchedule, hijriLabel)
                        } else {
                            val text = formatter.formatDailyPrayerTimesText(
                                locationName = state.userPrefs.displayLocationName,
                                districtBadge = state.userPrefs.resolutionBadge,
                                schedule = state.todaySchedule,
                                format = state.userPrefs.timeFormat,
                                hijriDateLabel = hijriLabel,
                            )
                            onShareDayTimes(text)
                        }
                    },
                )

                UnifiedPrayerScheduleCard(
                    schedule = state.todaySchedule,
                    nextPrayer = state.nextPrayer,
                    currentPrayer = state.currentPrayer,
                    nowColombo = state.nowColombo,
                    timeFormat = state.userPrefs.timeFormat,
                    timeEngine = timeEngine,
                    formatter = formatter,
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

@Composable
private fun TodayHeaderSection(
    state: TodayUiState,
    hijriLabel: String?,
    formatter: PrayerFormatter,
    onOpenLocationPicker: () -> Unit,
    onRequestGpsDetect: () -> Unit,
    onRetrySync: () -> Unit,
) {
    val colors = SalahSlTheme.colors

    val syncAge = state.currentMonthMeta?.lastSyncedAt?.let { formatter.formatRelativeSyncAge(it) }
    val metadataLine = buildList {
        add(formatter.formatEditorialDate(state.todayDate))
        if (!hijriLabel.isNullOrBlank()) add(hijriLabel)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.foreground,
                        maxLines = 1,
                    )
                    // Subtle live tabular clock inline beside title
                    Box(
                        modifier = Modifier
                            .background(colors.secondary, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "${formatter.formatLiveClock(state.nowColombo, state.userPrefs.timeFormat)} SLT",
                            style = SalahSlMonoStyles.LiveClock,
                            color = colors.mutedForeground,
                            maxLines = 1,
                            modifier = Modifier.testTag("live_colombo_clock"),
                        )
                    }
                }

                // Single subtle metadata line (Gregorian · Hijri · Synced)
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
                    .size(44.dp)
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
                        contentDescription = "Refresh today's schedule",
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Merged Location Picker Pill with Integrated GPS Target Button on Right Edge
        MergedLocationPill(
            locationName = state.userPrefs.displayLocationName,
            resolutionBadge = state.userPrefs.resolutionBadge,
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
    resolutionBadge: String?,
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
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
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
                                    )
                                }
                            }
                        }
                        resolutionBadge?.let { badge ->
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mutedForeground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "Change ACJU region",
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
                    modifier = Modifier.size(36.dp),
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
                    modifier = Modifier.heightIn(min = 42.dp),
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
                            modifier = Modifier.heightIn(min = 42.dp),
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
                            modifier = Modifier.heightIn(min = 42.dp),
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
                            modifier = Modifier.heightIn(min = 42.dp),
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
            val stackCountdown = maxWidth < 310.dp || fontScale > 1.25f

            when (nextPrayer) {
                is NextPrayerStatus.UpcomingToday -> {
                    HeroCountdownContent(
                        dotAlpha = dotAlpha,
                        caption = "NEXT PRAYER",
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
                        caption = "TOMORROW · ${formatter.formatShortDate(nextPrayer.tomorrowDate).uppercase()}",
                        prayerName = "Fajr",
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
                            text = stringResource(R.string.label_post_isha_header),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.accent,
                        )
                        Text(
                            text = "Tomorrow's (${formatter.formatShortDate(nextPrayer.tomorrowDate)}) Fajr schedule is not cached or published yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.mutedForeground,
                        )
                        OutlinedButton(
                            onClick = onBrowseMonthlyArchive,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.accentBorder),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Text(
                                text = "Browse monthly archive",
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
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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

                // Single focal countdown metric — no redundant "in 4h 53m" caption above
                Text(
                    text = countdown,
                    style = SalahSlMonoStyles.HeroCountdown,
                    color = colors.foreground,
                    modifier = Modifier.testTag("hero_countdown_text"),
                )
            }
        }

        // Slim elapsed-window progress bar
        if (progress != null) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = progress.previousLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedForeground.copy(alpha = 0.75f),
                    )
                    Text(
                        text = progress.nextLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                    )
                }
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

    // Two clean, balanced tonal actions (12h/24h toggle lives cleanly in Settings)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 46.dp)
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
                    text = if (justCopied) stringResource(R.string.action_copied) else "Copy Schedule",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (justCopied) colors.accent else colors.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 46.dp)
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
                    text = "Share Card",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
) {
    val colors = SalahSlTheme.colors
    val activeSlot = (nextPrayer as? NextPrayerStatus.UpcomingToday)?.slot
    val slots = PrayerSlot.entries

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

                UnifiedPrayerRow(
                    slot = slot,
                    formattedTime = formattedTime,
                    isNext = isNext,
                    isCurrent = isCurrent,
                    isPassed = isPassed,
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
}

@Composable
private fun UnifiedPrayerRow(
    slot: PrayerSlot,
    formattedTime: String,
    isNext: Boolean,
    isCurrent: Boolean,
    isPassed: Boolean,
) {
    val colors = SalahSlTheme.colors
    val isSunrise = slot == PrayerSlot.SUNRISE
    val rowAlpha = if (isPassed && !isNext && !isCurrent) 0.48f else 1f

    val rowBg = when {
        isNext -> colors.accentFill
        isCurrent -> colors.accentFill.copy(alpha = 0.35f)
        isSunrise -> colors.sunriseSurface
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .height(IntrinsicSize.Min)
            .semantics(mergeDescendants = true) {
                contentDescription = buildString {
                    append("${slot.label} at $formattedTime")
                    when {
                        isNext -> append(", upcoming next prayer")
                        isCurrent -> append(", current prayer time")
                        isSunrise -> append(", sunrise, Fajr ends")
                        isPassed -> append(", passed")
                    }
                }
            }
            .testTag("prayer_card_${slot.key}"),
    ) {
        // Left accent bar: full 3dp on upcoming next prayer, subtle 2dp on active prayer window
        if (isNext || isCurrent) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(if (isNext) 3.dp else 2.dp)
                    .fillMaxHeight()
                    .background(
                        if (isNext) colors.accentSolid else colors.accentSolid.copy(alpha = 0.45f),
                    ),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(rowAlpha)
                .padding(horizontal = 16.dp, vertical = 14.dp),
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

                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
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
                        )
                        if (isNext) {
                            Box(
                                modifier = Modifier
                                    .background(colors.accentSolid.copy(alpha = 0.18f), CircleShape)
                                    .border(0.75.dp, colors.accentBorder, CircleShape)
                                    .padding(horizontal = 7.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.label_next_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                    maxLines = 1,
                                )
                            }
                        } else if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .background(colors.secondary, CircleShape)
                                    .border(0.75.dp, colors.accentBorder.copy(alpha = 0.7f), CircleShape)
                                    .padding(horizontal = 7.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.label_now_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                    maxLines = 1,
                                )
                            }
                        } else if (isSunrise) {
                            Text(
                                text = stringResource(R.string.label_sunrise_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.mutedForeground.copy(alpha = 0.8f),
                                maxLines = 1,
                            )
                        } else if (isPassed) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(colors.accentSolid.copy(alpha = 0.7f), CircleShape),
                            )
                        }
                    }
                }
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
            )
        }
    }
}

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
                        text = "Fetching official ACJU timetable…",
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
                text = "Schedule unavailable",
                style = MaterialTheme.typography.titleLarge,
                color = colors.foreground,
            )
            Text(
                text = errorMessage ?: "Connect once to sync offline prayer times.",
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
                        text = "Browse monthly archive",
                        color = colors.foreground,
                    )
                }
            }
        }
    }
}
