package com.shehabgo.speedinternet.feature.apps

import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppFilterMode
import com.shehabgo.speedinternet.core.model.AppInfo
import com.shehabgo.speedinternet.core.model.AppRuleScope
import com.shehabgo.speedinternet.core.model.AppThrottleRule
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.PerAppLimitsSnapshot
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.network.SmartModePolicy
import com.shehabgo.speedinternet.core.network.SmartScenario
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import com.shehabgo.speedinternet.ui.components.mbpsToBytesPerSec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

@Immutable
sealed interface BatchTarget {
    @Immutable
    data class Category(val category: AppCategory) : BatchTarget

    data object SelectedApps : BatchTarget
}

@Immutable
data class PendingBatchBlock(
    val target: BatchTarget,
    val affectedCount: Int,
    val scope: AppRuleScope = AppRuleScope.ALL,
)

@Immutable
sealed interface AppsUiState {
    data object Loading : AppsUiState

    @Immutable
    data class Content(
        val apps: List<AppThrottleRule>,
        val filterMode: AppFilterMode,
        val selectedPackagesCount: Int,
        val visibleSelectedCount: Int = 0,
        val pendingRoutingChangesCount: Int,
        val selectedCategory: AppCategory,
        val showModifiedOnly: Boolean,
        val modifiedCount: Int,
        val categoryCounts: Map<AppCategory, Int> = emptyMap(),
        val showOfflineSystemApps: Boolean = false,
        val searchQuery: String,
        val preferredUnit: SpeedUnit,
        val perAppCustomSupported: Boolean,
        val isSelectionSheetOpen: Boolean,
        val pendingBatchBlock: PendingBatchBlock?,
        val isResetAllDialogOpen: Boolean,
        val editingRule: AppThrottleRule?,
        val dlInput: String,
        val ulInput: String,
        val inputError: Boolean,
        val currentTransport: NetworkTransport = NetworkTransport.WIFI,
        val activeModeId: String? = null,
        val activeScenario: SmartScenario? = null,
        val activeCustomModeName: String? = null,
        val activeModeScope: AppRuleScope = AppRuleScope.ALL,
        val isLockedOnCurrentTransport: Boolean = false,
        val isSmartModeStandby: Boolean = false,
        val lockedScope: AppRuleScope? = null,
    ) : AppsUiState {
        val isLockedBySmartMode: Boolean
            get() = isLockedOnCurrentTransport
    }

    @Immutable
    data class Empty(
        val filterMode: AppFilterMode,
        val selectedCategory: AppCategory = AppCategory.ALL,
        val searchQuery: String,
        val hasInstalledApps: Boolean,
    ) : AppsUiState

    data object Error : AppsUiState
}

sealed interface AppSpeedSelection {
    data object FollowGlobal : AppSpeedSelection
    data object Unlimited : AppSpeedSelection
    data object Blocked : AppSpeedSelection
    data class Custom(val dlMbps: Float, val ulMbps: Float) : AppSpeedSelection
}

internal fun AppSpeedSelection.toLimitPair(): LimitPair? = when (this) {
    AppSpeedSelection.FollowGlobal -> null
    AppSpeedSelection.Unlimited -> LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED)
    AppSpeedSelection.Blocked -> LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED)
    is AppSpeedSelection.Custom -> LimitPair(
        downloadBytesPerSec = mbpsToBytesPerSec(dlMbps),
        uploadBytesPerSec = mbpsToBytesPerSec(ulMbps),
    )
}

internal fun stepperMbpsToAppSpeedSelection(dlMbps: Float, ulMbps: Float): AppSpeedSelection = when {
    dlMbps < 0f -> AppSpeedSelection.Blocked
    dlMbps == 0f -> AppSpeedSelection.Unlimited
    else -> AppSpeedSelection.Custom(dlMbps = dlMbps, ulMbps = ulMbps)
}

internal fun computeBatchPackageSelection(
    current: Set<String>,
    targets: Collection<String>,
    select: Boolean,
): Set<String> = if (select) {
    current + targets
} else {
    current - targets.toSet()
}

internal fun resolvePostSelectionFilterMode(
    currentMode: AppFilterMode,
    updatedSelected: Set<String>,
): AppFilterMode = if (updatedSelected.isEmpty()) AppFilterMode.ALL_APPS else currentMode

internal fun resolveQuickSelectMode(currentMode: AppFilterMode): AppFilterMode =
    if (currentMode == AppFilterMode.EXCLUDE_SELECTED) {
        AppFilterMode.EXCLUDE_SELECTED
    } else {
        AppFilterMode.ONLY_SELECTED
    }

internal fun buildBatchLimitUpdates(
    targetPackages: Collection<String>,
    selection: AppSpeedSelection,
): Map<String, LimitPair?> {
    val limitPair = selection.toLimitPair()
    return targetPackages.associateWith { limitPair }
}

