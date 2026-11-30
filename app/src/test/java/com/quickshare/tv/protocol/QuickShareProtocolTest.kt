package com.quickshare.tv.protocol

import com.carlonzo.ukey2.Ukey2Handshake
import com.quickshare.tv.proto.connections.OfflineWireFormatsProto
import com.quickshare.tv.proto.sharing.WireFormatProto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

class QuickShareProtocolTest {

    @Test
    fun mDnsServiceNameEncodesHeaderAndRoundTripsEndpointId() {
        val endpointId = "TV42"
        val serviceName = QuickShareFraming.buildServiceName(endpointId)
        val raw = QuickShareFraming.decodeBase64Url(serviceName)

        assertEquals(10, raw.size)
        assertEquals(0x23.toByte(), raw[0])
        assertEquals("TV42", String(raw, 1, 4, Charsets.US_ASCII))
        assertEquals(0xFC.toByte(), raw[5])
        assertEquals(0x9F.toByte(), raw[6])
        assertEquals(0x5E.toByte(), raw[7])
        assertEquals(0x00.toByte(), raw[8])
        assertEquals(0x00.toByte(), raw[9])
        assertEquals(endpointId, QuickShareFraming.parseEndpointIdFromServiceName(serviceName))
    }

    @Test
    fun endpointInfoEncodesTvDeviceTypeZeroPaddingAndUtf8Name() {
        val deviceName = "Living Room TV"
        val info = QuickShareFraming.buildEndpointInfo(deviceName, QuickShareFraming.DEVICE_TYPE_TV)

        assertEquals((3 shl 1).toByte(), info[0])
        for (i in 1..16) {
            assertEquals("Byte $i should be zero", 0.toByte(), info[i])
        }
        val nameBytes = deviceName.toByteArray(Charsets.UTF_8)
        assertEquals(nameBytes.size.toByte(), info[17])
        assertArrayEquals(nameBytes, info.copyOfRange(18, info.size))

        val parsed = QuickShareFraming.parseEndpointInfo(info)
        assertNotNull(parsed)
        assertEquals(deviceName, parsed?.first)
        assertEquals(DeviceType.COMPUTER_OR_TV, parsed?.second)
    }

    @Test
    fun pinDerivationIsDeterministicFourDigitString() {
        val sample = ByteArray(32) { i -> (i * 7 - 50).toByte() }
        val pin = QuickShareFraming.deriveFourDigitPin(sample)
        assertEquals(4, pin.length)
        assertTrue(pin.all { it.isDigit() })
        assertEquals(pin, QuickShareFraming.deriveFourDigitPin(sample))
    }

    @Test
    fun bleReceiverAdvertisementPacketContainsServiceHashEndpointIdAndDeviceName() {
        val packet = QuickShareBleReceiver.buildNearbyBleAdvertisementPacket(
            endpointId = "GT99",
            deviceName = "Bedroom TV"
        )

        assertEquals(0x23.toByte(), packet[0])
        assertEquals(0xFC.toByte(), packet[1])
        assertEquals(0x9F.toByte(), packet[2])
        assertEquals(0x5E.toByte(), packet[3])
        assertEquals("GT99", String(packet, 4, 4, Charsets.US_ASCII))

        val endpointInfoLength = packet[8].toInt() and 0xFF
        assertEquals(packet.size - 9, endpointInfoLength)
        val endpointInfo = packet.copyOfRange(9, packet.size)
        val parsed = QuickShareFraming.parseEndpointInfo(endpointInfo)
        assertNotNull(parsed)
        assertEquals("Bedroom TV", parsed?.first)
        assertEquals(DeviceType.COMPUTER_OR_TV, parsed?.second)
    }

