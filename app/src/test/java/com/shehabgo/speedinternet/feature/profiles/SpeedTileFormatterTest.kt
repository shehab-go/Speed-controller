package com.shehabgo.speedinternet.feature.profiles

import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.model.NetworkProfileRules
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.VpnConnectionState
import com.shehabgo.speedinternet.core.model.VpnErrorType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTileFormatterTest {

    private val labels = TileDisplayLabels(
        title = "Speed Limit",
        unlimited = "Unlimited",
        blocked = "Cut",
        blockedActive = "Cut (0)",
        connecting = "Starting…",
        disconnecting = "Stopping…",
        idleWithLimit = { rate -> "Off · $rate" },
    )

    @Test
    fun connectedWithNumericCapShowsRate() {
        val state = VpnConnectionState.Connected(
            connectedSinceEpochMs = 1_000L,
            networkTransport = NetworkTransport.WIFI,
            activeDownloadLimitBytesPerSec = 500_000L, // 4 Mbps
            activeUploadLimitBytesPerSec = 250_000L,
        )
        val display = resolveTileDisplayState(state, AppPreferences(), NetworkTransport.WIFI, labels)
        assertTrue(display.isActive)
        assertFalse(display.isUnavailable)
        assertEquals("4 Mbps", display.subtitle)
    }

    @Test
    fun connectedWithBlockedZeroShowsCutLabel() {
        val state = VpnConnectionState.Connected(
            connectedSinceEpochMs = 1_000L,
            networkTransport = NetworkTransport.WIFI,
            activeDownloadLimitBytesPerSec = SpeedUnit.BLOCKED,
            activeUploadLimitBytesPerSec = SpeedUnit.BLOCKED,
        )
        val display = resolveTileDisplayState(state, AppPreferences(), NetworkTransport.WIFI, labels)
        assertTrue(display.isActive)
        assertEquals("Cut (0)", display.subtitle)
    }

    @Test
    fun connectedWithUnlimitedShowsUnlimited() {
        val state = VpnConnectionState.Connected(
            connectedSinceEpochMs = 1_000L,
            networkTransport = NetworkTransport.WIFI,
            activeDownloadLimitBytesPerSec = SpeedUnit.UNLIMITED,
            activeUploadLimitBytesPerSec = SpeedUnit.UNLIMITED,
        )
        val display = resolveTileDisplayState(state, AppPreferences(), NetworkTransport.WIFI, labels)
        assertTrue(display.isActive)
        assertEquals("Unlimited", display.subtitle)
    }

    @Test
    fun disconnectedShowsSavedLimitOrNetworkProfile() {
        val prefs = AppPreferences(
            activeLimit = SpeedLimitConfig(125_000L, 62_500L), // 1 Mbps
            networkProfiles = NetworkProfileRules(
                usePerNetworkProfiles = true,
                wifiLimit = SpeedLimitConfig(1_000_000L, 500_000L), // 8 Mbps
                cellularLimit = SpeedLimitConfig(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED),
            ),
        )
        val wifiIdle = resolveTileDisplayState(VpnConnectionState.Disconnected, prefs, NetworkTransport.WIFI, labels)
        assertFalse(wifiIdle.isActive)
        assertEquals("Off · \u20668 Mbps\u2069", wifiIdle.subtitle)

        val cellIdle = resolveTileDisplayState(
            VpnConnectionState.Error(VpnErrorType.TUN_ESTABLISH_FAILED),
            prefs,
            NetworkTransport.CELLULAR,
            labels,
        )
        assertFalse(cellIdle.isActive)
        assertEquals("Off · Cut", cellIdle.subtitle)
    }

    @Test
    fun transitioningStatesAreUnavailableWithShortLabels() {
        val connecting = resolveTileDisplayState(VpnConnectionState.Connecting, AppPreferences(), NetworkTransport.WIFI, labels)
        assertTrue(connecting.isUnavailable)
        assertEquals("Starting…", connecting.subtitle)

        val disconnecting = resolveTileDisplayState(VpnConnectionState.Disconnecting, AppPreferences(), NetworkTransport.WIFI, labels)
        assertTrue(disconnecting.isUnavailable)
        assertEquals("Stopping…", disconnecting.subtitle)
    }
}
