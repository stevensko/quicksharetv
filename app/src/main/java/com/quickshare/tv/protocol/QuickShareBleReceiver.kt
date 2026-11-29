package com.quickshare.tv.protocol

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Receiver-side BLE peripheral advertising (0xFEF3) + GATT advertisement slot server
 * so devices whose Wi-Fi temporarily disconnects during Quick Share discovery (e.g., Pixel
 * with AirDrop interoperability) can discover this TV over BLE.
 */
class QuickShareBleReceiver(context: Context) {

    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(BluetoothManager::class.java)

    private val _status = MutableStateFlow<BleReceiverStatus>(BleReceiverStatus.Idle)
    val status: StateFlow<BleReceiverStatus> = _status.asStateFlow()

    private var gattServer: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var advertiseCallback: AdvertiseCallback? = null

    @Volatile
    private var advertisementPayload: ByteArray = ByteArray(0)

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(endpointId: String, deviceName: String) {
        stop()

        if (!appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            _status.value = BleReceiverStatus.Error("Bluetooth LE hardware unsupported on this TV")
            return
        }

        val manager = bluetoothManager
        val adapter = manager?.adapter
        if (manager == null || adapter == null) {
            _status.value = BleReceiverStatus.Error("Bluetooth adapter unavailable")
            return
        }

        if (!adapter.isEnabled) {
            _status.value = BleReceiverStatus.Error("Bluetooth is turned off")
            return
        }

        if (!hasRequiredPermissions()) {
            _status.value = BleReceiverStatus.Error("Bluetooth permissions not granted")
            return
        }

        if (!adapter.isMultipleAdvertisementSupported || adapter.bluetoothLeAdvertiser == null) {
            _status.value = BleReceiverStatus.Error(
                "Bluetooth LE peripheral advertising unsupported on this TV hardware/OS"
            )
            return
        }

        advertisementPayload = buildNearbyBleAdvertisementPacket(endpointId, deviceName)

        val gattCallback = object : BluetoothGattServerCallback() {
            override fun onCharacteristicReadRequest(
                device: BluetoothDevice,
                requestId: Int,
                offset: Int,
                characteristic: BluetoothGattCharacteristic
            ) {
                if (characteristic.uuid == NEARBY_ADV_CHARACTERISTIC_UUID) {
                    val payload = advertisementPayload
                    if (offset > payload.size) {
                        gattServer?.sendResponse(
                            device,
                            requestId,
                            BluetoothGatt.GATT_INVALID_OFFSET,
                            offset,
                            null
                        )
                    } else {
                        val slice = payload.copyOfRange(offset, payload.size)
                        gattServer?.sendResponse(
                            device,
                            requestId,
                            BluetoothGatt.GATT_SUCCESS,
                            offset,
                            slice
                        )
                    }
                } else {
                    gattServer?.sendResponse(
                        device,
                        requestId,
                        BluetoothGatt.GATT_FAILURE,
                        offset,
                        null
                    )
                }
            }
        }

        val server = try {
            manager.openGattServer(appContext, gattCallback)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to open BluetoothGattServer", t)
            _status.value = BleReceiverStatus.Error(t.message ?: "Failed to open GATT server")
            return
        }

        if (server == null) {
            _status.value = BleReceiverStatus.Error("Unable to open BluetoothGattServer")
            return
        }

        val service = BluetoothGattService(
            NEARBY_SERVICE_UUID,
            BluetoothGattService.SERVICE_TYPE_PRIMARY
        )
        val characteristic = BluetoothGattCharacteristic(
            NEARBY_ADV_CHARACTERISTIC_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        service.addCharacteristic(characteristic)

        val added = runCatching { server.addService(service) }.getOrDefault(false)
        if (!added) {
            runCatching { server.close() }
            _status.value = BleReceiverStatus.Error("Failed to register Bluetooth LE GATT service")
            return
        }
        gattServer = server

        val bleAdvertiser = adapter.bluetoothLeAdvertiser
        if (bleAdvertiser == null) {
            stop()
            _status.value = BleReceiverStatus.Error("BluetoothLeAdvertiser unavailable")
            return
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .setTimeout(0)
            .build()

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceUuid(NEARBY_SERVICE_PARCEL_UUID)
            .addServiceData(
                NEARBY_SERVICE_PARCEL_UUID,
                buildRegularAdvertisingServiceData()
            )
            .build()

        val callback = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
                Log.i(TAG, "Bluetooth LE (0xFEF3) receiver advertising + GATT server active")
                _status.value = BleReceiverStatus.Advertising
            }

            override fun onStartFailure(errorCode: Int) {
                val reason = when (errorCode) {
                    ADVERTISE_FAILED_FEATURE_UNSUPPORTED ->
                        "Bluetooth LE peripheral advertising unsupported on this TV"
                    ADVERTISE_FAILED_TOO_MANY_ADVERTISERS ->
                        "No Bluetooth LE advertising slots available"
                    ADVERTISE_FAILED_DATA_TOO_LARGE ->
                        "Bluetooth LE advertisement payload too large"
                    else ->
                        "Bluetooth LE advertise failed (error $errorCode)"
                }
                Log.w(TAG, reason)
                advertiseCallback = null
                _status.value = BleReceiverStatus.Error(reason)
            }
        }

        advertiser = bleAdvertiser
        advertiseCallback = callback

        try {
            bleAdvertiser.startAdvertising(settings, data, callback)
        } catch (se: SecurityException) {
            stop()
            _status.value = BleReceiverStatus.Error("Bluetooth permission denied: ${se.message}")
        } catch (t: Throwable) {
            stop()
            _status.value = BleReceiverStatus.Error(t.message ?: "Failed to start Bluetooth LE advertising")
        }
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun stop() {
        val callback = advertiseCallback
        advertiseCallback = null
        if (callback != null && hasRequiredPermissions()) {
            runCatching { advertiser?.stopAdvertising(callback) }
        }
        advertiser = null

        val server = gattServer
        gattServer = null
        if (server != null) {
            runCatching {
                server.clearServices()
                server.close()
            }
        }

        _status.value = BleReceiverStatus.Idle
    }

    private fun hasRequiredPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_ADVERTISE
            ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    companion object {
        private const val TAG = "QuickShareBleReceiver"

        val NEARBY_SERVICE_UUID: UUID =
            UUID.fromString("0000FEF3-0000-1000-8000-00805F9B34FB")
        val NEARBY_SERVICE_PARCEL_UUID: ParcelUuid = ParcelUuid(NEARBY_SERVICE_UUID)
        val NEARBY_ADV_CHARACTERISTIC_UUID: UUID =
            UUID.fromString("00000100-0004-1000-8000-001a11000101")

        private const val PCP_VERSION_BYTE: Byte = 0x23
        private const val BLE_REGULAR_HEADER_BYTE: Byte = 0x48
        private val SERVICE_ID_HASH = byteArrayOf(0xFC.toByte(), 0x9F.toByte(), 0x5E.toByte())

        fun buildNearbyBleAdvertisementPacket(
            endpointId: String,
            deviceName: String
        ): ByteArray {
            require(endpointId.length == 4) { "Endpoint ID must be 4 ASCII chars" }
            val endpointIdBytes = endpointId.toByteArray(Charsets.US_ASCII)
            val endpointInfo = QuickShareFraming.buildEndpointInfo(
                deviceName = deviceName,
                deviceType = QuickShareFraming.DEVICE_TYPE_TV
            )

            val packet = ByteArray(1 + 3 + 4 + 1 + endpointInfo.size)
            var pos = 0
            packet[pos++] = PCP_VERSION_BYTE
            System.arraycopy(SERVICE_ID_HASH, 0, packet, pos, 3)
            pos += 3
            System.arraycopy(endpointIdBytes, 0, packet, pos, 4)
            pos += 4
            packet[pos++] = endpointInfo.size.toByte()
            System.arraycopy(endpointInfo, 0, packet, pos, endpointInfo.size)
            return packet
        }

        fun buildRegularAdvertisingServiceData(): ByteArray = byteArrayOf(
            BLE_REGULAR_HEADER_BYTE,
            SERVICE_ID_HASH[0],
            SERVICE_ID_HASH[1],
            SERVICE_ID_HASH[2]
        )
    }
}
