package com.shehabgo.speedinternet.core.network

import androidx.compose.runtime.Immutable
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppInfo
import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.model.AppRuleScope
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.ScenarioCustomAppsConfig
import com.shehabgo.speedinternet.core.model.SmartModeIcon
import com.shehabgo.speedinternet.core.model.SmartModeNetworkTrigger
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class SmartScenario {
    DATA_SAVER,
    GAMING_PING,
    NIGHT_SLEEP,
}

fun ScenarioCustomAppsConfig.packagesFor(scenario: SmartScenario): Set<String>? = when (scenario) {
    SmartScenario.DATA_SAVER -> dataSaverPackages
    SmartScenario.GAMING_PING -> gamingPackages
    SmartScenario.NIGHT_SLEEP -> nightPackages
}

@Immutable
data class SmartScenarioPlan(
    val scenario: SmartScenario? = null,
    val modeId: String = scenario?.name ?: "",
    val activeLimit: SpeedLimitConfig,
    val perAppUpdates: Map<String, LimitPair>,
    val networkScope: AppRuleScope = AppRuleScope.ALL,
    val enableVideoSaver: Boolean,
)

/**
 * Pure builder for Smart Scenarios & Custom Modes. Supports automatic category-based discovery
 * for uncustomized built-in modes, exact per-app speed overrides, custom network scopes,
 * and lightweight time-window schedule evaluation helpers.
 */
object SmartScenarioEngine {
    const val BPS_300K_DL = 300L * 125L
    const val BPS_300K_UL = 150L * 125L
    const val BPS_1M_DL = 1L * SpeedUnit.BYTES_PER_MBIT
    const val BPS_1M_UL = 500L * 125L
    const val BPS_2M_DL = 2L * SpeedUnit.BYTES_PER_MBIT
    const val BPS_2M_UL = 1L * SpeedUnit.BYTES_PER_MBIT
    const val BPS_4M_DL = 4L * SpeedUnit.BYTES_PER_MBIT
    const val BPS_4M_UL = 2L * SpeedUnit.BYTES_PER_MBIT

    fun defaultProfileFor(scenario: SmartScenario): SmartModeProfile = when (scenario) {
        SmartScenario.DATA_SAVER -> SmartModeProfile(
            id = scenario.name,
            builtInScenario = scenario,
            icon = SmartModeIcon.LEAF,
            globalLimit = SpeedLimitConfig(
                downloadBytesPerSec = BPS_4M_DL,
                uploadBytesPerSec = BPS_4M_UL,
                presetId = "data_saver",
            ),
            defaultAppLimit = LimitPair(BPS_2M_DL, BPS_2M_UL),
            useCustomApps = false,
            networkScope = AppRuleScope.ALL,
            enableVideoSaver = true,
            scheduleEnabled = false,
            scheduleStartMinute = 0,
            scheduleEndMinute = 7 * 60,
            networkTrigger = SmartModeNetworkTrigger.NONE,
            lockManualControls = true,
            isCustomized = false,
        )

        SmartScenario.GAMING_PING -> SmartModeProfile(
            id = scenario.name,
            builtInScenario = scenario,
            icon = SmartModeIcon.BOLT,
            globalLimit = SpeedLimitConfig(
                downloadBytesPerSec = BPS_300K_DL,
                uploadBytesPerSec = BPS_300K_UL,
                presetId = "ultra_saver_300k",
            ),
            defaultAppLimit = LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED),
            useCustomApps = false,
            networkScope = AppRuleScope.ALL,
            enableVideoSaver = true,
            scheduleEnabled = false,
            scheduleStartMinute = 20 * 60,
            scheduleEndMinute = 23 * 60,
            networkTrigger = SmartModeNetworkTrigger.NONE,
            lockManualControls = true,
            isCustomized = false,
        )

