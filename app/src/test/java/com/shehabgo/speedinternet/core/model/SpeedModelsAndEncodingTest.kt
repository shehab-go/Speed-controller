package com.shehabgo.speedinternet.core.model

import androidx.datastore.preferences.core.preferencesOf
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedModelsAndEncodingTest {

    @Test
    fun speedUnitConversionsRespectUnlimitedAndFloor() {
        assertEquals(0L, SpeedUnit.MB_PER_SEC.toBytesPerSec(0.0))
        assertEquals(0L, SpeedUnit.KB_PER_SEC.toBytesPerSec(-5.0))
        assertEquals(
            SpeedUnit.MIN_LIMIT_BYTES_PER_SEC,
            SpeedUnit.KB_PER_SEC.toBytesPerSec(1.0),
        )
        assertEquals(
            1_048_576L,
            SpeedUnit.MB_PER_SEC.toBytesPerSec(1.0),
        )
        assertEquals(
            1_250_000L,
            SpeedUnit.MBPS.toBytesPerSec(10.0),
        )
    }

    @Test
    fun perAppLimitsEncodingRoundTripsAndIgnoresMalformedRows() {
        val original = mapOf(
            "com.example.one" to LimitPair(512_000L, 128_000L),
            "com.example.two" to LimitPair(0L, 262_144L),
        )
        val encoded = SpeedPreferencesRepository.encodePerAppLimits(original) + setOf(
            "bad_entry_missing_pipes",
            "|100|200",
            "com.bad.numbers|abc|123",
        )

        val decoded = SpeedPreferencesRepository.decodePerAppLimits(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun formatterProducesExpectedUnitsAndDuration() {
        assertEquals("Unlimited", SpeedFormatter.formatRate(0L, SpeedUnit.MBPS, "Unlimited"))
        assertEquals("300 Kbps", SpeedFormatter.formatRate(37_500L, SpeedUnit.MBPS, "Unlimited"))
        assertEquals("1 Mbps", SpeedFormatter.formatRate(125_000L, SpeedUnit.MBPS, "Unlimited"))
        assertEquals("8 Mbps", SpeedFormatter.formatRate(1_000_000L, SpeedUnit.MBPS, "Unlimited"))
        assertEquals("02:05", SpeedFormatter.formatDuration(125_000L))
        assertEquals("01:01:05", SpeedFormatter.formatDuration(3_665_000L))
    }

    @Test
    fun mapPreferencesPreservesTwoMbpsAndLargePerAppBatches() {
        val batchLimits = (1..25).associate { idx ->
            "com.example.app$idx" to LimitPair(downloadBytesPerSec = 250_000L, uploadBytesPerSec = 125_000L)
        }
        val rawPrefs = preferencesOf(
            SpeedPreferencesRepository.Keys.PER_APP_LIMITS to
                SpeedPreferencesRepository.encodePerAppLimits(batchLimits),
        )

        val mapped = SpeedPreferencesRepository.mapPreferences(rawPrefs)
        assertEquals(25, mapped.perAppLimits.size)
        assertEquals(batchLimits, mapped.perAppLimits)
    }

    @Test
    fun mapPreferencesPreservesSingleTwoMbpsPerAppLimit() {
        val singleLimit = mapOf(
            "com.google.android.youtube" to LimitPair(downloadBytesPerSec = 250_000L, uploadBytesPerSec = 125_000L),
        )
        val rawPrefs = preferencesOf(
            SpeedPreferencesRepository.Keys.PER_APP_LIMITS to
                SpeedPreferencesRepository.encodePerAppLimits(singleLimit),
        )

        val mapped = SpeedPreferencesRepository.mapPreferences(rawPrefs)
        assertEquals(singleLimit, mapped.perAppLimits)
    }

    @Test
    fun appThrottleRuleDistinguishesUnlimitedZeroFromBlockedSentinel() {
        val unlimitedRule = AppThrottleRule(
            packageName = "com.example.unlimited",
            uid = 1001,
            displayName = "Unlimited App",
            isSystemApp = false,
            isSelected = false,
            customDownloadBytesPerSec = SpeedUnit.UNLIMITED,
            customUploadBytesPerSec = SpeedUnit.UNLIMITED,
        )
        val blockedRule = AppThrottleRule(
            packageName = "com.example.blocked",
            uid = 1002,
            displayName = "Blocked App",
            isSystemApp = false,
            isSelected = false,
            customDownloadBytesPerSec = SpeedUnit.BLOCKED,
            customUploadBytesPerSec = SpeedUnit.BLOCKED,
        )
        val defaultRule = AppThrottleRule(
            packageName = "com.example.default",
            uid = 1003,
            displayName = "Default App",
            isSystemApp = false,
            isSelected = false,
        )

        assertFalse(unlimitedRule.isBlocked)
        assertTrue(blockedRule.isBlocked)
        assertFalse(defaultRule.isBlocked)
    }

    @Test
    fun onboardingDefaultsFalseForNewUsersAndTrueForExistingDisclosureUsers() {
        val freshPrefs = SpeedPreferencesRepository.mapPreferences(preferencesOf())
        assertFalse(freshPrefs.hasCompletedOnboarding)

        val upgradedUserPrefs = SpeedPreferencesRepository.mapPreferences(
            preferencesOf(SpeedPreferencesRepository.Keys.ACCEPTED_DISCLOSURE to true),
        )
        assertTrue(upgradedUserPrefs.hasCompletedOnboarding)
    }

    @Test
    fun vpnStateHolderCapturesAndDismissesLastSessionSummary() {
        VpnStateHolder.dismissLastSessionSummary()
        VpnStateHolder.setConnected(
            connectedSinceEpochMs = System.currentTimeMillis() - 10_000L,
            transport = NetworkTransport.WIFI,
            downloadLimitBytesPerSec = 500_000L,
            uploadLimitBytesPerSec = 250_000L,
        )
        VpnStateHolder.recordStatsSample(
            downloadSpeedBytesPerSec = 100_000L,
            uploadSpeedBytesPerSec = 50_000L,
            totalDownloadedBytes = 12_000_000L,
            totalUploadedBytes = 3_000_000L,
            activeTcpSessions = 4,
            activeUdpSessions = 1,
            droppedUdpPackets = 0L,
        )
        VpnStateHolder.setDisconnected()

        val summary = VpnStateHolder.lastSessionSummary.value
        assertNotNull(summary)
        assertEquals(12_000_000L, summary!!.totalDownloadedBytes)
        assertEquals(3_000_000L, summary.totalUploadedBytes)
        assertTrue(summary.durationMs >= 9_000L)

        VpnStateHolder.dismissLastSessionSummary()
        assertNull(VpnStateHolder.lastSessionSummary.value)
    }

    @Test
    fun speedPresetsInclude25MbpsUltraTurbo() {
        val turbo = SpeedPreset.defaults.firstOrNull { it.id == "ultra_turbo" }
        assertNotNull(turbo)
        assertEquals(25L * 125_000L, turbo!!.downloadBytesPerSec)
    }
}
