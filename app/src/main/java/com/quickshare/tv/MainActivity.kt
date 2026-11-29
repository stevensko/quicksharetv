package com.quickshare.tv

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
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
import com.quickshare.tv.protocol.BleReceiverStatus
import com.quickshare.tv.protocol.BleStatus
import com.quickshare.tv.protocol.DeviceType
import com.quickshare.tv.protocol.DiscoveredDevice
import com.quickshare.tv.protocol.IncomingTransferRequest
import com.quickshare.tv.protocol.QuickShareBleTrigger
import com.quickshare.tv.protocol.QuickShareSender
import com.quickshare.tv.protocol.ReceiverUiState
import com.quickshare.tv.protocol.SendState
import com.quickshare.tv.protocol.TransferHistoryEntry
import com.quickshare.tv.protocol.TransferHistoryStatus
import com.quickshare.tv.protocol.TransferProgress
import com.quickshare.tv.protocol.formatByteSize
import com.quickshare.tv.protocol.formatSpeedMbPerSec
import com.quickshare.tv.ui.components.AlertExclamationIcon
import com.quickshare.tv.ui.components.BluetoothSymbolIcon
import com.quickshare.tv.ui.components.ChevronIcon
import com.quickshare.tv.ui.components.DeviceTypeIcon
import com.quickshare.tv.ui.components.FileGlyphIcon
import com.quickshare.tv.ui.components.FolderIcon
import com.quickshare.tv.ui.components.InfoCircleIcon
import com.quickshare.tv.ui.components.PlayTriangleIcon
import com.quickshare.tv.ui.components.ReceiveTabIcon
import com.quickshare.tv.ui.components.ScanWavesIcon
import com.quickshare.tv.ui.components.SendTabIcon
import com.quickshare.tv.ui.components.StopSquareIcon
import com.quickshare.tv.ui.components.TrashIcon
import com.quickshare.tv.ui.components.TvDeviceIcon
import com.quickshare.tv.ui.theme.PixelAvatarBg
import com.quickshare.tv.ui.theme.PixelAvatarIcon
import com.quickshare.tv.ui.theme.PixelButtonContainer
import com.quickshare.tv.ui.theme.PixelButtonContent
import com.quickshare.tv.ui.theme.PixelButtonFocused
import com.quickshare.tv.ui.theme.PixelButtonSecondary
import com.quickshare.tv.ui.theme.PixelButtonSecondaryContent
import com.quickshare.tv.ui.theme.PixelIconBadge
import com.quickshare.tv.ui.theme.PixelPillActive
import com.quickshare.tv.ui.theme.PixelSectionLabel
import com.quickshare.tv.ui.theme.PixelStopButtonContainer
import com.quickshare.tv.ui.theme.PixelStopButtonContent
import com.quickshare.tv.ui.theme.PixelToggleOffThumb
import com.quickshare.tv.ui.theme.PixelToggleOffTrack
import com.quickshare.tv.ui.theme.PixelToggleOnThumb
import com.quickshare.tv.ui.theme.PixelToggleOnTrack
import com.quickshare.tv.ui.theme.QuickShareTVTheme
import com.quickshare.tv.ui.theme.StatusError
import com.quickshare.tv.ui.theme.StatusErrorBorder
import com.quickshare.tv.ui.theme.StatusErrorContainer
import com.quickshare.tv.ui.theme.StatusSuccess
import com.quickshare.tv.ui.theme.TvBackground
import com.quickshare.tv.ui.theme.TvBorderFocused
import com.quickshare.tv.ui.theme.TvBorderSubtle
import com.quickshare.tv.ui.theme.TvOnSurface
import com.quickshare.tv.ui.theme.TvOnSurfaceMuted
import com.quickshare.tv.ui.theme.TvSurface
import com.quickshare.tv.ui.theme.TvSurfaceFocused
import com.quickshare.tv.ui.theme.TvSurfaceVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private enum class QuickShareTab {
    RECEIVE,
    SEND
}

class MainActivity : ComponentActivity() {

    private lateinit var bleTrigger: QuickShareBleTrigger
    private lateinit var sender: QuickShareSender

