package com.shehabgo.speedinternet.feature.smartmodes

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.model.AppCategorizer
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppInfo
import com.shehabgo.speedinternet.core.model.AppRuleScope
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.SmartModeIcon
import com.shehabgo.speedinternet.core.model.SmartModeNetworkTrigger
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SmartModesConfig
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.network.SmartModeScheduleManager
import com.shehabgo.speedinternet.core.network.SmartScenario
import com.shehabgo.speedinternet.core.network.SmartScenarioEngine
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SmartModeSheetScreen {
    HUB,
    EDITOR,
}

enum class SmartModeEditorTab {
    SPEED_RULES,
    APPS,
    AUTOMATION,
}

@Immutable
data class SmartModeAppRow(
    val packageName: String,
    val displayName: String,
    val category: AppCategory,
    val isSelected: Boolean,
    val effectiveLimit: LimitPair?,
)

@Immutable
data class SmartModeEditorUiState(
    val isOpen: Boolean = false,
    val screen: SmartModeSheetScreen = SmartModeSheetScreen.HUB,
    val openedDirectlyToEditor: Boolean = false,
    val isCreatingNew: Boolean = false,
    val activeModeId: String? = null,
    val modes: List<SmartModeProfile> = emptyList(),
    val modeAppCounts: Map<String, Int> = emptyMap(),
    val wifiAutoModeId: String? = null,
    val cellularAutoModeId: String? = null,
    val editingDraft: SmartModeProfile? = null,
    val hasUnsavedChanges: Boolean = false,
    val activeTab: SmartModeEditorTab = SmartModeEditorTab.SPEED_RULES,
    val isLoadingApps: Boolean = false,
    val loadError: Boolean = false,
    val searchQuery: String = "",
    val selectedCategory: AppCategory? = null,
    val showSelectedOnly: Boolean = false,
    val filteredApps: List<SmartModeAppRow> = emptyList(),
    val selectedAppsCount: Int = 0,
    val editingAppPackage: String? = null,
    val pendingDeleteModeId: String? = null,
    val customModesCount: Int = 0,
    val isSaving: Boolean = false,
) {
    val canCreateMore: Boolean
        get() = customModesCount < SmartModeProfile.MAX_CUSTOM_MODES

    val canSaveCurrent: Boolean
        get() = !isSaving && editingDraft != null &&
            (!editingDraft.isCustomMode || editingDraft.customName.trim().isNotEmpty())

    val editingAppRow: SmartModeAppRow?
        get() = editingAppPackage?.let { pkg -> filteredApps.firstOrNull { it.packageName == pkg } }
}

sealed interface SmartModeEditorEvent {
    data class Open(
        val initialModeId: String? = null,
        val openCreateNew: Boolean = false,
    ) : SmartModeEditorEvent
    data object Dismiss : SmartModeEditorEvent
    data class StartEditMode(val modeId: String) : SmartModeEditorEvent
    data object StartCreateMode : SmartModeEditorEvent
    data object CancelEditor : SmartModeEditorEvent
    data object SaveCurrentMode : SmartModeEditorEvent
    data class SelectTab(val tab: SmartModeEditorTab) : SmartModeEditorEvent
    data class UpdateCustomName(val name: String) : SmartModeEditorEvent
    data class UpdateIcon(val icon: SmartModeIcon) : SmartModeEditorEvent
    data class UpdateGlobalLimit(val limit: SpeedLimitConfig) : SmartModeEditorEvent
    data class UpdateDefaultAppLimit(val limit: LimitPair) : SmartModeEditorEvent
    data class UpdateNetworkScope(val scope: AppRuleScope) : SmartModeEditorEvent
    data class ToggleVideoSaver(val enabled: Boolean) : SmartModeEditorEvent
    data class ToggleSchedule(val enabled: Boolean) : SmartModeEditorEvent
    data class UpdateScheduleStart(val minuteOfDay: Int) : SmartModeEditorEvent
    data class UpdateScheduleEnd(val minuteOfDay: Int) : SmartModeEditorEvent
    data class ToggleLockManualControls(val enabled: Boolean) : SmartModeEditorEvent
    data class SearchChanged(val query: String) : SmartModeEditorEvent
    data class SelectCategoryFilter(val category: AppCategory?, val selectedOnly: Boolean) : SmartModeEditorEvent
    data class ToggleApp(val packageName: String) : SmartModeEditorEvent
    data object SelectAllVisibleApps : SmartModeEditorEvent
    data object ClearAllApps : SmartModeEditorEvent
    data class OpenAppSpeedPicker(val packageName: String) : SmartModeEditorEvent
    data object DismissAppSpeedPicker : SmartModeEditorEvent
    data class SetSingleAppSpeed(val packageName: String, val limit: LimitPair?) : SmartModeEditorEvent
    data object CaptureCurrentSetup : SmartModeEditorEvent
    data class ResetBuiltInMode(val scenario: SmartScenario) : SmartModeEditorEvent
    data class RequestDeleteCustomMode(val modeId: String) : SmartModeEditorEvent
    data object CancelDeleteCustomMode : SmartModeEditorEvent
    data object ConfirmDeleteCustomMode : SmartModeEditorEvent
    data object RetryLoadApps : SmartModeEditorEvent
}

