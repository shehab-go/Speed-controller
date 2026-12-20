package com.shehabgo.speedinternet.core.network

import androidx.compose.runtime.Immutable
import com.shehabgo.speedinternet.core.data.DailyUsageAnalyzer
import com.shehabgo.speedinternet.core.data.DailyUsageHistory
import com.shehabgo.speedinternet.core.model.BudgetCycle
import com.shehabgo.speedinternet.core.model.BudgetExceededAction
import com.shehabgo.speedinternet.core.model.BudgetWarningAction
import com.shehabgo.speedinternet.core.model.NetworkBudgetConfig
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.PerAppLimitOverride
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class DataBudgetStage {
    INACTIVE,
    NORMAL,
    WARNING_80,
    EXCEEDED_100,
}

@Immutable
data class BudgetCycleWindow(
    val cycleKey: String,
    val startDayKey: String,
    val todayKey: String,
    val daysRemainingInclusive: Int,
    val nextResetEpochMs: Long,
)

@Immutable
data class DataBudgetStatus(
    val stage: DataBudgetStage = DataBudgetStage.INACTIVE,
    val transport: NetworkTransport = NetworkTransport.CELLULAR,
    val budgetBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val remainingBytes: Long = 0L,
    val percentUsed: Int = 0,
    val estimatedMinutesLeft: Int? = null,
    val cycle: BudgetCycle = BudgetCycle.DAILY,
    val baseBudgetBytes: Long = budgetBytes,
    val bonusBytes: Long = 0L,
    val warningThresholdPercent: Int = DataBudgetPolicy.WARNING_THRESHOLD_PERCENT,
    val warningAction: BudgetWarningAction = BudgetWarningAction.THROTTLE_1M,
    val exceededAction: BudgetExceededAction = BudgetExceededAction.THROTTLE_300K,
    val daysRemainingInCycle: Int = 1,
    val dailySafeAllowanceBytes: Long? = null,
    val todayUsedBytes: Long = 0L,
    val isOverDailyPace: Boolean = false,
    val cycleKey: String = "",
    val cycleStartDayKey: String = "",
    val nextResetEpochMs: Long = 0L,
)

/**
 * Pure policy for the opt-in Per-Network (Wi-Fi / Cellular) Smart Data Budget Guard.
 * Supports Daily / Weekly / Monthly cycles, custom warning thresholds, configurable
 * enforcement actions (Alert / 2M / 1M / 300K / Cut), emergency bonus extensions,
 * carrier-balance offset, mid-cycle reset subtraction, daily safe pacing, and
 * per-app override enforcement with emergency exemptions.
 */
object DataBudgetPolicy {
    const val WARNING_THRESHOLD_PERCENT = 80
    const val EXCEEDED_THRESHOLD_PERCENT = 100

    const val WARNING_CAP_2M_DL_BPS = 2L * SpeedUnit.BYTES_PER_MBIT   // 2 Mbps
    const val WARNING_CAP_2M_UL_BPS = 1L * SpeedUnit.BYTES_PER_MBIT   // 1 Mbps
    const val WARNING_CAP_DL_BPS = 1L * SpeedUnit.BYTES_PER_MBIT      // 1 Mbps
    const val WARNING_CAP_UL_BPS = 500L * 125L                        // 500 Kbps
    const val EXCEEDED_CAP_DL_BPS = 300L * 125L                       // 300 Kbps
    const val EXCEEDED_CAP_UL_BPS = 150L * 125L                       // 150 Kbps

    val PRESET_BUDGETS_MB: List<Int> = listOf(0, 250, 500, 1024, 2048, 5120)

