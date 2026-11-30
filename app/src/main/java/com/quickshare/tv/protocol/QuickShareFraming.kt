package com.quickshare.tv.protocol

import com.carlonzo.ukey2.d2d.D2DConnectionContext
import com.google.protobuf.ByteString
import com.google.protobuf.CodedInputStream
import com.quickshare.tv.proto.connections.OfflineWireFormatsProto
import com.quickshare.tv.proto.sharing.WireFormatProto
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import kotlin.math.abs

object QuickShareFraming {
    const val SERVICE_TYPE = "_FC9F5ED42C8A._tcp."
    const val MAX_FRAME_SIZE = 16 * 1024 * 1024
    const val FILE_CHUNK_SIZE = 512 * 1024
    const val IO_BUFFER_SIZE = 512 * 1024
    const val SOCKET_RECEIVE_BUFFER_SIZE = 1024 * 1024
    const val DEVICE_TYPE_TV = 3
    const val VERIFICATION_STRING_LENGTH = 32
    const val LAST_CHUNK_FLAG = 0x1
    const val KEEP_ALIVE_INTERVAL_MS = 10_000L
    const val KEEP_ALIVE_TIMEOUT_MS = 60_000

    private const val PCP_BYTE: Byte = 0x23
    private val SERVICE_ID_HASH = byteArrayOf(0xFC.toByte(), 0x9F.toByte(), 0x5E.toByte())
    private const val ENDPOINT_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private val secureRandom = SecureRandom()

    /**
     * Reusable scratch buffer for length-prefixed frame reads. Reuses the 4-byte length header
     * and the payload array whenever consecutive frames share the same size (the common case
     * during multi-GB chunked streaming), minimizing GC pressure.
     */
    class ReusableFrameBuffer {
        private val lengthBytes = ByteArray(4)
        private var cachedPayload = ByteArray(0)

        /** Backing array populated by [readFrameIntoBuffer]. Valid range is `0 until returnedLength`. */
        val buffer: ByteArray
            get() = cachedPayload

        @Throws(IOException::class)
        fun readFrame(input: DataInputStream, maxLength: Int = MAX_FRAME_SIZE): ByteArray {
            val length = readFrameIntoBuffer(input, maxLength)
            return if (cachedPayload.size == length) {
                cachedPayload
            } else {
                cachedPayload.copyOf(length)
            }
        }

        /**
         * Reads a length-prefixed frame into [buffer], growing the backing array only when needed
         * so interleaved small frames (e.g. KEEP_ALIVE) never discard the large streaming buffer.
         */
        @Throws(IOException::class)
        fun readFrameIntoBuffer(input: DataInputStream, maxLength: Int = MAX_FRAME_SIZE): Int {
            input.readFully(lengthBytes)
            val length = ((lengthBytes[0].toInt() and 0xFF) shl 24) or
                ((lengthBytes[1].toInt() and 0xFF) shl 16) or
                ((lengthBytes[2].toInt() and 0xFF) shl 8) or
                (lengthBytes[3].toInt() and 0xFF)
            if (length <= 0 || length > maxLength) {
                throw IOException("Invalid frame length: $length")
            }
            if (cachedPayload.size < length) {
                cachedPayload = ByteArray(length)
            }
            input.readFully(cachedPayload, 0, length)
            return length
        }
    }

    /**
     * Reusable per-frame timing breakdown (in nanoseconds) populated by [readEncryptedFrameTimed].
     */
    class FrameReadTimings {
        var socketReadNs: Long = 0L
        var ukey2DecryptNs: Long = 0L
        var protoParseNs: Long = 0L

        fun reset() {
            socketReadNs = 0L
            ukey2DecryptNs = 0L
            protoParseNs = 0L
        }
    }

    fun generateEndpointId(): String =
        buildString(4) {
            repeat(4) {
                append(ENDPOINT_ALPHABET[secureRandom.nextInt(ENDPOINT_ALPHABET.length)])
            }
        }