sealed interface AppsEvent {
    data class OnSearchQueryChanged(val query: String) : AppsEvent
    data class OnCategoryChanged(val category: AppCategory) : AppsEvent
    data class OnToggleModifiedOnly(val enabled: Boolean) : AppsEvent
    data class OnToggleShowOfflineSystemApps(val enabled: Boolean) : AppsEvent
    data class OnFilterModeChanged(val mode: AppFilterMode) : AppsEvent
    data class OnTogglePackageSelection(val packageName: String) : AppsEvent
    data class OnStartSelectionModeWithPackage(val packageName: String) : AppsEvent
    data class OnBatchTogglePackageSelection(val packageNames: List<String>, val select: Boolean) : AppsEvent
    data class OnQuickSelectCategory(val category: AppCategory?, val modifiedOnly: Boolean = false) : AppsEvent
    data object OnClearAllSelectedPackages : AppsEvent
    data object OnApplyPendingRoutingChanges : AppsEvent
    data object OnDiscardPendingRoutingChanges : AppsEvent
    data class OnSetAppSpeedSelection(
        val packageName: String,
        val selection: AppSpeedSelection,
        val scope: AppRuleScope = AppRuleScope.ALL,
    ) : AppsEvent
    data object OnOpenSelectionSheet : AppsEvent
    data object OnDismissSelectionSheet : AppsEvent
    data class OnBatchSetCategorySelection(
        val category: AppCategory,
        val selection: AppSpeedSelection,
        val scope: AppRuleScope = AppRuleScope.ALL,
    ) : AppsEvent
    data class OnBatchSetSelectedAppsSelection(
        val selection: AppSpeedSelection,
        val scope: AppRuleScope = AppRuleScope.ALL,
    ) : AppsEvent
    data object OnConfirmBatchBlock : AppsEvent
    data object OnDismissBatchBlock : AppsEvent
    data object OnUndoLastBatch : AppsEvent
    data object OnOpenResetAllDialog : AppsEvent
    data object OnDismissResetAllDialog : AppsEvent
    data object OnConfirmResetAll : AppsEvent
    data object OnRestoreAutoMode : AppsEvent
    data class OnOpenPerAppLimitEditor(val rule: AppThrottleRule) : AppsEvent
    data object OnDismissPerAppLimitEditor : AppsEvent
    data class OnDlInputChanged(val value: String) : AppsEvent
    data class OnUlInputChanged(val value: String) : AppsEvent
    data class OnApplyPerAppLimit(val scope: AppRuleScope = AppRuleScope.ALL) : AppsEvent
    data class OnResetPerAppLimit(val scope: AppRuleScope = AppRuleScope.ALL) : AppsEvent
    data object OnClearFilters : AppsEvent
    data object OnRetryLoad : AppsEvent
}

sealed interface AppsEffect {
    data class ShowBatchUndo(val count: Int, val target: BatchTarget) : AppsEffect
    data object ShowResetDone : AppsEffect
}

