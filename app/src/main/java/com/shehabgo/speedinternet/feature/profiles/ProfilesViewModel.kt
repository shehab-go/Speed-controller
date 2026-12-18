package com.shehabgo.speedinternet.feature.profiles

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.shehabgo.speedinternet.core.data.DailyUsageAnalyzer
import com.shehabgo.speedinternet.core.data.DailyUsageHistory
import com.shehabgo.speedinternet.core.data.DailyUsageStore
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.model.NetworkProfileRules
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.network.DataBudgetPolicy
import com.shehabgo.speedinternet.core.network.DataBudgetStatus
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import com.shehabgo.speedinternet.ui.components.mbpsToBytesPerSec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class ProfileTargetNetwork {
    WIFI,
    CELLULAR,
}

@Immutable
sealed interface ProfilesUiState {
    data object Loading : ProfilesUiState

    @Immutable
    data class Content(
        val rules: NetworkProfileRules,
        val currentTransport: NetworkTransport,
        val preferredUnit: SpeedUnit,
        val editingTarget: ProfileTargetNetwork?,
        val dlInput: String,
        val ulInput: String,
        val inputError: Boolean,
        val saveError: Boolean,
        val dailyWifiBudgetMb: Int = 0,
        val wifiBudgetStatus: DataBudgetStatus = DataBudgetStatus(transport = NetworkTransport.WIFI),
        val dailyCellularBudgetMb: Int = 0,
        val cellularBudgetStatus: DataBudgetStatus = DataBudgetStatus(transport = NetworkTransport.CELLULAR),
    ) : ProfilesUiState
}

sealed interface ProfilesEvent {
    data class OnTogglePerNetwork(val enabled: Boolean) : ProfilesEvent
    data class OnEditProfile(val target: ProfileTargetNetwork) : ProfilesEvent
    data object OnDismissEditor : ProfilesEvent
    data class OnDlChanged(val value: String) : ProfilesEvent
    data class OnUlChanged(val value: String) : ProfilesEvent
    data object OnApplyProfile : ProfilesEvent
    data object OnDismissSaveError : ProfilesEvent
    data class OnSelectSpeedMbps(
        val target: ProfileTargetNetwork,
        val dlMbps: Float,
        val ulMbps: Float,
    ) : ProfilesEvent
    data class OnSelectDailyBudget(
        val target: ProfileTargetNetwork,
        val budgetMb: Int,
    ) : ProfilesEvent
}

