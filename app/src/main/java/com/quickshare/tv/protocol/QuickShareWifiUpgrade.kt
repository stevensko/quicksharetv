package com.quickshare.tv.protocol

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pGroup
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class UpgradeMedium {
    WIFI_HOTSPOT,
    WIFI_DIRECT
}

data class WifiUpgradeInfo(
    val medium: UpgradeMedium,
    val ssid: String,
    val password: String,
    val gateway: String,
    val port: Int,
    val frequency: Int = -1,
    val ipv6Address: ByteArray? = null
)

/**
 * Spins up a temporary direct Wi-Fi server for Nearby Connections bandwidth upgrade handoffs.
 * Prefers a 5 GHz Wi-Fi Direct group ([WifiP2pConfig.GROUP_OWNER_BAND_5GHZ]) for maximum
 * throughput on Pixel/Android direct links, falling back to [WifiManager.startLocalOnlyHotspot]
 * and then an auto-band Wi-Fi Direct group if 5 GHz group creation is unavailable.
 */
class QuickShareWifiUpgrade(context: Context) {

    private val appContext = context.applicationContext
    private val wifiManager = appContext.getSystemService(WifiManager::class.java)
    private val wifiP2pManager = appContext.getSystemService(WifiP2pManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var hotspotReservation: WifiManager.LocalOnlyHotspotReservation? = null

    @Volatile
    private var p2pChannel: WifiP2pManager.Channel? = null

    @Volatile
    private var p2pGroupCreated: Boolean = false

    /**
     * Starts a direct Wi-Fi AP for bandwidth upgrades.
     *
     * Goes straight to auto-band [WifiP2pManager.createGroup] (without an explicit
     * [WifiP2pConfig]), which brings up a full 80 MHz VHT 5 GHz P2P group in ~380 ms on
     * Android TV devices where explicit `GROUP_OWNER_BAND_5GHZ` fails with `reason=0`.
     * Defaults to advertising [UpgradeMedium.WIFI_DIRECT] (`WifiDirectCredentials`) with
     * `gateway`, `port`, `frequency`, and `ip_v6_address`.
     */
    suspend fun start(advertiseP2pAsHotspot: Boolean = false): WifiUpgradeInfo = withContext(Dispatchers.IO) {
        stop()

        // Let Linux TCP receive-window auto-tuning scale up to tcp_rmem max (do not clamp SO_RCVBUF)
        val socket = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(0))
        }
        serverSocket = socket
        val boundPort = socket.localPort

        // 1. Go straight to auto-band Wi-Fi Direct (creates full 80 MHz 5 GHz AP when STA is on 5 GHz)
        val p2pAutoResult = runCatching {
            startWifiDirectGroup(
                port = boundPort,
                prefer5Ghz = false,
                advertiseAsHotspot = advertiseP2pAsHotspot
            )
        }
        if (p2pAutoResult.isSuccess) {
            return@withContext p2pAutoResult.getOrThrow()
        }
        cleanupP2pOnly()
        Log.w(
            TAG,
            "Auto-band Wi-Fi Direct unavailable (${p2pAutoResult.exceptionOrNull()?.message}); falling back to LocalOnlyHotspot"
        )

        // 2. Last-resort fallback to LocalOnlyHotspot
        val hotspotResult = runCatching {
            startLocalOnlyHotspot(boundPort)
        }
        if (hotspotResult.isSuccess) {
            return@withContext hotspotResult.getOrThrow()
        }

