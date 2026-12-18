package com.shehabgo.speedinternet.feature.dashboard

import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.data.ResolvedUidApp
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.model.AppFilterMode
import com.shehabgo.speedinternet.core.model.LastSessionSummary
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedPreset
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.TrafficSnapshot
import com.shehabgo.speedinternet.core.model.UidTrafficSample
import com.shehabgo.speedinternet.core.model.VpnConnectionState
import com.shehabgo.speedinternet.core.network.SpeedTestEngine
import com.shehabgo.speedinternet.core.network.SpeedTestError
import com.shehabgo.speedinternet.core.network.SpeedTestPhase
import com.shehabgo.speedinternet.core.network.SpeedTestState
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import com.shehabgo.speedinternet.feature.apps.AppSpeedSelection
import com.shehabgo.speedinternet.feature.apps.toLimitPair
import com.shehabgo.speedinternet.ui.components.mbpsToBytesPerSec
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
        val activeAppDlInput: String = "",
        val activeAppUlInput: String = "",
        val activeAppInputError: Boolean = false,
        val persistenceError: Boolean,
        val speedTestState: SpeedTestState = SpeedTestState(),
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
    data class OnSetActiveAppSpeedSelection(val packageName: String, val selection: AppSpeedSelection) : DashboardEvent
    data class OnActiveAppDlChanged(val value: String) : DashboardEvent
    data class OnActiveAppUlChanged(val value: String) : DashboardEvent
    data object OnApplyActiveAppManualLimit : DashboardEvent
    data object OnDismissError : DashboardEvent
    data object OnEnableVideoSaver : DashboardEvent
    data object OnDisableVideoSaver : DashboardEvent
    data object OnDismissVideoSaver : DashboardEvent
    data object OnDismissLastSessionSummary : DashboardEvent
}

sealed interface DashboardEffect {
    data object ToggleVpn : DashboardEffect
    data class ShowLimitFeedback(
        val downloadBytesPerSec: Long,
        val isVpnActive: Boolean,
    ) : DashboardEffect
    data class ShowSpeedTestError(val error: SpeedTestError) : DashboardEffect
    data object SpeedTestCompleted : DashboardEffect
}