class ProfilesViewModel(
    private val preferencesRepository: SpeedPreferencesRepository,
    vpnStateHolder: VpnStateHolder = VpnStateHolder,
    dailyUsageStore: DailyUsageStore? = null,
) : ViewModel() {

    private data class Draft(
        val editingTarget: ProfileTargetNetwork? = null,
        val dlInput: String = "",
        val ulInput: String = "",
        val inputError: Boolean = false,
        val saveError: Boolean = false,
    )

    private val draft = MutableStateFlow(Draft())

    val uiState: StateFlow<ProfilesUiState> = combine(
        preferencesRepository.preferencesFlow,
        vpnStateHolder.physicalTransport,
        draft,
        dailyUsageStore?.historyFlow ?: flowOf(DailyUsageHistory()),
        vpnStateHolder.dataBudgetStatus,
    ) { prefs, transport, d, history, liveBudget ->
        val todayKey = DailyUsageAnalyzer.dayKeyForEpochMs(System.currentTimeMillis())
        val wifiBudgetStatus = if (liveBudget.budgetBytes > 0L && liveBudget.transport == NetworkTransport.WIFI) {
            liveBudget
        } else {
            val usedWifiToday = history.wifiBytesByDay[todayKey] ?: 0L
            DataBudgetPolicy.evaluate(
                budgetMb = prefs.dailyWifiBudgetMb,
                usedBytes = usedWifiToday,
                currentBytesPerSec = 0L,
                transport = NetworkTransport.WIFI,
            )
        }
        val cellularBudgetStatus = if (liveBudget.budgetBytes > 0L && liveBudget.transport == NetworkTransport.CELLULAR) {
            liveBudget
        } else {
            val usedCellToday = history.cellularBytesByDay[todayKey] ?: 0L
            DataBudgetPolicy.evaluate(
                budgetMb = prefs.dailyCellularBudgetMb,
                usedBytes = usedCellToday,
                currentBytesPerSec = 0L,
                transport = NetworkTransport.CELLULAR,
            )
        }
        ProfilesUiState.Content(
            rules = prefs.networkProfiles,
            currentTransport = transport,
            preferredUnit = prefs.preferredUnit,
            editingTarget = d.editingTarget,
            dlInput = d.dlInput,
            ulInput = d.ulInput,
            inputError = d.inputError,
            saveError = d.saveError,
            dailyWifiBudgetMb = prefs.dailyWifiBudgetMb,
            wifiBudgetStatus = wifiBudgetStatus,
            dailyCellularBudgetMb = prefs.dailyCellularBudgetMb,
            cellularBudgetStatus = cellularBudgetStatus,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ProfilesUiState.Loading,
    )

    fun onEvent(event: ProfilesEvent) {
        val current = uiState.value as? ProfilesUiState.Content
        when (event) {
            is ProfilesEvent.OnTogglePerNetwork -> {
                if (current == null) return
                val updated = current.rules.copy(usePerNetworkProfiles = event.enabled)
                saveRules(updated)
            }

            is ProfilesEvent.OnSelectSpeedMbps -> {
                if (current == null) return
                val dlBytes = mbpsToBytesPerSec(event.dlMbps)
                val ulBytes = mbpsToBytesPerSec(event.ulMbps)
                val newLimit = SpeedLimitConfig(
                    downloadBytesPerSec = dlBytes,
                    uploadBytesPerSec = ulBytes,
                    presetId = when {
                        dlBytes == SpeedUnit.BLOCKED -> SpeedLimitConfig.PRESET_BLOCKED_ID
                        dlBytes <= 0L -> SpeedLimitConfig.PRESET_UNLIMITED_ID
                        else -> SpeedLimitConfig.PRESET_CUSTOM_ID
                    },
                )
                val updated = when (event.target) {
                    ProfileTargetNetwork.WIFI -> current.rules.copy(
                        usePerNetworkProfiles = true,
                        wifiLimit = newLimit,
                    )
                    ProfileTargetNetwork.CELLULAR -> current.rules.copy(
                        usePerNetworkProfiles = true,
                        cellularLimit = newLimit,
                    )
                }
                saveRules(updated)
            }

            is ProfilesEvent.OnEditProfile -> {
                if (current == null) return
                val limit = when (event.target) {
                    ProfileTargetNetwork.WIFI -> current.rules.wifiLimit
                    ProfileTargetNetwork.CELLULAR -> current.rules.cellularLimit
                }
                draft.value = Draft(
                    editingTarget = event.target,
                    dlInput = formatVal(limit.downloadBytesPerSec, current.preferredUnit),
                    ulInput = formatVal(limit.uploadBytesPerSec, current.preferredUnit),
                )
            }

            ProfilesEvent.OnDismissEditor -> draft.value = Draft()
            is ProfilesEvent.OnDlChanged -> draft.update { it.copy(dlInput = event.value, inputError = false) }
            is ProfilesEvent.OnUlChanged -> draft.update { it.copy(ulInput = event.value, inputError = false) }
            ProfilesEvent.OnApplyProfile -> applyProfile(current)
            ProfilesEvent.OnDismissSaveError -> draft.update { it.copy(saveError = false) }
            is ProfilesEvent.OnSelectDailyBudget -> {
                viewModelScope.launch {
                    runCatching {
                        when (event.target) {
                            ProfileTargetNetwork.WIFI ->
                                preferencesRepository.setDailyWifiBudgetMb(event.budgetMb)
                            ProfileTargetNetwork.CELLULAR ->
                                preferencesRepository.setDailyCellularBudgetMb(event.budgetMb)
                        }
                    }.onFailure { draft.update { it.copy(saveError = true) } }
                }
            }
        }
    }

    private fun applyProfile(current: ProfilesUiState.Content?) {
        if (current == null) return
        val target = draft.value.editingTarget ?: return
        val dlVal = draft.value.dlInput.trim().replace(',', '.').toDoubleOrNull()
        val ulVal = draft.value.ulInput.trim().replace(',', '.').toDoubleOrNull()
        if (dlVal == null || dlVal < 0.0 || ulVal == null || ulVal < 0.0) {
            draft.update { it.copy(inputError = true) }
            return
        }

        val unit = current.preferredUnit
        val newLimit = SpeedLimitConfig(
            downloadBytesPerSec = unit.toBytesPerSec(dlVal),
            uploadBytesPerSec = unit.toBytesPerSec(ulVal),
            presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
        )
        val updated = when (target) {
            ProfileTargetNetwork.WIFI -> current.rules.copy(
                usePerNetworkProfiles = true,
                wifiLimit = newLimit,
            )
            ProfileTargetNetwork.CELLULAR -> current.rules.copy(
                usePerNetworkProfiles = true,
                cellularLimit = newLimit,
            )
        }
        draft.value = Draft()
        saveRules(updated)
    }

    private fun saveRules(rules: NetworkProfileRules) {
        viewModelScope.launch {
            runCatching { preferencesRepository.updateNetworkProfiles(rules) }
                .onFailure { draft.update { it.copy(saveError = true) } }
        }
    }

    private fun formatVal(bytesPerSec: Long, unit: SpeedUnit): String {
        if (bytesPerSec <= 0L || bytesPerSec == SpeedUnit.BLOCKED) return "0"
        val v = unit.fromBytesPerSec(bytesPerSec)
        return if (v % 1.0 == 0.0) {
            String.format(Locale.US, "%.0f", v)
        } else {
            String.format(Locale.US, "%.1f", v)
        }
    }

    class Factory(
        private val preferencesRepository: SpeedPreferencesRepository,
        private val dailyUsageStore: DailyUsageStore? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfilesViewModel(
                preferencesRepository = preferencesRepository,
                dailyUsageStore = dailyUsageStore,
            ) as T
        }
    }
}