        stop()
        throw IOException(
            "Unable to start Wi-Fi Direct or LocalOnlyHotspot: " +
                "p2pAuto=${p2pAutoResult.exceptionOrNull()?.message}, " +
                "hotspot=${hotspotResult.exceptionOrNull()?.message}"
        )
    }

    suspend fun acceptClient(timeoutMs: Long = ACCEPT_TIMEOUT_MS): Socket =
        withContext(Dispatchers.IO) {
            val socket = serverSocket
                ?: throw IOException("Upgrade ServerSocket is not open")
            socket.soTimeout = timeoutMs.toInt()
            socket.accept().apply {
                tcpNoDelay = true
                keepAlive = true
            }
        }

    @Synchronized
    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null

        runCatching { hotspotReservation?.close() }
        hotspotReservation = null

        cleanupP2pOnly()
    }

    @Synchronized
    private fun cleanupP2pOnly() {
        val channel = p2pChannel
        p2pChannel = null
        if (channel != null) {
            if (p2pGroupCreated) {
                p2pGroupCreated = false
                runCatching {
                    wifiP2pManager?.removeGroup(channel, null)
                }
            }
            runCatching { channel.close() }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun startLocalOnlyHotspot(port: Int): WifiUpgradeInfo {
        val manager = wifiManager ?: throw IOException("WifiManager unavailable")
        val reservation = withTimeout(START_TIMEOUT_MS) {
            suspendCancellableCoroutine<WifiManager.LocalOnlyHotspotReservation> { cont ->
                val callback = object : WifiManager.LocalOnlyHotspotCallback() {
                    override fun onStarted(res: WifiManager.LocalOnlyHotspotReservation) {
                        if (cont.isActive) {
                            cont.resume(res)
                        } else {
                            runCatching { res.close() }
                        }
                    }

                    override fun onStopped() {
                        Log.i(TAG, "LocalOnlyHotspot stopped by system")
                    }

                    override fun onFailed(reason: Int) {
                        if (cont.isActive) {
                            cont.resumeWithException(
                                IOException("LocalOnlyHotspot failed (reason=$reason)")
                            )
                        }
                    }
                }
                try {
                    manager.startLocalOnlyHotspot(callback, mainHandler)
                } catch (t: Throwable) {
                    if (cont.isActive) cont.resumeWithException(t)
                }
            }
        }

        hotspotReservation = reservation
        val (ssid, password) = extractHotspotCredentials(reservation)
        val gateway = findInterfaceIpv4(listOf("swlan", "ap", "wlan")) ?: DEFAULT_HOTSPOT_GATEWAY

        Log.i(TAG, "LocalOnlyHotspot active: ssid=$ssid gateway=$gateway port=$port")
        return WifiUpgradeInfo(
            medium = UpgradeMedium.WIFI_HOTSPOT,
            ssid = ssid,
            password = password,
            gateway = gateway,
            port = port,
            frequency = -1
        )
    }

    @Suppress("DEPRECATION")
    private fun extractHotspotCredentials(
        reservation: WifiManager.LocalOnlyHotspotReservation
    ): Pair<String, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val softAp = reservation.softApConfiguration
            val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                softAp.wifiSsid?.bytes?.toString(Charsets.UTF_8)
            } else {
                softAp.ssid
            }?.trim('"').orEmpty()
            val passphrase = softAp.passphrase.orEmpty()
            if (ssid.isNotBlank() && passphrase.isNotBlank()) {
                return ssid to passphrase
            }
        }
        val legacy = reservation.wifiConfiguration
        val ssid = legacy?.SSID?.trim('"').orEmpty()
        val password = legacy?.preSharedKey?.trim('"').orEmpty()
        if (ssid.isBlank() || password.isBlank()) {
            throw IOException("LocalOnlyHotspot returned empty credentials")
        }
        return ssid to password
    }

    @SuppressLint("MissingPermission")
    private suspend fun startWifiDirectGroup(
        port: Int,
        prefer5Ghz: Boolean,
        advertiseAsHotspot: Boolean
    ): WifiUpgradeInfo {
        val manager = wifiP2pManager ?: throw IOException("WifiP2pManager unavailable")
        val channel = p2pChannel ?: manager.initialize(appContext, Looper.getMainLooper(), null)
            ?.also { p2pChannel = it }
            ?: throw IOException("Failed to initialize WifiP2pManager channel")

        val requestedConfig: WifiP2pConfig? = if (prefer5Ghz) {
            build5GhzWifiP2pConfig()
        } else {
            null
        }

        // On cold start from P2pDisabledState, WifiP2pService can fail the first createGroup()
        // with reason=0 before wpa_supplicant finishes SUP_CONNECTION_EVENT / ENABLE_P2P.
        // Retrying on the same open channel keeps P2P awake in InactiveState and succeeds cleanly.
        var lastCreateFailure: Throwable? = null
        var created = false
        for (attempt in 1..P2P_CREATE_GROUP_ATTEMPTS) {
            val attemptResult = runCatching {
                withTimeout(START_TIMEOUT_MS) {
                    suspendCancellableCoroutine<Unit> { cont ->
                        val listener = object : WifiP2pManager.ActionListener {
                            override fun onSuccess() {
                                p2pGroupCreated = true
                                if (cont.isActive) cont.resume(Unit)
                            }

                            override fun onFailure(reason: Int) {
                                if (cont.isActive) {
                                    cont.resumeWithException(
                                        IOException(
                                            "WifiP2pManager.createGroup(5GHz=$prefer5Ghz, attempt=$attempt) failed (reason=$reason)"
                                        )
                                    )
                                }
                            }
                        }
                        if (requestedConfig != null) {
                            manager.createGroup(channel, requestedConfig, listener)
                        } else {
                            manager.createGroup(channel, listener)
                        }
                    }
                }
            }
            if (attemptResult.isSuccess) {
                created = true
                break
            }
            lastCreateFailure = attemptResult.exceptionOrNull()
            if (attempt < P2P_CREATE_GROUP_ATTEMPTS) {
                Log.w(
                    TAG,
                    "P2P createGroup attempt $attempt failed (${lastCreateFailure?.message}); retrying on warm P2P channel"
                )
                delay(P2P_CREATE_GROUP_RETRY_DELAY_MS)
            }
        }
        if (!created) {
            throw lastCreateFailure ?: IOException("WifiP2pManager.createGroup(5GHz=$prefer5Ghz) failed")
        }

        var group: WifiP2pGroup? = null
        repeat(15) {
            if (group != null) return@repeat
            val candidate = requestGroupInfo(manager, channel)
            if (candidate != null &&
                !candidate.networkName.isNullOrBlank() &&
                !candidate.passphrase.isNullOrBlank()
            ) {
                group = candidate
            } else {
                delay(300)
            }
        }

        val activeGroup = group
            ?: throw IOException("Wi-Fi Direct group created but group info unavailable")
        val ssid = activeGroup.networkName.orEmpty()
        val password = activeGroup.passphrase.orEmpty()
        if (ssid.isBlank() || password.isBlank()) {
            throw IOException("Wi-Fi Direct group missing SSID or passphrase")
        }
        val frequency = activeGroup.frequency

        // Wait for the p2p network interface IPv4/IPv6 to be assigned and hostapd AP startup to settle
        var detectedGateway: String? = null
        var detectedIpv6: ByteArray? = null
        repeat(8) {
            detectedGateway = findInterfaceIpv4(listOf("p2p"))
            detectedIpv6 = findInterfaceIpv6(listOf("p2p"))
            if (detectedGateway != null) return@repeat
            delay(150)
        }
        if (detectedGateway != null) {
            delay(P2P_AP_SETTLE_DELAY_MS)
        }
        val gateway = detectedGateway ?: DEFAULT_P2P_GATEWAY
        val medium = if (advertiseAsHotspot) UpgradeMedium.WIFI_HOTSPOT else UpgradeMedium.WIFI_DIRECT

        Log.i(
            TAG,
            "Wi-Fi Direct group active (5GHzRequested=$prefer5Ghz, medium=$medium, ifaceFound=${detectedGateway != null}, hasIpv6=${detectedIpv6 != null}): ssid=$ssid gateway=$gateway port=$port freq=$frequency"
        )
        return WifiUpgradeInfo(
            medium = medium,
            ssid = ssid,
            password = password,
            gateway = gateway,
            port = port,
            frequency = frequency,
            ipv6Address = detectedIpv6
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestGroupInfo(
        manager: WifiP2pManager,
        channel: WifiP2pManager.Channel
    ): WifiP2pGroup? = suspendCancellableCoroutine { cont ->
        manager.requestGroupInfo(channel) { group ->
            if (cont.isActive) cont.resume(group)
        }
    }

    private fun findInterfaceIpv4(preferredPrefixes: List<String>): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (prefix in preferredPrefixes) {
                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback) continue
                    if (iface.name.startsWith(prefix, ignoreCase = true)) {
                        val ipv4 = iface.inetAddresses.toList()
                            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                        if (ipv4 != null) return@runCatching ipv4.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun findInterfaceIpv6(preferredPrefixes: List<String>): ByteArray? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (prefix in preferredPrefixes) {
                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback) continue
                    if (iface.name.startsWith(prefix, ignoreCase = true)) {
                        val ipv6 = iface.inetAddresses.toList()
                            .filterIsInstance<Inet6Address>()
                            .firstOrNull { !it.isLoopbackAddress && it.address.size == 16 }
                        if (ipv6 != null) return@runCatching ipv6.address
                    }
                }
            }
            null
        }.getOrNull()
    }

    companion object {
        private const val TAG = "QuickShareWifiUpgrade"
        private const val START_TIMEOUT_MS = 12_000L
        private const val ACCEPT_TIMEOUT_MS = 30_000L
        private const val P2P_CREATE_GROUP_ATTEMPTS = 2
        private const val P2P_CREATE_GROUP_RETRY_DELAY_MS = 300L
        private const val P2P_AP_SETTLE_DELAY_MS = 150L
        private const val DEFAULT_HOTSPOT_GATEWAY = "192.168.43.1"
        private const val DEFAULT_P2P_GATEWAY = "192.168.49.1"
        private const val ALPHANUMERIC = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
        private val secureRandom = SecureRandom()

        fun build5GhzWifiP2pConfig(): WifiP2pConfig {
            val prefix = randomAlphanumeric(2)
            val networkName = "DIRECT-$prefix-QuickShare"
            val passphrase = randomAlphanumeric(12)
            return WifiP2pConfig.Builder()
                .setNetworkName(networkName)
                .setPassphrase(passphrase)
                .setGroupOperatingBand(WifiP2pConfig.GROUP_OWNER_BAND_5GHZ)
                .build()
        }

        private fun randomAlphanumeric(length: Int): String =
            buildString(length) {
                repeat(length) {
                    append(ALPHANUMERIC[secureRandom.nextInt(ALPHANUMERIC.length)])
                }
            }
    }
}
