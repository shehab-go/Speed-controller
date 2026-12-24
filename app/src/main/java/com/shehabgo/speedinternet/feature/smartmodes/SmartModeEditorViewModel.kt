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
    val selectedModeId: String = SmartScenario.DATA_SAVER.name,
    val activeTab: SmartModeEditorTab = SmartModeEditorTab.SPEED_RULES,
    val modes: List<SmartModeProfile> = emptyList(),
    val dirtyModeIds: Set<String> = emptySet(),
    val isLoadingApps: Boolean = false,
    val loadError: Boolean = false,
    val searchQuery: String = "",
    val selectedCategory: AppCategory? = null,
    val showSelectedOnly: Boolean = false,
    val filteredApps: List<SmartModeAppRow> = emptyList(),
    val selectedAppsCount: Int = 0,
    val editingAppPackage: String? = null,
    val isCreateDialogOpen: Boolean = false,
    val pendingDeleteModeId: String? = null,
    val customModesCount: Int = 0,
    val isSaving: Boolean = false,
) {
    val selectedMode: SmartModeProfile?
        get() = modes.firstOrNull { it.id == selectedModeId } ?: modes.firstOrNull()

    val canCreateMore: Boolean
        get() = customModesCount < SmartModeProfile.MAX_CUSTOM_MODES

    val editingAppRow: SmartModeAppRow?
        get() = editingAppPackage?.let { pkg -> filteredApps.firstOrNull { it.packageName == pkg } }
}

sealed interface SmartModeEditorEvent {
    data class Open(
        val initialModeId: String? = null,
        val openCreateNew: Boolean = false,
    ) : SmartModeEditorEvent
    data object Dismiss : SmartModeEditorEvent
    data class SelectMode(val modeId: String) : SmartModeEditorEvent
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
    data class UpdateNetworkTrigger(val trigger: SmartModeNetworkTrigger) : SmartModeEditorEvent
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
    data object OpenCreateDialog : SmartModeEditorEvent
    data object DismissCreateDialog : SmartModeEditorEvent
    data class CreateCustomMode(
        val name: String,
        val icon: SmartModeIcon,
        val captureCurrent: Boolean,
    ) : SmartModeEditorEvent
    data class ResetBuiltInMode(val scenario: SmartScenario) : SmartModeEditorEvent
    data class RequestDeleteCustomMode(val modeId: String) : SmartModeEditorEvent
    data object CancelDeleteCustomMode : SmartModeEditorEvent
    data object ConfirmDeleteCustomMode : SmartModeEditorEvent
    data object RetryLoadApps : SmartModeEditorEvent
    data object SaveAll : SmartModeEditorEvent
}

sealed interface SmartModeEditorEffect {
    data object Saved : SmartModeEditorEffect
    data object ResetToAuto : SmartModeEditorEffect
    data object Deleted : SmartModeEditorEffect
    data object CapturedCurrentSetup : SmartModeEditorEffect
    data object Error : SmartModeEditorEffect
}

