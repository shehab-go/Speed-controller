package com.shehabgo.speedinternet.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import com.shehabgo.speedinternet.core.model.NetworkTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

data class PhysicalNetworkCandidate(
    val handle: Long,
    val isValidated: Boolean,
    val isNotSuspended: Boolean,
    val transport: NetworkTransport,
    val dnsServers: List<InetAddress>,
    val hasGlobalIpv6: Boolean,
    val hasIpv6Route: Boolean,
)

data class ActiveNetworkSnapshot(
    val network: Network? = null,
    val networkHandle: Long = 0L,
    val transport: NetworkTransport = NetworkTransport.NONE,
    val dnsServers: List<InetAddress> = emptyList(),
    val hasIpv6: Boolean = false,
    val isValidated: Boolean = false,
)

/**
 * Pure, JVM-testable selection policy for choosing the single winning underlying physical
 * network (handling "Mobile data always active", captive portals, suspended links, and
 * resilient TUN DNS resolution).
 */
object ActiveNetworkSelector {
    private val FALLBACK_V4_DNS_PRIMARY: InetAddress by lazy { InetAddress.getByName("1.1.1.1") }
    private val FALLBACK_V4_DNS_SECONDARY: InetAddress by lazy { InetAddress.getByName("8.8.8.8") }
    private val FALLBACK_V6_DNS_PRIMARY: InetAddress by lazy { InetAddress.getByName("2606:4700:4700::1111") }

    private fun transportPriority(transport: NetworkTransport): Int = when (transport) {
        NetworkTransport.WIFI -> 3
        NetworkTransport.CELLULAR -> 2
        NetworkTransport.OTHER -> 1
        NetworkTransport.NONE -> 0
    }

    fun selectBestCandidate(candidates: List<PhysicalNetworkCandidate>): PhysicalNetworkCandidate? {
        if (candidates.isEmpty()) return null
        return candidates.maxWithOrNull(
            compareBy<PhysicalNetworkCandidate>(
                { if (it.isValidated) 1 else 0 },
                { if (it.isNotSuspended) 1 else 0 },
                { transportPriority(it.transport) },
                { if (filterUsableDns(it.dnsServers).isNotEmpty()) 1 else 0 },
                { it.handle },
            ),
        )
    }

    fun filterUsableDns(raw: List<InetAddress>): List<InetAddress> {
        val unique = LinkedHashMap<String, InetAddress>(raw.size)
        for (addr in raw) {
            if (addr.isLoopbackAddress ||
                addr.isLinkLocalAddress ||
                addr.isAnyLocalAddress ||
                addr.isMulticastAddress
            ) {
                continue
            }
            val key = addr.hostAddress ?: continue
            unique.putIfAbsent(key, addr)
        }
        return unique.values.toList()
    }

    fun resolveTunDnsServers(
        physicalDns: List<InetAddress>,
        hasIpv6: Boolean,
    ): List<InetAddress> {
        val usable = filterUsableDns(physicalDns)
        val result = LinkedHashMap<String, InetAddress>()
        fun addAddr(addr: InetAddress) {
            val key = addr.hostAddress ?: return
            result.putIfAbsent(key, addr)
        }

        val v4Dns = usable.filterIsInstance<Inet4Address>().take(2)
        if (v4Dns.isEmpty()) {
            runCatching { addAddr(FALLBACK_V4_DNS_PRIMARY) }
            runCatching { addAddr(FALLBACK_V4_DNS_SECONDARY) }
        } else {
            v4Dns.forEach(::addAddr)
            if (v4Dns.size == 1 && v4Dns[0].isSiteLocalAddress) {
                // Resilient secondary public DNS prevents single flaky router DNS from blackholing handoffs
                runCatching { addAddr(FALLBACK_V4_DNS_PRIMARY) }
            }
        }

        if (hasIpv6) {
            val v6Dns = usable.filterIsInstance<Inet6Address>().take(2)
            if (v6Dns.isNotEmpty()) {
                v6Dns.forEach(::addAddr)
            } else if (v4Dns.isEmpty()) {
                runCatching { addAddr(FALLBACK_V6_DNS_PRIMARY) }
            }
        }

        return result.values.toList()
    }
}

