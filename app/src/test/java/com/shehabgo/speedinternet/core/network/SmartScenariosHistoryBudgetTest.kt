package com.shehabgo.speedinternet.core.network

import com.shehabgo.speedinternet.core.data.DailyUsageAnalyzer
import com.shehabgo.speedinternet.core.data.DailyUsageHistory
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppInfo
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartScenariosHistoryBudgetTest {

    private val mb = 1024L * 1024L

    @Test
    fun gamingScenarioKeepsGamesUnlimitedAndThrottlesBackground() {
        val apps = listOf(
            AppInfo("com.pubg.game", 1, "PUBG", isSystemApp = false),
            AppInfo("com.google.android.youtube", 2, "YouTube", isSystemApp = false),
        )
        val plan = SmartScenarioEngine.buildPlan(
            scenario = SmartScenario.GAMING_PING,
            installedApps = apps,
            categorize = { if (it.packageName.contains("game")) AppCategory.GAMES else AppCategory.MEDIA },
        )
        assertEquals(300L * 125L, plan.activeLimit.downloadBytesPerSec)
        assertEquals(SpeedUnit.UNLIMITED, plan.perAppUpdates["com.pubg.game"]?.downloadBytesPerSec)
        assertNull(plan.perAppUpdates["com.google.android.youtube"])
    }

    @Test
    fun nightSleepBlocksMediaAndThrottlesGlobal() {
        val apps = listOf(
            AppInfo("com.video.app", 1, "Video", isSystemApp = false),
            AppInfo("com.whatsapp", 2, "WhatsApp", isSystemApp = false),
        )
        val plan = SmartScenarioEngine.buildPlan(
            scenario = SmartScenario.NIGHT_SLEEP,
            installedApps = apps,
            categorize = { if (it.packageName.contains("video")) AppCategory.MEDIA else AppCategory.SOCIAL },
        )
        assertEquals(SpeedUnit.BLOCKED, plan.perAppUpdates["com.video.app"]?.downloadBytesPerSec)
        assertEquals(1L * SpeedUnit.BYTES_PER_MBIT, plan.perAppUpdates["com.whatsapp"]?.downloadBytesPerSec)
    }

    @Test
    fun customScenarioPackagesOverrideAutomaticCategoryDiscovery() {
        val apps = listOf(
            AppInfo("com.pubg.game", 1, "PUBG", isSystemApp = false),
            AppInfo("com.discord", 2, "Discord", isSystemApp = false),
        )
        val plan = SmartScenarioEngine.buildPlan(
            scenario = SmartScenario.GAMING_PING,
            installedApps = apps,
            categorize = { if (it.packageName.contains("game")) AppCategory.GAMES else AppCategory.SOCIAL },
            customPackages = setOf("com.pubg.game", "com.discord"),
        )
        assertEquals(SpeedUnit.UNLIMITED, plan.perAppUpdates["com.pubg.game"]?.downloadBytesPerSec)
        assertEquals(SpeedUnit.UNLIMITED, plan.perAppUpdates["com.discord"]?.downloadBytesPerSec)

        // Explicit empty custom set applies no per-app overrides
        val emptyCustomPlan = SmartScenarioEngine.buildPlan(
            scenario = SmartScenario.NIGHT_SLEEP,
            installedApps = apps,
            categorize = { AppCategory.MEDIA },
            customPackages = emptySet(),
        )
        assertTrue(emptyCustomPlan.perAppUpdates.isEmpty())
    }

    @Test
    fun dailyUsageHistoryEncodesPrunesAndDetectsAnomalies() {
        val history = DailyUsageHistory(
            appBytesByDay = mapOf(
                "20261216" to mapOf("com.video.app" to 10 * mb),
                "20261217" to mapOf("com.video.app" to 10 * mb),
                "20261218" to mapOf("com.video.app" to 30 * mb),
            ),
        )
        val encoded = DailyUsageAnalyzer.encodeAppHistory(history.appBytesByDay)
        val decoded = DailyUsageAnalyzer.decodeAppHistory(encoded)
        assertEquals(30 * mb, decoded["20261218"]?.get("com.video.app"))

        val anomaly = DailyUsageAnalyzer.detectAnomaly(
            history = history,
            todayKey = "20261218",
            liveSessionBytesByPackage = emptyMap(),
            descriptorsByPackage = mapOf(
                "com.video.app" to SmartAppDescriptor("com.video.app", "VideoApp", AppCategory.MEDIA),
            ),
            perAppLimits = emptyMap(),
            dismissedIds = emptySet(),
        )
        assertNotNull(anomaly)
        assertEquals(3, anomaly?.multiplierRounded)
        assertEquals(2f, anomaly?.suggestedCapMbps)
    }

    @Test
    fun dataBudgetPolicyStepsDownAt80And100Percent() {
        val normal = DataBudgetPolicy.evaluate(budgetMb = 500, usedBytes = 200 * mb, currentBytesPerSec = 500_000L)
        assertEquals(DataBudgetStage.NORMAL, normal.stage)
        assertNotNull(normal.estimatedMinutesLeft)

        val warn = DataBudgetPolicy.evaluate(budgetMb = 500, usedBytes = 410 * mb)
        assertEquals(DataBudgetStage.WARNING_80, warn.stage)
        val unlimited = SpeedLimitConfig(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED)
        assertEquals(DataBudgetPolicy.WARNING_CAP_DL_BPS, DataBudgetPolicy.applyStepdown(unlimited, warn).downloadBytesPerSec)

        val exceeded = DataBudgetPolicy.evaluate(budgetMb = 500, usedBytes = 520 * mb)
        assertEquals(DataBudgetStage.EXCEEDED_100, exceeded.stage)
        assertEquals(DataBudgetPolicy.EXCEEDED_CAP_DL_BPS, DataBudgetPolicy.applyStepdown(unlimited, exceeded).downloadBytesPerSec)

        // Never unblocks a user's explicit 0 (Cut)
        val blocked = SpeedLimitConfig(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED)
        assertTrue(DataBudgetPolicy.applyStepdown(blocked, exceeded).isBlocked)

        // Wi-Fi transport budget preserves transport identity independently of Cellular
        val wifiStatus = DataBudgetPolicy.evaluate(
            budgetMb = 2048,
            usedBytes = 1024L * 1024L * 1024L,
            transport = com.shehabgo.speedinternet.core.model.NetworkTransport.WIFI,
        )
        assertEquals(com.shehabgo.speedinternet.core.model.NetworkTransport.WIFI, wifiStatus.transport)
        assertEquals(DataBudgetStage.NORMAL, wifiStatus.stage)
        assertEquals(50, wifiStatus.percentUsed)
    }

    @Test
    fun computeWeeklyTopAppsStrictlyFiltersLastSevenDays() {
        val history = DailyUsageHistory(
            appBytesByDay = mapOf(
                "20261201" to mapOf("com.old.app" to 50 * mb, "com.mixed.app" to 40 * mb),
                "20261211" to mapOf("com.boundary.out" to 30 * mb),
                "20261212" to mapOf("com.boundary.in" to 12 * mb),
                "20261218" to mapOf("com.mixed.app" to 10 * mb),
            ),
        )
        val weekly = DailyUsageAnalyzer.computeWeeklyTopApps(
            history = history,
            todayKey = "20261218",
            liveSessionBytesByPackage = emptyMap(),
        ).associate { it.packageName to it.totalBytes }

        assertNull(weekly["com.old.app"])
        assertNull(weekly["com.boundary.out"])
        assertEquals(12 * mb, weekly["com.boundary.in"])
        assertEquals(10 * mb, weekly["com.mixed.app"])

        val fullCycle = DailyUsageAnalyzer.computeCycleTopApps(
            history = history,
            startDayKey = "20261201",
            todayKey = "20261218",
        ).associate { it.packageName to it.totalBytes }
        assertEquals(50 * mb, fullCycle["com.old.app"])
        assertEquals(30 * mb, fullCycle["com.boundary.out"])
        assertEquals(50 * mb, fullCycle["com.mixed.app"])
    }

    @Test
    fun dayKeyForEpochMsMatchesAcrossDifferentDatesAndRepeatedCalls() {
        val cal = java.util.Calendar.getInstance().apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 18, 9, 30, 0)
        }
        val dec18Morning = cal.timeInMillis
        cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
        val dec18Night = cal.timeInMillis
        cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 1)
        val dec19Start = cal.timeInMillis

        val key1 = DailyUsageAnalyzer.dayKeyForEpochMs(dec18Morning)
        val key2 = DailyUsageAnalyzer.dayKeyForEpochMs(dec18Night)
        val key3 = DailyUsageAnalyzer.dayKeyForEpochMs(dec19Start)
        val key4 = DailyUsageAnalyzer.dayKeyForEpochMs(dec18Morning)

        assertEquals("20261218", key1)
        assertEquals("20261218", key2)
        assertEquals("20261219", key3)
        assertEquals("20261218", key4)
    }
}