class SmartModeEditorViewModel(
    private val appContext: Context,
    private val preferencesRepository: SpeedPreferencesRepository,
    private val appsRepository: InstalledAppsRepository,
) : ViewModel() {

    private var installedApps: List<AppInfo> = emptyList()
    private var baseConfig: SmartModesConfig = SmartModesConfig()
    private var draftsById: LinkedHashMap<String, SmartModeProfile> = LinkedHashMap()
    private var customOrder: MutableList<String> = ArrayList()
    private var dirtyIds: MutableSet<String> = LinkedHashSet()

    private val _uiState = MutableStateFlow(SmartModeEditorUiState())
    val uiState: StateFlow<SmartModeEditorUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<SmartModeEditorEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<SmartModeEditorEffect> = _effects.asSharedFlow()

    fun onEvent(event: SmartModeEditorEvent) {
        when (event) {
            is SmartModeEditorEvent.Open -> open(event.initialModeId, event.openCreateNew)
            SmartModeEditorEvent.Dismiss -> _uiState.update {
                it.copy(
                    isOpen = false,
                    searchQuery = "",
                    editingAppPackage = null,
                    isCreateDialogOpen = false,
                    pendingDeleteModeId = null,
                )
            }
            is SmartModeEditorEvent.SelectMode -> {
                _uiState.update {
                    it.copy(
                        selectedModeId = event.modeId,
                        searchQuery = "",
                        editingAppPackage = null,
                    )
                }
                emitSnapshot()
            }
            is SmartModeEditorEvent.SelectTab -> _uiState.update {
                it.copy(activeTab = event.tab, editingAppPackage = null)
            }
            is SmartModeEditorEvent.UpdateCustomName -> mutateSelected { it.copy(customName = event.name.take(28), isCustomized = true) }
            is SmartModeEditorEvent.UpdateIcon -> mutateSelected { it.copy(icon = event.icon, isCustomized = true) }
            is SmartModeEditorEvent.UpdateGlobalLimit -> mutateSelected { it.copy(globalLimit = event.limit, isCustomized = true) }
            is SmartModeEditorEvent.UpdateDefaultAppLimit -> mutateSelected { it.copy(defaultAppLimit = event.limit, isCustomized = true) }
            is SmartModeEditorEvent.UpdateNetworkScope -> mutateSelected { it.copy(networkScope = event.scope, isCustomized = true) }
            is SmartModeEditorEvent.ToggleVideoSaver -> mutateSelected { it.copy(enableVideoSaver = event.enabled, isCustomized = true) }
            is SmartModeEditorEvent.ToggleSchedule -> mutateSelected { it.copy(scheduleEnabled = event.enabled, isCustomized = true) }
            is SmartModeEditorEvent.UpdateScheduleStart -> mutateSelected {
                it.copy(scheduleStartMinute = event.minuteOfDay.coerceIn(0, 1439), isCustomized = true)
            }
            is SmartModeEditorEvent.UpdateScheduleEnd -> mutateSelected {
                it.copy(scheduleEndMinute = event.minuteOfDay.coerceIn(0, 1439), isCustomized = true)
            }
            is SmartModeEditorEvent.UpdateNetworkTrigger -> updateNetworkTrigger(event.trigger)
            is SmartModeEditorEvent.ToggleLockManualControls -> mutateSelected {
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
            is SmartModeEditorEvent.OpenAppSpeedPicker -> _uiState.update { it.copy(editingAppPackage = event.packageName) }
            SmartModeEditorEvent.DismissAppSpeedPicker -> _uiState.update { it.copy(editingAppPackage = null) }
            is SmartModeEditorEvent.SetSingleAppSpeed -> setSingleAppSpeed(event.packageName, event.limit)
            SmartModeEditorEvent.CaptureCurrentSetup -> captureCurrentSetup()
            SmartModeEditorEvent.OpenCreateDialog -> _uiState.update { it.copy(isCreateDialogOpen = true) }
            SmartModeEditorEvent.DismissCreateDialog -> _uiState.update { it.copy(isCreateDialogOpen = false) }
            is SmartModeEditorEvent.CreateCustomMode -> createCustomMode(event.name, event.icon, event.captureCurrent)
            is SmartModeEditorEvent.ResetBuiltInMode -> resetBuiltInMode(event.scenario)
            is SmartModeEditorEvent.RequestDeleteCustomMode -> _uiState.update { it.copy(pendingDeleteModeId = event.modeId) }
            SmartModeEditorEvent.CancelDeleteCustomMode -> _uiState.update { it.copy(pendingDeleteModeId = null) }
            SmartModeEditorEvent.ConfirmDeleteCustomMode -> confirmDeleteCustomMode()
            SmartModeEditorEvent.RetryLoadApps -> loadApps()
            SmartModeEditorEvent.SaveAll -> saveAll()
        }
    }

    private fun open(initialModeId: String?, openCreateNew: Boolean) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            baseConfig = prefs.smartModesConfig
            draftsById = LinkedHashMap()
            customOrder = ArrayList()
            dirtyIds = LinkedHashSet()

            for (profile in baseConfig.allModes()) {
                draftsById[profile.id] = profile
                if (profile.isCustomMode) customOrder.add(profile.id)
            }

            val resolvedInitial = when {
                initialModeId != null && initialModeId in draftsById -> initialModeId
                prefs.activeSmartModeId != null && prefs.activeSmartModeId in draftsById -> prefs.activeSmartModeId
                else -> SmartScenario.DATA_SAVER.name
            }

            _uiState.update {
                it.copy(
                    isOpen = true,
                    selectedModeId = resolvedInitial,
                    activeTab = SmartModeEditorTab.SPEED_RULES,
                    searchQuery = "",
                    selectedCategory = null,
                    showSelectedOnly = false,
                    editingAppPackage = null,
                    isCreateDialogOpen = openCreateNew && customOrder.size < SmartModeProfile.MAX_CUSTOM_MODES,
                    pendingDeleteModeId = null,
                    isSaving = false,
                )
            }
            emitSnapshot()

            if (installedApps.isEmpty()) {
                loadApps()
            }
        }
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

    private fun currentDraft(): SmartModeProfile? = draftsById[_uiState.value.selectedModeId]

    private fun mutateSelected(transform: (SmartModeProfile) -> SmartModeProfile) {
        val current = currentDraft() ?: return
        val updated = transform(current)
        draftsById[updated.id] = updated
        dirtyIds.add(updated.id)
        emitSnapshot()
    }

    private fun updateNetworkTrigger(trigger: SmartModeNetworkTrigger) {
        val selected = currentDraft() ?: return
        if (trigger != SmartModeNetworkTrigger.NONE) {
            // Ensure at most one mode triggers automatically per network transport
            for ((id, profile) in draftsById.entries.toList()) {
                if (id != selected.id && profile.networkTrigger == trigger) {
                    draftsById[id] = profile.copy(networkTrigger = SmartModeNetworkTrigger.NONE, isCustomized = true)
                    dirtyIds.add(id)
                }
            }
        }
        val nextScope = when {
            trigger == SmartModeNetworkTrigger.CELLULAR && selected.networkScope == AppRuleScope.ALL -> AppRuleScope.CELLULAR
            trigger == SmartModeNetworkTrigger.WIFI && selected.networkScope == AppRuleScope.ALL -> AppRuleScope.WIFI
            else -> selected.networkScope
        }
        draftsById[selected.id] = selected.copy(
            networkTrigger = trigger,
            networkScope = nextScope,
            isCustomized = true,
        )
        dirtyIds.add(selected.id)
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
        mutateSelected { profile ->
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
        mutateSelected { profile ->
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
        mutateSelected { profile ->
            profile.copy(
                appOverrides = emptyMap(),
                useCustomApps = true,
                isCustomized = true,
            )
        }
    }

    private fun setSingleAppSpeed(packageName: String, limit: LimitPair?) {
        mutateSelected { profile ->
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
                mutateSelected { profile ->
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

    private fun createCustomMode(name: String, icon: SmartModeIcon, captureCurrent: Boolean) {
        if (customOrder.size >= SmartModeProfile.MAX_CUSTOM_MODES) return
        val trimmed = name.trim().take(28)
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            runCatching {
                val prefs = preferencesRepository.preferencesFlow.first()
                val transport = VpnStateHolder.physicalTransport.value
                val newId = "custom_${System.currentTimeMillis() % 1_000_000L}"
                val newProfile = if (captureCurrent) {
                    SmartModeProfile(
                        id = newId,
                        builtInScenario = null,
                        customName = trimmed,
                        icon = icon,
                        globalLimit = prefs.activeLimit.copy(presetId = SpeedLimitConfig.PRESET_CUSTOM_ID),
                        defaultAppLimit = LimitPair(
                            downloadBytesPerSec = SmartScenarioEngine.BPS_2M_DL,
                            uploadBytesPerSec = SmartScenarioEngine.BPS_2M_UL,
                        ),
                        appOverrides = LinkedHashMap(prefs.effectivePerAppLimits(transport)),
                        useCustomApps = true,
                        networkScope = AppRuleScope.ALL,
                        enableVideoSaver = prefs.blockQuicUdp443,
                        isCustomized = true,
                    )
                } else {
                    SmartModeProfile(
                        id = newId,
                        builtInScenario = null,
                        customName = trimmed,
                        icon = icon,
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
                        isCustomized = true,
                    )
                }

                draftsById[newId] = newProfile
                customOrder.add(newId)
                dirtyIds.add(newId)
                _uiState.update {
                    it.copy(
                        selectedModeId = newId,
                        isCreateDialogOpen = false,
                        activeTab = SmartModeEditorTab.SPEED_RULES,
                        searchQuery = "",
                    )
                }
                emitSnapshot()
            }.onFailure {
                _effects.emit(SmartModeEditorEffect.Error)
            }
        }
    }

    private fun resetBuiltInMode(scenario: SmartScenario) {
        val fresh = SmartScenarioEngine.defaultProfileFor(scenario)
        draftsById[scenario.name] = fresh
        dirtyIds.add(scenario.name)
        emitSnapshot()
        viewModelScope.launch {
            _effects.emit(SmartModeEditorEffect.ResetToAuto)
        }
    }

    private fun confirmDeleteCustomMode() {
        val modeId = _uiState.value.pendingDeleteModeId ?: return
        viewModelScope.launch {
            runCatching {
                draftsById.remove(modeId)
                customOrder.remove(modeId)
                dirtyIds.remove(modeId)
                preferencesRepository.deleteCustomSmartMode(modeId)

                val nextSelected = draftsById.keys.firstOrNull() ?: SmartScenario.DATA_SAVER.name
                _uiState.update {
                    it.copy(
                        pendingDeleteModeId = null,
                        selectedModeId = nextSelected,
                        activeTab = SmartModeEditorTab.SPEED_RULES,
                    )
                }
                emitSnapshot()
                _effects.emit(SmartModeEditorEffect.Deleted)
            }.onFailure {
                _effects.emit(SmartModeEditorEffect.Error)
            }
        }
    }

    private fun saveAll() {
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            runCatching {
                val builtInMap = LinkedHashMap<SmartScenario, SmartModeProfile>()
                for (scenario in SmartScenario.entries) {
                    val draft = draftsById[scenario.name]
                    if (draft != null && draft.isCustomized) {
                        builtInMap[scenario] = draft
                    }
                }
                val customList = customOrder.mapNotNull { draftsById[it] }.take(SmartModeProfile.MAX_CUSTOM_MODES)
                val configToSave = SmartModesConfig(
                    builtInOverrides = builtInMap,
                    customModes = customList,
                )

                preferencesRepository.saveSmartModesConfig(configToSave)
                runCatching { SmartModeScheduleManager.syncSchedules(appContext, configToSave) }

                // Live re-apply immediately if the currently active mode was updated
                val prefs = preferencesRepository.preferencesFlow.first()
                val activeId = prefs.activeSmartModeId
                if (activeId != null && activeId in dirtyIds) {
                    val updatedActive = configToSave.findById(activeId)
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

                dirtyIds.clear()
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        isOpen = false,
                        searchQuery = "",
                        editingAppPackage = null,
                    )
                }
                _effects.emit(SmartModeEditorEffect.Saved)
            }.onFailure {
                _uiState.update { it.copy(isSaving = false) }
                _effects.emit(SmartModeEditorEffect.Error)
            }
        }
    }

    private fun emitSnapshot() {
        val state = _uiState.value
        val orderedModes = buildList {
            for (scenario in SmartScenario.entries) {
                add(draftsById[scenario.name] ?: SmartScenarioEngine.defaultProfileFor(scenario))
            }
            for (id in customOrder) {
                draftsById[id]?.let { add(it) }
            }
        }
        val selected = orderedModes.firstOrNull { it.id == state.selectedModeId } ?: orderedModes.firstOrNull()
        val effectiveMap = selected?.let { resolvedAppOverridesFor(it) } ?: emptyMap()
        val query = state.searchQuery.trim().lowercase()

        val rows = installedApps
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

        _uiState.update {
            it.copy(
                modes = orderedModes,
                dirtyModeIds = dirtyIds.toSet(),
                filteredApps = rows,
                selectedAppsCount = effectiveMap.size,
                customModesCount = customOrder.size,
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
