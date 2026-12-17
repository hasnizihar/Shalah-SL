package com.example.feature.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.designsystem.SalahSlMonoStyles
import com.example.core.designsystem.SalahSlTheme
import com.example.domain.model.AppUpdateStatus
import com.example.domain.model.AppUpdateUiState
import com.example.domain.model.RemoteVersionManifest
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UpdateAvailableSheet(
    state: AppUpdateUiState,
    manifest: RemoteVersionManifest,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenUnknownSources: () -> Unit,
    onInstallNow: () -> Unit,
    onRemindLater: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = SalahSlTheme.colors
    val mandatory = state.isMandatory
    val isError = state.status is AppUpdateStatus.Error
    val canDismiss = state.canDismissSheet

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            canDismiss || target != SheetValue.Hidden
        },
    )

    ModalBottomSheet(
        onDismissRequest = { if (canDismiss) onDismiss() },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = canDismiss),
        containerColor = colors.popover,
        contentColor = colors.foreground,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        dragHandle = if (canDismiss) {
            {
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 4.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.border),
                )
            }
        } else {
            null
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = if (canDismiss) 8.dp else 20.dp, bottom = 22.dp)
                .testTag("update_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentFill)
                            .border(1.dp, colors.accentBorder, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.update_sheet_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.foreground,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                            if (mandatory) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterVertically)
                                        .background(colors.warningFill, CircleShape)
                                        .border(0.75.dp, colors.warningBorder, CircleShape)
                                        .padding(horizontal = 7.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.update_required_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.warningText,
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (mandatory) {
                                stringResource(R.string.update_sheet_subtitle_mandatory)
                            } else {
                                stringResource(R.string.update_sheet_subtitle_optional)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.mutedForeground,
                        )
                    }
                }

                if (canDismiss) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_dismiss),
                            tint = colors.mutedForeground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Version comparison pill card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colors.card,
                border = BorderStroke(0.75.dp, colors.border),
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.align(Alignment.CenterVertically),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .background(colors.secondary, CircleShape)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "v${state.installedVersionName}",
                                style = SalahSlMonoStyles.LiveClock,
                                color = colors.mutedForeground,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            tint = colors.mutedForeground,
                            modifier = Modifier.size(14.dp),
                        )
                        Box(
                            modifier = Modifier
                                .background(colors.accentFill, CircleShape)
                                .border(0.75.dp, colors.accentBorder, CircleShape)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "v${manifest.latestVersionName}",
                                style = SalahSlMonoStyles.LiveClock,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accent,
                            )
                        }
                    }

                    if (manifest.releaseDate.isNotBlank()) {
                        Text(
                            text = manifest.releaseDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedForeground,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }
                }
            }

            // Release notes
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.update_whats_new),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.foreground,
                )
                val notes = manifest.releaseNotes.ifEmpty {
                    listOf("Reliability, notification accuracy, and stability improvements.")
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    notes.forEach { note ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 7.dp)
                                    .size(5.dp)
                                    .background(colors.accentSolid, CircleShape),
                            )
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.foreground.copy(alpha = 0.88f),
                            )
                        }
                    }
                }
            }

            // Verification micro-badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.VerifiedUser,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.update_verification_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedForeground,
                )
            }

            // Dynamic download / verification / error status area
            when (val status = state.status) {
                is AppUpdateStatus.Downloading -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.card,
                        border = BorderStroke(0.75.dp, colors.accentBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = status.progress?.let { pct ->
                                        "Downloading… ${(pct * 100f).toInt().coerceIn(0, 100)}%"
                                    } ?: "Downloading update…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accent,
                                )
                                Text(
                                    text = formatByteProgress(status.downloadedBytes, status.totalBytes),
                                    style = SalahSlMonoStyles.LiveClock,
                                    color = colors.mutedForeground,
                                )
                            }
                            if (status.progress != null) {
                                LinearProgressIndicator(
                                    progress = { status.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = colors.accentSolid,
                                    trackColor = colors.secondary,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = colors.accentSolid,
                                    trackColor = colors.secondary,
                                )
                            }
                        }
                    }
                }

                is AppUpdateStatus.Verifying -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accentFill,
                        border = BorderStroke(0.75.dp, colors.accentBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent,
                            )
                            Text(
                                text = "Verifying SHA-256 checksum and signing certificate…",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.accent,
                            )
                        }
                    }
                }

                is AppUpdateStatus.PermissionRequired -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.warningFill,
                        border = BorderStroke(0.75.dp, colors.warningBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = null,
                                tint = colors.warningText,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "APK verified. Allow \"Install unknown apps\" for SalahSL in Android settings to launch the system installer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.foreground.copy(alpha = 0.9f),
                            )
                        }
                    }
                }

                is AppUpdateStatus.ReadyToInstall -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accentFill,
                        border = BorderStroke(0.75.dp, colors.accentBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Checksum and signing certificate verified. Tap Install update to confirm in Android's package installer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.foreground.copy(alpha = 0.9f),
                            )
                        }
                    }
                }

                is AppUpdateStatus.Error -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.warningFill,
                        border = BorderStroke(0.75.dp, colors.warningBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = colors.warningText,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = status.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.warningText,
                            )
                        }
                    }
                }

                else -> Unit
            }

            HorizontalDivider(color = colors.border, thickness = 0.75.dp)

            // Action buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (state.status) {
                    is AppUpdateStatus.Downloading -> {
                        OutlinedButton(
                            onClick = onCancelDownload,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_cancel_download_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_cancel_download),
                                color = colors.foreground,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    is AppUpdateStatus.Verifying -> {
                        Button(
                            onClick = {},
                            enabled = false,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                disabledContainerColor = colors.accentFill,
                                disabledContentColor = colors.accent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_now_button"),
                        ) {
                            Text(text = "Verifying package…", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is AppUpdateStatus.PermissionRequired -> {
                        Button(
                            onClick = onOpenUnknownSources,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonBg,
                                contentColor = colors.primaryButtonFg,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_now_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_allow_install_source),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    is AppUpdateStatus.ReadyToInstall -> {
                        Button(
                            onClick = onInstallNow,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonBg,
                                contentColor = colors.primaryButtonFg,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_now_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.InstallMobile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_install_update),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    else -> {
                        val isError = state.status is AppUpdateStatus.Error
                        Button(
                            onClick = onStartDownload,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonBg,
                                contentColor = colors.primaryButtonFg,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_now_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isError) {
                                    stringResource(R.string.action_retry_download)
                                } else {
                                    stringResource(R.string.action_update_now)
                                },
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                if (canDismiss) {
                    TextButton(
                        onClick = if (mandatory && isError) onDismiss else onRemindLater,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("update_remind_later_button"),
                    ) {
                        Text(
                            text = if (mandatory && isError) {
                                stringResource(R.string.action_close_for_now)
                            } else {
                                stringResource(R.string.action_remind_later)
                            },
                            color = colors.mutedForeground,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

private fun formatByteProgress(downloaded: Long, total: Long): String {
    val downMb = downloaded.toDouble() / (1024.0 * 1024.0)
    return if (total > 0L) {
        val totalMb = total.toDouble() / (1024.0 * 1024.0)
        String.format(Locale.US, "%.1f / %.1f MB", downMb, totalMb)
    } else {
        String.format(Locale.US, "%.1f MB", downMb)
    }
}
