package com.shehabgo.speedinternet.feature.settings

import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppInfo
import com.shehabgo.speedinternet.core.model.AppLanguage
import com.shehabgo.speedinternet.core.model.ScenarioCustomAppsConfig
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.ThemeMode
import com.shehabgo.speedinternet.core.network.SmartScenario
import com.shehabgo.speedinternet.core.network.SmartScenarioEngine
import com.shehabgo.speedinternet.core.network.packagesFor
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

@Immutable
data class ScenarioAppOption(
    val packageName: String,
    val displayName: String,
    val isSelected: Boolean,
)

@Immutable
data class ScenarioEditorState(
    val isOpen: Boolean = false,
    val selectedScenario: SmartScenario = SmartScenario.DATA_SAVER,
    val isLoadingApps: Boolean = false,
    val loadError: Boolean = false,
    val searchQuery: String = "",
    val apps: List<ScenarioAppOption> = emptyList(),
    val selectedCount: Int = 0,
    val isCustomized: Boolean = false,
)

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
        val isQuickTileAdded: Boolean = false,
        val scenarioCustomApps: ScenarioCustomAppsConfig = ScenarioCustomAppsConfig(),
        val customizedModesCount: Int = 0,
        val scenarioEditor: ScenarioEditorState = ScenarioEditorState(),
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
    data class OnSetQuickTileAdded(val added: Boolean) : SettingsEvent
    data object OnOpenScenarioEditor : SettingsEvent
    data object OnDismissScenarioEditor : SettingsEvent
    data class OnSelectEditorScenario(val scenario: SmartScenario) : SettingsEvent
    data class OnScenarioSearchChanged(val query: String) : SettingsEvent
    data class OnToggleScenarioApp(val packageName: String) : SettingsEvent
    data object OnResetScenarioToAuto : SettingsEvent
    data object OnSaveScenarioApps : SettingsEvent
    data object OnRetryLoadScenarioApps : SettingsEvent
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
    data object ShowScenarioAppsSaved : SettingsEffect
    data object ShowScenarioResetToAuto : SettingsEffect
}