    private var pendingSendTarget: DiscoveredDevice? = null
    private var pendingActionAfterPermission: (() -> Unit)? = null
    private var bleTriggerPausedForSend: Boolean = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        bleTrigger.refreshCompatibility()
        val action = pendingActionAfterPermission
        pendingActionAfterPermission = null
        action?.invoke()
    }

    private val openDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val target = pendingSendTarget
        pendingSendTarget = null
        if (uri != null && target != null) {
            val localName = QuickShareService.resolveDeviceName(this)
            sender.sendFile(target, uri, localName)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        TrustedDevicesStore.ensureInitialized(this)
        TransferHistoryStore.ensureInitialized(this)
        QuickShareService.loadInitialState(this)
        bleTrigger = QuickShareBleTrigger(this)
        sender = QuickShareSender(
            context = this,
            scope = lifecycleScope,
            isSelfAdvertisement = QuickShareService::isLocalAdvertisement,
            onTransferActiveChanged = { active ->
                if (active) {
                    QuickShareService.onOutboundTransferStarted()
                    if (bleTrigger.status.value is BleStatus.Advertising) {
                        bleTriggerPausedForSend = true
                        bleTrigger.stop()
                    }
                } else {
                    QuickShareService.onOutboundTransferEnded()
                    if (bleTriggerPausedForSend) {
                        bleTriggerPausedForSend = false
                        if (sender.isScanning.value) {
                            bleTrigger.start()
                        }
                    }
                }
            }
        )

        bleTrigger.refreshCompatibility()
        requestStartupPermissionsIfNeeded()

        setContent {
            QuickShareTVTheme {
                val receiverState by QuickShareService.state.collectAsStateWithLifecycle()
                val bleStatus by bleTrigger.status.collectAsStateWithLifecycle()
                val isScanning by sender.isScanning.collectAsStateWithLifecycle()
                val discoveredDevices by sender.discoveredDevices.collectAsStateWithLifecycle()
                val sendState by sender.sendState.collectAsStateWithLifecycle()
                val autoAcceptAll by TrustedDevicesStore.autoAcceptAll.collectAsStateWithLifecycle()
                val favoriteDevices by TrustedDevicesStore.favoriteDevices.collectAsStateWithLifecycle()
                var autoStartOnBoot by remember {
                    mutableStateOf(QuickSharePrefs.isAutoStartOnBootEnabled(this@MainActivity))
                }
                var downloadFolderConfig by remember {
                    mutableStateOf(QuickSharePrefs.getDownloadFolder(this@MainActivity))
                }

                LaunchedEffect(receiverState.downloadFolderLabel) {
                    downloadFolderConfig = QuickSharePrefs.getDownloadFolder(this@MainActivity)
                }

                LaunchedEffect(receiverState.isRunning, receiverState.port, receiverState.endpointId) {
                    if (receiverState.isRunning) {
                        sender.pruneSelfDevices()
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape
                ) {
                    QuickShareTvScreen(
                        receiverState = receiverState,
                        bleStatus = bleStatus,
                        isScanning = isScanning,
                        discoveredDevices = discoveredDevices,
                        sendState = sendState,
                        autoStartOnBoot = autoStartOnBoot,
                        autoAcceptAll = autoAcceptAll,
                        favoriteDevices = favoriteDevices.sortedWith(String.CASE_INSENSITIVE_ORDER),
                        downloadFolderConfig = downloadFolderConfig,
                        onToggleAutoStartOnBoot = {
                            val next = !autoStartOnBoot
                            autoStartOnBoot = next
                            QuickSharePrefs.setAutoStartOnBootEnabled(this@MainActivity, next)
                        },
                        onToggleAutoAcceptAll = {
                            TrustedDevicesStore.setAutoAcceptAll(this@MainActivity, !autoAcceptAll)
                        },
                        onSelectDownloadPreset = { relativePath ->
                            QuickSharePrefs.setDownloadRelativePath(this@MainActivity, relativePath)
                            downloadFolderConfig = QuickSharePrefs.getDownloadFolder(this@MainActivity)
                            QuickShareService.refreshDownloadFolder(this@MainActivity)
                        },
                        onRemoveFavoriteDevice = { deviceName ->
                            TrustedDevicesStore.removeFavorite(this@MainActivity, deviceName)
                        },
                        onClearTrustedDevices = {
                            TrustedDevicesStore.clearAllFavorites(this@MainActivity)
                        },
                        onToggleReceiver = ::toggleReceiver,
                        onRespondTransfer = { transferId, accept ->
                            QuickShareService.respondToTransfer(transferId, accept)
                        },
                        onAcceptAndTrustTransfer = { transferId, senderName ->
                            QuickShareService.respondAndTrust(
                                this@MainActivity,
                                transferId,
                                senderName
                            )
                        },
                        onCancelActiveReceive = {
                            QuickShareService.cancelActiveTransfer()
                        },
                        onOpenTransferEntry = ::openTransferEntry,
                        onDeleteTransferEntry = ::deleteTransferEntry,
                        onClearTransferHistory = {
                            QuickShareService.clearTransferHistory(this@MainActivity)
                        },
                        onToggleScan = ::toggleScan,
                        onResetDiscoveredDevices = {
                            bleTrigger.stop()
                            sender.clearDiscoveredDevices()
                        },
                        onSelectDeviceToSend = ::launchFilePickerForDevice,
                        onCancelSend = { sender.cancelSend() },
                        onDismissSendStatus = { sender.clearSendStatus() }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        QuickShareService.setActivityInForeground(true)
    }

    override fun onStop() {
        QuickShareService.setActivityInForeground(false)
        super.onStop()
    }

    override fun onDestroy() {
        bleTrigger.stop()
        sender.release()
        super.onDestroy()
    }

    private fun requiredRuntimePermissions(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }

    private fun missingPermissions(
        permissions: List<String> = requiredRuntimePermissions()
    ): Array<String> =
        permissions
            .filter {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }
            .toTypedArray()

    private fun requestStartupPermissionsIfNeeded() {
        val missing = missingPermissions()
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing)
        }
    }

    private fun toggleReceiver() {
        if (QuickShareService.state.value.isRunning) {
            QuickShareService.stopReceiver(this)
            return
        }
        val missing = missingPermissions()
        if (missing.isNotEmpty()) {
            pendingActionAfterPermission = { QuickShareService.startReceiver(this) }
            permissionLauncher.launch(missing)
        } else {
            QuickShareService.startReceiver(this)
        }
    }

    private fun toggleScan() {
        if (sender.isScanning.value) {
            bleTrigger.stop()
            sender.stopDiscovery()
            return
        }

        val blePermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            missingPermissions(
                listOf(
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_CONNECT
                )
            )
        } else {
            emptyArray()
        }

        val startAction = {
            bleTrigger.start()
            sender.startDiscovery()
        }

        if (blePermissions.isNotEmpty()) {
            pendingActionAfterPermission = startAction
            permissionLauncher.launch(blePermissions)
        } else {
            startAction()
        }
    }

    private fun launchFilePickerForDevice(device: DiscoveredDevice) {
        pendingSendTarget = device
        try {
            openDocumentLauncher.launch(arrayOf("*/*"))
        } catch (t: Throwable) {
            pendingSendTarget = null
            Toast.makeText(
                this,
                "No system file picker available on this TV (${t.message})",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun openTransferEntry(entry: TransferHistoryEntry) {
        val uriString = entry.contentUri ?: return
        val uri = uriString.toUri()
        val isApk = entry.mimeType.equals(APK_MIME_TYPE, ignoreCase = true) ||
            entry.fileName.endsWith(".apk", ignoreCase = true)

        if (isApk && !packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:$packageName".toUri()
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                startActivity(settingsIntent)
                Toast.makeText(
                    this,
                    "Allow installing unknown apps for Quick Share, then select ${entry.fileName} again",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure {
                Toast.makeText(
                    this,
                    "Enable Install Unknown Apps in TV Settings to install ${entry.fileName}",
                    Toast.LENGTH_LONG
                ).show()
            }
            return
        }

        val resolvedMimeType = if (isApk) {
            APK_MIME_TYPE
        } else {
            entry.mimeType.ifBlank { "*/*" }
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, resolvedMimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            startActivity(intent)
        }.onFailure {
            val folderLabel = QuickSharePrefs.getDownloadFolder(this).displayLabel
            Toast.makeText(
                this,
                "No app available to open ${entry.fileName} ($folderLabel)",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun deleteTransferEntry(entry: TransferHistoryEntry) {
        lifecycleScope.launch(Dispatchers.IO) {
            QuickShareService.deleteTransferEntry(this@MainActivity, entry)
        }
    }

    companion object {
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }
}

@Composable
private fun QuickShareTvScreen(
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

@Composable
private fun PixelHeaderBar(
    selectedTab: QuickShareTab,
    receiveTabFocus: FocusRequester,
    sendTabFocus: FocusRequester,
    onSelectTab: (QuickShareTab) -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth()
    ) {
        // Left: Grayscale app icon + title (no border)
        Row(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuickShareGrayscaleBadge(
                badgeSize = 36.dp,
                iconSize = 22.dp
            )
            Text(
                text = "Quick Share",
                style = MaterialTheme.typography.headlineLarge,
                color = TvOnSurface
            )
        }

        // Center: Selected tab has gray pill around symbol only + word outside below; unselected is symbol only on black
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.Top
        ) {
            PixelTopNavTabItem(
                label = "Receive",
                selected = selectedTab == QuickShareTab.RECEIVE,
                modifier = Modifier
                    .focusRequester(receiveTabFocus)
                    .focusProperties { right = sendTabFocus },
                onClick = { onSelectTab(QuickShareTab.RECEIVE) },
                icon = { tint, iconSize -> ReceiveTabIcon(tint = tint, size = iconSize) }
            )

            PixelTopNavTabItem(
                label = "Send",
                selected = selectedTab == QuickShareTab.SEND,
                modifier = Modifier
                    .focusRequester(sendTabFocus)
                    .focusProperties { left = receiveTabFocus },
                onClick = { onSelectTab(QuickShareTab.SEND) },
                icon = { tint, iconSize -> SendTabIcon(tint = tint, size = iconSize) }
            )
        }
    }
}

@Composable
private fun PixelTopNavTabItem(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable (tint: Color, size: Dp) -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = TvSurfaceFocused
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, TvBorderFocused),
                shape = RoundedCornerShape(18.dp)
            )
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) PixelPillActive else Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                icon(
                    if (selected) TvOnSurface else TvOnSurfaceMuted,
                    if (selected) 22.dp else 24.dp
                )
            }
            if (selected) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = TvOnSurface
                )
            }
        }
    }
}