    @Test
    fun bandwidthUpgradeFramesSerializeHotspotAndWifiDirectCredentials() {
        val hotspotInfo = WifiUpgradeInfo(
            medium = UpgradeMedium.WIFI_HOTSPOT,
            ssid = "DIRECT-QS-TV",
            password = "secret-password-123",
            gateway = "192.168.43.1",
            port = 44556,
            frequency = 5180
        )
        val hotspotFrame = QuickShareFraming.buildUpgradePathAvailableFrame(hotspotInfo)
        val parsedHotspot = OfflineWireFormatsProto.OfflineFrame.parseFrom(hotspotFrame.toByteArray())

        assertEquals(
            OfflineWireFormatsProto.V1Frame.FrameType.BANDWIDTH_UPGRADE_NEGOTIATION,
            parsedHotspot.v1.type
        )
        val hotspotNeg = parsedHotspot.v1.bandwidthUpgradeNegotiation
        assertEquals(
            OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.EventType.UPGRADE_PATH_AVAILABLE,
            hotspotNeg.eventType
        )
        assertEquals(
            OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.UpgradePathInfo.Medium.WIFI_HOTSPOT,
            hotspotNeg.upgradePathInfo.medium
        )
        assertEquals("DIRECT-QS-TV", hotspotNeg.upgradePathInfo.wifiHotspotCredentials.ssid)
        assertEquals("secret-password-123", hotspotNeg.upgradePathInfo.wifiHotspotCredentials.password)
        assertEquals("192.168.43.1", hotspotNeg.upgradePathInfo.wifiHotspotCredentials.gateway)
        assertEquals(44556, hotspotNeg.upgradePathInfo.wifiHotspotCredentials.port)

        val directInfo = WifiUpgradeInfo(
            medium = UpgradeMedium.WIFI_DIRECT,
            ssid = "DIRECT-XY-TV",
            password = "direct-pass",
            gateway = "192.168.49.1",
            port = 51234,
            frequency = 2437
        )
        val directFrame = QuickShareFraming.buildUpgradePathAvailableFrame(directInfo)
        val parsedDirect = OfflineWireFormatsProto.OfflineFrame.parseFrom(directFrame.toByteArray())
        val directPath = parsedDirect.v1.bandwidthUpgradeNegotiation.upgradePathInfo
        assertEquals(
            OfflineWireFormatsProto.BandwidthUpgradeNegotiationFrame.UpgradePathInfo.Medium.WIFI_DIRECT,
            directPath.medium
        )
        assertEquals("DIRECT-XY-TV", directPath.wifiDirectCredentials.ssid)
        assertEquals("direct-pass", directPath.wifiDirectCredentials.password)
        assertEquals(51234, directPath.wifiDirectCredentials.port)
        assertEquals(2437, directPath.wifiDirectCredentials.frequency)
    }

    @Test
    fun cancelFramesEncodeSharingCancelAndPayloadCanceled() {
        val sharingCancel = QuickShareFraming.buildSharingCancelFrame()
        assertEquals(WireFormatProto.V1Frame.FrameType.CANCEL, sharingCancel.v1.type)

        val payloadCanceled = QuickShareFraming.buildPayloadCanceledFrame(777L)
        assertEquals(
            OfflineWireFormatsProto.V1Frame.FrameType.PAYLOAD_TRANSFER,
            payloadCanceled.v1.type
        )
        assertEquals(
            OfflineWireFormatsProto.PayloadTransferFrame.PacketType.CONTROL,
            payloadCanceled.v1.payloadTransfer.packetType
        )
        assertEquals(777L, payloadCanceled.v1.payloadTransfer.payloadHeader.id)
        assertEquals(
            OfflineWireFormatsProto.PayloadTransferFrame.ControlMessage.EventType.PAYLOAD_CANCELED,
            payloadCanceled.v1.payloadTransfer.controlMessage.event
        )
    }

    @Test
    fun transferSpeedFormatsAsMegabytesPerSecond() {
        assertEquals("0.0 MB/s", formatSpeedMbPerSec(0.0))
        assertEquals("0.0 MB/s", formatSpeedMbPerSec(-100.0))
        assertEquals("1.0 MB/s", formatSpeedMbPerSec(1024.0 * 1024.0))
        assertEquals("42.5 MB/s", formatSpeedMbPerSec(42.5 * 1024.0 * 1024.0))
    }

