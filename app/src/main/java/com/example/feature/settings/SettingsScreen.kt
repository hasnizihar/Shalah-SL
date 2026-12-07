package com.example.feature.settings

import android.os.Build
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
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryAlert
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    canPinWidget: Boolean = false,
    onPinWidget: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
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
                .padding(horizontal = horizontalPadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.foreground,
            )

            val primarySettingsColumn: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // 1. Display Section (Time Format + Appearance)
                    SettingsSectionCard(title = stringResource(R.string.settings_display_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Time format",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.foreground,
                        )
                        SegmentedOptionRow(
                            options = TimeFormat.entries,
                            selected = state.userPrefs.timeFormat,
                            labelProvider = { if (it == TimeFormat.H12) "12-hour" else "24-hour" },
                            onSelect = onSetTimeFormat,
                            tagPrefix = "settings_format",
                        )
                    }

                    HorizontalDivider(color = colors.border)

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Appearance",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.foreground,
                        )
                        SegmentedOptionRow(
                            options = ThemeMode.entries,
                            selected = state.userPrefs.themeMode,
                            labelProvider = { it.label },
                            onSelect = onSetThemeMode,
                            tagPrefix = "settings_theme",
                        )
                    }
                }
            }

            // 2. Prayer Alerts Section
            SettingsSectionCard(title = stringResource(R.string.settings_notifications_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                    val countText = state.scheduledAlarmsCount?.let { "$it alerts queued (10-day window)" }
                                        ?: "Rolling 10-day offline schedule active"
                                    countText
                                } else {
                                    "Scheduled directly on-device from cached ACJU times"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mutedForeground,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = notif.masterEnabled,
                            onCheckedChange = onToggleMasterNotifications,
                            modifier = Modifier.testTag("master_notifications_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.background,
                                checkedTrackColor = colors.accent,
                                uncheckedThumbColor = colors.mutedForeground,
                                uncheckedTrackColor = colors.secondary,
                                uncheckedBorderColor = colors.border,
                            ),
                        )
                    }

                    if (notif.masterEnabled) {
                        // Android 12+ Exact Alarm Status & Shortcut
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !state.canScheduleExactAlarms, onClick = onOpenExactAlarmSettings),
                                shape = RoundedCornerShape(8.dp),
                                color = if (state.canScheduleExactAlarms) colors.accentFill else colors.warningFill,
                                border = BorderStroke(
                                    1.dp,
                                    if (state.canScheduleExactAlarms) colors.accentBorder else colors.warningBorder,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                                            "Exact alarms active · Restores automatically on reboot"
                                        } else {
                                            "Using inexact fallback · Tap to allow Exact Alarms for minute-accurate timing"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (state.canScheduleExactAlarms) colors.accent else colors.warningText,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = colors.border)

                        // Per-prayer toggles
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Enabled prayers",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.foreground,
                            )
                            PrayerSlot.entries.forEach { slot ->
                                val enabled = slot in notif.enabledSlots
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 44.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(
                                            text = slot.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.foreground,
                                        )
                                        if (slot == PrayerSlot.SUNRISE) {
                                            Text(
                                                text = "Optional reminder before Fajr ends",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.mutedForeground,
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = enabled,
                                        onCheckedChange = { onTogglePrayerSlot(slot, it) },
                                        modifier = Modifier.testTag("notif_slot_${slot.key}"),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = colors.background,
                                            checkedTrackColor = colors.accent,
                                            uncheckedThumbColor = colors.mutedForeground,
                                            uncheckedTrackColor = colors.secondary,
                                            uncheckedBorderColor = colors.border,
                                        ),
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = colors.border)

                        // Pre-alert offset chips
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = colors.mutedForeground,
                                    modifier = Modifier.size(16.dp),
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
                                            .heightIn(min = 42.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onSetPreAlertMinutes(mins) }
                                            .testTag("pre_alert_$mins"),
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) colors.accentFill else colors.secondary,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) colors.accentBorder else colors.border,
                                        ),
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) colors.accent else colors.foreground,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = colors.border)

                        // Sound Style
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Sound style",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.foreground,
                            )
                            SegmentedOptionRow(
                                options = NotificationSoundStyle.entries,
                                selected = notif.soundStyle,
                                labelProvider = { it.label },
                                onSelect = onSetSoundStyle,
                                tagPrefix = "settings_sound",
                            )
                        }

                        // Test Alert Preview Button
                        OutlinedButton(
                            onClick = onSendTestAlert,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.accentBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("send_test_alert_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_send_test_alert),
                                color = colors.accent,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        state.testAlertFeedback?.let { feedback ->
                            Text(
                                text = feedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.accent,
                            )
                        }

                        // Battery optimization guidance
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BatteryAlert,
                                contentDescription = null,
                                tint = colors.mutedForeground,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(15.dp),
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
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // 3. Offline Schedules & Validated Full-Year Sync
                    SettingsSectionCard(title = stringResource(R.string.settings_offline_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${state.userPrefs.locationName} · $currentYear",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.foreground,
                            )
                            val summaryText = state.offlineSummary?.let { s ->
                                "${s.completeMonthsCount}/12 complete months · ${s.totalCachedDays} days cached"
                            } ?: "No offline data cached yet"
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mutedForeground,
                            )
                            state.offlineSummary?.lastSyncedAtMs?.let { ts ->
                                Text(
                                    text = "Last synced ${formatter.formatRelativeSyncAge(ts)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onSyncFullYear,
                        enabled = !state.isSyncingFullYear,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonBg,
                            contentColor = colors.primaryButtonFg,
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
                                color = colors.primaryButtonFg,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Validating & syncing $currentYear…")
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("${stringResource(R.string.action_sync_full_year)} ($currentYear)")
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
                        OutlinedButton(
                            onClick = onPinWidget,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.accentBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pin_widget_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Widgets,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_pin_widget),
                                color = colors.accent,
                                style = MaterialTheme.typography.labelLarge,
                            )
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
                    // Live API Health Row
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
                                    .size(9.dp)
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

                    HorizontalDivider(color = colors.border)

                    // Privacy & Location Disclosure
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
                                .size(18.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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

                    HorizontalDivider(color = colors.border)

                    // Attribution Link
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenAcjuWeb)
                            .testTag("acju_attribution_link"),
                        shape = RoundedCornerShape(8.dp),
                        color = colors.secondary,
                        border = BorderStroke(1.dp, colors.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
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
                                modifier = Modifier.size(18.dp),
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

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val colors = SalahSlTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedForeground,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.border),
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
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
) {
    val colors = SalahSlTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.secondary, RoundedCornerShape(8.dp))
            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { idx, option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSelected) colors.accentFill else Color.Transparent)
                    .then(
                        if (isSelected) {
                            Modifier.border(1.dp, colors.accentBorder, RoundedCornerShape(6.dp))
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
                    color = if (isSelected) colors.accent else colors.mutedForeground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