@Composable
private fun QuickShareGrayscaleBadge(
    badgeSize: Dp,
    iconSize: Dp,
    iconTint: Color = Color(0xFFC2C7C2),
    badgeBg: Color = Color(0xFF262926)
) {
    Box(
        modifier = Modifier
            .size(badgeSize)
            .clip(CircleShape)
            .background(badgeBg),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_notification_quick_share),
            contentDescription = "Quick Share",
            colorFilter = ColorFilter.tint(iconTint),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun DeviceStatusToggles(
    broadcasting: Boolean,
    wifiReady: Boolean,
    bleReady: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "Broadcasting",
                style = MaterialTheme.typography.labelMedium,
                color = if (broadcasting) TvOnSurface else TvOnSurfaceMuted,
                maxLines = 1
            )
            MiniStatusToggle(checked = broadcasting)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "Wi-Fi",
                style = MaterialTheme.typography.labelMedium,
                color = if (wifiReady) TvOnSurface else TvOnSurfaceMuted,
                maxLines = 1
            )
            MiniStatusToggle(checked = wifiReady)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BluetoothSymbolIcon(
                tint = if (bleReady) TvOnSurface else TvOnSurfaceMuted,
                size = 13.dp
            )
            Text(
                text = "LE",
                style = MaterialTheme.typography.labelMedium,
                color = if (bleReady) TvOnSurface else TvOnSurfaceMuted,
                maxLines = 1
            )
            MiniStatusToggle(checked = bleReady)
        }
    }
}

