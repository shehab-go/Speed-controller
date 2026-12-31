package com.shehabgo.speedinternet.core.model

import androidx.compose.runtime.Immutable
import com.shehabgo.speedinternet.core.network.SmartScenario

/**
 * Units supported when displaying and configuring bandwidth limits.
 */
enum class SpeedUnit {
    KB_PER_SEC,
    MB_PER_SEC,
    MBPS,
    ;

    fun toBytesPerSec(value: Double): Long {
        if (value <= 0.0) return UNLIMITED
        val bytes = when (this) {
            KB_PER_SEC -> value * BYTES_PER_KB
            MB_PER_SEC -> value * BYTES_PER_MB
            MBPS -> value * BYTES_PER_MBIT
        }
        return bytes.toLong().coerceAtLeast(MIN_LIMIT_BYTES_PER_SEC)
    }

    fun fromBytesPerSec(bytesPerSec: Long): Double {
        if (bytesPerSec <= 0L) return 0.0
        return when (this) {
            KB_PER_SEC -> bytesPerSec.toDouble() / BYTES_PER_KB
            MB_PER_SEC -> bytesPerSec.toDouble() / BYTES_PER_MB
            MBPS -> bytesPerSec.toDouble() / BYTES_PER_MBIT
        }
    }

    companion object {
        const val UNLIMITED = 0L
        const val BLOCKED = 1L
        const val MIN_LIMIT_BYTES_PER_SEC = 8_192L // 8 KB/s floor to keep TCP/TLS alive
        const val BYTES_PER_KB = 1_024L
        const val BYTES_PER_MB = 1_024L * 1_024L
        const val BYTES_PER_MBIT = 125_000L
    }
}

enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
) {
    SYSTEM("system", "", "System Default"),
    ARABIC("ar", "العربية", "Arabic"),
    ENGLISH("en", "English", "English"),
    SPANISH("es", "Español", "Spanish"),
    PORTUGUESE_BR("pt-BR", "Português (Brasil)", "Portuguese"),
    FRENCH("fr", "Français", "French"),
    GERMAN("de", "Deutsch", "German"),
    TURKISH("tr", "Türkçe", "Turkish"),
    RUSSIAN("ru", "Русский", "Russian"),
    HINDI("hi", "हिन्दी", "Hindi"),
    INDONESIAN("id", "Bahasa Indonesia", "Indonesian"),
    URDU("ur", "اردو", "Urdu"),
    PERSIAN("fa", "فارسی", "Persian"),
    BENGALI("bn", "বাংলা", "Bengali"),
    ITALIAN("it", "Italiano", "Italian"),
    VIETNAMESE("vi", "Tiếng Việt", "Vietnamese"),
    FILIPINO("fil", "Filipino", "Filipino"),
    MALAY("ms", "Bahasa Melayu", "Malay"),
    THAI("th", "ไทย", "Thai"),
    POLISH("pl", "Polski", "Polish"),
    JAPANESE("ja", "日本語", "Japanese"),
    KOREAN("ko", "한국어", "Korean"),
    CHINESE_SIMPLIFIED("zh-CN", "简体中文", "Chinese (Simplified)"),
    ;

    companion object {
        val selectableLanguages: List<AppLanguage> = entries.filter { it != SYSTEM }

        fun fromCode(code: String?): AppLanguage {
            if (code.isNullOrBlank()) return SYSTEM
            val normalized = code.trim().replace('_', '-').lowercase(java.util.Locale.ROOT)
            val mapped = when {
                normalized == "in" || normalized.startsWith("in-") -> "id"
                normalized == "tl" || normalized.startsWith("tl-") -> "fil"
                normalized.startsWith("pt") -> "pt-br"
                normalized.startsWith("zh") -> "zh-cn"
                else -> normalized
            }
            return entries.firstOrNull { it.code.equals(mapped, ignoreCase = true) }
                ?: entries.firstOrNull {
                    it != SYSTEM && mapped.substringBefore('-').equals(
                        it.code.substringBefore('-'),
                        ignoreCase = true,
                    )
                }
                ?: SYSTEM
        }
    }
}

enum class ThemeMode(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        fun fromCode(code: String?): ThemeMode {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SYSTEM
        }
    }
}

enum class NetworkTransport {
    WIFI,
    CELLULAR,
    OTHER,
    NONE,
}

enum class AppFilterMode {
    ALL_APPS,
    ONLY_SELECTED,
    EXCLUDE_SELECTED,
}

enum class VpnErrorType {
    PERMISSION_DENIED,
    REVOKED_BY_SYSTEM_OR_OTHER_VPN,
    TUN_ESTABLISH_FAILED,
    NATIVE_ENGINE_FAILED,
    FOREGROUND_START_NOT_ALLOWED,
}

