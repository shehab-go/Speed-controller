package com.shehabgo.speedinternet.core.network

import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.model.AppRuleScope
import com.shehabgo.speedinternet.core.model.NetworkProfileRules
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SmartModesConfig
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartModeLockPolicyTest {

    private val wifiLimit = SpeedLimitConfig(
        downloadBytesPerSec = 8L * SpeedUnit.BYTES_PER_MBIT,
        uploadBytesPerSec = 3L * SpeedUnit.BYTES_PER_MBIT,
        presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
    )
    private val cellularLimit = SpeedLimitConfig(
        downloadBytesPerSec = 2L * SpeedUnit.BYTES_PER_MBIT,
        uploadBytesPerSec = 1L * SpeedUnit.BYTES_PER_MBIT,
        presetId = "social_lite",
    )
    private val modeLimit300k = SpeedLimitConfig(
        downloadBytesPerSec = 300L * 125L,
        uploadBytesPerSec = 150L * 125L,
        presetId = "ultra_saver_300k",
    )

    @Test
    fun modeLockActiveOnlyWhenBuiltInOrCustomModeSelected() {
        val autoPrefs = AppPreferences()
        assertFalse(SmartModePolicy.isModeLockActive(autoPrefs))

        val builtInPrefs = autoPrefs.copy(
            activeSmartModeId = SmartScenario.DATA_SAVER.name,
            activeSmartScenario = SmartScenario.DATA_SAVER,
        )
        assertTrue(SmartModePolicy.isModeLockActive(builtInPrefs))

        val customPrefs = autoPrefs.copy(
            activeSmartModeId = "custom_focus",
            activeSmartScenario = null,
        )
        assertTrue(SmartModePolicy.isModeLockActive(customPrefs))
    }

    @Test
    fun activeSmartModeOverridesPerNetworkProfilesOnMatchingScope() {
        val prefs = AppPreferences(
            activeLimit = modeLimit300k,
            activeSmartModeId = SmartScenario.NIGHT_SLEEP.name,
            activeSmartScenario = SmartScenario.NIGHT_SLEEP,
            networkProfiles = NetworkProfileRules(
                usePerNetworkProfiles = true,
                wifiLimit = wifiLimit,
                cellularLimit = cellularLimit,
            ),
        )
        assertEquals(modeLimit300k, SmartModePolicy.resolveBaseGlobalLimit(prefs, NetworkTransport.WIFI))
        assertEquals(modeLimit300k, SmartModePolicy.resolveBaseGlobalLimit(prefs, NetworkTransport.CELLULAR))
    }

    @Test
    fun scopedCellularModeLocksCellularAndFallsBackOnWifi() {
        val cellularMode = SmartModeProfile(
            id = "custom_cell_only",
            builtInScenario = null,
            customName = "Road Saver",
            globalLimit = modeLimit300k,
            networkScope = AppRuleScope.CELLULAR,
            isCustomized = true,
        )
        val prefs = AppPreferences(
            activeLimit = modeLimit300k,
            activeSmartModeId = cellularMode.id,
            activeSmartScenario = null,
            smartModesConfig = SmartModesConfig(customModes = listOf(cellularMode)),
            networkProfiles = NetworkProfileRules(
                usePerNetworkProfiles = true,
                wifiLimit = wifiLimit,
                cellularLimit = cellularLimit,
            ),
        )
        assertEquals(modeLimit300k, SmartModePolicy.resolveBaseGlobalLimit(prefs, NetworkTransport.CELLULAR))
        assertEquals(wifiLimit, SmartModePolicy.resolveBaseGlobalLimit(prefs, NetworkTransport.WIFI))
    }

    @Test
    fun dataBudgetGuardStillCapsActiveSmartMode() {
        val saver4m = SpeedLimitConfig(
            downloadBytesPerSec = 4L * SpeedUnit.BYTES_PER_MBIT,
            uploadBytesPerSec = 2L * SpeedUnit.BYTES_PER_MBIT,
            presetId = "data_saver",
        )
        val status = DataBudgetPolicy.evaluate(
            budgetMb = 500,
            usedBytes = 500L * 1024L * 1024L,
            transport = NetworkTransport.CELLULAR,
        )
        val capped = DataBudgetPolicy.applyStepdown(saver4m, status)
        assertEquals(DataBudgetPolicy.EXCEEDED_CAP_DL_BPS, capped.downloadBytesPerSec)
    }

    @Test
    fun autoModeUsesPerNetworkProfilesWhenEnabled() {
        val prefs = AppPreferences(
            activeLimit = modeLimit300k,
            activeSmartModeId = null,
            activeSmartScenario = null,
            networkProfiles = NetworkProfileRules(
                usePerNetworkProfiles = true,
                wifiLimit = wifiLimit,
                cellularLimit = cellularLimit,
            ),
        )
        assertEquals(wifiLimit, SmartModePolicy.resolveBaseGlobalLimit(prefs, NetworkTransport.WIFI))
        assertEquals(cellularLimit, SmartModePolicy.resolveBaseGlobalLimit(prefs, NetworkTransport.CELLULAR))
        assertEquals(wifiLimit, StandbyNotificationManager.resolveSavedLimit(prefs, NetworkTransport.WIFI))
        assertEquals(cellularLimit, StandbyNotificationManager.resolveSavedLimit(prefs, NetworkTransport.CELLULAR))
    }

    @Test
    fun standbyNotificationFollowsLockedSmartModeSpeed() {
        val prefs = AppPreferences(
            activeLimit = modeLimit300k,
            activeSmartModeId = SmartScenario.GAMING_PING.name,
            activeSmartScenario = SmartScenario.GAMING_PING,
            networkProfiles = NetworkProfileRules(
                usePerNetworkProfiles = true,
                wifiLimit = wifiLimit,
                cellularLimit = cellularLimit,
            ),
        )
        assertEquals(modeLimit300k, StandbyNotificationManager.resolveSavedLimit(prefs, NetworkTransport.WIFI))
        assertEquals(modeLimit300k, StandbyNotificationManager.resolveSavedLimit(prefs, NetworkTransport.CELLULAR))
    }
}
