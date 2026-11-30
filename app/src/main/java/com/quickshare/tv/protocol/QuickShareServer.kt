package com.quickshare.tv.protocol

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import com.carlonzo.ukey2.Ukey2Handshake
import com.google.protobuf.ByteString
import com.quickshare.tv.QuickSharePrefs
import com.quickshare.tv.proto.connections.OfflineWireFormatsProto
import com.quickshare.tv.proto.sharing.WireFormatProto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class QuickShareServer(
    context: Context,
    private val scope: CoroutineScope,
    private val onTransferAttempted: () -> Unit = {},
    private val onPendingTransfer: suspend (IncomingTransferRequest) -> Boolean,
    private val onProgress: (TransferProgress) -> Unit,
    private val onTransferCompleted: (List<ReceivedFileRecord>) -> Unit,
    private val onSessionEnded: (senderName: String?, attemptedFileName: String?, errorMessage: String?) -> Unit
) {
    private val appContext = context.applicationContext

    @Volatile
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val activeCancelAction = AtomicReference<(() -> Unit)?>(null)

    val port: Int
        get() = serverSocket?.localPort ?: 0

    @Synchronized
    fun start(): Int {
        stop()
        // Leave SO_RCVBUF unset so Linux TCP auto-tuning scales up to tcp_rmem max (2 MiB)
        // instead of clamping to net.core.rmem_max (256 KiB).
        val socket = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(0))
        }
        serverSocket = socket
        val boundPort = socket.localPort

        acceptJob = scope.launch(Dispatchers.IO) {
            Log.i(TAG, "QuickShareServer listening on port $boundPort")
            while (isActive && !socket.isClosed) {
                try {
                    val client = socket.accept()
                    launch(Dispatchers.IO) {
                        handleClient(client)
                    }
                } catch (e: IOException) {
                    if (!socket.isClosed && isActive) {
                        Log.w(TAG, "Accept error on server socket", e)
                    }
                }
            }
        }
        return boundPort
    }

    @Synchronized
    fun stop() {
        activeCancelAction.getAndSet(null)?.invoke()
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    fun cancelActiveTransfer() {
        activeCancelAction.get()?.invoke()
    }

    private suspend fun handleClient(initialSocket: Socket) {
        val activeSinks = ConcurrentHashMap<Long, PendingMediaSink>()
        val completedRecords = mutableListOf<ReceivedFileRecord>()
        val wifiUpgradeRef = AtomicReference<QuickShareWifiUpgrade?>(null)
        val userCanceled = AtomicBoolean(false)
        val userDeclined = AtomicBoolean(false)
        val transferAccepted = AtomicBoolean(false)
        val transferCompletedNotified = AtomicBoolean(false)
        val peerUpgradeRejected = AtomicBoolean(false)
        var sessionSenderName: String? = null
        var sessionAttemptedFileName: String? = null
        var errorMessage: String? = null
        var transferAttemptNotified = false
        var keepAliveJob: Job? = null
        var consentJob: Job? = null
        var upgradeJob: Job? = null

        configureSocket(initialSocket, HANDSHAKE_TIMEOUT_MS)

        val channel = ActiveChannel(
            socket = initialSocket,
            input = DataInputStream(
                BufferedInputStream(initialSocket.getInputStream(), STREAM_BUFFER_SIZE)
            ),
            output = DataOutputStream(
                BufferedOutputStream(initialSocket.getOutputStream(), STREAM_BUFFER_SIZE)
            )
        )
        val scratchBuffer = QuickShareFraming.ReusableFrameBuffer()
        val frameTimings = QuickShareFraming.FrameReadTimings()
        var cancelAction: (() -> Unit)? = null

        try {
            // 1. Plaintext CONNECTION_REQUEST (silently ignore empty TCP reachability probes)
            val connectionRequestRaw = try {
                scratchBuffer.readFrame(channel.input)
            } catch (_: EOFException) {
                Log.d(TAG, "Ignoring empty pre-handshake TCP probe connection")
                return
            }
            val connectionRequestFrame = OfflineWireFormatsProto.OfflineFrame.parseFrom(
                connectionRequestRaw
            )
            val connectionRequest = parseConnectionRequest(connectionRequestFrame)
            val senderName = connectionRequest.senderName
            sessionSenderName = senderName
            val senderDeviceType = connectionRequest.deviceType
            val peerEndpointId = connectionRequest.endpointId
            val peerRequestedMediums = connectionRequestFrame.v1.connectionRequest.mediumsList
            Log.i(
                TAG,
                "Incoming Quick Share connection from $senderName ($senderDeviceType, id=$peerEndpointId, remote=${initialSocket.remoteSocketAddress}, rcvBuf=${initialSocket.receiveBufferSize}, mediums=$peerRequestedMediums)"
            )
            onTransferAttempted()
            transferAttemptNotified = true

            // 2. UKEY2 Responder Handshake (P256_SHA512)
            val handshake = Ukey2Handshake.forResponder(Ukey2Handshake.HandshakeCipher.P256_SHA512)
            val clientInit = QuickShareFraming.readFrame(channel.input)
            handshake.parseHandshakeMessage(clientInit)

            val serverInit = handshake.getNextHandshakeMessage()
            QuickShareFraming.writeFrame(channel.output, serverInit)

            val clientFinish = QuickShareFraming.readFrame(channel.input)
            handshake.parseHandshakeMessage(clientFinish)

            val authString = handshake.getVerificationString(
                QuickShareFraming.VERIFICATION_STRING_LENGTH
            )
            val pinCode = QuickShareFraming.deriveFourDigitPin(authString)
            handshake.verifyHandshake()
            val crypto: FastD2DCrypto = FastD2DCrypto.fromConnectionContext(
                handshake.toConnectionContext()
            )

            // 3. Plaintext CONNECTION_RESPONSE exchange
            val peerConnResp = OfflineWireFormatsProto.OfflineFrame.parseFrom(
                scratchBuffer.readFrame(channel.input)
            )
            if (!peerConnResp.hasV1() ||
                peerConnResp.v1.type != OfflineWireFormatsProto.V1Frame.FrameType.CONNECTION_RESPONSE
            ) {
                throw IOException("Expected CONNECTION_RESPONSE, received ${peerConnResp.v1.type}")
            }
            QuickShareFraming.writeFrame(
                channel.output,
                QuickShareFraming.buildConnectionResponseFrame(accept = true).toByteArray()
            )

            val writeLock = Any()
            val keepAliveSeq = AtomicInteger(1)

            fun sendEncrypted(frame: OfflineWireFormatsProto.OfflineFrame) {
                synchronized(writeLock) {
                    QuickShareFraming.writeEncryptedFrame(channel.output, crypto, frame)
                }
            }

            fun sendSharing(frame: WireFormatProto.Frame) {
                synchronized(writeLock) {
                    QuickShareFraming.writeSharingFrame(channel.output, crypto, frame)
                }
            }

            val registeredCancelAction: () -> Unit = {
                if (userCanceled.compareAndSet(false, true)) {
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            sendSharing(QuickShareFraming.buildSharingCancelFrame())
                        }
                        for (payloadId in activeSinks.keys.toList()) {
                            runCatching {
                                sendEncrypted(QuickShareFraming.buildPayloadCanceledFrame(payloadId))
                            }
                        }
                        sendSafeDisconnect(::sendEncrypted)
                        runCatching { channel.socket.close() }
                        runCatching { channel.priorSocket?.close() }
                    }
                }
            }
            cancelAction = registeredCancelAction
            activeCancelAction.set(registeredCancelAction)

            // 4. Switch to encrypted channel & send PairedKeyEncryptionFrame
            sendSharing(QuickShareFraming.buildPairedKeyEncryptionFrame())
            channel.socket.soTimeout = 0

            keepAliveJob = scope.launch(Dispatchers.IO) {
                while (isActive && !channel.socket.isClosed) {
                    delay(QuickShareFraming.KEEP_ALIVE_INTERVAL_MS)
                    if (channel.socket.isClosed) break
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
            val totalExpectedBytes = AtomicLong(0L)
            var totalBytesReceived = 0L
            val totalExpectedFiles = AtomicInteger(0)
            var completedFilesCount = 0
            var lastProgressEmitMs = 0L
            var lastSpeedSampleMs = 0L
            var lastSpeedSampleBytes = 0L
            var smoothedBytesPerSec = 0.0
            val bandwidthUpgraded = AtomicBoolean(false)
            val upgradeInProgress = AtomicBoolean(false)
            val upgradedChannelDeferred = AtomicReference<CompletableDeferred<PendingUpgradedChannel>?>(null)

            fun triggerBandwidthUpgradeAsync(
                reason: String,
                advertiseP2pAsHotspot: Boolean = false
            ) {
                if (!ENABLE_WIFI_BANDWIDTH_UPGRADE) return
                if (bandwidthUpgraded.get() || !upgradeInProgress.compareAndSet(false, true)) {
                    return
                }
                peerUpgradeRejected.set(false)
                val readyDeferred = CompletableDeferred<PendingUpgradedChannel>()
                upgradedChannelDeferred.set(readyDeferred)

                upgradeJob = scope.launch(Dispatchers.IO) {
                    val upgrade = QuickShareWifiUpgrade(appContext)
                    wifiUpgradeRef.set(upgrade)
                    var upgradedSocket: Socket? = null
                    try {
                        Log.i(
                            TAG,
                            "Starting async bandwidth upgrade ($reason, advertiseAsHotspot=$advertiseP2pAsHotspot)"
                        )
                        val info = upgrade.start(advertiseP2pAsHotspot = advertiseP2pAsHotspot)
                        Log.i(
                            TAG,
                            "Bandwidth upgrade ready (${info.medium}, ssid=${info.ssid}, gateway=${info.gateway}:${info.port}, freq=${info.frequency})"
                        )
                        sendEncrypted(QuickShareFraming.buildUpgradePathAvailableFrame(info))

                        val accepted = upgrade.acceptClient()
                        upgradedSocket = accepted
                        configureSocket(accepted, HANDSHAKE_TIMEOUT_MS)

                        val upgradedInput = DataInputStream(
                            BufferedInputStream(accepted.getInputStream(), STREAM_BUFFER_SIZE)
                        )
                        val upgradedOutput = DataOutputStream(
                            BufferedOutputStream(accepted.getOutputStream(), STREAM_BUFFER_SIZE)
                        )

                        val (introFrame, introWasEncrypted) = readClientIntroductionFrame(
                            upgradedInput,
                            crypto
                        )
                        val negotiation = introFrame.v1.bandwidthUpgradeNegotiation
                        val introEndpointId = negotiation.clientIntroduction.endpointId
                        if (peerEndpointId.isNotBlank() &&
                            introEndpointId.isNotBlank() &&
                            introEndpointId != peerEndpointId
                        ) {
                            throw IOException(
                                "CLIENT_INTRODUCTION endpointId mismatch: expected=$peerEndpointId got=$introEndpointId"
                            )
                        }
                        Log.i(
                            TAG,
                            "Verified CLIENT_INTRODUCTION for endpoint=$introEndpointId; switching output channel"
                        )

                        val ackFrame = QuickShareFraming.buildClientIntroductionAckFrame()
                        val priorSocket = channel.socket
                        if (!introWasEncrypted) {
                            // Standard Nearby Connections: send plaintext ACK first so peer can flush prior channel
                            QuickShareFraming.writeFrame(upgradedOutput, ackFrame.toByteArray())
                            synchronized(writeLock) {
                                QuickShareFraming.writeEncryptedFrame(
                                    channel.output,
                                    crypto,
                                    QuickShareFraming.buildLastWriteToPriorChannelFrame()
                                )
                                channel.priorSocket = priorSocket
                                channel.socket = accepted
                                channel.output = upgradedOutput
                            }
                        } else {
                            // Encrypted ACK must follow LAST_WRITE_TO_PRIOR_CHANNEL in UKEY2 sequence order
                            synchronized(writeLock) {
                                QuickShareFraming.writeEncryptedFrame(
                                    channel.output,
                                    crypto,
                                    QuickShareFraming.buildLastWriteToPriorChannelFrame()
                                )
                                channel.priorSocket = priorSocket
                                channel.socket = accepted
                                channel.output = upgradedOutput
                                QuickShareFraming.writeEncryptedFrame(upgradedOutput, crypto, ackFrame)
                            }
                        }

                        readyDeferred.complete(
                            PendingUpgradedChannel(
                                socket = accepted,
                                input = upgradedInput,
                                medium = info.medium
                            )
                        )
                    } catch (ce: CancellationException) {
                        readyDeferred.cancel(ce)
                        runCatching { upgradedSocket?.close() }
                        if (wifiUpgradeRef.compareAndSet(upgrade, null)) {
                            upgrade.stop()
                        }
                        throw ce
                    } catch (t: Throwable) {
                        val wasPeerRejected = peerUpgradeRejected.getAndSet(false)
                        if (!wasPeerRejected) {
                            Log.w(TAG, "Bandwidth upgrade failed ($reason); continuing on prior channel", t)
                        }
                        readyDeferred.completeExceptionally(t)
                        upgradedChannelDeferred.compareAndSet(readyDeferred, null)
                        upgradeInProgress.set(false)
                        runCatching { upgradedSocket?.close() }
                        if (wifiUpgradeRef.compareAndSet(upgrade, null)) {
                            upgrade.stop()
                        }
                        if (!wasPeerRejected && !channel.socket.isClosed && !userCanceled.get()) {
                            runCatching {
                                sendEncrypted(QuickShareFraming.buildUpgradeFailureFrame())
                            }
                        }
                    }
                }
            }

            fun completeUpgradedInputSwitch(pending: PendingUpgradedChannel) {
                if (!bandwidthUpgraded.compareAndSet(false, true)) return
                val oldSocket = channel.priorSocket
                pending.socket.soTimeout = 0
                channel.input = pending.input
                upgradeInProgress.set(false)
                upgradedChannelDeferred.set(null)
                runCatching {
                    sendEncrypted(QuickShareFraming.buildSafeToClosePriorChannelFrame())
                }
                runCatching { oldSocket?.close() }
                channel.priorSocket = null
                Log.i(TAG, "Bandwidth upgrade handoff complete; receiving on ${pending.medium}")
            }

            fun emitProgress(fileName: String, force: Boolean = false) {
                val now = SystemClock.elapsedRealtime()
                if (lastSpeedSampleMs == 0L) {
                    lastSpeedSampleMs = now
                    lastSpeedSampleBytes = totalBytesReceived
                } else {
                    val elapsedMs = now - lastSpeedSampleMs
                    if (elapsedMs >= SPEED_SAMPLE_WINDOW_MS || (force && elapsedMs > 0L)) {
                        val deltaBytes = (totalBytesReceived - lastSpeedSampleBytes).coerceAtLeast(0L)
                        val instantBps = (deltaBytes * 1000.0) / elapsedMs.toDouble()
                        smoothedBytesPerSec = if (smoothedBytesPerSec <= 0.0) {
                            instantBps
                        } else {
                            smoothedBytesPerSec * 0.65 + instantBps * 0.35
                        }
                        lastSpeedSampleMs = now
                        lastSpeedSampleBytes = totalBytesReceived
                    }
                }
                if (force || now - lastProgressEmitMs >= PROGRESS_THROTTLE_MS) {
                    lastProgressEmitMs = now
                    onProgress(
                        TransferProgress(
                            senderName = senderName,
                            currentFileName = fileName,
                            bytesTransferred = totalBytesReceived,
                            totalBytes = totalExpectedBytes.get(),
                            completedFiles = completedFilesCount,
                            totalFiles = totalExpectedFiles.get(),
                            bytesPerSecond = smoothedBytesPerSec
                        )
                    )
                }
            }

            suspend fun processPayloadTransfer(
                transfer: OfflineWireFormatsProto.PayloadTransferFrame,
                timings: QuickShareFraming.FrameReadTimings
            ): Boolean {
                if (transfer.packetType ==
                    OfflineWireFormatsProto.PayloadTransferFrame.PacketType.CONTROL
                ) {
                    val event = transfer.controlMessage.event
                    if (event == OfflineWireFormatsProto.PayloadTransferFrame.ControlMessage.EventType.PAYLOAD_CANCELED ||
                        event == OfflineWireFormatsProto.PayloadTransferFrame.ControlMessage.EventType.PAYLOAD_ERROR
                    ) {
                        errorMessage = "Transfer canceled by sender"
                        return false
                    }
                    return true
                }

                if (transfer.packetType !=
                    OfflineWireFormatsProto.PayloadTransferFrame.PacketType.DATA
                ) {
                    return true
                }

                val header = transfer.payloadHeader
                val chunk = transfer.payloadChunk
                val payloadId = header.id
                val isLastChunk = (chunk.flags and QuickShareFraming.LAST_CHUNK_FLAG) != 0

                when (header.type) {
                    OfflineWireFormatsProto.PayloadTransferFrame.PayloadHeader.PayloadType.BYTES -> {
                        if (header.totalSize > QuickShareFraming.MAX_FRAME_SIZE) {
                            throw IOException("BYTES payload exceeds limit: ${header.totalSize}")
                        }
                        val buffer = bytesBuffers.getOrPut(payloadId) { ByteArrayOutputStream() }
                        if (chunk.offset != buffer.size().toLong()) {
                            throw IOException(
                                "Unexpected BYTES offset ${chunk.offset}, expected ${buffer.size()}"
                            )
                        }
                        if (chunk.hasBody() && !chunk.body.isEmpty) {
                            chunk.body.writeTo(buffer)
                        }
                        if (isLastChunk) {
                            val completeBytes = buffer.toByteArray()
                            bytesBuffers.remove(payloadId)

                            val textSink = activeSinks.remove(payloadId)
                            if (textSink != null) {
                                textSink.recordFrameTimings(timings)
                                if (completeBytes.isNotEmpty()) {
                                    textSink.enqueueChunk(ByteString.copyFrom(completeBytes))
                                    textSink.bytesWritten += completeBytes.size
                                    totalBytesReceived += completeBytes.size
                                }
                                completedFilesCount++
                                val record = finalizeMediaSink(textSink)
                                completedRecords.add(record)
                                emitProgress(textSink.fileName, force = true)
                                if (activeSinks.isEmpty() && transferAccepted.get()) {
                                    if (transferCompletedNotified.compareAndSet(false, true)) {
                                        onTransferCompleted(completedRecords.toList())
                                    }
                                    sendSafeDisconnect(::sendEncrypted)
                                    return false
                                }
                            } else {
                                val sharingFrame = WireFormatProto.Frame.parseFrom(completeBytes)
                                val shouldContinue = handleSharingFrame(
                                    sharingFrame = sharingFrame,
                                    senderName = senderName,
                                    senderDeviceType = senderDeviceType,
                                    pinCode = pinCode,
                                    channel = channel,
                                    sendSharing = ::sendSharing,
                                    sendEncrypted = ::sendEncrypted,
                                    activeSinks = activeSinks,
                                    onConsentJobStarted = { job -> consentJob = job },
                                    onIntroductionParsed = { firstFileName ->
                                        sessionAttemptedFileName = firstFileName
                                    },
                                    onDeclined = {
                                        userDeclined.set(true)
                                    },
                                    onAccepted = { expectedBytes, expectedFiles, firstName ->
                                        totalExpectedBytes.set(expectedBytes)
                                        totalExpectedFiles.set(expectedFiles)
                                        transferAccepted.set(true)
                                        emitProgress(firstName, force = true)
                                    },
                                    onAfterAcceptSent = {
                                        if (ENABLE_WIFI_BANDWIDTH_UPGRADE) {
                                            val peerSupportsWifiDirect = peerRequestedMediums.isEmpty() ||
                                                peerRequestedMediums.contains(
                                                    OfflineWireFormatsProto.ConnectionRequestFrame.Medium.WIFI_DIRECT
                                                )
                                            val peerSupportsHotspot = peerRequestedMediums.isEmpty() ||
                                                peerRequestedMediums.contains(
                                                    OfflineWireFormatsProto.ConnectionRequestFrame.Medium.WIFI_HOTSPOT
                                                )
                                            if (peerSupportsHotspot || peerSupportsWifiDirect) {
                                                triggerBandwidthUpgradeAsync(
                                                    reason = "post-ACCEPT",
                                                    advertiseP2pAsHotspot = peerSupportsHotspot
                                                )
                                            }
                                        }
                                    },
                                    onCanceled = { reason ->
                                        errorMessage = reason
                                    }
                                )
                                if (!shouldContinue) return false
                            }
                        }
                    }

                    OfflineWireFormatsProto.PayloadTransferFrame.PayloadHeader.PayloadType.FILE -> {
                        val sink = activeSinks[payloadId]
                            ?: throw IOException("Unknown FILE payload ID: $payloadId")
                        if (chunk.offset != sink.bytesWritten) {
                            throw IOException(
                                "Unexpected FILE offset ${chunk.offset}, expected ${sink.bytesWritten}"
                            )
                        }
                        sink.recordFrameTimings(timings)
                        if (chunk.hasBody() && !chunk.body.isEmpty) {
                            val body = chunk.body
                            val size = body.size()
                            sink.enqueueChunk(body)
                            sink.bytesWritten += size
                            totalBytesReceived += size
                            emitProgress(sink.fileName, force = false)
                        }
                        if (isLastChunk) {
                            activeSinks.remove(payloadId)
                            val record = finalizeMediaSink(sink)
                            completedRecords.add(record)
                            completedFilesCount++
                            emitProgress(sink.fileName, force = true)
                            if (activeSinks.isEmpty() && transferAccepted.get()) {
                                if (transferCompletedNotified.compareAndSet(false, true)) {
                                    onTransferCompleted(completedRecords.toList())
                                }
                                sendSafeDisconnect(::sendEncrypted)
                                return false
                            }
                        }
                    }

                    else -> {
                        Log.d(TAG, "Ignoring unsupported payload type: ${header.type}")
                    }
                }
                return true
            }

            // 5. Encrypted frame loop (bandwidth upgrade triggers post-ACCEPT or on peer BANDWIDTH_UPGRADE_RETRY)
            while (!channel.socket.isClosed) {
                val frame = try {
                    QuickShareFraming.readEncryptedFrameTimed(
                        channel.input,
                        crypto,
                        scratchBuffer,
                        frameTimings
                    )
                } catch (_: EOFException) {
                    val deferred = upgradedChannelDeferred.get()
                    if (!bandwidthUpgraded.get() && deferred != null) {
                        val pending = withTimeoutOrNull(PRIOR_CHANNEL_DRAIN_TIMEOUT_MS) {
                            runCatching { deferred.await() }.getOrNull()
                        }
                        if (pending != null) {
                            completeUpgradedInputSwitch(pending)
                            continue
                        }
                    }
                    break
                } catch (ioe: IOException) {
                    val deferred = upgradedChannelDeferred.get()
                    if (!bandwidthUpgraded.get() && deferred != null && !userCanceled.get()) {
                        val pending = withTimeoutOrNull(PRIOR_CHANNEL_DRAIN_TIMEOUT_MS) {
                            runCatching { deferred.await() }.getOrNull()
                        }
                        if (pending != null) {
                            completeUpgradedInputSwitch(pending)
                            continue
                        }
                    }
                    throw ioe
                }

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

                    OfflineWireFormatsProto.V1Frame.FrameType.DISCONNECTION -> {
                        Log.i(TAG, "Peer requested disconnection")
                        break
                    }

                    OfflineWireFormatsProto.V1Frame.FrameType.BANDWIDTH_UPGRADE_RETRY -> {
                        val retryMediums = if (v1.hasBandwidthUpgradeRetry()) {
                            v1.bandwidthUpgradeRetry.supportedMediumList
                        } else {
                            emptyList()
                        }
                        if (!ENABLE_WIFI_BANDWIDTH_UPGRADE) {
                            Log.d(
                                TAG,
                                "Declining BANDWIDTH_UPGRADE_RETRY (mediums=$retryMediums); staying on WIFI_LAN"
                            )
                            runCatching {
                                sendEncrypted(QuickShareFraming.buildUpgradeFailureFrame())
                            }
                        } else {
                            Log.i(
                                TAG,
                                "Peer sent BANDWIDTH_UPGRADE_RETRY (mediums=$retryMediums); initiating bandwidth upgrade"
                            )
                            val preferHotspot = retryMediums.isEmpty() ||
                                retryMediums.contains(
                                    OfflineWireFormatsProto.BandwidthUpgradeRetryFrame.Medium.WIFI_HOTSPOT
                                )
                            triggerBandwidthUpgradeAsync(
                                reason = "peer BANDWIDTH_UPGRADE_RETRY",
                                advertiseP2pAsHotspot = preferHotspot
                            )
                        }
                    }

                    OfflineWireFormatsProto.V1Frame.FrameType.BANDWIDTH_UPGRADE_NEGOTIATION -> {
                        val negotiation = v1.bandwidthUpgradeNegotiation
                        when (negotiation.eventType) {
                            OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.UPGRADE_PATH_REQUEST -> {
                                if (!ENABLE_WIFI_BANDWIDTH_UPGRADE) {
                                    Log.d(
                                        TAG,
                                        "Declining peer UPGRADE_PATH_REQUEST; staying on WIFI_LAN"
                                    )
                                    runCatching {
                                        sendEncrypted(QuickShareFraming.buildUpgradeFailureFrame())
                                    }
                                } else {
                                    Log.i(TAG, "Peer requested bandwidth upgrade")
                                    triggerBandwidthUpgradeAsync(
                                        reason = "peer UPGRADE_PATH_REQUEST",
                                        advertiseP2pAsHotspot = true
                                    )
                                }
                            }

                            OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.LAST_WRITE_TO_PRIOR_CHANNEL -> {
                                Log.i(TAG, "Received LAST_WRITE_TO_PRIOR_CHANNEL; switching input stream")
                                val deferred = upgradedChannelDeferred.get()
                                if (!bandwidthUpgraded.get() && deferred != null) {
                                    val pending = withTimeoutOrNull(PRIOR_CHANNEL_DRAIN_TIMEOUT_MS) {
                                        runCatching { deferred.await() }.getOrNull()
                                    }
                                    if (pending != null) {
                                        completeUpgradedInputSwitch(pending)
                                    } else {
                                        Log.w(TAG, "Upgraded channel was not ready on LAST_WRITE_TO_PRIOR_CHANNEL")
                                    }
                                }
                            }

                            OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.SAFE_TO_CLOSE_PRIOR_CHANNEL -> {
                                Log.d(TAG, "Received SAFE_TO_CLOSE_PRIOR_CHANNEL")
                                runCatching { channel.priorSocket?.close() }
                                channel.priorSocket = null
                            }

                            OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.UPGRADE_FAILURE -> {
                                Log.w(
                                    TAG,
                                    "Peer reported bandwidth upgrade failure: ${negotiation.toString().replace('\n', ' ').trim()}"
                                )
                                peerUpgradeRejected.set(true)
                                upgradeJob?.cancel()
                                upgradeInProgress.set(false)
                                upgradedChannelDeferred.set(null)
                                wifiUpgradeRef.getAndSet(null)?.stop()
                            }

                            else -> {
                                Log.d(TAG, "Ignoring bandwidth upgrade event: ${negotiation.eventType}")
                            }
                        }
                    }

                    OfflineWireFormatsProto.V1Frame.FrameType.PAYLOAD_TRANSFER -> {
                        if (!processPayloadTransfer(v1.payloadTransfer, frameTimings)) {
                            break
                        }
                    }

                    else -> {
                        Log.d(TAG, "Ignoring unhandled OfflineFrame type: ${v1.type}")
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (userCanceled.get()) {
                errorMessage = "Transfer canceled"
            } else if (!channel.socket.isClosed || completedRecords.isEmpty()) {
                Log.e(TAG, "Quick Share receive session failed", t)
                errorMessage = t.message ?: "Transfer failed"
            }
        } finally {
            cancelAction?.let { activeCancelAction.compareAndSet(it, null) }
            keepAliveJob?.cancel()
            consentJob?.cancel()
            upgradeJob?.cancel()
            if (completedRecords.isNotEmpty() && transferCompletedNotified.compareAndSet(false, true)) {
                runCatching { onTransferCompleted(completedRecords.toList()) }
            }
            if (userCanceled.get() && errorMessage == null) {
                errorMessage = "Transfer canceled"
            } else if (errorMessage == null &&
                !userDeclined.get() &&
                completedRecords.isEmpty() &&
                (sessionAttemptedFileName != null || activeSinks.isNotEmpty() || transferAccepted.get())
            ) {
                errorMessage = "Connection closed before transfer completed"
            }
            withContext(NonCancellable) {
                activeSinks.values.forEach { sink ->
                    runCatching { sink.writeChannel.close() }
                    runCatching { sink.writerJob.cancelAndJoin() }
                    runCatching {
                        if (sink.isSafDocument) {
                            DocumentsContract.deleteDocument(appContext.contentResolver, sink.uri)
                        } else {
                            appContext.contentResolver.delete(sink.uri, null, null)
                        }
                    }
                }
                activeSinks.clear()
            }
            runCatching { channel.socket.close() }
            runCatching { channel.priorSocket?.close() }
            wifiUpgradeRef.getAndSet(null)?.stop()
            if (transferAttemptNotified) {
                onSessionEnded(sessionSenderName, sessionAttemptedFileName, errorMessage)
            }
        }
    }

    private fun readClientIntroductionFrame(
        input: DataInputStream,
        crypto: FastD2DCrypto
    ): Pair<OfflineWireFormatsProto.OfflineFrame, Boolean> {
        val raw = QuickShareFraming.readFrame(input)
        val plain = runCatching {
            OfflineWireFormatsProto.OfflineFrame.parseFrom(raw)
        }.getOrNull()

        if (plain != null &&
            plain.hasV1() &&
            plain.v1.type == OfflineWireFormatsProto.V1Frame.FrameType.BANDWIDTH_UPGRADE_NEGOTIATION &&
            plain.v1.bandwidthUpgradeNegotiation.eventType ==
            OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.CLIENT_INTRODUCTION
        ) {
            return plain to false
        }

        val decrypted = QuickShareFraming.decryptFrame(crypto, raw)
        if (!decrypted.hasV1() ||
            decrypted.v1.type != OfflineWireFormatsProto.V1Frame.FrameType.BANDWIDTH_UPGRADE_NEGOTIATION ||
            decrypted.v1.bandwidthUpgradeNegotiation.eventType !=
            OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.CLIENT_INTRODUCTION
        ) {
            throw IOException("Expected CLIENT_INTRODUCTION frame on upgraded channel")
        }
        return decrypted to true
    }

    private fun configureSocket(socket: Socket, soTimeoutMs: Int) {
        // Leave SO_RCVBUF / SO_SNDBUF unset so Linux TCP auto-tuning can expand up to tcp_rmem max.
        socket.tcpNoDelay = true
        socket.keepAlive = true
        socket.soTimeout = soTimeoutMs
    }

    private fun handleSharingFrame(
        sharingFrame: WireFormatProto.Frame,
        senderName: String,
        senderDeviceType: DeviceType,
        pinCode: String,
        channel: ActiveChannel,
        sendSharing: (WireFormatProto.Frame) -> Unit,
        sendEncrypted: (OfflineWireFormatsProto.OfflineFrame) -> Unit,
        activeSinks: ConcurrentHashMap<Long, PendingMediaSink>,
        onConsentJobStarted: (Job) -> Unit,
        onIntroductionParsed: (firstFileName: String) -> Unit,
        onDeclined: () -> Unit,
        onAccepted: (totalBytes: Long, totalFiles: Int, firstFileName: String) -> Unit,
        onAfterAcceptSent: () -> Unit,
        onCanceled: (String) -> Unit
    ): Boolean {
        if (!sharingFrame.hasV1()) return true
        val v1 = sharingFrame.v1
        return when (v1.type) {
            WireFormatProto.V1Frame.FrameType.PAIRED_KEY_ENCRYPTION -> {
                sendSharing(
                    QuickShareFraming.buildPairedKeyResultFrame(
                        WireFormatProto.PairedKeyResultFrame.Status.UNABLE
                    )
                )
                true
            }

            WireFormatProto.V1Frame.FrameType.PAIRED_KEY_RESULT -> true

            WireFormatProto.V1Frame.FrameType.CANCEL -> {
                onCanceled("Transfer canceled by sender")
                sendSafeDisconnect(sendEncrypted)
                false
            }

            WireFormatProto.V1Frame.FrameType.INTRODUCTION -> {
                val intro = v1.introduction
                val incomingFiles = buildList {
                    for (meta in intro.fileMetadataList) {
                        add(
                            IncomingFileInfo(
                                payloadId = meta.payloadId,
                                name = sanitizeFileName(meta.name),
                                size = meta.size.coerceAtLeast(0L),
                                mimeType = meta.mimeType.ifBlank { "application/octet-stream" },
                                isTextPayload = false
                            )
                        )
                    }
                    for (text in intro.textMetadataList) {
                        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
                        val fileName = sanitizeFileName(
                            if (text.textTitle.isNotBlank()) "${text.textTitle}.txt" else "SharedText_$stamp.txt"
                        )
                        add(
                            IncomingFileInfo(
                                payloadId = text.payloadId,
                                name = fileName,
                                size = text.size.coerceAtLeast(0L),
                                mimeType = "text/plain",
                                isTextPayload = true
                            )
                        )
                    }
                }

                if (incomingFiles.isEmpty()) {
                    sendSharing(
                        QuickShareFraming.buildSharingResponseFrame(
                            WireFormatProto.ConnectionResponseFrame.Status.UNSUPPORTED_ATTACHMENT_TYPE
                        )
                    )
                    sendSafeDisconnect(sendEncrypted)
                    onCanceled("Unsupported attachment type")
                    return false
                }

                val totalBytes = incomingFiles.sumOf { it.size }
                onIntroductionParsed(
                    if (incomingFiles.size == 1) {
                        incomingFiles.first().name
                    } else {
                        "${incomingFiles.first().name} (+${incomingFiles.size - 1} more)"
                    }
                )
                val request = IncomingTransferRequest(
                    transferId = UUID.randomUUID().toString(),
                    senderName = senderName,
                    senderDeviceType = senderDeviceType,
                    pinCode = pinCode,
                    files = incomingFiles,
                    totalBytes = totalBytes
                )

                val job = scope.launch(Dispatchers.IO) {
                    val accepted = onPendingTransfer(request)
                    if (channel.socket.isClosed) return@launch
                    if (!accepted) {
                        onDeclined()
                        runCatching {
                            sendSharing(
                                QuickShareFraming.buildSharingResponseFrame(
                                    WireFormatProto.ConnectionResponseFrame.Status.REJECT
                                )
                            )
                            sendSafeDisconnect(sendEncrypted)
                            channel.socket.close()
                        }
                        return@launch
                    }

                    try {
                        for (file in incomingFiles) {
                            activeSinks[file.payloadId] = createMediaStoreSink(file, senderName)
                        }
                        onAccepted(
                            totalBytes,
                            incomingFiles.size,
                            incomingFiles.firstOrNull()?.name ?: ""
                        )
                        sendSharing(
                            QuickShareFraming.buildSharingResponseFrame(
                                WireFormatProto.ConnectionResponseFrame.Status.ACCEPT
                            )
                        )
                        onAfterAcceptSent()
                    } catch (t: Throwable) {
                        Log.e(TAG, "Failed preparing MediaStore sinks", t)
                        onCanceled(t.message ?: "Failed to create destination file")
                        runCatching { channel.socket.close() }
                    }
                }
                onConsentJobStarted(job)
                true
            }

            else -> true
        }
    }

    private fun parseConnectionRequest(
        frame: OfflineWireFormatsProto.OfflineFrame
    ): ParsedConnectionRequest {
        if (!frame.hasV1() ||
            frame.v1.type != OfflineWireFormatsProto.V1Frame.FrameType.CONNECTION_REQUEST ||
            !frame.v1.hasConnectionRequest()
        ) {
            throw IOException("Expected CONNECTION_REQUEST frame")
        }
        val req = frame.v1.connectionRequest
        val endpointId = req.endpointId.orEmpty()
        if (req.hasEndpointInfo()) {
            QuickShareFraming.parseEndpointInfo(req.endpointInfo.toByteArray())?.let { (name, type) ->
                return ParsedConnectionRequest(name, type, endpointId)
            }
        }
        val fallbackName = req.endpointName.ifBlank { "Nearby Device" }
        return ParsedConnectionRequest(fallbackName, DeviceType.PHONE, endpointId)
    }

    private fun createMediaStoreSink(
        file: IncomingFileInfo,
        senderName: String
    ): PendingMediaSink {
        val resolver = appContext.contentResolver
        val folderConfig = QuickSharePrefs.getDownloadFolder(appContext)
        var isSafDocument = false
        var uri: Uri? = null

        if (!folderConfig.treeUri.isNullOrBlank()) {
            val safUri = runCatching {
                val treeUri = Uri.parse(folderConfig.treeUri)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri,
                    DocumentsContract.getTreeDocumentId(treeUri)
                )
                DocumentsContract.createDocument(resolver, parentDocUri, file.mimeType, file.name)
            }.onFailure {
                Log.w(TAG, "SAF destination unavailable (${it.message}); falling back to MediaStore")
            }.getOrNull()
            if (safUri != null) {
                uri = safUri
                isSafDocument = true
            }
        }

        if (uri == null) {
            val targetRelPath = QuickSharePrefs.normalizeDownloadsRelativePath(folderConfig.relativePath)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, file.mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, targetRelPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Failed to create destination entry for ${file.name}")
        }

        val resolvedUri = uri
        val stream = resolver.openOutputStream(resolvedUri)
            ?: run {
                runCatching {
                    if (isSafDocument) {
                        DocumentsContract.deleteDocument(resolver, resolvedUri)
                    } else {
                        resolver.delete(resolvedUri, null, null)
                    }
                }
                throw IOException("Failed to open output stream for ${file.name}")
            }

        val bufferedOut = BufferedOutputStream(stream, STREAM_BUFFER_SIZE)
        val writeChannel = Channel<ByteString>(capacity = DISK_WRITE_CHANNEL_CAPACITY)
        val diskWriteNs = AtomicLong(0L)
        val writeError = AtomicReference<Throwable?>(null)

        val writerJob = scope.launch(Dispatchers.IO) {
            try {
                for (chunkBody in writeChannel) {
                    val t0 = System.nanoTime()
                    chunkBody.writeTo(bufferedOut)
                    diskWriteNs.addAndGet(System.nanoTime() - t0)
                }
                val tFlush = System.nanoTime()
                bufferedOut.flush()
                diskWriteNs.addAndGet(System.nanoTime() - tFlush)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                writeError.compareAndSet(null, t)
                writeChannel.close(t)
            } finally {
                val tClose = System.nanoTime()
                runCatching { bufferedOut.close() }
                diskWriteNs.addAndGet(System.nanoTime() - tClose)
            }
        }

        return PendingMediaSink(
            uri = resolvedUri,
            isSafDocument = isSafDocument,
            fileName = file.name,
            senderName = senderName,
            mimeType = file.mimeType,
            writeChannel = writeChannel,
            writerJob = writerJob,
            diskWriteNs = diskWriteNs,
            writeError = writeError
        )
    }

    private suspend fun finalizeMediaSink(sink: PendingMediaSink): ReceivedFileRecord {
        // Close channel and wait for dedicated writer coroutine to flush & close cleanly
        sink.writeChannel.close()
        sink.writerJob.join()
        sink.writeError.get()?.let { err ->
            throw IOException("Disk write failed for ${sink.fileName}: ${err.message}", err)
        }

        if (!sink.isSafDocument) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            appContext.contentResolver.update(sink.uri, values, null, null)
        }

        val elapsedNs = (System.nanoTime() - sink.firstChunkStartNs).coerceAtLeast(1L)
        val totalSeconds = elapsedNs / 1_000_000_000.0
        val totalMb = sink.bytesWritten / (1024.0 * 1024.0)
        val avgMbPerSec = if (totalSeconds > 0.0) totalMb / totalSeconds else 0.0
        Log.i(
            PERF_TAG,
            String.format(
                Locale.US,
                "file=%s size=%.2f MB time=%.2fs avg=%.2f MB/s chunks=%d socketRead=%dms ukey2Decrypt=%dms protoParse=%dms diskWrite=%dms",
                sink.fileName,
                totalMb,
                totalSeconds,
                avgMbPerSec,
                sink.chunkCount,
                sink.socketReadNs / 1_000_000L,
                sink.ukey2DecryptNs / 1_000_000L,
                sink.protoParseNs / 1_000_000L,
                sink.diskWriteNs.get() / 1_000_000L
            )
        )

        return ReceivedFileRecord(
            name = sink.fileName,
            size = sink.bytesWritten,
            mimeType = sink.mimeType,
            contentUri = sink.uri.toString(),
            timestampMillis = System.currentTimeMillis(),
            senderName = sink.senderName
        )
    }

    private fun sendSafeDisconnect(sendEncrypted: (OfflineWireFormatsProto.OfflineFrame) -> Unit) {
        runCatching {
            sendEncrypted(QuickShareFraming.buildDisconnectionFrame())
        }
    }

    private fun sanitizeFileName(rawName: String): String {
        val trimmed = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        return trimmed.ifEmpty { "quickshare_file_${System.currentTimeMillis()}" }
    }

    private class ActiveChannel(
        @Volatile var socket: Socket,
        @Volatile var input: DataInputStream,
        @Volatile var output: DataOutputStream,
        @Volatile var priorSocket: Socket? = null
    )

    private class PendingUpgradedChannel(
        val socket: Socket,
        val input: DataInputStream,
        val medium: UpgradeMedium
    )

    private data class ParsedConnectionRequest(
        val senderName: String,
        val deviceType: DeviceType,
        val endpointId: String
    )

    private class PendingMediaSink(
        val uri: Uri,
        val isSafDocument: Boolean,
        val fileName: String,
        val senderName: String,
        val mimeType: String,
        val writeChannel: Channel<ByteString>,
        val writerJob: Job,
        val diskWriteNs: AtomicLong,
        val writeError: AtomicReference<Throwable?>,
        var bytesWritten: Long = 0L,
        var chunkCount: Int = 0,
        var firstChunkStartNs: Long = 0L,
        var socketReadNs: Long = 0L,
        var ukey2DecryptNs: Long = 0L,
        var protoParseNs: Long = 0L
    ) {
        fun recordFrameTimings(timings: QuickShareFraming.FrameReadTimings) {
            if (firstChunkStartNs == 0L) {
                val frameTotalNs = timings.socketReadNs + timings.ukey2DecryptNs + timings.protoParseNs
                firstChunkStartNs = System.nanoTime() - frameTotalNs
            }
            chunkCount++
            socketReadNs += timings.socketReadNs
            ukey2DecryptNs += timings.ukey2DecryptNs
            protoParseNs += timings.protoParseNs
        }

        suspend fun enqueueChunk(body: ByteString) {
            writeError.get()?.let { err ->
                throw IOException("Disk write failed for $fileName: ${err.message}", err)
            }
            writeChannel.send(body)
        }
    }

    companion object {
        private const val TAG = "QuickShareServer"
        private const val PERF_TAG = "QuickSharePerf"
        private const val STREAM_BUFFER_SIZE = 512 * 1024
        private const val DISK_WRITE_CHANNEL_CAPACITY = 32
        private const val HANDSHAKE_TIMEOUT_MS = 30_000
        private const val PRIOR_CHANNEL_DRAIN_TIMEOUT_MS = 4_000L
        private const val PROGRESS_THROTTLE_MS = 400L
        private const val SPEED_SAMPLE_WINDOW_MS = 250L
        // Disabled on Android TV: single-radio STA (wlan0) + P2P/Hotspot (p2p-wlan0-0) fails
        // client association on common TV Wi-Fi drivers, causing 6-30s stalls and UPGRADE_FAILURE.
        private const val ENABLE_WIFI_BANDWIDTH_UPGRADE = false
    }
}