class DashboardViewModel(
    private val preferencesRepository: SpeedPreferencesRepository,
    private val appsRepository: InstalledAppsRepository? = null,
    private val vpnStateHolder: VpnStateHolder = VpnStateHolder,
    private val speedTestEngine: SpeedTestEngine = SpeedTestEngine(),
) : ViewModel() {

    private data class SheetDraftState(
        val isCustomSheetOpen: Boolean = false,
        val customDlInput: String = "",
        val customUlInput: String = "",
        val customInputError: Boolean = false,
        val editingActiveApp: ActiveAppTrafficItem? = null,
        val activeAppDlInput: String = "",
        val activeAppUlInput: String = "",
        val activeAppInputError: Boolean = false,
        val activeAppsFilter: ActiveAppsFilter = ActiveAppsFilter.LIVE,
        val persistenceError: Boolean = false,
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
                wasActive = isNowActive
            }
        }
        if (supportsLiveAppTraffic && appsRepository != null) {
            viewModelScope.launch {
                vpnStateHolder.trafficSnapshot.collect { snap ->
                    val missing = snap.activeUidTraffic
                        .map { it.uid }
                        .filter { it !in resolvedUidApps.value }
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
        ) { snap, summary, resolved -> Triple(snap, summary, resolved) },
        vpnStateHolder.physicalTransport,
        combine(draftState, speedTestState) { draft, test -> draft to test },
    ) { prefs, connState, (snapshot, lastSummary, resolved), transport, (draft, testState) ->
        val elapsed = if (connState is VpnConnectionState.Connected) {
            (System.currentTimeMillis() - connState.connectedSinceEpochMs).coerceAtLeast(0L)
        } else {
            0L
        }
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
        } else if (prefs.networkProfiles.usePerNetworkProfiles) {
            when (transport) {
                NetworkTransport.WIFI -> prefs.networkProfiles.wifiLimit
                NetworkTransport.CELLULAR -> prefs.networkProfiles.cellularLimit
                NetworkTransport.OTHER, NetworkTransport.NONE -> prefs.activeLimit
            }
        } else {
            prefs.activeLimit
        }

        val activeApps = if (supportsLiveAppTraffic && connState.isActive) {
            buildActiveAppTrafficItems(
                samples = snapshot.activeUidTraffic,
                resolvedUids = resolved,
                perAppLimits = prefs.perAppLimits,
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

        val freshEditingApp = draft.editingActiveApp?.let { editing ->
            val pkg = editing.packageName
            val custom = pkg?.let { prefs.perAppLimits[it] }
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
            blockQuicUdp443 = prefs.blockQuicUdp443,
            isVideoSaverDismissed = prefs.isVideoSaverDismissed,
            isCustomSheetOpen = draft.isCustomSheetOpen,
            isDisclosureDialogOpen = false,
            customDlInput = draft.customDlInput,
            customUlInput = draft.customUlInput,
            customInputError = draft.customInputError,
            editingActiveApp = freshEditingApp,
            activeAppDlInput = draft.activeAppDlInput,
            activeAppUlInput = draft.activeAppUlInput,
            activeAppInputError = draft.activeAppInputError,
            persistenceError = draft.persistenceError,
            speedTestState = testState,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState.Loading,
    )

    fun onEvent(event: DashboardEvent) {
        when (event) {
            DashboardEvent.OnToggleVpnClick -> {
                if (!vpnStateHolder.connectionState.value.isTransitioning) {
                    _effects.tryEmit(DashboardEffect.ToggleVpn)
                }
            }

            DashboardEvent.OnStartSpeedTest -> startSpeedTest()
            DashboardEvent.OnCancelSpeedTest -> cancelSpeedTest()

            is DashboardEvent.OnSelectPreset -> applyPreset(event.preset)
            is DashboardEvent.OnApplySpeedMbps -> applySpeedMbps(event.dlMbps, event.ulMbps)
            DashboardEvent.OnOpenCustomSheet -> openCustomSheet()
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

            DashboardEvent.OnApplyCustomSpeed -> applyCustomSpeed()
            is DashboardEvent.OnSelectActiveAppsFilter -> {
                draftState.update { it.copy(activeAppsFilter = event.filter) }
            }
            is DashboardEvent.OnOpenActiveAppEditor -> openActiveAppEditor(event.item)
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
                viewModelScope.launch {
                    preferencesRepository.setPerAppLimit(event.packageName, event.selection.toLimitPair())
                }
            }
            is DashboardEvent.OnActiveAppDlChanged -> {
                draftState.update { it.copy(activeAppDlInput = event.value, activeAppInputError = false) }
            }
            is DashboardEvent.OnActiveAppUlChanged -> {
                draftState.update { it.copy(activeAppUlInput = event.value, activeAppInputError = false) }
            }
            DashboardEvent.OnApplyActiveAppManualLimit -> applyActiveAppManualLimit()
            DashboardEvent.OnDismissError -> {
                if (vpnStateHolder.connectionState.value is VpnConnectionState.Error) {
                    vpnStateHolder.setDisconnected()
                }
                draftState.update { it.copy(persistenceError = false) }
            }

            DashboardEvent.OnEnableVideoSaver -> {
                viewModelScope.launch {
                    runCatching { preferencesRepository.setBlockQuicUdp443(true) }
                }
            }

            DashboardEvent.OnDisableVideoSaver -> {
                viewModelScope.launch {
                    runCatching { preferencesRepository.setBlockQuicUdp443(false) }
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

    private fun persistLimit(limitConfig: SpeedLimitConfig) {
        viewModelScope.launch {
            runCatching {
                val currentPrefs = preferencesRepository.preferencesFlow.first()
                if (currentPrefs.networkProfiles.usePerNetworkProfiles) {
                    val transport = vpnStateHolder.physicalTransport.value
                    val updatedProfiles = when (transport) {
                        NetworkTransport.WIFI -> currentPrefs.networkProfiles.copy(wifiLimit = limitConfig)
                        NetworkTransport.CELLULAR -> currentPrefs.networkProfiles.copy(cellularLimit = limitConfig)
                        else -> currentPrefs.networkProfiles
                    }
                    preferencesRepository.updateNetworkProfiles(updatedProfiles)
                }
                preferencesRepository.updateActiveLimit(limitConfig)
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
        speedTestJob?.cancel()
        speedTestJob = viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val isVpnActive = vpnStateHolder.connectionState.value.isActive
            val measuredViaVpn = isVpnActive && prefs.filterMode != AppFilterMode.ONLY_SELECTED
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

    private fun applyActiveAppManualLimit() {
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
        draftState.update {
            it.copy(
                editingActiveApp = null,
                activeAppDlInput = "",
                activeAppUlInput = "",
                activeAppInputError = false,
            )
        }
        viewModelScope.launch {
            preferencesRepository.setPerAppLimit(pkg, pair)
        }
    }

    override fun onCleared() {
        speedTestJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val preferencesRepository: SpeedPreferencesRepository,
        private val appsRepository: InstalledAppsRepository? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(
                preferencesRepository = preferencesRepository,
                appsRepository = appsRepository,
            ) as T
        }
    }
}
