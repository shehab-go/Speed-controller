package com.shehabgo.speedinternet.feature.dashboard

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.model.AppFilterMode
import com.shehabgo.speedinternet.core.model.LastSessionSummary
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedPreset
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.TrafficSnapshot
import com.shehabgo.speedinternet.core.model.VpnConnectionState
import com.shehabgo.speedinternet.core.network.SpeedTestEngine
import com.shehabgo.speedinternet.core.network.SpeedTestError
import com.shehabgo.speedinternet.core.network.SpeedTestPhase
import com.shehabgo.speedinternet.core.network.SpeedTestState
import com.shehabgo.speedinternet.core.network.VpnStateHolder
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

@Immutable
sealed interface DashboardUiState {
    data object Loading : DashboardUiState

    @Immutable
    data class Content(
        val connectionState: VpnConnectionState,
        val trafficSnapshot: TrafficSnapshot,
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
}

class DashboardViewModel(
    private val preferencesRepository: SpeedPreferencesRepository,
    private val vpnStateHolder: VpnStateHolder = VpnStateHolder,
    private val speedTestEngine: SpeedTestEngine = SpeedTestEngine(),
) : ViewModel() {

    private data class SheetDraftState(
        val isCustomSheetOpen: Boolean = false,
        val customDlInput: String = "",
        val customUlInput: String = "",
        val customInputError: Boolean = false,
        val persistenceError: Boolean = false,
    )

    private val draftState = MutableStateFlow(SheetDraftState())
    private val speedTestState = MutableStateFlow(SpeedTestState())
    private var speedTestJob: Job? = null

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
    }

    private val _effects = MutableSharedFlow<DashboardEffect>(extraBufferCapacity = 8)
    val effects: SharedFlow<DashboardEffect> = _effects.asSharedFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val elapsedMsFlow = vpnStateHolder.connectionState
        .flatMapLatest { conn ->
            if (conn is VpnConnectionState.Connected) {
                flow {
                    while (true) {
                        emit((System.currentTimeMillis() - conn.connectedSinceEpochMs).coerceAtLeast(0L))
                        delay(1_000L)
                    }
                }
            } else {
                flowOf(0L)
            }
        }

    val uiState: StateFlow<DashboardUiState> = combine(
        preferencesRepository.preferencesFlow,
        vpnStateHolder.connectionState,
        combine(vpnStateHolder.trafficSnapshot, vpnStateHolder.lastSessionSummary) { snap, summary -> snap to summary },
        vpnStateHolder.physicalTransport,
        combine(elapsedMsFlow, draftState, speedTestState) { elapsed, draft, test ->
            Triple(elapsed, draft, test)
        },
    ) { prefs, connState, (snapshot, lastSummary), transport, (elapsed, draft, testState) ->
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

        DashboardUiState.Content(
            connectionState = connState,
            trafficSnapshot = snapshot,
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
        val matchingPreset = SpeedPreset.defaults.firstOrNull {
            it.downloadBytesPerSec == dlBps && it.uploadBytesPerSec == ulBps
        }
        val presetId = matchingPreset?.id ?: SpeedLimitConfig.PRESET_CUSTOM_ID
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
        if (bytesPerSec <= 0L) return "0"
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

    override fun onCleared() {
        speedTestJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val preferencesRepository: SpeedPreferencesRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(preferencesRepository) as T
        }
    }
}