@Immutable
data class SpeedLimitConfig(
    val downloadBytesPerSec: Long = SpeedUnit.UNLIMITED,
    val uploadBytesPerSec: Long = SpeedUnit.UNLIMITED,
    val presetId: String? = PRESET_UNLIMITED_ID,
) {
    val isBlocked: Boolean
        get() = downloadBytesPerSec == SpeedUnit.BLOCKED || uploadBytesPerSec == SpeedUnit.BLOCKED

    val isThrottled: Boolean
        get() = downloadBytesPerSec > 0L || uploadBytesPerSec > 0L

    companion object {
        const val PRESET_UNLIMITED_ID = "unlimited"
        const val PRESET_BLOCKED_ID = "blocked"
        const val PRESET_CUSTOM_ID = "custom"
    }
}

@Immutable
data class SpeedPreset(
    val id: String,
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long,
) {
    companion object {
        val defaults: List<SpeedPreset> = listOf(
            SpeedPreset(
                id = SpeedLimitConfig.PRESET_UNLIMITED_ID,
                downloadBytesPerSec = 0L,
                uploadBytesPerSec = 0L,
            ),
            SpeedPreset(
                id = "ultra_saver_300k",
                downloadBytesPerSec = 300L * 125L, // 300 Kbps (Fast.com standard)
                uploadBytesPerSec = 150L * 125L,   // 150 Kbps
            ),
            SpeedPreset(
                id = "ultra_light",
                downloadBytesPerSec = 1L * 125_000L, // 1 Mbps (Fast.com standard)
                uploadBytesPerSec = 62_500L,         // 0.5 Mbps
            ),
            SpeedPreset(
                id = "social_lite",
                downloadBytesPerSec = 2L * 125_000L, // 2 Mbps
                uploadBytesPerSec = 125_000L,        // 1 Mbps
            ),
            SpeedPreset(
                id = "data_saver",
                downloadBytesPerSec = 4L * 125_000L, // 4 Mbps
                uploadBytesPerSec = 250_000L,        // 2 Mbps
            ),
            SpeedPreset(
                id = "sd_stream",
                downloadBytesPerSec = 8L * 125_000L, // 8 Mbps
                uploadBytesPerSec = 375_000L,        // 3 Mbps
            ),
            SpeedPreset(
                id = "hd_cap",
                downloadBytesPerSec = 15L * 125_000L, // 15 Mbps
                uploadBytesPerSec = 625_000L,         // 5 Mbps
            ),
            SpeedPreset(
                id = "ultra_turbo",
                downloadBytesPerSec = 25L * 125_000L, // 25 Mbps
                uploadBytesPerSec = 1_562_500L,       // 12.5 Mbps
            ),
        )
    }
}

@Immutable
sealed interface VpnConnectionState {
    data object Disconnected : VpnConnectionState
    data object Connecting : VpnConnectionState
    data class Connected(
        val connectedSinceEpochMs: Long,
        val networkTransport: NetworkTransport,
        val activeDownloadLimitBytesPerSec: Long,
        val activeUploadLimitBytesPerSec: Long,
    ) : VpnConnectionState

    data object Disconnecting : VpnConnectionState
    data class Error(val errorType: VpnErrorType) : VpnConnectionState

    val isTransitioning: Boolean
        get() = this is Connecting || this is Disconnecting

    val isActive: Boolean
        get() = this is Connected
}

@Immutable
data class SpeedHistory(
    val downloadSamplesBytesPerSec: List<Long> = emptyList(),
    val uploadSamplesBytesPerSec: List<Long> = emptyList(),
)

@Immutable
data class UidTrafficSample(
    val uid: Int,
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long,
    val downloadedBytes: Long,
    val uploadedBytes: Long,
    val isActiveNow: Boolean = true,
) {
    val totalBytes: Long
        get() = downloadedBytes + uploadedBytes

    val combinedBytesPerSec: Long
        get() = downloadBytesPerSec + uploadBytesPerSec
}

@Immutable
data class TrafficSnapshot(
    val downloadSpeedBytesPerSec: Long = 0L,
    val uploadSpeedBytesPerSec: Long = 0L,
    val totalDownloadedBytes: Long = 0L,
    val totalUploadedBytes: Long = 0L,
    val activeTcpSessions: Int = 0,
    val activeUdpSessions: Int = 0,
    val droppedUdpPackets: Long = 0L,
    val history: SpeedHistory = SpeedHistory(),
    val activeUidTraffic: List<UidTrafficSample> = emptyList(),
)

@Immutable
data class LastSessionSummary(
    val durationMs: Long,
    val totalDownloadedBytes: Long,
    val totalUploadedBytes: Long,
    val endedAtEpochMs: Long,
)

@Immutable
data class AppInfo(
    val packageName: String,
    val uid: Int,
    val displayName: String,
    val isSystemApp: Boolean,
    val systemCategory: Int = -1,
    val hasInternetPermission: Boolean = true,
)

