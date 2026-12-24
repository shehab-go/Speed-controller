package com.shehabgo.speedinternet.feature.dashboard

import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.shehabgo.speedinternet.core.data.DailyUsageAnalyzer
import com.shehabgo.speedinternet.core.data.DailyUsageHistory
import com.shehabgo.speedinternet.core.data.DailyUsageStore
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.data.ResolvedUidApp
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.data.WeeklyAppUsage
import com.shehabgo.speedinternet.core.model.AppCategorizer
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppFilterMode
import com.shehabgo.speedinternet.core.model.AppInfo
import com.shehabgo.speedinternet.core.model.AppRuleScope
import com.shehabgo.speedinternet.core.model.LastSessionSummary
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SmartModeTriggerSource
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedPreset
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.TrafficSnapshot
import com.shehabgo.speedinternet.core.model.UidTrafficSample
import com.shehabgo.speedinternet.core.model.VpnConnectionState
import com.shehabgo.speedinternet.core.network.DataBudgetPolicy
import com.shehabgo.speedinternet.core.network.DataBudgetStage
import com.shehabgo.speedinternet.core.network.DataBudgetStatus
import com.shehabgo.speedinternet.core.network.SmartAppDescriptor
import com.shehabgo.speedinternet.core.network.SmartConsumptionAnalyzer
import com.shehabgo.speedinternet.core.network.SmartInsight
import com.shehabgo.speedinternet.core.network.SmartModePolicy
import com.shehabgo.speedinternet.core.network.SmartScenario
import com.shehabgo.speedinternet.core.network.SmartScenarioEngine
import com.shehabgo.speedinternet.core.network.SmartSpeedTestRecommendation
import com.shehabgo.speedinternet.core.network.packagesFor
import com.shehabgo.speedinternet.core.network.SpeedTestEngine
import com.shehabgo.speedinternet.core.network.SpeedTestError
import com.shehabgo.speedinternet.core.network.SpeedTestPhase
import com.shehabgo.speedinternet.core.network.SpeedTestState
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import com.shehabgo.speedinternet.feature.apps.AppSpeedSelection
import com.shehabgo.speedinternet.feature.apps.toLimitPair
import com.shehabgo.speedinternet.ui.components.mbpsToBytesPerSec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class ActiveAppsFilter {
    LIVE,
    SESSION,
    DOWNLOAD,
    UPLOAD,
}

@Immutable
data class ActiveAppTrafficItem(
    val uid: Int,
    val packageName: String?,
    val displayName: String,
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long,
    val downloadedBytes: Long,
    val uploadedBytes: Long,
    val isActiveNow: Boolean,
    val relativeShare: Float,
    val sharePercent: Int,
    val customDownloadBytesPerSec: Long? = null,
    val isUnlimitedOverride: Boolean = false,
    val isBlocked: Boolean = false,
) {
    val totalBytes: Long
        get() = downloadedBytes + uploadedBytes

    val combinedBytesPerSec: Long
        get() = downloadBytesPerSec + uploadBytesPerSec

    val hasCustomCap: Boolean
        get() = customDownloadBytesPerSec != null && !isBlocked && !isUnlimitedOverride
}

internal fun buildActiveAppTrafficItems(
    samples: List<UidTrafficSample>,
    resolvedUids: Map<Int, ResolvedUidApp>,
    perAppLimits: Map<String, LimitPair>,
    filter: ActiveAppsFilter = ActiveAppsFilter.LIVE,
): List<ActiveAppTrafficItem> {
    if (samples.isEmpty()) return emptyList()

    val filtered = when (filter) {
        ActiveAppsFilter.LIVE -> samples
            .filter { it.isActiveNow }
            .sortedWith(
                compareByDescending<UidTrafficSample> { it.combinedBytesPerSec }
                    .thenByDescending { it.totalBytes }
                    .thenBy { it.uid },
            )
        ActiveAppsFilter.SESSION -> samples
            .filter { it.totalBytes > 0L }
            .sortedWith(
                compareByDescending<UidTrafficSample> { it.totalBytes }
                    .thenByDescending { it.combinedBytesPerSec }
                    .thenBy { it.uid },
            )
        ActiveAppsFilter.DOWNLOAD -> samples
            .filter { it.downloadedBytes > 0L || it.downloadBytesPerSec > 0L }
            .sortedWith(
                compareByDescending<UidTrafficSample> { it.downloadedBytes }
                    .thenByDescending { it.downloadBytesPerSec }
                    .thenBy { it.uid },
            )
        ActiveAppsFilter.UPLOAD -> samples
            .filter { it.uploadedBytes > 0L || it.uploadBytesPerSec > 0L }
            .sortedWith(
                compareByDescending<UidTrafficSample> { it.uploadedBytes }
                    .thenByDescending { it.uploadBytesPerSec }
                    .thenBy { it.uid },
            )
    }

    if (filtered.isEmpty()) return emptyList()

    val maxMetric: Long
    val sumMetric: Long
    when (filter) {
        ActiveAppsFilter.LIVE -> {
            val maxRate = filtered.maxOfOrNull { it.combinedBytesPerSec } ?: 0L
            maxMetric = if (maxRate > 0L) maxRate else (filtered.maxOfOrNull { it.totalBytes } ?: 1L).coerceAtLeast(1L)
            sumMetric = filtered.sumOf { it.totalBytes }.coerceAtLeast(1L)
        }
        ActiveAppsFilter.SESSION -> {
            maxMetric = (filtered.maxOfOrNull { it.totalBytes } ?: 1L).coerceAtLeast(1L)
            sumMetric = filtered.sumOf { it.totalBytes }.coerceAtLeast(1L)
        }
        ActiveAppsFilter.DOWNLOAD -> {
            maxMetric = (filtered.maxOfOrNull { it.downloadedBytes } ?: 1L).coerceAtLeast(1L)
            sumMetric = filtered.sumOf { it.downloadedBytes }.coerceAtLeast(1L)
        }
        ActiveAppsFilter.UPLOAD -> {
            maxMetric = (filtered.maxOfOrNull { it.uploadedBytes } ?: 1L).coerceAtLeast(1L)
            sumMetric = filtered.sumOf { it.uploadedBytes }.coerceAtLeast(1L)
        }
    }

    val hasLiveRates = filter == ActiveAppsFilter.LIVE && filtered.any { it.combinedBytesPerSec > 0L }

    return filtered.map { sample ->
        val resolved = resolvedUids[sample.uid]
        val pkg = resolved?.packageName
        val custom = pkg?.let { perAppLimits[it] }
        val isBlocked = custom != null &&
            (custom.downloadBytesPerSec == SpeedUnit.BLOCKED || custom.uploadBytesPerSec == SpeedUnit.BLOCKED)
        val isUnlimited = custom != null &&
            custom.downloadBytesPerSec == SpeedUnit.UNLIMITED &&
            custom.uploadBytesPerSec == SpeedUnit.UNLIMITED

        val itemMetric = when (filter) {
            ActiveAppsFilter.LIVE -> if (hasLiveRates) sample.combinedBytesPerSec else sample.totalBytes
            ActiveAppsFilter.SESSION -> sample.totalBytes
            ActiveAppsFilter.DOWNLOAD -> sample.downloadedBytes
            ActiveAppsFilter.UPLOAD -> sample.uploadedBytes
        }
        val share = (itemMetric.toFloat() / maxMetric.toFloat()).coerceIn(0.06f, 1f)
        val pctNumerator = when (filter) {
            ActiveAppsFilter.DOWNLOAD -> sample.downloadedBytes
            ActiveAppsFilter.UPLOAD -> sample.uploadedBytes
            ActiveAppsFilter.LIVE, ActiveAppsFilter.SESSION -> sample.totalBytes
        }
        val sharePct = ((pctNumerator * 100L) / sumMetric).toInt().coerceIn(0, 100)

        ActiveAppTrafficItem(
            uid = sample.uid,
            packageName = pkg,
            displayName = resolved?.displayName.orEmpty(),
            downloadBytesPerSec = sample.downloadBytesPerSec,
            uploadBytesPerSec = sample.uploadBytesPerSec,
            downloadedBytes = sample.downloadedBytes,
            uploadedBytes = sample.uploadedBytes,
            isActiveNow = sample.isActiveNow,
            relativeShare = share,
            sharePercent = sharePct,
            customDownloadBytesPerSec = custom?.downloadBytesPerSec,
            isUnlimitedOverride = isUnlimited,
            isBlocked = isBlocked,
        )
    }
}