    fun computeCycleWindow(
        cycle: BudgetCycle,
        resetDayOfMonth: Int = 1,
        resetDayOfWeek: Int = Calendar.SATURDAY,
        nowEpochMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): BudgetCycleWindow {
        val nowCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayKey = formatDayKey(nowCal)

        val startCal = nowCal.clone() as Calendar
        val endCal = nowCal.clone() as Calendar

        when (cycle) {
            BudgetCycle.DAILY -> {
                endCal.add(Calendar.DAY_OF_YEAR, 1)
            }

            BudgetCycle.WEEKLY -> {
                val targetDow = resetDayOfWeek.coerceIn(Calendar.SUNDAY, Calendar.SATURDAY)
                val currentDow = startCal.get(Calendar.DAY_OF_WEEK)
                val diff = (currentDow - targetDow + 7) % 7
                startCal.add(Calendar.DAY_OF_YEAR, -diff)
                endCal.timeInMillis = startCal.timeInMillis
                endCal.add(Calendar.DAY_OF_YEAR, 7)
            }

            BudgetCycle.MONTHLY -> {
                val targetDom = resetDayOfMonth.coerceIn(1, 28)
                val currentDom = startCal.get(Calendar.DAY_OF_MONTH)
                if (currentDom >= targetDom) {
                    startCal.set(Calendar.DAY_OF_MONTH, targetDom)
                    endCal.timeInMillis = startCal.timeInMillis
                    endCal.add(Calendar.MONTH, 1)
                } else {
                    startCal.add(Calendar.MONTH, -1)
                    startCal.set(Calendar.DAY_OF_MONTH, targetDom)
                    endCal.timeInMillis = startCal.timeInMillis
                    endCal.add(Calendar.MONTH, 1)
                }
            }
        }

        val startDayKey = formatDayKey(startCal)
        val msRemaining = (endCal.timeInMillis - nowCal.timeInMillis).coerceAtLeast(DAY_MS)
        val daysRemainingInclusive = ((msRemaining + DAY_MS - 1L) / DAY_MS).toInt().coerceAtLeast(1)
        val cycleKey = "${cycle.name}_$startDayKey"

        return BudgetCycleWindow(
            cycleKey = cycleKey,
            startDayKey = startDayKey,
            todayKey = todayKey,
            daysRemainingInclusive = daysRemainingInclusive,
            nextResetEpochMs = endCal.timeInMillis,
        )
    }

    fun evaluateConfig(
        config: NetworkBudgetConfig,
        history: DailyUsageHistory,
        liveSessionBytes: Long,
        currentBytesPerSec: Long = 0L,
        transport: NetworkTransport = NetworkTransport.CELLULAR,
        nowEpochMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): DataBudgetStatus {
        val window = computeCycleWindow(
            cycle = config.cycle,
            resetDayOfMonth = config.resetDayOfMonth,
            resetDayOfWeek = config.resetDayOfWeek,
            nowEpochMs = nowEpochMs,
            timeZone = timeZone,
        )
        if (!config.isEnabled) {
            return DataBudgetStatus(
                transport = transport,
                cycle = config.cycle,
                warningThresholdPercent = config.warningThresholdPercent,
                warningAction = config.warningAction,
                exceededAction = config.exceededAction,
                cycleKey = window.cycleKey,
                cycleStartDayKey = window.startDayKey,
                daysRemainingInCycle = window.daysRemainingInclusive,
                nextResetEpochMs = window.nextResetEpochMs,
            )
        }

        val bytesByDay = when (transport) {
            NetworkTransport.WIFI -> history.wifiBytesByDay
            NetworkTransport.CELLULAR -> history.cellularBytesByDay
            else -> emptyMap()
        }
        val persistedInCycle = DailyUsageAnalyzer.sumBytesInCycle(
            bytesByDay = bytesByDay,
            startDayKey = window.startDayKey,
            todayKey = window.todayKey,
        )
        val subtract = if (
            config.baselineSubtractDayKey.isNotEmpty() &&
            config.baselineSubtractDayKey in window.startDayKey..window.todayKey
        ) {
            config.baselineSubtractBytes.coerceAtLeast(0L)
        } else {
            0L
        }
        val safeLive = liveSessionBytes.coerceAtLeast(0L)
        val totalUsed = (persistedInCycle - subtract + safeLive + config.priorUsedOffsetBytes.coerceAtLeast(0L))
            .coerceAtLeast(0L)

        val todayPersisted = bytesByDay[window.todayKey] ?: 0L
        val todaySubtract = if (config.baselineSubtractDayKey == window.todayKey) {
            config.baselineSubtractBytes.coerceAtLeast(0L)
        } else {
            0L
        }
        val todayUsed = (todayPersisted - todaySubtract + safeLive).coerceAtLeast(0L)

        val baseBudgetBytes = config.budgetMb.toLong() * 1024L * 1024L
        val activeBonus = if (config.bonusCycleKey == window.cycleKey) {
            config.bonusBytes.coerceAtLeast(0L)
        } else {
            0L
        }
        val effectiveBudgetBytes = (baseBudgetBytes + activeBonus).coerceAtLeast(1L)
        val remaining = (effectiveBudgetBytes - totalUsed).coerceAtLeast(0L)
        val pct = ((totalUsed * 100L) / effectiveBudgetBytes).toInt().coerceIn(0, 999)

        val warnPct = config.warningThresholdPercent
        val stage = when {
            pct >= EXCEEDED_THRESHOLD_PERCENT -> DataBudgetStage.EXCEEDED_100
            warnPct > 0 && pct >= warnPct -> DataBudgetStage.WARNING_80
            else -> DataBudgetStage.NORMAL
        }
        val estMinutes = if (remaining > 0L && currentBytesPerSec >= 10_000L) {
            ((remaining / currentBytesPerSec) / 60L).toInt().coerceIn(1, 7 * 24 * 60)
        } else {
            null
        }
        val dailySafeAllowance = if (config.cycle != BudgetCycle.DAILY) {
            (remaining + todayUsed) / window.daysRemainingInclusive.coerceAtLeast(1)
        } else {
            null
        }
        val isOverDailyPace = dailySafeAllowance != null && remaining > 0L && todayUsed > dailySafeAllowance

        return DataBudgetStatus(
            stage = stage,
            transport = transport,
            budgetBytes = effectiveBudgetBytes,
            usedBytes = totalUsed,
            remainingBytes = remaining,
            percentUsed = pct.coerceAtMost(100),
            estimatedMinutesLeft = estMinutes,
            cycle = config.cycle,
            baseBudgetBytes = baseBudgetBytes,
            bonusBytes = activeBonus,
            warningThresholdPercent = warnPct,
            warningAction = config.warningAction,
            exceededAction = config.exceededAction,
            daysRemainingInCycle = window.daysRemainingInclusive,
            dailySafeAllowanceBytes = dailySafeAllowance,
            todayUsedBytes = todayUsed,
            isOverDailyPace = isOverDailyPace,
            cycleKey = window.cycleKey,
            cycleStartDayKey = window.startDayKey,
            nextResetEpochMs = window.nextResetEpochMs,
        )
    }