class SettingsViewModel(
    private val preferencesRepository: SpeedPreferencesRepository,
    private val appsRepository: InstalledAppsRepository? = null,
) : ViewModel() {

    private data class ScenarioEditorDraft(
        val isOpen: Boolean = false,
        val selectedScenario: SmartScenario = SmartScenario.DATA_SAVER,
        val isLoadingApps: Boolean = false,
        val loadError: Boolean = false,
        val searchQuery: String = "",
        val installedApps: List<AppInfo> = emptyList(),
        val draftSelectedPackages: Set<String> = emptySet(),
        val hasEditedDraft: Boolean = false,
    )

    private val isDisclosureOpen = MutableStateFlow(false)
    private val isResetConfirmOpen = MutableStateFlow(false)
    private val saveError = MutableStateFlow(false)
    private val calibrationMessageRes = MutableStateFlow<Int?>(null)
    private val editorDraft = MutableStateFlow(ScenarioEditorDraft())
    private val meteredSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    private val _effects = MutableSharedFlow<SettingsEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<SettingsEffect> = _effects.asSharedFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferencesFlow,
        combine(isDisclosureOpen, isResetConfirmOpen, saveError, calibrationMessageRes) { d, r, e, c ->
            Quad(d, r, e, c)
        },
        editorDraft,
    ) { prefs, (disclosureOpen, resetOpen, error, calMsgRes), draft ->
        val editorState = buildEditorState(draft, prefs.scenarioCustomApps)
        SettingsUiState.Content(
            appLanguage = prefs.appLanguage,
            themeMode = prefs.themeMode,
            preferredUnit = prefs.preferredUnit,
            blockQuicUdp443 = prefs.blockQuicUdp443,
            markVpnAsMetered = prefs.markVpnAsMetered,
            showStandbyNotification = prefs.showStandbyNotification,
            isQuickTileAdded = prefs.isQuickTileAdded,
            scenarioCustomApps = prefs.scenarioCustomApps,
            customizedModesCount = prefs.smartModesConfig.customizedCount,
            scenarioEditor = editorState,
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

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private fun buildEditorState(
        draft: ScenarioEditorDraft,
        config: ScenarioCustomAppsConfig,
    ): ScenarioEditorState {
        if (!draft.isOpen) return ScenarioEditorState(isOpen = false)

        val storedCustom = config.packagesFor(draft.selectedScenario)
        val effectiveSelected = if (draft.hasEditedDraft) {
            draft.draftSelectedPackages
        } else {
            storedCustom ?: SmartScenarioEngine.resolveDefaultPackages(
                scenario = draft.selectedScenario,
                installedApps = draft.installedApps,
                categorize = ::categorizeApp,
            )
        }
        val query = draft.searchQuery.trim().lowercase()
        val filtered = draft.installedApps
            .asSequence()
            .filter { app ->
                query.isEmpty() ||
                    app.displayName.lowercase().contains(query) ||
                    app.packageName.lowercase().contains(query)
            }
            .map { app ->
                ScenarioAppOption(
                    packageName = app.packageName,
                    displayName = app.displayName,
                    isSelected = app.packageName in effectiveSelected,
                )
            }
            .sortedWith(
                compareByDescending<ScenarioAppOption> { it.isSelected }
                    .thenBy { it.displayName.lowercase() },
            )
            .toList()

        return ScenarioEditorState(
            isOpen = true,
            selectedScenario = draft.selectedScenario,
            isLoadingApps = draft.isLoadingApps,
            loadError = draft.loadError,
            searchQuery = draft.searchQuery,
            apps = filtered,
            selectedCount = effectiveSelected.size,
            isCustomized = storedCustom != null || draft.hasEditedDraft,
        )
    }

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
            is SettingsEvent.OnSetQuickTileAdded -> persist {
                preferencesRepository.setQuickTileAdded(event.added)
            }
            SettingsEvent.OnOpenScenarioEditor -> openScenarioEditor()
            SettingsEvent.OnDismissScenarioEditor -> editorDraft.update { it.copy(isOpen = false, searchQuery = "") }
            is SettingsEvent.OnSelectEditorScenario -> selectEditorScenario(event.scenario)
            is SettingsEvent.OnScenarioSearchChanged -> editorDraft.update { it.copy(searchQuery = event.query) }
            is SettingsEvent.OnToggleScenarioApp -> toggleScenarioApp(event.packageName)
            SettingsEvent.OnResetScenarioToAuto -> resetScenarioToAuto()
            SettingsEvent.OnSaveScenarioApps -> saveScenarioApps()
            SettingsEvent.OnRetryLoadScenarioApps -> loadScenarioApps()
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

    private fun openScenarioEditor() {
        val hadApps = editorDraft.value.installedApps.isNotEmpty()
        editorDraft.update {
            it.copy(
                isOpen = true,
                searchQuery = "",
                hasEditedDraft = false,
                loadError = false,
            )
        }
        if (!hadApps) {
            loadScenarioApps()
        }
    }

    private fun loadScenarioApps() {
        val repo = appsRepository ?: return
        editorDraft.update { it.copy(isLoadingApps = true, loadError = false) }
        viewModelScope.launch {
            repo.loadLaunchableApps()
                .onSuccess { apps ->
                    editorDraft.update {
                        it.copy(
                            isLoadingApps = false,
                            loadError = false,
                            installedApps = apps,
                        )
                    }
                }
                .onFailure {
                    editorDraft.update { it.copy(isLoadingApps = false, loadError = true) }
                }
        }
    }

    private fun selectEditorScenario(scenario: SmartScenario) {
        editorDraft.update {
            it.copy(
                selectedScenario = scenario,
                searchQuery = "",
                hasEditedDraft = false,
                draftSelectedPackages = emptySet(),
            )
        }
    }

    private fun toggleScenarioApp(packageName: String) {
        val currentContent = uiState.value as? SettingsUiState.Content ?: return
        val draft = editorDraft.value
        val baseSelected = if (draft.hasEditedDraft) {
            draft.draftSelectedPackages
        } else {
            currentContent.scenarioCustomApps.packagesFor(draft.selectedScenario)
                ?: SmartScenarioEngine.resolveDefaultPackages(
                    scenario = draft.selectedScenario,
                    installedApps = draft.installedApps,
                    categorize = ::categorizeApp,
                )
        }
        val next = baseSelected.toMutableSet()
        if (!next.add(packageName)) {
            next.remove(packageName)
        }
        editorDraft.update {
            it.copy(
                draftSelectedPackages = next,
                hasEditedDraft = true,
            )
        }
    }

    private fun saveScenarioApps() {
        val draft = editorDraft.value
        val scenario = draft.selectedScenario
        viewModelScope.launch {
            runCatching {
                val currentConfig = preferencesRepository.preferencesFlow.first().scenarioCustomApps
                val toSave = if (draft.hasEditedDraft) {
                    draft.draftSelectedPackages
                } else {
                    currentConfig.packagesFor(scenario)
                        ?: SmartScenarioEngine.resolveDefaultPackages(
                            scenario = scenario,
                            installedApps = draft.installedApps,
                            categorize = ::categorizeApp,
                        )
                }
                preferencesRepository.setCustomScenarioApps(scenario, toSave)
                editorDraft.update { it.copy(hasEditedDraft = false, isOpen = false, searchQuery = "") }
                _effects.emit(SettingsEffect.ShowScenarioAppsSaved)
            }.onFailure {
                saveError.value = true
            }
        }
    }

    private fun resetScenarioToAuto() {
        val scenario = editorDraft.value.selectedScenario
        viewModelScope.launch {
            runCatching {
                preferencesRepository.setCustomScenarioApps(scenario, null)
                editorDraft.update { it.copy(hasEditedDraft = false, draftSelectedPackages = emptySet()) }
                _effects.emit(SettingsEffect.ShowScenarioResetToAuto)
            }.onFailure {
                saveError.value = true
            }
        }
    }

    private fun categorizeApp(app: AppInfo): AppCategory {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (app.systemCategory) {
                ApplicationInfo.CATEGORY_SOCIAL -> return AppCategory.SOCIAL
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_AUDIO,
                -> return AppCategory.MEDIA
                ApplicationInfo.CATEGORY_GAME -> return AppCategory.GAMES
            }
        }
        val pkg = app.packageName.lowercase()
        return when {
            pkg.contains("youtube") || pkg.contains("netflix") || pkg.contains("shahid") ||
                pkg.contains("spotify") || pkg.contains("twitch") || pkg.contains("tiktok") ||
                pkg.contains("musically") || pkg.contains("primevideo") -> AppCategory.MEDIA
            pkg.contains("whatsapp") || pkg.contains("telegram") || pkg.contains("instagram") ||
                pkg.contains("facebook") || pkg.contains("snapchat") || pkg.contains("twitter") ||
                pkg.contains("messenger") -> AppCategory.SOCIAL
            pkg.contains("game") || pkg.contains("pubg") || pkg.contains("freefire") ||
                pkg.contains("roblox") || pkg.contains("supercell") || pkg.contains("clash") -> AppCategory.GAMES
            app.isSystemApp -> AppCategory.SYSTEM
            else -> AppCategory.TOOLS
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
        private val appsRepository: InstalledAppsRepository? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                preferencesRepository = preferencesRepository,
                appsRepository = appsRepository,
            ) as T
        }
    }
}