@Immutable
sealed interface DashboardUiState {
    data object Loading : DashboardUiState

    @Immutable
    data class Content(
        val connectionState: VpnConnectionState,
        val trafficSnapshot: TrafficSnapshot,
        val activeAppsTraffic: List<ActiveAppTrafficItem> = emptyList(),
        val activeAppsFilter: ActiveAppsFilter = ActiveAppsFilter.LIVE,
        val sessionAppsCount: Int = 0,
        val supportsLiveAppTraffic: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
        val lastSessionSummary: LastSessionSummary?,
        val physicalTransport: NetworkTransport,
        val activeLimit: SpeedLimitConfig,
        val preferredUnit: SpeedUnit,
        val hasAcceptedDisclosure: Boolean,
        val presets: List<SpeedPreset>,
        val elapsedMs: Long,
        val usePerNetworkProfiles: Boolean,
        val blockQuicUdp443: Boolean,
        val isVideoSaverDismissed: Boolean,
        val isCustomSheetOpen: Boolean,
        val isDisclosureDialogOpen: Boolean = false,
        val customDlInput: String,
        val customUlInput: String,
        val customInputError: Boolean,
        val editingActiveApp: ActiveAppTrafficItem? = null,
        val editingActiveAppUnifiedLimit: LimitPair? = null,
        val editingActiveAppWifiLimit: LimitPair? = null,
        val editingActiveAppCellularLimit: LimitPair? = null,
        val activeAppDlInput: String = "",
        val activeAppUlInput: String = "",
        val activeAppInputError: Boolean = false,
        val persistenceError: Boolean,
        val speedTestState: SpeedTestState = SpeedTestState(),
        val smartInsight: SmartInsight? = null,
        val speedTestRecommendation: SmartSpeedTestRecommendation? = null,
        val activeScenario: SmartScenario? = null,
        val smartModes: List<SmartModeProfile> = emptyList(),
        val activeModeId: String? = null,
        val activeModeTriggerSource: SmartModeTriggerSource = SmartModeTriggerSource.MANUAL,
        val activeModeScope: AppRuleScope = AppRuleScope.ALL,
        val isLockedBySmartMode: Boolean = false,
        val isSmartModeStandby: Boolean = false,
        val lockedAppScope: AppRuleScope? = null,
        val dataBudgetStatus: DataBudgetStatus = DataBudgetStatus(),
        val weeklyTopApps: List<WeeklyAppUsage> = emptyList(),
    ) : DashboardUiState
}

