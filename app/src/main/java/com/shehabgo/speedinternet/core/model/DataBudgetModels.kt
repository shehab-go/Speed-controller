package com.shehabgo.speedinternet.core.model

import androidx.compose.runtime.Immutable

enum class BudgetCycle {
    DAILY,
    WEEKLY,
    MONTHLY,
    ;

    companion object {
        fun fromCode(code: String?): BudgetCycle =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: DAILY
    }
}

enum class BudgetWarningAction {
    ALERT_ONLY,
    THROTTLE_2M,
    THROTTLE_1M,
    ;

    companion object {
        fun fromCode(code: String?): BudgetWarningAction =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: THROTTLE_1M
    }
}

enum class BudgetExceededAction {
    ALERT_ONLY,
    THROTTLE_300K,
    BLOCK_INTERNET,
    ;

    companion object {
        fun fromCode(code: String?): BudgetExceededAction =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: THROTTLE_300K
    }
}

@Immutable
data class NetworkBudgetConfig(
    val budgetMb: Int = 0,
    val cycle: BudgetCycle = BudgetCycle.DAILY,
    val resetDayOfMonth: Int = 1,
    val resetDayOfWeek: Int = 7, // Calendar.SATURDAY = 7
    val warningThresholdPercent: Int = 80, // 0 = Off, 70, 80, 90
    val warningAction: BudgetWarningAction = BudgetWarningAction.THROTTLE_1M,
    val exceededAction: BudgetExceededAction = BudgetExceededAction.THROTTLE_300K,
    val overrideUnlimitedAppsOnExceeded: Boolean = true,
    val exemptPackages: Set<String> = emptySet(),
    val priorUsedOffsetBytes: Long = 0L,
    val baselineSubtractDayKey: String = "",
    val baselineSubtractBytes: Long = 0L,
    val bonusBytes: Long = 0L,
    val bonusCycleKey: String = "",
) {
    val isEnabled: Boolean
        get() = budgetMb > 0

    companion object {
        const val MAX_BUDGET_MB = 512_000 // 500 GB
        val WARNING_THRESHOLD_OPTIONS: List<Int> = listOf(0, 70, 80, 90)
    }
}

/**
 * Pure Kotlin lossless codec for DataStore persistence (no org.json dependency
 * so local JVM unit tests execute directly without Robolectric).
 */
object NetworkBudgetCodec {
    private const val FIELD_COUNT = 14
    private const val HEX = "0123456789ABCDEF"

    fun encode(config: NetworkBudgetConfig): String {
        val exemptEncoded = config.exemptPackages
            .filter { it.isNotBlank() }
            .sorted()
            .joinToString(";") { percentEncode(it) }
        return listOf(
            config.budgetMb.coerceIn(0, NetworkBudgetConfig.MAX_BUDGET_MB).toString(),
            config.cycle.name,
            config.resetDayOfMonth.coerceIn(1, 28).toString(),
            config.resetDayOfWeek.coerceIn(1, 7).toString(),
            config.warningThresholdPercent.coerceIn(0, 99).toString(),
            config.warningAction.name,
            config.exceededAction.name,
            if (config.overrideUnlimitedAppsOnExceeded) "1" else "0",
            config.priorUsedOffsetBytes.coerceAtLeast(0L).toString(),
            percentEncode(config.baselineSubtractDayKey),
            config.baselineSubtractBytes.coerceAtLeast(0L).toString(),
            config.bonusBytes.coerceAtLeast(0L).toString(),
            percentEncode(config.bonusCycleKey),
            exemptEncoded,
        ).joinToString("|")
    }

    fun decode(raw: String?, fallbackBudgetMb: Int = 0): NetworkBudgetConfig {
        if (raw.isNullOrBlank()) {
            return NetworkBudgetConfig(budgetMb = fallbackBudgetMb.coerceIn(0, NetworkBudgetConfig.MAX_BUDGET_MB))
        }
        val parts = raw.split('|')
        if (parts.size != FIELD_COUNT) {
            return NetworkBudgetConfig(budgetMb = fallbackBudgetMb.coerceIn(0, NetworkBudgetConfig.MAX_BUDGET_MB))
        }
        val budgetMb = parts[0].toIntOrNull()?.coerceIn(0, NetworkBudgetConfig.MAX_BUDGET_MB) ?: fallbackBudgetMb
        val cycle = BudgetCycle.fromCode(parts[1])
        val resetDom = parts[2].toIntOrNull()?.coerceIn(1, 28) ?: 1
        val resetDow = parts[3].toIntOrNull()?.coerceIn(1, 7) ?: 7
        val warnPct = parts[4].toIntOrNull()?.coerceIn(0, 99) ?: 80
        val warnAction = BudgetWarningAction.fromCode(parts[5])
        val excAction = BudgetExceededAction.fromCode(parts[6])
        val overrideUnlimited = parts[7] != "0"
        val offsetBytes = parts[8].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val baselineDayKey = percentDecode(parts[9])
        val baselineBytes = parts[10].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val bonusBytes = parts[11].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val bonusCycleKey = percentDecode(parts[12])
        val exempt = if (parts[13].isBlank()) {
            emptySet()
        } else {
            parts[13].split(';')
                .mapNotNull { token -> percentDecode(token).takeIf { it.isNotBlank() } }
                .toCollection(LinkedHashSet())
        }
        return NetworkBudgetConfig(
            budgetMb = budgetMb,
            cycle = cycle,
            resetDayOfMonth = resetDom,
            resetDayOfWeek = resetDow,
            warningThresholdPercent = warnPct,
            warningAction = warnAction,
            exceededAction = excAction,
            overrideUnlimitedAppsOnExceeded = overrideUnlimited,
            exemptPackages = exempt,
            priorUsedOffsetBytes = offsetBytes,
            baselineSubtractDayKey = baselineDayKey,
            baselineSubtractBytes = baselineBytes,
            bonusBytes = bonusBytes,
            bonusCycleKey = bonusCycleKey,
        )
    }

    private fun percentEncode(value: String): String {
        if (value.isEmpty()) return ""
        val bytes = value.encodeToByteArray()
        val sb = StringBuilder(bytes.size)
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            val safe = (c in 'a'.code..'z'.code) ||
                (c in 'A'.code..'Z'.code) ||
                (c in '0'.code..'9'.code) ||
                c == '.'.code || c == '_'.code || c == '-'.code
            if (safe) {
                sb.append(c.toChar())
            } else {
                sb.append('%')
                sb.append(HEX[c ushr 4])
                sb.append(HEX[c and 0x0F])
            }
        }
        return sb.toString()
    }

    private fun percentDecode(value: String): String {
        if (value.isEmpty() || !value.contains('%')) return value
        val out = ArrayList<Byte>(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '%' && i + 2 < value.length) {
                val hi = hexDigit(value[i + 1])
                val lo = hexDigit(value[i + 2])
                if (hi >= 0 && lo >= 0) {
                    out.add(((hi shl 4) or lo).toByte())
                    i += 3
                    continue
                }
            }
            for (b in ch.toString().encodeToByteArray()) {
                out.add(b)
            }
            i++
        }
        return out.toByteArray().decodeToString()
    }

    private fun hexDigit(ch: Char): Int = when (ch) {
        in '0'..'9' -> ch - '0'
        in 'A'..'F' -> ch - 'A' + 10
        in 'a'..'f' -> ch - 'a' + 10
        else -> -1
    }
}