class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val monitorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private data class TrackedNetwork(
        var capabilities: NetworkCapabilities? = null,
        var linkProperties: LinkProperties? = null,
    )

    val activeNetworkFlow: Flow<ActiveNetworkSnapshot> = callbackFlow {
        val lock = Any()
        val tracked = LinkedHashMap<Network, TrackedNetwork>()

        fun emitCurrentBest() {
            val snapshot = synchronized(lock) {
                val candidates = ArrayList<PhysicalNetworkCandidate>(tracked.size)
                val byHandle = HashMap<Long, Network>(tracked.size)
                for ((network, entry) in tracked) {
                    val caps = entry.capabilities ?: connectivityManager.getNetworkCapabilities(network) ?: continue
                    val props = entry.linkProperties ?: connectivityManager.getLinkProperties(network)
                    val candidate = toCandidate(network, caps, props) ?: continue
                    candidates += candidate
                    byHandle[candidate.handle] = network
                }
                val best = ActiveNetworkSelector.selectBestCandidate(candidates)
                if (best == null) {
                    ActiveNetworkSnapshot()
                } else {
                    ActiveNetworkSnapshot(
                        network = byHandle[best.handle],
                        networkHandle = best.handle,
                        transport = best.transport,
                        dnsServers = ActiveNetworkSelector.filterUsableDns(best.dnsServers),
                        hasIpv6 = best.hasGlobalIpv6 && best.hasIpv6Route,
                        isValidated = best.isValidated,
                    )
                }
            }
            trySend(snapshot)
        }

        // Seed existing physical networks immediately so initial state is accurate
        synchronized(lock) {
            @Suppress("DEPRECATION")
            for (network in connectivityManager.allNetworks) {
                val caps = connectivityManager.getNetworkCapabilities(network) ?: continue
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                tracked[network] = TrackedNetwork(
                    capabilities = caps,
                    linkProperties = connectivityManager.getLinkProperties(network),
                )
            }
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = connectivityManager.getNetworkCapabilities(network)
                val props = connectivityManager.getLinkProperties(network)
                synchronized(lock) {
                    val entry = tracked.getOrPut(network) { TrackedNetwork() }
                    if (caps != null) entry.capabilities = caps
                    if (props != null) entry.linkProperties = props
                }
                emitCurrentBest()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                synchronized(lock) {
                    val entry = tracked.getOrPut(network) { TrackedNetwork() }
                    entry.capabilities = networkCapabilities
                    if (entry.linkProperties == null) {
                        entry.linkProperties = connectivityManager.getLinkProperties(network)
                    }
                }
                emitCurrentBest()
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                synchronized(lock) {
                    val entry = tracked.getOrPut(network) { TrackedNetwork() }
                    entry.linkProperties = linkProperties
                    if (entry.capabilities == null) {
                        entry.capabilities = connectivityManager.getNetworkCapabilities(network)
                    }
                }
                emitCurrentBest()
            }

            override fun onLost(network: Network) {
                synchronized(lock) {
                    tracked.remove(network)
                }
                emitCurrentBest()
            }
        }

        val request = android.net.NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()

        emitCurrentBest()
        connectivityManager.registerNetworkCallback(request, callback)

        awaitClose {
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged { old, new ->
        old.networkHandle == new.networkHandle &&
            old.transport == new.transport &&
            old.hasIpv6 == new.hasIpv6 &&
            old.isValidated == new.isValidated &&
            old.dnsServers.map { it.hostAddress } == new.dnsServers.map { it.hostAddress }
    }.shareIn(
        scope = monitorScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        replay = 1,
    )

    val physicalTransportFlow: Flow<NetworkTransport> = activeNetworkFlow
        .map { it.transport }
        .distinctUntilChanged()

    fun currentActiveNetworkSnapshot(): ActiveNetworkSnapshot {
        @Suppress("DEPRECATION")
        val allNetworks = connectivityManager.allNetworks
        val candidates = ArrayList<PhysicalNetworkCandidate>(allNetworks.size)
        val byHandle = HashMap<Long, Network>(allNetworks.size)

        for (network in allNetworks) {
            val caps = connectivityManager.getNetworkCapabilities(network) ?: continue
            val props = connectivityManager.getLinkProperties(network)
            val candidate = toCandidate(network, caps, props) ?: continue
            candidates += candidate
            byHandle[candidate.handle] = network
        }

        val best = ActiveNetworkSelector.selectBestCandidate(candidates) ?: return ActiveNetworkSnapshot()
        return ActiveNetworkSnapshot(
            network = byHandle[best.handle],
            networkHandle = best.handle,
            transport = best.transport,
            dnsServers = ActiveNetworkSelector.filterUsableDns(best.dnsServers),
            hasIpv6 = best.hasGlobalIpv6 && best.hasIpv6Route,
            isValidated = best.isValidated,
        )
    }

    fun currentPhysicalTransport(): NetworkTransport = currentActiveNetworkSnapshot().transport

    fun physicalDnsServers(): List<InetAddress> = currentActiveNetworkSnapshot().dnsServers

    fun hasPhysicalIpv6(): Boolean = currentActiveNetworkSnapshot().hasIpv6

    private fun toCandidate(
        network: Network,
        caps: NetworkCapabilities,
        props: LinkProperties?,
    ): PhysicalNetworkCandidate? {
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return null
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return null

        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            else -> NetworkTransport.OTHER
        }
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isNotSuspended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        } else {
            true
        }
        val dnsServers = props?.dnsServers.orEmpty()
        val hasGlobalIpv6 = props?.linkAddresses?.any { linkAddr ->
            val addr = linkAddr.address
            addr is Inet6Address &&
                !addr.isLinkLocalAddress &&
                !addr.isLoopbackAddress &&
                !addr.isMulticastAddress
        } == true
        val hasIpv6Route = props?.routes?.any { route ->
            route.destination.address is Inet6Address
        } == true

        return PhysicalNetworkCandidate(
            handle = network.networkHandle,
            isValidated = isValidated,
            isNotSuspended = isNotSuspended,
            transport = transport,
            dnsServers = dnsServers,
            hasGlobalIpv6 = hasGlobalIpv6,
            hasIpv6Route = hasIpv6Route,
        )
    }
}
