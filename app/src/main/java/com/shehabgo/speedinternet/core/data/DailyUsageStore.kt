package com.shehabgo.speedinternet.core.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.network.SmartAppDescriptor
import com.shehabgo.speedinternet.core.network.SmartConsumptionAnalyzer
import com.shehabgo.speedinternet.core.network.SmartInsight
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val Context.dailyUsageDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "daily_usage_stats",
)

@Immutable
data class DailyUsageHistory(
    /** Map of dayKey ("yyyyMMdd") -> Map(packageName -> totalBytes) */
    val appBytesByDay: Map<String, Map<String, Long>> = emptyMap(),
    /** Map of dayKey ("yyyyMMdd") -> wifiTotalBytes */
    val wifiBytesByDay: Map<String, Long> = emptyMap(),
    /** Map of dayKey ("yyyyMMdd") -> cellularTotalBytes */
    val cellularBytesByDay: Map<String, Long> = emptyMap(),
)

@Immutable
data class WeeklyAppUsage(
    val packageName: String,
    val totalBytes: Long,
    val todayBytes: Long,
)

/**
 * Pure 7-day rolling usage analyzer and compact encoder/decoder.
 * Powers weekly top consumers and moving-average anomaly detection with zero cloud calls.
 */
object DailyUsageAnalyzer {
    const val MAX_DAYS_RETAINED = 35
    const val MAX_APPS_PER_DAY = 40
    const val MIN_ANOMALY_TODAY_BYTES = 20L * 1024L * 1024L // 20 MB today
    const val MIN_ANOMALY_PRIOR_DAYS = 2
    const val MIN_ANOMALY_MULTIPLIER = 2.5

    fun dayKeyForEpochMs(epochMs: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        return fmt.format(cal.time)
    }

    fun pruneDays(days: Set<String>, maxDays: Int = MAX_DAYS_RETAINED): Set<String> {
        return days.sortedDescending().take(maxDays).toSet()
    }

    fun sumBytesInCycle(
        bytesByDay: Map<String, Long>,
        startDayKey: String,
        todayKey: String,
    ): Long {
        if (bytesByDay.isEmpty()) return 0L
        var sum = 0L
        for ((day, bytes) in bytesByDay) {
            if (bytes > 0L && day in startDayKey..todayKey) {
                sum += bytes
            }
        }
        return sum
    }

    fun computeCycleTopApps(
        history: DailyUsageHistory,
        startDayKey: String,
        todayKey: String,
        liveSessionBytesByPackage: Map<String, Long> = emptyMap(),
    ): List<WeeklyAppUsage> {
        val totals = LinkedHashMap<String, Long>()
        val todayTotals = LinkedHashMap<String, Long>()

        for ((day, appMap) in history.appBytesByDay) {
            if (day !in startDayKey..todayKey) continue
            for ((pkg, bytes) in appMap) {
                if (bytes <= 0L) continue
                totals[pkg] = (totals[pkg] ?: 0L) + bytes
                if (day == todayKey) {
                    todayTotals[pkg] = (todayTotals[pkg] ?: 0L) + bytes
                }
            }
        }
        for ((pkg, liveBytes) in liveSessionBytesByPackage) {
            if (liveBytes <= 0L) continue
            totals[pkg] = (totals[pkg] ?: 0L) + liveBytes
            todayTotals[pkg] = (todayTotals[pkg] ?: 0L) + liveBytes
        }

        return totals.entries
            .map { (pkg, total) ->
                WeeklyAppUsage(
                    packageName = pkg,
                    totalBytes = total,
                    todayBytes = todayTotals[pkg] ?: 0L,
                )
            }
            .sortedByDescending { it.totalBytes }
    }

