package com.shehabgo.speedinternet.core.network

import androidx.compose.runtime.Immutable
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppInfo
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.ScenarioCustomAppsConfig
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit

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
    val scenario: SmartScenario,
    val activeLimit: SpeedLimitConfig,
    val perAppUpdates: Map<String, LimitPair>,
    val enableVideoSaver: Boolean,
)

/**
 * Pure builder for one-tap Smart Scenarios. Supports automatic category-based discovery
 * by default, or exact user-customized package sets configured in Settings.
 */
object SmartScenarioEngine {
    private const val BPS_300K_DL = 300L * 125L
    private const val BPS_300K_UL = 150L * 125L
    private const val BPS_1M_DL = 1L * SpeedUnit.BYTES_PER_MBIT
    private const val BPS_1M_UL = 500L * 125L
    private const val BPS_2M_DL = 2L * SpeedUnit.BYTES_PER_MBIT
    private const val BPS_2M_UL = 1L * SpeedUnit.BYTES_PER_MBIT
    private const val BPS_4M_DL = 4L * SpeedUnit.BYTES_PER_MBIT
    private const val BPS_4M_UL = 2L * SpeedUnit.BYTES_PER_MBIT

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
                    activeLimit = SpeedLimitConfig(
                        downloadBytesPerSec = BPS_4M_DL,
                        uploadBytesPerSec = BPS_4M_UL,
                        presetId = "data_saver",
                    ),
                    perAppUpdates = updates,
                    enableVideoSaver = true,
                )
            }

            SmartScenario.GAMING_PING -> {
                for (pkg in targetPackages) {
                    updates[pkg] = LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED)
                }
                SmartScenarioPlan(
                    scenario = scenario,
                    activeLimit = SpeedLimitConfig(
                        downloadBytesPerSec = BPS_300K_DL,
                        uploadBytesPerSec = BPS_300K_UL,
                        presetId = "ultra_saver_300k",
                    ),
                    perAppUpdates = updates,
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
                    activeLimit = SpeedLimitConfig(
                        downloadBytesPerSec = BPS_300K_DL,
                        uploadBytesPerSec = BPS_300K_UL,
                        presetId = "ultra_saver_300k",
                    ),
                    perAppUpdates = updates,
                    enableVideoSaver = true,
                )
            }
        }
    }
}