        SmartScenario.NIGHT_SLEEP -> SmartModeProfile(
            id = scenario.name,
            builtInScenario = scenario,
            icon = SmartModeIcon.SHIELD,
            globalLimit = SpeedLimitConfig(
                downloadBytesPerSec = BPS_300K_DL,
                uploadBytesPerSec = BPS_300K_UL,
                presetId = "ultra_saver_300k",
            ),
            defaultAppLimit = LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED),
            useCustomApps = false,
            networkScope = AppRuleScope.ALL,
            enableVideoSaver = true,
            scheduleEnabled = false,
            scheduleStartMinute = 0,
            scheduleEndMinute = 7 * 60,
            networkTrigger = SmartModeNetworkTrigger.NONE,
            lockManualControls = true,
            isCustomized = false,
        )
    }

    fun resolveDefaultPackages(
        scenario: SmartScenario,
        installedApps: List<AppInfo>,
        categorize: (AppInfo) -> AppCategory,
    ): Set<String> {
        val result = LinkedHashSet<String>()
        for (app in installedApps) {
            val cat = categorize(app)
            val include = when (scenario) {
                SmartScenario.DATA_SAVER -> cat == AppCategory.MEDIA || cat == AppCategory.SOCIAL
                SmartScenario.GAMING_PING -> cat == AppCategory.GAMES
                SmartScenario.NIGHT_SLEEP -> cat == AppCategory.MEDIA
            }
            if (include) result += app.packageName
        }
        return result
    }

    /**
     * Resolves default app->limit pairs for a built-in scenario when the user hasn't customized apps yet.
     */
    fun resolveDefaultAppLimits(
        scenario: SmartScenario,
        installedApps: List<AppInfo>,
        categorize: (AppInfo) -> AppCategory,
    ): Map<String, LimitPair> {
        val updates = LinkedHashMap<String, LimitPair>()
        when (scenario) {
            SmartScenario.DATA_SAVER -> {
                for (app in installedApps) {
                    when (categorize(app)) {
                        AppCategory.MEDIA -> updates[app.packageName] = LimitPair(BPS_2M_DL, BPS_2M_UL)
                        AppCategory.SOCIAL -> updates[app.packageName] = LimitPair(BPS_1M_DL, BPS_1M_UL)
                        else -> Unit
                    }
                }
            }

            SmartScenario.GAMING_PING -> {
                for (app in installedApps) {
                    if (categorize(app) == AppCategory.GAMES) {
                        updates[app.packageName] = LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED)
                    }
                }
            }

            SmartScenario.NIGHT_SLEEP -> {
                for (app in installedApps) {
                    when (categorize(app)) {
                        AppCategory.MEDIA -> updates[app.packageName] = LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED)
                        AppCategory.SOCIAL -> updates[app.packageName] = LimitPair(BPS_1M_DL, BPS_1M_UL)
                        else -> Unit
                    }
                }
            }
        }
        return updates
    }

    /**
     * Builds an executable [SmartScenarioPlan] from a full [SmartModeProfile] (built-in or custom).
     */
    fun buildPlan(
        profile: SmartModeProfile,
        installedApps: List<AppInfo>,
        categorize: (AppInfo) -> AppCategory,
    ): SmartScenarioPlan {
        val updates = if (profile.useCustomApps || profile.isCustomMode) {
            LinkedHashMap(profile.appOverrides)
        } else {
            val scenario = profile.builtInScenario ?: SmartScenario.DATA_SAVER
            LinkedHashMap(resolveDefaultAppLimits(scenario, installedApps, categorize))
        }
        return SmartScenarioPlan(
            scenario = profile.builtInScenario,
            modeId = profile.id,
            activeLimit = profile.globalLimit,
            perAppUpdates = updates,
            networkScope = profile.networkScope,
            enableVideoSaver = profile.enableVideoSaver,
        )
    }

    /**
     * Legacy overload retained for backward compatibility and existing tests.
     */
    fun buildPlan(
        scenario: SmartScenario,
        installedApps: List<AppInfo>,
        categorize: (AppInfo) -> AppCategory,
        customPackages: Set<String>? = null,
    ): SmartScenarioPlan {
        val categoryByPkg = HashMap<String, AppCategory>(installedApps.size)
        for (app in installedApps) {
            categoryByPkg[app.packageName] = categorize(app)
        }
        val targetPackages = customPackages ?: resolveDefaultPackages(scenario, installedApps, categorize)
        val updates = LinkedHashMap<String, LimitPair>()

        return when (scenario) {
            SmartScenario.DATA_SAVER -> {
                for (pkg in targetPackages) {
                    val cat = categoryByPkg[pkg] ?: AppCategory.TOOLS
                    updates[pkg] = if (cat == AppCategory.MEDIA) {
                        LimitPair(BPS_2M_DL, BPS_2M_UL)
                    } else {
                        LimitPair(BPS_1M_DL, BPS_1M_UL)
                    }
                }
                SmartScenarioPlan(
                    scenario = scenario,
                    modeId = scenario.name,
                    activeLimit = SpeedLimitConfig(
                        downloadBytesPerSec = BPS_4M_DL,
                        uploadBytesPerSec = BPS_4M_UL,
                        presetId = "data_saver",
                    ),
                    perAppUpdates = updates,
                    networkScope = AppRuleScope.ALL,
                    enableVideoSaver = true,
                )
            }

            SmartScenario.GAMING_PING -> {
                for (pkg in targetPackages) {
                    updates[pkg] = LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED)
                }
                SmartScenarioPlan(
                    scenario = scenario,
                    modeId = scenario.name,
                    activeLimit = SpeedLimitConfig(
                        downloadBytesPerSec = BPS_300K_DL,
                        uploadBytesPerSec = BPS_300K_UL,
                        presetId = "ultra_saver_300k",
                    ),
                    perAppUpdates = updates,
                    networkScope = AppRuleScope.ALL,
                    enableVideoSaver = true,
                )
            }

            SmartScenario.NIGHT_SLEEP -> {
                for (pkg in targetPackages) {
                    updates[pkg] = LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED)
                }
                if (customPackages == null) {
                    for (app in installedApps) {
                        if (categoryByPkg[app.packageName] == AppCategory.SOCIAL && app.packageName !in updates) {
                            updates[app.packageName] = LimitPair(BPS_1M_DL, BPS_1M_UL)
                        }
                    }
                }
                SmartScenarioPlan(
                    scenario = scenario,
                    modeId = scenario.name,
                    activeLimit = SpeedLimitConfig(
                        downloadBytesPerSec = BPS_300K_DL,
                        uploadBytesPerSec = BPS_300K_UL,
                        presetId = "ultra_saver_300k",
                    ),
                    perAppUpdates = updates,
                    networkScope = AppRuleScope.ALL,
                    enableVideoSaver = true,
                )
            }
        }
    }

    /**
     * Checks whether [nowMinuteOfDay] (0..1439) falls inside [startMinute, endMinute),
     * supporting both same-day windows (e.g., 09:00..17:00) and overnight windows (e.g., 23:00..07:00).
     */
    fun isTimeWithinSchedule(
        nowMinuteOfDay: Int,
        startMinute: Int,
        endMinute: Int,
    ): Boolean {
        val now = nowMinuteOfDay.coerceIn(0, 1439)
        val start = startMinute.coerceIn(0, 1439)
        val end = endMinute.coerceIn(0, 1439)
        if (start == end) return false
        return if (start < end) {
            now in start until end
        } else {
            now >= start || now < end
        }
    }

    /**
     * Computes the next strictly-future epoch millis when local clock hits [targetMinuteOfDay].
     */
    fun computeNextTransitionEpochMs(
        nowEpochMs: Long,
        targetMinuteOfDay: Int,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long {
        val clamped = targetMinuteOfDay.coerceIn(0, 1439)
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, clamped / 60)
            set(Calendar.MINUTE, clamped % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowEpochMs) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun currentMinuteOfDay(
        nowEpochMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowEpochMs }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1439)
        return String.format(Locale.ROOT, "%02d:%02d", clamped / 60, clamped % 60)
    }
}

