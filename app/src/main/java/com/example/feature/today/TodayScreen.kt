package com.example.feature.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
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
import com.example.core.designsystem.dashedBorder
import com.example.core.time.ColomboTimeEngine
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.GpsFailure
import com.example.domain.model.NextPrayerStatus
import com.example.domain.model.PrayerSlot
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
    onToggleTimeFormat: (TimeFormat) -> Unit,
    onCopyDayTimes: (String) -> Unit,
    onShareDayTimes: (String) -> Unit,
    onRetrySync: () -> Unit,
    onBrowseMonthlyArchive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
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
        val sectionGap = if (maxWidth >= 600.dp) 20.dp else 14.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(sectionGap),
        ) {
            TodayHeaderSection(
                state = state,
                formatter = formatter,
                onOpenLocationPicker = onOpenLocationPicker,
                onRequestGpsDetect = onRequestGpsDetect,
                onRetrySync = onRetrySync,
            )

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

            if (state.todaySchedule != null) {
                NextPrayerHeroBanner(
                    nextPrayer = state.nextPrayer,
                    timeFormat = state.userPrefs.timeFormat,
                    formatter = formatter,
                    onBrowseMonthlyArchive = onBrowseMonthlyArchive,
                )

                QuickActionStrip(
                    timeFormat = state.userPrefs.timeFormat,
                    justCopied = justCopied,
                    onCopy = {
                        val text = formatter.formatDailyPrayerTimesText(
                            locationName = state.userPrefs.locationName,
                            districtBadge = state.userPrefs.resolutionBadge,
                            schedule = state.todaySchedule,
                            format = state.userPrefs.timeFormat,
                        )
                        onCopyDayTimes(text)
                        justCopied = true
                    },
                    onShare = {
                        val text = formatter.formatDailyPrayerTimesText(
                            locationName = state.userPrefs.locationName,
                            districtBadge = state.userPrefs.resolutionBadge,
                            schedule = state.todaySchedule,
                            format = state.userPrefs.timeFormat,
                        )
                        onShareDayTimes(text)
                    },
                    onToggleFormat = onToggleTimeFormat,
                )

                DailyPrayerCardsGrid(
                    schedule = state.todaySchedule,
                    nextPrayer = state.nextPrayer,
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

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Source: ${stringResource(R.string.label_attribution_source)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedForeground,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Responsive Title + Wrapping Date/SLT Clock Row + Refresh Action
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.today_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.foreground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = formatter.formatFullDate(state.todayDate),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedForeground,
                    )
                    Box(
                        modifier = Modifier
                            .background(colors.secondary, CircleShape)
                            .border(1.dp, colors.border, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "${formatter.formatLiveClock(state.nowColombo, state.userPrefs.timeFormat)} SLT",
                            style = SalahSlMonoStyles.LiveClock,
                            color = colors.foreground,
                            modifier = Modifier.testTag("live_colombo_clock"),
                        )
                    }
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
                        contentDescription = "Refresh today's schedule",
                        tint = colors.mutedForeground,
                    )
                }
            }
        }

        // Responsive Location Selector + GPS Trigger (Stacks cleanly on narrow mobile, inline on wider)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val containerWidth = maxWidth
            val isNarrowMobile = containerWidth < 380.dp

            if (isNarrowMobile) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LocationSelectorCard(
                        locationName = state.userPrefs.locationName,
                        resolutionBadge = state.userPrefs.resolutionBadge,
                        isGpsResolved = state.userPrefs.isGpsResolved,
                        onClick = onOpenLocationPicker,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    GpsFullWidthButton(
                        isDetecting = state.isGpsDetecting,
                        onClick = onRequestGpsDetect,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LocationSelectorCard(
                        locationName = state.userPrefs.locationName,
                        resolutionBadge = state.userPrefs.resolutionBadge,
                        isGpsResolved = state.userPrefs.isGpsResolved,
                        onClick = onOpenLocationPicker,
                        modifier = Modifier.weight(1f),
                    )
                    if (containerWidth >= 520.dp) {
                        GpsFullWidthButton(
                            isDetecting = state.isGpsDetecting,
                            onClick = onRequestGpsDetect,
                            modifier = Modifier.widthIn(min = 160.dp),
                        )
                    } else {
                        Surface(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !state.isGpsDetecting, onClick = onRequestGpsDetect)
                                .testTag("gps_detect_button"),
                            shape = RoundedCornerShape(10.dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.border),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (state.isGpsDetecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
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
            }
        }

        // Sync Freshness Indicator
        val syncText = when {
            state.isOfflineCachedMode && state.currentMonthMeta != null ->
                "Offline · Cached ${formatter.formatRelativeSyncAge(state.currentMonthMeta.lastSyncedAt)}"
            state.isOfflineCachedMode ->
                "Offline · Using cached schedule"
            state.currentMonthMeta != null ->
                "Synced ${formatter.formatRelativeSyncAge(state.currentMonthMeta.lastSyncedAt)}"
            else -> "Syncing ACJU schedule…"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sync_freshness_indicator"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (state.isOfflineCachedMode) Icons.Outlined.CloudOff else Icons.Outlined.CloudDone,
                contentDescription = null,
                tint = if (state.isOfflineCachedMode) colors.warningText else colors.accent,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = syncText,
                style = MaterialTheme.typography.labelSmall,
                color = if (state.isOfflineCachedMode) colors.warningText else colors.mutedForeground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LocationSelectorCard(
    locationName: String,
    resolutionBadge: String?,
    isGpsResolved: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("location_selector_button"),
        shape = RoundedCornerShape(10.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                            color = colors.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isGpsResolved) {
                            Box(
                                modifier = Modifier
                                    .background(colors.accentFill, CircleShape)
                                    .border(1.dp, colors.accentBorder, CircleShape)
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
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun GpsFullWidthButton(
    isDetecting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = !isDetecting, onClick = onClick)
            .testTag("gps_detect_button"),
        shape = RoundedCornerShape(10.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isDetecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.accent,
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.MyLocation,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isDetecting) "Detecting…" else stringResource(R.string.action_use_gps),
                style = MaterialTheme.typography.labelLarge,
                color = colors.foreground,
                maxLines = 1,
            )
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
        shape = RoundedCornerShape(12.dp),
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
                    GpsFailure.LocationUnavailable, GpsFailure.NetworkUnavailable -> {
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

    val heroGradient = Brush.linearGradient(
        colors = listOf(
            colors.accentFill.copy(alpha = 0.16f),
            colors.card,
        ),
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("next_prayer_hero_card"),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, colors.accentBorder),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroGradient)
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            val stackCountdown = maxWidth < 330.dp || fontScale > 1.25f

            when (nextPrayer) {
                is NextPrayerStatus.UpcomingToday -> {
                    HeroCountdownContent(
                        dotAlpha = dotAlpha,
                        caption = if (nextPrayer.slot == PrayerSlot.SUNRISE) {
                            "FAJR WINDOW ENDS AT SUNRISE"
                        } else {
                            "UPCOMING PRAYER"
                        },
                        prayerName = nextPrayer.slot.label,
                        formattedTime = formatter.formatTime(nextPrayer.rawTime, timeFormat),
                        remainingCaption = "in ${formatter.formatCountdownHuman(nextPrayer.remainingSeconds)}",
                        countdown = formatter.formatCountdown(nextPrayer.remainingSeconds),
                        stackVertically = stackCountdown,
                    )
                }

                is NextPrayerStatus.TomorrowFajr -> {
                    HeroCountdownContent(
                        dotAlpha = dotAlpha,
                        caption = "${stringResource(R.string.label_post_isha_header)} · Tomorrow (${formatter.formatShortDate(nextPrayer.tomorrowDate)})",
                        prayerName = "Fajr",
                        formattedTime = formatter.formatTime(nextPrayer.rawFajrTime, timeFormat),
                        remainingCaption = "Tomorrow in",
                        countdown = formatter.formatCountdown(nextPrayer.remainingSeconds),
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
                            shape = RoundedCornerShape(8.dp),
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
    remainingCaption: String,
    countdown: String,
    stackVertically: Boolean,
) {
    val colors = SalahSlTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(dotAlpha)
                    .background(colors.indicatorDot, CircleShape),
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = colors.accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (stackVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                HorizontalDivider(color = colors.accentBorder.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = remainingCaption,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.mutedForeground,
                    )
                    Text(
                        text = countdown,
                        style = SalahSlMonoStyles.HeroCountdown,
                        color = colors.foreground,
                        modifier = Modifier.testTag("hero_countdown_text"),
                    )
                }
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

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = remainingCaption,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.mutedForeground,
                    )
                    Text(
                        text = countdown,
                        style = SalahSlMonoStyles.HeroCountdown,
                        color = colors.foreground,
                        modifier = Modifier.testTag("hero_countdown_text"),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionStrip(
    timeFormat: TimeFormat,
    justCopied: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onToggleFormat: (TimeFormat) -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackCompact = maxWidth < 360.dp || fontScale > 1.2f

        if (stackCompact) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CopyActionButton(
                        justCopied = justCopied,
                        onClick = onCopy,
                        modifier = Modifier.weight(1f),
                    )
                    ShareActionButton(
                        onClick = onShare,
                        modifier = Modifier.weight(1f),
                    )
                }
                FormatSegmentedToggle(
                    timeFormat = timeFormat,
                    onToggleFormat = onToggleFormat,
                    modifier = Modifier.fillMaxWidth(),
                    equalWeight = true,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CopyActionButton(
                    justCopied = justCopied,
                    onClick = onCopy,
                    modifier = Modifier.weight(1f),
                )
                ShareActionButton(
                    onClick = onShare,
                )
                FormatSegmentedToggle(
                    timeFormat = timeFormat,
                    onToggleFormat = onToggleFormat,
                    equalWeight = false,
                )
            }
        }
    }
}

@Composable
private fun CopyActionButton(
    justCopied: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag("copy_times_button"),
        shape = RoundedCornerShape(8.dp),
        color = if (justCopied) colors.accentFill else colors.card,
        border = BorderStroke(1.dp, if (justCopied) colors.accentBorder else colors.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (justCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                contentDescription = null,
                tint = if (justCopied) colors.accent else colors.foreground,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (justCopied) {
                    stringResource(R.string.action_copied)
                } else {
                    stringResource(R.string.action_copy_times)
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (justCopied) colors.accent else colors.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ShareActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag("share_times_button"),
        shape = RoundedCornerShape(8.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = stringResource(R.string.action_share),
                tint = colors.foreground,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.action_share),
                style = MaterialTheme.typography.labelLarge,
                color = colors.foreground,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FormatSegmentedToggle(
    timeFormat: TimeFormat,
    onToggleFormat: (TimeFormat) -> Unit,
    modifier: Modifier = Modifier,
    equalWeight: Boolean = false,
) {
    val colors = SalahSlTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("time_format_toggle"),
        shape = RoundedCornerShape(8.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TimeFormat.entries.forEach { option ->
                val selected = timeFormat == option
                Box(
                    modifier = Modifier
                        .then(if (equalWeight) Modifier.weight(1f) else Modifier)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (selected) colors.secondary else Color.Transparent)
                        .clickable { onToggleFormat(option) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) colors.accent else colors.mutedForeground,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyPrayerCardsGrid(
    schedule: DailyPrayerTimes,
    nextPrayer: NextPrayerStatus?,
    nowColombo: java.time.ZonedDateTime,
    timeFormat: TimeFormat,
    timeEngine: ColomboTimeEngine,
    formatter: PrayerFormatter,
) {
    val activeSlot = (nextPrayer as? NextPrayerStatus.UpcomingToday)?.slot

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // 3-tier responsive breakpoints matching UI_UX_THEME.md: 1 col mobile, 2 col tablet, 3 col wide
        val columns = when {
            maxWidth >= 820.dp -> 3
            maxWidth >= 520.dp -> 2
            else -> 1
        }
        val slots = PrayerSlot.entries

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            slots.chunked(columns).forEach { rowSlots ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowSlots.forEach { slot ->
                        PrayerSlotCard(
                            slot = slot,
                            formattedTime = formatter.formatTime(schedule.timeFor(slot), timeFormat),
                            isNext = slot == activeSlot,
                            isPassed = timeEngine.isSlotPassed(schedule, slot, nowColombo),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(columns - rowSlots.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerSlotCard(
    slot: PrayerSlot,
    formattedTime: String,
    isNext: Boolean,
    isPassed: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val isSunrise = slot == PrayerSlot.SUNRISE

    val bgColor = when {
        isNext -> colors.accentFill
        isSunrise -> colors.sunriseSurface
        else -> colors.card
    }

    val labelColor = when {
        isNext -> colors.foreground
        isPassed -> colors.mutedForeground
        isSunrise -> colors.mutedForeground
        else -> colors.foreground
    }

    val timeColor = when {
        isNext -> colors.accent
        isPassed -> colors.mutedForeground
        isSunrise -> colors.mutedForeground
        else -> colors.foreground
    }

    val shape = RoundedCornerShape(12.dp)
    val cardModifier = modifier
        .clip(shape)
        .background(bgColor, shape)
        .then(
            if (isSunrise && !isNext) {
                Modifier.dashedBorder(
                    color = colors.border,
                    cornerRadius = 12.dp,
                    strokeWidth = 1.dp,
                )
            } else {
                Modifier.border(
                    width = 1.dp,
                    color = if (isNext) colors.accentBorder else colors.border,
                    shape = shape,
                )
            },
        )
        .padding(horizontal = 16.dp, vertical = 14.dp)
        .semantics(mergeDescendants = true) {
            contentDescription = buildString {
                append("${slot.label} at $formattedTime")
                if (isNext) append(", upcoming next prayer")
                else if (isPassed) append(", passed")
            }
        }
        .testTag("prayer_card_${slot.key}")

    Row(
        modifier = cardModifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isSunrise) {
                    Icon(
                        imageVector = Icons.Outlined.WbTwilight,
                        contentDescription = null,
                        tint = if (isNext) colors.accent else colors.mutedForeground,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = slot.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isNext) {
                    Box(
                        modifier = Modifier
                            .background(colors.accent.copy(alpha = 0.16f), CircleShape)
                            .border(1.dp, colors.accentBorder, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.label_next_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (isSunrise) {
                Text(
                    text = stringResource(R.string.label_sunrise_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedForeground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Text(
            text = formattedTime,
            style = SalahSlMonoStyles.CardTime,
            color = timeColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun LoadingScheduleSkeleton() {
    val colors = SalahSlTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.card)
                .border(1.dp, colors.border, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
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
        repeat(6) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.card)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp)),
            )
        }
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
        shape = RoundedCornerShape(14.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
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
                text = if (isDataNotAvailable) {
                    "Schedule not yet published"
                } else {
                    "Unable to load today's timetable"
                },
                style = MaterialTheme.typography.titleLarge,
                color = colors.foreground,
            )
            Text(
                text = errorMessage ?: "Connect to the internet once to sync this month's official ACJU timetable for offline use.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedForeground,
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
                    Text(stringResource(R.string.action_retry))
                }
                OutlinedButton(
                    onClick = onBrowseMonthly,
                    shape = RoundedCornerShape(8.dp),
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
