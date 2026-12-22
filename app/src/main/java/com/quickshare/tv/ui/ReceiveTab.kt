package com.quickshare.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.quickshare.tv.protocol.BleReceiverStatus
import com.quickshare.tv.protocol.ReceiverUiState
import com.quickshare.tv.protocol.TransferHistoryEntry
import com.quickshare.tv.protocol.TransferHistoryStatus
import com.quickshare.tv.ui.components.DeviceStatusToggles
import com.quickshare.tv.ui.components.FolderIcon
import com.quickshare.tv.ui.components.InfoCircleIcon
import com.quickshare.tv.ui.components.PixelCard
import com.quickshare.tv.ui.components.PixelCollapsibleCard
import com.quickshare.tv.ui.components.PixelSectionHeading
import com.quickshare.tv.ui.components.PixelSettingActionRow
import com.quickshare.tv.ui.components.PixelSettingToggleRow
import com.quickshare.tv.ui.components.PlayTriangleIcon
import com.quickshare.tv.ui.components.ReceiveTabIcon
import com.quickshare.tv.ui.components.StopSquareIcon
import com.quickshare.tv.ui.components.TvDeviceIcon
import com.quickshare.tv.ui.theme.PixelAvatarBg
import com.quickshare.tv.ui.theme.PixelAvatarIcon
import com.quickshare.tv.ui.theme.PixelButtonContainer
import com.quickshare.tv.ui.theme.PixelButtonContent
import com.quickshare.tv.ui.theme.PixelButtonFocused
import com.quickshare.tv.ui.theme.PixelIconBadge
import com.quickshare.tv.ui.theme.PixelSectionLabel
import com.quickshare.tv.ui.theme.PixelStopButtonContainer
import com.quickshare.tv.ui.theme.PixelStopButtonContent
import com.quickshare.tv.ui.theme.StatusError
import com.quickshare.tv.ui.theme.StatusErrorBorder
import com.quickshare.tv.ui.theme.TvBorderFocused
import com.quickshare.tv.ui.theme.TvOnSurface
import com.quickshare.tv.ui.theme.TvOnSurfaceMuted
import com.quickshare.tv.ui.theme.TvSurfaceFocused
import com.quickshare.tv.ui.theme.TvSurfaceVariant

