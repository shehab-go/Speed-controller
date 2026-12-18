package com.shehabgo.speedinternet.core.network

import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.model.NetworkProfileRules
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StandbyNotificationPolicyTest {

    @Test
    fun shownOnlyWhenEnabledPermittedIdleAndOnboarded() {
        assertTrue(
            StandbyNotificationManager.shouldShowStandbyNotification(
                enabled = true,
                hasNotificationPermission = true,
                isVpnActiveOrTransitioning = false,
                hasCompletedOnboarding = true,
            ),
        )
        assertFalse(
            StandbyNotificationManager.shouldShowStandbyNotification(
                enabled = false,
                hasNotificationPermission = true,
                isVpnActiveOrTransitioning = false,
                hasCompletedOnboarding = true,
            ),
        )
        assertFalse(
            StandbyNotificationManager.shouldShowStandbyNotification(
                enabled = true,
                hasNotificationPermission = false,
                isVpnActiveOrTransitioning = false,
                hasCompletedOnboarding = true,
            ),
        )
        assertFalse(
            StandbyNotificationManager.shouldShowStandbyNotification(
                enabled = true,
                hasNotificationPermission = true,
                isVpnActiveOrTransitioning = true,
                hasCompletedOnboarding = true,
            ),
        )
        assertFalse(
            StandbyNotificationManager.shouldShowStandbyNotification(
                enabled = true,
                hasNotificationPermission = true,
                isVpnActiveOrTransitioning = false,
                hasCompletedOnboarding = false,
            ),
        )
    }

    @Test
    fun resolvesSavedLimitRespectingPerNetworkProfiles() {
        val active = SpeedLimitConfig(downloadBytesPerSec = 500_000L, uploadBytesPerSec = 250_000L)
        val wifi = SpeedLimitConfig(downloadBytesPerSec = 1_000_000L, uploadBytesPerSec = 500_000L)
        val cell = SpeedLimitConfig(downloadBytesPerSec = 125_000L, uploadBytesPerSec = 62_500L)

        val prefsOff = AppPreferences(
            activeLimit = active,
            networkProfiles = NetworkProfileRules(false, wifi, cell),
        )
        assertEquals(active, StandbyNotificationManager.resolveSavedLimit(prefsOff, NetworkTransport.WIFI))
        assertEquals(active, StandbyNotificationManager.resolveSavedLimit(prefsOff, NetworkTransport.CELLULAR))

        val prefsOn = prefsOff.copy(networkProfiles = NetworkProfileRules(true, wifi, cell))
        assertEquals(wifi, StandbyNotificationManager.resolveSavedLimit(prefsOn, NetworkTransport.WIFI))
        assertEquals(cell, StandbyNotificationManager.resolveSavedLimit(prefsOn, NetworkTransport.CELLULAR))
        assertEquals(active, StandbyNotificationManager.resolveSavedLimit(prefsOn, NetworkTransport.NONE))
    }
}
