package com.shehabgo.speedinternet.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerAppNetworkRulesTest {

    private val twoMbps = LimitPair(2L * SpeedUnit.BYTES_PER_MBIT, 1L * SpeedUnit.BYTES_PER_MBIT)
    private val eightMbps = LimitPair(8L * SpeedUnit.BYTES_PER_MBIT, 3L * SpeedUnit.BYTES_PER_MBIT)
    private val blocked = LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED)
    private val unlimited = LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED)

    @Test
    fun effectivePerAppLimitsRespectsTransportPrecedence() {
        val prefs = AppPreferences(
            perAppLimits = mapOf(
                "com.example.all" to twoMbps,
                "com.example.both" to twoMbps,
            ),
            perAppWifiLimits = mapOf(
                "com.example.both" to unlimited,
                "com.example.wifi" to eightMbps,
            ),
            perAppCellularLimits = mapOf(
                "com.example.both" to blocked,
                "com.example.cell" to blocked,
            ),
        )

        val wifiEffective = prefs.effectivePerAppLimits(NetworkTransport.WIFI)
        assertEquals(twoMbps, wifiEffective["com.example.all"])
        assertEquals(unlimited, wifiEffective["com.example.both"])
        assertEquals(eightMbps, wifiEffective["com.example.wifi"])
        assertNull(wifiEffective["com.example.cell"])

        val cellEffective = prefs.effectivePerAppLimits(NetworkTransport.CELLULAR)
        assertEquals(twoMbps, cellEffective["com.example.all"])
        assertEquals(blocked, cellEffective["com.example.both"])
        assertEquals(blocked, cellEffective["com.example.cell"])
        assertNull(cellEffective["com.example.wifi"])

        val otherEffective = prefs.effectivePerAppLimits(NetworkTransport.OTHER)
        assertEquals(twoMbps, otherEffective["com.example.all"])
        assertEquals(twoMbps, otherEffective["com.example.both"])
        assertNull(otherEffective["com.example.wifi"])
        assertNull(otherEffective["com.example.cell"])

        assertEquals(
            setOf("com.example.all", "com.example.both", "com.example.wifi", "com.example.cell"),
            prefs.allCustomizedAppPackages(),
        )
    }

    @Test
    fun splittingFromAllToCellularPreservesExistingLimitOnWifi() {
        val start = PerAppLimitsSnapshot(
            unified = mapOf("com.google.android.youtube" to twoMbps),
        )

        val updated = PerAppNetworkRules.applyRuleUpdate(
            snapshot = start,
            packageName = "com.google.android.youtube",
            scope = AppRuleScope.CELLULAR,
            limit = blocked,
        )

        assertTrue(updated.unified.isEmpty())
        assertEquals(twoMbps, updated.wifi["com.google.android.youtube"])
        assertEquals(blocked, updated.cellular["com.google.android.youtube"])
    }

    @Test
    fun splittingFromAllToWifiPreservesExistingLimitOnCellular() {
        val start = PerAppLimitsSnapshot(
            unified = mapOf("com.google.android.youtube" to twoMbps),
        )

        val updated = PerAppNetworkRules.applyRuleUpdate(
            snapshot = start,
            packageName = "com.google.android.youtube",
            scope = AppRuleScope.WIFI,
            limit = unlimited,
        )

        assertTrue(updated.unified.isEmpty())
        assertEquals(unlimited, updated.wifi["com.google.android.youtube"])
        assertEquals(twoMbps, updated.cellular["com.google.android.youtube"])
    }

    @Test
    fun settingAllScopeClearsSplitWifiAndCellularRules() {
        val start = PerAppLimitsSnapshot(
            wifi = mapOf("com.example.app" to unlimited),
            cellular = mapOf("com.example.app" to blocked),
        )

        val applied = PerAppNetworkRules.applyRuleUpdate(
            snapshot = start,
            packageName = "com.example.app",
            scope = AppRuleScope.ALL,
            limit = eightMbps,
        )
        assertEquals(eightMbps, applied.unified["com.example.app"])
        assertFalse("com.example.app" in applied.wifi)
        assertFalse("com.example.app" in applied.cellular)

        val cleared = PerAppNetworkRules.applyRuleUpdate(
            snapshot = start,
            packageName = "com.example.app",
            scope = AppRuleScope.ALL,
            limit = null,
        )
        assertTrue(cleared.unified.isEmpty())
        assertTrue(cleared.wifi.isEmpty())
        assertTrue(cleared.cellular.isEmpty())
    }

    @Test
    fun batchUpdateOnCellularLeavesWifiRulesUntouched() {
        val start = PerAppLimitsSnapshot(
            unified = mapOf("com.example.a" to twoMbps),
            wifi = mapOf("com.example.b" to unlimited),
            cellular = mapOf("com.example.b" to eightMbps),
        )

        val updated = PerAppNetworkRules.applyBatchUpdate(
            snapshot = start,
            updates = mapOf(
                "com.example.a" to blocked,
                "com.example.b" to blocked,
                "com.example.c" to blocked,
            ),
            scope = AppRuleScope.CELLULAR,
        )

        assertTrue(updated.unified.isEmpty())
        assertEquals(twoMbps, updated.wifi["com.example.a"])
        assertEquals(unlimited, updated.wifi["com.example.b"])
        assertNull(updated.wifi["com.example.c"])
        assertEquals(blocked, updated.cellular["com.example.a"])
        assertEquals(blocked, updated.cellular["com.example.b"])
        assertEquals(blocked, updated.cellular["com.example.c"])
    }
}
