package com.shehabgo.speedinternet.core.network

import androidx.compose.runtime.Immutable
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit

enum class DataBudgetStage {
    INACTIVE,
    NORMAL,
    WARNING_80,
    EXCEEDED_100,
}

@Immutable
data class DataBudgetStatus(
    val stage: DataBudgetStage = DataBudgetStage.INACTIVE,
    val transport: NetworkTransport = NetworkTransport.CELLULAR,
    val budgetBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val remainingBytes: Long = 0L,
    val percentUsed: Int = 0,
    val estimatedMinutesLeft: Int? = null,
)

/**
 * Pure policy for the opt-in Per-Network (Wi-Fi / Cellular) Daily Data Budget & Automatic Stepdown Guard.
 * Predicts remaining time at current burn rate and smoothly steps down bandwidth
 * at 80% (1 Mbps) and 100% (300 Kbps) so calls/messaging keep working without bill shock.
 */
object DataBudgetPolicy {
    const val WARNING_THRESHOLD_PERCENT = 80
    const val EXCEEDED_THRESHOLD_PERCENT = 100

    const val WARNING_CAP_DL_BPS = 1L * SpeedUnit.BYTES_PER_MBIT      // 1 Mbps
    const val WARNING_CAP_UL_BPS = 500L * 125L                        // 500 Kbps
    const val EXCEEDED_CAP_DL_BPS = 300L * 125L                       // 300 Kbps
    const val EXCEEDED_CAP_UL_BPS = 150L * 125L                       // 150 Kbps

    val PRESET_BUDGETS_MB: List<Int> = listOf(0, 250, 500, 1024, 2048, 5120)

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

            DataBudgetStage.WARNING_80 -> SpeedLimitConfig(
                downloadBytesPerSec = tightenCap(baseLimit.downloadBytesPerSec, WARNING_CAP_DL_BPS),
                uploadBytesPerSec = tightenCap(baseLimit.uploadBytesPerSec, WARNING_CAP_UL_BPS),
                presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
            )

            DataBudgetStage.EXCEEDED_100 -> SpeedLimitConfig(
                downloadBytesPerSec = tightenCap(baseLimit.downloadBytesPerSec, EXCEEDED_CAP_DL_BPS),
                uploadBytesPerSec = tightenCap(baseLimit.uploadBytesPerSec, EXCEEDED_CAP_UL_BPS),
                presetId = "ultra_saver_300k",
            )
        }
    }

    private fun tightenCap(currentBps: Long, ceilingBps: Long): Long {
        if (currentBps == SpeedUnit.BLOCKED) return SpeedUnit.BLOCKED
        if (currentBps <= SpeedUnit.UNLIMITED) return ceilingBps
        return minOf(currentBps, ceilingBps)
    }
}