sealed interface DashboardEvent {
    data object OnToggleVpnClick : DashboardEvent
    data object OnStartSpeedTest : DashboardEvent
    data object OnCancelSpeedTest : DashboardEvent
    data class OnSelectPreset(val preset: SpeedPreset) : DashboardEvent
    data class OnApplySpeedMbps(val dlMbps: Float, val ulMbps: Float) : DashboardEvent
    data object OnOpenCustomSheet : DashboardEvent
    data object OnDismissCustomSheet : DashboardEvent
    data class OnCustomDlChanged(val value: String) : DashboardEvent
    data class OnCustomUlChanged(val value: String) : DashboardEvent
    data class OnApplyUploadRatio(val ratio: Float?) : DashboardEvent
    data object OnApplyCustomSpeed : DashboardEvent
    data class OnSelectActiveAppsFilter(val filter: ActiveAppsFilter) : DashboardEvent
    data class OnOpenActiveAppEditor(val item: ActiveAppTrafficItem) : DashboardEvent
    data object OnDismissActiveAppEditor : DashboardEvent
    data class OnSetActiveAppSpeedSelection(
        val packageName: String,
        val selection: AppSpeedSelection,
        val scope: AppRuleScope = AppRuleScope.ALL,
    ) : DashboardEvent
    data class OnActiveAppDlChanged(val value: String) : DashboardEvent
    data class OnActiveAppUlChanged(val value: String) : DashboardEvent
    data class OnApplyActiveAppManualLimit(val scope: AppRuleScope = AppRuleScope.ALL) : DashboardEvent
    data object OnDismissError : DashboardEvent
    data object OnEnableVideoSaver : DashboardEvent
    data object OnDisableVideoSaver : DashboardEvent
    data object OnDismissVideoSaver : DashboardEvent
    data object OnDismissLastSessionSummary : DashboardEvent
    data class OnApplySmartInsightLimit(
        val packageName: String,
        val dlMbps: Float,
        val ulMbps: Float,
    ) : DashboardEvent
    data class OnBlockSmartInsightApp(val packageName: String) : DashboardEvent
    data class OnDismissSmartInsight(val insightId: String) : DashboardEvent
    data class OnApplySpeedTestRecommendation(val dlMbps: Float, val ulMbps: Float) : DashboardEvent
    data object OnDismissSpeedTestRecommendation : DashboardEvent
    data class OnApplySmartScenario(val scenario: SmartScenario) : DashboardEvent
    data class OnApplySmartMode(val modeId: String) : DashboardEvent
    data object OnRestoreAutoScenario : DashboardEvent
    data class OnExtendBudgetBonus(val transport: NetworkTransport, val bonusMb: Int) : DashboardEvent
}

sealed interface DashboardEffect {
    data object ToggleVpn : DashboardEffect
    data class ShowLimitFeedback(
        val downloadBytesPerSec: Long,
        val isVpnActive: Boolean,
    ) : DashboardEffect
    data class ShowSpeedTestError(val error: SpeedTestError) : DashboardEffect
    data object SpeedTestCompleted : DashboardEffect
    data class ShowScenarioApplied(
        val scenario: SmartScenario?,
        val customModeName: String? = null,
        val affectedAppsCount: Int,
    ) : DashboardEffect
    data object ShowAutoModeRestored : DashboardEffect
}