    @Test
    fun ukey2HandshakeDerivesMatchingPinAndEncryptsProtobufFrames() {
        val initiator = Ukey2Handshake.forInitiator(Ukey2Handshake.HandshakeCipher.P256_SHA512)
        val responder = Ukey2Handshake.forResponder(Ukey2Handshake.HandshakeCipher.P256_SHA512)

        val clientInit = initiator.getNextHandshakeMessage()
        responder.parseHandshakeMessage(clientInit)

        val serverInit = responder.getNextHandshakeMessage()
        initiator.parseHandshakeMessage(serverInit)

        val clientFinish = initiator.getNextHandshakeMessage()
        responder.parseHandshakeMessage(clientFinish)

        val initiatorAuth = initiator.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        val responderAuth = responder.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        assertArrayEquals(initiatorAuth, responderAuth)

        val initiatorPin = QuickShareFraming.deriveFourDigitPin(initiatorAuth)
        val responderPin = QuickShareFraming.deriveFourDigitPin(responderAuth)
        assertEquals(initiatorPin, responderPin)

        initiator.verifyHandshake()
        responder.verifyHandshake()

        val initiatorCtx = initiator.toConnectionContext()
        val responderCtx = responder.toConnectionContext()

        val introFrame = QuickShareFraming.buildIntroductionFrame(
            listOf(
                WireFormatProto.FileMetadata.newBuilder()
                    .setName("vacation.jpg")
                    .setSize(123_456L)
                    .setPayloadId(99L)
                    .setMimeType("image/jpeg")
                    .setType(WireFormatProto.FileMetadata.Type.IMAGE)
                    .setId(100L)
                    .build()
            )
        )

        val wireOut = ByteArrayOutputStream()
        QuickShareFraming.writeSharingFrame(DataOutputStream(wireOut), initiatorCtx, introFrame)

        val wireIn = DataInputStream(ByteArrayInputStream(wireOut.toByteArray()))
        val chunk1 = QuickShareFraming.readEncryptedFrame(wireIn, responderCtx)
        val chunk2 = QuickShareFraming.readEncryptedFrame(wireIn, responderCtx)

        assertEquals(
            OfflineWireFormatsProto.V1Frame.FrameType.PAYLOAD_TRANSFER,
            chunk1.v1.type
        )
        assertEquals(0, chunk1.v1.payloadTransfer.payloadChunk.flags)
        assertEquals(QuickShareFraming.LAST_CHUNK_FLAG, chunk2.v1.payloadTransfer.payloadChunk.flags)

        val decodedIntro = WireFormatProto.Frame.parseFrom(
            chunk1.v1.payloadTransfer.payloadChunk.body.toByteArray()
        )
        assertEquals(WireFormatProto.V1Frame.FrameType.INTRODUCTION, decodedIntro.v1.type)
        assertEquals(1, decodedIntro.v1.introduction.fileMetadataCount)
        assertEquals("vacation.jpg", decodedIntro.v1.introduction.getFileMetadata(0).name)
        assertEquals(123_456L, decodedIntro.v1.introduction.getFileMetadata(0).size)
    }

