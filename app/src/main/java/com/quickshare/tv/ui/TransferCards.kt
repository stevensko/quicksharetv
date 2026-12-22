package com.quickshare.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.quickshare.tv.protocol.IncomingTransferRequest
import com.quickshare.tv.protocol.SendState
import com.quickshare.tv.protocol.TransferHistoryEntry
import com.quickshare.tv.protocol.TransferHistoryStatus
import com.quickshare.tv.protocol.TransferProgress
import com.quickshare.tv.protocol.formatByteSize
import com.quickshare.tv.protocol.formatSpeedMbPerSec
import com.quickshare.tv.ui.components.AlertExclamationIcon
import com.quickshare.tv.ui.components.DeviceTypeIcon
import com.quickshare.tv.ui.components.FileGlyphIcon
import com.quickshare.tv.ui.components.PixelCard
import com.quickshare.tv.ui.components.PixelProgressBar
import com.quickshare.tv.ui.components.TrashIcon
import com.quickshare.tv.ui.components.darkOutlinedButtonBorder
import com.quickshare.tv.ui.components.darkOutlinedButtonColors
import com.quickshare.tv.ui.theme.PixelAvatarBg
import com.quickshare.tv.ui.theme.PixelAvatarIcon
import com.quickshare.tv.ui.theme.PixelButtonContainer
import com.quickshare.tv.ui.theme.PixelButtonContent
import com.quickshare.tv.ui.theme.PixelButtonFocused
import com.quickshare.tv.ui.theme.PixelButtonSecondary
import com.quickshare.tv.ui.theme.PixelButtonSecondaryContent
import com.quickshare.tv.ui.theme.PixelIconBadge
import com.quickshare.tv.ui.theme.PixelPillActive
import com.quickshare.tv.ui.theme.StatusError
import com.quickshare.tv.ui.theme.StatusErrorBorder
import com.quickshare.tv.ui.theme.StatusErrorContainer
import com.quickshare.tv.ui.theme.StatusSuccess
import com.quickshare.tv.ui.theme.TvBorderFocused
import com.quickshare.tv.ui.theme.TvOnSurface
import com.quickshare.tv.ui.theme.TvOnSurfaceMuted
import com.quickshare.tv.ui.theme.TvSurfaceVariant
import java.text.DateFormat
import java.util.Date