/**
 * Single source of truth for Smart Mode lock state and effective global speed priority:
 * 1. Data Budget Guard (applied on top as safety ceiling)
 * 2. Active Smart Mode (locks & overrides per-network profiles when matching scope)
 * 3. Auto Mode (manual speed + per-network profiles + personal app rules)
 */
object SmartModePolicy {
    fun hasActiveMode(prefs: AppPreferences): Boolean =
        prefs.activeSmartModeId != null || prefs.activeSmartScenario != null

    fun isModeLockActive(prefs: AppPreferences): Boolean =
        hasActiveMode(prefs) && (activeModeProfile(prefs)?.lockManualControls ?: true)

    fun activeModeProfile(prefs: AppPreferences): SmartModeProfile? {
        val id = prefs.activeSmartModeId ?: prefs.activeSmartScenario?.name ?: return null
        return prefs.smartModesConfig.findById(id)
    }

    fun appliesToTransport(scope: AppRuleScope, transport: NetworkTransport): Boolean = when (scope) {
        AppRuleScope.ALL -> true
        AppRuleScope.WIFI -> transport == NetworkTransport.WIFI
        AppRuleScope.CELLULAR -> transport == NetworkTransport.CELLULAR
    }

    fun isModeActiveOnTransport(prefs: AppPreferences, transport: NetworkTransport): Boolean {
        if (!hasActiveMode(prefs)) return false
        val scope = activeModeProfile(prefs)?.networkScope ?: AppRuleScope.ALL
        return appliesToTransport(scope, transport)
    }