    @Test
    fun reusableFrameBufferReusesScratchArrayAndRecordsTimings() {
        val initiator = Ukey2Handshake.forInitiator(Ukey2Handshake.HandshakeCipher.P256_SHA512)
        val responder = Ukey2Handshake.forResponder(Ukey2Handshake.HandshakeCipher.P256_SHA512)
        responder.parseHandshakeMessage(initiator.getNextHandshakeMessage())
        initiator.parseHandshakeMessage(responder.getNextHandshakeMessage())
        responder.parseHandshakeMessage(initiator.getNextHandshakeMessage())
        initiator.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        responder.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        initiator.verifyHandshake()
        responder.verifyHandshake()

        val initiatorCtx = initiator.toConnectionContext()
        val responderCtx = responder.toConnectionContext()

        val chunkDataA = ByteArray(1024) { 0x2A }
        val chunkDataB = ByteArray(1024) { 0x55 }
        val wireOut = ByteArrayOutputStream()
        val dos = DataOutputStream(wireOut)
        QuickShareFraming.writeEncryptedFrame(
            dos,
            initiatorCtx,
            QuickShareFraming.buildFileChunkFrame(
                payloadId = 42L,
                totalSize = 2048L,
                offset = 0L,
                chunkBytes = chunkDataA,
                isLastChunk = false
            )
        )
        QuickShareFraming.writeEncryptedFrame(
            dos,
            initiatorCtx,
            QuickShareFraming.buildFileChunkFrame(
                payloadId = 42L,
                totalSize = 2048L,
                offset = 1024L,
                chunkBytes = chunkDataB,
                isLastChunk = true
            )
        )

        val wireIn = DataInputStream(ByteArrayInputStream(wireOut.toByteArray()))
        val buffer = QuickShareFraming.ReusableFrameBuffer()
        val timings = QuickShareFraming.FrameReadTimings()

        val f1 = QuickShareFraming.readEncryptedFrameTimed(wireIn, responderCtx, buffer, timings)
        assertTrue(timings.socketReadNs >= 0L)
        assertTrue(timings.ukey2DecryptNs >= 0L)
        assertTrue(timings.protoParseNs >= 0L)
        assertArrayEquals(chunkDataA, f1.v1.payloadTransfer.payloadChunk.body.toByteArray())

        val f2 = QuickShareFraming.readEncryptedFrameTimed(wireIn, responderCtx, buffer, timings)
        assertArrayEquals(chunkDataB, f2.v1.payloadTransfer.payloadChunk.body.toByteArray())
        assertEquals(QuickShareFraming.LAST_CHUNK_FLAG, f2.v1.payloadTransfer.payloadChunk.flags)
    }

    @Test
    fun fastD2DCryptoIsFullyBidirectionallyCompatibleWithUkey2Kmp() {
        // Pair A: ukey2-kmp initiator <-> FastD2DCrypto responder
        val initA = Ukey2Handshake.forInitiator(Ukey2Handshake.HandshakeCipher.P256_SHA512)
        val respA = Ukey2Handshake.forResponder(Ukey2Handshake.HandshakeCipher.P256_SHA512)
        respA.parseHandshakeMessage(initA.getNextHandshakeMessage())
        initA.parseHandshakeMessage(respA.getNextHandshakeMessage())
        respA.parseHandshakeMessage(initA.getNextHandshakeMessage())
        initA.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        respA.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        initA.verifyHandshake()
        respA.verifyHandshake()

        val kmpInitiator = initA.toConnectionContext()
        val fastResponder = FastD2DCrypto.fromConnectionContext(respA.toConnectionContext())

        val payloads = listOf(
            ByteArray(0),
            "hello quick share".toByteArray(Charsets.UTF_8),
            ByteArray(16) { i -> i.toByte() },
            ByteArray(131_072) { i -> ((i * 31) and 0xFF).toByte() },
            ByteArray(262_144) { i -> ((i * 17 + 3) and 0xFF).toByte() }
        )

        // Direction 1: ukey2-kmp encodes -> FastD2DCrypto decodes (multiple sequential messages)
        for (payload in payloads) {
            val wire = kmpInitiator.encodeMessageToPeer(payload)
            val decoded = fastResponder.decode(wire)
            assertArrayEquals(payload, decoded)
        }

        // Direction 2: FastD2DCrypto encodes -> ukey2-kmp decodes (multiple sequential messages)
        for (payload in payloads) {
            val wire = fastResponder.encode(payload)
            val decoded = kmpInitiator.decodeMessageFromPeer(wire)
            assertArrayEquals(payload, decoded)
        }

        // Pair B: FastD2DCrypto initiator <-> FastD2DCrypto responder via timed framing
        val initB = Ukey2Handshake.forInitiator(Ukey2Handshake.HandshakeCipher.P256_SHA512)
        val respB = Ukey2Handshake.forResponder(Ukey2Handshake.HandshakeCipher.P256_SHA512)
        respB.parseHandshakeMessage(initB.getNextHandshakeMessage())
        initB.parseHandshakeMessage(respB.getNextHandshakeMessage())
        respB.parseHandshakeMessage(initB.getNextHandshakeMessage())
        initB.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        respB.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        initB.verifyHandshake()
        respB.verifyHandshake()

        val fastInit = FastD2DCrypto.fromConnectionContext(initB.toConnectionContext())
        val fastResp = FastD2DCrypto.fromConnectionContext(respB.toConnectionContext())

        val wireOut = ByteArrayOutputStream()
        val dos = DataOutputStream(wireOut)
        val chunk1 = ByteArray(65_536) { 0x11 }
        val chunk2 = ByteArray(65_536) { 0x22 }
        QuickShareFraming.writeEncryptedFrame(
            dos,
            fastInit,
            QuickShareFraming.buildFileChunkFrame(
                payloadId = 555L,
                totalSize = 131_072L,
                offset = 0L,
                chunkBytes = chunk1,
                isLastChunk = false
            )
        )
        QuickShareFraming.writeEncryptedFrame(
            dos,
            fastInit,
            QuickShareFraming.buildFileChunkFrame(
                payloadId = 555L,
                totalSize = 131_072L,
                offset = 65_536L,
                chunkBytes = chunk2,
                isLastChunk = true
            )
        )

        val wireIn = DataInputStream(ByteArrayInputStream(wireOut.toByteArray()))
        val scratch = QuickShareFraming.ReusableFrameBuffer()
        val timings = QuickShareFraming.FrameReadTimings()

        val frame1 = QuickShareFraming.readEncryptedFrameTimed(wireIn, fastResp, scratch, timings)
        assertArrayEquals(chunk1, frame1.v1.payloadTransfer.payloadChunk.body.toByteArray())

        val frame2 = QuickShareFraming.readEncryptedFrameTimed(wireIn, fastResp, scratch, timings)
        assertArrayEquals(chunk2, frame2.v1.payloadTransfer.payloadChunk.body.toByteArray())
        assertEquals(QuickShareFraming.LAST_CHUNK_FLAG, frame2.v1.payloadTransfer.payloadChunk.flags)
    }

