package com.example.medicalatlascontrol.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address

data class DiscoveredRoom(val name: String)
data class RoomEndpoint(val name: String, val host: String, val port: Int)
data class DiscoverySnapshot(
    val rooms: List<DiscoveredRoom> = emptyList(),
    val searching: Boolean = false,
    val resolving: String? = null,
    val error: String? = null
)

/**
 * DNS-SD browser. All state changes take place on the main thread.
 * Resolves only the room selected by the user; no IP range scanning.
 * Legacy resolution is used for compatibility with API 26+.
 */
@Suppress("DEPRECATION")
class RoomDiscovery(
    context: Context,
    private val onSnapshot: (DiscoverySnapshot) -> Unit,
    private val onResolved: (RoomEndpoint) -> Unit
) {
    companion object { const val SERVICE_TYPE = "_medicalatlas._tcp." }

    private val manager = context.getSystemService(NsdManager::class.java)
    private val wifi = context.getSystemService(WifiManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var multicastLock: WifiManager.MulticastLock? = null
    private val found = linkedMapOf<String, NsdServiceInfo>()
    private var listener: NsdManager.DiscoveryListener? = null
    private var started = false
    private var stopping = false
    private var wanted = false
    private var restart = false
    private var closed = false
    private var resolving: String? = null
    private var resolveGeneration = 0
    private var error: String? = null

    private fun publish() {
        if (closed) return
        onSnapshot(DiscoverySnapshot(
            rooms = found.keys.sortedWith(String.CASE_INSENSITIVE_ORDER).map(::DiscoveredRoom),
            searching = wanted && listener != null && !stopping,
            resolving = resolving,
            error = error
        ))
    }

    private fun acquireMulticast() {
        if (Build.VERSION.SDK_INT >= 34 || multicastLock != null) return
        try {
            multicastLock = wifi?.createMulticastLock("MedicalAtlasDiscovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: RuntimeException) { multicastLock = null }
    }

    private fun releaseMulticast() {
        try { multicastLock?.let { if (it.isHeld) it.release() } }
        catch (_: RuntimeException) { /* best effort */ }
        multicastLock = null
    }

    fun start() {
        if (closed) return
        wanted = true
        if (listener == null) begin()
    }

    fun refresh() {
        if (closed) return
        error = null
        wanted = true
        found.clear()
        resolveGeneration++
        if (listener == null) begin()
        else {
            restart = true
            stopIfStarted()
            publish()
        }
    }

    fun stop() {
        wanted = false
        restart = false
        found.clear()
        resolveGeneration++
        error = null
        stopIfStarted()
        releaseMulticast()
        publish()
    }

    fun close() {
        stop()
        closed = true
    }

    private fun begin() {
        if (!wanted || closed || listener != null) return
        if (manager == null) {
            error = "Поиск комнат недоступен на этом устройстве."
            wanted = false
            publish()
            return
        }
        error = null
        acquireMulticast()
        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {
                main.post {
                    if (listener !== this) return@post
                    started = true
                    if (!wanted || restart || closed) stopIfStarted()
                    else publish()
                }
            }

            override fun onServiceFound(info: NsdServiceInfo) {
                main.post {
                    if (listener !== this || !wanted || stopping || restart || closed) return@post
                    if (info.serviceType.trimEnd('.') != SERVICE_TYPE.trimEnd('.')) return@post
                    found[info.serviceName] = info
                    publish()
                }
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                main.post {
                    if (listener !== this || !wanted || stopping || restart || closed) return@post
                    found.remove(info.serviceName)
                    if (resolving == info.serviceName) resolveGeneration++
                    publish()
                }
            }

            override fun onDiscoveryStopped(type: String) {
                main.post { if (listener === this) finishDiscovery() }
            }

            override fun onStartDiscoveryFailed(type: String, code: Int) {
                main.post {
                    if (listener !== this) return@post
                    wanted = false
                    error = "Не удалось запустить поиск комнат (код ${code})."
                    finishDiscovery()
                }
            }

            override fun onStopDiscoveryFailed(type: String, code: Int) {
                main.post {
                    if (listener !== this) return@post
                    // One best-effort cleanup; ignore stale results afterwards.
                    wanted = false
                    restart = false
                    error = "Не удалось завершить поиск (код ${code}). Обновите список."
                    runCatching { manager?.stopServiceDiscovery(this) }
                    finishDiscovery()
                }
            }
        }
        listener = discovery
        started = false
        stopping = false
        try {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery)
            publish()
        } catch (_: RuntimeException) {
            wanted = false
            error = "Поиск недоступен. Проверьте подключение к Wi-Fi."
            finishDiscovery()
        }
    }

    private fun stopIfStarted() {
        val active = listener ?: return
        if (!started || stopping) return
        stopping = true
        try {
            manager?.stopServiceDiscovery(active)
        } catch (_: RuntimeException) {
            wanted = false
            error = "Не удалось завершить поиск. Обновите список."
            finishDiscovery()
        }
    }

    private fun finishDiscovery() {
        listener = null
        started = false
        stopping = false
        restart = false
        found.clear()
        releaseMulticast()
        if (wanted && !closed) begin() else publish()
    }

    fun select(name: String) {
        if (closed || !wanted) return
        if (resolving != null) return
        val info = found[name]
        val nsd = manager
        if (info == null || nsd == null) {
            error = "Комната больше не доступна. Обновите список."
            publish()
            return
        }
        error = null
        resolving = name
        val generation = ++resolveGeneration
        publish()
        fun complete(endpoint: RoomEndpoint?, failure: String?) {
            main.post {
                resolving = null
                if (closed) return@post
                if (generation == resolveGeneration && wanted && name in found) {
                    error = failure
                    if (endpoint != null) onResolved(endpoint)
                }
                publish()
            }
        }
        try {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(service: NsdServiceInfo, code: Int) {
                    complete(null, "Не удалось определить адрес комнаты (код ${code}).")
                }
                override fun onServiceResolved(service: NsdServiceInfo) {
                    // The initial Unity transport contract is IPv4 on the local LAN.
                    val host = if (Build.VERSION.SDK_INT >= 34)
                        service.hostAddresses.filterIsInstance<Inet4Address>().firstOrNull()
                    else service.host as? Inet4Address
                    val address = host?.hostAddress
                    if (address != null && service.port in 1..65535)
                        complete(RoomEndpoint(name, address, service.port), null)
                    else complete(null, "Комната не предоставила доступный IPv4-адрес.")
                }
            })
        } catch (_: RuntimeException) {
            complete(null, "Не удалось определить адрес комнаты.")
        }
    }
}