    fun isModeEnforcedOn(prefs: AppPreferences, transport: NetworkTransport): Boolean {
        if (!isModeActiveOnTransport(prefs, transport)) return false
        return activeModeProfile(prefs)?.lockManualControls ?: true
    }

    fun isModeInStandby(prefs: AppPreferences, transport: NetworkTransport): Boolean =
        hasActiveMode(prefs) && !isModeActiveOnTransport(prefs, transport)

    fun lockedScope(prefs: AppPreferences): AppRuleScope? {
        if (!hasActiveMode(prefs)) return null
        val profile = activeModeProfile(prefs)
        if (profile != null && !profile.lockManualControls) return null
        return profile?.networkScope ?: AppRuleScope.ALL
    }

    fun isNetworkCardLocked(prefs: AppPreferences, targetTransport: NetworkTransport): Boolean {
        val scope = lockedScope(prefs) ?: return false
        return appliesToTransport(scope, targetTransport)
    }

    fun resolveBaseGlobalLimit(
        prefs: AppPreferences,
        transport: NetworkTransport,
    ): SpeedLimitConfig {
        if (isModeActiveOnTransport(prefs, transport)) {
            return activeModeProfile(prefs)?.globalLimit ?: prefs.activeLimit
        }
        val personalFallback = prefs.baselineActiveLimit ?: prefs.activeLimit
        return if (!prefs.networkProfiles.usePerNetworkProfiles) {
            personalFallback
        } else {
            when (transport) {
                NetworkTransport.WIFI -> prefs.networkProfiles.wifiLimit
                NetworkTransport.CELLULAR -> prefs.networkProfiles.cellularLimit
                NetworkTransport.OTHER, NetworkTransport.NONE -> personalFallback
            }
        }
    }

    fun resolveEffectiveVideoSaver(
        prefs: AppPreferences,
        transport: NetworkTransport,
    ): Boolean {
        if (isModeActiveOnTransport(prefs, transport)) {
            return activeModeProfile(prefs)?.enableVideoSaver ?: prefs.blockQuicUdp443
        }
        return prefs.baselineBlockQuicUdp443 ?: prefs.blockQuicUdp443
    }
}
