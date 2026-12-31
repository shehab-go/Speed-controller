package com.shehabgo.speedinternet.core.data

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.shehabgo.speedinternet.core.model.AppFilterMode
import com.shehabgo.speedinternet.core.model.AppLanguage
import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.model.AppRuleScope
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.NetworkBudgetCodec
import com.shehabgo.speedinternet.core.model.NetworkBudgetConfig
import com.shehabgo.speedinternet.core.model.NetworkProfileRules
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.PerAppLimitsSnapshot
import com.shehabgo.speedinternet.core.model.PerAppNetworkRules
import com.shehabgo.speedinternet.core.model.ScenarioCustomAppsConfig
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SmartModeTriggerSource
import com.shehabgo.speedinternet.core.model.SmartModesCodec
import com.shehabgo.speedinternet.core.model.SmartModesConfig
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.ThemeMode
import com.shehabgo.speedinternet.core.network.SmartScenario
import com.shehabgo.speedinternet.core.network.SmartScenarioEngine
import com.shehabgo.speedinternet.core.network.SmartScenarioPlan
import com.shehabgo.speedinternet.core.review.ReviewMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.io.IOException

private val Context.speedPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "speed_internet_prefs",
)

class SpeedPreferencesRepository(private val context: Context) {

    internal object Keys {
        val COMPLETED_ONBOARDING = booleanPreferencesKey("completed_onboarding")
        val ACCEPTED_DISCLOSURE = booleanPreferencesKey("accepted_vpn_disclosure")
        val VIDEO_SAVER_DISMISSED = booleanPreferencesKey("video_saver_dismissed")
        val ACTIVE_DL_BPS = longPreferencesKey("active_dl_bps")
        val ACTIVE_UL_BPS = longPreferencesKey("active_ul_bps")
        val ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
        val FILTER_MODE = stringPreferencesKey("filter_mode")
        val SELECTED_PACKAGES = stringSetPreferencesKey("selected_packages")
        val PER_APP_LIMITS = stringSetPreferencesKey("per_app_limits")
        val PER_APP_WIFI_LIMITS = stringSetPreferencesKey("per_app_wifi_limits")
        val PER_APP_CELLULAR_LIMITS = stringSetPreferencesKey("per_app_cellular_limits")
        val USE_PER_NETWORK = booleanPreferencesKey("use_per_network_profiles")
        val WIFI_DL_BPS = longPreferencesKey("wifi_dl_bps")
        val WIFI_UL_BPS = longPreferencesKey("wifi_ul_bps")
        val CELL_DL_BPS = longPreferencesKey("cell_dl_bps")
        val CELL_UL_BPS = longPreferencesKey("cell_ul_bps")
        val WIFI_AUTO_MODE_ID = stringPreferencesKey("wifi_auto_mode_id")
        val CELLULAR_AUTO_MODE_ID = stringPreferencesKey("cellular_auto_mode_id")
        val HAS_EXPLICIT_NETWORK_AUTO_MODES = booleanPreferencesKey("has_explicit_network_auto_modes")
        val BLOCK_QUIC_UDP_443 = booleanPreferencesKey("block_quic_udp_443")
        val MARK_VPN_METERED = booleanPreferencesKey("mark_vpn_metered")
        val SHOW_STANDBY_NOTIFICATION = booleanPreferencesKey("show_standby_notification")
        val IS_QUICK_TILE_ADDED = booleanPreferencesKey("is_quick_tile_added")
        val DAILY_WIFI_BUDGET_MB = intPreferencesKey("daily_wifi_budget_mb")
        val DAILY_CELLULAR_BUDGET_MB = intPreferencesKey("daily_cellular_budget_mb")
        val WIFI_BUDGET_CONFIG_V1 = stringPreferencesKey("wifi_budget_config_v1")
        val CELLULAR_BUDGET_CONFIG_V1 = stringPreferencesKey("cellular_budget_config_v1")
        val SCENARIO_HAS_CUSTOM_DATA_SAVER = booleanPreferencesKey("scenario_has_custom_data_saver")
        val SCENARIO_APPS_DATA_SAVER = stringSetPreferencesKey("scenario_apps_data_saver")
        val SCENARIO_HAS_CUSTOM_GAMING = booleanPreferencesKey("scenario_has_custom_gaming")
        val SCENARIO_APPS_GAMING = stringSetPreferencesKey("scenario_apps_gaming")
        val SCENARIO_HAS_CUSTOM_NIGHT = booleanPreferencesKey("scenario_has_custom_night")
        val SCENARIO_APPS_NIGHT = stringSetPreferencesKey("scenario_apps_night")
        val SMART_MODE_PROFILES = stringSetPreferencesKey("smart_mode_profiles_v1")
        val ACTIVE_SMART_SCENARIO = stringPreferencesKey("active_smart_scenario")
        val ACTIVE_SMART_MODE_ID = stringPreferencesKey("active_smart_mode_id")
        val ACTIVE_MODE_TRIGGER_SOURCE = stringPreferencesKey("active_mode_trigger_source")
        val HAS_SCENARIO_BASELINE = booleanPreferencesKey("has_scenario_baseline")
        val BASELINE_ACTIVE_DL_BPS = longPreferencesKey("baseline_active_dl_bps")
        val BASELINE_ACTIVE_UL_BPS = longPreferencesKey("baseline_active_ul_bps")
        val BASELINE_ACTIVE_PRESET_ID = stringPreferencesKey("baseline_active_preset_id")
        val BASELINE_PER_APP_LIMITS = stringSetPreferencesKey("baseline_per_app_limits")
        val BASELINE_PER_APP_WIFI_LIMITS = stringSetPreferencesKey("baseline_per_app_wifi_limits")
        val BASELINE_PER_APP_CELLULAR_LIMITS = stringSetPreferencesKey("baseline_per_app_cellular_limits")
        val BASELINE_BLOCK_QUIC = booleanPreferencesKey("baseline_block_quic")
        val PREFERRED_UNIT = stringPreferencesKey("preferred_unit")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val UPDATE_DISMISSED_VERSION_CODE = intPreferencesKey("update_dismissed_version_code")
        val UPDATE_DISMISSED_AT_MS = longPreferencesKey("update_dismissed_at_ms")
        val REVIEW_FIRST_SEEN_MS = longPreferencesKey("review_first_seen_ms")
        val REVIEW_LAUNCH_COUNT = intPreferencesKey("review_launch_count")
        val REVIEW_SUCCESSFUL_SESSIONS = intPreferencesKey("review_successful_sessions")
        val REVIEW_COMPLETED_SPEED_TESTS = intPreferencesKey("review_completed_speed_tests")
        val REVIEW_LAST_ERROR_MS = longPreferencesKey("review_last_error_ms")
        val REVIEW_LAST_PROMPT_MS = longPreferencesKey("review_last_prompt_ms")
        val REVIEW_PROMPT_COUNT = intPreferencesKey("review_prompt_count")
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val preferencesFlow: Flow<AppPreferences> = context.speedPrefsDataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs -> mapPreferences(prefs, readSystemPerAppLanguage()) }
        .distinctUntilChanged()
        .shareIn(
            scope = repoScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            replay = 1,
        )