@Composable
private fun MiniStatusToggle(checked: Boolean) {
    Box(
        modifier = Modifier
            .width(24.dp)
            .height(13.dp)
            .clip(RoundedCornerShape(50))
            .background(if (checked) PixelToggleOnTrack else PixelToggleOffTrack)
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(if (checked) PixelToggleOnThumb else PixelToggleOffThumb)
        )
    }
}

@Composable
private fun ReceiveTabContent(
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

@Composable
private fun PixelCollapsibleCard(
    title: String,
    badgeText: String?,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    headerAction: (@Composable () -> Unit)? = null,
    onToggle: () -> Unit,
    bodyPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable () -> Unit
) {
    val cardShape = RoundedCornerShape(24.dp)
    // Concentric inner pill (24dp - 6dp = 18dp) with 48dp min height keeps both the visual
    // focus stroke and Compose's minimum interactive bounds strictly inside the card corners.
    val headerShape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(TvSurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onToggle,
                modifier = headerModifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                glow = ClickableSurfaceDefaults.glow(),
                shape = ClickableSurfaceDefaults.shape(headerShape),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.Transparent,
                    focusedContainerColor = TvSurfaceFocused
                ),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(1.5.dp, TvBorderFocused),
                        shape = headerShape
                    )
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TvOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!badgeText.isNullOrBlank()) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelMedium,
                                color = PixelSectionLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    ChevronIcon(expanded = expanded, tint = TvOnSurfaceMuted, size = 16.dp)
                }
            }

            if (headerAction != null) {
                Box(modifier = Modifier.padding(end = 6.dp)) {
                    headerAction()
                }
            }
        }

        if (expanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(1.dp)
                    .background(TvBorderSubtle)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bodyPadding)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun PixelDownloadFolderDialog(
    currentConfig: DownloadFolderConfig,
    onSelectFolder: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val firstOptionFocus = remember { FocusRequester() }
    val customInputFocus = remember { FocusRequester() }
    val folderListScroll = rememberScrollState()
    val selectableFolders = remember(currentConfig) {
        QuickSharePrefs.getSelectableFolders(currentConfig)
    }
    var creatingCustomSubfolder by remember { mutableStateOf(false) }
    var customSubfolderInput by remember { mutableStateOf("") }
    var customInputError by remember { mutableStateOf<String?>(null) }

    BackHandler(
        onBack = {
            if (creatingCustomSubfolder) {
                creatingCustomSubfolder = false
                customInputError = null
            } else {
                onDismiss()
            }
        }
    )

    LaunchedEffect(creatingCustomSubfolder) {
        if (creatingCustomSubfolder) {
            runCatching { customInputFocus.requestFocus() }
        } else {
            runCatching { firstOptionFocus.requestFocus() }
        }
    }

    fun submitCustomSubfolder() {
        val resolved = QuickSharePrefs.buildCustomSubfolderRelativePath(customSubfolderInput)
        if (resolved == null) {
            customInputError = "Enter a subfolder name (for example: Quick Share, Movies, or APKs)"
        } else {
            customInputError = null
            onSelectFolder(resolved)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth(0.74f)
                .clip(RoundedCornerShape(26.dp))
                .background(TvSurface)
                .border(1.5.dp, TvBorderFocused.copy(alpha = 0.70f), RoundedCornerShape(26.dp))
                .padding(horizontal = 26.dp, vertical = 22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PixelIconBadge),
                        contentAlignment = Alignment.Center
                    ) {
                        FolderIcon(tint = TvOnSurface, size = 21.dp)
                    }
                    Column {
                        Text(
                            text = if (creatingCustomSubfolder) "New /Downloads/ subfolder" else "Select download subfolder",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TvOnSurface
                        )
                        Text(
                            text = "Current: ${currentConfig.displayLabel} • Only subfolders inside /Downloads/ are accepted",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvOnSurfaceMuted
                        )
                    }
                }

                if (creatingCustomSubfolder) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Type a subfolder name inside /Downloads/ (only /Downloads/ subfolders are accepted):",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvOnSurfaceMuted
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(TvSurfaceVariant)
                                .border(1.5.dp, TvBorderFocused, RoundedCornerShape(14.dp))
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            if (customSubfolderInput.isEmpty()) {
                                Text(
                                    text = "e.g. Quick Share, Movies, or APKs",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TvOnSurfaceMuted.copy(alpha = 0.7f)
                                )
                            }
                            BasicTextField(
                                value = customSubfolderInput,
                                onValueChange = {
                                    customSubfolderInput = it
                                    customInputError = null
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TvOnSurface),
                                cursorBrush = SolidColor(TvOnSurface),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submitCustomSubfolder() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(customInputFocus)
                            )
                        }

                        val previewPath = QuickSharePrefs.buildCustomSubfolderRelativePath(customSubfolderInput)
                        Text(
                            text = customInputError
                                ?: if (previewPath != null) {
                                    "Saves to: ${QuickSharePrefs.formatRelativePathLabel(previewPath)}"
                                } else {
                                    "Saves to: /Downloads/<subfolder>/"
                                },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (customInputError != null) StatusError else PixelSectionLabel
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    creatingCustomSubfolder = false
                                    customInputError = null
                                },
                                shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                                colors = darkOutlinedButtonColors(),
                                border = darkOutlinedButtonBorder()
                            ) {
                                Text("Back", style = MaterialTheme.typography.labelLarge)
                            }

                            Button(
                                onClick = { submitCustomSubfolder() },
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
                                Text("Save subfolder", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 270.dp)
                            .verticalScroll(folderListScroll),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        selectableFolders.forEachIndexed { index, preset ->
                            val isSelected = currentConfig.relativePath.equals(
                                preset.relativePath,
                                ignoreCase = true
                            )
                            Surface(
                                onClick = { onSelectFolder(preset.relativePath) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (index == 0) Modifier.focusRequester(firstOptionFocus) else Modifier
                                    ),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = if (isSelected) PixelPillActive else TvSurfaceVariant,
                                    focusedContainerColor = TvSurfaceFocused
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) TvBorderFocused.copy(alpha = 0.6f) else Color.Transparent
                                        ),
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                    focusedBorder = Border(
                                        border = BorderStroke(1.5.dp, TvBorderFocused),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = preset.displayLabel,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TvOnSurface
                                        )
                                        Text(
                                            text = preset.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TvOnSurfaceMuted
                                        )
                                    }
                                    if (isSelected) {
                                        Text(
                                            text = "Selected",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TvOnSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { creatingCustomSubfolder = true },
                            shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                            colors = darkOutlinedButtonColors(),
                            border = darkOutlinedButtonBorder()
                        ) {
                            Text("New subfolder…", style = MaterialTheme.typography.labelLarge)
                        }

                        Button(
                            onClick = onDismiss,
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
                            Text("Close", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelTransferFailedDialog(
    message: String,
    onDismiss: () -> Unit
) {
    val dismissFocus = remember { FocusRequester() }
    BackHandler(onBack = onDismiss)
    LaunchedEffect(Unit) {
        runCatching { dismissFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(0.70f)
                .clip(RoundedCornerShape(26.dp))
                .background(TvSurface)
                .border(1.5.dp, StatusErrorBorder, RoundedCornerShape(26.dp))
                .padding(horizontal = 26.dp, vertical = 22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PixelIconBadge),
                        contentAlignment = Alignment.Center
                    ) {
                        AlertExclamationIcon(tint = TvOnSurface, size = 22.dp)
                    }
                    Text(
                        text = "Transfer failed",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TvOnSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(TvSurfaceVariant)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvOnSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(dismissFocus),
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
                        Text("Dismiss", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelSettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvSurfaceVariant,
            focusedContainerColor = TvSurfaceFocused
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, TvBorderFocused),
                shape = RoundedCornerShape(16.dp)
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TvOnSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TvOnSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            PixelSwitchPill(checked = checked)
        }
    }
}

@Composable
private fun PixelSettingActionRow(
    title: String,
    subtitle: String?,
    actionLabel: String,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvSurfaceVariant,
            focusedContainerColor = TvSurfaceFocused
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, TvBorderFocused),
                shape = RoundedCornerShape(16.dp)
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                leadingIcon()
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TvOnSurface
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvOnSurfaceMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(PixelPillActive)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = TvOnSurface
                )
            }
        }
    }
}

