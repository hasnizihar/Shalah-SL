package com.example.feature.settings

import android.os.Build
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.common.PrayerFormatter
import com.example.core.designsystem.SalahSlMonoStyles
import com.example.core.designsystem.SalahSlTheme
import com.example.domain.model.AppUpdateStatus
import com.example.domain.model.AppUpdateUiState
import com.example.domain.model.NotificationPrefs
import com.example.domain.model.NotificationSoundStyle
import com.example.domain.model.PrayerSlot
import com.example.domain.model.ThemeMode
import com.example.domain.model.TimeFormat
import com.example.feature.SettingsUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    currentYear: Int,
    formatter: PrayerFormatter,
    onSetTimeFormat: (TimeFormat) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onToggleMasterNotifications: (Boolean) -> Unit,
    onTogglePrayerSlot: (PrayerSlot, Boolean) -> Unit,
    onSetPreAlertMinutes: (Int) -> Unit,
    onSetSoundStyle: (NotificationSoundStyle) -> Unit,
    onSendTestAlert: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onSyncFullYear: () -> Unit,
    onRefreshHealth: () -> Unit,
    onOpenAcjuWeb: () -> Unit,
    updateState: AppUpdateUiState = AppUpdateUiState(
        installedVersionName = BuildConfig.VERSION_NAME,
        installedVersionCode = BuildConfig.VERSION_CODE,
    ),
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateSheet: () -> Unit = {},
    canPinWidget: Boolean = false,
    onPinWidget: () -> Unit = {},
    onTogglePostIshaReminder: (Boolean) -> Unit = {},
    onSetPostIshaDelayMinutes: (Int) -> Unit = {},
    onClearPrayerHistory: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val haptics = LocalHapticFeedback.current
    val notif = state.userPrefs.notificationPrefs
    var showClearHistoryDialog by rememberSaveable { mutableStateOf(false) }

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
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.foreground,
            )

            val primarySettingsColumn: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // 1. Display Section (Time Format + Appearance)
                    SettingsSectionCard(title = stringResource(R.string.settings_display_section)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_time_format_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.foreground,
                                )
                                SegmentedOptionRow(
                                    options = TimeFormat.entries,
                                    selected = state.userPrefs.timeFormat,
                                    labelProvider = { if (it == TimeFormat.H12) "12-hour" else "24-hour" },
                                    onSelect = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSetTimeFormat(it)
                                    },
                                    tagPrefix = "settings_format",
                                )
                            }

                            HorizontalDivider(color = colors.border, thickness = 0.75.dp)

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_appearance_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.foreground,
                                )
                                SegmentedOptionRow(
                                    options = ThemeMode.entries,
                                    selected = state.userPrefs.themeMode,
                                    labelProvider = { it.label },
                                    onSelect = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSetThemeMode(it)
                                    },
                                    tagPrefix = "settings_theme",
                                )
                            }
                        }
                    }

                    // 2. Prayer Alerts Section (Compact 2×3 Chip Grid + Actionable Exact Alarm Banner)
                    SettingsSectionCard(title = stringResource(R.string.settings_notifications_section)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_prayer_notifications_label),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.foreground,
                                    )
                                    if (notif.masterEnabled) {
                                        Text(
                                            text = stringResource(
                                                R.string.settings_active_prayers_count,
                                                notif.activeObligatorySlots.size,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.accent,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                SlimSwitch(
                                    checked = notif.masterEnabled,
                                    onCheckedChange = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleMasterNotifications(it)
                                    },
                                    tag = "master_notifications_switch",
                                )
                            }

                            if (notif.masterEnabled) {
                                // Show exact alarm action only when permission is needed
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !state.canScheduleExactAlarms) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(onClick = onOpenExactAlarmSettings)
                                            .testTag("exact_alarm_banner"),
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.warningFill,
                                        border = BorderStroke(1.dp, colors.warningBorder),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Alarm,
                                                    contentDescription = null,
                                                    tint = colors.warningText,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = "Enable Exact Alarms",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.warningText,
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(start = 6.dp),
                                            ) {
                                                Text(
                                                    text = "Allow",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.warningText,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                                    contentDescription = null,
                                                    tint = colors.warningText,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = colors.border, thickness = 0.75.dp)

                                // 5 Obligatory Prayer Chip Grid (3 + 2 balanced rows)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.settings_enabled_prayers_label),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.foreground,
                                    )

                                    PrayerSlot.obligatoryEntries.chunked(3).forEach { rowSlots ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowSlots.forEach { slot ->
                                                val enabled = notif.isSlotEnabled(slot)
                                                PrayerToggleChip(
                                                    label = slot.label,
                                                    enabled = enabled,
                                                    onClick = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onTogglePrayerSlot(slot, !enabled)
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("notif_slot_${slot.key}"),
                                                )
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = colors.border, thickness = 0.75.dp)

                                // Pre-alert offset chips
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = null,
                                            tint = colors.mutedForeground,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_alert_timing_label),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.foreground,
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(0, 5, 15, 30).forEach { mins ->
                                            val selected = notif.preAlertMinutes == mins
                                            val label = if (mins == 0) {
                                                stringResource(R.string.notif_timing_at_prayer_time)
                                            } else {
                                                stringResource(R.string.notif_timing_pre_alert, mins)
                                            }
                                            Surface(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onSetPreAlertMinutes(mins)
                                                    }
                                                    .testTag("pre_alert_$mins"),
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (selected) colors.accentFill else colors.secondary,
                                                border = if (selected) BorderStroke(1.dp, colors.accentBorder) else null,
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (selected) colors.accent else colors.foreground,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = colors.border, thickness = 0.75.dp)

                                // Sound Style
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = stringResource(R.string.settings_alert_sound_label),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.foreground,
                                    )
                                    SegmentedOptionRow(
                                        options = NotificationSoundStyle.entries,
                                        selected = notif.soundStyle,
                                        labelProvider = { it.label },
                                        onSelect = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSetSoundStyle(it)
                                        },
                                        tagPrefix = "settings_sound",
                                    )
                                }

                                // Secondary Tonal Test Alert Button
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSendTestAlert()
                                        }
                                        .testTag("send_test_alert_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.secondary,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.NotificationsActive,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(17.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.action_send_test_alert),
                                            color = colors.foreground,
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }

                                state.testAlertFeedback?.let { feedback ->
                                    Text(
                                        text = feedback,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.accent,
                                    )
                                }
                            }
                        }
                    }

                    // 2b. Daily Tracker Post-Isha Reminder Section (Independent of Athan master toggle)
                    SettingsSectionCard(title = stringResource(R.string.settings_tracker_reminder_section)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.NightsStay,
                                        contentDescription = null,
                                        tint = if (notif.postIshaReminderEnabled) colors.accent else colors.mutedForeground,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column {
                                        Text(
                                            text = stringResource(R.string.settings_remind_after_isha_label),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.foreground,
                                        )
                                        if (notif.postIshaReminderEnabled) {
                                            val previewSuffix = state.postIshaPreviewTime?.let { " · today ~$it" }.orEmpty()
                                            Text(
                                                text = stringResource(
                                                    R.string.settings_post_isha_active_summary,
                                                    notif.postIshaReminderDelayMinutes,
                                                    previewSuffix,
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.accent,
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                SlimSwitch(
                                    checked = notif.postIshaReminderEnabled,
                                    onCheckedChange = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onTogglePostIshaReminder(it)
                                    },
                                    tag = "post_isha_reminder_switch",
                                )
                            }

                            if (notif.postIshaReminderEnabled) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !state.canScheduleExactAlarms) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(onClick = onOpenExactAlarmSettings),
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.warningFill,
                                        border = BorderStroke(1.dp, colors.warningBorder),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "Allow Exact Alarms for consistent evening timing",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.warningText,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = "Allow",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.warningText,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(start = 8.dp),
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = colors.border, thickness = 0.75.dp)

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.settings_post_isha_delay_label),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.foreground,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        NotificationPrefs.SUPPORTED_POST_ISHA_DELAYS.forEach { mins ->
                                            val selected = notif.postIshaReminderDelayMinutes == mins
                                            Surface(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onSetPostIshaDelayMinutes(mins)
                                                    }
                                                    .testTag("post_isha_delay_$mins"),
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (selected) colors.accentFill else colors.secondary,
                                                border = if (selected) BorderStroke(1.dp, colors.accentBorder) else null,
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.settings_post_isha_delay_option, mins),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (selected) colors.accent else colors.foreground,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val secondarySettingsColumn: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // 3. Offline Schedules & Validated Full-Year Sync (Emerald CTA + Segmented Progress Bar)
                    SettingsSectionCard(title = stringResource(R.string.settings_offline_section)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val completeMonths = state.offlineSummary?.completeMonthsCount ?: 0
                            val cachedDays = state.offlineSummary?.totalCachedDays ?: 0
                            val coverageFraction = (completeMonths.toFloat() / 12f).coerceIn(0f, 1f)

                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = state.userPrefs.displayLocationName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.foreground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp)
                                            .testTag("offline_location_name_text"),
                                    )
                                    state.offlineSummary?.lastSyncedAtMs?.let { ts ->
                                        Text(
                                            text = formatter.formatRelativeSyncAge(ts),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accent,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.testTag("offline_sync_age_text"),
                                        )
                                    }
                                }
                                Text(
                                    text = if (state.offlineSummary != null) {
                                        "$completeMonths/12 months · $cachedDays days"
                                    } else {
                                        "Not synced yet"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.mutedForeground,
                                )
                            }

                            // Slim 12-month coverage progress bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(colors.secondary),
                            ) {
                                if (coverageFraction > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(coverageFraction.coerceAtLeast(0.05f))
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(colors.accentSolid),
                                    )
                                }
                            }

                            // Saturated Emerald Primary CTA (year-agnostic annual schedule)
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSyncFullYear()
                                },
                                enabled = !state.isSyncingFullYear,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonBg,
                                    contentColor = colors.primaryButtonFg,
                                    disabledContainerColor = colors.accentFill,
                                    disabledContentColor = colors.accent,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("sync_full_year_button"),
                            ) {
                                if (state.isSyncingFullYear) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.accent,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Syncing annual schedule…",
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.action_sync_full_year),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            state.lastYearSyncResult?.let { result ->
                                val msg = when {
                                    result.rateLimited -> "Rate limit reached (${result.completeMonths}/12 months). Retry shortly."
                                    result.errorMessage != null && result.totalDaysSaved == 0 -> result.errorMessage
                                    result.incompleteMonths.isEmpty() ->
                                        "All 12 months cached (${result.totalDaysSaved} days)."
                                    else ->
                                        "Synced ${result.completeMonths}/12 months (${result.totalDaysSaved} days)."
                                }
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (result.rateLimited || result.incompleteMonths.isNotEmpty()) {
                                        colors.warningText
                                    } else {
                                        colors.accent
                                    },
                                )
                            }
                        }
                    }

                    // 3b. Home Screen Widget Section
                    SettingsSectionCard(title = stringResource(R.string.settings_widget_section)) {
                        if (canPinWidget) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPinWidget()
                                    }
                                    .testTag("pin_widget_button"),
                                shape = RoundedCornerShape(12.dp),
                                color = colors.secondary,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Widgets,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.action_pin_widget),
                                        color = colors.foreground,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Long-press home screen → Widgets → SalahSL",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mutedForeground,
                            )
                        }
                    }

                    // 3c. Privacy & Data (Private Offline Prayer History + Confirmed Clear)
                    SettingsSectionCard(title = stringResource(R.string.settings_privacy_section)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showClearHistoryDialog = true
                                    }
                                    .testTag("clear_prayer_history_button"),
                                shape = RoundedCornerShape(12.dp),
                                color = colors.error.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                        tint = colors.error,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.action_clear_prayer_history),
                                        color = colors.error,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            state.historyClearedFeedback?.let { feedback ->
                                Text(
                                    text = feedback,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.accent,
                                    modifier = Modifier.testTag("history_cleared_feedback"),
                                )
                            }
                        }
                    }

                    // 3d. App Updates Section
                    Box(modifier = Modifier.testTag("app_updates_card")) {
                        SettingsSectionCard(title = stringResource(R.string.settings_updates_section)) {
                            AppUpdatesSectionContent(
                                updateState = updateState,
                                formatter = formatter,
                                onCheckForUpdates = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCheckForUpdates()
                                },
                                onOpenUpdateSheet = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenUpdateSheet()
                                },
                            )
                        }
                    }

                    // 4. Minimalist About Section
                    SettingsSectionCard(title = stringResource(R.string.settings_about_section)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    val health = state.apiHealth
                                    val dotColor = when {
                                        health == null -> colors.mutedForeground
                                        health.isOperational -> colors.success
                                        else -> colors.error
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(dotColor, CircleShape),
                                    )
                                    Text(
                                        text = when {
                                            health == null -> "API Status"
                                            health.isOperational -> "API Operational"
                                            else -> "API Offline"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.foreground,
                                    )
                                }

                                IconButton(
                                    onClick = onRefreshHealth,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("refresh_health_button"),
                                ) {
                                    if (state.isCheckingHealth) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.accent,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = "Check API health",
                                            tint = colors.mutedForeground,
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = colors.border, thickness = 0.75.dp)

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onOpenAcjuWeb)
                                    .testTag("acju_attribution_link"),
                                shape = RoundedCornerShape(12.dp),
                                color = colors.secondary,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${stringResource(R.string.label_attribution_source)} · salahsl.vercel.app",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.foreground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                        contentDescription = "Open SalahSL web reference",
                                        tint = colors.accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isTwoColumn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(modifier = Modifier.weight(1f)) { primarySettingsColumn() }
                    Box(modifier = Modifier.weight(1f)) { secondarySettingsColumn() }
                }
            } else {
                primarySettingsColumn()
                secondarySettingsColumn()
            }

            // Minimalist App Version Note
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 14.dp)
                    .testTag("app_version_note"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${stringResource(R.string.app_name)} v${BuildConfig.VERSION_NAME}",
                    style = SalahSlMonoStyles.LiveClock,
                    color = colors.mutedForeground.copy(alpha = 0.75f),
                )
            }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = colors.popover,
            titleContentColor = colors.foreground,
            textContentColor = colors.mutedForeground,
            title = {
                Text(
                    text = stringResource(R.string.settings_clear_history_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_clear_history_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearHistoryDialog = false
                        onClearPrayerHistory()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_clear_prayer_history_button"),
                ) {
                    Text(
                        text = stringResource(R.string.settings_clear_history_confirm),
                        color = colors.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearHistoryDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.foreground,
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppUpdatesSectionContent(
    updateState: AppUpdateUiState,
    formatter: PrayerFormatter,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateSheet: () -> Unit,
) {
    val colors = SalahSlTheme.colors
    val status = updateState.status
    val activeManifest = updateState.activeManifest
    val isChecking = status is AppUpdateStatus.Checking

    val badgeLabel: String
    val badgeBg: Color
    val badgeFg: Color
    when (status) {
        AppUpdateStatus.Checking -> {
            badgeLabel = "Checking…"
            badgeBg = colors.secondary
            badgeFg = colors.mutedForeground
        }
        AppUpdateStatus.UpToDate -> {
            badgeLabel = "Up to date"
            badgeBg = colors.accentFill
            badgeFg = colors.accent
        }
        is AppUpdateStatus.Available -> {
            badgeLabel = "v${status.manifest.latestVersionName} available"
            badgeBg = colors.accentFill
            badgeFg = colors.accent
        }
        is AppUpdateStatus.Downloading -> {
            val pct = status.progress?.let { "${(it * 100f).toInt().coerceIn(0, 100)}%" } ?: ""
            badgeLabel = if (pct.isNotEmpty()) "Downloading $pct" else "Downloading…"
            badgeBg = colors.accentFill
            badgeFg = colors.accent
        }
        is AppUpdateStatus.Verifying -> {
            badgeLabel = "Verifying…"
            badgeBg = colors.accentFill
            badgeFg = colors.accent
        }
        is AppUpdateStatus.PermissionRequired -> {
            badgeLabel = "Permission needed"
            badgeBg = colors.warningFill
            badgeFg = colors.warningText
        }
        is AppUpdateStatus.ReadyToInstall -> {
            badgeLabel = "Ready to install"
            badgeBg = colors.accentFill
            badgeFg = colors.accent
        }
        is AppUpdateStatus.Error -> {
            badgeLabel = if (activeManifest != null) {
                "v${activeManifest.latestVersionName} available"
            } else {
                "Check failed"
            }
            badgeBg = colors.warningFill
            badgeFg = colors.warningText
        }
        AppUpdateStatus.Idle -> {
            badgeLabel = if (updateState.lastCheckedAtMs > 0L) "Up to date" else "Installed"
            badgeBg = colors.secondary
            badgeFg = colors.mutedForeground
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Current version row
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "${stringResource(R.string.app_name)} v${updateState.installedVersionName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.foreground,
                )
                if (updateState.lastCheckedAtMs > 0L) {
                    Text(
                        text = "Checked ${formatter.formatRelativeSyncAge(updateState.lastCheckedAtMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedForeground,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .background(badgeBg, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = badgeFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (status is AppUpdateStatus.Error) {
            Text(
                text = status.message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.warningText,
            )
        }

        if (activeManifest != null) {
            val primaryText = when (status) {
                is AppUpdateStatus.Downloading -> "View download progress"
                is AppUpdateStatus.Verifying -> "Verifying update…"
                is AppUpdateStatus.PermissionRequired -> "Allow & install v${activeManifest.latestVersionName}"
                is AppUpdateStatus.ReadyToInstall -> "Install v${activeManifest.latestVersionName}"
                else -> "Update to v${activeManifest.latestVersionName}"
            }
            Button(
                onClick = onOpenUpdateSheet,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonBg,
                    contentColor = colors.primaryButtonFg,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("check_updates_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = primaryText,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !isChecking, onClick = onCheckForUpdates)
                    .testTag("check_updates_button"),
                shape = RoundedCornerShape(12.dp),
                color = colors.secondary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.accent,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Checking for updates…",
                            color = colors.mutedForeground,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_check_updates),
                            color = colors.foreground,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlimSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    val colors = SalahSlTheme.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = Modifier
            .scale(0.86f)
            .testTag(tag),
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.primaryButtonFg,
            checkedTrackColor = colors.accentSolid,
            uncheckedThumbColor = colors.mutedForeground,
            uncheckedTrackColor = colors.secondary,
            uncheckedBorderColor = colors.border,
        ),
    )
}

@Composable
private fun PrayerToggleChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val bgColor by animateColorAsState(
        targetValue = if (enabled) colors.accentFill else colors.secondary,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chip_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (enabled) colors.accent else colors.mutedForeground,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chip_fg",
    )

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = if (enabled) BorderStroke(1.dp, colors.accentBorder) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (enabled) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val colors = SalahSlTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedForeground,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = colors.card,
            border = BorderStroke(0.75.dp, colors.border),
        ) {
            Box(modifier = Modifier.padding(14.dp)) {
                content()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> SegmentedOptionRow(
    options: List<T>,
    selected: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    tagPrefix: String,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.secondary, RoundedCornerShape(10.dp))
            .padding(3.dp),
    ) {
        val wrapItems = (options.size >= 3 && maxWidth < 250.dp) || fontScale > 1.45f

        val optionChip: @Composable (Int, T, Modifier) -> Unit = { idx, option, itemMod ->
            val isSelected = option == selected
            val pillBg by animateColorAsState(
                targetValue = if (isSelected) colors.accentFill else Color.Transparent,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "seg_bg",
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) colors.accent else colors.mutedForeground,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "seg_fg",
            )
            Box(
                modifier = itemMod
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(pillBg)
                    .then(
                        if (isSelected) {
                            Modifier.border(0.75.dp, colors.accentBorder, RoundedCornerShape(8.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelect(option) }
                    .padding(horizontal = if (compact) 6.dp else 8.dp)
                    .testTag("${tagPrefix}_$idx"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labelProvider(option),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (wrapItems) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                options.forEachIndexed { idx, option ->
                    optionChip(idx, option, Modifier.widthIn(min = 76.dp))
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                options.forEachIndexed { idx, option ->
                    optionChip(idx, option, Modifier.weight(1f))
                }
            }
        }
    }
}
