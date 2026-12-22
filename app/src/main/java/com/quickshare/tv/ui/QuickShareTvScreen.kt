package com.quickshare.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.quickshare.tv.DownloadFolderConfig
import com.quickshare.tv.protocol.BleReceiverStatus
import com.quickshare.tv.protocol.BleStatus
import com.quickshare.tv.protocol.DeviceType
import com.quickshare.tv.protocol.DiscoveredDevice
import com.quickshare.tv.protocol.ReceiverUiState
import com.quickshare.tv.protocol.SendState
import com.quickshare.tv.protocol.TransferHistoryEntry
import com.quickshare.tv.protocol.TransferHistoryStatus
import com.quickshare.tv.ui.components.PixelHeaderBar
import com.quickshare.tv.ui.components.QuickShareTab
import com.quickshare.tv.ui.theme.QuickShareTVTheme
import com.quickshare.tv.ui.theme.TvBackground

@Composable
internal fun QuickShareTvScreen(
    receiverState: ReceiverUiState,
    bleStatus: BleStatus,
    isScanning: Boolean,
    discoveredDevices: List<DiscoveredDevice>,
    sendState: SendState,
    autoStartOnBoot: Boolean,
    autoAcceptAll: Boolean,
    favoriteDevices: List<String>,
    downloadFolderConfig: DownloadFolderConfig,
    onToggleAutoStartOnBoot: () -> Unit,
    onToggleAutoAcceptAll: () -> Unit,
    onSelectDownloadPreset: (String) -> Unit,
    onRemoveFavoriteDevice: (String) -> Unit,
    onClearTrustedDevices: () -> Unit,
    onToggleReceiver: () -> Unit,
    onRespondTransfer: (transferId: String, accept: Boolean) -> Unit,
    onAcceptAndTrustTransfer: (transferId: String, senderName: String) -> Unit,
    onCancelActiveReceive: () -> Unit,
    onOpenTransferEntry: (TransferHistoryEntry) -> Unit,
    onDeleteTransferEntry: (TransferHistoryEntry) -> Unit,
    onClearTransferHistory: () -> Unit,
    onToggleScan: () -> Unit,
    onResetDiscoveredDevices: () -> Unit,
    onSelectDeviceToSend: (DiscoveredDevice) -> Unit,
    onCancelSend: () -> Unit,
    initialTab: QuickShareTab = QuickShareTab.RECEIVE,
    onDismissSendStatus: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(initialTab) }
    var showPixelWorkaroundDialog by remember { mutableStateOf(false) }
    var showDownloadFolderDialog by remember { mutableStateOf(false) }
    var dismissedErrorId by rememberSaveable { mutableStateOf(0L) }
    val primaryActionFocus = remember { FocusRequester() }
    val acceptButtonFocus = remember { FocusRequester() }
    val receiveTabFocus = remember { FocusRequester() }
    val sendTabFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { primaryActionFocus.requestFocus() }
    }

    LaunchedEffect(receiverState.pendingTransfer?.transferId) {
        if (receiverState.pendingTransfer != null) {
            selectedTab = QuickShareTab.RECEIVE
            runCatching { acceptButtonFocus.requestFocus() }
        }
    }

    val ownDeviceName = receiverState.deviceName.ifBlank { "Google TV" }
    val activeTransferErrorPopup = receiverState.lastError?.takeIf {
        receiverState.lastErrorId != 0L && receiverState.lastErrorId != dismissedErrorId
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 44.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PixelHeaderBar(
                selectedTab = selectedTab,
                receiveTabFocus = receiveTabFocus,
                sendTabFocus = sendTabFocus,
                onSelectTab = { selectedTab = it }
            )

            // Incoming share confirmation always surfaces cleanly on top
            receiverState.pendingTransfer?.let { request ->
                PixelIncomingTransferCard(
                    request = request,
                    acceptFocusRequester = acceptButtonFocus,
                    receiveTabFocus = receiveTabFocus,
                    sendTabFocus = sendTabFocus,
                    onAccept = { onRespondTransfer(request.transferId, true) },
                    onAcceptAndTrust = {
                        onAcceptAndTrustTransfer(request.transferId, request.senderName)
                    },
                    onDecline = { onRespondTransfer(request.transferId, false) }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (selectedTab) {
                    QuickShareTab.RECEIVE -> {
                        ReceiveTabContent(
                            ownDeviceName = ownDeviceName,
                            receiverState = receiverState,
                            autoStartOnBoot = autoStartOnBoot,
                            autoAcceptAll = autoAcceptAll,
                            favoriteDevices = favoriteDevices,
                            downloadFolderLabel = downloadFolderConfig.displayLabel,
                            primaryActionFocus = primaryActionFocus,
                            receiveTabFocus = receiveTabFocus,
                            sendTabFocus = sendTabFocus,
                            onToggleReceiver = onToggleReceiver,
                            onToggleAutoStartOnBoot = onToggleAutoStartOnBoot,
                            onToggleAutoAcceptAll = onToggleAutoAcceptAll,
                            onOpenDownloadFolderPicker = { showDownloadFolderDialog = true },
                            onOpenPixelWorkaround = { showPixelWorkaroundDialog = true },
                            onRemoveFavoriteDevice = onRemoveFavoriteDevice,
                            onClearTrustedDevices = onClearTrustedDevices,
                            onCancelActiveReceive = onCancelActiveReceive,
                            onOpenTransferEntry = onOpenTransferEntry,
                            onDeleteTransferEntry = onDeleteTransferEntry,
                            onClearTransferHistory = onClearTransferHistory
                        )
                    }

                    QuickShareTab.SEND -> {
                        SendTabContent(
                            ownDeviceName = ownDeviceName,
                            isReceiving = receiverState.isRunning,
                            bleReceiverStatus = receiverState.bleReceiverStatus,
                            bleStatus = bleStatus,
                            isScanning = isScanning,
                            discoveredDevices = discoveredDevices,
                            sendState = sendState,
                            receiveTabFocus = receiveTabFocus,
                            sendTabFocus = sendTabFocus,
                            onToggleScan = onToggleScan,
                            onResetDiscoveredDevices = onResetDiscoveredDevices,
                            onSelectDevice = onSelectDeviceToSend,
                            onCancelSend = onCancelSend,
                            onDismissSendStatus = onDismissSendStatus
                        )
                    }
                }
            }
        }

        if (showDownloadFolderDialog) {
            PixelDownloadFolderDialog(
                currentConfig = downloadFolderConfig,
                onSelectFolder = { relativePath ->
                    onSelectDownloadPreset(relativePath)
                    showDownloadFolderDialog = false
                },
                onDismiss = { showDownloadFolderDialog = false }
            )
        } else if (showPixelWorkaroundDialog) {
            PixelWorkaroundDialog(
                onDismiss = { showPixelWorkaroundDialog = false }
            )
        } else if (activeTransferErrorPopup != null) {
            PixelTransferFailedDialog(
                message = activeTransferErrorPopup,
                onDismiss = { dismissedErrorId = receiverState.lastErrorId }
            )
        }
    }
}