@Composable
internal fun PixelIncomingTransferCard(
    request: IncomingTransferRequest,
    acceptFocusRequester: FocusRequester,
    receiveTabFocus: FocusRequester,
    sendTabFocus: FocusRequester,
    onAccept: () -> Unit,
    onAcceptAndTrust: () -> Unit,
    onDecline: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(TvSurfaceVariant)
            .border(1.5.dp, StatusSuccess.copy(alpha = 0.8f), RoundedCornerShape(24.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(PixelAvatarBg),
                        contentAlignment = Alignment.Center
                    ) {
                        DeviceTypeIcon(
                            deviceType = request.senderDeviceType,
                            tint = PixelAvatarIcon,
                            size = 24.dp
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${request.senderName} wants to share",
                            style = MaterialTheme.typography.titleLarge,
                            color = TvOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val fileSummary = if (request.files.size == 1) {
                            "${request.files.first().name} • ${formatByteSize(request.totalBytes)}"
                        } else {
                            "${request.files.size} files • ${formatByteSize(request.totalBytes)}"
                        }
                        Text(
                            text = fileSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvOnSurfaceMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PixelIconBadge)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "PIN",
                        style = MaterialTheme.typography.labelMedium,
                        color = TvOnSurfaceMuted
                    )
                    Text(
                        text = request.pinCode,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 3.sp,
                        color = TvOnSurface
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onAccept,
                    modifier = Modifier
                        .focusRequester(acceptFocusRequester)
                        .focusProperties { left = receiveTabFocus },
                    shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                    colors = ButtonDefaults.colors(
                        containerColor = PixelButtonContainer,
                        contentColor = PixelButtonContent,
                        focusedContainerColor = PixelButtonFocused,
                        focusedContentColor = PixelButtonContent
                    ),
                    border = ButtonDefaults.border(
                        focusedBorder = Border(
                            border = BorderStroke(1.5.dp, TvBorderFocused),
                            shape = RoundedCornerShape(50)
                        )
                    )
                ) {
                    Text("Accept", style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = onAcceptAndTrust,
                    shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                    colors = ButtonDefaults.colors(
                        containerColor = PixelButtonSecondary,
                        contentColor = PixelButtonSecondaryContent,
                        focusedContainerColor = PixelButtonFocused,
                        focusedContentColor = PixelButtonContent
                    ),
                    border = ButtonDefaults.border(
                        focusedBorder = Border(
                            border = BorderStroke(1.5.dp, TvBorderFocused),
                            shape = RoundedCornerShape(50)
                        )
                    )
                ) {
                    Text("Accept & Always Trust", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onDecline,
                    modifier = Modifier.focusProperties { right = sendTabFocus },
                    shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                    colors = darkOutlinedButtonColors(),
                    border = darkOutlinedButtonBorder()
                ) {
                    Text("Decline", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
internal fun PixelActiveReceiveCard(
    progress: TransferProgress,
    receiveTabFocus: FocusRequester,
    onCancel: () -> Unit
) {
    PixelCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Receiving from ${progress.senderName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TvOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${formatSpeedMbPerSec(progress.bytesPerSecond)} • ${(progress.fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    color = StatusSuccess
                )
            }
            Text(
                text = "${progress.currentFileName} • ${formatByteSize(progress.bytesTransferred)} / ${formatByteSize(progress.totalBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = TvOnSurfaceMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    PixelProgressBar(fraction = progress.fraction, barColor = StatusSuccess)
                }
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.focusProperties { left = receiveTabFocus },
                    shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                    colors = darkOutlinedButtonColors(),
                    border = darkOutlinedButtonBorder()
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
internal fun PixelActiveSendCard(
    sendState: SendState,
    receiveTabFocus: FocusRequester,
    sendTabFocus: FocusRequester?,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val actionFocusModifier = Modifier.focusProperties {
        left = receiveTabFocus
        if (sendTabFocus != null) {
            right = sendTabFocus
        }
    }

    if (sendState is SendState.Failed) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(StatusErrorContainer)
                .border(1.5.dp, StatusErrorBorder, RoundedCornerShape(22.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(PixelIconBadge),
                        contentAlignment = Alignment.Center
                    ) {
                        AlertExclamationIcon(tint = TvOnSurface, size = 18.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Transfer failed • ${sendState.targetName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = StatusError,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = sendState.reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvOnSurfaceMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = actionFocusModifier,
                    shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                    colors = darkOutlinedButtonColors(),
                    border = darkOutlinedButtonBorder()
                ) {
                    Text("Dismiss")
                }
            }
        }
        return
    }

    PixelCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (sendState) {
                is SendState.Connecting -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Connecting to ${sendState.targetName}…",
                                style = MaterialTheme.typography.titleMedium,
                                color = TvOnSurface
                            )
                            Text(
                                text = sendState.fileName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TvOnSurfaceMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = actionFocusModifier,
                            shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                            colors = darkOutlinedButtonColors(),
                            border = darkOutlinedButtonBorder()
                        ) {
                            Text("Cancel")
                        }
                    }
                }

                is SendState.WaitingForAcceptance -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Waiting for ${sendState.targetName}…",
                                style = MaterialTheme.typography.titleMedium,
                                color = TvOnSurface
                            )
                            Text(
                                text = "${sendState.fileName} • PIN ${sendState.pinCode}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = StatusSuccess,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = actionFocusModifier,
                            shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                            colors = darkOutlinedButtonColors(),
                            border = darkOutlinedButtonBorder()
                        ) {
                            Text("Cancel")
                        }
                    }
                }

                is SendState.Sending -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Sending to ${sendState.targetName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = TvOnSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${(sendState.fraction * 100).toInt()}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = StatusSuccess
                        )
                    }
                    Text(
                        text = "${sendState.fileName} • ${formatByteSize(sendState.bytesSent)} / ${formatByteSize(sendState.totalBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TvOnSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            PixelProgressBar(fraction = sendState.fraction, barColor = StatusSuccess)
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = actionFocusModifier,
                            shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                            colors = darkOutlinedButtonColors(),
                            border = darkOutlinedButtonBorder()
                        ) {
                            Text("Cancel")
                        }
                    }
                }

                is SendState.Completed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sent ${sendState.fileName} to ${sendState.targetName}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = StatusSuccess,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = actionFocusModifier,
                            shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                            colors = darkOutlinedButtonColors(),
                            border = darkOutlinedButtonBorder()
                        ) {
                            Text("Done")
                        }
                    }
                }

                is SendState.Failed,
                SendState.Idle -> Unit
            }
        }
    }
}

