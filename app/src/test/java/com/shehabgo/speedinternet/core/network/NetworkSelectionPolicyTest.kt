package com.shehabgo.speedinternet.core.network

import com.shehabgo.speedinternet.core.model.NetworkTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class NetworkSelectionPolicyTest {

    private fun ip(raw: String): InetAddress = InetAddress.getByName(raw)

    @Test
    fun validatedCellularBeatsUnvalidatedWifi() {
        val wifi = PhysicalNetworkCandidate(
            handle = 100L,
            isValidated = false,
            isNotSuspended = true,
            transport = NetworkTransport.WIFI,
            dnsServers = listOf(ip("192.168.1.1")),
            hasGlobalIpv6 = false,
            hasIpv6Route = false,
        )
        val cell = PhysicalNetworkCandidate(
            handle = 101L,
            isValidated = true,
            isNotSuspended = true,
            transport = NetworkTransport.CELLULAR,
            dnsServers = listOf(ip("8.8.8.8")),
            hasGlobalIpv6 = false,
            hasIpv6Route = false,
        )
        val best = ActiveNetworkSelector.selectBestCandidate(listOf(wifi, cell))
        assertNotNull(best)
        assertEquals(NetworkTransport.CELLULAR, best?.transport)
        assertEquals(101L, best?.handle)
    }

    @Test
    fun validatedWifiBeatsValidatedCellular() {
        val cell = PhysicalNetworkCandidate(
            handle = 200L,
            isValidated = true,
            isNotSuspended = true,
            transport = NetworkTransport.CELLULAR,
            dnsServers = listOf(ip("8.8.8.8")),
            hasGlobalIpv6 = true,
            hasIpv6Route = true,
        )
        val wifi = PhysicalNetworkCandidate(
            handle = 201L,
            isValidated = true,
            isNotSuspended = true,
            transport = NetworkTransport.WIFI,
            dnsServers = listOf(ip("192.168.0.1")),
            hasGlobalIpv6 = false,
            hasIpv6Route = false,
        )
        val best = ActiveNetworkSelector.selectBestCandidate(listOf(cell, wifi))
        assertNotNull(best)
        assertEquals(NetworkTransport.WIFI, best?.transport)
        assertEquals(201L, best?.handle)
    }

    @Test
    fun nonSuspendedNetworkBeatsSuspendedNetwork() {
        val suspendedWifi = PhysicalNetworkCandidate(
            handle = 300L,
            isValidated = true,
            isNotSuspended = false,
            transport = NetworkTransport.WIFI,
            dnsServers = listOf(ip("192.168.1.1")),
            hasGlobalIpv6 = false,
            hasIpv6Route = false,
        )
        val activeCell = PhysicalNetworkCandidate(
            handle = 301L,
            isValidated = true,
            isNotSuspended = true,
            transport = NetworkTransport.CELLULAR,
            dnsServers = listOf(ip("1.1.1.1")),
            hasGlobalIpv6 = false,
            hasIpv6Route = false,
        )
        val best = ActiveNetworkSelector.selectBestCandidate(listOf(suspendedWifi, activeCell))
        assertEquals(301L, best?.handle)
    }

    @Test
    fun networkWithUsableDnsBeatsEqualNetworkWithoutDns() {
        val noDns = PhysicalNetworkCandidate(
            handle = 400L,
            isValidated = true,
            isNotSuspended = true,
            transport = NetworkTransport.WIFI,
            dnsServers = listOf(ip("127.0.0.1"), ip("fe80::1")),
            hasGlobalIpv6 = false,
            hasIpv6Route = false,
        )
        val withDns = PhysicalNetworkCandidate(
            handle = 401L,
            isValidated = true,
            isNotSuspended = true,
            transport = NetworkTransport.WIFI,
            dnsServers = listOf(ip("8.8.8.8")),
            hasGlobalIpv6 = false,
            hasIpv6Route = false,
        )
        val best = ActiveNetworkSelector.selectBestCandidate(listOf(noDns, withDns))
        assertEquals(401L, best?.handle)
    }

    @Test
    fun emptyCandidatesReturnsNull() {
        assertNull(ActiveNetworkSelector.selectBestCandidate(emptyList()))
    }

    @Test
    fun resolveTunDnsFiltersInvalidAddresses() {
        val raw = listOf(
            ip("127.0.0.1"),
            ip("::1"),
            ip("169.254.1.1"),
            ip("fe80::1"),
            ip("224.0.0.251"),
            ip("0.0.0.0"),
            ip("9.9.9.9"),
            ip("9.9.9.9"),
        )
        val resolved = ActiveNetworkSelector.resolveTunDnsServers(raw, hasIpv6 = true).map { it.hostAddress }
        assertEquals(listOf("9.9.9.9"), resolved)
    }

    @Test
    fun singlePrivateRouterDnsGetsPublicSecondaryFallback() {
        val resolved = ActiveNetworkSelector.resolveTunDnsServers(
            physicalDns = listOf(ip("192.168.1.1")),
            hasIpv6 = false,
        ).map { it.hostAddress }
        assertEquals(listOf("192.168.1.1", "1.1.1.1"), resolved)
    }

    @Test
    fun ipv6DnsExcludedWhenHasIpv6IsFalse() {
        val resolved = ActiveNetworkSelector.resolveTunDnsServers(
            physicalDns = listOf(ip("8.8.8.8"), ip("2001:4860:4860::8888")),
            hasIpv6 = false,
        ).map { it.hostAddress }
        assertEquals(listOf("8.8.8.8"), resolved)
        assertFalse(resolved.any { it.orEmpty().contains(":") })
    }

    @Test
    fun ipv6DnsIncludedWhenHasIpv6IsTrue() {
        val resolved = ActiveNetworkSelector.resolveTunDnsServers(
            physicalDns = listOf(ip("8.8.8.8"), ip("2001:4860:4860::8888")),
            hasIpv6 = true,
        )
        assertEquals(listOf(ip("8.8.8.8"), ip("2001:4860:4860::8888")), resolved)
        assertTrue(resolved.any { it.hostAddress.orEmpty().contains(":") })
    }

    @Test
    fun emptyPhysicalDnsFallsBackToCloudflareAndGoogle() {
        val v4Only = ActiveNetworkSelector.resolveTunDnsServers(emptyList(), hasIpv6 = false)
        assertEquals(listOf(ip("1.1.1.1"), ip("8.8.8.8")), v4Only)

        val dualStack = ActiveNetworkSelector.resolveTunDnsServers(emptyList(), hasIpv6 = true)
        assertEquals(
            listOf(ip("1.1.1.1"), ip("8.8.8.8"), ip("2606:4700:4700::1111")),
            dualStack,
        )
    }
}
