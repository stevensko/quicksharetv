package com.quickshare.tv.protocol

import android.content.Context
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Log
import com.carlonzo.ukey2.Ukey2Handshake
import com.quickshare.tv.proto.connections.OfflineWireFormatsProto
import com.quickshare.tv.proto.sharing.WireFormatProto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class QuickShareSender(
    context: Context,
    private val scope: CoroutineScope,
    private val isSelfAdvertisement: (
        serviceName: String,
        endpointId: String?,
        hostAddress: String?,
        port: Int
    ) -> Boolean = { _, _, _, _ -> false },
    private val onTransferActiveChanged: (Boolean) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(NsdManager::class.java)
    private val wifiManager = appContext.getSystemService(WifiManager::class.java)
    private val callbackExecutor = Executors.newSingleThreadExecutor()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = _discoveredDevices.asStateFlow()

    private val _sendState = MutableStateFlow<SendState>(SendState.Idle)
    val sendState: StateFlow<SendState> = _sendState.asStateFlow()

    private val discoveredMap = LinkedHashMap<String, DiscoveredDevice>()
    private val serviceInfoCallbacks = mutableMapOf<String, NsdManager.ServiceInfoCallback>()
    private val legacyResolveQueue = ArrayDeque<NsdServiceInfo>()
    private var legacyResolving = false

    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var sendWifiLock: WifiManager.WifiLock? = null
    private var activeSendJob: Job? = null

    @Synchronized
    fun startDiscovery() {
        stopDiscovery()
        if (nsdManager == null) {
            Log.e(TAG, "NsdManager unavailable")
            return
        }

        discoveredMap.clear()
        _discoveredDevices.value = emptyList()
        acquireMulticastLock()

        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.e(TAG, "mDNS discovery start failed: $errorCode")
                stopDiscovery()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "mDNS discovery stop failed: $errorCode")
            }

            override fun onDiscoveryStarted(serviceType: String) {
                Log.i(TAG, "mDNS discovery started for $serviceType")
                _isScanning.value = true
            }

            override fun onDiscoveryStopped(serviceType: String) {
                Log.i(TAG, "mDNS discovery stopped for $serviceType")
                _isScanning.value = false
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val parsedEndpoint = QuickShareFraming.parseEndpointIdFromServiceName(
                    serviceInfo.serviceName
                )
                if (isSelfAdvertisement(serviceInfo.serviceName, parsedEndpoint, null, 0)) {
                    return
                }
                resolveDiscoveredService(serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                removeDiscoveredService(serviceInfo.serviceName)
            }
        }

        discoveryListener = listener
        try {
            nsdManager.discoverServices(
                QuickShareFraming.SERVICE_TYPE,
                NsdManager.PROTOCOL_DNS_SD,
                listener
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Error starting mDNS discovery", t)
            discoveryListener = null
            _isScanning.value = false
            releaseMulticastLock()
        }
    }

    @Synchronized
    fun pruneSelfDevices() {
        val iterator = discoveredMap.entries.iterator()
        var removed = false
        while (iterator.hasNext()) {
            val device = iterator.next().value
            if (isSelfAdvertisement(device.serviceName, device.endpointId, device.hostAddress, device.port)) {
                iterator.remove()
                removed = true
            }
        }
        if (removed) {
            _discoveredDevices.value = discoveredMap.values.toList()
        }
    }

    @Synchronized
    fun stopDiscovery() {
        val listener = discoveryListener
        discoveryListener = null
        if (listener != null && nsdManager != null) {
            runCatching { nsdManager.stopServiceDiscovery(listener) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && nsdManager != null) {
            serviceInfoCallbacks.values.forEach { cb ->
                runCatching { nsdManager.unregisterServiceInfoCallback(cb) }
            }
        }
        serviceInfoCallbacks.clear()
        legacyResolveQueue.clear()
        legacyResolving = false
        _isScanning.value = false
        releaseMulticastLock()
    }

    @Synchronized
    fun clearDiscoveredDevices() {
        stopDiscovery()
        discoveredMap.clear()
        _discoveredDevices.value = emptyList()
    }

    fun sendFile(
        target: DiscoveredDevice,
        fileUri: Uri,
        localDeviceName: String
    ) {
        activeSendJob?.cancel()
        activeSendJob = scope.launch(Dispatchers.IO) {
            executeFileSend(target, fileUri, localDeviceName)
        }
    }

    fun cancelSend() {
        activeSendJob?.cancel()
        activeSendJob = null
        _sendState.value = SendState.Idle
    }

    fun clearSendStatus() {
        if (_sendState.value is SendState.Completed || _sendState.value is SendState.Failed) {
            _sendState.value = SendState.Idle
        }
    }

    fun release() {
        stopDiscovery()
        cancelSend()
        callbackExecutor.shutdownNow()
    }

    private suspend fun executeFileSend(
        target: DiscoveredDevice,
        fileUri: Uri,
        localDeviceName: String
    ) {
        val meta = queryFileMetadata(fileUri)
        _sendState.value = SendState.Connecting(target.deviceName, meta.name)
        acquireSendWifiLock()
        onTransferActiveChanged(true)

        var socket: Socket? = null
        var keepAliveJob: Job? = null
        var streamingReaderJob: Job? = null
        var writerJob: Job? = null

        try {
            // Leave SO_RCVBUF / SO_SNDBUF unset so Linux TCP auto-tuning scales cleanly.
            socket = Socket().apply {
                tcpNoDelay = true
                keepAlive = true
                connect(InetSocketAddress(target.hostAddress, target.port), CONNECT_TIMEOUT_MS)
                soTimeout = HANDSHAKE_TIMEOUT_MS
            }

            val input = DataInputStream(
                BufferedInputStream(socket.getInputStream(), QuickShareFraming.IO_BUFFER_SIZE)
            )
            val output = DataOutputStream(
                BufferedOutputStream(socket.getOutputStream(), QuickShareFraming.IO_BUFFER_SIZE)
            )
            val localEndpointId = QuickShareFraming.generateEndpointId()

            QuickShareFraming.writeFrame(
                output,
                QuickShareFraming.buildConnectionRequestFrame(
                    endpointId = localEndpointId,
                    deviceName = localDeviceName,
                    deviceType = QuickShareFraming.DEVICE_TYPE_TV
                ).toByteArray()
            )

            val handshake = Ukey2Handshake.forInitiator(Ukey2Handshake.HandshakeCipher.P256_SHA512)
            val clientInit = handshake.getNextHandshakeMessage()
            QuickShareFraming.writeFrame(output, clientInit)

            val serverInit = QuickShareFraming.readFrame(input)
            handshake.parseHandshakeMessage(serverInit)

            val clientFinish = handshake.getNextHandshakeMessage()
            QuickShareFraming.writeFrame(output, clientFinish)

            val authString = handshake.getVerificationString(
                QuickShareFraming.VERIFICATION_STRING_LENGTH
            )
            val pinCode = QuickShareFraming.deriveFourDigitPin(authString)
            handshake.verifyHandshake()
            val crypto: FastD2DCrypto = FastD2DCrypto.fromConnectionContext(
                handshake.toConnectionContext()
            )

            QuickShareFraming.writeFrame(
                output,
                QuickShareFraming.buildConnectionResponseFrame(accept = true).toByteArray()
            )
            val peerConnResp = OfflineWireFormatsProto.OfflineFrame.parseFrom(
                QuickShareFraming.readFrame(input)
            )
            if (!peerConnResp.hasV1() ||
                peerConnResp.v1.type != OfflineWireFormatsProto.V1Frame.FrameType.CONNECTION_RESPONSE
            ) {
                throw IOException("Unexpected response during connection setup")
            }
            if (peerConnResp.v1.connectionResponse.response ==
                OfflineWireFormatsProto.ConnectionResponseFrame.ResponseStatus.REJECT
            ) {
                throw IOException("Connection rejected by ${target.deviceName}")
            }

            val writeLock = Any()
            val keepAliveSeq = AtomicInteger(1)

            fun sendEncrypted(frame: OfflineWireFormatsProto.OfflineFrame) {
                synchronized(writeLock) {
                    QuickShareFraming.writeEncryptedFrame(output, crypto, frame)
                }
            }

            fun sendSharing(frame: WireFormatProto.Frame) {
                synchronized(writeLock) {
                    QuickShareFraming.writeSharingFrame(output, crypto, frame)
                }
            }

            sendSharing(QuickShareFraming.buildPairedKeyEncryptionFrame())

            socket.soTimeout = RESPONSE_TIMEOUT_MS

            keepAliveJob = scope.launch(Dispatchers.IO) {
                while (isActive && !socket.isClosed) {
                    delay(QuickShareFraming.KEEP_ALIVE_INTERVAL_MS)
                    if (socket.isClosed) break
                    try {
                        sendEncrypted(
                            QuickShareFraming.buildKeepAliveFrame(
                                ack = false,
                                seqNum = keepAliveSeq.getAndIncrement()
                            )
                        )
                    } catch (_: Throwable) {
                        break
                    }
                }
            }

            val bytesBuffers = mutableMapOf<Long, ByteArrayOutputStream>()
            var receivedPeerPairedKeyEncryption = false
            var receivedPeerPairedKeyResult = false

            while (!receivedPeerPairedKeyEncryption || !receivedPeerPairedKeyResult) {
                val sharingFrame = readNextSharingFrame(input, ::sendEncrypted, crypto, bytesBuffers)
                    ?: throw IOException("Connection closed during paired key exchange")
                when (sharingFrame.v1.type) {
                    WireFormatProto.V1Frame.FrameType.PAIRED_KEY_ENCRYPTION -> {
                        receivedPeerPairedKeyEncryption = true
                        sendSharing(
                            QuickShareFraming.buildPairedKeyResultFrame(
                                WireFormatProto.PairedKeyResultFrame.Status.UNABLE
                            )
                        )
                    }

                    WireFormatProto.V1Frame.FrameType.PAIRED_KEY_RESULT -> {
                        receivedPeerPairedKeyResult = true
                    }

                    WireFormatProto.V1Frame.FrameType.CANCEL -> {
                        throw IOException("Canceled by ${target.deviceName}")
                    }

                    else -> Unit
                }
            }

            val filePayloadId = QuickShareFraming.nextPayloadId()
            val attachmentId = QuickShareFraming.nextPayloadId()
            val fileMetadata = WireFormatProto.FileMetadata.newBuilder()
                .setName(meta.name)
                .setType(QuickShareFraming.inferFileMetadataType(meta.mimeType))
                .setPayloadId(filePayloadId)
                .setSize(meta.size)
                .setMimeType(meta.mimeType)
                .setId(attachmentId)
                .build()

            sendSharing(QuickShareFraming.buildIntroductionFrame(listOf(fileMetadata)))

            _sendState.value = SendState.WaitingForAcceptance(
                targetName = target.deviceName,
                pinCode = pinCode,
                fileName = meta.name
            )

            val responseFrame = readNextSharingFrame(input, ::sendEncrypted, crypto, bytesBuffers)
                ?: throw IOException("Receiver closed connection before accepting")

            if (responseFrame.v1.type == WireFormatProto.V1Frame.FrameType.CANCEL) {
                throw IOException("Transfer canceled by ${target.deviceName}")
            }
            if (responseFrame.v1.type != WireFormatProto.V1Frame.FrameType.RESPONSE) {
                throw IOException("Unexpected frame while awaiting response: ${responseFrame.v1.type}")
            }
            val status = responseFrame.v1.connectionResponse.status
            if (status != WireFormatProto.ConnectionResponseFrame.Status.ACCEPT) {
                val reason = when (status) {
                    WireFormatProto.ConnectionResponseFrame.Status.REJECT ->
                        "Declined by ${target.deviceName}"
                    WireFormatProto.ConnectionResponseFrame.Status.NOT_ENOUGH_SPACE ->
                        "Not enough storage on ${target.deviceName}"
                    WireFormatProto.ConnectionResponseFrame.Status.TIMED_OUT ->
                        "Timed out waiting for acceptance"
                    else ->
                        "Transfer rejected ($status)"
                }
                _sendState.value = SendState.Failed(target.deviceName, reason)
                return
            }

            socket.soTimeout = 0
            val peerCanceled = AtomicBoolean(false)

            // Stop handshake-phase keep-alive and wait for it to finish before switching to the
            // pipelined writer so every post-ACCEPT frame enters the channel in strict UKEY2 order.
            keepAliveJob.cancelAndJoin()
            keepAliveJob = null

            val encodeMutex = Mutex()
            val outboundChannel = Channel<OutboundWireFrame>(capacity = SEND_PIPELINE_CAPACITY)
            val writeError = AtomicReference<Throwable?>(null)

            suspend fun enqueueEncrypted(
                frame: OfflineWireFormatsProto.OfflineFrame,
                flush: Boolean,
                bytesSentAfterFrame: Long = -1L
            ) {
                writeError.get()?.let { throw it }
                encodeMutex.withLock {
                    writeError.get()?.let { throw it }
                    val wireBytes = QuickShareFraming.encryptFrame(crypto, frame)
                    outboundChannel.send(
                        OutboundWireFrame(
                            wireBytes = wireBytes,
                            flush = flush,
                            bytesSentAfterFrame = bytesSentAfterFrame
                        )
                    )
                }
            }

            var lastProgressMs = 0L
            writerJob = scope.launch(Dispatchers.IO) {
                try {
                    for (item in outboundChannel) {
                        if (item.flush) {
                            QuickShareFraming.writeFrame(output, item.wireBytes)
                        } else {
                            QuickShareFraming.writeFrameBuffered(output, item.wireBytes)
                        }
                        if (item.bytesSentAfterFrame >= 0L) {
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastProgressMs >= PROGRESS_THROTTLE_MS ||
                                item.bytesSentAfterFrame >= meta.size
                            ) {
                                lastProgressMs = now
                                _sendState.value = SendState.Sending(
                                    targetName = target.deviceName,
                                    pinCode = pinCode,
                                    fileName = meta.name,
                                    bytesSent = item.bytesSentAfterFrame,
                                    totalBytes = meta.size.coerceAtLeast(item.bytesSentAfterFrame)
                                )
                            }
                        }
                    }
                    output.flush()
                } catch (t: Throwable) {
                    writeError.compareAndSet(null, t)
                    outboundChannel.close(t)
                }
            }

            keepAliveJob = scope.launch(Dispatchers.IO) {
                while (isActive && !socket.isClosed) {
                    delay(QuickShareFraming.KEEP_ALIVE_INTERVAL_MS)
                    if (socket.isClosed) break
                    try {
                        enqueueEncrypted(
                            QuickShareFraming.buildKeepAliveFrame(
                                ack = false,
                                seqNum = keepAliveSeq.getAndIncrement()
                            ),
                            flush = true
                        )
                    } catch (_: Throwable) {
                        break
                    }
                }
            }

            streamingReaderJob = scope.launch(Dispatchers.IO) {
                try {
                    while (isActive && !socket.isClosed) {
                        val incoming = QuickShareFraming.readEncryptedFrame(input, crypto)
                        if (!incoming.hasV1()) continue
                        when (incoming.v1.type) {
                            OfflineWireFormatsProto.V1Frame.FrameType.KEEP_ALIVE -> {
                                if (!incoming.v1.keepAlive.ack) {
                                    runCatching {
                                        enqueueEncrypted(
                                            QuickShareFraming.buildKeepAliveFrame(
                                                ack = true,
                                                seqNum = incoming.v1.keepAlive.seqNum
                                            ),
                                            flush = true
                                        )
                                    }
                                }
                            }

                            OfflineWireFormatsProto.V1Frame.FrameType.DISCONNECTION -> {
                                break
                            }

                            OfflineWireFormatsProto.V1Frame.FrameType.PAYLOAD_TRANSFER -> {
                                val transfer = incoming.v1.payloadTransfer
                                if (transfer.packetType ==
                                    OfflineWireFormatsProto.PayloadTransferFrame.PacketType.CONTROL &&
                                    transfer.controlMessage.event ==
                                    OfflineWireFormatsProto.PayloadTransferFrame.ControlMessage.EventType.PAYLOAD_CANCELED
                                ) {
                                    peerCanceled.set(true)
                                    outboundChannel.close(
                                        IOException("Transfer canceled by ${target.deviceName}")
                                    )
                                    runCatching { socket.close() }
                                    break
                                }
                            }

                            else -> Unit
                        }
                    }
                } catch (_: EOFException) {
                    // Normal peer close after transfer finishes
                } catch (_: Throwable) {
                    // Socket closed or errored
                }
            }

            _sendState.value = SendState.Sending(
                targetName = target.deviceName,
                pinCode = pinCode,
                fileName = meta.name,
                bytesSent = 0L,
                totalBytes = meta.size
            )

            appContext.contentResolver.openInputStream(fileUri)?.use { rawStream ->
                val bufferedFile = BufferedInputStream(rawStream, QuickShareFraming.IO_BUFFER_SIZE)
                val chunkBuffer = ByteArray(QuickShareFraming.FILE_CHUNK_SIZE)
                var offset = 0L

                while (true) {
                    if (peerCanceled.get()) {
                        throw IOException("Transfer canceled by ${target.deviceName}")
                    }
                    val read = bufferedFile.read(chunkBuffer)
                    if (read <= 0) break

                    val chunkFrame = QuickShareFraming.buildFileChunkFrame(
                        payloadId = filePayloadId,
                        totalSize = meta.size,
                        offset = offset,
                        chunkBytes = chunkBuffer,
                        chunkLength = read,
                        isLastChunk = false,
                        fileName = meta.name
                    )
                    offset += read
                    enqueueEncrypted(
                        frame = chunkFrame,
                        flush = false,
                        bytesSentAfterFrame = offset
                    )
                }

                val finalChunk = QuickShareFraming.buildFileChunkFrame(
                    payloadId = filePayloadId,
                    totalSize = meta.size.coerceAtLeast(offset),
                    offset = offset,
                    chunkBytes = null,
                    chunkLength = 0,
                    isLastChunk = true,
                    fileName = meta.name
                )
                enqueueEncrypted(finalChunk, flush = true)
            } ?: throw IOException("Unable to open selected file stream")

            keepAliveJob.cancelAndJoin()
            keepAliveJob = null
            runCatching {
                enqueueEncrypted(QuickShareFraming.buildDisconnectionFrame(), flush = true)
            }
            outboundChannel.close()
            writerJob.join()
            writeError.get()?.let { throw it }
            _sendState.value = SendState.Completed(target.deviceName, meta.name)
        } catch (ce: CancellationException) {
            _sendState.value = SendState.Idle
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to send file to ${target.deviceName}", t)
            _sendState.value = SendState.Failed(
                targetName = target.deviceName,
                reason = t.message ?: "Transfer failed"
            )
        } finally {
            keepAliveJob?.cancel()
            streamingReaderJob?.cancel()
            writerJob?.cancel()
            runCatching { socket?.close() }
            releaseSendWifiLock()
            onTransferActiveChanged(false)
        }
    }

    private fun readNextSharingFrame(
        input: DataInputStream,
        sendEncrypted: (OfflineWireFormatsProto.OfflineFrame) -> Unit,
        crypto: FastD2DCrypto,
        bytesBuffers: MutableMap<Long, ByteArrayOutputStream>
    ): WireFormatProto.Frame? {
        while (true) {
            val frame = QuickShareFraming.readEncryptedFrame(input, crypto)
            if (!frame.hasV1()) continue
            val v1 = frame.v1
            when (v1.type) {
                OfflineWireFormatsProto.V1Frame.FrameType.KEEP_ALIVE -> {
                    if (!v1.keepAlive.ack) {
                        sendEncrypted(
                            QuickShareFraming.buildKeepAliveFrame(
                                ack = true,
                                seqNum = v1.keepAlive.seqNum
                            )
                        )
                    }
                }

                OfflineWireFormatsProto.V1Frame.FrameType.DISCONNECTION -> return null

                OfflineWireFormatsProto.V1Frame.FrameType.PAYLOAD_TRANSFER -> {
                    val transfer = v1.payloadTransfer
                    if (transfer.packetType !=
                        OfflineWireFormatsProto.PayloadTransferFrame.PacketType.DATA
                    ) {
                        continue
                    }
                    val header = transfer.payloadHeader
                    val chunk = transfer.payloadChunk
                    if (header.type !=
                        OfflineWireFormatsProto.PayloadTransferFrame.PayloadHeader.PayloadType.BYTES
                    ) {
                        continue
                    }
                    val buffer = bytesBuffers.getOrPut(header.id) { ByteArrayOutputStream() }
                    if (chunk.hasBody() && !chunk.body.isEmpty) {
                        chunk.body.writeTo(buffer)
                    }
                    if ((chunk.flags and QuickShareFraming.LAST_CHUNK_FLAG) != 0) {
                        val bytes = buffer.toByteArray()
                        bytesBuffers.remove(header.id)
                        return WireFormatProto.Frame.parseFrom(bytes)
                    }
                }

                else -> Unit
            }
        }
    }

    private fun queryFileMetadata(uri: Uri): OutgoingFileMeta {
        val resolver = appContext.contentResolver
        var name = "shared_file"
        var size = -1L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx)
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }

        if (size < 0L) {
            size = runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
            }.getOrDefault(0L)
        }
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        return OutgoingFileMeta(name = name, size = size.coerceAtLeast(0L), mimeType = mimeType)
    }

    @Synchronized
    private fun resolveDiscoveredService(serviceInfo: NsdServiceInfo) {
        val manager = nsdManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val key = serviceInfo.serviceName
            if (serviceInfoCallbacks.containsKey(key)) return
            val callback = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                    Log.w(TAG, "ServiceInfoCallback registration failed: $errorCode")
                }

                override fun onServiceUpdated(updated: NsdServiceInfo) {
                    handleResolvedService(updated)
                }

                override fun onServiceLost() {
                    removeDiscoveredService(key)
                }

                override fun onServiceInfoCallbackUnregistered() = Unit
            }
            serviceInfoCallbacks[key] = callback
            runCatching {
                manager.registerServiceInfoCallback(serviceInfo, callbackExecutor, callback)
            }.onFailure {
                serviceInfoCallbacks.remove(key)
            }
        } else {
            legacyResolveQueue.addLast(serviceInfo)
            drainLegacyResolveQueue()
        }
    }

    @Suppress("DEPRECATION")
    @Synchronized
    private fun drainLegacyResolveQueue() {
        if (legacyResolving || legacyResolveQueue.isEmpty()) return
        val next = legacyResolveQueue.removeFirst()
        val manager = nsdManager ?: return
        legacyResolving = true

        manager.resolveService(next, object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "Resolve failed for ${serviceInfo.serviceName}: $errorCode")
                synchronized(this@QuickShareSender) {
                    legacyResolving = false
                    drainLegacyResolveQueue()
                }
            }

            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                handleResolvedService(serviceInfo)
                synchronized(this@QuickShareSender) {
                    legacyResolving = false
                    drainLegacyResolveQueue()
                }
            }
        })
    }

    @Synchronized
    private fun handleResolvedService(serviceInfo: NsdServiceInfo) {
        val hostAddress = selectBestHostAddress(serviceInfo) ?: return
        val port = serviceInfo.port
        if (port <= 0) return

        val endpointId = QuickShareFraming.parseEndpointIdFromServiceName(serviceInfo.serviceName)
            ?: serviceInfo.serviceName

        if (isSelfAdvertisement(serviceInfo.serviceName, endpointId, hostAddress, port)) {
            discoveredMap.remove(serviceInfo.serviceName)
            _discoveredDevices.value = discoveredMap.values.toList()
            return
        }

        val txtN = serviceInfo.attributes["n"]
            ?: serviceInfo.attributes.entries.firstOrNull { it.key.equals("n", ignoreCase = true) }?.value

        val parsed = txtN?.let { rawBytes ->
            runCatching {
                val base64Str = String(rawBytes, Charsets.UTF_8).trim().trimEnd('\u0000')
                QuickShareFraming.parseEndpointInfo(QuickShareFraming.decodeBase64Url(base64Str))
            }.getOrNull()
        }

        val deviceType = parsed?.second ?: DeviceType.UNKNOWN
        val deviceName = parsed?.first?.takeIf { it.isNotBlank() }
            ?: "Nearby ${deviceType.label}"

        discoveredMap[serviceInfo.serviceName] = DiscoveredDevice(
            serviceName = serviceInfo.serviceName,
            endpointId = endpointId,
            deviceName = deviceName,
            deviceType = deviceType,
            hostAddress = hostAddress,
            port = port
        )
        _discoveredDevices.value = discoveredMap.values.toList()
    }

    @Suppress("DEPRECATION")
    private fun selectBestHostAddress(serviceInfo: NsdServiceInfo): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val addresses = serviceInfo.hostAddresses
            val ipv4 = addresses.firstOrNull { it is Inet4Address }
            return (ipv4 ?: addresses.firstOrNull())?.hostAddress
        }
        return serviceInfo.host?.hostAddress
    }

    @Synchronized
    private fun removeDiscoveredService(serviceName: String) {
        if (discoveredMap.remove(serviceName) != null) {
            _discoveredDevices.value = discoveredMap.values.toList()
        }
    }

    private fun acquireMulticastLock() {
        runCatching {
            val lock = multicastLock ?: wifiManager
                ?.createMulticastLock("QuickShare-Discovery")
                ?.apply { setReferenceCounted(false) }
                ?.also { multicastLock = it }
            if (lock != null && !lock.isHeld) {
                lock.acquire()
            }
        }.onFailure {
            Log.w(TAG, "Unable to acquire discovery MulticastLock", it)
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            multicastLock?.let { lock ->
                if (lock.isHeld) {
                    lock.release()
                }
            }
        }.onFailure {
            Log.w(TAG, "Unable to release discovery MulticastLock", it)
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireSendWifiLock() {
        runCatching {
            val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            val lock = sendWifiLock ?: wifiManager
                ?.createWifiLock(lockMode, "QuickShare-SendWifiLock")
                ?.apply { setReferenceCounted(false) }
                ?.also { sendWifiLock = it }
            if (lock != null && !lock.isHeld) {
                lock.acquire()
            }
        }
    }

    private fun releaseSendWifiLock() {
        runCatching {
            sendWifiLock?.let { lock ->
                if (lock.isHeld) {
                    lock.release()
                }
            }
        }
    }

    private class OutboundWireFrame(
        val wireBytes: ByteArray,
        val flush: Boolean,
        val bytesSentAfterFrame: Long = -1L
    )

    private data class OutgoingFileMeta(
        val name: String,
        val size: Long,
        val mimeType: String
    )

    companion object {
        private const val TAG = "QuickShareSender"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val HANDSHAKE_TIMEOUT_MS = 30_000
        private const val RESPONSE_TIMEOUT_MS = 90_000
        private const val PROGRESS_THROTTLE_MS = 400L
        private const val SEND_PIPELINE_CAPACITY = 6
    }
}