    @Test
    fun fastD2DReusableDecodeBufferHandlesSmallLargeSmallInterleavedFrames() {
        val init = Ukey2Handshake.forInitiator(Ukey2Handshake.HandshakeCipher.P256_SHA512)
        val resp = Ukey2Handshake.forResponder(Ukey2Handshake.HandshakeCipher.P256_SHA512)
        resp.parseHandshakeMessage(init.getNextHandshakeMessage())
        init.parseHandshakeMessage(resp.getNextHandshakeMessage())
        resp.parseHandshakeMessage(init.getNextHandshakeMessage())
        init.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        resp.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        init.verifyHandshake()
        resp.verifyHandshake()

        val fastInit = FastD2DCrypto.fromConnectionContext(init.toConnectionContext())
        val fastResp = FastD2DCrypto.fromConnectionContext(resp.toConnectionContext())

        val largeChunk = ByteArray(262_144) { i -> ((i * 13 + 7) and 0xFF).toByte() }
        val wireOut = ByteArrayOutputStream()
        val dos = DataOutputStream(wireOut)

        // Small KEEP_ALIVE -> Large 256 KB chunk -> Small KEEP_ALIVE -> Large 256 KB chunk
        QuickShareFraming.writeEncryptedFrame(
            dos,
            fastInit,
            QuickShareFraming.buildKeepAliveFrame(ack = false, seqNum = 1)
        )
        QuickShareFraming.writeEncryptedFrame(
            dos,
            fastInit,
            QuickShareFraming.buildFileChunkFrame(
                payloadId = 900L,
                totalSize = 524_288L,
                offset = 0L,
                chunkBytes = largeChunk,
                isLastChunk = false
            )
        )
        QuickShareFraming.writeEncryptedFrame(
            dos,
            fastInit,
            QuickShareFraming.buildKeepAliveFrame(ack = true, seqNum = 2)
        )
        QuickShareFraming.writeEncryptedFrame(
            dos,
            fastInit,
            QuickShareFraming.buildFileChunkFrame(
                payloadId = 900L,
                totalSize = 524_288L,
                offset = 262_144L,
                chunkBytes = largeChunk,
                isLastChunk = true
            )
        )

        val wireIn = DataInputStream(ByteArrayInputStream(wireOut.toByteArray()))
        val scratch = QuickShareFraming.ReusableFrameBuffer()
        val timings = QuickShareFraming.FrameReadTimings()

        val f1 = QuickShareFraming.readEncryptedFrameTimed(wireIn, fastResp, scratch, timings)
        assertEquals(OfflineWireFormatsProto.V1Frame.FrameType.KEEP_ALIVE, f1.v1.type)

        val f2 = QuickShareFraming.readEncryptedFrameTimed(wireIn, fastResp, scratch, timings)
        assertArrayEquals(largeChunk, f2.v1.payloadTransfer.payloadChunk.body.toByteArray())
        val bufferRefAfterLarge = scratch.buffer

        val f3 = QuickShareFraming.readEncryptedFrameTimed(wireIn, fastResp, scratch, timings)
        assertEquals(OfflineWireFormatsProto.V1Frame.FrameType.KEEP_ALIVE, f3.v1.type)
        assertTrue(
            "ReusableFrameBuffer should not shrink/reallocate on interleaved small frames",
            scratch.buffer === bufferRefAfterLarge
        )

        val f4 = QuickShareFraming.readEncryptedFrameTimed(wireIn, fastResp, scratch, timings)
        assertArrayEquals(chunkDataCheck(largeChunk), f4.v1.payloadTransfer.payloadChunk.body.toByteArray())
        assertTrue(scratch.buffer === bufferRefAfterLarge)
    }