enum class AppCategory {
    ALL,
    SOCIAL,
    MEDIA,
    GAMES,
    TOOLS,
    SYSTEM,
}

enum class AppRuleScope {
    ALL,
    WIFI,
    CELLULAR,
}

@Immutable
data class PerAppLimitsSnapshot(
    val unified: Map<String, LimitPair> = emptyMap(),
    val wifi: Map<String, LimitPair> = emptyMap(),
    val cellular: Map<String, LimitPair> = emptyMap(),
)

/**
 * Pure helper managing unified ("All Networks") vs split ("Wi-Fi" / "Mobile Data")
 * per-app speed rules with safe promotion so splitting one network never drops the other.
 */
object PerAppNetworkRules {
    fun applyRuleUpdate(
        snapshot: PerAppLimitsSnapshot,
        packageName: String,
        scope: AppRuleScope,
        limit: LimitPair?,
    ): PerAppLimitsSnapshot {
        val unified = snapshot.unified.toMutableMap()
        val wifi = snapshot.wifi.toMutableMap()
        val cellular = snapshot.cellular.toMutableMap()

        when (scope) {
            AppRuleScope.ALL -> {
                wifi.remove(packageName)
                cellular.remove(packageName)
                if (limit == null) {
                    unified.remove(packageName)
                } else {
                    unified[packageName] = limit
                }
            }

            AppRuleScope.WIFI -> {
                val previousUnified = unified.remove(packageName)
                if (previousUnified != null && packageName !in cellular) {
                    cellular[packageName] = previousUnified
                }
                if (limit == null) {
                    wifi.remove(packageName)
                } else {
                    wifi[packageName] = limit
                }
            }

            AppRuleScope.CELLULAR -> {
                val previousUnified = unified.remove(packageName)
                if (previousUnified != null && packageName !in wifi) {
                    wifi[packageName] = previousUnified
                }
                if (limit == null) {
                    cellular.remove(packageName)
                } else {
                    cellular[packageName] = limit
                }
            }
        }

        return PerAppLimitsSnapshot(
            unified = unified,
            wifi = wifi,
            cellular = cellular,
        )
    }

    fun applyBatchUpdate(
        snapshot: PerAppLimitsSnapshot,
        updates: Map<String, LimitPair?>,
        scope: AppRuleScope,
    ): PerAppLimitsSnapshot {
        var current = snapshot
        for ((pkg, limit) in updates) {
            current = applyRuleUpdate(current, pkg, scope, limit)
        }
        return current
    }
}

@Immutable
data class AppThrottleRule(
    val packageName: String,
    val uid: Int,
    val displayName: String,
    val isSystemApp: Boolean,
    val isSelected: Boolean,
    val category: AppCategory = AppCategory.TOOLS,
    val customDownloadBytesPerSec: Long? = null,
    val customUploadBytesPerSec: Long? = null,
    val unifiedLimit: LimitPair? = null,
    val wifiLimit: LimitPair? = null,
    val cellularLimit: LimitPair? = null,
) {
    val isBlocked: Boolean
        get() = customDownloadBytesPerSec == SpeedUnit.BLOCKED ||
            customUploadBytesPerSec == SpeedUnit.BLOCKED

    val isUnlimitedOverride: Boolean
        get() = customDownloadBytesPerSec == SpeedUnit.UNLIMITED &&
            customUploadBytesPerSec == SpeedUnit.UNLIMITED

    val hasCustomCap: Boolean
        get() = customDownloadBytesPerSec != null && !isBlocked && !isUnlimitedOverride

    val hasNetworkSplit: Boolean
        get() = wifiLimit != null || cellularLimit != null

    val hasAnyCustomRule: Boolean
        get() = hasNetworkSplit || unifiedLimit != null || customDownloadBytesPerSec != null || isBlocked || isUnlimitedOverride
}

@Immutable
data class LimitPair(
    val downloadBytesPerSec: Long = SpeedUnit.UNLIMITED,
    val uploadBytesPerSec: Long = SpeedUnit.UNLIMITED,
)

@Immutable
data class PerAppLimitOverride(
    val packageName: String,
    val uid: Int,
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long,
)

@Immutable
data class NetworkProfileRules(
    val usePerNetworkProfiles: Boolean = false,
    val wifiLimit: SpeedLimitConfig = SpeedLimitConfig(
        downloadBytesPerSec = 8L * SpeedUnit.BYTES_PER_MBIT,
        uploadBytesPerSec = 3L * SpeedUnit.BYTES_PER_MBIT,
        presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
    ),
    val cellularLimit: SpeedLimitConfig = SpeedLimitConfig(
        downloadBytesPerSec = 2L * SpeedUnit.BYTES_PER_MBIT,
        uploadBytesPerSec = 1L * SpeedUnit.BYTES_PER_MBIT,
        presetId = "social_lite",
    ),
    val wifiAutoModeId: String? = null,
    val cellularAutoModeId: String? = null,
) {
    fun autoModeIdFor(transport: NetworkTransport): String? = when (transport) {
        NetworkTransport.WIFI -> wifiAutoModeId
        NetworkTransport.CELLULAR -> cellularAutoModeId
        else -> null
    }
}