    private fun readSystemPerAppLanguage(): AppLanguage? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val localeManager = context.getSystemService(LocaleManager::class.java) ?: return null
        val appLocales = localeManager.applicationLocales
        if (appLocales.isEmpty) return null
        val firstTag = appLocales[0]?.toLanguageTag() ?: return null
        val matched = AppLanguage.fromCode(firstTag)
        return matched.takeIf { it != AppLanguage.SYSTEM }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.COMPLETED_ONBOARDING] = completed
        }
    }

    suspend fun setVpnDisclosureAccepted(accepted: Boolean) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.ACCEPTED_DISCLOSURE] = accepted
        }
    }

    suspend fun setVideoSaverDismissed(dismissed: Boolean) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.VIDEO_SAVER_DISMISSED] = dismissed
        }
    }

    suspend fun updateActiveLimit(config: SpeedLimitConfig) {
        context.speedPrefsDataStore.edit { prefs ->
            // Restore personal per-app & QUIC rules before leaving an active Smart Mode
            // so Night Mode can never strand permanently BLOCKED apps.
            if (prefs[Keys.HAS_SCENARIO_BASELINE] == true) {
                restoreBaselinePerAppAndQuicLocked(prefs)
            }
            prefs[Keys.ACTIVE_DL_BPS] = config.downloadBytesPerSec.coerceAtLeast(0L)
            prefs[Keys.ACTIVE_UL_BPS] = config.uploadBytesPerSec.coerceAtLeast(0L)
            if (config.presetId != null) {
                prefs[Keys.ACTIVE_PRESET_ID] = config.presetId
            } else {
                prefs.remove(Keys.ACTIVE_PRESET_ID)
            }
            clearActiveScenarioLocked(prefs)
        }
    }

    suspend fun setFilterMode(mode: AppFilterMode) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.FILTER_MODE] = mode.name
        }
    }

    suspend fun toggleSelectedPackage(packageName: String) {
        context.speedPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.SELECTED_PACKAGES]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(packageName)) {
                current.remove(packageName)
            }
            prefs[Keys.SELECTED_PACKAGES] = current
        }
    }

    /**
     * Atomically updates both [AppFilterMode] and [selectedPackages] in one DataStore write
     * so active VPN tunnels reconfigure at most once.
     */
    suspend fun setFilterAndSelectedPackages(mode: AppFilterMode, selectedPackages: Set<String>) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.FILTER_MODE] = mode.name
            prefs[Keys.SELECTED_PACKAGES] = selectedPackages
        }
    }

    /**
     * Updates the user's personal baseline global limit without disarming a Smart Mode
     * that is currently in standby for another network (e.g., Cellular-only mode while on Wi-Fi).
     */
    suspend fun updatePersonalLimitPreservingMode(config: SpeedLimitConfig) {
        context.speedPrefsDataStore.edit { prefs ->
            val hasMode = prefs[Keys.ACTIVE_SMART_MODE_ID] != null || prefs[Keys.ACTIVE_SMART_SCENARIO] != null
            if (hasMode) {
                prefs[Keys.HAS_SCENARIO_BASELINE] = true
                prefs[Keys.BASELINE_ACTIVE_DL_BPS] = config.downloadBytesPerSec.coerceAtLeast(0L)
                prefs[Keys.BASELINE_ACTIVE_UL_BPS] = config.uploadBytesPerSec.coerceAtLeast(0L)
                if (config.presetId != null) {
                    prefs[Keys.BASELINE_ACTIVE_PRESET_ID] = config.presetId
                } else {
                    prefs.remove(Keys.BASELINE_ACTIVE_PRESET_ID)
                }
            } else {
                prefs[Keys.ACTIVE_DL_BPS] = config.downloadBytesPerSec.coerceAtLeast(0L)
                prefs[Keys.ACTIVE_UL_BPS] = config.uploadBytesPerSec.coerceAtLeast(0L)
                if (config.presetId != null) {
                    prefs[Keys.ACTIVE_PRESET_ID] = config.presetId
                } else {
                    prefs.remove(Keys.ACTIVE_PRESET_ID)
                }
            }
        }
    }

    suspend fun setPerAppLimit(
        packageName: String,
        limit: LimitPair?,
        scope: AppRuleScope = AppRuleScope.ALL,
        preserveActiveSmartMode: Boolean = false,
    ) {
        context.speedPrefsDataStore.edit { prefs ->
            val updated = PerAppNetworkRules.applyRuleUpdate(
                snapshot = readPerAppSnapshot(prefs),
                packageName = packageName,
                scope = scope,
                limit = limit,
            )
            writePerAppSnapshot(prefs, updated)
            if (preserveActiveSmartMode && prefs[Keys.HAS_SCENARIO_BASELINE] == true) {
                val baseSnapshot = readBaselinePerAppSnapshot(prefs)
                val updatedBase = PerAppNetworkRules.applyRuleUpdate(
                    snapshot = baseSnapshot,
                    packageName = packageName,
                    scope = scope,
                    limit = limit,
                )
                writeBaselinePerAppSnapshot(prefs, updatedBase)
            } else if (!preserveActiveSmartMode) {
                clearActiveScenarioLocked(prefs)
            }
        }
    }

    /**
     * Atomically applies a map of per-app limit updates (null removes the override).
     * Used for batch category rules and instant Undo actions.
     */
    suspend fun setPerAppLimitsBatch(
        updates: Map<String, LimitPair?>,
        scope: AppRuleScope = AppRuleScope.ALL,
        preserveActiveSmartMode: Boolean = false,
    ) {
        context.speedPrefsDataStore.edit { prefs ->
            val updated = PerAppNetworkRules.applyBatchUpdate(
                snapshot = readPerAppSnapshot(prefs),
                updates = updates,
                scope = scope,
            )
            writePerAppSnapshot(prefs, updated)
            if (preserveActiveSmartMode && prefs[Keys.HAS_SCENARIO_BASELINE] == true) {
                val baseSnapshot = readBaselinePerAppSnapshot(prefs)
                val updatedBase = PerAppNetworkRules.applyBatchUpdate(
                    snapshot = baseSnapshot,
                    updates = updates,
                    scope = scope,
                )
                writeBaselinePerAppSnapshot(prefs, updatedBase)
            } else if (!preserveActiveSmartMode) {
                clearActiveScenarioLocked(prefs)
            }
        }
    }

    suspend fun replaceAllPerAppLimits(snapshot: PerAppLimitsSnapshot) {
        context.speedPrefsDataStore.edit { prefs ->
            writePerAppSnapshot(prefs, snapshot)
            clearActiveScenarioLocked(prefs)
        }
    }

    suspend fun replaceAllPerAppLimits(limits: Map<String, LimitPair>) {
        replaceAllPerAppLimits(PerAppLimitsSnapshot(unified = limits))
    }

    suspend fun clearAllPerAppLimits() {
        context.speedPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.PER_APP_LIMITS)
            prefs.remove(Keys.PER_APP_WIFI_LIMITS)
            prefs.remove(Keys.PER_APP_CELLULAR_LIMITS)
            clearActiveScenarioLocked(prefs)
        }
    }

    private fun readBaselinePerAppSnapshot(prefs: Preferences): PerAppLimitsSnapshot = PerAppLimitsSnapshot(
        unified = decodePerAppLimits(prefs[Keys.BASELINE_PER_APP_LIMITS]),
        wifi = decodePerAppLimits(prefs[Keys.BASELINE_PER_APP_WIFI_LIMITS]),
        cellular = decodePerAppLimits(prefs[Keys.BASELINE_PER_APP_CELLULAR_LIMITS]),
    )

    private fun writeBaselinePerAppSnapshot(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        snapshot: PerAppLimitsSnapshot,
    ) {
        prefs[Keys.BASELINE_PER_APP_LIMITS] = if (snapshot.unified.isEmpty()) emptySet() else encodePerAppLimits(snapshot.unified)
        prefs[Keys.BASELINE_PER_APP_WIFI_LIMITS] = if (snapshot.wifi.isEmpty()) emptySet() else encodePerAppLimits(snapshot.wifi)
        prefs[Keys.BASELINE_PER_APP_CELLULAR_LIMITS] = if (snapshot.cellular.isEmpty()) emptySet() else encodePerAppLimits(snapshot.cellular)
    }

    private fun readPerAppSnapshot(prefs: Preferences): PerAppLimitsSnapshot = PerAppLimitsSnapshot(
        unified = decodePerAppLimits(prefs[Keys.PER_APP_LIMITS]),
        wifi = decodePerAppLimits(prefs[Keys.PER_APP_WIFI_LIMITS]),
        cellular = decodePerAppLimits(prefs[Keys.PER_APP_CELLULAR_LIMITS]),
    )

    private fun writePerAppSnapshot(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        snapshot: PerAppLimitsSnapshot,
    ) {
        if (snapshot.unified.isEmpty()) {
            prefs.remove(Keys.PER_APP_LIMITS)
        } else {
            prefs[Keys.PER_APP_LIMITS] = encodePerAppLimits(snapshot.unified)
        }
        if (snapshot.wifi.isEmpty()) {
            prefs.remove(Keys.PER_APP_WIFI_LIMITS)
        } else {
            prefs[Keys.PER_APP_WIFI_LIMITS] = encodePerAppLimits(snapshot.wifi)
        }
        if (snapshot.cellular.isEmpty()) {
            prefs.remove(Keys.PER_APP_CELLULAR_LIMITS)
        } else {
            prefs[Keys.PER_APP_CELLULAR_LIMITS] = encodePerAppLimits(snapshot.cellular)
        }
    }

    /**
     * Atomically activates a Smart Scenario while backing up the user's personal Auto rules
     * (only when transitioning from Auto) so tapping "Auto" restores them even after app restart.
     */
    suspend fun applySmartScenario(
        plan: SmartScenarioPlan,
        triggerSource: SmartModeTriggerSource = SmartModeTriggerSource.MANUAL,
    ) {
        val defaults = AppPreferences()
        context.speedPrefsDataStore.edit { prefs ->
            val wasInAuto = prefs[Keys.ACTIVE_SMART_MODE_ID] == null && prefs[Keys.ACTIVE_SMART_SCENARIO] == null
            if (wasInAuto) {
                prefs[Keys.HAS_SCENARIO_BASELINE] = true
                prefs[Keys.BASELINE_ACTIVE_DL_BPS] =
                    prefs[Keys.ACTIVE_DL_BPS] ?: defaults.activeLimit.downloadBytesPerSec
                prefs[Keys.BASELINE_ACTIVE_UL_BPS] =
                    prefs[Keys.ACTIVE_UL_BPS] ?: defaults.activeLimit.uploadBytesPerSec
                val curPreset = prefs[Keys.ACTIVE_PRESET_ID] ?: defaults.activeLimit.presetId
                if (curPreset != null) {
                    prefs[Keys.BASELINE_ACTIVE_PRESET_ID] = curPreset
                } else {
                    prefs.remove(Keys.BASELINE_ACTIVE_PRESET_ID)
                }
                prefs[Keys.BASELINE_PER_APP_LIMITS] = prefs[Keys.PER_APP_LIMITS] ?: emptySet()
                prefs[Keys.BASELINE_PER_APP_WIFI_LIMITS] = prefs[Keys.PER_APP_WIFI_LIMITS] ?: emptySet()
                prefs[Keys.BASELINE_PER_APP_CELLULAR_LIMITS] = prefs[Keys.PER_APP_CELLULAR_LIMITS] ?: emptySet()
                prefs[Keys.BASELINE_BLOCK_QUIC] =
                    prefs[Keys.BLOCK_QUIC_UDP_443] ?: defaults.blockQuicUdp443
            }

            // Build mode rules on top of the user's personal baseline respecting the mode's network scope
            val baselineSnapshot = PerAppLimitsSnapshot(
                unified = decodePerAppLimits(prefs[Keys.BASELINE_PER_APP_LIMITS]),
                wifi = decodePerAppLimits(prefs[Keys.BASELINE_PER_APP_WIFI_LIMITS]),
                cellular = decodePerAppLimits(prefs[Keys.BASELINE_PER_APP_CELLULAR_LIMITS]),
            )
            val updatedSnapshot = PerAppNetworkRules.applyBatchUpdate(
                snapshot = baselineSnapshot,
                updates = plan.perAppUpdates,
                scope = plan.networkScope,
            )
            prefs[Keys.ACTIVE_DL_BPS] = plan.activeLimit.downloadBytesPerSec.coerceAtLeast(0L)
            prefs[Keys.ACTIVE_UL_BPS] = plan.activeLimit.uploadBytesPerSec.coerceAtLeast(0L)
            if (plan.activeLimit.presetId != null) {
                prefs[Keys.ACTIVE_PRESET_ID] = plan.activeLimit.presetId
            } else {
                prefs.remove(Keys.ACTIVE_PRESET_ID)
            }
            writePerAppSnapshot(prefs, updatedSnapshot)
            prefs[Keys.BLOCK_QUIC_UDP_443] = plan.enableVideoSaver
            val resolvedModeId = plan.modeId.ifBlank { plan.scenario?.name ?: "" }
            if (resolvedModeId.isNotBlank()) {
                prefs[Keys.ACTIVE_SMART_MODE_ID] = resolvedModeId
            } else {
                prefs.remove(Keys.ACTIVE_SMART_MODE_ID)
            }
            prefs[Keys.ACTIVE_MODE_TRIGGER_SOURCE] = triggerSource.name
            if (plan.scenario != null) {
                prefs[Keys.ACTIVE_SMART_SCENARIO] = plan.scenario.name
            } else {
                prefs.remove(Keys.ACTIVE_SMART_SCENARIO)
            }
        }
    }

    /**
     * Restores the user's personal Auto rules (global speed + per-app rules from AppsScreen + video saver)
     * that were backed up before activating a Smart Scenario.
     */
    suspend fun restoreAutoPersonalMode() {
        context.speedPrefsDataStore.edit { prefs ->
            if (prefs[Keys.HAS_SCENARIO_BASELINE] == true) {
                prefs[Keys.BASELINE_ACTIVE_DL_BPS]?.let { prefs[Keys.ACTIVE_DL_BPS] = it }
                prefs[Keys.BASELINE_ACTIVE_UL_BPS]?.let { prefs[Keys.ACTIVE_UL_BPS] = it }
                val basePreset = prefs[Keys.BASELINE_ACTIVE_PRESET_ID]
                if (basePreset != null) {
                    prefs[Keys.ACTIVE_PRESET_ID] = basePreset
                } else {
                    prefs.remove(Keys.ACTIVE_PRESET_ID)
                }
                restoreBaselinePerAppAndQuicLocked(prefs)
            }
            clearActiveScenarioLocked(prefs)
        }
    }

    private fun restoreBaselinePerAppAndQuicLocked(prefs: androidx.datastore.preferences.core.MutablePreferences) {
        val basePerApp = prefs[Keys.BASELINE_PER_APP_LIMITS]
        if (basePerApp.isNullOrEmpty()) {
            prefs.remove(Keys.PER_APP_LIMITS)
        } else {
            prefs[Keys.PER_APP_LIMITS] = basePerApp
        }
        val baseWifi = prefs[Keys.BASELINE_PER_APP_WIFI_LIMITS]
        if (baseWifi.isNullOrEmpty()) {
            prefs.remove(Keys.PER_APP_WIFI_LIMITS)
        } else {
            prefs[Keys.PER_APP_WIFI_LIMITS] = baseWifi
        }
        val baseCell = prefs[Keys.BASELINE_PER_APP_CELLULAR_LIMITS]
        if (baseCell.isNullOrEmpty()) {
            prefs.remove(Keys.PER_APP_CELLULAR_LIMITS)
        } else {
            prefs[Keys.PER_APP_CELLULAR_LIMITS] = baseCell
        }
        prefs[Keys.BASELINE_BLOCK_QUIC]?.let { prefs[Keys.BLOCK_QUIC_UDP_443] = it }
    }

    private fun clearActiveScenarioLocked(prefs: androidx.datastore.preferences.core.MutablePreferences) {
        prefs.remove(Keys.ACTIVE_SMART_SCENARIO)
        prefs.remove(Keys.ACTIVE_SMART_MODE_ID)
        prefs.remove(Keys.ACTIVE_MODE_TRIGGER_SOURCE)
        prefs.remove(Keys.HAS_SCENARIO_BASELINE)
        prefs.remove(Keys.BASELINE_ACTIVE_DL_BPS)
        prefs.remove(Keys.BASELINE_ACTIVE_UL_BPS)
        prefs.remove(Keys.BASELINE_ACTIVE_PRESET_ID)
        prefs.remove(Keys.BASELINE_PER_APP_LIMITS)
        prefs.remove(Keys.BASELINE_PER_APP_WIFI_LIMITS)
        prefs.remove(Keys.BASELINE_PER_APP_CELLULAR_LIMITS)
        prefs.remove(Keys.BASELINE_BLOCK_QUIC)
    }

    suspend fun saveSmartModesConfig(config: SmartModesConfig) {
        val sanitized = config.copy(
            customModes = config.customModes.take(SmartModeProfile.MAX_CUSTOM_MODES),
        )
        context.speedPrefsDataStore.edit { prefs ->
            val encoded = SmartModesCodec.encode(sanitized)
            if (encoded.isEmpty()) {
                prefs.remove(Keys.SMART_MODE_PROFILES)
            } else {
                prefs[Keys.SMART_MODE_PROFILES] = encoded
            }
            // Clear legacy keys for any built-in scenario now managed by SmartModesConfig
            for (scenario in sanitized.builtInOverrides.keys) {
                val (hasKey, appsKey) = legacyKeysFor(scenario)
                prefs.remove(hasKey)
                prefs.remove(appsKey)
            }
        }
    }

    suspend fun deleteCustomSmartMode(modeId: String) {
        context.speedPrefsDataStore.edit { prefs ->
            val decoded = SmartModesCodec.decode(prefs[Keys.SMART_MODE_PROFILES])
            val remaining = decoded.customModes.filterNot { it.id == modeId }
            val updated = decoded.copy(customModes = remaining)
            val encoded = SmartModesCodec.encode(updated)
            if (encoded.isEmpty()) {
                prefs.remove(Keys.SMART_MODE_PROFILES)
            } else {
                prefs[Keys.SMART_MODE_PROFILES] = encoded
            }
            if (prefs[Keys.WIFI_AUTO_MODE_ID] == modeId) {
                prefs.remove(Keys.WIFI_AUTO_MODE_ID)
            }
            if (prefs[Keys.CELLULAR_AUTO_MODE_ID] == modeId) {
                prefs.remove(Keys.CELLULAR_AUTO_MODE_ID)
            }
            if (prefs[Keys.ACTIVE_SMART_MODE_ID] == modeId) {
                if (prefs[Keys.HAS_SCENARIO_BASELINE] == true) {
                    prefs[Keys.BASELINE_ACTIVE_DL_BPS]?.let { prefs[Keys.ACTIVE_DL_BPS] = it }
                    prefs[Keys.BASELINE_ACTIVE_UL_BPS]?.let { prefs[Keys.ACTIVE_UL_BPS] = it }
                    val basePreset = prefs[Keys.BASELINE_ACTIVE_PRESET_ID]
                    if (basePreset != null) {
                        prefs[Keys.ACTIVE_PRESET_ID] = basePreset
                    } else {
                        prefs.remove(Keys.ACTIVE_PRESET_ID)
                    }
                    restoreBaselinePerAppAndQuicLocked(prefs)
                }
                clearActiveScenarioLocked(prefs)
            }
        }
    }

    private fun legacyKeysFor(scenario: SmartScenario) = when (scenario) {
        SmartScenario.DATA_SAVER -> Keys.SCENARIO_HAS_CUSTOM_DATA_SAVER to Keys.SCENARIO_APPS_DATA_SAVER
        SmartScenario.GAMING_PING -> Keys.SCENARIO_HAS_CUSTOM_GAMING to Keys.SCENARIO_APPS_GAMING
        SmartScenario.NIGHT_SLEEP -> Keys.SCENARIO_HAS_CUSTOM_NIGHT to Keys.SCENARIO_APPS_NIGHT
    }

    suspend fun updateNetworkProfiles(rules: NetworkProfileRules) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.USE_PER_NETWORK] = rules.usePerNetworkProfiles
            prefs[Keys.WIFI_DL_BPS] = rules.wifiLimit.downloadBytesPerSec.coerceAtLeast(0L)
            prefs[Keys.WIFI_UL_BPS] = rules.wifiLimit.uploadBytesPerSec.coerceAtLeast(0L)
            prefs[Keys.CELL_DL_BPS] = rules.cellularLimit.downloadBytesPerSec.coerceAtLeast(0L)
            prefs[Keys.CELL_UL_BPS] = rules.cellularLimit.uploadBytesPerSec.coerceAtLeast(0L)
            prefs[Keys.HAS_EXPLICIT_NETWORK_AUTO_MODES] = true
            val wifiMode = rules.wifiAutoModeId?.takeIf { it.isNotBlank() }
            if (wifiMode != null) {
                prefs[Keys.WIFI_AUTO_MODE_ID] = wifiMode
            } else {
                prefs.remove(Keys.WIFI_AUTO_MODE_ID)
            }
            val cellMode = rules.cellularAutoModeId?.takeIf { it.isNotBlank() }
            if (cellMode != null) {
                prefs[Keys.CELLULAR_AUTO_MODE_ID] = cellMode
            } else {
                prefs.remove(Keys.CELLULAR_AUTO_MODE_ID)
            }
        }
    }

    suspend fun setBlockQuicUdp443(enabled: Boolean, preserveActiveSmartMode: Boolean = false) {
        context.speedPrefsDataStore.edit { prefs ->
            if (preserveActiveSmartMode && prefs[Keys.HAS_SCENARIO_BASELINE] == true) {
                prefs[Keys.BASELINE_BLOCK_QUIC] = enabled
            } else {
                prefs[Keys.BLOCK_QUIC_UDP_443] = enabled
            }
        }
    }

    suspend fun setMarkVpnAsMetered(enabled: Boolean) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.MARK_VPN_METERED] = enabled
        }
    }

    suspend fun setShowStandbyNotification(enabled: Boolean) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.SHOW_STANDBY_NOTIFICATION] = enabled
        }
    }

    suspend fun setQuickTileAdded(added: Boolean) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.IS_QUICK_TILE_ADDED] = added
        }
    }

    suspend fun setDailyWifiBudgetMb(budgetMb: Int) {
        val clamped = budgetMb.coerceIn(0, NetworkBudgetConfig.MAX_BUDGET_MB)
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.DAILY_WIFI_BUDGET_MB] = clamped
            val existing = NetworkBudgetCodec.decode(prefs[Keys.WIFI_BUDGET_CONFIG_V1], clamped)
            prefs[Keys.WIFI_BUDGET_CONFIG_V1] = NetworkBudgetCodec.encode(existing.copy(budgetMb = clamped))
        }
    }

    suspend fun setDailyCellularBudgetMb(budgetMb: Int) {
        val clamped = budgetMb.coerceIn(0, NetworkBudgetConfig.MAX_BUDGET_MB)
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.DAILY_CELLULAR_BUDGET_MB] = clamped
            val existing = NetworkBudgetCodec.decode(prefs[Keys.CELLULAR_BUDGET_CONFIG_V1], clamped)
            prefs[Keys.CELLULAR_BUDGET_CONFIG_V1] = NetworkBudgetCodec.encode(existing.copy(budgetMb = clamped))
        }
    }

    suspend fun saveNetworkBudgetConfig(transport: NetworkTransport, config: NetworkBudgetConfig) {
        val (legacyKey, cfgKey) = budgetKeysFor(transport) ?: return
        val sanitized = config.copy(budgetMb = config.budgetMb.coerceIn(0, NetworkBudgetConfig.MAX_BUDGET_MB))
        context.speedPrefsDataStore.edit { prefs ->
            prefs[legacyKey] = sanitized.budgetMb
            prefs[cfgKey] = NetworkBudgetCodec.encode(sanitized)
        }
    }

    suspend fun resetNetworkBudgetCounter(
        transport: NetworkTransport,
        dayKey: String,
        subtractBytes: Long,
    ) {
        val (legacyKey, cfgKey) = budgetKeysFor(transport) ?: return
        context.speedPrefsDataStore.edit { prefs ->
            val current = NetworkBudgetCodec.decode(prefs[cfgKey], prefs[legacyKey] ?: 0)
            val updated = current.copy(
                priorUsedOffsetBytes = 0L,
                baselineSubtractDayKey = dayKey,
                baselineSubtractBytes = subtractBytes.coerceAtLeast(0L),
            )
            prefs[cfgKey] = NetworkBudgetCodec.encode(updated)
        }
    }

    suspend fun addNetworkBudgetBonusMb(
        transport: NetworkTransport,
        bonusMb: Int,
        cycleKey: String,
    ) {
        if (bonusMb <= 0 || cycleKey.isBlank()) return
        val (legacyKey, cfgKey) = budgetKeysFor(transport) ?: return
        val addBytes = bonusMb.toLong() * 1024L * 1024L
        context.speedPrefsDataStore.edit { prefs ->
            val current = NetworkBudgetCodec.decode(prefs[cfgKey], prefs[legacyKey] ?: 0)
            val baseBonus = if (current.bonusCycleKey == cycleKey) current.bonusBytes else 0L
            val updated = current.copy(
                bonusBytes = (baseBonus + addBytes).coerceAtLeast(0L),
                bonusCycleKey = cycleKey,
            )
            prefs[cfgKey] = NetworkBudgetCodec.encode(updated)
        }
    }

    private fun budgetKeysFor(transport: NetworkTransport) = when (transport) {
        NetworkTransport.WIFI -> Keys.DAILY_WIFI_BUDGET_MB to Keys.WIFI_BUDGET_CONFIG_V1
        NetworkTransport.CELLULAR -> Keys.DAILY_CELLULAR_BUDGET_MB to Keys.CELLULAR_BUDGET_CONFIG_V1
        else -> null
    }

    suspend fun setCustomScenarioApps(scenario: SmartScenario, packages: Set<String>?) {
        val (hasKey, appsKey) = when (scenario) {
            SmartScenario.DATA_SAVER -> Keys.SCENARIO_HAS_CUSTOM_DATA_SAVER to Keys.SCENARIO_APPS_DATA_SAVER
            SmartScenario.GAMING_PING -> Keys.SCENARIO_HAS_CUSTOM_GAMING to Keys.SCENARIO_APPS_GAMING
            SmartScenario.NIGHT_SLEEP -> Keys.SCENARIO_HAS_CUSTOM_NIGHT to Keys.SCENARIO_APPS_NIGHT
        }
        context.speedPrefsDataStore.edit { prefs ->
            if (packages == null) {
                prefs.remove(hasKey)
                prefs.remove(appsKey)
            } else {
                prefs[hasKey] = true
                prefs[appsKey] = packages
            }
        }
    }

    suspend fun setPreferredUnit(unit: SpeedUnit) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_UNIT] = unit.name
        }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.code
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            if (localeManager != null) {
                val targetList = if (language == AppLanguage.SYSTEM) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(language.code)
                }
                if (localeManager.applicationLocales != targetList) {
                    localeManager.applicationLocales = targetList
                }
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.code
        }
    }

    suspend fun recordUpdatePromptDismissed(versionCode: Int, dismissedAtMs: Long) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.UPDATE_DISMISSED_VERSION_CODE] = versionCode
            prefs[Keys.UPDATE_DISMISSED_AT_MS] = dismissedAtMs
        }
    }

    suspend fun getUpdatePromptDismissal(): Pair<Int, Long>? {
        val prefs = context.speedPrefsDataStore.data
            .catch { error ->
                if (error is IOException) emit(emptyPreferences()) else throw error
            }
            .first()
        val versionCode = prefs[Keys.UPDATE_DISMISSED_VERSION_CODE] ?: return null
        val dismissedAtMs = prefs[Keys.UPDATE_DISMISSED_AT_MS] ?: return null
        return versionCode to dismissedAtMs
    }

    suspend fun recordAppLaunchForReview(nowMs: Long = System.currentTimeMillis()) {
        context.speedPrefsDataStore.edit { prefs ->
            if (prefs[Keys.REVIEW_FIRST_SEEN_MS] == null) {
                prefs[Keys.REVIEW_FIRST_SEEN_MS] = nowMs
            }
            prefs[Keys.REVIEW_LAUNCH_COUNT] = (prefs[Keys.REVIEW_LAUNCH_COUNT] ?: 0) + 1
        }
    }

    suspend fun recordSuccessfulVpnSession(nowMs: Long = System.currentTimeMillis()) {
        context.speedPrefsDataStore.edit { prefs ->
            if (prefs[Keys.REVIEW_FIRST_SEEN_MS] == null) {
                prefs[Keys.REVIEW_FIRST_SEEN_MS] = nowMs
            }
            prefs[Keys.REVIEW_SUCCESSFUL_SESSIONS] = (prefs[Keys.REVIEW_SUCCESSFUL_SESSIONS] ?: 0) + 1
        }
    }

    suspend fun recordCompletedSpeedTest(nowMs: Long = System.currentTimeMillis()) {
        context.speedPrefsDataStore.edit { prefs ->
            if (prefs[Keys.REVIEW_FIRST_SEEN_MS] == null) {
                prefs[Keys.REVIEW_FIRST_SEEN_MS] = nowMs
            }
            prefs[Keys.REVIEW_COMPLETED_SPEED_TESTS] = (prefs[Keys.REVIEW_COMPLETED_SPEED_TESTS] ?: 0) + 1
        }
    }

    suspend fun recordVpnErrorForReview(nowMs: Long = System.currentTimeMillis()) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.REVIEW_LAST_ERROR_MS] = nowMs
        }
    }

    suspend fun recordReviewPrompted(nowMs: Long = System.currentTimeMillis()) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.REVIEW_LAST_PROMPT_MS] = nowMs
            prefs[Keys.REVIEW_PROMPT_COUNT] = (prefs[Keys.REVIEW_PROMPT_COUNT] ?: 0) + 1
        }
    }

    suspend fun getReviewMetrics(): ReviewMetrics {
        val prefs = context.speedPrefsDataStore.data
            .catch { error ->
                if (error is IOException) emit(emptyPreferences()) else throw error
            }
            .first()
        return ReviewMetrics(
            firstSeenAtMs = prefs[Keys.REVIEW_FIRST_SEEN_MS],
            launchCount = prefs[Keys.REVIEW_LAUNCH_COUNT] ?: 0,
            successfulVpnSessions = prefs[Keys.REVIEW_SUCCESSFUL_SESSIONS] ?: 0,
            completedSpeedTests = prefs[Keys.REVIEW_COMPLETED_SPEED_TESTS] ?: 0,
            lastVpnErrorAtMs = prefs[Keys.REVIEW_LAST_ERROR_MS],
            lastPromptAtMs = prefs[Keys.REVIEW_LAST_PROMPT_MS],
            promptCount = prefs[Keys.REVIEW_PROMPT_COUNT] ?: 0,
        )
    }

    suspend fun resetAllSettingsToDefaults() {
        context.speedPrefsDataStore.edit { prefs ->
            val acceptedDisclosure = prefs[Keys.ACCEPTED_DISCLOSURE] ?: false
            val completedOnboarding = prefs[Keys.COMPLETED_ONBOARDING] ?: true
            val reviewFirstSeen = prefs[Keys.REVIEW_FIRST_SEEN_MS]
            val reviewLastPrompt = prefs[Keys.REVIEW_LAST_PROMPT_MS]
            val reviewPromptCount = prefs[Keys.REVIEW_PROMPT_COUNT]
            val quickTileAdded = prefs[Keys.IS_QUICK_TILE_ADDED]
            prefs.clear()
            prefs[Keys.ACCEPTED_DISCLOSURE] = acceptedDisclosure
            prefs[Keys.COMPLETED_ONBOARDING] = completedOnboarding
            if (reviewFirstSeen != null) prefs[Keys.REVIEW_FIRST_SEEN_MS] = reviewFirstSeen
            if (reviewLastPrompt != null) prefs[Keys.REVIEW_LAST_PROMPT_MS] = reviewLastPrompt
            if (reviewPromptCount != null) prefs[Keys.REVIEW_PROMPT_COUNT] = reviewPromptCount
            if (quickTileAdded != null) prefs[Keys.IS_QUICK_TILE_ADDED] = quickTileAdded
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            if (localeManager != null && localeManager.applicationLocales != LocaleList.getEmptyLocaleList()) {
                localeManager.applicationLocales = LocaleList.getEmptyLocaleList()
            }
        }
    }

    internal companion object {
        fun mapPreferences(
            prefs: Preferences,
            systemPerAppLanguage: AppLanguage? = null,
        ): AppPreferences {
            val defaults = AppPreferences()
            var activeDl = prefs[Keys.ACTIVE_DL_BPS] ?: defaults.activeLimit.downloadBytesPerSec
            var activeUl = prefs[Keys.ACTIVE_UL_BPS] ?: defaults.activeLimit.uploadBytesPerSec
            val presetId = prefs[Keys.ACTIVE_PRESET_ID] ?: defaults.activeLimit.presetId

            // Fast.com Telecom Bit Standard Migration (300 KBps -> 300 Kbps = 37,500 B/s)
            if (presetId == "ultra_saver_300k" || activeDl == 307_200L) {
                activeDl = 37_500L
                activeUl = 18_750L
            }

            val filterMode = prefs[Keys.FILTER_MODE]
                ?.let { raw -> AppFilterMode.entries.firstOrNull { it.name == raw } }
                ?: defaults.filterMode

            val preferredUnit = SpeedUnit.MBPS
            val perAppLimits = decodePerAppLimits(prefs[Keys.PER_APP_LIMITS])
            val perAppWifiLimits = decodePerAppLimits(prefs[Keys.PER_APP_WIFI_LIMITS])
            val perAppCellularLimits = decodePerAppLimits(prefs[Keys.PER_APP_CELLULAR_LIMITS])

            var wifiDl = prefs[Keys.WIFI_DL_BPS] ?: defaults.networkProfiles.wifiLimit.downloadBytesPerSec
            var wifiUl = prefs[Keys.WIFI_UL_BPS] ?: defaults.networkProfiles.wifiLimit.uploadBytesPerSec
            var cellDl = prefs[Keys.CELL_DL_BPS] ?: defaults.networkProfiles.cellularLimit.downloadBytesPerSec
            var cellUl = prefs[Keys.CELL_UL_BPS] ?: defaults.networkProfiles.cellularLimit.uploadBytesPerSec

            // Fast.com Telecom Bit Standard Migration for network profiles
            if (wifiDl == 307_200L) {
                wifiDl = 37_500L
                wifiUl = 18_750L
            }
            if (cellDl == 307_200L) {
                cellDl = 37_500L
                cellUl = 18_750L
            }

            val acceptedDisclosure = prefs[Keys.ACCEPTED_DISCLOSURE] ?: defaults.hasAcceptedVpnDisclosure
            // Existing users who already accepted disclosure shouldn't be forced through onboarding again
            val completedOnboarding = prefs[Keys.COMPLETED_ONBOARDING] ?: acceptedDisclosure

                val legacyCustomApps = ScenarioCustomAppsConfig(
                    dataSaverPackages = if (prefs[Keys.SCENARIO_HAS_CUSTOM_DATA_SAVER] == true) {
                        prefs[Keys.SCENARIO_APPS_DATA_SAVER] ?: emptySet()
                    } else {
                        null
                    },
                    gamingPackages = if (prefs[Keys.SCENARIO_HAS_CUSTOM_GAMING] == true) {
                        prefs[Keys.SCENARIO_APPS_GAMING] ?: emptySet()
                    } else {
                        null
                    },
                    nightPackages = if (prefs[Keys.SCENARIO_HAS_CUSTOM_NIGHT] == true) {
                        prefs[Keys.SCENARIO_APPS_NIGHT] ?: emptySet()
                    } else {
                        null
                    },
                )
                val decodedSmartModes = SmartModesCodec.decode(prefs[Keys.SMART_MODE_PROFILES])
                val promotedBuiltIns = decodedSmartModes.builtInOverrides.toMutableMap()
                val legacyMap = mapOf(
                    SmartScenario.DATA_SAVER to legacyCustomApps.dataSaverPackages,
                    SmartScenario.GAMING_PING to legacyCustomApps.gamingPackages,
                    SmartScenario.NIGHT_SLEEP to legacyCustomApps.nightPackages,
                )
                for ((scenario, legacyPkgs) in legacyMap) {
                    if (legacyPkgs != null && scenario !in promotedBuiltIns) {
                        val baseProfile = SmartScenarioEngine.defaultProfileFor(scenario)
                        promotedBuiltIns[scenario] = baseProfile.copy(
                            useCustomApps = true,
                            isCustomized = true,
                            appOverrides = legacyPkgs.associateWith { baseProfile.defaultAppLimit },
                        )
                    }
                }
                val resolvedSmartModes = decodedSmartModes.copy(builtInOverrides = promotedBuiltIns)
                val activeScenario = prefs[Keys.ACTIVE_SMART_SCENARIO]?.let { raw ->
                    SmartScenario.entries.firstOrNull { it.name == raw }
                }
                val activeModeId = prefs[Keys.ACTIVE_SMART_MODE_ID] ?: activeScenario?.name
                val triggerSource = SmartModeTriggerSource.fromCode(prefs[Keys.ACTIVE_MODE_TRIGGER_SOURCE])
                val hasBaseline = prefs[Keys.HAS_SCENARIO_BASELINE] == true
                val baselineActiveLimit = if (hasBaseline) {
                    var bDl = prefs[Keys.BASELINE_ACTIVE_DL_BPS] ?: defaults.activeLimit.downloadBytesPerSec
                    var bUl = prefs[Keys.BASELINE_ACTIVE_UL_BPS] ?: defaults.activeLimit.uploadBytesPerSec
                    val bPreset = prefs[Keys.BASELINE_ACTIVE_PRESET_ID]
                    if (bPreset == "ultra_saver_300k" || bDl == 307_200L) {
                        bDl = 37_500L
                        bUl = 18_750L
                    }
                    SpeedLimitConfig(
                        downloadBytesPerSec = bDl.coerceAtLeast(0L),
                        uploadBytesPerSec = bUl.coerceAtLeast(0L),
                        presetId = bPreset,
                    )
                } else {
                    null
                }
                val baselineBlockQuic = if (hasBaseline) prefs[Keys.BASELINE_BLOCK_QUIC] else null

            return AppPreferences(
                hasCompletedOnboarding = completedOnboarding,
                hasAcceptedVpnDisclosure = acceptedDisclosure,
                isVideoSaverDismissed = prefs[Keys.VIDEO_SAVER_DISMISSED] ?: defaults.isVideoSaverDismissed,
                activeLimit = SpeedLimitConfig(
                    downloadBytesPerSec = activeDl.coerceAtLeast(0L),
                    uploadBytesPerSec = activeUl.coerceAtLeast(0L),
                    presetId = presetId,
                ),
                filterMode = filterMode,
                selectedPackages = prefs[Keys.SELECTED_PACKAGES] ?: emptySet(),
                perAppLimits = perAppLimits,
                perAppWifiLimits = perAppWifiLimits,
                perAppCellularLimits = perAppCellularLimits,
                networkProfiles = run {
                    val hasExplicitAutoModes = prefs[Keys.HAS_EXPLICIT_NETWORK_AUTO_MODES] == true
                    val wifiAutoId = if (hasExplicitAutoModes) {
                        prefs[Keys.WIFI_AUTO_MODE_ID]?.takeIf { resolvedSmartModes.findById(it) != null }
                    } else {
                        resolvedSmartModes.wifiTriggerMode()?.id
                    }
                    val cellularAutoId = if (hasExplicitAutoModes) {
                        prefs[Keys.CELLULAR_AUTO_MODE_ID]?.takeIf { resolvedSmartModes.findById(it) != null }
                    } else {
                        resolvedSmartModes.cellularTriggerMode()?.id
                    }
                    val usePerNetwork = if (!hasExplicitAutoModes && (wifiAutoId != null || cellularAutoId != null)) {
                        true
                    } else {
                        prefs[Keys.USE_PER_NETWORK] ?: defaults.networkProfiles.usePerNetworkProfiles
                    }
                    NetworkProfileRules(
                        usePerNetworkProfiles = usePerNetwork,
                        wifiLimit = SpeedLimitConfig(
                            downloadBytesPerSec = wifiDl.coerceAtLeast(0L),
                            uploadBytesPerSec = wifiUl.coerceAtLeast(0L),
                            presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
                        ),
                        cellularLimit = SpeedLimitConfig(
                            downloadBytesPerSec = cellDl.coerceAtLeast(0L),
                            uploadBytesPerSec = cellUl.coerceAtLeast(0L),
                            presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
                        ),
                        wifiAutoModeId = wifiAutoId,
                        cellularAutoModeId = cellularAutoId,
                    )
                },
                blockQuicUdp443 = prefs[Keys.BLOCK_QUIC_UDP_443] ?: defaults.blockQuicUdp443,
                markVpnAsMetered = prefs[Keys.MARK_VPN_METERED] ?: defaults.markVpnAsMetered,
                showStandbyNotification = prefs[Keys.SHOW_STANDBY_NOTIFICATION]
                    ?: defaults.showStandbyNotification,
                isQuickTileAdded = prefs[Keys.IS_QUICK_TILE_ADDED]
                    ?: defaults.isQuickTileAdded,
                dailyWifiBudgetMb = NetworkBudgetCodec.decode(
                    prefs[Keys.WIFI_BUDGET_CONFIG_V1],
                    prefs[Keys.DAILY_WIFI_BUDGET_MB] ?: defaults.dailyWifiBudgetMb,
                ).budgetMb,
                dailyCellularBudgetMb = NetworkBudgetCodec.decode(
                    prefs[Keys.CELLULAR_BUDGET_CONFIG_V1],
                    prefs[Keys.DAILY_CELLULAR_BUDGET_MB] ?: defaults.dailyCellularBudgetMb,
                ).budgetMb,
                wifiBudget = NetworkBudgetCodec.decode(
                    prefs[Keys.WIFI_BUDGET_CONFIG_V1],
                    prefs[Keys.DAILY_WIFI_BUDGET_MB] ?: defaults.dailyWifiBudgetMb,
                ),
                cellularBudget = NetworkBudgetCodec.decode(
                    prefs[Keys.CELLULAR_BUDGET_CONFIG_V1],
                    prefs[Keys.DAILY_CELLULAR_BUDGET_MB] ?: defaults.dailyCellularBudgetMb,
                ),
                scenarioCustomApps = legacyCustomApps,
                smartModesConfig = resolvedSmartModes,
                activeSmartScenario = activeScenario,
                activeSmartModeId = activeModeId,
                activeModeTriggerSource = triggerSource,
                baselineActiveLimit = baselineActiveLimit,
                baselineBlockQuicUdp443 = baselineBlockQuic,
                preferredUnit = preferredUnit,
                appLanguage = resolveStoredLanguage(prefs[Keys.APP_LANGUAGE], systemPerAppLanguage),
                themeMode = ThemeMode.fromCode(prefs[Keys.THEME_MODE]),
            )
        }

        private fun resolveStoredLanguage(
            storedCode: String?,
            systemPerAppLanguage: AppLanguage?,
        ): AppLanguage {
            val stored = AppLanguage.fromCode(storedCode)
            return if (stored == AppLanguage.SYSTEM && systemPerAppLanguage != null) {
                systemPerAppLanguage
            } else {
                stored
            }
        }

        fun encodePerAppLimits(limits: Map<String, LimitPair>): Set<String> =
            limits.entries.map { (pkg, pair) ->
                "$pkg|${pair.downloadBytesPerSec}|${pair.uploadBytesPerSec}"
            }.toSet()

        fun decodePerAppLimits(rawSet: Set<String>?): Map<String, LimitPair> {
            if (rawSet.isNullOrEmpty()) return emptyMap()
            val result = LinkedHashMap<String, LimitPair>(rawSet.size)
            for (entry in rawSet) {
                val parts = entry.split('|')
                if (parts.size != 3) continue
                val pkg = parts[0]
                val dl = parts[1].toLongOrNull() ?: continue
                val ul = parts[2].toLongOrNull() ?: continue
                if (pkg.isNotBlank()) {
                    result[pkg] = LimitPair(
                        downloadBytesPerSec = dl.coerceAtLeast(0L),
                        uploadBytesPerSec = ul.coerceAtLeast(0L),
                    )
                }
            }
            return result
        }
    }
}