class AppsViewModel(
    private val appsRepository: InstalledAppsRepository,
    private val preferencesRepository: SpeedPreferencesRepository,
    private val vpnStateHolder: VpnStateHolder = VpnStateHolder,
) : ViewModel() {

    private sealed interface LoadState {
        data object Loading : LoadState
        data class Loaded(val apps: List<AppInfo>) : LoadState
        data object Failed : LoadState
    }

    private data class EditorDraft(
        val editingPackage: String? = null,
        val dlInput: String = "",
        val ulInput: String = "",
        val inputError: Boolean = false,
        val isSelectionSheetOpen: Boolean = false,
        val pendingBatchBlock: PendingBatchBlock? = null,
        val isResetAllDialogOpen: Boolean = false,
    )

    private data class RoutingDraft(
        val filterMode: AppFilterMode,
        val selectedPackages: Set<String>,
    )

    private val loadState = MutableStateFlow<LoadState>(LoadState.Loading)
    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow(AppCategory.ALL)
    private val showModifiedOnly = MutableStateFlow(false)
    private val showOfflineSystemApps = MutableStateFlow(false)
    private val editorDraft = MutableStateFlow(EditorDraft())
    private val routingDraft = MutableStateFlow<RoutingDraft?>(null)

    private data class FilterInputs(
        val query: String,
        val category: AppCategory,
        val modifiedOnly: Boolean,
        val showOfflineSystem: Boolean,
        val transport: NetworkTransport,
    )

    private var lastBatchBackup: PerAppLimitsSnapshot? = null

    private val _effects = MutableSharedFlow<AppsEffect>(extraBufferCapacity = 8)
    val effects: SharedFlow<AppsEffect> = _effects.asSharedFlow()

    private val perAppCustomSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    val uiState: StateFlow<AppsUiState> = combine(
        loadState,
        preferencesRepository.preferencesFlow,
        combine(
            searchQuery,
            selectedCategory,
            showModifiedOnly,
            showOfflineSystemApps,
            vpnStateHolder.physicalTransport,
        ) { q, c, m, s, t ->
            FilterInputs(q, c, m, s, t)
        },
        editorDraft,
        routingDraft,
    ) { load, prefs, filters, draft, rDraft ->
        val query = filters.query
        val category = filters.category
        val modifiedOnly = filters.modifiedOnly
        val showOfflineSys = filters.showOfflineSystem
        val transport = filters.transport
        when (load) {
            LoadState.Loading -> AppsUiState.Loading
            LoadState.Failed -> AppsUiState.Error
            is LoadState.Loaded -> {
                val effectiveMode = rDraft?.filterMode ?: prefs.filterMode
                val effectiveSelected = rDraft?.selectedPackages ?: prefs.selectedPackages
                val customizedSet = prefs.allCustomizedAppPackages()
                val effectiveLimitsMap = prefs.effectivePerAppLimits(transport)

                val pendingCount = if (rDraft == null) {
                    0
                } else {
                    val modeChanged = if (rDraft.filterMode != prefs.filterMode) 1 else 0
                    val added = (rDraft.selectedPackages - prefs.selectedPackages).size
                    val removed = (prefs.selectedPackages - rDraft.selectedPackages).size
                    modeChanged + added + removed
                }

                val installedPkgSet = load.apps.mapTo(HashSet(load.apps.size)) { it.packageName }
                val modifiedCount = customizedSet.count { it in installedPkgSet }
                val categoryCounts = buildMap<AppCategory, Int> {
                    load.apps.forEach { app ->
                        val appCat = categorizeApp(app)
                        val hasCustomRule = app.packageName in customizedSet
                        val hiddenOffline = !showOfflineSys &&
                            appCat != AppCategory.SYSTEM &&
                            !hasCustomRule &&
                            app.isSystemApp &&
                            !app.hasInternetPermission
                        if (!hiddenOffline) {
                            put(appCat, (get(appCat) ?: 0) + 1)
                        }
                    }
                }

                val trimmed = query.trim().lowercase()
                val filtered = load.apps
                    .filter { app ->
                        val appCat = categorizeApp(app)
                        val hasCustomRule = app.packageName in customizedSet
                        val hideOfflineUtility = !showOfflineSys &&
                            trimmed.isEmpty() &&
                            !modifiedOnly &&
                            category != AppCategory.SYSTEM &&
                            !hasCustomRule &&
                            app.isSystemApp &&
                            !app.hasInternetPermission
                        if (hideOfflineUtility) return@filter false

                        val inCategory = if (modifiedOnly) {
                            hasCustomRule
                        } else {
                            category == AppCategory.ALL || appCat == category
                        }
                        val matchesSearch = trimmed.isEmpty() ||
                            app.displayName.lowercase().contains(trimmed) ||
                            app.packageName.lowercase().contains(trimmed)
                        inCategory && matchesSearch
                    }
                    .map { app ->
                        val pkg = app.packageName
                        val effectiveCustom = effectiveLimitsMap[pkg]
                        AppThrottleRule(
                            packageName = pkg,
                            uid = app.uid,
                            displayName = app.displayName,
                            isSystemApp = app.isSystemApp,
                            isSelected = pkg in effectiveSelected,
                            category = categorizeApp(app),
                            customDownloadBytesPerSec = effectiveCustom?.downloadBytesPerSec,
                            customUploadBytesPerSec = effectiveCustom?.uploadBytesPerSec,
                            unifiedLimit = prefs.perAppLimits[pkg],
                            wifiLimit = prefs.perAppWifiLimits[pkg],
                            cellularLimit = prefs.perAppCellularLimits[pkg],
                        )
                    }
                    .sortedWith(
                        compareByDescending<AppThrottleRule> { it.hasAnyCustomRule }
                            .thenBy { it.isSystemApp }
                            .thenBy { it.displayName.lowercase() },
                    )

                // Keep Content (with search bar & filters intact) even when filtered is empty,
                // so the user can edit their search query without losing context.
                val isLockedBySmartMode = SmartModePolicy.isModeEnforcedOn(prefs, transport)
                val isSmartModeStandby = SmartModePolicy.isModeInStandby(prefs, transport)
                val lockedScope = SmartModePolicy.lockedScope(prefs)
                val activeProfile = SmartModePolicy.activeModeProfile(prefs)
                val activeModeScope = activeProfile?.networkScope ?: AppRuleScope.ALL
                val editingRule = if (isLockedBySmartMode) {
                    null
                } else {
                    draft.editingPackage?.let { pkg ->
                        filtered.firstOrNull { it.packageName == pkg }
                    }
                }
                AppsUiState.Content(
                    apps = filtered,
                    filterMode = effectiveMode,
                    selectedPackagesCount = effectiveSelected.size,
                    visibleSelectedCount = filtered.count { it.isSelected },
                    pendingRoutingChangesCount = pendingCount,
                    selectedCategory = category,
                    showModifiedOnly = modifiedOnly,
                    modifiedCount = modifiedCount,
                    categoryCounts = categoryCounts,
                    showOfflineSystemApps = showOfflineSys,
                    searchQuery = query,
                    preferredUnit = prefs.preferredUnit,
                    perAppCustomSupported = perAppCustomSupported,
                    isSelectionSheetOpen = draft.isSelectionSheetOpen,
                    pendingBatchBlock = if (isLockedBySmartMode) null else draft.pendingBatchBlock,
                    isResetAllDialogOpen = if (isLockedBySmartMode) false else draft.isResetAllDialogOpen,
                    editingRule = editingRule,
                    dlInput = draft.dlInput,
                    ulInput = draft.ulInput,
                    inputError = draft.inputError,
                    currentTransport = transport,
                    activeModeId = prefs.activeSmartModeId,
                    activeScenario = prefs.activeSmartScenario,
                    activeCustomModeName = activeProfile?.customName?.takeIf { activeProfile.isCustomMode },
                    activeModeScope = activeModeScope,
                    isLockedOnCurrentTransport = isLockedBySmartMode,
                    isSmartModeStandby = isSmartModeStandby,
                    lockedScope = lockedScope,
                )
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppsUiState.Loading,
    )

    init {
        loadApps()
    }

    private fun isCurrentlyLockedBySmartMode(): Boolean =
        (uiState.value as? AppsUiState.Content)?.isLockedBySmartMode == true

    fun onEvent(event: AppsEvent) {
        when (event) {
            is AppsEvent.OnSearchQueryChanged -> searchQuery.value = event.query
            is AppsEvent.OnCategoryChanged -> {
                showModifiedOnly.value = false
                selectedCategory.value = event.category
            }

            is AppsEvent.OnToggleModifiedOnly -> {
                showModifiedOnly.value = event.enabled
            }

            is AppsEvent.OnToggleShowOfflineSystemApps -> {
                showOfflineSystemApps.value = event.enabled
            }

            is AppsEvent.OnFilterModeChanged -> handleFilterModeChange(event.mode)
            is AppsEvent.OnTogglePackageSelection -> handleTogglePackageSelection(event.packageName)
            is AppsEvent.OnStartSelectionModeWithPackage -> handleStartSelectionModeWithPackage(event.packageName)
            is AppsEvent.OnBatchTogglePackageSelection -> handleBatchTogglePackageSelection(
                packageNames = event.packageNames,
                select = event.select,
            )
            is AppsEvent.OnQuickSelectCategory -> handleQuickSelectCategory(
                category = event.category,
                modifiedOnly = event.modifiedOnly,
            )
            AppsEvent.OnClearAllSelectedPackages -> handleClearAllSelectedPackages()
            AppsEvent.OnApplyPendingRoutingChanges -> applyPendingRoutingChanges()
            AppsEvent.OnDiscardPendingRoutingChanges -> routingDraft.value = null

            is AppsEvent.OnSetAppSpeedSelection -> {
                val content = uiState.value as? AppsUiState.Content ?: return
                if (content.isLockedBySmartMode) return
                val effectiveScope = resolveUnlockedScope(event.scope, content.lockedScope) ?: return
                viewModelScope.launch {
                    preferencesRepository.setPerAppLimit(
                        packageName = event.packageName,
                        limit = event.selection.toLimitPair(),
                        scope = effectiveScope,
                        preserveActiveSmartMode = content.isSmartModeStandby,
                    )
                }
            }

            AppsEvent.OnOpenSelectionSheet -> {
                editorDraft.update { it.copy(isSelectionSheetOpen = true) }
            }

            AppsEvent.OnDismissSelectionSheet -> {
                editorDraft.update { it.copy(isSelectionSheetOpen = false) }
            }

            is AppsEvent.OnBatchSetCategorySelection -> {
                editorDraft.update { it.copy(isSelectionSheetOpen = false) }
                val content = uiState.value as? AppsUiState.Content ?: return
                if (content.isLockedBySmartMode) return
                val effectiveScope = resolveUnlockedScope(event.scope, content.lockedScope) ?: return
                val targets = targetAppsForCategory(event.category)
                if (targets.isEmpty()) return
                if (event.selection == AppSpeedSelection.Blocked && targets.size > 1) {
                    // Require explicit confirmation before batch-blocking multiple apps
                    editorDraft.update {
                        it.copy(
                            pendingBatchBlock = PendingBatchBlock(
                                target = BatchTarget.Category(event.category),
                                affectedCount = targets.size,
                                scope = effectiveScope,
                            ),
                        )
                    }
                } else {
                    executeBatchPackagesSelection(
                        packageNames = targets.map { it.packageName },
                        selection = event.selection,
                        target = BatchTarget.Category(event.category),
                        scope = effectiveScope,
                    )
                }
            }

            is AppsEvent.OnBatchSetSelectedAppsSelection -> {
                val content = uiState.value as? AppsUiState.Content ?: return
                if (content.isLockedBySmartMode) return
                val effectiveScope = resolveUnlockedScope(event.scope, content.lockedScope) ?: return
                handleBatchSetSelectedAppsSelection(event.selection, effectiveScope)
            }

            AppsEvent.OnConfirmBatchBlock -> {
                val pending = editorDraft.value.pendingBatchBlock ?: return
                editorDraft.update { it.copy(pendingBatchBlock = null) }
                if (isCurrentlyLockedBySmartMode()) return
                when (val target = pending.target) {
                    is BatchTarget.Category -> {
                        val packages = targetAppsForCategory(target.category).map { it.packageName }
                        executeBatchPackagesSelection(packages, AppSpeedSelection.Blocked, target, pending.scope)
                    }
                    BatchTarget.SelectedApps -> {
                        viewModelScope.launch {
                            val prefs = preferencesRepository.preferencesFlow.first()
                            val selected = (routingDraft.value?.selectedPackages ?: prefs.selectedPackages).toList()
                            executeBatchPackagesSelection(
                                selected,
                                AppSpeedSelection.Blocked,
                                BatchTarget.SelectedApps,
                                pending.scope,
                            )
                        }
                    }
                }
            }

            AppsEvent.OnDismissBatchBlock -> {
                editorDraft.update { it.copy(pendingBatchBlock = null) }
            }

            AppsEvent.OnUndoLastBatch -> {
                if (isCurrentlyLockedBySmartMode()) return
                val backup = lastBatchBackup ?: return
                lastBatchBackup = null
                viewModelScope.launch {
                    preferencesRepository.replaceAllPerAppLimits(backup)
                }
            }

            AppsEvent.OnOpenResetAllDialog -> {
                val content = uiState.value as? AppsUiState.Content ?: return
                if (content.isLockedBySmartMode || content.isSmartModeStandby) return
                editorDraft.update { it.copy(isResetAllDialogOpen = true) }
            }

            AppsEvent.OnDismissResetAllDialog -> {
                editorDraft.update { it.copy(isResetAllDialogOpen = false) }
            }

            AppsEvent.OnConfirmResetAll -> {
                editorDraft.update { it.copy(isResetAllDialogOpen = false) }
                if (isCurrentlyLockedBySmartMode()) return
                viewModelScope.launch {
                    val current = preferencesRepository.preferencesFlow.first()
                    lastBatchBackup = current.perAppLimitsSnapshot()
                    preferencesRepository.clearAllPerAppLimits()
                    showModifiedOnly.value = false
                    _effects.emit(AppsEffect.ShowResetDone)
                }
            }

            AppsEvent.OnRestoreAutoMode -> {
                viewModelScope.launch {
                    preferencesRepository.restoreAutoPersonalMode()
                }
            }

            is AppsEvent.OnOpenPerAppLimitEditor -> {
                if (!perAppCustomSupported || isCurrentlyLockedBySmartMode()) return
                val unit = (uiState.value as? AppsUiState.Content)?.preferredUnit ?: SpeedUnit.MBPS
                val dl = event.rule.customDownloadBytesPerSec
                    ?.takeIf { it != SpeedUnit.BLOCKED }
                    ?.let { formatVal(it, unit) } ?: "0"
                val ul = event.rule.customUploadBytesPerSec
                    ?.takeIf { it != SpeedUnit.BLOCKED }
                    ?.let { formatVal(it, unit) } ?: "0"
                editorDraft.update {
                    it.copy(
                        editingPackage = event.rule.packageName,
                        dlInput = dl,
                        ulInput = ul,
                        inputError = false,
                    )
                }
            }

            AppsEvent.OnDismissPerAppLimitEditor -> {
                editorDraft.update {
                    it.copy(editingPackage = null, dlInput = "", ulInput = "", inputError = false)
                }
            }

            is AppsEvent.OnDlInputChanged -> {
                editorDraft.update { it.copy(dlInput = event.value, inputError = false) }
            }

            is AppsEvent.OnUlInputChanged -> {
                editorDraft.update { it.copy(ulInput = event.value, inputError = false) }
            }

            is AppsEvent.OnApplyPerAppLimit -> if (!isCurrentlyLockedBySmartMode()) applyPerAppLimit(event.scope)
            is AppsEvent.OnResetPerAppLimit -> if (!isCurrentlyLockedBySmartMode()) resetPerAppLimit(event.scope)
            AppsEvent.OnClearFilters -> {
                searchQuery.value = ""
                selectedCategory.value = AppCategory.ALL
                showModifiedOnly.value = false
            }

            AppsEvent.OnRetryLoad -> loadApps(forceRefresh = true)
        }
    }

    private fun handleFilterModeChange(mode: AppFilterMode) {
        if (!vpnStateHolder.connectionState.value.isActive) {
            routingDraft.value = null
            viewModelScope.launch { preferencesRepository.setFilterMode(mode) }
            return
        }
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val currentDraft = routingDraft.value ?: RoutingDraft(prefs.filterMode, prefs.selectedPackages)
            val next = currentDraft.copy(filterMode = mode)
            routingDraft.value = if (next.filterMode == prefs.filterMode && next.selectedPackages == prefs.selectedPackages) {
                null
            } else {
                next
            }
        }
    }

    private fun handleTogglePackageSelection(packageName: String) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            if (!vpnStateHolder.connectionState.value.isActive) {
                routingDraft.value = null
                val updatedSet = prefs.selectedPackages.toMutableSet().apply {
                    if (!add(packageName)) remove(packageName)
                }
                val nextMode = resolvePostSelectionFilterMode(prefs.filterMode, updatedSet)
                preferencesRepository.setFilterAndSelectedPackages(nextMode, updatedSet)
                return@launch
            }
            val currentDraft = routingDraft.value ?: RoutingDraft(prefs.filterMode, prefs.selectedPackages)
            val updatedSet = currentDraft.selectedPackages.toMutableSet().apply {
                if (!add(packageName)) remove(packageName)
            }
            val nextMode = resolvePostSelectionFilterMode(currentDraft.filterMode, updatedSet)
            val next = RoutingDraft(filterMode = nextMode, selectedPackages = updatedSet)
            routingDraft.value = if (next.filterMode == prefs.filterMode && next.selectedPackages == prefs.selectedPackages) {
                null
            } else {
                next
            }
        }
    }

    private fun handleStartSelectionModeWithPackage(packageName: String) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val effectiveMode = routingDraft.value?.filterMode ?: prefs.filterMode
            if (effectiveMode != AppFilterMode.ALL_APPS) {
                handleTogglePackageSelection(packageName)
                return@launch
            }
            if (!vpnStateHolder.connectionState.value.isActive) {
                routingDraft.value = null
                preferencesRepository.setFilterAndSelectedPackages(
                    mode = AppFilterMode.ONLY_SELECTED,
                    selectedPackages = setOf(packageName),
                )
                return@launch
            }
            val next = RoutingDraft(
                filterMode = AppFilterMode.ONLY_SELECTED,
                selectedPackages = setOf(packageName),
            )
            routingDraft.value = if (next.filterMode == prefs.filterMode && next.selectedPackages == prefs.selectedPackages) {
                null
            } else {
                next
            }
        }
    }

    private fun handleBatchTogglePackageSelection(packageNames: List<String>, select: Boolean) {
        if (packageNames.isEmpty()) return
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            if (!vpnStateHolder.connectionState.value.isActive) {
                routingDraft.value = null
                val updated = computeBatchPackageSelection(prefs.selectedPackages, packageNames, select)
                val nextMode = if (!select) resolvePostSelectionFilterMode(prefs.filterMode, updated) else prefs.filterMode
                preferencesRepository.setFilterAndSelectedPackages(nextMode, updated)
                return@launch
            }
            val currentDraft = routingDraft.value ?: RoutingDraft(prefs.filterMode, prefs.selectedPackages)
            val updatedSet = computeBatchPackageSelection(currentDraft.selectedPackages, packageNames, select)
            val nextMode = if (!select) resolvePostSelectionFilterMode(currentDraft.filterMode, updatedSet) else currentDraft.filterMode
            val next = RoutingDraft(filterMode = nextMode, selectedPackages = updatedSet)
            routingDraft.value = if (next.filterMode == prefs.filterMode && next.selectedPackages == prefs.selectedPackages) {
                null
            } else {
                next
            }
        }
    }

    private fun handleClearAllSelectedPackages() {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            if (!vpnStateHolder.connectionState.value.isActive) {
                routingDraft.value = null
                preferencesRepository.setFilterAndSelectedPackages(AppFilterMode.ALL_APPS, emptySet())
                return@launch
            }
            val next = RoutingDraft(filterMode = AppFilterMode.ALL_APPS, selectedPackages = emptySet())
            routingDraft.value = if (next.filterMode == prefs.filterMode && next.selectedPackages == prefs.selectedPackages) {
                null
            } else {
                next
            }
        }
    }

    private fun applyPendingRoutingChanges() {
        val draft = routingDraft.value ?: return
        routingDraft.value = null
        viewModelScope.launch {
            preferencesRepository.setFilterAndSelectedPackages(draft.filterMode, draft.selectedPackages)
        }
    }

    private fun targetAppsForCategory(category: AppCategory): List<AppInfo> {
        val loaded = (loadState.value as? LoadState.Loaded)?.apps ?: return emptyList()
        return loaded.filter { app ->
            category == AppCategory.ALL || categorizeApp(app) == category
        }
    }

    private fun handleQuickSelectCategory(category: AppCategory?, modifiedOnly: Boolean) {
        editorDraft.update { it.copy(isSelectionSheetOpen = false) }
        val loaded = (loadState.value as? LoadState.Loaded)?.apps ?: return
        val showOfflineSys = showOfflineSystemApps.value
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val customizedSet = prefs.allCustomizedAppPackages()
            val targets = loaded.filter { app ->
                val hasCustomRule = app.packageName in customizedSet
                if (modifiedOnly) {
                    hasCustomRule
                } else {
                    val appCat = categorizeApp(app)
                    val hiddenOffline = !showOfflineSys &&
                        appCat != AppCategory.SYSTEM &&
                        !hasCustomRule &&
                        app.isSystemApp &&
                        !app.hasInternetPermission
                    !hiddenOffline && (category == null || category == AppCategory.ALL || appCat == category)
                }
            }.map { it.packageName }

            if (targets.isEmpty()) return@launch

            if (modifiedOnly) {
                showModifiedOnly.value = true
            } else if (category != null) {
                showModifiedOnly.value = false
                selectedCategory.value = category
            }

            val effectiveMode = routingDraft.value?.filterMode ?: prefs.filterMode
            val targetMode = resolveQuickSelectMode(effectiveMode)
            if (!vpnStateHolder.connectionState.value.isActive) {
                routingDraft.value = null
                val base = if (effectiveMode == AppFilterMode.ALL_APPS) emptySet() else prefs.selectedPackages
                val updated = computeBatchPackageSelection(base, targets, select = true)
                preferencesRepository.setFilterAndSelectedPackages(targetMode, updated)
                return@launch
            }
            val currentDraft = routingDraft.value ?: RoutingDraft(prefs.filterMode, prefs.selectedPackages)
            val base = if (currentDraft.filterMode == AppFilterMode.ALL_APPS) emptySet() else currentDraft.selectedPackages
            val updated = computeBatchPackageSelection(base, targets, select = true)
            val next = RoutingDraft(filterMode = targetMode, selectedPackages = updated)
            routingDraft.value = if (next.filterMode == prefs.filterMode && next.selectedPackages == prefs.selectedPackages) {
                null
            } else {
                next
            }
        }
    }

    private fun handleBatchSetSelectedAppsSelection(
        selection: AppSpeedSelection,
        scope: AppRuleScope,
    ) {
        editorDraft.update { it.copy(isSelectionSheetOpen = false) }
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val selected = (routingDraft.value?.selectedPackages ?: prefs.selectedPackages).toList()
            if (selected.isEmpty()) return@launch
            if (selection == AppSpeedSelection.Blocked && selected.size > 1) {
                editorDraft.update {
                    it.copy(
                        pendingBatchBlock = PendingBatchBlock(
                            target = BatchTarget.SelectedApps,
                            affectedCount = selected.size,
                            scope = scope,
                        ),
                    )
                }
            } else {
                executeBatchPackagesSelection(selected, selection, BatchTarget.SelectedApps, scope)
            }
        }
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

    private fun executeBatchPackagesSelection(
        packageNames: List<String>,
        selection: AppSpeedSelection,
        target: BatchTarget,
        scope: AppRuleScope = AppRuleScope.ALL,
    ) {
        if (packageNames.isEmpty()) return
        val content = uiState.value as? AppsUiState.Content
        val effectiveScope = resolveUnlockedScope(scope, content?.lockedScope) ?: return
        val preserveMode = content?.isSmartModeStandby == true
        val updates = buildBatchLimitUpdates(packageNames, selection)
        viewModelScope.launch {
            val currentPrefs = preferencesRepository.preferencesFlow.first()
            lastBatchBackup = currentPrefs.perAppLimitsSnapshot()
            preferencesRepository.setPerAppLimitsBatch(
                updates = updates,
                scope = effectiveScope,
                preserveActiveSmartMode = preserveMode,
            )
            _effects.emit(AppsEffect.ShowBatchUndo(packageNames.size, target))
        }
    }

    internal fun categorizeApp(app: AppInfo): AppCategory {
        val pkg = app.packageName.lowercase()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && app.systemCategory != ApplicationInfo.CATEGORY_UNDEFINED) {
            when (app.systemCategory) {
                ApplicationInfo.CATEGORY_SOCIAL -> return AppCategory.SOCIAL
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_AUDIO,
                -> return AppCategory.MEDIA
                ApplicationInfo.CATEGORY_GAME -> return AppCategory.GAMES
                ApplicationInfo.CATEGORY_PRODUCTIVITY,
                ApplicationInfo.CATEGORY_MAPS,
                ApplicationInfo.CATEGORY_NEWS,
                -> return AppCategory.TOOLS
            }
        }

        if (app.isSystemApp && !pkg.contains("google") && !pkg.contains("chrome")) return AppCategory.SYSTEM

        return when {
            pkg.contains("whatsapp") || pkg.contains("telegram") || pkg.contains("instagram") ||
                pkg.contains("tiktok") || pkg.contains("facebook") || pkg.contains("twitter") ||
                pkg.contains("snapchat") || pkg.contains("discord") || pkg.contains("reddit") ||
                pkg.contains("signal") || pkg.contains("viber") || pkg.contains("threads") ||
                pkg.contains("messenger") -> AppCategory.SOCIAL

            pkg.contains("youtube") || pkg.contains("netflix") || pkg.contains("shahid") ||
                pkg.contains("spotify") || pkg.contains("twitch") || pkg.contains("music") ||
                pkg.contains("video") || pkg.contains("player") || pkg.contains("disney") ||
                pkg.contains("primevideo") -> AppCategory.MEDIA

            pkg.contains("game") || pkg.contains("pubg") || pkg.contains("freefire") ||
                pkg.contains("roblox") || pkg.contains("ludo") || pkg.contains("supercell") ||
                pkg.contains("clash") || pkg.contains("fifa") || pkg.contains("candy") -> AppCategory.GAMES

            pkg.contains("chrome") || pkg.contains("browser") || pkg.contains("firefox") ||
                pkg.contains("opera") || pkg.contains("drive") || pkg.contains("tool") -> AppCategory.TOOLS

            app.isSystemApp -> AppCategory.SYSTEM
            else -> AppCategory.TOOLS
        }
    }

    private fun loadApps(forceRefresh: Boolean = false) {
        loadState.value = LoadState.Loading
        viewModelScope.launch {
            appsRepository.loadLaunchableApps(forceRefresh = forceRefresh)
                .onSuccess { list -> loadState.value = LoadState.Loaded(list) }
                .onFailure { loadState.value = LoadState.Failed }
        }
    }

    private fun applyPerAppLimit(scope: AppRuleScope) {
        val current = uiState.value as? AppsUiState.Content ?: return
        val effectiveScope = resolveUnlockedScope(scope, current.lockedScope) ?: return
        val pkg = editorDraft.value.editingPackage ?: return
        val dlVal = editorDraft.value.dlInput.trim().replace(',', '.').toDoubleOrNull()
        val ulVal = editorDraft.value.ulInput.trim().replace(',', '.').toDoubleOrNull()
        if (dlVal == null || dlVal < 0.0 || ulVal == null || ulVal < 0.0) {
            editorDraft.update { it.copy(inputError = true) }
            return
        }

        val unit = current.preferredUnit
        val pair = LimitPair(
            downloadBytesPerSec = unit.toBytesPerSec(dlVal),
            uploadBytesPerSec = unit.toBytesPerSec(ulVal),
        )
        editorDraft.update {
            it.copy(editingPackage = null, dlInput = "", ulInput = "", inputError = false)
        }
        viewModelScope.launch {
            preferencesRepository.setPerAppLimit(
                packageName = pkg,
                limit = pair,
                scope = effectiveScope,
                preserveActiveSmartMode = current.isSmartModeStandby,
            )
        }
    }

    private fun resetPerAppLimit(scope: AppRuleScope) {
        val current = uiState.value as? AppsUiState.Content ?: return
        val effectiveScope = resolveUnlockedScope(scope, current.lockedScope) ?: return
        val pkg = editorDraft.value.editingPackage ?: return
        editorDraft.update {
            it.copy(editingPackage = null, dlInput = "", ulInput = "", inputError = false)
        }
        viewModelScope.launch {
            preferencesRepository.setPerAppLimit(
                packageName = pkg,
                limit = null,
                scope = effectiveScope,
                preserveActiveSmartMode = current.isSmartModeStandby,
            )
        }
    }

    private fun formatVal(bytesPerSec: Long, unit: SpeedUnit): String {
        if (bytesPerSec <= 0L) return "0"
        val v = unit.fromBytesPerSec(bytesPerSec)
        return if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.2f", v)
    }

    class Factory(
        private val appsRepository: InstalledAppsRepository,
        private val preferencesRepository: SpeedPreferencesRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AppsViewModel(appsRepository, preferencesRepository) as T
        }
    }
}