    fun computeWeeklyTopApps(
        history: DailyUsageHistory,
        todayKey: String,
        liveSessionBytesByPackage: Map<String, Long> = emptyMap(),
    ): List<WeeklyAppUsage> {
        val totals = LinkedHashMap<String, Long>()
        val todayTotals = LinkedHashMap<String, Long>()

        for ((day, appMap) in history.appBytesByDay) {
            for ((pkg, bytes) in appMap) {
                if (bytes <= 0L) continue
                totals[pkg] = (totals[pkg] ?: 0L) + bytes
                if (day == todayKey) {
                    todayTotals[pkg] = (todayTotals[pkg] ?: 0L) + bytes
                }
            }
        }
        for ((pkg, liveBytes) in liveSessionBytesByPackage) {
            if (liveBytes <= 0L) continue
            totals[pkg] = (totals[pkg] ?: 0L) + liveBytes
            todayTotals[pkg] = (todayTotals[pkg] ?: 0L) + liveBytes
        }

        return totals.entries
            .map { (pkg, total) ->
                WeeklyAppUsage(
                    packageName = pkg,
                    totalBytes = total,
                    todayBytes = todayTotals[pkg] ?: 0L,
                )
            }
            .sortedByDescending { it.totalBytes }
    }

    fun detectAnomaly(
        history: DailyUsageHistory,
        todayKey: String,
        liveSessionBytesByPackage: Map<String, Long>,
        descriptorsByPackage: Map<String, SmartAppDescriptor>,
        perAppLimits: Map<String, LimitPair>,
        dismissedIds: Set<String>,
    ): SmartInsight.AnomalySpike? {
        val todayCombined = LinkedHashMap<String, Long>()
        history.appBytesByDay[todayKey]?.forEach { (pkg, bytes) ->
            todayCombined[pkg] = (todayCombined[pkg] ?: 0L) + bytes
        }
        liveSessionBytesByPackage.forEach { (pkg, bytes) ->
            if (bytes > 0L) {
                todayCombined[pkg] = (todayCombined[pkg] ?: 0L) + bytes
            }
        }

        val candidates = ArrayList<SmartInsight.AnomalySpike>()
        for ((pkg, todayBytes) in todayCombined) {
            if (todayBytes < MIN_ANOMALY_TODAY_BYTES) continue
            if (pkg in perAppLimits) continue

            var priorSum = 0L
            var priorCount = 0
            for ((day, appMap) in history.appBytesByDay) {
                if (day == todayKey) continue
                val b = appMap[pkg] ?: 0L
                if (b > 0L) {
                    priorSum += b
                    priorCount++
                }
            }
            if (priorCount < MIN_ANOMALY_PRIOR_DAYS || priorSum <= 0L) continue

            val priorAvg = priorSum.toDouble() / priorCount.toDouble()
            val ratio = todayBytes.toDouble() / priorAvg
            if (ratio < MIN_ANOMALY_MULTIPLIER) continue

            val desc = descriptorsByPackage[pkg]
            val category = desc?.category ?: AppCategory.TOOLS
            val insight = SmartInsight.AnomalySpike(
                packageName = pkg,
                appName = desc?.displayName?.takeIf { it.isNotBlank() } ?: pkg,
                todayBytes = todayBytes,
                multiplierRounded = ratio.toInt().coerceAtLeast(2),
                suggestedCapMbps = SmartConsumptionAnalyzer.suggestedCapMbpsFor(category),
            )
            if (insight.id !in dismissedIds) {
                candidates += insight
            }
        }

        return candidates.maxByOrNull { it.todayBytes }
    }

    fun encodeAppHistory(appBytesByDay: Map<String, Map<String, Long>>): Set<String> {
        val keepDays = pruneDays(appBytesByDay.keys)
        val out = LinkedHashSet<String>()
        for (day in keepDays) {
            val topApps = appBytesByDay[day].orEmpty()
                .entries
                .filter { it.key.isNotBlank() && it.value > 0L }
                .sortedByDescending { it.value }
                .take(MAX_APPS_PER_DAY)
            for ((pkg, bytes) in topApps) {
                out += "$day|$pkg|$bytes"
            }
        }
        return out
    }

    fun decodeAppHistory(raw: Set<String>?): Map<String, Map<String, Long>> {
        if (raw.isNullOrEmpty()) return emptyMap()
        val result = LinkedHashMap<String, MutableMap<String, Long>>()
        for (entry in raw) {
            val parts = entry.split('|')
            if (parts.size != 3) continue
            val day = parts[0]
            val pkg = parts[1]
            val bytes = parts[2].toLongOrNull() ?: continue
            if (day.length == 8 && pkg.isNotBlank() && bytes > 0L) {
                val map = result.getOrPut(day) { LinkedHashMap() }
                map[pkg] = (map[pkg] ?: 0L) + bytes
            }
        }
        return result
    }