sealed interface SmartModeEditorEffect {
    data object Saved : SmartModeEditorEffect
    data object ResetToAuto : SmartModeEditorEffect
    data object Deleted : SmartModeEditorEffect
    data object CapturedCurrentSetup : SmartModeEditorEffect
    data object Error : SmartModeEditorEffect
}

/**
 * Pure atomic updater for [SmartModesConfig].
 * Ensures at most one mode claims a given network auto-trigger and updates
 * built-in overrides or custom modes cleanly in place.
 */
internal object SmartModeConfigUpdater {
    fun upsertMode(baseConfig: SmartModesConfig, draft: SmartModeProfile): SmartModesConfig {
        val cleaned = if (draft.isCustomMode) {
            draft.copy(customName = draft.customName.trim().take(28))
        } else {
            draft
        }

        val builtInMap = LinkedHashMap<SmartScenario, SmartModeProfile>(baseConfig.builtInOverrides)
        val customList = baseConfig.customModes.toMutableList()

        // Ensure at most one mode claims a given automatic network trigger
        if (cleaned.networkTrigger != SmartModeNetworkTrigger.NONE) {
            for (scenario in SmartScenario.entries) {
                if (scenario != cleaned.builtInScenario) {
                    val existing = builtInMap[scenario]
                    if (existing != null && existing.networkTrigger == cleaned.networkTrigger) {
                        builtInMap[scenario] = existing.copy(
                            networkTrigger = SmartModeNetworkTrigger.NONE,
                            isCustomized = true,
                        )
                    }
                }
            }
            for (i in customList.indices) {
                val existing = customList[i]
                if (existing.id != cleaned.id && existing.networkTrigger == cleaned.networkTrigger) {
                    customList[i] = existing.copy(
                        networkTrigger = SmartModeNetworkTrigger.NONE,
                        isCustomized = true,
                    )
                }
            }
        }

        val scenario = cleaned.builtInScenario
        if (scenario != null) {
            if (cleaned.isCustomized) {
                builtInMap[scenario] = cleaned
            } else {
                builtInMap.remove(scenario)
            }
        } else {
            val existingIndex = customList.indexOfFirst { it.id == cleaned.id }
            if (existingIndex >= 0) {
                customList[existingIndex] = cleaned
            } else if (customList.size < SmartModeProfile.MAX_CUSTOM_MODES) {
                customList.add(cleaned)
            }
        }

        return SmartModesConfig(
            builtInOverrides = builtInMap,
            customModes = customList.take(SmartModeProfile.MAX_CUSTOM_MODES),
        )
    }

    /**
     * Ensures a Smart Mode assigned to [transport] is not restricted solely
     * to the opposite network transport, expanding to [AppRuleScope.ALL] if needed.
     */
    fun ensureCompatibleScope(profile: SmartModeProfile, transport: NetworkTransport): SmartModeProfile {
        val incompatible = (transport == NetworkTransport.WIFI && profile.networkScope == AppRuleScope.CELLULAR) ||
            (transport == NetworkTransport.CELLULAR && profile.networkScope == AppRuleScope.WIFI)
        return if (incompatible) {
            profile.copy(networkScope = AppRuleScope.ALL, isCustomized = true)
        } else {
            profile
        }
    }
}

