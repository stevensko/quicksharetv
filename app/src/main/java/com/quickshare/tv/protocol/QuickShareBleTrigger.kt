package com.quickshare.tv.protocol

import android.Manifest
import android.annotation.SuppressLint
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

class QuickShareBleTrigger(context: Context) {

    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(BluetoothManager::class.java)

    private val _status = MutableStateFlow<BleStatus>(BleStatus.Idle)
    val status: StateFlow<BleStatus> = _status.asStateFlow()

    private var advertiser: BluetoothLeAdvertiser? = null
    private var activeCallback: AdvertiseCallback? = null

    fun checkCompatibility(): BleStatus {
        val hasBleFeature = appContext.packageManager
            .hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        if (!hasBleFeature) {
            return BleStatus.Incompatible(
                "This TV does not declare Bluetooth LE hardware support."
            )
        }

        val adapter = bluetoothManager?.adapter
            ?: return BleStatus.Incompatible(
                "Bluetooth adapter is unavailable on this TV."
            )

        if (!adapter.isEnabled) {
            return BleStatus.Incompatible(
                "Bluetooth is turned off. Enable Bluetooth to broadcast Fast Initiation."
            )
        }

        if (!hasAdvertisePermission()) {
            return BleStatus.Error(
                "BLUETOOTH_ADVERTISE permission is not granted."
            )
        }

        if (!adapter.isMultipleAdvertisementSupported) {
            return BleStatus.Incompatible(
                "Bluetooth LE peripheral advertising (isMultipleAdvertisementSupported) is not supported by this TV's Bluetooth chipset/OS."
            )
        }

        if (adapter.bluetoothLeAdvertiser == null) {
            return BleStatus.Incompatible(
                "BluetoothLeAdvertiser is unavailable on this TV."
            )
        }

        return BleStatus.Idle
    }

    fun refreshCompatibility(): BleStatus {
        if (activeCallback != null && _status.value is BleStatus.Advertising) {
            return _status.value
        }
        val result = checkCompatibility()
        _status.value = result
        return result
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start() {
        stop()
        val compatibility = checkCompatibility()
        if (compatibility !is BleStatus.Idle) {
            _status.value = compatibility
            return
        }

        val adapter = bluetoothManager?.adapter
        val bleAdvertiser = adapter?.bluetoothLeAdvertiser
        if (bleAdvertiser == null) {
            _status.value = BleStatus.Incompatible(
                "BluetoothLeAdvertiser is unavailable on this TV."
            )
            return
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(false)
            .setTimeout(0)
            .build()

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceUuid(FAST_INIT_SERVICE_UUID)
            .addServiceData(FAST_INIT_SERVICE_UUID, FAST_INIT_SERVICE_DATA)
            .build()

        val callback = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
                Log.i(TAG, "Fast-Initiation Bluetooth LE wake-up broadcast started")
                _status.value = BleStatus.Advertising
            }

            override fun onStartFailure(errorCode: Int) {
                val reason = when (errorCode) {
                    ADVERTISE_FAILED_FEATURE_UNSUPPORTED ->
                        "Bluetooth LE peripheral advertising feature unsupported by TV hardware/OS."
                    ADVERTISE_FAILED_TOO_MANY_ADVERTISERS ->
                        "No Bluetooth LE advertising slots available on this TV."
                    ADVERTISE_FAILED_DATA_TOO_LARGE ->
                        "Bluetooth LE advertisement payload exceeded maximum size."
                    ADVERTISE_FAILED_ALREADY_STARTED ->
                        "Bluetooth LE advertisement already running."
                    else ->
                        "Bluetooth LE advertising failed (error code $errorCode)."
                }
                Log.w(TAG, "Fast-Initiation Bluetooth LE start failed: $reason")
                activeCallback = null
                _status.value = if (errorCode == ADVERTISE_FAILED_FEATURE_UNSUPPORTED) {
                    BleStatus.Incompatible(reason)
                } else {
                    BleStatus.Error(reason)
                }
            }
        }

        advertiser = bleAdvertiser
        activeCallback = callback

        try {
            bleAdvertiser.startAdvertising(settings, data, callback)
        } catch (se: SecurityException) {
            activeCallback = null
            _status.value = BleStatus.Error("Bluetooth advertise permission denied: ${se.message}")
        } catch (t: Throwable) {
            activeCallback = null
            _status.value = BleStatus.Incompatible(
                t.message ?: "Failed to start Bluetooth LE Fast-Initiation advertising."
            )
        }
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun stop() {
        val callback = activeCallback
        activeCallback = null
        if (callback != null && hasAdvertisePermission()) {
            runCatching {
                advertiser?.stopAdvertising(callback)
            }.onFailure {
                Log.w(TAG, "Ignoring error while stopping Bluetooth LE advertising", it)
            }
        }
        advertiser = null
        if (_status.value is BleStatus.Advertising) {
            _status.value = BleStatus.Idle
        }
    }

    private fun hasAdvertisePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_ADVERTISE
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    companion object {
        private const val TAG = "QuickShareBleTrigger"
        val FAST_INIT_SERVICE_UUID: ParcelUuid =
            ParcelUuid.fromString("0000FE2C-0000-1000-8000-00805F9B34FB")

        val FAST_INIT_SERVICE_DATA: ByteArray = byteArrayOf(
            0xFC.toByte(),
            0x12,
            0x8E.toByte(),
            0x01,
            0x42,
            0x00,
            0x00,
            0x00,
            0x00,
            0x00
        )
    }
}