    fun encodeCellularHistory(cellularByDay: Map<String, Long>): Set<String> {
        val keepDays = pruneDays(cellularByDay.keys)
        return keepDays.mapNotNull { day ->
            val bytes = cellularByDay[day] ?: 0L
            if (bytes > 0L) "$day|$bytes" else null
        }.toSet()
    }

    fun decodeCellularHistory(raw: Set<String>?): Map<String, Long> {
        if (raw.isNullOrEmpty()) return emptyMap()
        val result = LinkedHashMap<String, Long>(raw.size)
        for (entry in raw) {
            val parts = entry.split('|')
            if (parts.size != 2) continue
            val day = parts[0]
            val bytes = parts[1].toLongOrNull() ?: continue
            if (day.length == 8 && bytes > 0L) {
                result[day] = (result[day] ?: 0L) + bytes
            }
        }
        return result
    }
}

class DailyUsageStore(private val context: Context) {

    private object Keys {
        val APP_BYTES_BY_DAY = stringSetPreferencesKey("app_bytes_by_day_v1")
        val WIFI_BYTES_BY_DAY = stringSetPreferencesKey("wifi_bytes_by_day_v1")
        val CELLULAR_BYTES_BY_DAY = stringSetPreferencesKey("cellular_bytes_by_day_v1")
    }

    val historyFlow: Flow<DailyUsageHistory> = context.dailyUsageDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            DailyUsageHistory(
                appBytesByDay = DailyUsageAnalyzer.decodeAppHistory(prefs[Keys.APP_BYTES_BY_DAY]),
                wifiBytesByDay = DailyUsageAnalyzer.decodeCellularHistory(prefs[Keys.WIFI_BYTES_BY_DAY]),
                cellularBytesByDay = DailyUsageAnalyzer.decodeCellularHistory(prefs[Keys.CELLULAR_BYTES_BY_DAY]),
            )
        }

    suspend fun recordSessionUsage(
        appBytes: Map<String, Long>,
        cellularBytes: Long,
        wifiBytes: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (appBytes.isEmpty() && cellularBytes <= 0L && wifiBytes <= 0L) return
        val todayKey = DailyUsageAnalyzer.dayKeyForEpochMs(nowMs)
        context.dailyUsageDataStore.edit { prefs ->
            if (appBytes.isNotEmpty()) {
                val decoded = DailyUsageAnalyzer.decodeAppHistory(prefs[Keys.APP_BYTES_BY_DAY])
                    .mapValues { it.value.toMutableMap() }
                    .toMutableMap()
                val dayMap = decoded.getOrPut(todayKey) { LinkedHashMap() }
                for ((pkg, bytes) in appBytes) {
                    if (pkg.isNotBlank() && bytes > 0L) {
                        dayMap[pkg] = (dayMap[pkg] ?: 0L) + bytes
                    }
                }
                prefs[Keys.APP_BYTES_BY_DAY] = DailyUsageAnalyzer.encodeAppHistory(decoded)
            }
            if (wifiBytes > 0L) {
                val wifiDecoded = DailyUsageAnalyzer.decodeCellularHistory(prefs[Keys.WIFI_BYTES_BY_DAY])
                    .toMutableMap()
                wifiDecoded[todayKey] = (wifiDecoded[todayKey] ?: 0L) + wifiBytes
                prefs[Keys.WIFI_BYTES_BY_DAY] = DailyUsageAnalyzer.encodeCellularHistory(wifiDecoded)
            }
            if (cellularBytes > 0L) {
                val cellDecoded = DailyUsageAnalyzer.decodeCellularHistory(prefs[Keys.CELLULAR_BYTES_BY_DAY])
                    .toMutableMap()
                cellDecoded[todayKey] = (cellDecoded[todayKey] ?: 0L) + cellularBytes
                prefs[Keys.CELLULAR_BYTES_BY_DAY] = DailyUsageAnalyzer.encodeCellularHistory(cellDecoded)
            }
        }
    }
}