    /**
     * Backward-compatible evaluator kept for existing tests and simple callers.
     */
    fun evaluate(
        budgetMb: Int,
        usedBytes: Long,
        currentBytesPerSec: Long = 0L,
        transport: NetworkTransport = NetworkTransport.CELLULAR,
    ): DataBudgetStatus {
        if (budgetMb <= 0) return DataBudgetStatus(transport = transport)
        val budgetBytes = budgetMb.toLong() * 1024L * 1024L
        val safeUsed = usedBytes.coerceAtLeast(0L)
        val remaining = (budgetBytes - safeUsed).coerceAtLeast(0L)
        val pct = ((safeUsed * 100L) / budgetBytes).toInt().coerceIn(0, 999)
        val stage = when {
            pct >= EXCEEDED_THRESHOLD_PERCENT -> DataBudgetStage.EXCEEDED_100
            pct >= WARNING_THRESHOLD_PERCENT -> DataBudgetStage.WARNING_80
            else -> DataBudgetStage.NORMAL
        }
        val estMinutes = if (remaining > 0L && currentBytesPerSec >= 10_000L) {
            ((remaining / currentBytesPerSec) / 60L).toInt().coerceIn(1, 24 * 60)
        } else {
            null
        }
        return DataBudgetStatus(
            stage = stage,
            transport = transport,
            budgetBytes = budgetBytes,
            usedBytes = safeUsed,
            remainingBytes = remaining,
            percentUsed = pct.coerceAtMost(100),
            estimatedMinutesLeft = estMinutes,
        )
    }