@Composable
internal fun ReceiveTabContent(
    ownDeviceName: String,
    receiverState: ReceiverUiState,
    autoStartOnBoot: Boolean,
    autoAcceptAll: Boolean,
    favoriteDevices: List<String>,
    downloadFolderLabel: String,
    primaryActionFocus: FocusRequester,
    receiveTabFocus: FocusRequester,
    sendTabFocus: FocusRequester,
    onToggleReceiver: () -> Unit,
    onToggleAutoStartOnBoot: () -> Unit,
    onToggleAutoAcceptAll: () -> Unit,
    onOpenDownloadFolderPicker: () -> Unit,
    onOpenPixelWorkaround: () -> Unit,
    onRemoveFavoriteDevice: (String) -> Unit,
    onClearTrustedDevices: () -> Unit,
    onCancelActiveReceive: () -> Unit,
    onOpenTransferEntry: (TransferHistoryEntry) -> Unit,
    onDeleteTransferEntry: (TransferHistoryEntry) -> Unit,
    onClearTransferHistory: () -> Unit
) {
    val leftScroll = rememberScrollState()
    val rightScroll = rememberScrollState()
    val hasTransferError = receiverState.lastError != null

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        // Left column: You'll appear as (Start/Stop) + active transfer + always-expanded toggles
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .verticalScroll(leftScroll)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PixelSectionHeading("You’ll appear as")

            PixelCard(
                modifier = if (hasTransferError) {
                    Modifier.border(1.5.dp, StatusErrorBorder, RoundedCornerShape(24.dp))
                } else {
                    Modifier
                }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(PixelAvatarBg),
                                contentAlignment = Alignment.Center
                            ) {
                                TvDeviceIcon(tint = PixelAvatarIcon, size = 26.dp)
                            }

                            Text(
                                text = ownDeviceName,
                                style = MaterialTheme.typography.titleLarge,
                                color = TvOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        // Brighter Start button, calmer darker Stop button, crisp contrast in all states
                        Button(
                            onClick = onToggleReceiver,
                            modifier = Modifier
                                .focusRequester(primaryActionFocus)
                                .focusProperties { left = receiveTabFocus },
                            shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                            colors = ButtonDefaults.colors(
                                containerColor = if (receiverState.isRunning) {
                                    PixelStopButtonContainer
                                } else {
                                    PixelButtonContainer
                                },
                                contentColor = if (receiverState.isRunning) {
                                    PixelStopButtonContent
                                } else {
                                    PixelButtonContent
                                },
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (receiverState.isRunning) {
                                    StopSquareIcon(tint = LocalContentColor.current, size = 15.dp)
                                } else {
                                    PlayTriangleIcon(tint = LocalContentColor.current, size = 17.dp)
                                }
                                Text(
                                    text = if (receiverState.isRunning) "Stop" else "Start",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    DeviceStatusToggles(
                        broadcasting = receiverState.isRunning,
                        wifiReady = receiverState.isRunning,
                        bleReady = receiverState.isRunning &&
                            receiverState.bleReceiverStatus is BleReceiverStatus.Advertising,
                        modifier = Modifier.padding(start = 62.dp)
                    )

                    if (hasTransferError) {
                        Text(
                            text = "Transfer failed • ${receiverState.lastError}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = StatusError,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 62.dp)
                        )
                    }
                }
            }

            receiverState.activeTransfer?.let { progress ->
                PixelActiveReceiveCard(
                    progress = progress,
                    receiveTabFocus = receiveTabFocus,
                    onCancel = onCancelActiveReceive
                )
            }

            // Always-expanded settings toggles (no collapsible Options label, no static outer border)
            PixelCard(
                contentPadding = PaddingValues(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PixelSettingToggleRow(
                        title = "Auto-start on boot",
                        subtitle = "Keep receiver visible after TV restart",
                        checked = autoStartOnBoot,
                        modifier = Modifier.focusProperties { left = receiveTabFocus },
                        onClick = onToggleAutoStartOnBoot
                    )
                    PixelSettingToggleRow(
                        title = "Auto-Accept All",
                        subtitle = "Accept incoming shares without prompting",
                        checked = autoAcceptAll,
                        modifier = Modifier.focusProperties { left = receiveTabFocus },
                        onClick = onToggleAutoAcceptAll
                    )
                    PixelSettingActionRow(
                        title = "Download folder",
                        subtitle = downloadFolderLabel,
                        actionLabel = "Select Subfolder",
                        modifier = Modifier.focusProperties { left = receiveTabFocus },
                        leadingIcon = { FolderIcon(tint = TvOnSurfaceMuted, size = 20.dp) },
                        onClick = onOpenDownloadFolderPicker
                    )
                    PixelSettingActionRow(
                        title = "Pixel Quick Share Workaround",
                        subtitle = null,
                        actionLabel = "Info",
                        modifier = Modifier.focusProperties { left = receiveTabFocus },
                        leadingIcon = { InfoCircleIcon(tint = TvOnSurfaceMuted, size = 20.dp) },
                        onClick = onOpenPixelWorkaround
                    )
                }
            }
        }

        // Right column: Transfers + Trusted devices — top offset matches "You'll appear as" heading so card tops align
        BoxWithConstraints(
            modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight()
                .padding(top = 30.dp)
        ) {
            val availableHeightDp = (maxHeight.value - 8f).coerceAtLeast(0f)
            val estimatedTransfersHeightDp = if (receiverState.transferHistory.isEmpty()) {
                138f
            } else {
                76f + receiverState.transferHistory.size * 62f
            }
            val estimatedTrustedHeightDp = 70f + favoriteDevices.size.coerceAtLeast(1) * 44f
            val hasRoomForBoth =
                (estimatedTransfersHeightDp + 12f + estimatedTrustedHeightDp) <= availableHeightDp

            var transfersExpanded by rememberSaveable { mutableStateOf(true) }
            var trustedExpanded by rememberSaveable { mutableStateOf(true) }
            var trustedAutoCollapsed by rememberSaveable { mutableStateOf(false) }

            LaunchedEffect(hasRoomForBoth, transfersExpanded, receiverState.transferHistory.size) {
                if (!hasRoomForBoth && transfersExpanded) {
                    if (trustedExpanded) {
                        trustedExpanded = false
                        trustedAutoCollapsed = true
                    }
                } else if (hasRoomForBoth && trustedAutoCollapsed) {
                    trustedExpanded = true
                    trustedAutoCollapsed = false
                }
            }

            val transfersHeaderFocus = remember { FocusRequester() }
            val trustedHeaderFocus = remember { FocusRequester() }
            val clearHistoryFocus = remember { FocusRequester() }
            val removeAllTrustedFocus = remember { FocusRequester() }
            val rowFocusMap = remember { mutableMapOf<String, Pair<FocusRequester, FocusRequester>>() }
            val currentEntryIds = receiverState.transferHistory.mapTo(HashSet()) { it.id }
            rowFocusMap.keys.retainAll(currentEntryIds)
            val rowFocusPairs = receiverState.transferHistory.map { entry ->
                rowFocusMap.getOrPut(entry.id) { FocusRequester() to FocusRequester() }
            }
            var pendingFocusAfterDelete by remember { mutableStateOf<String?>(null) }
            var pendingFocusHeaderAfterDelete by remember { mutableStateOf(false) }

            fun primaryFocusForRow(index: Int): FocusRequester {
                val entry = receiverState.transferHistory[index]
                val (openFocus, deleteFocus) = rowFocusPairs[index]
                val hasOpen = entry.status == TransferHistoryStatus.COMPLETED &&
                    !entry.contentUri.isNullOrBlank()
                return if (hasOpen) openFocus else deleteFocus
            }

            LaunchedEffect(
                receiverState.transferHistory,
                pendingFocusAfterDelete,
                pendingFocusHeaderAfterDelete
            ) {
                val targetId = pendingFocusAfterDelete
                if (targetId != null) {
                    val targetIndex = receiverState.transferHistory.indexOfFirst { it.id == targetId }
                    if (targetIndex >= 0) {
                        runCatching { primaryFocusForRow(targetIndex).requestFocus() }
                    } else {
                        runCatching { transfersHeaderFocus.requestFocus() }
                    }
                    pendingFocusAfterDelete = null
                } else if (pendingFocusHeaderAfterDelete) {
                    runCatching { transfersHeaderFocus.requestFocus() }
                    pendingFocusHeaderAfterDelete = false
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rightScroll)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PixelCollapsibleCard(
                    title = "Transfers",
                    badgeText = if (receiverState.transferHistory.isEmpty()) {
                        downloadFolderLabel
                    } else {
                        "${receiverState.transferHistory.size} • $downloadFolderLabel"
                    },
                    expanded = transfersExpanded,
                    headerModifier = Modifier
                        .focusRequester(transfersHeaderFocus)
                        .focusProperties {
                            right = if (receiverState.transferHistory.isNotEmpty()) {
                                clearHistoryFocus
                            } else {
                                sendTabFocus
                            }
                            down = if (transfersExpanded && receiverState.transferHistory.isNotEmpty()) {
                                primaryFocusForRow(0)
                            } else {
                                trustedHeaderFocus
                            }
                        },
                    headerAction = if (receiverState.transferHistory.isNotEmpty()) {
                        {
                            Surface(
                                onClick = {
                                    pendingFocusAfterDelete = null
                                    pendingFocusHeaderAfterDelete = true
                                    runCatching { transfersHeaderFocus.requestFocus() }
                                    onClearTransferHistory()
                                },
                                modifier = Modifier
                                    .focusRequester(clearHistoryFocus)
                                    .focusProperties {
                                        left = transfersHeaderFocus
                                        right = sendTabFocus
                                        down = if (transfersExpanded && receiverState.transferHistory.isNotEmpty()) {
                                            primaryFocusForRow(0)
                                        } else {
                                            trustedHeaderFocus
                                        }
                                    },
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = TvSurfaceVariant,
                                    contentColor = TvOnSurface,
                                    focusedContainerColor = PixelButtonFocused,
                                    focusedContentColor = PixelButtonContent
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border.None,
                                    focusedBorder = Border(
                                        border = BorderStroke(1.5.dp, TvBorderFocused),
                                        shape = RoundedCornerShape(50)
                                    )
                                )
                            ) {
                                Text(
                                    text = "Clear history",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    } else {
                        null
                    },
                    onToggle = {
                        val next = !transfersExpanded
                        transfersExpanded = next
                        if (next && !hasRoomForBoth && trustedExpanded) {
                            trustedExpanded = false
                            trustedAutoCollapsed = true
                        }
                    },
                    bodyPadding = PaddingValues(12.dp)
                ) {
                    if (receiverState.transferHistory.isEmpty()) {
                        // Compact 1-item-deep empty state
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(TvSurfaceVariant)
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(PixelIconBadge),
                                contentAlignment = Alignment.Center
                            ) {
                                ReceiveTabIcon(tint = TvOnSurfaceMuted, size = 18.dp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "No transfers yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TvOnSurfaceMuted
                                )
                                Text(
                                    text = "Completed and failed transfers save to $downloadFolderLabel",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PixelSectionLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            receiverState.transferHistory.forEachIndexed { index, entry ->
                                key(entry.id) {
                                    val (openFocus, deleteFocus) = rowFocusPairs[index]
                                    val upTarget = if (index == 0) {
                                        transfersHeaderFocus
                                    } else {
                                        primaryFocusForRow(index - 1)
                                    }
                                    val downTarget = if (index + 1 < receiverState.transferHistory.size) {
                                        primaryFocusForRow(index + 1)
                                    } else {
                                        trustedHeaderFocus
                                    }
                                    PixelTransferHistoryRow(
                                        entry = entry,
                                        openFocus = openFocus,
                                        deleteFocus = deleteFocus,
                                        upFocus = upTarget,
                                        downFocus = downTarget,
                                        sendTabFocus = sendTabFocus,
                                        onOpen = { onOpenTransferEntry(entry) },
                                        onDelete = {
                                            val nextIndex = when {
                                                index + 1 < receiverState.transferHistory.size -> index + 1
                                                index > 0 -> index - 1
                                                else -> -1
                                            }
                                            if (nextIndex >= 0) {
                                                pendingFocusAfterDelete = receiverState.transferHistory[nextIndex].id
                                                pendingFocusHeaderAfterDelete = false
                                                runCatching { primaryFocusForRow(nextIndex).requestFocus() }
                                            } else {
                                                pendingFocusAfterDelete = null
                                                pendingFocusHeaderAfterDelete = true
                                                runCatching { transfersHeaderFocus.requestFocus() }
                                            }
                                            onDeleteTransferEntry(entry)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                PixelCollapsibleCard(
                    title = "Trusted devices",
                    badgeText = "${favoriteDevices.size} trusted",
                    expanded = trustedExpanded,
                    headerModifier = Modifier
                        .focusRequester(trustedHeaderFocus)
                        .focusProperties {
                            right = if (favoriteDevices.isNotEmpty()) {
                                removeAllTrustedFocus
                            } else {
                                sendTabFocus
                            }
                            up = if (transfersExpanded && receiverState.transferHistory.isNotEmpty()) {
                                primaryFocusForRow(receiverState.transferHistory.lastIndex)
                            } else {
                                transfersHeaderFocus
                            }
                        },
                    headerAction = if (favoriteDevices.isNotEmpty()) {
                        {
                            Surface(
                                onClick = {
                                    runCatching { trustedHeaderFocus.requestFocus() }
                                    onClearTrustedDevices()
                                },
                                modifier = Modifier
                                    .focusRequester(removeAllTrustedFocus)
                                    .focusProperties {
                                        left = trustedHeaderFocus
                                        right = sendTabFocus
                                        up = if (transfersExpanded && receiverState.transferHistory.isNotEmpty()) {
                                            primaryFocusForRow(receiverState.transferHistory.lastIndex)
                                        } else {
                                            transfersHeaderFocus
                                        }
                                    },
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = TvSurfaceVariant,
                                    contentColor = TvOnSurface,
                                    focusedContainerColor = PixelButtonFocused,
                                    focusedContentColor = PixelButtonContent
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border.None,
                                    focusedBorder = Border(
                                        border = BorderStroke(1.5.dp, TvBorderFocused),
                                        shape = RoundedCornerShape(50)
                                    )
                                )
                            ) {
                                Text(
                                    text = "Remove all",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    } else {
                        null
                    },
                    onToggle = {
                        val next = !trustedExpanded
                        trustedExpanded = next
                        trustedAutoCollapsed = false
                        if (next && !hasRoomForBoth && transfersExpanded) {
                            transfersExpanded = false
                        }
                    },
                    bodyPadding = PaddingValues(12.dp)
                ) {
                    if (favoriteDevices.isEmpty()) {
                        // Compact 1-item-deep empty state
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(TvSurfaceVariant)
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "No trusted devices yet. Choose “Accept & Always Trust” on an incoming share.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TvOnSurfaceMuted
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            favoriteDevices.forEach { trustedName ->
                                Surface(
                                    onClick = { onRemoveFavoriteDevice(trustedName) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusProperties { right = sendTabFocus },
                                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
                                    colors = ClickableSurfaceDefaults.colors(
                                        containerColor = TvSurfaceVariant,
                                        focusedContainerColor = TvSurfaceFocused
                                    ),
                                    border = ClickableSurfaceDefaults.border(
                                        focusedBorder = Border(
                                            border = BorderStroke(1.5.dp, TvBorderFocused),
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = trustedName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = TvOnSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Remove",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TvOnSurfaceMuted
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