@Composable
internal fun PixelTransferHistoryRow(
    entry: TransferHistoryEntry,
    openFocus: FocusRequester,
    deleteFocus: FocusRequester,
    upFocus: FocusRequester,
    downFocus: FocusRequester,
    sendTabFocus: FocusRequester,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val dateText = remember(entry.timestampMillis) {
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(entry.timestampMillis))
    }
    val isCompleted = entry.status == TransferHistoryStatus.COMPLETED
    val hasOpenAction = isCompleted && !entry.contentUri.isNullOrBlank()
    val isApk = isCompleted && (
        entry.mimeType.equals("application/vnd.android.package-archive", ignoreCase = true) ||
            entry.fileName.endsWith(".apk", ignoreCase = true)
        )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(TvSurfaceVariant)
            .then(
                if (!isCompleted) {
                    Modifier.border(1.dp, StatusErrorBorder.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(PixelIconBadge),
                contentAlignment = Alignment.Center
            ) {
                if (isCompleted) {
                    FileGlyphIcon(isApk = isApk, tint = TvOnSurface, size = 18.dp)
                } else {
                    AlertExclamationIcon(tint = TvOnSurface, size = 18.dp)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.fileName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TvOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = if (isCompleted) {
                    buildString {
                        append("Completed • ")
                        append(formatByteSize(entry.size))
                        if (entry.senderName.isNotBlank()) {
                            append(" • ")
                            append(entry.senderName)
                        }
                        append(" • ")
                        append(dateText)
                    }
                } else {
                    buildString {
                        append("Failed")
                        if (!entry.errorReason.isNullOrBlank()) {
                            append(" • ")
                            append(entry.errorReason)
                        }
                        append(" • ")
                        append(dateText)
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isCompleted) TvOnSurfaceMuted else StatusError,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasOpenAction) {
                    Surface(
                        onClick = onOpen,
                        modifier = Modifier
                            .focusRequester(openFocus)
                            .focusProperties {
                                up = upFocus
                                down = downFocus
                                right = deleteFocus
                            },
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = PixelPillActive,
                            contentColor = TvOnSurface,
                            focusedContainerColor = PixelButtonFocused,
                            focusedContentColor = PixelButtonContent
                        ),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(
                                border = BorderStroke(1.5.dp, TvBorderFocused),
                                shape = RoundedCornerShape(50)
                            )
                        )
                    ) {
                        Text(
                            text = if (isApk) "Install" else "Open",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // Direct delete button (deletes saved file + removes from transfer history)
                Surface(
                    onClick = onDelete,
                    modifier = Modifier
                        .focusRequester(deleteFocus)
                        .focusProperties {
                            up = upFocus
                            down = downFocus
                            if (hasOpenAction) {
                                left = openFocus
                            }
                            right = sendTabFocus
                        },
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = PixelIconBadge,
                        contentColor = TvOnSurfaceMuted,
                        focusedContainerColor = PixelButtonFocused,
                        focusedContentColor = PixelButtonContent
                    ),
                    border = ClickableSurfaceDefaults.border(
                        focusedBorder = Border(
                            border = BorderStroke(1.5.dp, TvBorderFocused),
                            shape = RoundedCornerShape(50)
                        )
                    )
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        TrashIcon(tint = LocalContentColor.current, size = 15.dp)
                    }
                }
            }
        }
    }
}
