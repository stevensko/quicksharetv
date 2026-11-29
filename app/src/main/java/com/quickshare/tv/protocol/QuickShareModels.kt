package com.quickshare.tv.protocol

import java.util.Locale

enum class DeviceType(val rawValue: Int, val label: String) {
    UNKNOWN(0, "Device"),
    PHONE(1, "Phone"),
    TABLET(2, "Tablet"),
    COMPUTER_OR_TV(3, "Computer / TV");

    companion object {
        fun fromRawValue(value: Int): DeviceType =
            entries.firstOrNull { it.rawValue == value } ?: UNKNOWN
    }
}

data class IncomingFileInfo(
    val payloadId: Long,
    val name: String,
    val size: Long,
    val mimeType: String,
    val isTextPayload: Boolean = false
)

data class IncomingTransferRequest(
    val transferId: String,
    val senderName: String,
    val senderDeviceType: DeviceType,
    val pinCode: String,
    val files: List<IncomingFileInfo>,
    val totalBytes: Long
)

data class TransferProgress(
    val senderName: String,
    val currentFileName: String,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val completedFiles: Int,
    val totalFiles: Int,
    val bytesPerSecond: Double = 0.0
) {
    val fraction: Float
        get() = if (totalBytes > 0L) {
            (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

data class ReceivedFileRecord(
    val name: String,
    val size: Long,
    val mimeType: String,
    val contentUri: String,
    val timestampMillis: Long,
    val senderName: String = ""
)

enum class TransferHistoryStatus {
    COMPLETED,
    FAILED
}

data class TransferHistoryEntry(
    val id: String,
    val fileName: String,
    val senderName: String = "",
    val size: Long = 0L,
    val mimeType: String = "application/octet-stream",
    val contentUri: String? = null,
    val timestampMillis: Long,
    val status: TransferHistoryStatus,
    val errorReason: String? = null
)

sealed interface BleReceiverStatus {
    data object Idle : BleReceiverStatus
    data object Advertising : BleReceiverStatus
    data class Error(val reason: String) : BleReceiverStatus
}

data class ReceiverUiState(
    val isRunning: Boolean = false,
    val deviceName: String = "",
    val port: Int = 0,
    val endpointId: String = "",
    val statusMessage: String = "Receiver stopped",
    val bleReceiverStatus: BleReceiverStatus = BleReceiverStatus.Idle,
    val pendingTransfer: IncomingTransferRequest? = null,
    val activeTransfer: TransferProgress? = null,
    val receivedFiles: List<ReceivedFileRecord> = emptyList(),
    val transferHistory: List<TransferHistoryEntry> = emptyList(),
    val downloadFolderLabel: String = "/Downloads/",
    val lastError: String? = null,
    val lastErrorId: Long = 0L
)

data class DiscoveredDevice(
    val serviceName: String,
    val endpointId: String,
    val deviceName: String,
    val deviceType: DeviceType,
    val hostAddress: String,
    val port: Int
)

sealed interface BleStatus {
    data object Idle : BleStatus
    data object Advertising : BleStatus
    data class Incompatible(val reason: String) : BleStatus
    data class Error(val message: String) : BleStatus
}

sealed interface SendState {
    data object Idle : SendState
    data class Connecting(val targetName: String, val fileName: String) : SendState
    data class WaitingForAcceptance(
        val targetName: String,
        val pinCode: String,
        val fileName: String
    ) : SendState

    data class Sending(
        val targetName: String,
        val pinCode: String,
        val fileName: String,
        val bytesSent: Long,
        val totalBytes: Long
    ) : SendState {
        val fraction: Float
            get() = if (totalBytes > 0L) {
                (bytesSent.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    data class Completed(val targetName: String, val fileName: String) : SendState
    data class Failed(val targetName: String, val reason: String) : SendState
}

fun formatByteSize(bytes: Long): String {
    if (bytes < 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    return if (unitIndex == 0) {
        "$bytes B"
    } else {
        String.format(Locale.US, "%.1f %s", value, units[unitIndex])
    }
}

fun formatSpeedMbPerSec(bytesPerSecond: Double): String {
    val mbPerSec = (bytesPerSecond / (1024.0 * 1024.0)).coerceAtLeast(0.0)
    return String.format(Locale.US, "%.1f MB/s", mbPerSec)
}