    fun applyStepdown(
        baseLimit: SpeedLimitConfig,
        status: DataBudgetStatus,
    ): SpeedLimitConfig {
        if (baseLimit.isBlocked) return baseLimit
        return when (status.stage) {
            DataBudgetStage.INACTIVE,
            DataBudgetStage.NORMAL,
            -> baseLimit

            DataBudgetStage.WARNING_80 -> when (status.warningAction) {
                BudgetWarningAction.ALERT_ONLY -> baseLimit
                BudgetWarningAction.THROTTLE_2M -> SpeedLimitConfig(
                    downloadBytesPerSec = tightenCap(baseLimit.downloadBytesPerSec, WARNING_CAP_2M_DL_BPS),
                    uploadBytesPerSec = tightenCap(baseLimit.uploadBytesPerSec, WARNING_CAP_2M_UL_BPS),
                    presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
                )
                BudgetWarningAction.THROTTLE_1M -> SpeedLimitConfig(
                    downloadBytesPerSec = tightenCap(baseLimit.downloadBytesPerSec, WARNING_CAP_DL_BPS),
                    uploadBytesPerSec = tightenCap(baseLimit.uploadBytesPerSec, WARNING_CAP_UL_BPS),
                    presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
                )
            }

            DataBudgetStage.EXCEEDED_100 -> when (status.exceededAction) {
                BudgetExceededAction.ALERT_ONLY -> baseLimit
                BudgetExceededAction.THROTTLE_300K -> SpeedLimitConfig(
                    downloadBytesPerSec = tightenCap(baseLimit.downloadBytesPerSec, EXCEEDED_CAP_DL_BPS),
                    uploadBytesPerSec = tightenCap(baseLimit.uploadBytesPerSec, EXCEEDED_CAP_UL_BPS),
                    presetId = "ultra_saver_300k",
                )
                BudgetExceededAction.BLOCK_INTERNET -> SpeedLimitConfig(
                    downloadBytesPerSec = SpeedUnit.BLOCKED,
                    uploadBytesPerSec = SpeedUnit.BLOCKED,
                    presetId = SpeedLimitConfig.PRESET_BLOCKED_ID,
                )
            }
        }
    }

    /**
     * Enforces the exceeded budget action on per-app overrides so "Unlimited (∞)" apps
     * cannot bypass the guard at 100%, while allowing user-chosen emergency exempt apps
     * to remain reachable at 300 Kbps even when global internet is cut (0).
     */
    fun applyPerAppOverridesPolicy(
        overrides: List<PerAppLimitOverride>,
        status: DataBudgetStatus,
        config: NetworkBudgetConfig,
        ownPackageName: String = "",
        resolveUid: (String) -> Int? = { null },
    ): List<PerAppLimitOverride> {
        if (status.stage != DataBudgetStage.EXCEEDED_100 ||
            config.exceededAction == BudgetExceededAction.ALERT_ONLY
        ) {
            return overrides
        }

        val isBlockAll = config.exceededAction == BudgetExceededAction.BLOCK_INTERNET
        val ceilingDl = if (isBlockAll) SpeedUnit.BLOCKED else EXCEEDED_CAP_DL_BPS
        val ceilingUl = if (isBlockAll) SpeedUnit.BLOCKED else EXCEEDED_CAP_UL_BPS

        val result = LinkedHashMap<String, PerAppLimitOverride>(overrides.size + config.exemptPackages.size)
        for (item in overrides) {
            val isExempt = item.packageName in config.exemptPackages
            result[item.packageName] = when {
                isExempt -> item.copy(
                    downloadBytesPerSec = EXCEEDED_CAP_DL_BPS,
                    uploadBytesPerSec = EXCEEDED_CAP_UL_BPS,
                )
                config.overrideUnlimitedAppsOnExceeded -> item.copy(
                    downloadBytesPerSec = if (isBlockAll) {
                        SpeedUnit.BLOCKED
                    } else {
                        tightenCap(item.downloadBytesPerSec, ceilingDl)
                    },
                    uploadBytesPerSec = if (isBlockAll) {
                        SpeedUnit.BLOCKED
                    } else {
                        tightenCap(item.uploadBytesPerSec, ceilingUl)
                    },
                )
                else -> item
            }
        }

        // Ensure emergency exempt apps explicitly bypass a global Cut (0) at 300 Kbps
        for (pkg in config.exemptPackages) {
            if (pkg.isBlank() || pkg == ownPackageName || pkg in result) continue
            val uid = resolveUid(pkg) ?: continue
            result[pkg] = PerAppLimitOverride(
                packageName = pkg,
                uid = uid,
                downloadBytesPerSec = EXCEEDED_CAP_DL_BPS,
                uploadBytesPerSec = EXCEEDED_CAP_UL_BPS,
            )
        }

        return result.values.toList()
    }

    private fun tightenCap(currentBps: Long, ceilingBps: Long): Long {
        if (currentBps == SpeedUnit.BLOCKED) return SpeedUnit.BLOCKED
        if (currentBps <= SpeedUnit.UNLIMITED) return ceilingBps
        return minOf(currentBps, ceilingBps)
    }

    private fun formatDayKey(cal: Calendar): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.ROOT, "%04d%02d%02d", y, m, d)
    }

    private const val DAY_MS = 24L * 60L * 60L * 1000L
}
