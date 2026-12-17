package com.example.feature.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.HighlightOff
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.designsystem.SalahSlMonoStyles
import com.example.core.designsystem.SalahSlTheme
import com.example.domain.model.DerivedPrayerSlotState
import com.example.domain.model.PrayerLogStatus
import com.example.domain.model.PrayerSlot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerStatusBottomSheet(
    slot: PrayerSlot,
    formattedTime: String?,
    dateLabel: String?,
    currentState: DerivedPrayerSlotState?,
    allowedStatuses: Set<PrayerLogStatus>,
    isLogged: Boolean,
    onSelectStatus: (PrayerLogStatus?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = SalahSlTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.popover,
        contentColor = colors.foreground,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .testTag("prayer_status_bottom_sheet_${slot.key}"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = slot.label,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.foreground,
                        )
                        if (!formattedTime.isNullOrBlank()) {
                            Text(
                                text = formattedTime,
                                style = SalahSlMonoStyles.CardTime,
                                color = colors.accent,
                            )
                        }
                    }
                    if (!dateLabel.isNullOrBlank()) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.mutedForeground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("prayer_sheet_close_${slot.key}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_close_prayer_status_sheet),
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (PrayerLogStatus.ON_TIME in allowedStatuses) {
                PrayerStatusOptionRow(
                    label = stringResource(R.string.tracker_status_on_time),
                    icon = Icons.Outlined.Verified,
                    selected = currentState == DerivedPrayerSlotState.ON_TIME,
                    accentTint = colors.accent,
                    selectedBg = colors.accentFill,
                    selectedBorder = colors.accentBorder,
                    onClick = { onSelectStatus(PrayerLogStatus.ON_TIME) },
                    modifier = Modifier.testTag("prayer_sheet_${slot.key}_on_time"),
                )
            }

            if (PrayerLogStatus.LATE in allowedStatuses) {
                PrayerStatusOptionRow(
                    label = stringResource(R.string.tracker_status_late),
                    icon = Icons.Outlined.Schedule,
                    selected = currentState == DerivedPrayerSlotState.LATE,
                    accentTint = colors.warningText,
                    selectedBg = colors.warningFill,
                    selectedBorder = colors.warningBorder,
                    onClick = { onSelectStatus(PrayerLogStatus.LATE) },
                    modifier = Modifier.testTag("prayer_sheet_${slot.key}_late"),
                )
            }

            if (PrayerLogStatus.MISSED in allowedStatuses) {
                PrayerStatusOptionRow(
                    label = stringResource(R.string.tracker_status_missed),
                    icon = Icons.Outlined.HighlightOff,
                    selected = currentState == DerivedPrayerSlotState.MISSED,
                    accentTint = colors.error,
                    selectedBg = colors.error.copy(alpha = 0.14f),
                    selectedBorder = colors.error.copy(alpha = 0.45f),
                    onClick = { onSelectStatus(PrayerLogStatus.MISSED) },
                    modifier = Modifier.testTag("prayer_sheet_${slot.key}_missed"),
                )
            }

            if (isLogged) {
                PrayerStatusOptionRow(
                    label = stringResource(R.string.tracker_status_clear),
                    icon = Icons.Outlined.RemoveCircleOutline,
                    selected = false,
                    accentTint = colors.mutedForeground,
                    selectedBg = colors.secondary,
                    selectedBorder = colors.border,
                    onClick = { onSelectStatus(null) },
                    modifier = Modifier.testTag("prayer_sheet_${slot.key}_clear"),
                )
            }

            if (PrayerLogStatus.ON_TIME in allowedStatuses && PrayerLogStatus.LATE !in allowedStatuses) {
                Text(
                    text = stringResource(R.string.today_window_open_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedForeground,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .testTag("prayer_sheet_window_open_note_${slot.key}"),
                )
            }
        }
    }
}

@Composable
private fun PrayerStatusOptionRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentTint: Color,
    selectedBg: Color,
    selectedBorder: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SalahSlTheme.colors
    val rowBg = if (selected) selectedBg else colors.secondary
    val rowBorder = if (selected) selectedBorder else colors.border
    val textColor = if (selected) accentTint else colors.foreground

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = rowBg,
        border = BorderStroke(
            width = if (selected) 1.dp else 0.75.dp,
            color = rowBorder,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(accentTint.copy(alpha = if (selected) 0.16f else 0.10f), CircleShape)
                        .border(0.75.dp, accentTint.copy(alpha = 0.30f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentTint,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = textColor,
                )
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
