package com.shehabgo.speedinternet.core.network

import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppInfo
import com.shehabgo.speedinternet.core.model.AppRuleScope
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.SmartModeIcon
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SmartModesCodec
import com.shehabgo.speedinternet.core.model.SmartModesConfig
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
            autoTriggerOnCellular = true,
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
        assertTrue(decoded.hasAnySchedule)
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
}
