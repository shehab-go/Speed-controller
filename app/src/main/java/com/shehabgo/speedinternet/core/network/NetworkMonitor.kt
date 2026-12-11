package com.shehabgo.speedinternet.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.shehabgo.speedinternet.core.model.NetworkTransport
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.net.InetAddress

class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    val physicalTransportFlow: Flow<NetworkTransport> = callbackFlow {
        val activeNetworks = LinkedHashSet<Network>()

        fun computeTransport(): NetworkTransport {
            var hasCellular = false
            var hasOther = false
            for (network in activeNetworks) {
                val caps = connectivityManager.getNetworkCapabilities(network) ?: continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> return NetworkTransport.WIFI
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> hasCellular = true
                    else -> hasOther = true
                }
            }
            return when {
                hasCellular -> NetworkTransport.CELLULAR
                hasOther -> NetworkTransport.OTHER
                else -> NetworkTransport.NONE
            }
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                activeNetworks.add(network)
                trySend(computeTransport())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                activeNetworks.add(network)
                trySend(computeTransport())
            }

            override fun onLost(network: Network) {
                activeNetworks.remove(network)
                trySend(computeTransport())
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()

        trySend(currentPhysicalTransport())
        connectivityManager.registerNetworkCallback(request, callback)

        awaitClose {
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()

    fun currentPhysicalTransport(): NetworkTransport {
        @Suppress("DEPRECATION")
        val allNetworks = connectivityManager.allNetworks
        var hasCellular = false
        var hasOther = false

        for (network in allNetworks) {
            val caps = connectivityManager.getNetworkCapabilities(network) ?: continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> return NetworkTransport.WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> hasCellular = true
                else -> hasOther = true
            }
        }
        return when {
            hasCellular -> NetworkTransport.CELLULAR
            hasOther -> NetworkTransport.OTHER
            else -> NetworkTransport.NONE
        }
    }

    fun physicalDnsServers(): List<InetAddress> {
        @Suppress("DEPRECATION")
        val allNetworks = connectivityManager.allNetworks
        for (network in allNetworks) {
            val caps = connectivityManager.getNetworkCapabilities(network) ?: continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            val props: LinkProperties = connectivityManager.getLinkProperties(network) ?: continue
            if (props.dnsServers.isNotEmpty()) {
                return props.dnsServers
            }
        }
        return emptyList()
    }

    fun hasPhysicalIpv6(): Boolean {
        @Suppress("DEPRECATION")
        val allNetworks = connectivityManager.allNetworks
        for (network in allNetworks) {
            val caps = connectivityManager.getNetworkCapabilities(network) ?: continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            val props: LinkProperties = connectivityManager.getLinkProperties(network) ?: continue
            val hasGlobalV6 = props.linkAddresses.any { linkAddr ->
                val addr = linkAddr.address
                addr is java.net.Inet6Address &&
                    !addr.isLinkLocalAddress &&
                    !addr.isLoopbackAddress &&
                    !addr.isMulticastAddress
            }
            val hasV6Route = props.routes.any { route ->
                route.destination.address is java.net.Inet6Address
            }
            if (hasGlobalV6 && hasV6Route) {
                return true
            }
        }
        return false
    }
}
