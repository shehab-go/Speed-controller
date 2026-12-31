package com.shehabgo.speedinternet.core.network

import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppInfo
import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.model.AppRuleScope
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.NetworkProfileRules
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SmartModeIcon
import com.shehabgo.speedinternet.core.model.SmartModeNetworkTrigger
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SmartModesCodec
import com.shehabgo.speedinternet.core.model.SmartModesConfig
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.feature.smartmodes.SmartModeConfigUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SmartModeProfilesTest {

    @Test
    fun codecRoundTripPreservesBuiltInAndUnicodeCustomModes() {
        val builtInOverride = SmartScenarioEngine.defaultProfileFor(SmartScenario.NIGHT_SLEEP).copy(
            globalLimit = SpeedLimitConfig(
                downloadBytesPerSec = SpeedUnit.BLOCKED,
                uploadBytesPerSec = SpeedUnit.BLOCKED,
                presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
            ),
            defaultAppLimit = LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED),
            appOverrides = mapOf(
                "com.google.android.youtube" to LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED),
                "org.telegram.messenger" to LimitPair(125_000L, 62_500L),
            ),
            useCustomApps = true,
            networkScope = AppRuleScope.CELLULAR,
            enableVideoSaver = false,
            scheduleEnabled = true,
            scheduleStartMinute = 23 * 60 + 30,
            scheduleEndMinute = 6 * 60 + 15,
            isCustomized = true,
        )

        val customMode = SmartModeProfile(
            id = "custom_work_1",
            builtInScenario = null,
            customName = "العمل | Work",
            icon = SmartModeIcon.SPEED,
            globalLimit = SpeedLimitConfig(
                downloadBytesPerSec = 500_000L,
                uploadBytesPerSec = 250_000L,
                presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
            ),
            defaultAppLimit = LimitPair(250_000L, 125_000L),
            appOverrides = mapOf("com.slack" to LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED)),
            useCustomApps = true,
            networkScope = AppRuleScope.WIFI,
            enableVideoSaver = true,
            networkTrigger = SmartModeNetworkTrigger.CELLULAR,
            lockManualControls = false,
            isCustomized = true,
        )

        val original = SmartModesConfig(
            builtInOverrides = mapOf(SmartScenario.NIGHT_SLEEP to builtInOverride),
            customModes = listOf(customMode),
        )

        val encoded = SmartModesCodec.encode(original)
        val decoded = SmartModesCodec.decode(encoded)

        assertEquals(2, decoded.customizedCount)
        assertEquals(builtInOverride, decoded.builtInOverrides[SmartScenario.NIGHT_SLEEP])
        assertEquals(1, decoded.customModes.size)
        assertEquals(customMode, decoded.customModes.first())
        assertEquals("custom_work_1", decoded.cellularTriggerMode()?.id)
        assertFalse(decoded.customModes.first().lockManualControls)
        assertTrue(decoded.hasAnySchedule)
    }

    @Test
    fun codecSupportsWifiTriggerAndLegacy18FieldBackwardCompatibility() {
        val wifiMode = SmartModeProfile(
            id = "custom_home_wifi",
            customName = "Home Wi-Fi",
            networkScope = AppRuleScope.WIFI,
            networkTrigger = SmartModeNetworkTrigger.WIFI,
            lockManualControls = true,
            isCustomized = true,
        )
        val decodedWifi = SmartModesCodec.decode(SmartModesCodec.encode(SmartModesConfig(customModes = listOf(wifiMode))))
        assertEquals("custom_home_wifi", decodedWifi.wifiTriggerMode()?.id)
        assertEquals("custom_home_wifi", decodedWifi.triggerModeFor(NetworkTransport.WIFI)?.id)
        assertTrue(decodedWifi.wifiTriggerMode()?.autoTriggerOnWifi == true)

        // Legacy 18-field record with autoTriggerOnCellular="1" and no lockManualControls field
        val legacyRecord = "custom_legacy||Legacy|star|1000000|500000|custom|500000|250000|1|CELLULAR|1|0|0|420|1|1|"
        val decodedLegacy = SmartModesCodec.decode(setOf(legacyRecord))
        val legacy = decodedLegacy.customModes.first()
        assertEquals(SmartModeNetworkTrigger.CELLULAR, legacy.networkTrigger)
        assertTrue(legacy.autoTriggerOnCellular)
        assertTrue(legacy.lockManualControls)
    }

    @Test
    fun buildPlanHonorsCustomGlobalLimitOverridesScopeAndVideoSaver() {
        val apps = listOf(
            AppInfo("com.game", 101, "Game", false),
            AppInfo("com.chat", 102, "Chat", false),
        )
        val profile = SmartModeProfile(
            id = "custom_stream",
            customName = "Stream",
            icon = SmartModeIcon.WIFI,
            globalLimit = SpeedLimitConfig(
                downloadBytesPerSec = 1_000_000L,
                uploadBytesPerSec = 500_000L,
                presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
            ),
            defaultAppLimit = LimitPair(250_000L, 125_000L),
            appOverrides = mapOf(
                "com.game" to LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED),
                "com.chat" to LimitPair(125_000L, 62_500L),
            ),
            useCustomApps = true,
            networkScope = AppRuleScope.CELLULAR,
            enableVideoSaver = false,
            isCustomized = true,
        )

        val plan = SmartScenarioEngine.buildPlan(profile, apps) { AppCategory.TOOLS }

        assertEquals("custom_stream", plan.modeId)
        assertEquals(AppRuleScope.CELLULAR, plan.networkScope)
        assertFalse(plan.enableVideoSaver)
        assertEquals(1_000_000L, plan.activeLimit.downloadBytesPerSec)
        assertEquals(SpeedUnit.UNLIMITED, plan.perAppUpdates["com.game"]?.downloadBytesPerSec)
        assertEquals(125_000L, plan.perAppUpdates["com.chat"]?.downloadBytesPerSec)
    }

    @Test
    fun scheduleWindowHandlesSameDayOvernightAndEqualEndpoints() {
        // Same-day 09:00..17:00
        assertTrue(SmartScenarioEngine.isTimeWithinSchedule(9 * 60, 9 * 60, 17 * 60))
        assertTrue(SmartScenarioEngine.isTimeWithinSchedule(16 * 60 + 59, 9 * 60, 17 * 60))
        assertFalse(SmartScenarioEngine.isTimeWithinSchedule(17 * 60, 9 * 60, 17 * 60))
        assertFalse(SmartScenarioEngine.isTimeWithinSchedule(8 * 60 + 59, 9 * 60, 17 * 60))

        // Overnight 23:00..07:00
        assertTrue(SmartScenarioEngine.isTimeWithinSchedule(23 * 60 + 10, 23 * 60, 7 * 60))
        assertTrue(SmartScenarioEngine.isTimeWithinSchedule(0, 23 * 60, 7 * 60))
        assertTrue(SmartScenarioEngine.isTimeWithinSchedule(6 * 60 + 59, 23 * 60, 7 * 60))
        assertFalse(SmartScenarioEngine.isTimeWithinSchedule(7 * 60, 23 * 60, 7 * 60))
        assertFalse(SmartScenarioEngine.isTimeWithinSchedule(12 * 60, 23 * 60, 7 * 60))

        // Degenerate window
        assertFalse(SmartScenarioEngine.isTimeWithinSchedule(10 * 60, 10 * 60, 10 * 60))
    }

    @Test
    fun nextTransitionEpochAlwaysMovesForwardToNextDayWhenPassed() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 20, 10, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val laterToday = SmartScenarioEngine.computeNextTransitionEpochMs(now, 11 * 60, tz)
        val laterCal = Calendar.getInstance(tz).apply { timeInMillis = laterToday }
        assertEquals(20, laterCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(11, laterCal.get(Calendar.HOUR_OF_DAY))

        val tomorrow = SmartScenarioEngine.computeNextTransitionEpochMs(now, 9 * 60, tz)
        val tomorrowCal = Calendar.getInstance(tz).apply { timeInMillis = tomorrow }
        assertEquals(21, tomorrowCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, tomorrowCal.get(Calendar.HOUR_OF_DAY))

        assertEquals("07:05", SmartScenarioEngine.formatMinuteOfDay(7 * 60 + 5))
        assertNotNull(SmartModesConfig().findById(SmartScenario.DATA_SAVER.name))
    }

    @Test
    fun configUpdaterAppendsNewCustomModeAndUpdatesInPlace() {
        val base = SmartModesConfig()
        val first = SmartModeProfile(
            id = "custom_1",
            customName = "  Work  ",
            icon = SmartModeIcon.SPEED,
            isCustomized = true,
        )
        val afterAdd = SmartModeConfigUpdater.upsertMode(base, first)
        assertEquals(1, afterAdd.customModes.size)
        assertEquals("Work", afterAdd.customModes.first().customName)
        assertTrue(afterAdd.builtInOverrides.isEmpty())

        val second = SmartModeProfile(id = "custom_2", customName = "Study", isCustomized = true)
        val withTwo = SmartModeConfigUpdater.upsertMode(afterAdd, second)
        val updatedFirst = withTwo.customModes[0].copy(customName = "Office")
        val afterEdit = SmartModeConfigUpdater.upsertMode(withTwo, updatedFirst)
        assertEquals(listOf("custom_1", "custom_2"), afterEdit.customModes.map { it.id })
        assertEquals("Office", afterEdit.customModes[0].customName)
    }

    @Test
    fun configUpdaterResolvesNetworkTriggerConflictsAndResetsBuiltIns() {
        val saverOverride = SmartScenarioEngine.defaultProfileFor(SmartScenario.DATA_SAVER).copy(
            networkTrigger = SmartModeNetworkTrigger.CELLULAR,
            networkScope = AppRuleScope.CELLULAR,
            isCustomized = true,
        )
        val existingCustom = SmartModeProfile(
            id = "custom_wifi",
            customName = "Home",
            networkTrigger = SmartModeNetworkTrigger.WIFI,
            networkScope = AppRuleScope.WIFI,
            isCustomized = true,
        )
        val base = SmartModesConfig(
            builtInOverrides = mapOf(SmartScenario.DATA_SAVER to saverOverride),
            customModes = listOf(existingCustom),
        )

        // New custom mode claims CELLULAR trigger -> clears DATA_SAVER's CELLULAR trigger, leaves WIFI alone
        val newCellular = SmartModeProfile(
            id = "custom_travel",
            customName = "Travel",
            networkTrigger = SmartModeNetworkTrigger.CELLULAR,
            networkScope = AppRuleScope.CELLULAR,
            isCustomized = true,
        )
        val afterClaim = SmartModeConfigUpdater.upsertMode(base, newCellular)
        assertEquals(SmartModeNetworkTrigger.NONE, afterClaim.builtInOverrides[SmartScenario.DATA_SAVER]?.networkTrigger)
        assertEquals(SmartModeNetworkTrigger.WIFI, afterClaim.customModes.first { it.id == "custom_wifi" }.networkTrigger)
        assertEquals(SmartModeNetworkTrigger.CELLULAR, afterClaim.customModes.first { it.id == "custom_travel" }.networkTrigger)

        // Resetting a built-in mode removes its override
        val resetSaver = SmartScenarioEngine.defaultProfileFor(SmartScenario.DATA_SAVER)
        val afterReset = SmartModeConfigUpdater.upsertMode(afterClaim, resetSaver)
        assertNull(afterReset.builtInOverrides[SmartScenario.DATA_SAVER])
    }

    @Test
    fun resolveAutoModeForTransportRespectsToggleAndPerNetworkSelection() {
        val customWifi = SmartModeProfile(id = "custom_wifi", customName = "Home", isCustomized = true)
        val customCell = SmartModeProfile(id = "custom_cell", customName = "Road", isCustomized = true)
        val config = SmartModesConfig(customModes = listOf(customWifi, customCell))

        val disabledPrefs = AppPreferences(
            smartModesConfig = config,
            networkProfiles = NetworkProfileRules(
                usePerNetworkProfiles = false,
                wifiAutoModeId = "custom_wifi",
                cellularAutoModeId = "custom_cell",
            ),
        )
        assertNull(disabledPrefs.resolveAutoModeForTransport(NetworkTransport.WIFI))
        assertNull(disabledPrefs.resolveAutoModeForTransport(NetworkTransport.CELLULAR))

        val enabledPrefs = disabledPrefs.copy(
            networkProfiles = disabledPrefs.networkProfiles.copy(usePerNetworkProfiles = true),
        )
        assertEquals("custom_wifi", enabledPrefs.resolveAutoModeForTransport(NetworkTransport.WIFI)?.id)
        assertEquals("custom_cell", enabledPrefs.resolveAutoModeForTransport(NetworkTransport.CELLULAR)?.id)
        assertNull(enabledPrefs.resolveAutoModeForTransport(NetworkTransport.NONE))

        // Deleted / unknown mode ID falls back safely to null
        val stalePrefs = enabledPrefs.copy(
            networkProfiles = enabledPrefs.networkProfiles.copy(wifiAutoModeId = "missing_id"),
        )
        assertNull(stalePrefs.resolveAutoModeForTransport(NetworkTransport.WIFI))
    }

    @Test
    fun ensureCompatibleScopeExpandsConflictingSingleNetworkScopeToAll() {
        val wifiOnly = SmartModeProfile(
            id = "custom_w",
            customName = "WiFi Only",
            networkScope = AppRuleScope.WIFI,
            isCustomized = true,
        )
        assertEquals(
            AppRuleScope.WIFI,
            SmartModeConfigUpdater.ensureCompatibleScope(wifiOnly, NetworkTransport.WIFI).networkScope,
        )
        assertEquals(
            AppRuleScope.ALL,
            SmartModeConfigUpdater.ensureCompatibleScope(wifiOnly, NetworkTransport.CELLULAR).networkScope,
        )

        val cellOnly = SmartModeProfile(
            id = "custom_c",
            customName = "Cell Only",
            networkScope = AppRuleScope.CELLULAR,
            isCustomized = true,
        )
        assertEquals(
            AppRuleScope.CELLULAR,
            SmartModeConfigUpdater.ensureCompatibleScope(cellOnly, NetworkTransport.CELLULAR).networkScope,
        )
        assertEquals(
            AppRuleScope.ALL,
            SmartModeConfigUpdater.ensureCompatibleScope(cellOnly, NetworkTransport.WIFI).networkScope,
        )
    }
}
