package com.music.spotui.jam

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import app.lobo.jam.JamInvite
import app.lobo.jam.JamTransportMode
import app.myspoti.host.android.AppLog
import com.music.spotui.connect.Zeroconf
import java.net.Inet4Address

/** A Lobo Jam room advertised over mDNS (`_lobo-jam._tcp.`) on the same Wi-Fi / Hotspot. */
data class NearbyLanJam(
    val serviceName: String,
    val roomCode: String,
    val roomName: String,
    val hostName: String,
    val host: String,
    val port: Int,
    val token: String,
) {
    fun toInvite(): JamInvite = JamInvite(
        mode = JamTransportMode.LAN,
        roomCode = roomCode,
        host = host,
        port = port,
        token = token,
        roomName = roomName,
    )
}

/**
 * Zero-server local discovery & advertisement for LAN Lobo Jam rooms via Android [NsdManager].
 */
object LanJamDiscovery {
    const val SERVICE_TYPE = "_lobo-jam._tcp."

    val nearbyRooms = mutableStateListOf<NearbyLanJam>()

    private val main = Handler(Looper.getMainLooper())
    private var nsd: NsdManager? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var registeredServiceName: String? = null
    private var discoveryUsers = 0
    private val waiting = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    /** Advertises this device's hosted LAN Jam room to other Lobo users on the local network. */
    fun advertise(context: Context, invite: JamInvite, hostName: String) {
        stopAdvertising()
        val manager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        nsd = manager
        val info = NsdServiceInfo().apply {
            serviceName = "LoboJam-${invite.roomCode}"
            serviceType = SERVICE_TYPE
            port = invite.port
            setAttribute("code", invite.roomCode)
            setAttribute("name", invite.roomName.take(40))
            setAttribute("host", hostName.take(32))
            if (invite.token.isNotBlank()) setAttribute("token", invite.token)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                registeredServiceName = serviceInfo.serviceName
                AppLog.d("lobo-jam lan: advertised ${serviceInfo.serviceName} on port ${invite.port}")
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                AppLog.d("lobo-jam lan: advertise failed ($errorCode)")
                registrationListener = null
                registeredServiceName = null
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                registeredServiceName = null
            }

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                registeredServiceName = null
            }
        }
        registrationListener = listener
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure {
                AppLog.d("lobo-jam lan: registerService failed: ${it.message}")
                registrationListener = null
            }
    }

    fun stopAdvertising() {
        val listener = registrationListener ?: return
        registrationListener = null
        registeredServiceName = null
        runCatching { nsd?.unregisterService(listener) }
    }

    /** Starts scanning for nearby Lobo Jam rooms on the current Wi-Fi / Hotspot. Main thread. */
    fun startDiscovery(context: Context) {
        if (discoveryUsers++ > 0) return
        val manager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: run {
            discoveryUsers = 0
            return
        }
        nsd = manager
        nearbyRooms.clear()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {
                AppLog.d("lobo-jam lan: looking for nearby Lobo Jam rooms")
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                main.post {
                    AppLog.d("lobo-jam lan: discovery failed ($errorCode)")
                    if (discoveryListener === this) {
                        discoveryListener = null
                        discoveryUsers = 0
                    }
                }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit

            override fun onServiceFound(info: NsdServiceInfo) {
                main.post {
                    if (info.serviceName == registeredServiceName) return@post
                    waiting.addLast(info)
                    resolveNext()
                }
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                main.post { nearbyRooms.removeAll { it.serviceName == info.serviceName } }
            }
        }
        discoveryListener = listener
        runCatching { manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure {
                AppLog.d("lobo-jam lan: discoverServices unavailable: ${it.message}")
                discoveryListener = null
                discoveryUsers = 0
            }
    }

    fun stopDiscovery() {
        if (discoveryUsers == 0 || --discoveryUsers > 0) return
        val listener = discoveryListener
        discoveryListener = null
        waiting.clear()
        resolving = false
        listener?.let { runCatching { nsd?.stopServiceDiscovery(it) } }
    }

    @Suppress("DEPRECATION")
    private fun resolveNext() {
        if (resolving || discoveryListener == null) return
        val info = waiting.removeFirstOrNull() ?: return
        val manager = nsd ?: return
        resolving = true
        val done = {
            main.post {
                resolving = false
                resolveNext()
            }
            Unit
        }
        runCatching {
            manager.resolveService(
                info,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = done()
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        onResolved(resolved)
                        done()
                    }
                },
            )
        }.onFailure { done() }
    }

    @Suppress("DEPRECATION")
    private fun onResolved(s: NsdServiceInfo) {
        if (s.serviceName == registeredServiceName) return
        val addresses = if (Build.VERSION.SDK_INT >= 34) s.hostAddresses else listOfNotNull(s.host)
        val inet = addresses.filter { Zeroconf.isLan(it) }.let { list ->
            list.firstOrNull { it is Inet4Address } ?: list.firstOrNull()
        } ?: return
        val host = inet.hostAddress.orEmpty()
        if (host.isBlank() || s.port <= 0) return
        val attrs = s.attributes.orEmpty()
        fun attr(key: String): String = attrs[key]?.let { String(it, Charsets.UTF_8) }.orEmpty().trim()
        val code = attr("code").uppercase().ifBlank { s.serviceName.removePrefix("LoboJam-").uppercase() }
        val roomName = attr("name").ifBlank { "Lobo Jam" }
        val hostName = attr("host").ifBlank { host }
        val token = attr("token")
        val found = NearbyLanJam(
            serviceName = s.serviceName,
            roomCode = code,
            roomName = roomName,
            hostName = hostName,
            host = host,
            port = s.port,
            token = token,
        )
        main.post {
            val idx = nearbyRooms.indexOfFirst { it.roomCode == found.roomCode || it.serviceName == found.serviceName }
            if (idx >= 0) nearbyRooms[idx] = found else nearbyRooms += found
        }
    }
}
