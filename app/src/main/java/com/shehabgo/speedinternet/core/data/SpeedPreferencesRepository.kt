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
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.NetworkProfileRules
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.ThemeMode
import com.shehabgo.speedinternet.core.review.ReviewMetrics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
        val USE_PER_NETWORK = booleanPreferencesKey("use_per_network_profiles")
        val WIFI_DL_BPS = longPreferencesKey("wifi_dl_bps")
        val WIFI_UL_BPS = longPreferencesKey("wifi_ul_bps")
        val CELL_DL_BPS = longPreferencesKey("cell_dl_bps")
        val CELL_UL_BPS = longPreferencesKey("cell_ul_bps")
        val BLOCK_QUIC_UDP_443 = booleanPreferencesKey("block_quic_udp_443")
        val MARK_VPN_METERED = booleanPreferencesKey("mark_vpn_metered")
        val SHOW_STANDBY_NOTIFICATION = booleanPreferencesKey("show_standby_notification")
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

    val preferencesFlow: Flow<AppPreferences> = context.speedPrefsDataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs -> mapPreferences(prefs, readSystemPerAppLanguage()) }

    private fun readSystemPerAppLanguage(): AppLanguage? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val localeManager = context.getSystemService(LocaleManager::class.java) ?: return null
        val appLocales = localeManager.applicationLocales
        if (appLocales.isEmpty) return null
        val firstLang = appLocales[0]?.language?.lowercase(java.util.Locale.ROOT) ?: return null
        return when (firstLang) {
            "ar" -> AppLanguage.ARABIC
            "en" -> AppLanguage.ENGLISH
            else -> null
        }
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
            prefs[Keys.ACTIVE_DL_BPS] = config.downloadBytesPerSec.coerceAtLeast(0L)
            prefs[Keys.ACTIVE_UL_BPS] = config.uploadBytesPerSec.coerceAtLeast(0L)
            if (config.presetId != null) {
                prefs[Keys.ACTIVE_PRESET_ID] = config.presetId
            } else {
                prefs.remove(Keys.ACTIVE_PRESET_ID)
            }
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

    suspend fun setPerAppLimit(packageName: String, limit: LimitPair?) {
        context.speedPrefsDataStore.edit { prefs ->
            val map = decodePerAppLimits(prefs[Keys.PER_APP_LIMITS]).toMutableMap()
            if (limit == null) {
                map.remove(packageName)
            } else {
                map[packageName] = limit
            }
            prefs[Keys.PER_APP_LIMITS] = encodePerAppLimits(map)
        }
    }

    /**
     * Atomically applies a map of per-app limit updates (null removes the override).
     * Used for batch category rules and instant Undo actions.
     */
    suspend fun setPerAppLimitsBatch(updates: Map<String, LimitPair?>) {
        context.speedPrefsDataStore.edit { prefs ->
            val map = decodePerAppLimits(prefs[Keys.PER_APP_LIMITS]).toMutableMap()
            for ((pkg, limit) in updates) {
                if (limit == null) {
                    map.remove(pkg)
                } else {
                    map[pkg] = limit
                }
            }
            prefs[Keys.PER_APP_LIMITS] = encodePerAppLimits(map)
        }
    }

    suspend fun replaceAllPerAppLimits(limits: Map<String, LimitPair>) {
        context.speedPrefsDataStore.edit { prefs ->
            if (limits.isEmpty()) {
                prefs.remove(Keys.PER_APP_LIMITS)
            } else {
                prefs[Keys.PER_APP_LIMITS] = encodePerAppLimits(limits)
            }
        }
    }

    suspend fun clearAllPerAppLimits() {
        context.speedPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.PER_APP_LIMITS)
        }
    }

    suspend fun updateNetworkProfiles(rules: NetworkProfileRules) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.USE_PER_NETWORK] = rules.usePerNetworkProfiles
            prefs[Keys.WIFI_DL_BPS] = rules.wifiLimit.downloadBytesPerSec.coerceAtLeast(0L)
            prefs[Keys.WIFI_UL_BPS] = rules.wifiLimit.uploadBytesPerSec.coerceAtLeast(0L)
            prefs[Keys.CELL_DL_BPS] = rules.cellularLimit.downloadBytesPerSec.coerceAtLeast(0L)
            prefs[Keys.CELL_UL_BPS] = rules.cellularLimit.uploadBytesPerSec.coerceAtLeast(0L)
        }
    }

    suspend fun setBlockQuicUdp443(enabled: Boolean) {
        context.speedPrefsDataStore.edit { prefs ->
            prefs[Keys.BLOCK_QUIC_UDP_443] = enabled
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
                val targetList = when (language) {
                    AppLanguage.SYSTEM -> LocaleList.getEmptyLocaleList()
                    AppLanguage.ARABIC -> LocaleList.forLanguageTags("ar")
                    AppLanguage.ENGLISH -> LocaleList.forLanguageTags("en")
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
            prefs.clear()
            prefs[Keys.ACCEPTED_DISCLOSURE] = acceptedDisclosure
            prefs[Keys.COMPLETED_ONBOARDING] = completedOnboarding
            if (reviewFirstSeen != null) prefs[Keys.REVIEW_FIRST_SEEN_MS] = reviewFirstSeen
            if (reviewLastPrompt != null) prefs[Keys.REVIEW_LAST_PROMPT_MS] = reviewLastPrompt
            if (reviewPromptCount != null) prefs[Keys.REVIEW_PROMPT_COUNT] = reviewPromptCount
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
                networkProfiles = NetworkProfileRules(
                    usePerNetworkProfiles = prefs[Keys.USE_PER_NETWORK]
                        ?: defaults.networkProfiles.usePerNetworkProfiles,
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
                ),
                blockQuicUdp443 = prefs[Keys.BLOCK_QUIC_UDP_443] ?: defaults.blockQuicUdp443,
                markVpnAsMetered = prefs[Keys.MARK_VPN_METERED] ?: defaults.markVpnAsMetered,
                showStandbyNotification = prefs[Keys.SHOW_STANDBY_NOTIFICATION]
                    ?: defaults.showStandbyNotification,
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
