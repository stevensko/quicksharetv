package com.quickshare.tv.protocol

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log

class QuickShareNsdAdvertiser(context: Context) {

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(NsdManager::class.java)
    private val wifiManager = appContext.getSystemService(WifiManager::class.java)

    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null

    @Volatile
    var currentEndpointId: String? = null
        private set

    @Synchronized
    fun start(
        deviceName: String,
        port: Int,
        endpointId: String = QuickShareFraming.generateEndpointId(),
        onRegistered: (registeredName: String, endpointId: String) -> Unit = { _, _ -> },
        onError: (String) -> Unit = {}
    ) {
        stop()
        if (nsdManager == null) {
            onError("NsdManager is unavailable on this device")
            return
        }

        acquireMulticastLock()

        val encodedServiceName = QuickShareFraming.buildServiceName(endpointId)
        val encodedEndpointInfo = QuickShareFraming.encodeBase64Url(
            QuickShareFraming.buildEndpointInfo(deviceName, QuickShareFraming.DEVICE_TYPE_TV)
        )

        val serviceInfo = NsdServiceInfo().apply {
            serviceName = encodedServiceName
            serviceType = QuickShareFraming.SERVICE_TYPE
            this.port = port
            setAttribute("n", encodedEndpointInfo)
        }

        currentEndpointId = endpointId

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                Log.i(TAG, "Registered Quick Share mDNS service: ${info.serviceName} on port $port")
                onRegistered(info.serviceName, endpointId)
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.e(TAG, "mDNS registration failed with errorCode=$errorCode")
                releaseMulticastLock()
                onError("mDNS registration failed (error $errorCode)")
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) {
                Log.i(TAG, "Unregistered Quick Share mDNS service: ${info.serviceName}")
            }

            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "mDNS unregistration failed with errorCode=$errorCode")
            }
        }

        registrationListener = listener
        try {
            nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start mDNS registration", t)
            registrationListener = null
            currentEndpointId = null
            releaseMulticastLock()
            onError(t.message ?: "Failed to register mDNS service")
        }
    }

    @Synchronized
    fun stop() {
        val listener = registrationListener
        registrationListener = null
        currentEndpointId = null
        if (listener != null && nsdManager != null) {
            runCatching {
                nsdManager.unregisterService(listener)
            }.onFailure {
                Log.w(TAG, "Ignoring error while unregistering mDNS service", it)
            }
        }
        releaseMulticastLock()
    }

    private fun acquireMulticastLock() {
        runCatching {
            val lock = multicastLock ?: wifiManager
                ?.createMulticastLock("QuickShare-Advertiser")
                ?.apply { setReferenceCounted(false) }
                ?.also { multicastLock = it }
            if (lock != null && !lock.isHeld) {
                lock.acquire()
            }
        }.onFailure {
            Log.w(TAG, "Unable to acquire WifiManager.MulticastLock", it)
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
            Log.w(TAG, "Unable to release WifiManager.MulticastLock", it)
        }
    }

    companion object {
        private const val TAG = "QuickShareNsdAdvertiser"
    }
}