@Preview(device = "id:tv_1080p", showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun QuickShareTvReceivePreview() {
    QuickShareTVTheme {
        QuickShareTvScreen(
            receiverState = ReceiverUiState(
                isRunning = true,
                deviceName = "Living Room TV",
                statusMessage = "Ready to receive",
                bleReceiverStatus = BleReceiverStatus.Advertising,
                downloadFolderLabel = "/Downloads/",
                transferHistory = listOf(
                    TransferHistoryEntry(
                        id = "content://downloads/1",
                        fileName = "SmartTube_beta.apk",
                        senderName = "Pixel 10 Pro XL",
                        size = 42_500_000L,
                        mimeType = "application/vnd.android.package-archive",
                        contentUri = "content://downloads/1",
                        timestampMillis = 1_732_600_000_000L,
                        status = TransferHistoryStatus.COMPLETED
                    ),
                    TransferHistoryEntry(
                        id = "failed_2",
                        fileName = "Vacation_4K.mp4",
                        senderName = "Galaxy Tab A9+",
                        size = 0L,
                        timestampMillis = 1_732_596_000_000L,
                        status = TransferHistoryStatus.FAILED,
                        errorReason = "Connection lost"
                    )
                )
            ),
            bleStatus = BleStatus.Idle,
            isScanning = false,
            discoveredDevices = emptyList(),
            sendState = SendState.Idle,
            autoStartOnBoot = true,
            autoAcceptAll = false,
            favoriteDevices = listOf("Pixel 10 Pro XL", "Galaxy Tab A9+"),
            downloadFolderConfig = DownloadFolderConfig(),
            onToggleAutoStartOnBoot = {},
            onToggleAutoAcceptAll = {},
            onSelectDownloadPreset = {},
            onRemoveFavoriteDevice = {},
            onClearTrustedDevices = {},
            onToggleReceiver = {},
            onRespondTransfer = { _, _ -> },
            onAcceptAndTrustTransfer = { _, _ -> },
            onCancelActiveReceive = {},
            onOpenTransferEntry = {},
            onDeleteTransferEntry = {},
            onClearTransferHistory = {},
            onToggleScan = {},
            onResetDiscoveredDevices = {},
            onSelectDeviceToSend = {},
            onCancelSend = {},
            onDismissSendStatus = {},
            initialTab = QuickShareTab.RECEIVE
        )
    }
}

@Preview(device = "id:tv_1080p", showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun QuickShareTvSendPreview() {
    QuickShareTVTheme {
        QuickShareTvScreen(
            receiverState = ReceiverUiState(
                isRunning = true,
                deviceName = "Living Room TV",
                bleReceiverStatus = BleReceiverStatus.Advertising
            ),
            bleStatus = BleStatus.Advertising,
            isScanning = true,
            discoveredDevices = listOf(
                DiscoveredDevice("svc1", "PIX1", "Pixel 10 Pro", DeviceType.PHONE, "192.168.1.18", 41235),
                DiscoveredDevice("svc2", "TAB1", "Galaxy Tab A9+", DeviceType.TABLET, "192.168.1.12", 41234),
                DiscoveredDevice("svc3", "LAP1", "Chromebook", DeviceType.COMPUTER_OR_TV, "192.168.1.20", 41236),
                DiscoveredDevice("svc4", "PIX2", "Pixel 9", DeviceType.PHONE, "192.168.1.21", 41237),
                DiscoveredDevice("svc5", "TV02", "Bedroom TV", DeviceType.COMPUTER_OR_TV, "192.168.1.22", 41238),
                DiscoveredDevice("svc6", "TAB2", "Pixel Tablet", DeviceType.TABLET, "192.168.1.23", 41239),
                DiscoveredDevice("svc7", "PHN3", "Galaxy S25", DeviceType.PHONE, "192.168.1.24", 41240)
            ),
            sendState = SendState.Idle,
            autoStartOnBoot = true,
            autoAcceptAll = false,
            favoriteDevices = emptyList(),
            downloadFolderConfig = DownloadFolderConfig(),
            onToggleAutoStartOnBoot = {},
            onToggleAutoAcceptAll = {},
            onSelectDownloadPreset = {},
            onRemoveFavoriteDevice = {},
            onClearTrustedDevices = {},
            onToggleReceiver = {},
            onRespondTransfer = { _, _ -> },
            onAcceptAndTrustTransfer = { _, _ -> },
            onCancelActiveReceive = {},
            onOpenTransferEntry = {},
            onDeleteTransferEntry = {},
            onClearTransferHistory = {},
            onToggleScan = {},
            onResetDiscoveredDevices = {},
            onSelectDeviceToSend = {},
            onCancelSend = {},
            onDismissSendStatus = {},
            initialTab = QuickShareTab.SEND
        )
    }
}
