package com.music.spotui.band

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import app.myspoti.host.android.AppLog
import java.net.Inet4Address

/** A Lobo Band Sync room discovered on local Wi-Fi / Hotspot via mDNS (`_lobo-band._tcp.`). */
data class NearbyBandRoom(
    val serviceName: String,
    val roomCode: String,
    val roomName: String,
    val hostName: String,
    val host: String,
    val port: Int,
    val token: String,
)

/**
 * Zero-server local discovery & advertisement for Lobo Band Sync rooms via Android [NsdManager].
 */
object BandLanDiscovery {
    const val SERVICE_TYPE = "_lobo-band._tcp."

    val nearbyRooms = mutableStateListOf<NearbyBandRoom>()

    private val main = Handler(Looper.getMainLooper())
    private var nsd: NsdManager? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryUsers = 0
    private val waiting = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    fun advertise(
        context: Context,
        roomCode: String,
        roomName: String,
        hostName: String,
        port: Int,
        token: String,
    ) {
        stopAdvertising()
        val manager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        nsd = manager
        val info = NsdServiceInfo().apply {
            serviceName = "LoboBand-$roomCode"
            serviceType = SERVICE_TYPE
            this.port = port
            setAttribute("code", roomCode)
            setAttribute("name", roomName.take(40))
            setAttribute("host", hostName.take(32))
            if (token.isNotBlank()) setAttribute("token", token)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                AppLog.d("lobo-band lan: advertised ${serviceInfo.serviceName} on port $port")
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                AppLog.d("lobo-band lan: advertise failed ($errorCode)")
                registrationListener = null
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = listener
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { registrationListener = null }
    }

    fun stopAdvertising() {
        val manager = nsd
        val listener = registrationListener
        registrationListener = null
        if (manager != null && listener != null) {
            runCatching { manager.unregisterService(listener) }
        }
    }

    fun startDiscovery(context: Context) {
        discoveryUsers++
        if (discoveryListener != null) return
        val manager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        nsd = manager
        main.post { nearbyRooms.clear() }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                discoveryListener = null
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                discoveryListener = null
            }

            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains("_lobo-band")) return
                enqueueResolve(serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                main.post { nearbyRooms.removeAll { it.serviceName == serviceInfo.serviceName } }
            }
        }
        discoveryListener = listener
        runCatching { manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { discoveryListener = null }
    }

    fun stopDiscovery() {
        discoveryUsers = (discoveryUsers - 1).coerceAtLeast(0)
        if (discoveryUsers > 0) return
        val manager = nsd
        val listener = discoveryListener
        discoveryListener = null
        waiting.clear()
        resolving = false
        if (manager != null && listener != null) {
            runCatching { manager.stopServiceDiscovery(listener) }
        }
    }

    private fun enqueueResolve(info: NsdServiceInfo) {
        main.post {
            waiting.addLast(info)
            drainResolve()
        }
    }

    private fun drainResolve() {
        if (resolving || waiting.isEmpty()) return
        val manager = nsd ?: return
        val next = waiting.removeFirst()
        resolving = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            var cb: NsdManager.ServiceInfoCallback? = null
            cb = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                    main.post { resolving = false; drainResolve() }
                }

                override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                    val host = serviceInfo.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress
                        ?: serviceInfo.hostAddresses.firstOrNull()?.hostAddress
                    if (!host.isNullOrBlank() && serviceInfo.port > 0) {
                        upsert(serviceInfo, host)
                        cb?.let { runCatching { manager.unregisterServiceInfoCallback(it) } }
                        main.post { resolving = false; drainResolve() }
                    }
                }

                override fun onServiceLost() {
                    main.post { nearbyRooms.removeAll { it.serviceName == next.serviceName } }
                }

                override fun onServiceInfoCallbackUnregistered() = Unit
            }
            runCatching { manager.registerServiceInfoCallback(next, { r -> main.post(r) }, cb) }
                .onFailure { main.post { resolving = false; drainResolve() } }
        } else {
            @Suppress("DEPRECATION")
            val rl = object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    main.post { resolving = false; drainResolve() }
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    @Suppress("DEPRECATION")
                    val host = serviceInfo.host?.hostAddress
                    if (!host.isNullOrBlank() && serviceInfo.port > 0) {
                        upsert(serviceInfo, host)
                    }
                    main.post { resolving = false; drainResolve() }
                }
            }
            @Suppress("DEPRECATION")
            runCatching { manager.resolveService(next, rl) }
                .onFailure { main.post { resolving = false; drainResolve() } }
        }
    }

    private fun upsert(info: NsdServiceInfo, host: String) {
        val attrs = info.attributes.mapValues { (_, v) -> v?.decodeToString().orEmpty() }
        val code = attrs["code"].orEmpty().ifBlank { info.serviceName.removePrefix("LoboBand-") }
        val room = NearbyBandRoom(
            serviceName = info.serviceName,
            roomCode = code,
            roomName = attrs["name"].orEmpty().ifBlank { "Band $code" },
            hostName = attrs["host"].orEmpty().ifBlank { "Host" },
            host = host,
            port = info.port,
            token = attrs["token"].orEmpty(),
        )
        main.post {
            val idx = nearbyRooms.indexOfFirst { it.serviceName == room.serviceName || it.roomCode == room.roomCode }
            if (idx >= 0) nearbyRooms[idx] = room else nearbyRooms.add(room)
        }
    }
}