@Composable
private fun PixelWorkaroundDialog(
    onDismiss: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    BackHandler(onBack = onDismiss)
    LaunchedEffect(Unit) {
        runCatching { closeFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth(0.75f)
                .clip(RoundedCornerShape(26.dp))
                .background(TvSurface)
                .border(1.5.dp, TvBorderFocused.copy(alpha = 0.70f), RoundedCornerShape(26.dp))
                .padding(horizontal = 26.dp, vertical = 22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PixelIconBadge),
                        contentAlignment = Alignment.Center
                    ) {
                        InfoCircleIcon(tint = TvOnSurface, size = 22.dp)
                    }
                    Text(
                        text = "Pixel Quick Share Workaround",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TvOnSurface
                    )
                }

                Text(
                    text = "If your Pixel and this TV aren't seeing each other,",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TvOnSurfaceMuted
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(TvSurfaceVariant)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1. Go to the Quick Share screen on your Pixel",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvOnSurface
                    )
                    Text(
                        text = "2. Using the notification shade quick toggles:",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvOnSurface
                    )
                    Text(
                        text = "   • Toggle Hotspot once to turn off Wi-Fi, then again to turn on Hotspot",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvOnSurface
                    )
                    Text(
                        text = "   • Toggle Bluetooth off and on to restart Quick Share",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TvOnSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(closeFocus),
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
                        Text("Got it", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun SendTabContent(
    ownDeviceName: String,
    isReceiving: Boolean,
    bleReceiverStatus: BleReceiverStatus,
    bleStatus: BleStatus,
    isScanning: Boolean,
    discoveredDevices: List<DiscoveredDevice>,
    sendState: SendState,
    receiveTabFocus: FocusRequester,
    sendTabFocus: FocusRequester,
    onToggleScan: () -> Unit,
    onResetDiscoveredDevices: () -> Unit,
    onSelectDevice: (DiscoveredDevice) -> Unit,
    onCancelSend: () -> Unit,
    onDismissSendStatus: () -> Unit
) {
    val sendScroll = rememberScrollState()
    val isBleActive =
        (isReceiving && bleReceiverStatus is BleReceiverStatus.Advertising) ||
            bleStatus is BleStatus.Advertising

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(sendScroll)
            .padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Top row: Balanced Nearby discovery (left) + You'll appear as (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Top-left: Nearby discovery with Scan/Stop + Reset
            Column(
                modifier = Modifier
                    .weight(1.10f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelSectionHeading("Nearby discovery")

                PixelCard(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 124.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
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
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(PixelIconBadge),
                                contentAlignment = Alignment.Center
                            ) {
                                ScanWavesIcon(
                                    tint = if (isScanning) StatusSuccess else TvOnSurface,
                                    size = 25.dp
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isScanning) "Scanning nearby…" else "Scan for devices",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TvOnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitleText = when {
                                    bleStatus is BleStatus.Error -> "Bluetooth LE error: ${bleStatus.message}"
                                    bleStatus is BleStatus.Incompatible -> "Bluetooth LE wake unsupported on this TV"
                                    isScanning -> "${discoveredDevices.size} found • select a device below to send"
                                    else -> "Find phones, tablets, and computers"
                                }
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TvOnSurfaceMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onResetDiscoveredDevices,
                                modifier = Modifier.focusProperties { left = receiveTabFocus },
                                shape = OutlinedButtonDefaults.shape(RoundedCornerShape(50)),
                                colors = darkOutlinedButtonColors(),
                                border = darkOutlinedButtonBorder()
                            ) {
                                Text("Reset", style = MaterialTheme.typography.labelLarge)
                            }

                            Button(
                                onClick = onToggleScan,
                                modifier = Modifier.focusProperties {
                                    right = sendTabFocus
                                },
                                shape = ButtonDefaults.shape(RoundedCornerShape(50)),
                                colors = ButtonDefaults.colors(
                                    containerColor = if (isScanning) {
                                        PixelStopButtonContainer
                                    } else {
                                        PixelButtonContainer
                                    },
                                    contentColor = if (isScanning) {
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
                                    if (isScanning) {
                                        StopSquareIcon(tint = LocalContentColor.current, size = 15.dp)
                                    } else {
                                        PlayTriangleIcon(tint = LocalContentColor.current, size = 17.dp)
                                    }
                                    Text(
                                        text = if (isScanning) "Stop" else "Scan",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Top-right: Balanced You'll appear as with inline status mini-toggles
            Column(
                modifier = Modifier
                    .weight(0.90f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelSectionHeading("You’ll appear as")

                PixelCard(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 124.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(PixelAvatarBg),
                            contentAlignment = Alignment.Center
                        ) {
                            TvDeviceIcon(tint = PixelAvatarIcon, size = 26.dp)
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = ownDeviceName,
                                style = MaterialTheme.typography.titleLarge,
                                color = TvOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            DeviceStatusToggles(
                                broadcasting = isReceiving,
                                wifiReady = isReceiving || isScanning,
                                bleReady = isBleActive
                            )
                        }
                    }
                }
            }
        }

        if (sendState !is SendState.Idle) {
            PixelActiveSendCard(
                sendState = sendState,
                receiveTabFocus = receiveTabFocus,
                sendTabFocus = sendTabFocus,
                onCancel = onCancelSend,
                onDismiss = onDismissSendStatus
            )
        }

        // Bottom: Send to nearby devices — balanced 1-row-deep card that grows naturally & scrolls down
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PixelSectionHeading("Send to nearby devices")
                if (discoveredDevices.isNotEmpty()) {
                    Text(
                        text = "${discoveredDevices.size} available",
                        style = MaterialTheme.typography.labelMedium,
                        color = PixelSectionLabel,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
            }

            PixelCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 140.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp)
            ) {
                if (discoveredDevices.isEmpty()) {
                    // Balanced empty state with grayscale app icon (no border)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 108.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuickShareGrayscaleBadge(
                            badgeSize = 56.dp,
                            iconSize = 33.dp,
                            iconTint = if (isScanning) Color(0xFFD2D7D2) else Color(0xFF9EA49E),
                            badgeBg = Color(0xFF242724)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (isScanning) {
                                    "Looking for nearby devices…"
                                } else {
                                    "No devices discovered yet"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = TvOnSurfaceMuted
                            )
                            Text(
                                text = "Select Scan above to discover nearby Quick Share receivers",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PixelSectionLabel
                            )
                        }
                    }
                } else {
                    // Pack 7 round-icon device tiles per row so each row fits as many devices as possible
                    val columns = 7
                    val rows = discoveredDevices.chunked(columns)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rows.forEach { rowDevices ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowDevices.forEachIndexed { colIndex, device ->
                                    val isLeftEdge = colIndex == 0
                                    val isRightEdge = colIndex == rowDevices.lastIndex
                                    PixelDeviceAvatarTile(
                                        device = device,
                                        modifier = Modifier
                                            .weight(1f)
                                            .focusProperties {
                                                if (isLeftEdge) left = receiveTabFocus
                                                if (isRightEdge) right = sendTabFocus
                                            },
                                        onClick = { onSelectDevice(device) }
                                    )
                                }
                                // Keep partial trailing rows aligned left with identical column width
                                repeat(columns - rowDevices.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelDeviceAvatarTile(
    device: DiscoveredDevice,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = TvSurfaceFocused
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, TvBorderFocused),
                shape = RoundedCornerShape(18.dp)
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(PixelAvatarBg),
                contentAlignment = Alignment.Center
            ) {
                DeviceTypeIcon(
                    deviceType = device.deviceType,
                    tint = PixelAvatarIcon,
                    size = 28.dp
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = device.deviceName,
                    style = MaterialTheme.typography.labelLarge,
                    color = TvOnSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = device.deviceType.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = TvOnSurfaceMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PixelIncomingTransferCard(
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
private fun PixelActiveReceiveCard(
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
private fun PixelActiveSendCard(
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
private fun PixelTransferHistoryRow(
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

@Composable
private fun darkOutlinedButtonColors() = OutlinedButtonDefaults.colors(
    containerColor = Color.Transparent,
    contentColor = TvOnSurface,
    focusedContainerColor = PixelButtonFocused,
    focusedContentColor = PixelButtonContent
)

@Composable
private fun darkOutlinedButtonBorder() = OutlinedButtonDefaults.border(
    border = Border(
        border = BorderStroke(1.dp, Color(0xFF4A4E4A)),
        shape = RoundedCornerShape(50)
    ),
    focusedBorder = Border(
        border = BorderStroke(1.5.dp, TvBorderFocused),
        shape = RoundedCornerShape(50)
    )
)

@Composable
private fun PixelSwitchPill(checked: Boolean) {
    Box(
        modifier = Modifier
            .width(48.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(50))
            .background(if (checked) PixelToggleOnTrack else PixelToggleOffTrack)
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (checked) PixelToggleOnThumb else PixelToggleOffThumb)
        )
    }
}

@Composable
private fun PixelSectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = PixelSectionLabel,
        modifier = Modifier.padding(start = 6.dp)
    )
}

@Composable
private fun PixelCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(TvSurface)
            .padding(contentPadding)
    ) {
        content()
    }
}

@Composable
private fun PixelProgressBar(
    fraction: Float,
    barColor: Color
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(50))
            .background(PixelIconBadge)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(50))
                .background(barColor)
        )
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
