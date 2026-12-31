package com.shehabgo.speedinternet.feature.profiles

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.shehabgo.speedinternet.core.data.DailyUsageAnalyzer
import com.shehabgo.speedinternet.core.data.DailyUsageHistory
import com.shehabgo.speedinternet.core.data.DailyUsageStore
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.data.WeeklyAppUsage
import com.shehabgo.speedinternet.core.model.AppCategorizer
import com.shehabgo.speedinternet.core.model.AppInfo
import com.shehabgo.speedinternet.core.model.AppRuleScope
import com.shehabgo.speedinternet.core.model.NetworkBudgetConfig
import com.shehabgo.speedinternet.core.model.NetworkProfileRules
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SmartModeTriggerSource
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.network.DataBudgetPolicy
import com.shehabgo.speedinternet.core.network.DataBudgetStatus
import com.shehabgo.speedinternet.core.network.SmartModePolicy
import com.shehabgo.speedinternet.core.network.SmartScenario
import com.shehabgo.speedinternet.core.network.SmartScenarioEngine
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import com.shehabgo.speedinternet.feature.smartmodes.SmartModeConfigUpdater
import com.shehabgo.speedinternet.ui.components.mbpsToBytesPerSec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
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
        val wifiBudgetConfig: NetworkBudgetConfig = NetworkBudgetConfig(),
        val wifiBudgetStatus: DataBudgetStatus = DataBudgetStatus(transport = NetworkTransport.WIFI),
        val wifiCycleTopApps: List<WeeklyAppUsage> = emptyList(),
        val dailyCellularBudgetMb: Int = 0,
        val cellularBudgetConfig: NetworkBudgetConfig = NetworkBudgetConfig(),
        val cellularBudgetStatus: DataBudgetStatus = DataBudgetStatus(transport = NetworkTransport.CELLULAR),
        val cellularCycleTopApps: List<WeeklyAppUsage> = emptyList(),
        val budgetEditorTarget: ProfileTargetNetwork? = null,
        val installedApps: List<AppInfo> = emptyList(),
        val activeModeId: String? = null,
        val activeScenario: SmartScenario? = null,
        val activeCustomModeName: String? = null,
        val activeModeScope: AppRuleScope = AppRuleScope.ALL,
        val activeModeTriggerSource: SmartModeTriggerSource = SmartModeTriggerSource.MANUAL,
        val availableModes: List<SmartModeProfile> = emptyList(),
        val isWifiLockedBySmartMode: Boolean = false,
        val isCellularLockedBySmartMode: Boolean = false,
    ) : ProfilesUiState {
        val isLockedBySmartMode: Boolean
            get() = isWifiLockedBySmartMode && isCellularLockedBySmartMode

        val hasAnyModeLock: Boolean
            get() = isWifiLockedBySmartMode || isCellularLockedBySmartMode
    }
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
    data class OnSelectAutoMode(
        val target: ProfileTargetNetwork,
        val modeId: String?,
    ) : ProfilesEvent
    data class OnSelectDailyBudget(
        val target: ProfileTargetNetwork,
        val budgetMb: Int,
    ) : ProfilesEvent
    data class OnOpenBudgetEditor(val target: ProfileTargetNetwork) : ProfilesEvent
    data object OnDismissBudgetEditor : ProfilesEvent
    data class OnSaveBudgetConfig(
        val target: ProfileTargetNetwork,
        val config: NetworkBudgetConfig,
    ) : ProfilesEvent
    data class OnResetBudgetCounter(val target: ProfileTargetNetwork) : ProfilesEvent
    data class OnAddBudgetBonusMb(
        val target: ProfileTargetNetwork,
        val bonusMb: Int,
    ) : ProfilesEvent
    data object OnRestoreAutoMode : ProfilesEvent
}

