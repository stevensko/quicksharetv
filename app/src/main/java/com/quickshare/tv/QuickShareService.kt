package com.quickshare.tv

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.DocumentsContract
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.quickshare.tv.protocol.BleReceiverStatus
import com.quickshare.tv.protocol.IncomingTransferRequest
import com.quickshare.tv.protocol.QuickShareBleReceiver
import com.quickshare.tv.protocol.QuickShareFraming
import com.quickshare.tv.protocol.QuickShareNsdAdvertiser
import com.quickshare.tv.protocol.QuickShareServer
import com.quickshare.tv.protocol.ReceivedFileRecord
import com.quickshare.tv.protocol.ReceiverUiState
import com.quickshare.tv.protocol.TransferHistoryEntry
import com.quickshare.tv.protocol.TransferHistoryStatus
import com.quickshare.tv.protocol.TransferProgress
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class QuickShareService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var server: QuickShareServer
    private lateinit var advertiser: QuickShareNsdAdvertiser
    private lateinit var bleReceiver: QuickShareBleReceiver

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val activeTransferSessions = AtomicInteger(0)
    private val blePausedForTransfer = AtomicBoolean(false)

    @Volatile
    private var activeEndpointId: String = ""

    @Volatile
    private var activeDeviceName: String = ""

    private val binder = LocalBinder()

    inner class LocalBinder : Binder() {
        fun getService(): QuickShareService = this@QuickShareService
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        TrustedDevicesStore.ensureInitialized(this)
        TransferHistoryStore.ensureInitialized(this)
        createNotificationChannel()
        advertiser = QuickShareNsdAdvertiser(this)
        bleReceiver = QuickShareBleReceiver(this)
        server = QuickShareServer(
            context = this,
            scope = serviceScope,
            onTransferAttempted = ::handleTransferAttempted,
            onPendingTransfer = ::handlePendingTransfer,
            onProgress = ::handleTransferProgress,
            onTransferCompleted = ::handleTransferCompleted,
            onSessionEnded = ::handleSessionEnded
        )
        serviceScope.launch {
            bleReceiver.status.collect { bleStatus ->
                _state.update { it.copy(bleReceiverStatus = bleStatus) }
            }
        }
        serviceScope.launch {
            TransferHistoryStore.entries.collect { history ->
                _state.update { it.copy(transferHistory = history) }
            }
        }
        _state.update {
            it.copy(
                deviceName = resolveDeviceName(this@QuickShareService),
                downloadFolderLabel = QuickSharePrefs.getDownloadFolder(this@QuickShareService).displayLabel,
                transferHistory = TransferHistoryStore.entries.value
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopReceiverInternal()
                stopSelf()
                return START_NOT_STICKY
            }

            else -> {
                startReceiverInternal()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        stopReceiverInternal()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun cancelActiveTransferInternal() {
        server.cancelActiveTransfer()
    }

    private fun postToast(message: String, duration: Int = Toast.LENGTH_LONG) {
        mainHandler.post {
            Toast.makeText(applicationContext, message, duration).show()
        }
    }

    private fun startReceiverInternal() {
        val deviceName = resolveDeviceName(this)
        val existingPort = server.port
        if (_state.value.isRunning && existingPort > 0) {
            return
        }

        val boundPort = try {
            server.start()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start QuickShareServer", t)
            _state.update {
                it.copy(
                    isRunning = false,
                    deviceName = deviceName,
                    port = 0,
                    statusMessage = "Failed to start receiver",
                    lastError = t.message
                )
            }
            stopSelf()
            return
        }

        val endpointId = QuickShareFraming.generateEndpointId()
        activeEndpointId = endpointId
        activeDeviceName = deviceName
        blePausedForTransfer.set(false)
        registeredServiceName = QuickShareFraming.buildServiceName(endpointId)
        _state.update {
            it.copy(
                isRunning = true,
                deviceName = deviceName,
                port = boundPort,
                endpointId = endpointId,
                statusMessage = "Starting receiver…",
                downloadFolderLabel = QuickSharePrefs.getDownloadFolder(this).displayLabel,
                lastError = null
            )
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(deviceName, "Visible to nearby devices"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        )

        // Start Bluetooth LE (0xFEF3) advertising + GATT server alongside mDNS
        bleReceiver.start(endpointId = endpointId, deviceName = deviceName)

        advertiser.start(
            deviceName = deviceName,
            port = boundPort,
            endpointId = endpointId,
            onRegistered = { registeredName, registeredEndpointId ->
                registeredServiceName = registeredName
                _state.update {
                    it.copy(
                        isRunning = true,
                        endpointId = registeredEndpointId,
                        statusMessage = "Ready to receive",
                        lastError = null
                    )
                }
                updateNotification(deviceName, "Ready to receive files")
            },
            onError = { error ->
                _state.update {
                    it.copy(
                        statusMessage = "mDNS error",
                        lastError = error
                    )
                }
            }
        )
    }

    private fun stopReceiverInternal() {
        cancelPendingConsent()
        activeTransferSessions.set(0)
        blePausedForTransfer.set(false)
        releaseTransferLocks()
        bleReceiver.stop()
        advertiser.stop()
        server.stop()
        registeredServiceName = null
        activeEndpointId = ""
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        _state.update {
            it.copy(
                isRunning = false,
                port = 0,
                endpointId = "",
                statusMessage = "Receiver stopped",
                pendingTransfer = null,
                activeTransfer = null,
                bleReceiverStatus = BleReceiverStatus.Idle,
                lastError = null
            )
        }
    }

    private fun beginTransferRadioOptimization() {
        val count = activeTransferSessions.incrementAndGet()
        acquireTransferLocks()
        if (count == 1 && _state.value.isRunning && blePausedForTransfer.compareAndSet(false, true)) {
            Log.i(TAG, "Pausing BLE advertising during active transfer to avoid Wi-Fi/BT antenna contention")
            bleReceiver.stop()
        }
    }

    private fun endTransferRadioOptimization() {
        val remaining = activeTransferSessions.decrementAndGet().coerceAtLeast(0)
        if (remaining > 0) return
        activeTransferSessions.set(0)
        releaseTransferLocks()
        if (blePausedForTransfer.compareAndSet(true, false) &&
            _state.value.isRunning &&
            activeEndpointId.length == 4
        ) {
            Log.i(TAG, "Resuming BLE advertising after transfer session ended")
            bleReceiver.start(endpointId = activeEndpointId, deviceName = activeDeviceName)
        }
    }

    private fun handleTransferAttempted() {
        beginTransferRadioOptimization()
        _state.update { current ->
            if (current.lastError != null) {
                current.copy(
                    statusMessage = if (current.isRunning) "Ready to receive" else current.statusMessage,
                    lastError = null
                )
            } else {
                current
            }
        }
    }

    private suspend fun handlePendingTransfer(request: IncomingTransferRequest): Boolean {
        // Auto-accept immediately if Auto-Accept All is enabled or sender is in Trusted Devices
        if (TrustedDevicesStore.shouldAutoAccept(this, request.senderName)) {
            _state.update {
                it.copy(
                    pendingTransfer = null,
                    activeTransfer = null,
                    statusMessage = "Auto-accepting from ${request.senderName}…",
                    lastError = null
                )
            }
            updateNotification(
                _state.value.deviceName,
                "Auto-accepting share from ${request.senderName}"
            )
            postToast("Auto-accepting share from ${request.senderName}...", Toast.LENGTH_SHORT)
            return true
        }

        val deferred = CompletableDeferred<Boolean>()
        synchronized(consentLock) {
            pendingConsentDeferred?.complete(false)
            pendingConsentTransferId = request.transferId
            pendingConsentDeferred = deferred
        }

        _state.update {
            it.copy(
                pendingTransfer = request,
                activeTransfer = null,
                statusMessage = "Incoming from ${request.senderName}",
                lastError = null
            )
        }
        updateNotification(
            _state.value.deviceName,
            "Incoming from ${request.senderName} • PIN ${request.pinCode}"
        )

        if (!isActivityInForeground.get()) {
            postToast(
                "Incoming share from ${request.senderName} — open Quick Share to accept",
                Toast.LENGTH_LONG
            )
        }
        val reminderJob: Job = serviceScope.launch {
            delay(BACKGROUND_CONSENT_REMINDER_DELAY_MS)
            val stillWaiting = synchronized(consentLock) {
                pendingConsentTransferId == request.transferId
            }
            if (stillWaiting && !isActivityInForeground.get()) {
                postToast(
                    "Incoming share from ${request.senderName} — open Quick Share to accept",
                    Toast.LENGTH_SHORT
                )
            }
        }

        val accepted = try {
            deferred.await()
        } finally {
            reminderJob.cancel()
            synchronized(consentLock) {
                if (pendingConsentTransferId == request.transferId) {
                    pendingConsentTransferId = null
                    pendingConsentDeferred = null
                }
            }
            _state.update { it.copy(pendingTransfer = null) }
        }
        return accepted
    }

    private fun handleTransferProgress(progress: TransferProgress) {
        _state.update {
            it.copy(
                activeTransfer = progress,
                statusMessage = "Receiving ${progress.currentFileName}…"
            )
        }
    }

    private fun handleTransferCompleted(records: List<ReceivedFileRecord>) {
        if (records.isNotEmpty()) {
            val historyItems = records.map { rec ->
                TransferHistoryEntry(
                    id = rec.contentUri,
                    fileName = rec.name,
                    senderName = rec.senderName,
                    size = rec.size,
                    mimeType = rec.mimeType,
                    contentUri = rec.contentUri,
                    timestampMillis = rec.timestampMillis,
                    status = TransferHistoryStatus.COMPLETED
                )
            }
            TransferHistoryStore.addEntries(this, historyItems)
        }

        _state.update { current ->
            val merged = (records + current.receivedFiles).distinctBy { it.contentUri }
            current.copy(
                activeTransfer = null,
                receivedFiles = merged,
                transferHistory = TransferHistoryStore.entries.value,
                statusMessage = if (records.size == 1) {
                    "Saved ${records.first().name}"
                } else {
                    "Saved ${records.size} files"
                },
                lastError = null
            )
        }
        updateNotification(_state.value.deviceName, "Ready to receive files")

        if (records.isNotEmpty()) {
            val folderLabel = QuickSharePrefs.getDownloadFolder(this).displayLabel
            val toastMessage = if (records.size == 1) {
                "Download complete: ${records.first().name}"
            } else {
                "Download complete: ${records.size} files saved to $folderLabel"
            }
            postToast(toastMessage, Toast.LENGTH_LONG)
        }
    }

    private fun handleSessionEnded(
        senderName: String?,
        attemptedFileName: String?,
        errorMessage: String?
    ) {
        endTransferRadioOptimization()

        val effectiveError = if (errorMessage == "Transfer canceled") null else errorMessage
        if (errorMessage != null) {
            val labelName = attemptedFileName?.takeIf { it.isNotBlank() }
                ?: senderName?.takeIf { it.isNotBlank() }?.let { "Transfer from $it" }
                ?: "Incoming transfer"
            val reasonText = if (errorMessage == "Transfer canceled") "Canceled" else errorMessage
            TransferHistoryStore.addEntry(
                this,
                TransferHistoryEntry(
                    id = "failed_${System.nanoTime()}",
                    fileName = labelName,
                    senderName = senderName.orEmpty(),
                    timestampMillis = System.currentTimeMillis(),
                    status = TransferHistoryStatus.FAILED,
                    errorReason = reasonText
                )
            )
        }

        _state.update { current ->
            val nextStatus = when {
                !current.isRunning -> "Receiver stopped"
                effectiveError != null -> "Transfer failed"
                errorMessage == "Transfer canceled" -> "Transfer canceled"
                current.activeTransfer != null -> "Ready to receive"
                else -> current.statusMessage
            }
            current.copy(
                pendingTransfer = null,
                activeTransfer = null,
                transferHistory = TransferHistoryStore.entries.value,
                statusMessage = nextStatus,
                lastError = effectiveError,
                lastErrorId = if (effectiveError != null) System.nanoTime() else current.lastErrorId
            )
        }
        if (_state.value.isRunning) {
            updateNotification(_state.value.deviceName, "Ready to receive files")
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireTransferLocks() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            val wl = wakeLock ?: pm?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "QuickShare::TransferWakeLock"
            )?.apply { setReferenceCounted(false) }?.also { wakeLock = it }
            if (wl != null && !wl.isHeld) {
                wl.acquire(60 * 60 * 1000L) // Up to 1 hour for multi-GB transfers
            }
        }
        runCatching {
            val wm = applicationContext.getSystemService(WifiManager::class.java)
            val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            val wfl = wifiLock ?: wm?.createWifiLock(lockMode, "QuickShare::TransferWifiLock")
                ?.apply { setReferenceCounted(false) }
                ?.also { wifiLock = it }
            if (wfl != null && !wfl.isHeld) {
                wfl.acquire()
            }
        }
    }

    private fun releaseTransferLocks() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        runCatching {
            wifiLock?.let { if (it.isHeld) it.release() }
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Quick Share Receiver",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the TV discoverable for incoming Quick Share transfers."
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(deviceName: String, contentText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, QuickShareService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_quick_share)
            .setContentTitle("$deviceName • Quick Share")
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun updateNotification(deviceName: String, contentText: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(deviceName, contentText))
    }

    companion object {
        private const val TAG = "QuickShareService"
        private const val CHANNEL_ID = "quick_share_receiver"
        private const val NOTIFICATION_ID = 4201
        private const val BACKGROUND_CONSENT_REMINDER_DELAY_MS = 8_000L
        private const val ACTION_START = "com.quickshare.tv.action.START"
        private const val ACTION_STOP = "com.quickshare.tv.action.STOP"

        private val _state = MutableStateFlow(ReceiverUiState())
        val state: StateFlow<ReceiverUiState> = _state.asStateFlow()

        private val isActivityInForeground = AtomicBoolean(false)

        @Volatile
        private var activeInstance: QuickShareService? = null

        @Volatile
        private var registeredServiceName: String? = null

        private val consentLock = Any()
        private var pendingConsentTransferId: String? = null
        private var pendingConsentDeferred: CompletableDeferred<Boolean>? = null

        fun setActivityInForeground(inForeground: Boolean) {
            isActivityInForeground.set(inForeground)
        }

        fun onOutboundTransferStarted() {
            activeInstance?.beginTransferRadioOptimization()
        }

        fun onOutboundTransferEnded() {
            activeInstance?.endTransferRadioOptimization()
        }

        fun startReceiver(context: Context) {
            val intent = Intent(context, QuickShareService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopReceiver(context: Context) {
            val intent = Intent(context, QuickShareService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun respondToTransfer(transferId: String, accept: Boolean) {
            synchronized(consentLock) {
                if (pendingConsentTransferId == transferId) {
                    pendingConsentDeferred?.complete(accept)
                    pendingConsentTransferId = null
                    pendingConsentDeferred = null
                }
            }
        }

        fun respondAndTrust(context: Context, transferId: String, senderName: String) {
            TrustedDevicesStore.addFavorite(context, senderName)
            respondToTransfer(transferId, accept = true)
        }

        fun cancelPendingConsent() {
            synchronized(consentLock) {
                pendingConsentDeferred?.complete(false)
                pendingConsentTransferId = null
                pendingConsentDeferred = null
            }
        }

        fun cancelActiveTransfer() {
            cancelPendingConsent()
            activeInstance?.cancelActiveTransferInternal()
        }

        fun loadInitialState(context: Context) {
            TransferHistoryStore.ensureInitialized(context)
            val folderLabel = QuickSharePrefs.getDownloadFolder(context).displayLabel
            val history = TransferHistoryStore.entries.value
            _state.update { current ->
                current.copy(
                    deviceName = current.deviceName.ifBlank { resolveDeviceName(context) },
                    downloadFolderLabel = folderLabel,
                    transferHistory = history
                )
            }
        }

        fun refreshDownloadFolder(context: Context) {
            val folderLabel = QuickSharePrefs.getDownloadFolder(context).displayLabel
            _state.update { it.copy(downloadFolderLabel = folderLabel) }
        }

        fun clearTransferHistory(context: Context) {
            TransferHistoryStore.clearAll(context)
            _state.update {
                it.copy(
                    transferHistory = emptyList(),
                    receivedFiles = emptyList()
                )
            }
        }

        fun deleteTransferEntry(context: Context, entry: TransferHistoryEntry): Boolean {
            var fileDeleted = true
            if (entry.status == TransferHistoryStatus.COMPLETED && !entry.contentUri.isNullOrBlank()) {
                val uri = entry.contentUri.toUri()
                fileDeleted = runCatching {
                    if (DocumentsContract.isDocumentUri(context, uri)) {
                        DocumentsContract.deleteDocument(context.contentResolver, uri)
                    } else {
                        context.contentResolver.delete(uri, null, null) > 0
                    }
                }.onFailure {
                    Log.w(TAG, "Failed to delete file ${entry.fileName} (${entry.contentUri})", it)
                }.getOrDefault(false)
            }
            TransferHistoryStore.removeEntry(context, entry.id)
            _state.update { current ->
                current.copy(
                    transferHistory = TransferHistoryStore.entries.value,
                    receivedFiles = current.receivedFiles.filterNot { it.contentUri == entry.contentUri }
                )
            }
            return fileDeleted
        }

        /**
         * Returns true if a discovered mDNS service matches this TV's own running receiver,
         * checking service name, endpoint ID, and local IP + port combination.
         */
        fun isLocalAdvertisement(
            serviceName: String,
            endpointId: String?,
            hostAddress: String?,
            port: Int
        ): Boolean {
            val current = _state.value
            if (!current.isRunning) return false

            val localRegName = registeredServiceName
            if (!localRegName.isNullOrBlank() &&
                (serviceName == localRegName || serviceName.startsWith("$localRegName "))
            ) {
                return true
            }

            if (!endpointId.isNullOrBlank() &&
                current.endpointId.isNotBlank() &&
                endpointId == current.endpointId
            ) {
                return true
            }

            if (port > 0 && current.port > 0 && port == current.port && !hostAddress.isNullOrBlank()) {
                if (hostAddress in getLocalIpAddresses()) {
                    return true
                }
            }

            return false
        }

        private fun getLocalIpAddresses(): Set<String> {
            val result = mutableSetOf("127.0.0.1", "::1")
            runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return result
                while (interfaces.hasMoreElements()) {
                    val addresses = interfaces.nextElement().inetAddresses
                    while (addresses.hasMoreElements()) {
                        addresses.nextElement().hostAddress
                            ?.substringBefore('%')
                            ?.let { result.add(it) }
                    }
                }
            }
            return result
        }

        fun resolveDeviceName(context: Context): String {
            val globalName = runCatching {
                Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
            }.getOrNull()?.trim()

            val bluetoothName = runCatching {
                Settings.Secure.getString(context.contentResolver, "bluetooth_name")
            }.getOrNull()?.trim()

            val modelName = Build.MODEL?.trim()

            return listOfNotNull(globalName, bluetoothName, modelName)
                .firstOrNull { candidate ->
                    candidate.isNotBlank() && !candidate.matches(IP_ADDRESS_REGEX)
                }
                ?: "Google TV"
        }

        private val IP_ADDRESS_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?$")
    }
}