class DashboardViewModel(
    private val preferencesRepository: SpeedPreferencesRepository,
    private val appsRepository: InstalledAppsRepository? = null,
    private val dailyUsageStore: DailyUsageStore? = null,
    private val vpnStateHolder: VpnStateHolder = VpnStateHolder,
    private val speedTestEngine: SpeedTestEngine = SpeedTestEngine(),
) : ViewModel() {

    private data class SheetDraftState(
        val isCustomSheetOpen: Boolean = false,
        val customDlInput: String = "",
        val customUlInput: String = "",
        val customInputError: Boolean = false,
        val editingActiveApp: ActiveAppTrafficItem? = null,
        val editingActiveAppUnifiedLimit: LimitPair? = null,
        val editingActiveAppWifiLimit: LimitPair? = null,
        val editingActiveAppCellularLimit: LimitPair? = null,
        val activeAppDlInput: String = "",
        val activeAppUlInput: String = "",
        val activeAppInputError: Boolean = false,
        val activeAppsFilter: ActiveAppsFilter = ActiveAppsFilter.LIVE,
        val persistenceError: Boolean = false,
        val dismissedInsightIds: Set<String> = emptySet(),
        val dismissedSpeedTestRecommendation: Boolean = false,
    )

    private val draftState = MutableStateFlow(SheetDraftState())
    private val speedTestState = MutableStateFlow(SpeedTestState())
    private val resolvedUidApps = MutableStateFlow<Map<Int, ResolvedUidApp>>(emptyMap())
    private var speedTestJob: Job? = null

    private val supportsLiveAppTraffic: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    init {
        viewModelScope.launch {
            var wasActive = vpnStateHolder.connectionState.value.isActive
            vpnStateHolder.connectionState.collect { conn ->
                val isNowActive = conn.isActive
                if (isNowActive && !wasActive && !speedTestState.value.isRunning) {
                    // Clear any previous offline speed test result so live VPN traffic shows immediately
                    speedTestState.value = SpeedTestState()
                }
                if (isNowActive && !wasActive) {
                    draftState.update { it.copy(dismissedInsightIds = emptySet()) }
                }
                wasActive = isNowActive
            }
        }
        if (supportsLiveAppTraffic && appsRepository != null) {
            viewModelScope.launch {
                combine(
                    vpnStateHolder.trafficSnapshot,
                    vpnStateHolder.screenOffUidDrains,
                ) { snap, drains ->
                    (snap.activeUidTraffic.map { it.uid } + drains.keys).distinct()
                }.collect { uids ->
                    val missing = uids.filter { it !in resolvedUidApps.value }
                    if (missing.isNotEmpty()) {
                        val newlyResolved = HashMap<Int, ResolvedUidApp>(missing.size)
                        for (uid in missing) {
                            newlyResolved[uid] = appsRepository.resolveUidApp(uid, androidSystemLabel = "")
                        }
                        resolvedUidApps.update { it + newlyResolved }
                    }
                }
            }
        }
    }

    private val _effects = MutableSharedFlow<DashboardEffect>(extraBufferCapacity = 8)
    val effects: SharedFlow<DashboardEffect> = _effects.asSharedFlow()

    val uiState: StateFlow<DashboardUiState> = combine(
        preferencesRepository.preferencesFlow,
        vpnStateHolder.connectionState,
        combine(
            vpnStateHolder.trafficSnapshot,
            vpnStateHolder.lastSessionSummary,
            resolvedUidApps,
            vpnStateHolder.screenOffUidDrains,
        ) { snap, summary, resolved, screenOffDrains ->
            Pair(Triple(snap, summary, resolved), screenOffDrains)
        },
        combine(
            vpnStateHolder.physicalTransport,
            dailyUsageStore?.historyFlow ?: flowOf(DailyUsageHistory()),
            vpnStateHolder.dataBudgetStatus,
        ) { transport, history, liveBudget -> Triple(transport, history, liveBudget) },
        combine(draftState, speedTestState) { draft, test -> draft to test },
    ) { prefs, connState, (snapTriple, screenOffDrains), (transport, history, liveBudget), (draft, testState) ->
        val (snapshot, lastSummary, resolved) = snapTriple
        val elapsed = if (connState is VpnConnectionState.Connected) {
            ((System.currentTimeMillis() - connState.connectedSinceEpochMs).coerceAtLeast(0L) / 1_000L) * 1_000L
        } else {
            0L
        }
        val activeProfile = SmartModePolicy.activeModeProfile(prefs)
        val isLockedBySmartMode = SmartModePolicy.isModeEnforcedOn(prefs, transport)
        val isSmartModeStandby = SmartModePolicy.isModeInStandby(prefs, transport)
        val activeModeScope = activeProfile?.networkScope ?: AppRuleScope.ALL
        val lockedAppScope = SmartModePolicy.lockedScope(prefs)
        val activeLimit = if (connState is VpnConnectionState.Connected) {
            SpeedLimitConfig(
                downloadBytesPerSec = connState.activeDownloadLimitBytesPerSec,
                uploadBytesPerSec = connState.activeUploadLimitBytesPerSec,
                presetId = if (connState.activeDownloadLimitBytesPerSec == 0L && connState.activeUploadLimitBytesPerSec == 0L) {
                    SpeedLimitConfig.PRESET_UNLIMITED_ID
                } else {
                    prefs.activeLimit.presetId
                },
            )
        } else {
            SmartModePolicy.resolveBaseGlobalLimit(prefs, transport)
        }

        val effectivePerApp = prefs.effectivePerAppLimits(transport)
        val activeApps = if (supportsLiveAppTraffic && connState.isActive) {
            buildActiveAppTrafficItems(
                samples = snapshot.activeUidTraffic,
                resolvedUids = resolved,
                perAppLimits = effectivePerApp,
                filter = draft.activeAppsFilter,
            )
        } else {
            emptyList()
        }
        val sessionAppsCount = if (supportsLiveAppTraffic && connState.isActive) {
            snapshot.activeUidTraffic.count { it.totalBytes > 0L }
        } else {
            0
        }

        val editingPkg = draft.editingActiveApp?.packageName
        val freshEditingApp = draft.editingActiveApp?.let { editing ->
            val custom = editingPkg?.let { effectivePerApp[it] }
            val isBlocked = custom != null &&
                (custom.downloadBytesPerSec == SpeedUnit.BLOCKED || custom.uploadBytesPerSec == SpeedUnit.BLOCKED)
            val isUnlimited = custom != null &&
                custom.downloadBytesPerSec == SpeedUnit.UNLIMITED &&
                custom.uploadBytesPerSec == SpeedUnit.UNLIMITED
            editing.copy(
                customDownloadBytesPerSec = custom?.downloadBytesPerSec,
                isUnlimitedOverride = isUnlimited,
                isBlocked = isBlocked,
            )
        }

        val todayKey = DailyUsageAnalyzer.dayKeyForEpochMs(System.currentTimeMillis())
        val liveBytesByPkg = LinkedHashMap<String, Long>()
        if (connState.isActive && supportsLiveAppTraffic) {
            for (sample in snapshot.activeUidTraffic) {
                val pkg = resolved[sample.uid]?.packageName ?: continue
                if (sample.totalBytes > 0L) {
                    liveBytesByPkg[pkg] = (liveBytesByPkg[pkg] ?: 0L) + sample.totalBytes
                }
            }
        }
        val weeklyTopApps = DailyUsageAnalyzer.computeWeeklyTopApps(
            history = history,
            todayKey = todayKey,
            liveSessionBytesByPackage = liveBytesByPkg,
        ).take(5)

        val descriptorsByUid = resolved.mapValues { (_, app) ->
            SmartAppDescriptor(
                packageName = app.packageName,
                displayName = app.displayName,
                category = app.category,
            )
        }
        val descriptorsByPkg = LinkedHashMap<String, SmartAppDescriptor>()
        for (desc in descriptorsByUid.values) {
            val pkg = desc.packageName
            if (!pkg.isNullOrBlank()) descriptorsByPkg[pkg] = desc
        }

        val effectiveVideoSaver = SmartModePolicy.resolveEffectiveVideoSaver(prefs, transport)
        val smartInsight = if (connState.isActive && supportsLiveAppTraffic) {
            SmartConsumptionAnalyzer.analyzeSession(
                samples = snapshot.activeUidTraffic,
                descriptors = descriptorsByUid,
                screenOffDrains = screenOffDrains,
                perAppLimits = effectivePerApp,
                transport = transport,
                blockQuicUdp443 = effectiveVideoSaver,
                totalSessionDownloadBytes = snapshot.totalDownloadedBytes,
                dismissedIds = draft.dismissedInsightIds,
                globalLimit = activeLimit,
            ) ?: DailyUsageAnalyzer.detectAnomaly(
                history = history,
                todayKey = todayKey,
                liveSessionBytesByPackage = liveBytesByPkg,
                descriptorsByPackage = descriptorsByPkg,
                perAppLimits = effectivePerApp,
                dismissedIds = draft.dismissedInsightIds,
                globalLimit = activeLimit,
            )
        } else {
            DailyUsageAnalyzer.detectAnomaly(
                history = history,
                todayKey = todayKey,
                liveSessionBytesByPackage = emptyMap(),
                descriptorsByPackage = descriptorsByPkg,
                perAppLimits = effectivePerApp,
                dismissedIds = draft.dismissedInsightIds,
                globalLimit = activeLimit,
            )
        }

        val effectiveBudgetStatus = if (liveBudget.budgetBytes > 0L && liveBudget.transport == transport) {
            liveBudget
        } else {
            val cfg = prefs.budgetConfigFor(transport)
            if (cfg.isEnabled) {
                DataBudgetPolicy.evaluateConfig(
                    config = cfg,
                    history = history,
                    liveSessionBytes = 0L,
                    currentBytesPerSec = 0L,
                    transport = transport,
                )
            } else {
                DataBudgetStatus(transport = transport)
            }
        }

        val isBudgetStepdownActive = effectiveBudgetStatus.stage == DataBudgetStage.WARNING_80 ||
            effectiveBudgetStatus.stage == DataBudgetStage.EXCEEDED_100
        val speedTestRecommendation = if (
            !isLockedBySmartMode &&
            testState.phase == SpeedTestPhase.COMPLETED &&
            !draft.dismissedSpeedTestRecommendation
        ) {
            SmartConsumptionAnalyzer.recommendAfterSpeedTest(
                measuredDownloadMbps = testState.downloadMbps,
                transport = transport,
                currentLimit = activeLimit,
                measuredViaVpn = testState.measuredViaVpn,
                isBudgetStepdownActive = isBudgetStepdownActive,
            )
        } else {
            null
        }

        DashboardUiState.Content(
            connectionState = connState,
            trafficSnapshot = snapshot,
            activeAppsTraffic = activeApps,
            activeAppsFilter = draft.activeAppsFilter,
            sessionAppsCount = sessionAppsCount,
            supportsLiveAppTraffic = supportsLiveAppTraffic,
            lastSessionSummary = lastSummary,
            physicalTransport = transport,
            activeLimit = activeLimit,
            preferredUnit = prefs.preferredUnit,
            hasAcceptedDisclosure = prefs.hasAcceptedVpnDisclosure,
            presets = SpeedPreset.defaults,
            elapsedMs = elapsed,
            usePerNetworkProfiles = prefs.networkProfiles.usePerNetworkProfiles,
            blockQuicUdp443 = effectiveVideoSaver,
            isVideoSaverDismissed = prefs.isVideoSaverDismissed,
            isCustomSheetOpen = !isLockedBySmartMode && draft.isCustomSheetOpen,
            isDisclosureDialogOpen = false,
            customDlInput = draft.customDlInput,
            customUlInput = draft.customUlInput,
            customInputError = draft.customInputError,
            editingActiveApp = if (isLockedBySmartMode) null else freshEditingApp,
            editingActiveAppUnifiedLimit = editingPkg?.let { prefs.perAppLimits[it] },
            editingActiveAppWifiLimit = editingPkg?.let { prefs.perAppWifiLimits[it] },
            editingActiveAppCellularLimit = editingPkg?.let { prefs.perAppCellularLimits[it] },
            activeAppDlInput = draft.activeAppDlInput,
            activeAppUlInput = draft.activeAppUlInput,
            activeAppInputError = draft.activeAppInputError,
            persistenceError = draft.persistenceError,
            speedTestState = testState,
            smartInsight = smartInsight,
            speedTestRecommendation = speedTestRecommendation,
            activeScenario = prefs.activeSmartScenario,
            smartModes = prefs.smartModesConfig.allModes(),
            activeModeId = prefs.activeSmartModeId,
            activeModeTriggerSource = prefs.activeModeTriggerSource,
            activeModeScope = activeModeScope,
            isLockedBySmartMode = isLockedBySmartMode,
            isSmartModeStandby = isSmartModeStandby,
            lockedAppScope = lockedAppScope,
            dataBudgetStatus = effectiveBudgetStatus,
            weeklyTopApps = weeklyTopApps,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState.Loading,
    )

    private fun isCurrentlyLockedBySmartMode(): Boolean =
        (uiState.value as? DashboardUiState.Content)?.isLockedBySmartMode == true

    fun onEvent(event: DashboardEvent) {
        when (event) {
            DashboardEvent.OnToggleVpnClick -> {
                if (!vpnStateHolder.connectionState.value.isTransitioning) {
                    _effects.tryEmit(DashboardEffect.ToggleVpn)
                }
            }

            DashboardEvent.OnStartSpeedTest -> startSpeedTest()
            DashboardEvent.OnCancelSpeedTest -> cancelSpeedTest()

            is DashboardEvent.OnSelectPreset -> if (!isCurrentlyLockedBySmartMode()) applyPreset(event.preset)
            is DashboardEvent.OnApplySpeedMbps -> if (!isCurrentlyLockedBySmartMode()) applySpeedMbps(event.dlMbps, event.ulMbps)
            DashboardEvent.OnOpenCustomSheet -> if (!isCurrentlyLockedBySmartMode()) openCustomSheet()
            DashboardEvent.OnDismissCustomSheet -> {
                draftState.update { it.copy(isCustomSheetOpen = false, customInputError = false) }
            }

            is DashboardEvent.OnCustomDlChanged -> {
                draftState.update { it.copy(customDlInput = event.value, customInputError = false) }
            }

            is DashboardEvent.OnCustomUlChanged -> {
                draftState.update { it.copy(customUlInput = event.value, customInputError = false) }
            }

            is DashboardEvent.OnApplyUploadRatio -> {
                val dlVal = draftState.value.customDlInput.trim().replace(',', '.').toDoubleOrNull()
                val nextUl = when {
                    event.ratio == null -> "0"
                    dlVal == null || dlVal <= 0.0 -> "0"
                    else -> {
                        val computed = dlVal * event.ratio
                        if (computed % 1.0 == 0.0) {
                            computed.toLong().toString()
                        } else {
                            String.format(Locale.US, "%.2f", computed)
                        }
                    }
                }
                draftState.update { it.copy(customUlInput = nextUl, customInputError = false) }
            }

            DashboardEvent.OnApplyCustomSpeed -> if (!isCurrentlyLockedBySmartMode()) applyCustomSpeed()
            is DashboardEvent.OnSelectActiveAppsFilter -> {
                draftState.update { it.copy(activeAppsFilter = event.filter) }
            }
            is DashboardEvent.OnOpenActiveAppEditor -> if (!isCurrentlyLockedBySmartMode()) openActiveAppEditor(event.item)
            DashboardEvent.OnDismissActiveAppEditor -> {
                draftState.update {
                    it.copy(
                        editingActiveApp = null,
                        activeAppDlInput = "",
                        activeAppUlInput = "",
                        activeAppInputError = false,
                    )
                }
            }
            is DashboardEvent.OnSetActiveAppSpeedSelection -> {
                val content = uiState.value as? DashboardUiState.Content ?: return
                if (content.isLockedBySmartMode) return
                val effectiveScope = resolveUnlockedScope(event.scope, content.lockedAppScope) ?: return
                viewModelScope.launch {
                    preferencesRepository.setPerAppLimit(
                        packageName = event.packageName,
                        limit = event.selection.toLimitPair(),
                        scope = effectiveScope,
                        preserveActiveSmartMode = content.isSmartModeStandby,
                    )
                }
            }
            is DashboardEvent.OnActiveAppDlChanged -> {
                draftState.update { it.copy(activeAppDlInput = event.value, activeAppInputError = false) }
            }
            is DashboardEvent.OnActiveAppUlChanged -> {
                draftState.update { it.copy(activeAppUlInput = event.value, activeAppInputError = false) }
            }
            is DashboardEvent.OnApplyActiveAppManualLimit -> if (!isCurrentlyLockedBySmartMode()) applyActiveAppManualLimit(event.scope)
            DashboardEvent.OnDismissError -> {
                if (vpnStateHolder.connectionState.value is VpnConnectionState.Error) {
                    vpnStateHolder.setDisconnected()
                }
                draftState.update { it.copy(persistenceError = false) }
            }

            DashboardEvent.OnEnableVideoSaver -> {
                val content = uiState.value as? DashboardUiState.Content ?: return
                if (content.isLockedBySmartMode) return
                viewModelScope.launch {
                    runCatching {
                        preferencesRepository.setBlockQuicUdp443(
                            enabled = true,
                            preserveActiveSmartMode = content.isSmartModeStandby,
                        )
                    }
                }
            }

            DashboardEvent.OnDisableVideoSaver -> {
                val content = uiState.value as? DashboardUiState.Content ?: return
                if (content.isLockedBySmartMode) return
                viewModelScope.launch {
                    runCatching {
                        preferencesRepository.setBlockQuicUdp443(
                            enabled = false,
                            preserveActiveSmartMode = content.isSmartModeStandby,
                        )
                    }
                }
            }

            DashboardEvent.OnDismissVideoSaver -> {
                viewModelScope.launch {
                    runCatching { preferencesRepository.setVideoSaverDismissed(true) }
                }
            }

            DashboardEvent.OnDismissLastSessionSummary -> {
                vpnStateHolder.dismissLastSessionSummary()
            }

            is DashboardEvent.OnApplySmartInsightLimit -> {
                val content = uiState.value as? DashboardUiState.Content ?: return
                if (content.isLockedBySmartMode) return
                val effectiveScope = resolveUnlockedScope(AppRuleScope.ALL, content.lockedAppScope) ?: return
                val dlBps = mbpsToBytesPerSec(event.dlMbps)
                val ulBps = mbpsToBytesPerSec(event.ulMbps)
                viewModelScope.launch {
                    runCatching {
                        preferencesRepository.setPerAppLimit(
                            packageName = event.packageName,
                            limit = LimitPair(dlBps, ulBps),
                            scope = effectiveScope,
                            preserveActiveSmartMode = content.isSmartModeStandby,
                        )
                    }.onFailure {
                        draftState.update { it.copy(persistenceError = true) }
                    }
                }
            }

            is DashboardEvent.OnBlockSmartInsightApp -> {
                val content = uiState.value as? DashboardUiState.Content ?: return
                if (content.isLockedBySmartMode) return
                val effectiveScope = resolveUnlockedScope(AppRuleScope.ALL, content.lockedAppScope) ?: return
                viewModelScope.launch {
                    runCatching {
                        preferencesRepository.setPerAppLimit(
                            packageName = event.packageName,
                            limit = LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED),
                            scope = effectiveScope,
                            preserveActiveSmartMode = content.isSmartModeStandby,
                        )
                    }.onFailure {
                        draftState.update { it.copy(persistenceError = true) }
                    }
                }
            }

            is DashboardEvent.OnDismissSmartInsight -> {
                draftState.update { it.copy(dismissedInsightIds = it.dismissedInsightIds + event.insightId) }
            }

            is DashboardEvent.OnApplySpeedTestRecommendation -> {
                if (isCurrentlyLockedBySmartMode()) return
                draftState.update { it.copy(dismissedSpeedTestRecommendation = true) }
                applySpeedMbps(event.dlMbps, event.ulMbps)
            }

            DashboardEvent.OnDismissSpeedTestRecommendation -> {
                draftState.update { it.copy(dismissedSpeedTestRecommendation = true) }
            }

            is DashboardEvent.OnApplySmartScenario -> applySmartMode(event.scenario.name)
            is DashboardEvent.OnApplySmartMode -> applySmartMode(event.modeId)
            DashboardEvent.OnRestoreAutoScenario -> restoreAutoScenario()
            is DashboardEvent.OnExtendBudgetBonus -> {
                viewModelScope.launch {
                    runCatching {
                        val prefs = preferencesRepository.preferencesFlow.first()
                        val cfg = prefs.budgetConfigFor(event.transport)
                        val window = DataBudgetPolicy.computeCycleWindow(
                            cycle = cfg.cycle,
                            resetDayOfMonth = cfg.resetDayOfMonth,
                            resetDayOfWeek = cfg.resetDayOfWeek,
                        )
                        preferencesRepository.addNetworkBudgetBonusMb(event.transport, event.bonusMb, window.cycleKey)
                    }.onFailure { draftState.update { it.copy(persistenceError = true) } }
                }
            }
        }
    }

    private fun applyPreset(preset: SpeedPreset) {
        persistLimit(
            SpeedLimitConfig(
                downloadBytesPerSec = preset.downloadBytesPerSec,
                uploadBytesPerSec = preset.uploadBytesPerSec,
                presetId = preset.id,
            ),
        )
    }

    private fun applySpeedMbps(dlMbps: Float, ulMbps: Float) {
        val dlBps = mbpsToBytesPerSec(dlMbps)
        val ulBps = mbpsToBytesPerSec(ulMbps)
        val presetId = when {
            dlBps == SpeedUnit.BLOCKED -> SpeedLimitConfig.PRESET_BLOCKED_ID
            else -> SpeedPreset.defaults.firstOrNull {
                it.downloadBytesPerSec == dlBps && it.uploadBytesPerSec == ulBps
            }?.id ?: SpeedLimitConfig.PRESET_CUSTOM_ID
        }
        persistLimit(SpeedLimitConfig(dlBps, ulBps, presetId))
    }

    private fun openCustomSheet() {
        val currentState = uiState.value as? DashboardUiState.Content ?: return
        val unit = currentState.preferredUnit
        val dlFormatted = formatInputValue(currentState.activeLimit.downloadBytesPerSec, unit)
        val ulFormatted = formatInputValue(currentState.activeLimit.uploadBytesPerSec, unit)
        draftState.update {
            it.copy(
                isCustomSheetOpen = true,
                customDlInput = dlFormatted,
                customUlInput = ulFormatted,
                customInputError = false,
            )
        }
    }

    private fun applyCustomSpeed() {
        val currentState = uiState.value as? DashboardUiState.Content ?: return
        val draft = draftState.value
        val dlVal = draft.customDlInput.trim().replace(',', '.').toDoubleOrNull()
        val ulVal = draft.customUlInput.trim().replace(',', '.').toDoubleOrNull()
        if (dlVal == null || dlVal < 0.0 || ulVal == null || ulVal < 0.0) {
            draftState.update { it.copy(customInputError = true) }
            return
        }

        val unit = currentState.preferredUnit
        val dlBps = unit.toBytesPerSec(dlVal)
        val ulBps = unit.toBytesPerSec(ulVal)

        draftState.update { it.copy(isCustomSheetOpen = false, customInputError = false) }
        persistLimit(
            SpeedLimitConfig(
                downloadBytesPerSec = dlBps,
                uploadBytesPerSec = ulBps,
                presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
            ),
        )
    }

    private fun resolveUnlockedScope(
        requested: AppRuleScope,
        lockedScope: AppRuleScope?,
    ): AppRuleScope? = when (lockedScope) {
        null -> requested
        AppRuleScope.ALL -> null
        AppRuleScope.WIFI -> when (requested) {
            AppRuleScope.WIFI -> null
            AppRuleScope.ALL, AppRuleScope.CELLULAR -> AppRuleScope.CELLULAR
        }
        AppRuleScope.CELLULAR -> when (requested) {
            AppRuleScope.CELLULAR -> null
            AppRuleScope.ALL, AppRuleScope.WIFI -> AppRuleScope.WIFI
        }
    }

    private fun persistLimit(limitConfig: SpeedLimitConfig) {
        viewModelScope.launch {
            runCatching {
                val currentPrefs = preferencesRepository.preferencesFlow.first()
                val transport = vpnStateHolder.physicalTransport.value
                if (SmartModePolicy.isModeEnforcedOn(currentPrefs, transport)) {
                    // Race-proof guard: never allow manual speed writes to override an active Smart Mode
                    return@launch
                }
                if (currentPrefs.networkProfiles.usePerNetworkProfiles) {
                    val updatedProfiles = when (transport) {
                        NetworkTransport.WIFI -> currentPrefs.networkProfiles.copy(wifiLimit = limitConfig)
                        NetworkTransport.CELLULAR -> currentPrefs.networkProfiles.copy(cellularLimit = limitConfig)
                        else -> currentPrefs.networkProfiles
                    }
                    preferencesRepository.updateNetworkProfiles(updatedProfiles)
                }
                if (SmartModePolicy.isModeInStandby(currentPrefs, transport)) {
                    // Keep the armed Smart Mode for the other network intact while editing this network
                    preferencesRepository.updatePersonalLimitPreservingMode(limitConfig)
                } else {
                    preferencesRepository.updateActiveLimit(limitConfig)
                }
                if (!speedTestState.value.isRunning && speedTestState.value.phase == SpeedTestPhase.COMPLETED) {
                    speedTestState.value = SpeedTestState()
                }
                _effects.emit(
                    DashboardEffect.ShowLimitFeedback(
                        downloadBytesPerSec = limitConfig.downloadBytesPerSec,
                        isVpnActive = vpnStateHolder.connectionState.value.isActive,
                    ),
                )
            }.onFailure {
                draftState.update { it.copy(persistenceError = true) }
            }
        }
    }

    private fun formatInputValue(bytesPerSec: Long, unit: SpeedUnit): String {
        if (bytesPerSec <= 0L || bytesPerSec == SpeedUnit.BLOCKED) return "0"
        val converted = unit.fromBytesPerSec(bytesPerSec)
        return if (converted % 1.0 == 0.0) {
            converted.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", converted)
        }
    }

    private fun startSpeedTest() {
        if (speedTestState.value.isRunning) return
        if (vpnStateHolder.physicalTransport.value == NetworkTransport.NONE) {
            _effects.tryEmit(DashboardEffect.ShowSpeedTestError(SpeedTestError.NO_INTERNET))
            return
        }
        draftState.update { it.copy(dismissedSpeedTestRecommendation = false) }
        speedTestJob?.cancel()
        speedTestJob = viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val isVpnActive = vpnStateHolder.connectionState.value.isActive
            val measuredViaVpn = isVpnActive &&
                (prefs.filterMode != AppFilterMode.ONLY_SELECTED || prefs.selectedPackages.isEmpty())
            speedTestEngine.runTest(measuredViaVpn = measuredViaVpn).collect { state ->
                speedTestState.value = state
                if (state.phase == SpeedTestPhase.ERROR && state.error != null) {
                    _effects.tryEmit(DashboardEffect.ShowSpeedTestError(state.error))
                }
            }
            // When VPN is active, hold the completed test result briefly (5s) then smoothly
            // hand the speedometer & metric cards back to real-time live device traffic.
            if (speedTestState.value.phase == SpeedTestPhase.COMPLETED) {
                runCatching { preferencesRepository.recordCompletedSpeedTest() }
                _effects.tryEmit(DashboardEffect.SpeedTestCompleted)
            }
            if (speedTestState.value.phase == SpeedTestPhase.COMPLETED &&
                vpnStateHolder.connectionState.value.isActive
            ) {
                delay(5_000L)
                if (speedTestState.value.phase == SpeedTestPhase.COMPLETED &&
                    vpnStateHolder.connectionState.value.isActive
                ) {
                    speedTestState.value = SpeedTestState()
                }
            }
        }
    }

    private fun cancelSpeedTest() {
        speedTestJob?.cancel()
        speedTestJob = null
        speedTestState.value = SpeedTestState()
    }

    private fun openActiveAppEditor(item: ActiveAppTrafficItem) {
        if (!supportsLiveAppTraffic || item.packageName.isNullOrBlank()) return
        val unit = (uiState.value as? DashboardUiState.Content)?.preferredUnit ?: SpeedUnit.MBPS
        val dl = item.customDownloadBytesPerSec
            ?.takeIf { it != SpeedUnit.BLOCKED }
            ?.let { formatInputValue(it, unit) } ?: "0"
        draftState.update {
            it.copy(
                editingActiveApp = item,
                activeAppDlInput = dl,
                activeAppUlInput = "0",
                activeAppInputError = false,
            )
        }
    }

    private fun applyActiveAppManualLimit(scope: AppRuleScope) {
        val currentState = uiState.value as? DashboardUiState.Content ?: return
        val pkg = draftState.value.editingActiveApp?.packageName ?: return
        val dlVal = draftState.value.activeAppDlInput.trim().replace(',', '.').toDoubleOrNull()
        val ulVal = draftState.value.activeAppUlInput.trim().replace(',', '.').toDoubleOrNull()
        if (dlVal == null || dlVal < 0.0 || ulVal == null || ulVal < 0.0) {
            draftState.update { it.copy(activeAppInputError = true) }
            return
        }
        val unit = currentState.preferredUnit
        val pair = LimitPair(
            downloadBytesPerSec = unit.toBytesPerSec(dlVal),
            uploadBytesPerSec = unit.toBytesPerSec(ulVal),
        )
        val effectiveScope = resolveUnlockedScope(scope, currentState.lockedAppScope) ?: return
        draftState.update {
            it.copy(
                editingActiveApp = null,
                activeAppDlInput = "",
                activeAppUlInput = "",
                activeAppInputError = false,
            )
        }
        viewModelScope.launch {
            preferencesRepository.setPerAppLimit(
                packageName = pkg,
                limit = pair,
                scope = effectiveScope,
                preserveActiveSmartMode = currentState.isSmartModeStandby,
            )
        }
    }

    private fun applySmartMode(modeId: String) {
        viewModelScope.launch {
            runCatching {
                val currentPrefs = preferencesRepository.preferencesFlow.first()
                if (currentPrefs.activeSmartModeId == modeId) {
                    preferencesRepository.restoreAutoPersonalMode()
                    _effects.emit(DashboardEffect.ShowAutoModeRestored)
                    return@launch
                }
                val profile = currentPrefs.smartModesConfig.findById(modeId) ?: return@launch
                val installed = appsRepository?.loadLaunchableApps()?.getOrNull().orEmpty()
                val plan = SmartScenarioEngine.buildPlan(
                    profile = profile,
                    installedApps = installed,
                    categorize = AppCategorizer::categorize,
                )
                preferencesRepository.applySmartScenario(plan, SmartModeTriggerSource.MANUAL)
                _effects.emit(
                    DashboardEffect.ShowScenarioApplied(
                        scenario = profile.builtInScenario,
                        customModeName = profile.customName.takeIf { profile.isCustomMode },
                        affectedAppsCount = plan.perAppUpdates.size,
                    ),
                )
            }.onFailure {
                draftState.update { it.copy(persistenceError = true) }
            }
        }
    }

    private fun restoreAutoScenario() {
        viewModelScope.launch {
            runCatching {
                val currentPrefs = preferencesRepository.preferencesFlow.first()
                if (currentPrefs.activeSmartModeId != null || currentPrefs.activeSmartScenario != null) {
                    preferencesRepository.restoreAutoPersonalMode()
                    _effects.emit(DashboardEffect.ShowAutoModeRestored)
                }
            }.onFailure {
                draftState.update { it.copy(persistenceError = true) }
            }
        }
    }

    override fun onCleared() {
        speedTestJob?.cancel()
    }

    class Factory(
        private val preferencesRepository: SpeedPreferencesRepository,
        private val appsRepository: InstalledAppsRepository? = null,
        private val dailyUsageStore: DailyUsageStore? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(
                preferencesRepository = preferencesRepository,
                appsRepository = appsRepository,
                dailyUsageStore = dailyUsageStore,
            ) as T
        }
    }
}
