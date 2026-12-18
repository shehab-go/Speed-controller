package com.shehabgo.speedinternet.feature.settings

import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.model.AppLanguage
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.ThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
sealed interface SettingsUiState {
    data object Loading : SettingsUiState

    @Immutable
    data class Content(
        val appLanguage: AppLanguage,
        val themeMode: ThemeMode,
        val preferredUnit: SpeedUnit,
        val blockQuicUdp443: Boolean,
        val markVpnAsMetered: Boolean,
        val showStandbyNotification: Boolean = false,
        val meteredOptionSupported: Boolean,
        val isDisclosureSheetOpen: Boolean,
        val isResetConfirmOpen: Boolean,
        val saveError: Boolean,
        val calibrationSuccessMessageRes: Int? = null,
    ) : SettingsUiState
}

sealed interface SettingsEvent {
    data class OnSelectLanguage(val language: AppLanguage) : SettingsEvent
    data class OnSelectTheme(val themeMode: ThemeMode) : SettingsEvent
    data class OnSelectUnit(val unit: SpeedUnit) : SettingsEvent
    data class OnToggleBlockQuic(val enabled: Boolean) : SettingsEvent
    data class OnToggleMetered(val enabled: Boolean) : SettingsEvent
    data class OnToggleStandbyNotification(val enabled: Boolean) : SettingsEvent
    data object OnOpenDisclosure : SettingsEvent
    data object OnDismissDisclosure : SettingsEvent
    data object OnOpenResetConfirm : SettingsEvent
    data object OnDismissResetConfirm : SettingsEvent
    data object OnConfirmResetDefaults : SettingsEvent
    data object OnDismissError : SettingsEvent
    data object OnAutoCalibrateSpeed : SettingsEvent
    data object OnDismissCalibrationMessage : SettingsEvent
}

sealed interface SettingsEffect {
    data object ShowSettingsReset : SettingsEffect
}

class SettingsViewModel(
    private val preferencesRepository: SpeedPreferencesRepository,
) : ViewModel() {

    private val isDisclosureOpen = MutableStateFlow(false)
    private val isResetConfirmOpen = MutableStateFlow(false)
    private val saveError = MutableStateFlow(false)
    private val calibrationMessageRes = MutableStateFlow<Int?>(null)
    private val meteredSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    private val _effects = MutableSharedFlow<SettingsEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<SettingsEffect> = _effects.asSharedFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferencesFlow,
        isDisclosureOpen,
        isResetConfirmOpen,
        saveError,
        calibrationMessageRes,
    ) { prefs, disclosureOpen, resetOpen, error, calMsgRes ->
        SettingsUiState.Content(
            appLanguage = prefs.appLanguage,
            themeMode = prefs.themeMode,
            preferredUnit = prefs.preferredUnit,
            blockQuicUdp443 = prefs.blockQuicUdp443,
            markVpnAsMetered = prefs.markVpnAsMetered,
            showStandbyNotification = prefs.showStandbyNotification,
            meteredOptionSupported = meteredSupported,
            isDisclosureSheetOpen = disclosureOpen,
            isResetConfirmOpen = resetOpen,
            saveError = error,
            calibrationSuccessMessageRes = calMsgRes,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState.Loading,
    )

    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.OnSelectLanguage -> persist { preferencesRepository.setAppLanguage(event.language) }
            is SettingsEvent.OnSelectTheme -> persist { preferencesRepository.setThemeMode(event.themeMode) }
            is SettingsEvent.OnSelectUnit -> persist { preferencesRepository.setPreferredUnit(event.unit) }
            is SettingsEvent.OnToggleBlockQuic -> persist { preferencesRepository.setBlockQuicUdp443(event.enabled) }
            is SettingsEvent.OnToggleMetered -> persist { preferencesRepository.setMarkVpnAsMetered(event.enabled) }
            is SettingsEvent.OnToggleStandbyNotification -> persist {
                preferencesRepository.setShowStandbyNotification(event.enabled)
            }
            SettingsEvent.OnOpenDisclosure -> isDisclosureOpen.value = true
            SettingsEvent.OnDismissDisclosure -> isDisclosureOpen.value = false
            SettingsEvent.OnOpenResetConfirm -> isResetConfirmOpen.value = true
            SettingsEvent.OnDismissResetConfirm -> isResetConfirmOpen.value = false
            SettingsEvent.OnConfirmResetDefaults -> resetDefaults()
            SettingsEvent.OnDismissError -> saveError.value = false
            SettingsEvent.OnAutoCalibrateSpeed -> calibrateAndOptimize()
            SettingsEvent.OnDismissCalibrationMessage -> calibrationMessageRes.value = null
        }
    }

    private fun calibrateAndOptimize() {
        viewModelScope.launch {
            runCatching {
                preferencesRepository.updateActiveLimit(
                    SpeedLimitConfig(
                        downloadBytesPerSec = 500_000L,
                        uploadBytesPerSec = 250_000L,
                        presetId = "data_saver",
                    ),
                )
                preferencesRepository.setBlockQuicUdp443(true)
                preferencesRepository.setPreferredUnit(SpeedUnit.MBPS)
                calibrationMessageRes.value = R.string.settings_calibration_success
            }.onFailure {
                saveError.value = true
            }
        }
    }

    private fun resetDefaults() {
        isResetConfirmOpen.value = false
        viewModelScope.launch {
            runCatching {
                preferencesRepository.resetAllSettingsToDefaults()
                _effects.emit(SettingsEffect.ShowSettingsReset)
            }.onFailure {
                saveError.value = true
            }
        }
    }

    private fun persist(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onFailure { saveError.value = true }
        }
    }

    class Factory(
        private val preferencesRepository: SpeedPreferencesRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(preferencesRepository) as T
        }
    }
}