class ProfilesViewModel(
    private val preferencesRepository: SpeedPreferencesRepository,
    vpnStateHolder: VpnStateHolder = VpnStateHolder,
    private val dailyUsageStore: DailyUsageStore? = null,
    private val appsRepository: InstalledAppsRepository? = null,
) : ViewModel() {

    private data class Draft(
        val editingTarget: ProfileTargetNetwork? = null,
        val dlInput: String = "",
        val ulInput: String = "",
        val inputError: Boolean = false,
        val saveError: Boolean = false,
        val budgetEditorTarget: ProfileTargetNetwork? = null,
        val installedApps: List<AppInfo> = emptyList(),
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

        val wifiStatus = if (liveBudget.budgetBytes > 0L && liveBudget.transport == NetworkTransport.WIFI) {
            liveBudget
        } else {
            DataBudgetPolicy.evaluateConfig(
                config = prefs.wifiBudget,
                history = history,
                liveSessionBytes = 0L,
                currentBytesPerSec = 0L,
                transport = NetworkTransport.WIFI,
            )
        }
        val cellularStatus = if (liveBudget.budgetBytes > 0L && liveBudget.transport == NetworkTransport.CELLULAR) {
            liveBudget
        } else {
            DataBudgetPolicy.evaluateConfig(
                config = prefs.cellularBudget,
                history = history,
                liveSessionBytes = 0L,
                currentBytesPerSec = 0L,
                transport = NetworkTransport.CELLULAR,
            )
        }

        val wifiTop = if (d.budgetEditorTarget == ProfileTargetNetwork.WIFI) {
            DailyUsageAnalyzer.computeCycleTopApps(
                history = history,
                startDayKey = wifiStatus.cycleStartDayKey.ifEmpty { todayKey },
                todayKey = todayKey,
            ).take(3)
        } else {
            emptyList()
        }
        val cellTop = if (d.budgetEditorTarget == ProfileTargetNetwork.CELLULAR) {
            DailyUsageAnalyzer.computeCycleTopApps(
                history = history,
                startDayKey = cellularStatus.cycleStartDayKey.ifEmpty { todayKey },
                todayKey = todayKey,
            ).take(3)
        } else {
            emptyList()
        }

        val isWifiLocked = SmartModePolicy.isNetworkCardLocked(prefs, NetworkTransport.WIFI)
        val isCellularLocked = SmartModePolicy.isNetworkCardLocked(prefs, NetworkTransport.CELLULAR)
        val activeProfile = SmartModePolicy.activeModeProfile(prefs)
        val activeModeScope = activeProfile?.networkScope ?: AppRuleScope.ALL
        val editingTarget = d.editingTarget?.takeUnless { target ->
            (target == ProfileTargetNetwork.WIFI && isWifiLocked) ||
                (target == ProfileTargetNetwork.CELLULAR && isCellularLocked)
        }
        ProfilesUiState.Content(
            rules = prefs.networkProfiles,
            currentTransport = transport,
            preferredUnit = prefs.preferredUnit,
            editingTarget = editingTarget,
            dlInput = d.dlInput,
            ulInput = d.ulInput,
            inputError = d.inputError,
            saveError = d.saveError,
            dailyWifiBudgetMb = prefs.wifiBudget.budgetMb,
            wifiBudgetConfig = prefs.wifiBudget,
            wifiBudgetStatus = wifiStatus,
            wifiCycleTopApps = wifiTop,
            dailyCellularBudgetMb = prefs.cellularBudget.budgetMb,
            cellularBudgetConfig = prefs.cellularBudget,
            cellularBudgetStatus = cellularStatus,
            cellularCycleTopApps = cellTop,
            budgetEditorTarget = d.budgetEditorTarget,
            installedApps = d.installedApps,
            activeModeId = prefs.activeSmartModeId,
            activeScenario = prefs.activeSmartScenario,
            activeCustomModeName = activeProfile?.customName?.takeIf { activeProfile.isCustomMode },
            activeModeScope = activeModeScope,
            activeModeTriggerSource = prefs.activeModeTriggerSource,
            availableModes = prefs.smartModesConfig.allModes(),
            isWifiLockedBySmartMode = isWifiLocked,
            isCellularLockedBySmartMode = isCellularLocked,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ProfilesUiState.Loading,
    )

    fun onEvent(event: ProfilesEvent) {
        val current = uiState.value as? ProfilesUiState.Content
        when (event) {
            is ProfilesEvent.OnTogglePerNetwork -> {
                if (current == null) return
                val isAutoTriggered = current.activeModeTriggerSource == SmartModeTriggerSource.WIFI ||
                    current.activeModeTriggerSource == SmartModeTriggerSource.CELLULAR
                if (current.isLockedBySmartMode && !isAutoTriggered) return
                val updatedRules = current.rules.copy(usePerNetworkProfiles = event.enabled)
                viewModelScope.launch {
                    runCatching {
                        preferencesRepository.updateNetworkProfiles(updatedRules)
                        val prefs = preferencesRepository.preferencesFlow.first()
                        val activeIsAuto = prefs.activeModeTriggerSource == SmartModeTriggerSource.WIFI ||
                            prefs.activeModeTriggerSource == SmartModeTriggerSource.CELLULAR
                        if (!event.enabled && activeIsAuto && prefs.activeSmartModeId != null) {
                            preferencesRepository.restoreAutoPersonalMode()
                        } else if (event.enabled) {
                            val transport = current.currentTransport
                            val targetMode = prefs.resolveAutoModeForTransport(transport)
                            val canApply = prefs.activeSmartModeId == null || activeIsAuto
                            if (targetMode != null && canApply &&
                                (transport == NetworkTransport.WIFI || transport == NetworkTransport.CELLULAR)
                            ) {
                                val apps = appsRepository?.loadLaunchableApps()?.getOrNull().orEmpty()
                                val plan = SmartScenarioEngine.buildPlan(
                                    profile = targetMode,
                                    installedApps = apps,
                                    categorize = AppCategorizer::categorize,
                                )
                                val source = if (transport == NetworkTransport.WIFI) {
                                    SmartModeTriggerSource.WIFI
                                } else {
                                    SmartModeTriggerSource.CELLULAR
                                }
                                preferencesRepository.applySmartScenario(plan, source)
                            }
                        }
                    }.onFailure { draft.update { it.copy(saveError = true) } }
                }
            }

            is ProfilesEvent.OnSelectAutoMode -> {
                if (current == null) return
                val targetTransport = event.target.toTransport()
                val previousModeId = current.rules.autoModeIdFor(targetTransport)
                val updatedRules = when (event.target) {
                    ProfileTargetNetwork.WIFI -> current.rules.copy(
                        usePerNetworkProfiles = true,
                        wifiAutoModeId = event.modeId,
                    )
                    ProfileTargetNetwork.CELLULAR -> current.rules.copy(
                        usePerNetworkProfiles = true,
                        cellularAutoModeId = event.modeId,
                    )
                }
                viewModelScope.launch {
                    runCatching {
                        val prefs = preferencesRepository.preferencesFlow.first()
                        var compatibleMode: SmartModeProfile? = null
                        if (event.modeId != null) {
                            val found = prefs.smartModesConfig.findById(event.modeId)
                            if (found != null) {
                                val compatible = SmartModeConfigUpdater.ensureCompatibleScope(found, targetTransport)
                                if (compatible != found) {
                                    preferencesRepository.saveSmartModesConfig(
                                        SmartModeConfigUpdater.upsertMode(prefs.smartModesConfig, compatible),
                                    )
                                }
                                compatibleMode = compatible
                            }
                        }
                        preferencesRepository.updateNetworkProfiles(updatedRules)

                        if (targetTransport == current.currentTransport) {
                            val source = if (event.target == ProfileTargetNetwork.WIFI) {
                                SmartModeTriggerSource.WIFI
                            } else {
                                SmartModeTriggerSource.CELLULAR
                            }
                            if (compatibleMode != null) {
                                val apps = appsRepository?.loadLaunchableApps()?.getOrNull().orEmpty()
                                val plan = SmartScenarioEngine.buildPlan(
                                    profile = compatibleMode,
                                    installedApps = apps,
                                    categorize = AppCategorizer::categorize,
                                )
                                preferencesRepository.applySmartScenario(plan, source)
                            } else if (prefs.activeSmartModeId != null &&
                                (prefs.activeModeTriggerSource == SmartModeTriggerSource.WIFI ||
                                    prefs.activeModeTriggerSource == SmartModeTriggerSource.CELLULAR ||
                                    prefs.activeSmartModeId == previousModeId)
                            ) {
                                preferencesRepository.restoreAutoPersonalMode()
                            }
                        }
                    }.onFailure { draft.update { it.copy(saveError = true) } }
                }
            }

            is ProfilesEvent.OnSelectSpeedMbps -> {
                if (current == null || isTargetLocked(current, event.target)) return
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
                    ProfileTargetNetwork.WIFI -> current.rules.copy(usePerNetworkProfiles = true, wifiLimit = newLimit)
                    ProfileTargetNetwork.CELLULAR -> current.rules.copy(usePerNetworkProfiles = true, cellularLimit = newLimit)
                }
                saveRules(updated)
            }

            is ProfilesEvent.OnEditProfile -> {
                if (current == null || isTargetLocked(current, event.target)) return
                val limit = when (event.target) {
                    ProfileTargetNetwork.WIFI -> current.rules.wifiLimit
                    ProfileTargetNetwork.CELLULAR -> current.rules.cellularLimit
                }
                draft.value = draft.value.copy(
                    editingTarget = event.target,
                    dlInput = formatVal(limit.downloadBytesPerSec, current.preferredUnit),
                    ulInput = formatVal(limit.uploadBytesPerSec, current.preferredUnit),
                    inputError = false,
                )
            }

            ProfilesEvent.OnDismissEditor -> draft.update { it.copy(editingTarget = null, inputError = false) }
            is ProfilesEvent.OnDlChanged -> draft.update { it.copy(dlInput = event.value, inputError = false) }
            is ProfilesEvent.OnUlChanged -> draft.update { it.copy(ulInput = event.value, inputError = false) }
            ProfilesEvent.OnApplyProfile -> {
                val target = current?.editingTarget
                if (current != null && target != null && !isTargetLocked(current, target)) {
                    applyProfile(current)
                }
            }
            ProfilesEvent.OnDismissSaveError -> draft.update { it.copy(saveError = false) }

            is ProfilesEvent.OnSelectDailyBudget -> {
                viewModelScope.launch {
                    runCatching {
                        when (event.target) {
                            ProfileTargetNetwork.WIFI -> preferencesRepository.setDailyWifiBudgetMb(event.budgetMb)
                            ProfileTargetNetwork.CELLULAR -> preferencesRepository.setDailyCellularBudgetMb(event.budgetMb)
                        }
                    }.onFailure { draft.update { it.copy(saveError = true) } }
                }
            }

            is ProfilesEvent.OnOpenBudgetEditor -> {
                draft.update { it.copy(budgetEditorTarget = event.target) }
                if (draft.value.installedApps.isEmpty() && appsRepository != null) {
                    viewModelScope.launch {
                        appsRepository.loadLaunchableApps().onSuccess { apps ->
                            draft.update { it.copy(installedApps = apps) }
                        }
                    }
                }
            }

            ProfilesEvent.OnDismissBudgetEditor -> draft.update { it.copy(budgetEditorTarget = null) }

            is ProfilesEvent.OnSaveBudgetConfig -> {
                val transport = event.target.toTransport()
                viewModelScope.launch {
                    runCatching {
                        preferencesRepository.saveNetworkBudgetConfig(transport, event.config)
                        draft.update { it.copy(budgetEditorTarget = null) }
                    }.onFailure { draft.update { it.copy(saveError = true) } }
                }
            }

            is ProfilesEvent.OnResetBudgetCounter -> {
                val transport = event.target.toTransport()
                viewModelScope.launch {
                    runCatching {
                        val prefs = preferencesRepository.preferencesFlow.first()
                        val config = prefs.budgetConfigFor(transport)
                        val history = dailyUsageStore?.historyFlow?.first() ?: DailyUsageHistory()
                        val window = DataBudgetPolicy.computeCycleWindow(
                            cycle = config.cycle,
                            resetDayOfMonth = config.resetDayOfMonth,
                            resetDayOfWeek = config.resetDayOfWeek,
                        )
                        val bytesByDay = when (transport) {
                            NetworkTransport.WIFI -> history.wifiBytesByDay
                            NetworkTransport.CELLULAR -> history.cellularBytesByDay
                            else -> emptyMap()
                        }
                        val persistedSum = DailyUsageAnalyzer.sumBytesInCycle(
                            bytesByDay = bytesByDay,
                            startDayKey = window.startDayKey,
                            todayKey = window.todayKey,
                        )
                        preferencesRepository.resetNetworkBudgetCounter(
                            transport = transport,
                            dayKey = window.todayKey,
                            subtractBytes = persistedSum,
                        )
                    }.onFailure { draft.update { it.copy(saveError = true) } }
                }
            }

            is ProfilesEvent.OnAddBudgetBonusMb -> {
                val transport = event.target.toTransport()
                viewModelScope.launch {
                    runCatching {
                        val prefs = preferencesRepository.preferencesFlow.first()
                        val config = prefs.budgetConfigFor(transport)
                        val window = DataBudgetPolicy.computeCycleWindow(
                            cycle = config.cycle,
                            resetDayOfMonth = config.resetDayOfMonth,
                            resetDayOfWeek = config.resetDayOfWeek,
                        )
                        preferencesRepository.addNetworkBudgetBonusMb(transport, event.bonusMb, window.cycleKey)
                    }.onFailure { draft.update { it.copy(saveError = true) } }
                }
            }

            ProfilesEvent.OnRestoreAutoMode -> {
                viewModelScope.launch {
                    runCatching { preferencesRepository.restoreAutoPersonalMode() }
                        .onFailure { draft.update { it.copy(saveError = true) } }
                }
            }
        }
    }

    private fun isTargetLocked(current: ProfilesUiState.Content, target: ProfileTargetNetwork): Boolean = when (target) {
        ProfileTargetNetwork.WIFI -> current.isWifiLockedBySmartMode
        ProfileTargetNetwork.CELLULAR -> current.isCellularLockedBySmartMode
    }

    private fun ProfileTargetNetwork.toTransport(): NetworkTransport = when (this) {
        ProfileTargetNetwork.WIFI -> NetworkTransport.WIFI
        ProfileTargetNetwork.CELLULAR -> NetworkTransport.CELLULAR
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
            ProfileTargetNetwork.WIFI -> current.rules.copy(usePerNetworkProfiles = true, wifiLimit = newLimit)
            ProfileTargetNetwork.CELLULAR -> current.rules.copy(usePerNetworkProfiles = true, cellularLimit = newLimit)
        }
        draft.update { it.copy(editingTarget = null, inputError = false) }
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
        private val appsRepository: InstalledAppsRepository? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfilesViewModel(
                preferencesRepository = preferencesRepository,
                dailyUsageStore = dailyUsageStore,
                appsRepository = appsRepository,
            ) as T
        }
    }
}
