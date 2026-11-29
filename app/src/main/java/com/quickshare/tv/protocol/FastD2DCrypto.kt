package com.quickshare.tv.protocol

import com.carlonzo.ukey2.d2d.D2DConnectionContext
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import com.google.protobuf.WireFormat
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-accelerated replacement for `ukey2-kmp`'s per-frame `D2DConnectionContext`
 * encode/decode hot path.
 *
 * Keeps `ukey2-kmp` for the UKEY2 P256_SHA512 handshake and PIN derivation, then extracts the
 * v1 session state from [D2DConnectionContext.saveSession], derives the AES-256-CBC and
 * HMAC-SHA256 subkeys ONCE via HKDF-SHA256, and reuses Android's native [Cipher] and [Mac]
 * instances with zero-copy Protobuf framing on the streaming hot loop.
 */
class FastD2DCrypto private constructor(
    private val encodeMasterKey: ByteArray,
    decodeMasterKey: ByteArray,
    initialEncodeSequenceNumber: Int,
    initialDecodeSequenceNumber: Int
) {
    /**
     * Zero-copy slice into a decrypted plaintext buffer returned by [decodeSlice].
     */
    class ByteSlice(
        val bytes: ByteArray,
        val offset: Int,
        val length: Int
    )

    private val encodeLock = Any()
    private val decodeLock = Any()

    private var encodeSequenceNumber: Int = initialEncodeSequenceNumber
    private var decodeSequenceNumber: Int = initialDecodeSequenceNumber

    private val encodeAesKey: SecretKeySpec
    private val decodeAesKey: SecretKeySpec

    private val encodeCipher: Cipher
    private val encodeMac: Mac
    private val decodeCipher: Cipher
    private val decodeMac: Mac

    private val secureRandom = SecureRandom()
    private val ivScratch = ByteArray(AES_BLOCK_SIZE)
    private var decodePlaintextScratch = ByteArray(0)

    init {
        val derivationSalt = sha256(SECURE_MESSAGE_SALT_LABEL)
        encodeAesKey = SecretKeySpec(
            hkdfSha256(encodeMasterKey, derivationSalt, ENC_PURPOSE, AES_256_KEY_SIZE),
            "AES"
        )
        val encodeHmacKey = SecretKeySpec(
            hkdfSha256(encodeMasterKey, derivationSalt, SIG_PURPOSE, HMAC_SHA256_KEY_SIZE),
            "HmacSHA256"
        )
        decodeAesKey = SecretKeySpec(
            hkdfSha256(decodeMasterKey, derivationSalt, ENC_PURPOSE, AES_256_KEY_SIZE),
            "AES"
        )
        val decodeHmacKey = SecretKeySpec(
            hkdfSha256(decodeMasterKey, derivationSalt, SIG_PURPOSE, HMAC_SHA256_KEY_SIZE),
            "HmacSHA256"
        )

        encodeCipher = Cipher.getInstance(AES_CBC_TRANSFORMATION)
        encodeMac = Mac.getInstance(HMAC_SHA256_ALGORITHM).apply { init(encodeHmacKey) }
        decodeCipher = Cipher.getInstance(AES_CBC_TRANSFORMATION)
        decodeMac = Mac.getInstance(HMAC_SHA256_ALGORITHM).apply { init(decodeHmacKey) }
    }

    /**
     * Encrypts and signs [payload] into a UKEY2 v1 `SecureMessage` wrapping a
     * `DeviceToDeviceMessage` with the next monotonically increasing encode sequence number.
     */
    fun encode(payload: ByteArray): ByteArray = synchronized(encodeLock) {
        val seq = ++encodeSequenceNumber

        // 1. Serialize DeviceToDeviceMessage { 1: message, 2: sequence_number }
        val d2dSize = CodedOutputStream.computeByteArraySize(1, payload) +
            CodedOutputStream.computeInt32Size(2, seq)
        val d2dBytes = ByteArray(d2dSize)
        val d2dOut = CodedOutputStream.newInstance(d2dBytes)
        d2dOut.writeByteArray(1, payload)
        d2dOut.writeInt32(2, seq)
        d2dOut.checkNoSpaceLeft()

        // 2. Hardware-accelerated AES-256-CBC encryption
        secureRandom.nextBytes(ivScratch)
        encodeCipher.init(Cipher.ENCRYPT_MODE, encodeAesKey, IvParameterSpec(ivScratch))
        val encryptedBody = encodeCipher.doFinal(d2dBytes)

        // 3. Serialize Header { 1: HMAC_SHA256, 2: AES_256_CBC, 4: decryption_key_id, 5: iv, 6: public_metadata }
        val headerSize = CodedOutputStream.computeEnumSize(1, SIG_SCHEME_HMAC_SHA256) +
            CodedOutputStream.computeEnumSize(2, ENC_SCHEME_AES_256_CBC) +
            CodedOutputStream.computeByteArraySize(4, encodeMasterKey) +
            CodedOutputStream.computeByteArraySize(5, ivScratch) +
            CodedOutputStream.computeByteArraySize(6, GCM_METADATA_BYTES)
        val headerBytes = ByteArray(headerSize)
        val headerOut = CodedOutputStream.newInstance(headerBytes)
        headerOut.writeEnum(1, SIG_SCHEME_HMAC_SHA256)
        headerOut.writeEnum(2, ENC_SCHEME_AES_256_CBC)
        headerOut.writeByteArray(4, encodeMasterKey)
        headerOut.writeByteArray(5, ivScratch)
        headerOut.writeByteArray(6, GCM_METADATA_BYTES)
        headerOut.checkNoSpaceLeft()

        // 4. Serialize HeaderAndBody { 1: header, 2: body }
        val habSize = CodedOutputStream.computeByteArraySize(1, headerBytes) +
            CodedOutputStream.computeByteArraySize(2, encryptedBody)
        val headerAndBodyBytes = ByteArray(habSize)
        val habOut = CodedOutputStream.newInstance(headerAndBodyBytes)
        habOut.writeByteArray(1, headerBytes)
        habOut.writeByteArray(2, encryptedBody)
        habOut.checkNoSpaceLeft()

        // 5. Compute HMAC-SHA256 signature over header_and_body
        val signature = encodeMac.doFinal(headerAndBodyBytes)

        // 6. Serialize SecureMessage { 1: header_and_body, 2: signature }
        val secMsgSize = CodedOutputStream.computeByteArraySize(1, headerAndBodyBytes) +
            CodedOutputStream.computeByteArraySize(2, signature)
        val secMsgBytes = ByteArray(secMsgSize)
        val secMsgOut = CodedOutputStream.newInstance(secMsgBytes)
        secMsgOut.writeByteArray(1, headerAndBodyBytes)
        secMsgOut.writeByteArray(2, signature)
        secMsgOut.checkNoSpaceLeft()

        secMsgBytes
    }

    /**
     * Verifies and decrypts a UKEY2 v1 `SecureMessage` and returns an independent copy of the
     * inner payload bytes.
     */
    fun decode(message: ByteArray): ByteArray = synchronized(decodeLock) {
        val slice = decodeIntoScratchLocked(message, message.size)
        slice.bytes.copyOfRange(slice.offset, slice.offset + slice.length)
    }

    /**
     * Verifies and decrypts a UKEY2 v1 `SecureMessage` from `message[0..length)` into the
     * reusable scratch buffer and invokes [consumer] while holding [decodeLock] so no other
     * thread can overwrite the buffer before parsing finishes.
     */
    fun <T> decodeWith(
        message: ByteArray,
        length: Int = message.size,
        consumer: (bytes: ByteArray, offset: Int, length: Int) -> T
    ): T = synchronized(decodeLock) {
        val slice = decodeIntoScratchLocked(message, length)
        consumer(slice.bytes, slice.offset, slice.length)
    }

    /**
     * Verifies and decrypts a UKEY2 v1 `SecureMessage` from `message[0..length)` and returns
     * a zero-copy [ByteSlice] pointing into the reusable decrypted scratch buffer.
     * Single-threaded callers only; concurrent callers should use [decodeWith].
     */
    fun decodeSlice(message: ByteArray, length: Int = message.size): ByteSlice = synchronized(decodeLock) {
        decodeIntoScratchLocked(message, length)
    }

    private fun decodeIntoScratchLocked(message: ByteArray, length: Int): ByteSlice {
        // 1. Locate SecureMessage { 1: header_and_body, 2: signature } without copying
        var habOff = -1
        var habLen = -1
        var sigOff = -1
        var sigLen = -1

        val secIn = CodedInputStream.newInstance(message, 0, length)
        while (true) {
            val tag = secIn.readTag()
            if (tag == 0) break
            when (tag) {
                TAG_FIELD_1_BYTES -> {
                    habLen = secIn.readRawVarint32()
                    habOff = secIn.totalBytesRead
                    secIn.skipRawBytes(habLen)
                }

                TAG_FIELD_2_BYTES -> {
                    sigLen = secIn.readRawVarint32()
                    sigOff = secIn.totalBytesRead
                    secIn.skipRawBytes(sigLen)
                }

                else -> {
                    if (!secIn.skipField(tag)) break
                }
            }
        }
        if (habOff < 0 || sigOff < 0) {
            throw IOException("Malformed SecureMessage: missing header_and_body or signature")
        }

        // 2. Verify HMAC-SHA256 signature directly over the input buffer slice
        decodeMac.update(message, habOff, habLen)
        val expectedSig = decodeMac.doFinal()
        if (!constantTimeEquals(expectedSig, message, sigOff, sigLen)) {
            throw SecurityException("SecureMessage HMAC verification failed")
        }

        // 3. Locate HeaderAndBody { 1: header, 2: body }
        var hdrOff = -1
        var hdrLen = -1
        var bodyOff = -1
        var bodyLen = -1

        val habIn = CodedInputStream.newInstance(message, habOff, habLen)
        while (true) {
            val tag = habIn.readTag()
            if (tag == 0) break
            when (tag) {
                TAG_FIELD_1_BYTES -> {
                    hdrLen = habIn.readRawVarint32()
                    hdrOff = habOff + habIn.totalBytesRead
                    habIn.skipRawBytes(hdrLen)
                }

                TAG_FIELD_2_BYTES -> {
                    bodyLen = habIn.readRawVarint32()
                    bodyOff = habOff + habIn.totalBytesRead
                    habIn.skipRawBytes(bodyLen)
                }

                else -> {
                    if (!habIn.skipField(tag)) break
                }
            }
        }
        if (hdrOff < 0 || bodyOff < 0) {
            throw IOException("Malformed HeaderAndBody: missing header or body")
        }

        // 4. Parse and validate Header fields
        var sigScheme = -1
        var encScheme = -1
        var ivOff = -1
        var ivLen = -1
        var metaOff = -1
        var metaLen = -1
        var hasAssociatedDataLength = false

        val hdrIn = CodedInputStream.newInstance(message, hdrOff, hdrLen)
        while (true) {
            val tag = hdrIn.readTag()
            if (tag == 0) break
            when (tag) {
                TAG_FIELD_1_VARINT -> sigScheme = hdrIn.readEnum()
                TAG_FIELD_2_VARINT -> encScheme = hdrIn.readEnum()
                TAG_FIELD_5_BYTES -> {
                    ivLen = hdrIn.readRawVarint32()
                    ivOff = hdrOff + hdrIn.totalBytesRead
                    hdrIn.skipRawBytes(ivLen)
                }

                TAG_FIELD_6_BYTES -> {
                    metaLen = hdrIn.readRawVarint32()
                    metaOff = hdrOff + hdrIn.totalBytesRead
                    hdrIn.skipRawBytes(metaLen)
                }

                TAG_FIELD_7_VARINT -> {
                    hdrIn.readUInt32()
                    hasAssociatedDataLength = true
                }

                else -> {
                    if (!hdrIn.skipField(tag)) break
                }
            }
        }

        if (sigScheme != SIG_SCHEME_HMAC_SHA256 ||
            encScheme != ENC_SCHEME_AES_256_CBC ||
            hasAssociatedDataLength
        ) {
            throw SecurityException(
                "Header validation failed (sig=$sigScheme, enc=$encScheme, aad=$hasAssociatedDataLength)"
            )
        }
        if (ivOff < 0 || ivLen != AES_BLOCK_SIZE) {
            throw SecurityException("Missing or invalid AES IV (len=$ivLen)")
        }
        if (metaOff < 0 || metaLen <= 0) {
            throw SecurityException("Missing GcmMetadata in SecureMessage header")
        }

        // 5. Parse and validate GcmMetadata { 1: type, 2: version }
        var metaType = -1
        var metaVersion = 0
        val metaIn = CodedInputStream.newInstance(message, metaOff, metaLen)
        while (true) {
            val tag = metaIn.readTag()
            if (tag == 0) break
            when (tag) {
                TAG_FIELD_1_VARINT -> metaType = metaIn.readEnum()
                TAG_FIELD_2_VARINT -> metaVersion = metaIn.readInt32()
                else -> {
                    if (!metaIn.skipField(tag)) break
                }
            }
        }
        if (metaType != GCM_TYPE_DEVICE_TO_DEVICE_MESSAGE) {
            throw IllegalStateException("Unexpected GcmMetadata type: $metaType")
        }
        if (metaVersion > SECURE_GCM_VERSION) {
            throw IllegalStateException("Unsupported GcmMetadata version: $metaVersion")
        }

        // 6. Hardware-accelerated AES-256-CBC decryption into the reusable scratch buffer
        decodeCipher.init(Cipher.DECRYPT_MODE, decodeAesKey, IvParameterSpec(message, ivOff, ivLen))
        val maxOutputSize = decodeCipher.getOutputSize(bodyLen)
        if (decodePlaintextScratch.size < maxOutputSize) {
            decodePlaintextScratch = ByteArray(maxOutputSize)
        }
        val plaintextLen = decodeCipher.doFinal(
            message,
            bodyOff,
            bodyLen,
            decodePlaintextScratch,
            0
        )

        // 7. Parse DeviceToDeviceMessage { 1: message, 2: sequence_number }
        var msgOff = -1
        var msgLen = 0
        var hasSeqNum = false
        var seqNum = 0

        val d2dIn = CodedInputStream.newInstance(decodePlaintextScratch, 0, plaintextLen)
        while (true) {
            val tag = d2dIn.readTag()
            if (tag == 0) break
            when (tag) {
                TAG_FIELD_1_BYTES -> {
                    msgLen = d2dIn.readRawVarint32()
                    msgOff = d2dIn.totalBytesRead
                    d2dIn.skipRawBytes(msgLen)
                }

                TAG_FIELD_2_VARINT -> {
                    seqNum = d2dIn.readInt32()
                    hasSeqNum = true
                }

                else -> {
                    if (!d2dIn.skipField(tag)) break
                }
            }
        }

        val expectedSeq = decodeSequenceNumber + 1
        if (!hasSeqNum || seqNum != expectedSeq) {
            throw IllegalStateException(
                "Incorrect D2D sequence number: expected=$expectedSeq got=${if (hasSeqNum) seqNum else "missing"}"
            )
        }
        decodeSequenceNumber = expectedSeq

        if (msgOff < 0) {
            throw IOException("DeviceToDeviceMessage missing payload field")
        }
        return ByteSlice(decodePlaintextScratch, msgOff, msgLen)
    }

    companion object {
        private const val PROTOCOL_VERSION_V1 = 1
        private const val SAVED_SESSION_V1_LENGTH = 73
        private const val AES_BLOCK_SIZE = 16
        private const val AES_256_KEY_SIZE = 32
        private const val HMAC_SHA256_KEY_SIZE = 32
        private const val AES_CBC_TRANSFORMATION = "AES/CBC/PKCS5Padding"
        private const val HMAC_SHA256_ALGORITHM = "HmacSHA256"

        private const val SIG_SCHEME_HMAC_SHA256 = 1
        private const val ENC_SCHEME_AES_256_CBC = 2
        private const val GCM_TYPE_DEVICE_TO_DEVICE_MESSAGE = 13
        private const val SECURE_GCM_VERSION = 1

        private val SECURE_MESSAGE_SALT_LABEL = "SecureMessage".toByteArray(Charsets.UTF_8)
        private val SIG_PURPOSE = "SIG:$SIG_SCHEME_HMAC_SHA256".toByteArray(Charsets.UTF_8)
        private val ENC_PURPOSE = "ENC:$ENC_SCHEME_AES_256_CBC".toByteArray(Charsets.UTF_8)

        // Pre-encoded GcmMetadata { type = 13 (DEVICE_TO_DEVICE_MESSAGE), version = 1 }
        private val GCM_METADATA_BYTES = byteArrayOf(0x08, 0x0D, 0x10, 0x01)

        private val TAG_FIELD_1_VARINT = (1 shl 3) or WireFormat.WIRETYPE_VARINT
        private val TAG_FIELD_1_BYTES = (1 shl 3) or WireFormat.WIRETYPE_LENGTH_DELIMITED
        private val TAG_FIELD_2_VARINT = (2 shl 3) or WireFormat.WIRETYPE_VARINT
        private val TAG_FIELD_2_BYTES = (2 shl 3) or WireFormat.WIRETYPE_LENGTH_DELIMITED
        private val TAG_FIELD_5_BYTES = (5 shl 3) or WireFormat.WIRETYPE_LENGTH_DELIMITED
        private val TAG_FIELD_6_BYTES = (6 shl 3) or WireFormat.WIRETYPE_LENGTH_DELIMITED
        private val TAG_FIELD_7_VARINT = (7 shl 3) or WireFormat.WIRETYPE_VARINT

        /**
         * Builds a [FastD2DCrypto] from a completed `ukey2-kmp` [D2DConnectionContext] by
         * extracting its serialized v1 session state via [D2DConnectionContext.saveSession].
         */
        fun fromConnectionContext(context: D2DConnectionContext): FastD2DCrypto {
            val savedSession = context.saveSession()
                ?: throw IllegalStateException("UKEY2 D2DConnectionContext.saveSession() returned null")
            return fromSavedSession(savedSession)
        }

        /**
         * Parses a 73-byte UKEY2 v1 saved session:
         * `[1B version=1][4B encodeSeq][4B decodeSeq][32B encodeKey][32B decodeKey]`.
         */
        fun fromSavedSession(savedSession: ByteArray): FastD2DCrypto {
            require(savedSession.isNotEmpty()) { "Saved UKEY2 session is empty" }
            val protocolVersion = savedSession[0].toInt() and 0xFF
            require(protocolVersion == PROTOCOL_VERSION_V1) {
                "Unsupported UKEY2 session version: $protocolVersion"
            }
            require(savedSession.size == SAVED_SESSION_V1_LENGTH) {
                "Invalid UKEY2 v1 session length: ${savedSession.size} (expected $SAVED_SESSION_V1_LENGTH)"
            }
            val encodeSeq = readBigEndianInt(savedSession, 1)
            val decodeSeq = readBigEndianInt(savedSession, 5)
            val encodeKey = savedSession.copyOfRange(9, 41)
            val decodeKey = savedSession.copyOfRange(41, 73)
            return FastD2DCrypto(
                encodeMasterKey = encodeKey,
                decodeMasterKey = decodeKey,
                initialEncodeSequenceNumber = encodeSeq,
                initialDecodeSequenceNumber = decodeSeq
            )
        }

        private fun readBigEndianInt(bytes: ByteArray, offset: Int): Int {
            return ((bytes[offset].toInt() and 0xFF) shl 24) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                (bytes[offset + 3].toInt() and 0xFF)
        }

        private fun sha256(data: ByteArray): ByteArray =
            MessageDigest.getInstance("SHA-256").digest(data)

        private fun hkdfSha256(
            ikm: ByteArray,
            salt: ByteArray,
            info: ByteArray,
            length: Int
        ): ByteArray {
            require(length in 1..(255 * 32)) { "Invalid HKDF output length: $length" }
            val mac = Mac.getInstance(HMAC_SHA256_ALGORITHM)
            // Extract: PRK = HMAC-SHA256(salt, IKM)
            mac.init(SecretKeySpec(salt, HMAC_SHA256_ALGORITHM))
            val prk = mac.doFinal(ikm)

            // Expand: T(i) = HMAC-SHA256(PRK, T(i-1) || info || i)
            mac.init(SecretKeySpec(prk, HMAC_SHA256_ALGORITHM))
            val result = ByteArray(length)
            var previous = ByteArray(0)
            var generated = 0
            var counter = 1
            while (generated < length) {
                if (previous.isNotEmpty()) {
                    mac.update(previous)
                }
                mac.update(info)
                mac.update(counter.toByte())
                previous = mac.doFinal()
                val toCopy = minOf(previous.size, length - generated)
                System.arraycopy(previous, 0, result, generated, toCopy)
                generated += toCopy
                counter++
            }
            return result
        }

        private fun constantTimeEquals(
            expected: ByteArray,
            actual: ByteArray,
            actualOffset: Int,
            actualLength: Int
        ): Boolean {
            if (expected.size != actualLength) return false
            if (actualOffset < 0 || actualOffset + actualLength > actual.size) return false
            var diff = 0
            for (i in expected.indices) {
                diff = diff or (expected[i].toInt() xor actual[actualOffset + i].toInt())
            }
            return diff == 0
        }
    }
}