    @Test
    fun connectionResponseSetsGmsInteropFields() {
        val frame = QuickShareFraming.buildConnectionResponseFrame(accept = true)
        val parsed = OfflineWireFormatsProto.OfflineFrame.parseFrom(frame.toByteArray())
        val resp = parsed.v1.connectionResponse

        assertEquals(0, resp.status)
        assertEquals(
            OfflineWireFormatsProto.ConnectionResponseFrame.ResponseStatus.ACCEPT,
            resp.response
        )
        assertEquals(0, resp.multiplexSocketBitmask)
        assertEquals(1, resp.safeToDisconnectVersion)
    }

    @Test
    fun fastD2DEncodeDoesNotLeakEncodeMasterKeyOnWire() {
        val init = Ukey2Handshake.forInitiator(Ukey2Handshake.HandshakeCipher.P256_SHA512)
        val resp = Ukey2Handshake.forResponder(Ukey2Handshake.HandshakeCipher.P256_SHA512)
        resp.parseHandshakeMessage(init.getNextHandshakeMessage())
        init.parseHandshakeMessage(resp.getNextHandshakeMessage())
        resp.parseHandshakeMessage(init.getNextHandshakeMessage())
        init.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        resp.getVerificationString(QuickShareFraming.VERIFICATION_STRING_LENGTH)
        init.verifyHandshake()
        resp.verifyHandshake()

        val initCtx = init.toConnectionContext()
        val respCtx = resp.toConnectionContext()
        val session = requireNotNull(initCtx.saveSession())
        // UKEY2 v1 saved session layout: [version:1][encSeq:4][decSeq:4][encodeKey:32][decodeKey:32]
        val encodeMasterKey = session.copyOfRange(9, 41)

        val fastInit = FastD2DCrypto.fromConnectionContext(initCtx)
        val payload = "secret-transfer-payload".encodeToByteArray()
        val wireBytes = fastInit.encode(payload)

        assertTrue(
            "Encoded SecureMessage must not contain raw encodeMasterKey bytes in plaintext",
            !containsSubarray(wireBytes, encodeMasterKey)
        )
        // Upstream ukey2-kmp decoder must still accept messages without Header.decryption_key_id
        assertArrayEquals(payload, respCtx.decodeMessageFromPeer(wireBytes))
    }

    private fun containsSubarray(haystack: ByteArray, needle: ByteArray): Boolean {
        if (needle.isEmpty() || needle.size > haystack.size) return false
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return true
        }
        return false
    }

    private fun chunkDataCheck(bytes: ByteArray): ByteArray = bytes
}