    fun nextPayloadId(): Long {
        val value = secureRandom.nextLong()
        return if (value == 0L) 1L else abs(value)
    }

    fun encodeBase64Url(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun decodeBase64Url(value: String): ByteArray =
        Base64.getUrlDecoder().decode(value)

    /**
     * Builds the 10-byte Quick Share mDNS service name:
     * [0x23] + 4-char ASCII endpoint ID + [0xFC, 0x9F, 0x5E] + [0x00, 0x00], Base64URL encoded.
     */
    fun buildServiceName(endpointId: String): String {
        require(endpointId.length == 4) { "Endpoint ID must be exactly 4 ASCII characters" }
        val endpointBytes = endpointId.toByteArray(Charsets.US_ASCII)
        val raw = ByteArray(10)
        raw[0] = PCP_BYTE
        System.arraycopy(endpointBytes, 0, raw, 1, 4)
        System.arraycopy(SERVICE_ID_HASH, 0, raw, 5, 3)
        raw[8] = 0x00
        raw[9] = 0x00
        return encodeBase64Url(raw)
    }

    fun parseEndpointIdFromServiceName(serviceName: String): String? {
        return runCatching {
            val decoded = decodeBase64Url(serviceName)
            if (decoded.size >= 8 && decoded[0] == PCP_BYTE) {
                String(decoded, 1, 4, Charsets.US_ASCII)
            } else {
                null
            }
        }.getOrNull()
    }

    /**
     * Builds the Quick Share endpoint info byte payload used both in the mDNS TXT `n` record
     * and in ConnectionRequestFrame.endpoint_info:
     * - Byte 0: (deviceType << 1)
     * - Bytes 1..16: 16 zero bytes
     * - Byte 17: UTF-8 device name length
     * - Bytes 18..: UTF-8 device name
     */
    fun buildEndpointInfo(deviceName: String, deviceType: Int = DEVICE_TYPE_TV): ByteArray {
        val rawName = deviceName.trim().ifEmpty { "Google TV" }.toByteArray(Charsets.UTF_8)
        val nameBytes = if (rawName.size > 63) rawName.copyOf(63) else rawName
        val info = ByteArray(1 + 16 + 1 + nameBytes.size)
        info[0] = ((deviceType and 0x07) shl 1).toByte()
        info[17] = nameBytes.size.toByte()
        System.arraycopy(nameBytes, 0, info, 18, nameBytes.size)
        return info
    }

    fun parseEndpointInfo(data: ByteArray): Pair<String, DeviceType>? {
        if (data.size < 17) return null
        val header = data[0].toInt() and 0xFF
        val deviceType = DeviceType.fromRawValue((header and 0x0E) ushr 1)
        val hasName = (header and 0x10) == 0
        if (!hasName) {
            return "Nearby ${deviceType.label}" to deviceType
        }
        if (data.size < 18) return "Nearby ${deviceType.label}" to deviceType
        val nameLength = data[17].toInt() and 0xFF
        if (nameLength == 0 || data.size < 18 + nameLength) {
            return "Nearby ${deviceType.label}" to deviceType
        }
        val name = String(data, 18, nameLength, Charsets.UTF_8)
            .trim()
            .ifBlank { "Nearby ${deviceType.label}" }
        return name to deviceType
    }

    /**
     * Derives the 4-digit Quick Share PIN from the 32-byte UKEY2 verification string
     * using Google Nearby Connections' signed-byte hash (mod 9973, multiplier 31).
     */
    fun deriveFourDigitPin(authBytes: ByteArray): String {
        var hash = 0
        var multiplier = 1
        for (byte in authBytes) {
            hash = (hash + byte.toInt() * multiplier) % 9973
            multiplier = (multiplier * 31) % 9973
        }
        return String.format(Locale.US, "%04d", abs(hash))
    }

    @Throws(IOException::class)
    fun readFrame(input: DataInputStream, maxLength: Int = MAX_FRAME_SIZE): ByteArray {
        val length = input.readInt()
        if (length <= 0 || length > maxLength) {
            throw IOException("Invalid frame length: $length")
        }
        val buffer = ByteArray(length)
        input.readFully(buffer)
        return buffer
    }

    @Throws(IOException::class)
    fun writeFrame(output: DataOutputStream, payload: ByteArray) {
        output.writeInt(payload.size)
        output.write(payload)
        output.flush()
    }

    @Throws(IOException::class)
    fun writeFrameBuffered(output: DataOutputStream, payload: ByteArray) {
        output.writeInt(payload.size)
        output.write(payload)
    }

    fun encryptFrame(
        context: D2DConnectionContext,
        frame: OfflineWireFormatsProto.OfflineFrame
    ): ByteArray = context.encodeMessageToPeer(frame.toByteArray())

    fun encryptFrame(
        crypto: FastD2DCrypto,
        frame: OfflineWireFormatsProto.OfflineFrame
    ): ByteArray = crypto.encode(frame.toByteArray())

    fun decryptFrame(
        context: D2DConnectionContext,
        encryptedPayload: ByteArray
    ): OfflineWireFormatsProto.OfflineFrame {
        val decrypted = context.decodeMessageFromPeer(encryptedPayload)
        return OfflineWireFormatsProto.OfflineFrame.parseFrom(decrypted)
    }

    fun decryptFrame(
        crypto: FastD2DCrypto,
        encryptedPayload: ByteArray
    ): OfflineWireFormatsProto.OfflineFrame =
        crypto.decodeWith(encryptedPayload, encryptedPayload.size) { bytes, off, len ->
            OfflineWireFormatsProto.OfflineFrame.parseFrom(
                CodedInputStream.newInstance(bytes, off, len)
            )
        }

    @Throws(IOException::class)
    fun writeEncryptedFrame(
        output: DataOutputStream,
        context: D2DConnectionContext,
        frame: OfflineWireFormatsProto.OfflineFrame
    ) {
        writeFrame(output, encryptFrame(context, frame))
    }

    @Throws(IOException::class)
    fun writeEncryptedFrame(
        output: DataOutputStream,
        crypto: FastD2DCrypto,
        frame: OfflineWireFormatsProto.OfflineFrame
    ) {
        writeFrame(output, encryptFrame(crypto, frame))
    }

    @Throws(IOException::class)
    fun readEncryptedFrame(
        input: DataInputStream,
        context: D2DConnectionContext
    ): OfflineWireFormatsProto.OfflineFrame {
        val raw = readFrame(input)
        return decryptFrame(context, raw)
    }

    @Throws(IOException::class)
    fun readEncryptedFrame(
        input: DataInputStream,
        crypto: FastD2DCrypto
    ): OfflineWireFormatsProto.OfflineFrame {
        val raw = readFrame(input)
        return decryptFrame(crypto, raw)
    }

    /**
     * Reads, decrypts, and parses a length-prefixed encrypted OfflineFrame using a reusable
     * scratch buffer and [D2DConnectionContext], populating [timings] with per-stage durations.
     */
    @Throws(IOException::class)
    fun readEncryptedFrameTimed(
        input: DataInputStream,
        context: D2DConnectionContext,
        scratchBuffer: ReusableFrameBuffer,
        timings: FrameReadTimings
    ): OfflineWireFormatsProto.OfflineFrame {
        val t0 = System.nanoTime()
        val raw = scratchBuffer.readFrame(input)
        val t1 = System.nanoTime()
        val decrypted = context.decodeMessageFromPeer(raw)
        val t2 = System.nanoTime()
        val frame = OfflineWireFormatsProto.OfflineFrame.parseFrom(decrypted)
        val t3 = System.nanoTime()
        timings.socketReadNs = t1 - t0
        timings.ukey2DecryptNs = t2 - t1
        timings.protoParseNs = t3 - t2
        return frame
    }

    /**
     * Reads, decrypts, and parses a length-prefixed encrypted OfflineFrame using a reusable
     * scratch buffer and hardware-accelerated [FastD2DCrypto], populating [timings] with
     * per-stage durations.
     */
    @Throws(IOException::class)
    fun readEncryptedFrameTimed(
        input: DataInputStream,
        crypto: FastD2DCrypto,
        scratchBuffer: ReusableFrameBuffer,
        timings: FrameReadTimings
    ): OfflineWireFormatsProto.OfflineFrame {
        val t0 = System.nanoTime()
        val rawLen = scratchBuffer.readFrameIntoBuffer(input)
        val t1 = System.nanoTime()
        var t2 = t1
        val frame = crypto.decodeWith(scratchBuffer.buffer, rawLen) { bytes, off, len ->
            t2 = System.nanoTime()
            OfflineWireFormatsProto.OfflineFrame.parseFrom(
                CodedInputStream.newInstance(bytes, off, len)
            )
        }
        val t3 = System.nanoTime()
        timings.socketReadNs = t1 - t0
        timings.ukey2DecryptNs = t2 - t1
        timings.protoParseNs = t3 - t2
        return frame
    }

    fun buildConnectionRequestFrame(
        endpointId: String,
        deviceName: String,
        deviceType: Int = DEVICE_TYPE_TV
    ): OfflineWireFormatsProto.OfflineFrame {
        val endpointInfo = buildEndpointInfo(deviceName, deviceType)
        val request = OfflineWireFormatsProto.ConnectionRequestFrame.newBuilder()
            .setEndpointId(endpointId)
            .setEndpointName(deviceName)
            .setEndpointInfo(ByteString.copyFrom(endpointInfo))
            .setNonce(secureRandom.nextInt())
            .addMediums(OfflineWireFormatsProto.ConnectionRequestFrame.Medium.WIFI_LAN)
            .setKeepAliveIntervalMillis(KEEP_ALIVE_INTERVAL_MS.toInt())
            .setKeepAliveTimeoutMillis(KEEP_ALIVE_TIMEOUT_MS)
            .build()

        return OfflineWireFormatsProto.OfflineFrame.newBuilder()
            .setVersion(OfflineWireFormatsProto.OfflineFrame.Version.V1)
            .setV1(
                OfflineWireFormatsProto.V1Frame.newBuilder()
                    .setType(OfflineWireFormatsProto.V1Frame.FrameType.CONNECTION_REQUEST)
                    .setConnectionRequest(request)
            )
            .build()
    }

    fun buildConnectionResponseFrame(accept: Boolean = true): OfflineWireFormatsProto.OfflineFrame {
        val response = OfflineWireFormatsProto.ConnectionResponseFrame.newBuilder()
            .setStatus(if (accept) 0 else 8004)
            .setResponse(
                if (accept) {
                    OfflineWireFormatsProto.ConnectionResponseFrame.ResponseStatus.ACCEPT
                } else {
                    OfflineWireFormatsProto.ConnectionResponseFrame.ResponseStatus.REJECT
                }
            )
            .setOsInfo(
                OfflineWireFormatsProto.OsInfo.newBuilder()
                    .setType(OfflineWireFormatsProto.OsInfo.OsType.ANDROID)
            )
            .setMultiplexSocketBitmask(0)
            .setSafeToDisconnectVersion(1)
            .setKeepAliveTimeoutMillis(KEEP_ALIVE_TIMEOUT_MS)
            .build()

        return OfflineWireFormatsProto.OfflineFrame.newBuilder()
            .setVersion(OfflineWireFormatsProto.OfflineFrame.Version.V1)
            .setV1(
                OfflineWireFormatsProto.V1Frame.newBuilder()
                    .setType(OfflineWireFormatsProto.V1Frame.FrameType.CONNECTION_RESPONSE)
                    .setConnectionResponse(response)
            )
            .build()
    }

    fun buildKeepAliveFrame(
        ack: Boolean = true,
        seqNum: Int = 0
    ): OfflineWireFormatsProto.OfflineFrame {
        val keepAlive = OfflineWireFormatsProto.KeepAliveFrame.newBuilder()
            .setAck(ack)
            .setSeqNum(seqNum)
            .build()

        return OfflineWireFormatsProto.OfflineFrame.newBuilder()
            .setVersion(OfflineWireFormatsProto.OfflineFrame.Version.V1)
            .setV1(
                OfflineWireFormatsProto.V1Frame.newBuilder()
                    .setType(OfflineWireFormatsProto.V1Frame.FrameType.KEEP_ALIVE)
                    .setKeepAlive(keepAlive)
            )
            .build()
    }

    fun buildDisconnectionFrame(): OfflineWireFormatsProto.OfflineFrame {
        return OfflineWireFormatsProto.OfflineFrame.newBuilder()
            .setVersion(OfflineWireFormatsProto.OfflineFrame.Version.V1)
            .setV1(
                OfflineWireFormatsProto.V1Frame.newBuilder()
                    .setType(OfflineWireFormatsProto.V1Frame.FrameType.DISCONNECTION)
                    .setDisconnection(
                        OfflineWireFormatsProto.DisconnectionFrame.newBuilder().build()
                    )
            )
            .build()
    }

    fun buildBytesPayloadFrames(
        payloadId: Long,
        data: ByteArray
    ): List<OfflineWireFormatsProto.OfflineFrame> {
        val header = OfflineWireFormatsProto.PayloadTransferFrame.PayloadHeader.newBuilder()
            .setId(payloadId)
            .setType(OfflineWireFormatsProto.PayloadTransferFrame.PayloadHeader.PayloadType.BYTES)
            .setTotalSize(data.size.toLong())
            .setIsSensitive(false)
            .build()

        val dataChunk = OfflineWireFormatsProto.PayloadTransferFrame.newBuilder()
            .setPacketType(OfflineWireFormatsProto.PayloadTransferFrame.PacketType.DATA)
            .setPayloadHeader(header)
            .setPayloadChunk(
                OfflineWireFormatsProto.PayloadTransferFrame.PayloadChunk.newBuilder()
                    .setFlags(0)
                    .setOffset(0L)
                    .setBody(ByteString.copyFrom(data))
            )
            .build()

        val lastChunk = OfflineWireFormatsProto.PayloadTransferFrame.newBuilder()
            .setPacketType(OfflineWireFormatsProto.PayloadTransferFrame.PacketType.DATA)
            .setPayloadHeader(header)
            .setPayloadChunk(
                OfflineWireFormatsProto.PayloadTransferFrame.PayloadChunk.newBuilder()
                    .setFlags(LAST_CHUNK_FLAG)
                    .setOffset(data.size.toLong())
            )
            .build()

        return listOf(
            wrapPayloadTransfer(dataChunk),
            wrapPayloadTransfer(lastChunk)
        )
    }

    fun buildFileChunkFrame(
        payloadId: Long,
        totalSize: Long,
        offset: Long,
        chunkBytes: ByteArray?,
        chunkLength: Int = chunkBytes?.size ?: 0,
        isLastChunk: Boolean,
        fileName: String? = null
    ): OfflineWireFormatsProto.OfflineFrame {
        val headerBuilder = OfflineWireFormatsProto.PayloadTransferFrame.PayloadHeader.newBuilder()
            .setId(payloadId)
            .setType(OfflineWireFormatsProto.PayloadTransferFrame.PayloadHeader.PayloadType.FILE)
            .setTotalSize(totalSize)
            .setIsSensitive(false)
        if (!fileName.isNullOrEmpty()) {
            headerBuilder.setFileName(fileName)
        }

        val chunkBuilder = OfflineWireFormatsProto.PayloadTransferFrame.PayloadChunk.newBuilder()
            .setFlags(if (isLastChunk) LAST_CHUNK_FLAG else 0)
            .setOffset(offset)
        if (chunkBytes != null && chunkLength > 0) {
            chunkBuilder.setBody(ByteString.copyFrom(chunkBytes, 0, chunkLength))
        }

        val transfer = OfflineWireFormatsProto.PayloadTransferFrame.newBuilder()
            .setPacketType(OfflineWireFormatsProto.PayloadTransferFrame.PacketType.DATA)
            .setPayloadHeader(headerBuilder.build())
            .setPayloadChunk(chunkBuilder.build())
            .build()

        return wrapPayloadTransfer(transfer)
    }

    private fun wrapPayloadTransfer(
        transfer: OfflineWireFormatsProto.PayloadTransferFrame
    ): OfflineWireFormatsProto.OfflineFrame {
        return OfflineWireFormatsProto.OfflineFrame.newBuilder()
            .setVersion(OfflineWireFormatsProto.OfflineFrame.Version.V1)
            .setV1(
                OfflineWireFormatsProto.V1Frame.newBuilder()
                    .setType(OfflineWireFormatsProto.V1Frame.FrameType.PAYLOAD_TRANSFER)
                    .setPayloadTransfer(transfer)
            )
            .build()
    }

    fun buildPairedKeyEncryptionFrame(): WireFormatProto.Frame {
        val secretIdHash = ByteArray(6).also { secureRandom.nextBytes(it) }
        val signedData = ByteArray(72).also { secureRandom.nextBytes(it) }
        return WireFormatProto.Frame.newBuilder()
            .setVersion(WireFormatProto.Frame.Version.V1)
            .setV1(
                WireFormatProto.V1Frame.newBuilder()
                    .setType(WireFormatProto.V1Frame.FrameType.PAIRED_KEY_ENCRYPTION)
                    .setPairedKeyEncryption(
                        WireFormatProto.PairedKeyEncryptionFrame.newBuilder()
                            .setSecretIdHash(ByteString.copyFrom(secretIdHash))
                            .setSignedData(ByteString.copyFrom(signedData))
                    )
            )
            .build()
    }

    fun buildPairedKeyResultFrame(
        status: WireFormatProto.PairedKeyResultFrame.Status =
            WireFormatProto.PairedKeyResultFrame.Status.UNABLE
    ): WireFormatProto.Frame {
        return WireFormatProto.Frame.newBuilder()
            .setVersion(WireFormatProto.Frame.Version.V1)
            .setV1(
                WireFormatProto.V1Frame.newBuilder()
                    .setType(WireFormatProto.V1Frame.FrameType.PAIRED_KEY_RESULT)
                    .setPairedKeyResult(
                        WireFormatProto.PairedKeyResultFrame.newBuilder()
                            .setStatus(status)
                            .setOsType(WireFormatProto.OSType.ANDROID)
                    )
            )
            .build()
    }

    fun buildSharingResponseFrame(
        status: WireFormatProto.ConnectionResponseFrame.Status
    ): WireFormatProto.Frame {
        return WireFormatProto.Frame.newBuilder()
            .setVersion(WireFormatProto.Frame.Version.V1)
            .setV1(
                WireFormatProto.V1Frame.newBuilder()
                    .setType(WireFormatProto.V1Frame.FrameType.RESPONSE)
                    .setConnectionResponse(
                        WireFormatProto.ConnectionResponseFrame.newBuilder()
                            .setStatus(status)
                    )
            )
            .build()
    }

    fun buildIntroductionFrame(files: List<WireFormatProto.FileMetadata>): WireFormatProto.Frame {
        val intro = WireFormatProto.IntroductionFrame.newBuilder()
            .addAllFileMetadata(files)
            .setStartTransfer(false)
            .setUseCase(WireFormatProto.IntroductionFrame.SharingUseCase.NEARBY_SHARE)
            .build()
        return WireFormatProto.Frame.newBuilder()
            .setVersion(WireFormatProto.Frame.Version.V1)
            .setV1(
                WireFormatProto.V1Frame.newBuilder()
                    .setType(WireFormatProto.V1Frame.FrameType.INTRODUCTION)
                    .setIntroduction(intro)
            )
            .build()
    }

    fun inferFileMetadataType(mimeType: String): WireFormatProto.FileMetadata.Type {
        val normalized = mimeType.lowercase(Locale.US)
        return when {
            normalized.startsWith("image/") -> WireFormatProto.FileMetadata.Type.IMAGE
            normalized.startsWith("video/") -> WireFormatProto.FileMetadata.Type.VIDEO
            normalized.startsWith("audio/") -> WireFormatProto.FileMetadata.Type.AUDIO
            normalized == "application/vnd.android.package-archive" ->
                WireFormatProto.FileMetadata.Type.ANDROID_APP
            normalized.startsWith("text/") ||
                normalized.contains("pdf") ||
                normalized.contains("document") -> WireFormatProto.FileMetadata.Type.DOCUMENT
            else -> WireFormatProto.FileMetadata.Type.UNKNOWN
        }
    }

    fun buildSharingCancelFrame(): WireFormatProto.Frame {
        return WireFormatProto.Frame.newBuilder()
            .setVersion(WireFormatProto.Frame.Version.V1)
            .setV1(
                WireFormatProto.V1Frame.newBuilder()
                    .setType(WireFormatProto.V1Frame.FrameType.CANCEL)
            )
            .build()
    }

    fun buildPayloadCanceledFrame(payloadId: Long): OfflineWireFormatsProto.OfflineFrame {
        val transfer = OfflineWireFormatsProto.PayloadTransferFrame.newBuilder()
            .setPacketType(OfflineWireFormatsProto.PayloadTransferFrame.PacketType.CONTROL)
            .setPayloadHeader(
                OfflineWireFormatsProto.PayloadTransferFrame.PayloadHeader.newBuilder()
                    .setId(payloadId)
                    .setType(
                        OfflineWireFormatsProto.PayloadTransferFrame.PayloadHeader.PayloadType.FILE
                    )
            )
            .setControlMessage(
                OfflineWireFormatsProto.PayloadTransferFrame.ControlMessage.newBuilder()
                    .setEvent(
                        OfflineWireFormatsProto.PayloadTransferFrame.ControlMessage.EventType.PAYLOAD_CANCELED
                    )
            )
            .build()
        return wrapPayloadTransfer(transfer)
    }

    fun buildUpgradePathAvailableFrame(
        info: WifiUpgradeInfo
    ): OfflineWireFormatsProto.OfflineFrame {
        val ipBytes = runCatching {
            java.net.InetAddress.getByName(info.gateway).address
        }.getOrNull()

        val upgradeInfoBuilder =
            OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.UpgradePathInfo.newBuilder()
                .setSupportsDisablingEncryption(false)
                .setSupportsClientIntroductionAck(true)

        when (info.medium) {
            UpgradeMedium.WIFI_HOTSPOT -> {
                val creds = OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.UpgradePathInfo
                    .WifiHotspotCredentials.newBuilder()
                    .setSsid(info.ssid)
                    .setPassword(info.password)
                    .setPort(info.port)
                    .setGateway(info.gateway)
                    .setFrequency(info.frequency)
                // Advertise IPv4 directly in address_candidates so the peer doesn't stall on an
                // unscoped fe80:: link-local IPv6 address before falling back to IPv4.
                if (ipBytes != null) {
                    creds.addAddressCandidates(
                        OfflineWireFormatsProto.ServiceAddress.newBuilder()
                            .setIpAddress(ByteString.copyFrom(ipBytes))
                            .setPort(info.port)
                    )
                }
                upgradeInfoBuilder
                    .setMedium(
                        OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.UpgradePathInfo.Medium.WIFI_HOTSPOT
                    )
                    .setWifiHotspotCredentials(creds)
            }

            UpgradeMedium.WIFI_DIRECT -> {
                val creds = OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.UpgradePathInfo
                    .WifiDirectCredentials.newBuilder()
                    .setSsid(info.ssid)
                    .setPassword(info.password)
                    .setPort(info.port)
                    .setFrequency(info.frequency)
                    .setGateway(info.gateway)
                val ipv6Bytes = info.ipv6Address
                if (ipv6Bytes != null && ipv6Bytes.size == 16) {
                    creds.setIpV6Address(ByteString.copyFrom(ipv6Bytes))
                }
                upgradeInfoBuilder
                    .setMedium(
                        OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.UpgradePathInfo.Medium.WIFI_DIRECT
                    )
                    .setWifiDirectCredentials(creds)
            }
        }

        val negotiation = OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.newBuilder()
            .setEventType(
                OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.UPGRADE_PATH_AVAILABLE
            )
            .setUpgradePathInfo(upgradeInfoBuilder)
            .build()

        return wrapBandwidthUpgrade(negotiation)
    }

    fun buildClientIntroductionAckFrame(): OfflineWireFormatsProto.OfflineFrame {
        val negotiation = OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.newBuilder()
            .setEventType(
                OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.CLIENT_INTRODUCTION_ACK
            )
            .setClientIntroductionAck(
                OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.ClientIntroductionAck
                    .newBuilder()
            )
            .build()
        return wrapBandwidthUpgrade(negotiation)
    }

    fun buildLastWriteToPriorChannelFrame(): OfflineWireFormatsProto.OfflineFrame {
        val negotiation = OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.newBuilder()
            .setEventType(
                OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.LAST_WRITE_TO_PRIOR_CHANNEL
            )
            .build()
        return wrapBandwidthUpgrade(negotiation)
    }

    fun buildSafeToClosePriorChannelFrame(): OfflineWireFormatsProto.OfflineFrame {
        val negotiation = OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.newBuilder()
            .setEventType(
                OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.SAFE_TO_CLOSE_PRIOR_CHANNEL
            )
            .build()
        return wrapBandwidthUpgrade(negotiation)
    }

    fun buildUpgradeFailureFrame(): OfflineWireFormatsProto.OfflineFrame {
        val negotiation = OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.newBuilder()
            .setEventType(
                OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.UPGRADE_FAILURE
            )
            .build()
        return wrapBandwidthUpgrade(negotiation)
    }

    private fun wrapBandwidthUpgrade(
        negotiation: OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame
    ): OfflineWireFormatsProto.OfflineFrame {
        return OfflineWireFormatsProto.OfflineFrame.newBuilder()
            .setVersion(OfflineWireFormatsProto.OfflineFrame.Version.V1)
            .setV1(
                OfflineWireFormatsProto.V1Frame.newBuilder()
                    .setType(OfflineWireFormatsProto.V1Frame.FrameType.BANDWIDTH_UPGRADE_NEGOTIATION)
                    .setBandwidthUpgradeNegotiation(negotiation)
            )
            .build()
    }

    @Throws(IOException::class)
    fun writeSharingFrame(
        output: DataOutputStream,
        context: D2DConnectionContext,
        sharingFrame: WireFormatProto.Frame
    ) {
        val frames = buildBytesPayloadFrames(nextPayloadId(), sharingFrame.toByteArray())
        for (frame in frames) {
            writeEncryptedFrame(output, context, frame)
        }
    }

    @Throws(IOException::class)
    fun writeSharingFrame(
        output: DataOutputStream,
        crypto: FastD2DCrypto,
        sharingFrame: WireFormatProto.Frame
    ) {
        val frames = buildBytesPayloadFrames(nextPayloadId(), sharingFrame.toByteArray())
        for (frame in frames) {
            writeEncryptedFrame(output, crypto, frame)
        }
    }
}
