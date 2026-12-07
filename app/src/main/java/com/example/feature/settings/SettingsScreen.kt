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
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Widgets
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.common.PrayerFormatter
import com.example.core.designsystem.SalahSlMonoStyles
import com.example.core.designsystem.SalahSlTheme
import com.example.domain.model.NotificationSoundStyle
import com.example.domain.model.PrayerSlot
import com.example.domain.model.ThemeMode
import com.example.domain.model.TimeFormat
import com.example.feature.SettingsUiState
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    currentYear: Int,
    todayDate: LocalDate = LocalDate.now(),
    formatter: PrayerFormatter,
    onSetTimeFormat: (TimeFormat) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetShowHijriDate: (Boolean) -> Unit = {},
    onSetHijriOffsetDays: (Int) -> Unit = {},
    onToggleMasterNotifications: (Boolean) -> Unit,
    onTogglePrayerSlot: (PrayerSlot, Boolean) -> Unit,
    onSetPreAlertMinutes: (Int) -> Unit,
    onSetSoundStyle: (NotificationSoundStyle) -> Unit,
    onSendTestAlert: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onSyncFullYear: () -> Unit,
    onRefreshHealth: () -> Unit,
    onOpenAcjuWeb: () -> Unit,
    canPinWidget: Boolean = false,
    onPinWidget: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val haptics = LocalHapticFeedback.current
    val notif = state.userPrefs.notificationPrefs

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
                .fillMaxSize()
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
                    // 1. Display Section (Time Format + Appearance + Hijri Date)
                    SettingsSectionCard(title = stringResource(R.string.settings_display_section)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Time format",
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
                                    text = "Appearance",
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

                            HorizontalDivider(color = colors.border, thickness = 0.75.dp)

                            // Hijri Calendar Toggle + ±1 Day Moon-Sighting Offset
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Hijri calendar date",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.foreground,
                                        )
                                        val preview = formatter.formatHijriDate(
                                            date = todayDate,
                                            offsetDays = state.userPrefs.hijriOffsetDays,
                                            includeYear = true,
                                        )
                                        Text(
                                            text = if (state.userPrefs.showHijriDate && preview.isNotBlank()) {
                                                preview
                                            } else {
                                                "Show Islamic date in Today & Monthly"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (state.userPrefs.showHijriDate) colors.accent else colors.mutedForeground,
                                        )
                                    }
                                    SlimSwitch(
                                        checked = state.userPrefs.showHijriDate,
                                        onCheckedChange = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSetShowHijriDate(it)
                                        },
                                        tag = "hijri_date_switch",
                                    )
                                }

                                if (state.userPrefs.showHijriDate) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Moon-sighting offset",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.mutedForeground,
                                        )
                                        Box(modifier = Modifier.width(168.dp)) {
                                            SegmentedOptionRow(
                                                options = listOf(-1, 0, 1),
                                                selected = state.userPrefs.hijriOffsetDays,
                                                labelProvider = { d ->
                                                    when {
                                                        d < 0 -> "-1d"
                                                        d > 0 -> "+1d"
                                                        else -> "0"
                                                    }
                                                },
                                                onSelect = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onSetHijriOffsetDays(it)
                                                },
                                                tagPrefix = "hijri_offset",
                                                compact = true,
                                            )
                                        }
                                    }
                                }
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
                                        text = "Local prayer notifications",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.foreground,
                                    )
                                    Text(
                                        text = if (notif.masterEnabled) {
                                            val activeCount = notif.enabledSlots.size
                                            state.scheduledAlarmsCount?.let { "$activeCount of 6 active · $it alerts queued" }
                                                ?: "$activeCount of 6 active · 10-day rolling window"
                                        } else {
                                            "Scheduled on-device from cached ACJU times"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.mutedForeground,
                                    )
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
                                // Interactive Android 12+ Exact Alarm Banner with clear "Allow >" affordance
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(
                                                enabled = !state.canScheduleExactAlarms,
                                                onClick = onOpenExactAlarmSettings,
                                            )
                                            .testTag("exact_alarm_banner"),
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (state.canScheduleExactAlarms) colors.accentFill else colors.warningFill,
                                        border = BorderStroke(
                                            1.dp,
                                            if (state.canScheduleExactAlarms) colors.accentBorder else colors.warningBorder,
                                        ),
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
                                                    tint = if (state.canScheduleExactAlarms) colors.accent else colors.warningText,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = if (state.canScheduleExactAlarms) {
                                                        "Exact alarms active · Restores on reboot"
                                                    } else {
                                                        "Inexact fallback · Enable Exact Alarms for minute accuracy"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (state.canScheduleExactAlarms) colors.accent else colors.warningText,
                                                )
                                            }
                                            if (!state.canScheduleExactAlarms) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(start = 6.dp),
                                                ) {
                                                    Text(
                                                        text = "Allow",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.warningText,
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
                                }

                                HorizontalDivider(color = colors.border, thickness = 0.75.dp)

                                // Compact 2×3 Interactive Prayer Chip Grid (eliminates 6 tall stacked rows!)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Enabled prayers",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.foreground,
                                        )
                                        Text(
                                            text = "${notif.enabledSlots.size} of 6 active",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accent,
                                        )
                                    }

                                    PrayerSlot.entries.chunked(3).forEach { rowSlots ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowSlots.forEach { slot ->
                                                val enabled = slot in notif.enabledSlots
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
                                            text = "Alert timing",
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
                                            val label = if (mins == 0) "At prayer time" else "$mins min before"
                                            Surface(
                                                modifier = Modifier
                                                    .heightIn(min = 38.dp)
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
                                        text = "Sound style",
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
                                        .heightIn(min = 46.dp)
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

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.BatteryAlert,
                                        contentDescription = null,
                                        tint = colors.mutedForeground.copy(alpha = 0.8f),
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(14.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.battery_optimization_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.mutedForeground,
                                    )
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
                                        text = "${state.userPrefs.displayLocationName} · $currentYear",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.foreground,
                                    )
                                    state.offlineSummary?.lastSyncedAtMs?.let { ts ->
                                        Text(
                                            text = formatter.formatRelativeSyncAge(ts),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accent,
                                        )
                                    }
                                }
                                Text(
                                    text = if (state.offlineSummary != null) {
                                        "$completeMonths/12 complete months · $cachedDays days cached"
                                    } else {
                                        "No offline data cached yet"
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

                            // Saturated Emerald Primary CTA (fixes stark white button)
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
                                        text = "Validating & syncing $currentYear…",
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
                                        text = "${stringResource(R.string.action_sync_full_year)} ($currentYear)",
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            state.lastYearSyncResult?.let { result ->
                                val msg = when {
                                    result.rateLimited -> "Rate limit reached — saved ${result.totalDaysSaved} days (${result.completeMonths}/12 months). Retry shortly."
                                    result.errorMessage != null && result.totalDaysSaved == 0 -> result.errorMessage
                                    result.incompleteMonths.isEmpty() ->
                                        "Verified complete: ${result.totalDaysSaved} days cached across all 12 months."
                                    else ->
                                        "Synced ${result.totalDaysSaved} days (${result.completeMonths}/12 complete months)."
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
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Widgets,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Today Prayer Strip Widget",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.foreground,
                                    )
                                    Text(
                                        text = stringResource(R.string.widget_description),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.mutedForeground,
                                    )
                                }
                            }

                            if (canPinWidget) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 46.dp)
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
                                    text = "Long-press your Android home screen → Widgets → SalahSL to add the widget.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.mutedForeground,
                                )
                            }
                        }
                    }

                    // 4. API Health, Attribution & Privacy Disclosure
                    SettingsSectionCard(title = stringResource(R.string.settings_about_section)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                    Column {
                                        Text(
                                            text = when {
                                                health == null -> "SalahSL API status"
                                                health.isOperational -> "SalahSL API operational"
                                                else -> "SalahSL API unreachable"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.foreground,
                                        )
                                        val yearsText = health?.availableYears
                                            ?.takeIf { it.isNotEmpty() }
                                            ?.joinToString(", ")
                                            ?.let { "Available years: $it" }
                                            ?: health?.detail?.ifBlank { null }
                                            ?: "salahsl.vercel.app"
                                        Text(
                                            text = yearsText,
                                            style = SalahSlMonoStyles.LiveClock,
                                            color = colors.mutedForeground,
                                        )
                                    }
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

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PrivacyTip,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(17.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "Privacy & Location Disclosure",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.foreground,
                                    )
                                    Text(
                                        text = stringResource(R.string.privacy_disclosure_text),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.mutedForeground,
                                    )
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.label_attribution_source),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.foreground,
                                        )
                                        Text(
                                            text = "salahsl.vercel.app",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.mutedForeground,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.OpenInNew,
                                        contentDescription = "Open SalahSL web reference",
                                        tint = colors.accent,
                                        modifier = Modifier.size(17.dp),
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

            Spacer(modifier = Modifier.height(10.dp))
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
            .heightIn(min = 42.dp)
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

@Composable
private fun <T> SegmentedOptionRow(
    options: List<T>,
    selected: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    tagPrefix: String,
    compact: Boolean = false,
) {
    val colors = SalahSlTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.secondary, RoundedCornerShape(10.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { idx, option ->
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
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = if (compact) 34.dp else 40.dp)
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
                    .padding(horizontal = 6.dp)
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
    }
}
