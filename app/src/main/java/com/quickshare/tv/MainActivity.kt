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
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.tv.material3.Surface
import com.quickshare.tv.protocol.BleStatus
import com.quickshare.tv.protocol.DiscoveredDevice
import com.quickshare.tv.protocol.QuickShareBleTrigger
import com.quickshare.tv.protocol.QuickShareSender
import com.quickshare.tv.protocol.TransferHistoryEntry
import com.quickshare.tv.ui.QuickShareTvScreen
import com.quickshare.tv.ui.theme.QuickShareTVTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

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