@Immutable
data class ScenarioCustomAppsConfig(
    val dataSaverPackages: Set<String>? = null,
    val gamingPackages: Set<String>? = null,
    val nightPackages: Set<String>? = null,
) {
    val customizedCount: Int
        get() = listOf(dataSaverPackages, gamingPackages, nightPackages).count { it != null }
}

@Immutable
data class AppPreferences(
    val hasCompletedOnboarding: Boolean = false,
    val hasAcceptedVpnDisclosure: Boolean = false,
    val isVideoSaverDismissed: Boolean = false,
    val activeLimit: SpeedLimitConfig = SpeedLimitConfig(
        downloadBytesPerSec = 4L * SpeedUnit.BYTES_PER_MBIT,
        uploadBytesPerSec = 2L * SpeedUnit.BYTES_PER_MBIT,
        presetId = "data_saver",
    ),
    val filterMode: AppFilterMode = AppFilterMode.ALL_APPS,
    val selectedPackages: Set<String> = emptySet(),
    val perAppLimits: Map<String, LimitPair> = emptyMap(),
    val perAppWifiLimits: Map<String, LimitPair> = emptyMap(),
    val perAppCellularLimits: Map<String, LimitPair> = emptyMap(),
    val networkProfiles: NetworkProfileRules = NetworkProfileRules(),
    val blockQuicUdp443: Boolean = true,
    val markVpnAsMetered: Boolean = true,
    val showStandbyNotification: Boolean = false,
    val isQuickTileAdded: Boolean = false,
    val dailyWifiBudgetMb: Int = 0,
    val dailyCellularBudgetMb: Int = 0,
    val wifiBudget: NetworkBudgetConfig = NetworkBudgetConfig(),
    val cellularBudget: NetworkBudgetConfig = NetworkBudgetConfig(),
    val scenarioCustomApps: ScenarioCustomAppsConfig = ScenarioCustomAppsConfig(),
    val smartModesConfig: SmartModesConfig = SmartModesConfig(),
    val activeSmartScenario: SmartScenario? = null,
    val activeSmartModeId: String? = null,
    val activeModeTriggerSource: SmartModeTriggerSource = SmartModeTriggerSource.MANUAL,
    val baselineActiveLimit: SpeedLimitConfig? = null,
    val baselineBlockQuicUdp443: Boolean? = null,
    val preferredUnit: SpeedUnit = SpeedUnit.MBPS,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
) {
    fun effectivePerAppLimits(transport: NetworkTransport): Map<String, LimitPair> {
        val overlay = when (transport) {
            NetworkTransport.WIFI -> perAppWifiLimits
            NetworkTransport.CELLULAR -> perAppCellularLimits
            NetworkTransport.OTHER, NetworkTransport.NONE -> emptyMap()
        }
        if (overlay.isEmpty()) return perAppLimits
        if (perAppLimits.isEmpty()) return overlay
        return LinkedHashMap<String, LimitPair>(perAppLimits.size + overlay.size).apply {
            putAll(perAppLimits)
            putAll(overlay)
        }
    }

    fun allCustomizedAppPackages(): Set<String> {
        if (perAppWifiLimits.isEmpty() && perAppCellularLimits.isEmpty()) return perAppLimits.keys
        return LinkedHashSet<String>(
            perAppLimits.size + perAppWifiLimits.size + perAppCellularLimits.size,
        ).apply {
            addAll(perAppLimits.keys)
            addAll(perAppWifiLimits.keys)
            addAll(perAppCellularLimits.keys)
        }
    }

    fun perAppLimitsSnapshot(): PerAppLimitsSnapshot = PerAppLimitsSnapshot(
        unified = perAppLimits,
        wifi = perAppWifiLimits,
        cellular = perAppCellularLimits,
    )

    fun budgetConfigFor(transport: NetworkTransport): NetworkBudgetConfig = when (transport) {
        NetworkTransport.WIFI -> wifiBudget
        NetworkTransport.CELLULAR -> cellularBudget
        else -> NetworkBudgetConfig()
    }

    fun resolveAutoModeForTransport(transport: NetworkTransport): SmartModeProfile? {
        if (!networkProfiles.usePerNetworkProfiles) return null
        val modeId = networkProfiles.autoModeIdFor(transport) ?: return null
        return smartModesConfig.findById(modeId)
    }
}