class SmartModeEditorViewModel(
    private val appContext: Context,
    private val preferencesRepository: SpeedPreferencesRepository,
    private val appsRepository: InstalledAppsRepository,
) : ViewModel() {

    private var installedApps: List<AppInfo> = emptyList()
    private var baseConfig: SmartModesConfig = SmartModesConfig()
    private var originalDraft: SmartModeProfile? = null
    private var currentDraft: SmartModeProfile? = null

    private val _uiState = MutableStateFlow(SmartModeEditorUiState())
    val uiState: StateFlow<SmartModeEditorUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<SmartModeEditorEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<SmartModeEditorEffect> = _effects.asSharedFlow()

    fun onEvent(event: SmartModeEditorEvent) {
        when (event) {
            is SmartModeEditorEvent.Open -> open(event.initialModeId, event.openCreateNew)
            SmartModeEditorEvent.Dismiss -> closeSheet()
            is SmartModeEditorEvent.StartEditMode -> startEditMode(event.modeId)
            SmartModeEditorEvent.StartCreateMode -> startCreateMode()
            SmartModeEditorEvent.CancelEditor -> cancelEditor()
            SmartModeEditorEvent.SaveCurrentMode -> saveCurrentMode()
            is SmartModeEditorEvent.SelectTab -> _uiState.update {
                it.copy(activeTab = event.tab, editingAppPackage = null)
            }
            is SmartModeEditorEvent.UpdateCustomName -> mutateDraft {
                it.copy(customName = event.name.take(28), isCustomized = true)
            }
            is SmartModeEditorEvent.UpdateIcon -> mutateDraft {
                it.copy(icon = event.icon, isCustomized = true)
            }
            is SmartModeEditorEvent.UpdateGlobalLimit -> mutateDraft {
                it.copy(globalLimit = event.limit, isCustomized = true)
            }
            is SmartModeEditorEvent.UpdateDefaultAppLimit -> mutateDraft {
                it.copy(defaultAppLimit = event.limit, isCustomized = true)
            }
            is SmartModeEditorEvent.UpdateNetworkScope -> mutateDraft {
                it.copy(networkScope = event.scope, isCustomized = true)
            }
            is SmartModeEditorEvent.ToggleVideoSaver -> mutateDraft {
                it.copy(enableVideoSaver = event.enabled, isCustomized = true)
            }
            is SmartModeEditorEvent.ToggleSchedule -> mutateDraft {
                it.copy(scheduleEnabled = event.enabled, isCustomized = true)
            }
            is SmartModeEditorEvent.UpdateScheduleStart -> mutateDraft {
                it.copy(scheduleStartMinute = event.minuteOfDay.coerceIn(0, 1439), isCustomized = true)
            }
            is SmartModeEditorEvent.UpdateScheduleEnd -> mutateDraft {
                it.copy(scheduleEndMinute = event.minuteOfDay.coerceIn(0, 1439), isCustomized = true)
            }
            is SmartModeEditorEvent.ToggleLockManualControls -> mutateDraft {
                it.copy(lockManualControls = event.enabled, isCustomized = true)
            }
            is SmartModeEditorEvent.SearchChanged -> {
                _uiState.update { it.copy(searchQuery = event.query) }
                emitSnapshot()
            }
            is SmartModeEditorEvent.SelectCategoryFilter -> {
                _uiState.update {
                    it.copy(selectedCategory = event.category, showSelectedOnly = event.selectedOnly)
                }
                emitSnapshot()
            }
            is SmartModeEditorEvent.ToggleApp -> toggleApp(event.packageName)
            SmartModeEditorEvent.SelectAllVisibleApps -> selectAllVisibleApps()
            SmartModeEditorEvent.ClearAllApps -> clearAllApps()
            is SmartModeEditorEvent.OpenAppSpeedPicker -> _uiState.update {
                it.copy(editingAppPackage = event.packageName)
            }
            SmartModeEditorEvent.DismissAppSpeedPicker -> _uiState.update {
                it.copy(editingAppPackage = null)
            }
            is SmartModeEditorEvent.SetSingleAppSpeed -> setSingleAppSpeed(event.packageName, event.limit)
            SmartModeEditorEvent.CaptureCurrentSetup -> captureCurrentSetup()
            is SmartModeEditorEvent.ResetBuiltInMode -> resetBuiltInMode(event.scenario)
            is SmartModeEditorEvent.RequestDeleteCustomMode -> _uiState.update {
                it.copy(pendingDeleteModeId = event.modeId)
            }
            SmartModeEditorEvent.CancelDeleteCustomMode -> _uiState.update {
                it.copy(pendingDeleteModeId = null)
            }
            SmartModeEditorEvent.ConfirmDeleteCustomMode -> confirmDeleteCustomMode()
            SmartModeEditorEvent.RetryLoadApps -> loadApps()
        }
    }

    private fun closeSheet() {
        originalDraft = null
        currentDraft = null
        _uiState.update {
            it.copy(
                isOpen = false,
                screen = SmartModeSheetScreen.HUB,
                openedDirectlyToEditor = false,
                isCreatingNew = false,
                editingDraft = null,
                hasUnsavedChanges = false,
                searchQuery = "",
                selectedCategory = null,
                showSelectedOnly = false,
                editingAppPackage = null,
                pendingDeleteModeId = null,
                isSaving = false,
            )
        }
    }

    private fun open(initialModeId: String?, openCreateNew: Boolean) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            baseConfig = prefs.smartModesConfig
            val wifiAutoId = if (prefs.networkProfiles.usePerNetworkProfiles) prefs.networkProfiles.wifiAutoModeId else null
            val cellAutoId = if (prefs.networkProfiles.usePerNetworkProfiles) prefs.networkProfiles.cellularAutoModeId else null
            val targetMode = initialModeId?.let { baseConfig.findById(it) }

            when {
                openCreateNew && baseConfig.customModes.size < SmartModeProfile.MAX_CUSTOM_MODES -> {
                    val fresh = createBlankCustomDraft()
                    originalDraft = null
                    currentDraft = fresh
                    _uiState.update {
                        it.copy(
                            isOpen = true,
                            screen = SmartModeSheetScreen.EDITOR,
                            openedDirectlyToEditor = true,
                            isCreatingNew = true,
                            activeModeId = prefs.activeSmartModeId,
                            wifiAutoModeId = wifiAutoId,
                            cellularAutoModeId = cellAutoId,
                            activeTab = SmartModeEditorTab.SPEED_RULES,
                            searchQuery = "",
                            selectedCategory = null,
                            showSelectedOnly = false,
                            editingAppPackage = null,
                            pendingDeleteModeId = null,
                            isSaving = false,
                        )
                    }
                }

                targetMode != null -> {
                    originalDraft = targetMode
                    currentDraft = targetMode
                    _uiState.update {
                        it.copy(
                            isOpen = true,
                            screen = SmartModeSheetScreen.EDITOR,
                            openedDirectlyToEditor = true,
                            isCreatingNew = false,
                            activeModeId = prefs.activeSmartModeId,
                            wifiAutoModeId = wifiAutoId,
                            cellularAutoModeId = cellAutoId,
                            activeTab = SmartModeEditorTab.SPEED_RULES,
                            searchQuery = "",
                            selectedCategory = null,
                            showSelectedOnly = false,
                            editingAppPackage = null,
                            pendingDeleteModeId = null,
                            isSaving = false,
                        )
                    }
                }

                else -> {
                    originalDraft = null
                    currentDraft = null
                    _uiState.update {
                        it.copy(
                            isOpen = true,
                            screen = SmartModeSheetScreen.HUB,
                            openedDirectlyToEditor = false,
                            isCreatingNew = false,
                            activeModeId = prefs.activeSmartModeId,
                            wifiAutoModeId = wifiAutoId,
                            cellularAutoModeId = cellAutoId,
                            activeTab = SmartModeEditorTab.SPEED_RULES,
                            searchQuery = "",
                            selectedCategory = null,
                            showSelectedOnly = false,
                            editingAppPackage = null,
                            pendingDeleteModeId = null,
                            isSaving = false,
                        )
                    }
                }
            }
            emitSnapshot()

            if (installedApps.isEmpty()) {
                loadApps()
            }
        }
    }

    private fun startEditMode(modeId: String) {
        val target = baseConfig.findById(modeId) ?: return
        originalDraft = target
        currentDraft = target
        _uiState.update {
            it.copy(
                screen = SmartModeSheetScreen.EDITOR,
                isCreatingNew = false,
                activeTab = SmartModeEditorTab.SPEED_RULES,
                searchQuery = "",
                selectedCategory = null,
                showSelectedOnly = false,
                editingAppPackage = null,
                pendingDeleteModeId = null,
            )
        }
        emitSnapshot()
    }

    private fun startCreateMode() {
        if (baseConfig.customModes.size >= SmartModeProfile.MAX_CUSTOM_MODES) return
        val fresh = createBlankCustomDraft()
        originalDraft = null
        currentDraft = fresh
        _uiState.update {
            it.copy(
                screen = SmartModeSheetScreen.EDITOR,
                isCreatingNew = true,
                activeTab = SmartModeEditorTab.SPEED_RULES,
                searchQuery = "",
                selectedCategory = null,
                showSelectedOnly = false,
                editingAppPackage = null,
                pendingDeleteModeId = null,
            )
        }
        emitSnapshot()
    }

    private fun cancelEditor() {
        originalDraft = null
        currentDraft = null
        if (_uiState.value.openedDirectlyToEditor) {
            closeSheet()
        } else {
            _uiState.update {
                it.copy(
                    screen = SmartModeSheetScreen.HUB,
                    isCreatingNew = false,
                    editingDraft = null,
                    hasUnsavedChanges = false,
                    searchQuery = "",
                    selectedCategory = null,
                    showSelectedOnly = false,
                    editingAppPackage = null,
                    pendingDeleteModeId = null,
                )
            }
            emitSnapshot()
        }
    }

    private fun createBlankCustomDraft(): SmartModeProfile {
        val newId = "custom_${System.currentTimeMillis() % 1_000_000L}"
        return SmartModeProfile(
            id = newId,
            builtInScenario = null,
            customName = "",
            icon = SmartModeIcon.STAR,
            globalLimit = SpeedLimitConfig(
                downloadBytesPerSec = SmartScenarioEngine.BPS_2M_DL,
                uploadBytesPerSec = SmartScenarioEngine.BPS_2M_UL,
                presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
            ),
            defaultAppLimit = LimitPair(
                downloadBytesPerSec = SmartScenarioEngine.BPS_2M_DL,
                uploadBytesPerSec = SmartScenarioEngine.BPS_2M_UL,
            ),
            appOverrides = emptyMap(),
            useCustomApps = true,
            networkScope = AppRuleScope.ALL,
            enableVideoSaver = true,
            lockManualControls = true,
            isCustomized = true,
        )
    }

    private fun loadApps() {
        _uiState.update { it.copy(isLoadingApps = true, loadError = false) }
        viewModelScope.launch {
            appsRepository.loadLaunchableApps()
                .onSuccess { apps ->
                    installedApps = apps
                    _uiState.update { it.copy(isLoadingApps = false, loadError = false) }
                    emitSnapshot()
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingApps = false, loadError = true) }
                }
        }
    }

    private fun mutateDraft(transform: (SmartModeProfile) -> SmartModeProfile) {
        val draft = currentDraft ?: return
        currentDraft = transform(draft)
        emitSnapshot()
    }

    private fun resolvedAppOverridesFor(profile: SmartModeProfile): Map<String, LimitPair> {
        return if (profile.useCustomApps || profile.isCustomMode) {
            profile.appOverrides
        } else {
            val scenario = profile.builtInScenario ?: SmartScenario.DATA_SAVER
            SmartScenarioEngine.resolveDefaultAppLimits(scenario, installedApps, AppCategorizer::categorize)
        }
    }

    private fun toggleApp(packageName: String) {
        mutateDraft { profile ->
            val currentMap = resolvedAppOverridesFor(profile).toMutableMap()
            if (packageName in currentMap) {
                currentMap.remove(packageName)
            } else {
                currentMap[packageName] = profile.defaultAppLimit
            }
            profile.copy(
                appOverrides = currentMap,
                useCustomApps = true,
                isCustomized = true,
            )
        }
    }

    private fun selectAllVisibleApps() {
        val visiblePkgs = _uiState.value.filteredApps.map { it.packageName }
        if (visiblePkgs.isEmpty()) return
        mutateDraft { profile ->
            val currentMap = resolvedAppOverridesFor(profile).toMutableMap()
            for (pkg in visiblePkgs) {
                if (pkg !in currentMap) {
                    currentMap[pkg] = profile.defaultAppLimit
                }
            }
            profile.copy(
                appOverrides = currentMap,
                useCustomApps = true,
                isCustomized = true,
            )
        }
    }

    private fun clearAllApps() {
        mutateDraft { profile ->
            profile.copy(
                appOverrides = emptyMap(),
                useCustomApps = true,
                isCustomized = true,
            )
        }
    }

    private fun setSingleAppSpeed(packageName: String, limit: LimitPair?) {
        mutateDraft { profile ->
            val currentMap = resolvedAppOverridesFor(profile).toMutableMap()
            if (limit == null) {
                currentMap.remove(packageName)
            } else {
                currentMap[packageName] = limit
            }
            profile.copy(
                appOverrides = currentMap,
                useCustomApps = true,
                isCustomized = true,
            )
        }
        _uiState.update { it.copy(editingAppPackage = null) }
    }

    private fun captureCurrentSetup() {
        viewModelScope.launch {
            runCatching {
                val prefs = preferencesRepository.preferencesFlow.first()
                val transport = VpnStateHolder.physicalTransport.value
                val effectiveApps = prefs.effectivePerAppLimits(transport)
                val capturedGlobal = prefs.activeLimit.copy(presetId = SpeedLimitConfig.PRESET_CUSTOM_ID)
                mutateDraft { profile ->
                    profile.copy(
                        globalLimit = capturedGlobal,
                        appOverrides = LinkedHashMap(effectiveApps),
                        useCustomApps = true,
                        enableVideoSaver = prefs.blockQuicUdp443,
                        isCustomized = true,
                    )
                }
                _effects.emit(SmartModeEditorEffect.CapturedCurrentSetup)
            }.onFailure {
                _effects.emit(SmartModeEditorEffect.Error)
            }
        }
    }

    private fun resetBuiltInMode(scenario: SmartScenario) {
        currentDraft = SmartScenarioEngine.defaultProfileFor(scenario)
        emitSnapshot()
        viewModelScope.launch {
            _effects.emit(SmartModeEditorEffect.ResetToAuto)
        }
    }

    private fun confirmDeleteCustomMode() {
        val modeId = _uiState.value.pendingDeleteModeId ?: return
        viewModelScope.launch {
            runCatching {
                preferencesRepository.deleteCustomSmartMode(modeId)
                val refreshedPrefs = preferencesRepository.preferencesFlow.first()
                baseConfig = refreshedPrefs.smartModesConfig
                runCatching { SmartModeScheduleManager.syncSchedules(appContext, baseConfig) }

                originalDraft = null
                currentDraft = null
                _effects.emit(SmartModeEditorEffect.Deleted)

                if (_uiState.value.openedDirectlyToEditor) {
                    closeSheet()
                } else {
                    _uiState.update {
                        it.copy(
                            activeModeId = refreshedPrefs.activeSmartModeId,
                            wifiAutoModeId = if (refreshedPrefs.networkProfiles.usePerNetworkProfiles) {
                                refreshedPrefs.networkProfiles.wifiAutoModeId
                            } else {
                                null
                            },
                            cellularAutoModeId = if (refreshedPrefs.networkProfiles.usePerNetworkProfiles) {
                                refreshedPrefs.networkProfiles.cellularAutoModeId
                            } else {
                                null
                            },
                            screen = SmartModeSheetScreen.HUB,
                            isCreatingNew = false,
                            editingDraft = null,
                            hasUnsavedChanges = false,
                            pendingDeleteModeId = null,
                        )
                    }
                    emitSnapshot()
                }
            }.onFailure {
                _effects.emit(SmartModeEditorEffect.Error)
            }
        }
    }

    private fun saveCurrentMode() {
        val draft = currentDraft ?: return
        if (draft.isCustomMode && draft.customName.trim().isEmpty()) return

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            runCatching {
                val cleaned = if (draft.isCustomMode) {
                    draft.copy(customName = draft.customName.trim().take(28))
                } else {
                    draft
                }
                val updatedConfig = SmartModeConfigUpdater.upsertMode(baseConfig, cleaned)
                preferencesRepository.saveSmartModesConfig(updatedConfig)
                runCatching { SmartModeScheduleManager.syncSchedules(appContext, updatedConfig) }

                // Live re-apply immediately if the active mode was edited
                val prefs = preferencesRepository.preferencesFlow.first()
                if (prefs.activeSmartModeId == cleaned.id) {
                    val updatedActive = updatedConfig.findById(cleaned.id)
                    if (updatedActive != null) {
                        val apps = if (installedApps.isNotEmpty()) {
                            installedApps
                        } else {
                            appsRepository.loadLaunchableApps().getOrNull().orEmpty()
                        }
                        val plan = SmartScenarioEngine.buildPlan(
                            profile = updatedActive,
                            installedApps = apps,
                            categorize = AppCategorizer::categorize,
                        )
                        preferencesRepository.applySmartScenario(plan, prefs.activeModeTriggerSource)
                    }
                }

                baseConfig = updatedConfig
                originalDraft = null
                currentDraft = null
                _effects.emit(SmartModeEditorEffect.Saved)

                if (_uiState.value.openedDirectlyToEditor) {
                    closeSheet()
                } else {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            activeModeId = prefs.activeSmartModeId,
                            wifiAutoModeId = if (prefs.networkProfiles.usePerNetworkProfiles) {
                                prefs.networkProfiles.wifiAutoModeId
                            } else {
                                null
                            },
                            cellularAutoModeId = if (prefs.networkProfiles.usePerNetworkProfiles) {
                                prefs.networkProfiles.cellularAutoModeId
                            } else {
                                null
                            },
                            screen = SmartModeSheetScreen.HUB,
                            isCreatingNew = false,
                            editingDraft = null,
                            hasUnsavedChanges = false,
                            searchQuery = "",
                            selectedCategory = null,
                            showSelectedOnly = false,
                            editingAppPackage = null,
                            pendingDeleteModeId = null,
                        )
                    }
                    emitSnapshot()
                }
            }.onFailure {
                _uiState.update { it.copy(isSaving = false) }
                _effects.emit(SmartModeEditorEffect.Error)
            }
        }
    }

    private fun emitSnapshot() {
        val state = _uiState.value
        val allModes = baseConfig.allModes()
        val appCounts = HashMap<String, Int>(allModes.size)
        for (mode in allModes) {
            appCounts[mode.id] = resolvedAppOverridesFor(mode).size
        }

        val draft = currentDraft
        val effectiveMap = draft?.let { resolvedAppOverridesFor(it) } ?: emptyMap()
        val query = state.searchQuery.trim().lowercase()

        val rows = if (draft != null) {
            installedApps
                .asSequence()
                .map { app ->
                    val cat = AppCategorizer.categorize(app)
                    val limit = effectiveMap[app.packageName]
                    SmartModeAppRow(
                        packageName = app.packageName,
                        displayName = app.displayName,
                        category = cat,
                        isSelected = limit != null,
                        effectiveLimit = limit,
                    )
                }
                .filter { row ->
                    val matchesQuery = query.isEmpty() ||
                        row.displayName.lowercase().contains(query) ||
                        row.packageName.lowercase().contains(query)
                    val matchesCategory = when {
                        state.showSelectedOnly -> row.isSelected
                        state.selectedCategory != null -> row.category == state.selectedCategory
                        else -> true
                    }
                    matchesQuery && matchesCategory
                }
                .sortedWith(
                    compareByDescending<SmartModeAppRow> { it.isSelected }
                        .thenBy { it.displayName.lowercase() },
                )
                .toList()
        } else {
            emptyList()
        }

        val isDirty = draft != null && draft != originalDraft

        _uiState.update {
            it.copy(
                modes = allModes,
                modeAppCounts = appCounts,
                editingDraft = draft,
                hasUnsavedChanges = isDirty,
                filteredApps = rows,
                selectedAppsCount = effectiveMap.size,
                customModesCount = baseConfig.customModes.size,
            )
        }
    }

    class Factory(
        private val appContext: Context,
        private val preferencesRepository: SpeedPreferencesRepository,
        private val appsRepository: InstalledAppsRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SmartModeEditorViewModel(
                appContext = appContext.applicationContext,
                preferencesRepository = preferencesRepository,
                appsRepository = appsRepository,
            ) as T
        }
    }
}
