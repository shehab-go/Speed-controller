package com.shehabgo.speedinternet.core.network

import com.shehabgo.speedinternet.core.data.DailyUsageHistory
import com.shehabgo.speedinternet.core.model.BudgetCycle
import com.shehabgo.speedinternet.core.model.BudgetExceededAction
import com.shehabgo.speedinternet.core.model.BudgetWarningAction
import com.shehabgo.speedinternet.core.model.NetworkBudgetCodec
import com.shehabgo.speedinternet.core.model.NetworkBudgetConfig
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.PerAppLimitOverride
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class DataBudgetGuardTest {

    private val mb = 1024L * 1024L

    @Test
    fun codecRoundTripPreservesAllFields() {
        val original = NetworkBudgetConfig(
            budgetMb = 15_360,
            cycle = BudgetCycle.MONTHLY,
            resetDayOfMonth = 15,
            resetDayOfWeek = Calendar.SATURDAY,
            warningThresholdPercent = 90,
            warningAction = BudgetWarningAction.THROTTLE_2M,
            exceededAction = BudgetExceededAction.BLOCK_INTERNET,
            overrideUnlimitedAppsOnExceeded = true,
            exemptPackages = setOf("com.whatsapp", "com.google.android.apps.maps"),
            priorUsedOffsetBytes = 250 * mb,
            baselineSubtractDayKey = "20261220",
            baselineSubtractBytes = 40 * mb,
            bonusBytes = 100 * mb,
            bonusCycleKey = "MONTHLY_20261215",
        )
        val decoded = NetworkBudgetCodec.decode(NetworkBudgetCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun evaluateConfigHandlesMonthlyWindowOffsetBonusAndPacing() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 20, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val config = NetworkBudgetConfig(
            budgetMb = 1000,
            cycle = BudgetCycle.MONTHLY,
            resetDayOfMonth = 15,
            warningThresholdPercent = 70,
            warningAction = BudgetWarningAction.THROTTLE_2M,
            exceededAction = BudgetExceededAction.BLOCK_INTERNET,
            priorUsedOffsetBytes = 200 * mb,
            bonusBytes = 100 * mb,
            bonusCycleKey = "MONTHLY_20261215",
        )
        val history = DailyUsageHistory(
            cellularBytesByDay = mapOf(
                "20261210" to 999 * mb, // before reset day -> ignored
                "20261216" to 300 * mb,
                "20261220" to 250 * mb,
            ),
        )

        val status = DataBudgetPolicy.evaluateConfig(
            config = config,
            history = history,
            liveSessionBytes = 50 * mb,
            transport = NetworkTransport.CELLULAR,
            nowEpochMs = now,
            timeZone = tz,
        )

        assertEquals(1100 * mb, status.budgetBytes) // 1000 base + 100 bonus
        assertEquals(800 * mb, status.usedBytes) // 300 + 250 + 50 + 200 offset
        assertEquals(300 * mb, status.remainingBytes)
        assertEquals(DataBudgetStage.WARNING_80, status.stage) // 72% >= 70%
        assertNotNull(status.dailySafeAllowanceBytes)
        assertTrue(status.isOverDailyPace) // 300 MB today >> safe daily allowance

        val stepped = DataBudgetPolicy.applyStepdown(
            SpeedLimitConfig(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED),
            status,
        )
        assertEquals(DataBudgetPolicy.WARNING_CAP_2M_DL_BPS, stepped.downloadBytesPerSec)
    }

    @Test
    fun exceededBlockCutsUnlimitedAppsAndPreservesExemptAt300K() {
        val config = NetworkBudgetConfig(
            budgetMb = 100,
            exceededAction = BudgetExceededAction.BLOCK_INTERNET,
            overrideUnlimitedAppsOnExceeded = true,
            exemptPackages = setOf("com.whatsapp"),
        )
        val status = DataBudgetPolicy.evaluateConfig(
            config = config,
            history = DailyUsageHistory(cellularBytesByDay = mapOf("20261220" to 120 * mb)),
            liveSessionBytes = 0L,
            transport = NetworkTransport.CELLULAR,
            nowEpochMs = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(2026, Calendar.DECEMBER, 20, 12, 0, 0)
            }.timeInMillis,
            timeZone = TimeZone.getTimeZone("UTC"),
        )
        assertEquals(DataBudgetStage.EXCEEDED_100, status.stage)
        val global = DataBudgetPolicy.applyStepdown(SpeedLimitConfig(0L, 0L), status)
        assertTrue(global.isBlocked)

        val enforced = DataBudgetPolicy.applyPerAppOverridesPolicy(
            overrides = listOf(
                PerAppLimitOverride("com.youtube", 101, SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED),
            ),
            status = status,
            config = config,
            resolveUid = { if (it == "com.whatsapp") 202 else null },
        )
        val yt = enforced.first { it.packageName == "com.youtube" }
        val wa = enforced.first { it.packageName == "com.whatsapp" }
        assertEquals(SpeedUnit.BLOCKED, yt.downloadBytesPerSec)
        assertEquals(DataBudgetPolicy.EXCEEDED_CAP_DL_BPS, wa.downloadBytesPerSec)
    }

    @Test
    fun resetSubtractionAndAlertOnlyNeverThrottle() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 20, 10, 0, 0)
        }.timeInMillis
        val config = NetworkBudgetConfig(
            budgetMb = 500,
            warningThresholdPercent = 0, // off
            exceededAction = BudgetExceededAction.ALERT_ONLY,
            baselineSubtractDayKey = "20261220",
            baselineSubtractBytes = 400 * mb,
        )
        val status = DataBudgetPolicy.evaluateConfig(
            config = config,
            history = DailyUsageHistory(wifiBytesByDay = mapOf("20261220" to 450 * mb)),
            liveSessionBytes = 0L,
            transport = NetworkTransport.WIFI,
            nowEpochMs = now,
            timeZone = tz,
        )
        assertEquals(50 * mb, status.usedBytes)
        assertEquals(DataBudgetStage.NORMAL, status.stage)
        assertFalse(status.isOverDailyPace)

        val exceededAlertOnly = status.copy(stage = DataBudgetStage.EXCEEDED_100)
        val unlimited = SpeedLimitConfig(0L, 0L)
        assertEquals(0L, DataBudgetPolicy.applyStepdown(unlimited, exceededAlertOnly).downloadBytesPerSec)
    }
}
