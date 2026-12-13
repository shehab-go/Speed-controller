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
import com.shehabgo.speedinternet.core.model.AppThrottleRule
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import com.shehabgo.speedinternet.ui.components.mbpsToBytesPerSec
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

@Immutable
data class PendingBatchBlock(
    val category: AppCategory,
    val affectedCount: Int,
)

@Immutable
sealed interface AppsUiState {
    data object Loading : AppsUiState

    @Immutable
    data class Content(
        val apps: List<AppThrottleRule>,
        val filterMode: AppFilterMode,
        val selectedPackagesCount: Int,
        val pendingRoutingChangesCount: Int,
        val selectedCategory: AppCategory,
        val showModifiedOnly: Boolean,
        val modifiedCount: Int,
        val showOfflineSystemApps: Boolean = false,
        val searchQuery: String,
        val preferredUnit: SpeedUnit,
        val perAppCustomSupported: Boolean,
        val isBatchSheetOpen: Boolean,
        val pendingBatchBlock: PendingBatchBlock?,
        val isResetAllDialogOpen: Boolean,
        val editingRule: AppThrottleRule?,
        val dlInput: String,
        val ulInput: String,
        val inputError: Boolean,
    ) : AppsUiState

    @Immutable
    data class Empty(
        val filterMode: AppFilterMode,
        val selectedCategory: AppCategory = AppCategory.ALL,
        val searchQuery: String,
        val hasInstalledApps: Boolean,
    ) : AppsUiState

    data object Error : AppsUiState
}

sealed interface AppsEvent {
    data class OnSearchQueryChanged(val query: String) : AppsEvent
    data class OnCategoryChanged(val category: AppCategory) : AppsEvent
    data class OnToggleModifiedOnly(val enabled: Boolean) : AppsEvent
    data class OnToggleShowOfflineSystemApps(val enabled: Boolean) : AppsEvent
    data class OnFilterModeChanged(val mode: AppFilterMode) : AppsEvent
    data class OnTogglePackageSelection(val packageName: String) : AppsEvent
    data object OnApplyPendingRoutingChanges : AppsEvent
    data object OnDiscardPendingRoutingChanges : AppsEvent
    data class OnSetAppSpeedTier(val packageName: String, val dlMbps: Float, val ulMbps: Float) : AppsEvent
    data object OnOpenBatchSheet : AppsEvent
    data object OnDismissBatchSheet : AppsEvent
    data class OnBatchSetCategorySpeed(val category: AppCategory, val dlMbps: Float, val ulMbps: Float) : AppsEvent
    data object OnConfirmBatchBlock : AppsEvent
    data object OnDismissBatchBlock : AppsEvent
    data object OnUndoLastBatch : AppsEvent
    data object OnOpenResetAllDialog : AppsEvent
    data object OnDismissResetAllDialog : AppsEvent
    data object OnConfirmResetAll : AppsEvent
    data class OnOpenPerAppLimitEditor(val rule: AppThrottleRule) : AppsEvent
    data object OnDismissPerAppLimitEditor : AppsEvent
    data class OnDlInputChanged(val value: String) : AppsEvent
    data class OnUlInputChanged(val value: String) : AppsEvent
    data object OnApplyPerAppLimit : AppsEvent
    data object OnResetPerAppLimit : AppsEvent
    data object OnClearFilters : AppsEvent
    data object OnRetryLoad : AppsEvent
}

sealed interface AppsEffect {
    data class ShowBatchUndo(val count: Int, val category: AppCategory) : AppsEffect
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
        val isBatchSheetOpen: Boolean = false,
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
    )

    private var lastBatchBackup: Map<String, LimitPair>? = null

    private val _effects = MutableSharedFlow<AppsEffect>(extraBufferCapacity = 8)
    val effects: SharedFlow<AppsEffect> = _effects.asSharedFlow()

    private val perAppCustomSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    val uiState: StateFlow<AppsUiState> = combine(
        loadState,
        preferencesRepository.preferencesFlow,
        combine(searchQuery, selectedCategory, showModifiedOnly, showOfflineSystemApps) { q, c, m, s ->
            FilterInputs(q, c, m, s)
        },
        editorDraft,
        routingDraft,
    ) { load, prefs, filters, draft, rDraft ->
        val query = filters.query
        val category = filters.category
        val modifiedOnly = filters.modifiedOnly
        val showOfflineSys = filters.showOfflineSystem
        when (load) {
            LoadState.Loading -> AppsUiState.Loading
            LoadState.Failed -> AppsUiState.Error
            is LoadState.Loaded -> {
                val effectiveMode = rDraft?.filterMode ?: prefs.filterMode
                val effectiveSelected = rDraft?.selectedPackages ?: prefs.selectedPackages

                val pendingCount = if (rDraft == null) {
                    0
                } else {
                    val modeChanged = if (rDraft.filterMode != prefs.filterMode) 1 else 0
                    val added = (rDraft.selectedPackages - prefs.selectedPackages).size
                    val removed = (prefs.selectedPackages - rDraft.selectedPackages).size
                    modeChanged + added + removed
                }

                val installedPkgSet = load.apps.mapTo(HashSet(load.apps.size)) { it.packageName }
                val modifiedCount = prefs.perAppLimits.keys.count { it in installedPkgSet }

                val trimmed = query.trim().lowercase()
                val filtered = load.apps
                    .filter { app ->
                        val appCat = categorizeApp(app)
                        val hasCustomRule = app.packageName in prefs.perAppLimits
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
                        val custom = prefs.perAppLimits[app.packageName]
                        AppThrottleRule(
                            packageName = app.packageName,
                            uid = app.uid,
                            displayName = app.displayName,
                            isSystemApp = app.isSystemApp,
                            isSelected = app.packageName in effectiveSelected,
                            category = categorizeApp(app),
                            customDownloadBytesPerSec = custom?.downloadBytesPerSec,
                            customUploadBytesPerSec = custom?.uploadBytesPerSec,
                        )
                    }
                    .sortedWith(
                        compareByDescending<AppThrottleRule> { it.isBlocked || it.customDownloadBytesPerSec != null }
                            .thenBy { it.isSystemApp }
                            .thenBy { it.displayName.lowercase() },
                    )

                // Keep Content (with search bar & filters intact) even when filtered is empty,
                // so the user can edit their search query without losing context.
                val editingRule = draft.editingPackage?.let { pkg ->
                    filtered.firstOrNull { it.packageName == pkg }
                }
                AppsUiState.Content(
                    apps = filtered,
                    filterMode = effectiveMode,
                    selectedPackagesCount = effectiveSelected.size,
                    pendingRoutingChangesCount = pendingCount,
                    selectedCategory = category,
                    showModifiedOnly = modifiedOnly,
                    modifiedCount = modifiedCount,
                    showOfflineSystemApps = showOfflineSys,
                    searchQuery = query,
                    preferredUnit = prefs.preferredUnit,
                    perAppCustomSupported = perAppCustomSupported,
                    isBatchSheetOpen = draft.isBatchSheetOpen,
                    pendingBatchBlock = draft.pendingBatchBlock,
                    isResetAllDialogOpen = draft.isResetAllDialogOpen,
                    editingRule = editingRule,
                    dlInput = draft.dlInput,
                    ulInput = draft.ulInput,
                    inputError = draft.inputError,
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppsUiState.Loading,
    )

    init {
        loadApps()
    }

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
            AppsEvent.OnApplyPendingRoutingChanges -> applyPendingRoutingChanges()
            AppsEvent.OnDiscardPendingRoutingChanges -> routingDraft.value = null

            is AppsEvent.OnSetAppSpeedTier -> {
                viewModelScope.launch {
                    val pair = toLimitPair(event.dlMbps, event.ulMbps)
                    preferencesRepository.setPerAppLimit(event.packageName, pair)
                }
            }

            AppsEvent.OnOpenBatchSheet -> {
                editorDraft.update { it.copy(isBatchSheetOpen = true) }
            }

            AppsEvent.OnDismissBatchSheet -> {
                editorDraft.update { it.copy(isBatchSheetOpen = false) }
            }

            is AppsEvent.OnBatchSetCategorySpeed -> {
                editorDraft.update { it.copy(isBatchSheetOpen = false) }
                val targets = targetAppsForCategory(event.category)
                if (targets.isEmpty()) return
                if (event.dlMbps < 0f && targets.size > 1) {
                    // Require explicit confirmation before batch-blocking multiple apps
                    editorDraft.update {
                        it.copy(
                            pendingBatchBlock = PendingBatchBlock(
                                category = event.category,
                                affectedCount = targets.size,
                            ),
                        )
                    }
                } else {
                    executeBatchCategorySpeed(event.category, event.dlMbps, event.ulMbps)
                }
            }

            AppsEvent.OnConfirmBatchBlock -> {
                val pending = editorDraft.value.pendingBatchBlock ?: return
                editorDraft.update { it.copy(pendingBatchBlock = null) }
                executeBatchCategorySpeed(pending.category, -1f, -1f)
            }

            AppsEvent.OnDismissBatchBlock -> {
                editorDraft.update { it.copy(pendingBatchBlock = null) }
            }

            AppsEvent.OnUndoLastBatch -> {
                val backup = lastBatchBackup ?: return
                lastBatchBackup = null
                viewModelScope.launch {
                    preferencesRepository.replaceAllPerAppLimits(backup)
                }
            }

            AppsEvent.OnOpenResetAllDialog -> {
                editorDraft.update { it.copy(isResetAllDialogOpen = true) }
            }

            AppsEvent.OnDismissResetAllDialog -> {
                editorDraft.update { it.copy(isResetAllDialogOpen = false) }
            }

            AppsEvent.OnConfirmResetAll -> {
                editorDraft.update { it.copy(isResetAllDialogOpen = false) }
                viewModelScope.launch {
                    val current = preferencesRepository.preferencesFlow.first()
                    lastBatchBackup = current.perAppLimits
                    preferencesRepository.clearAllPerAppLimits()
                    showModifiedOnly.value = false
                    _effects.emit(AppsEffect.ShowResetDone)
                }
            }

            is AppsEvent.OnOpenPerAppLimitEditor -> {
                if (!perAppCustomSupported) return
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

            AppsEvent.OnApplyPerAppLimit -> applyPerAppLimit()
            AppsEvent.OnResetPerAppLimit -> resetPerAppLimit()
            AppsEvent.OnClearFilters -> {
                searchQuery.value = ""
                selectedCategory.value = AppCategory.ALL
                showModifiedOnly.value = false
            }

            AppsEvent.OnRetryLoad -> loadApps()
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
        if (!vpnStateHolder.connectionState.value.isActive) {
            routingDraft.value = null
            viewModelScope.launch { preferencesRepository.toggleSelectedPackage(packageName) }
            return
        }
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val currentDraft = routingDraft.value ?: RoutingDraft(prefs.filterMode, prefs.selectedPackages)
            val updatedSet = currentDraft.selectedPackages.toMutableSet().apply {
                if (!add(packageName)) remove(packageName)
            }
            val next = currentDraft.copy(selectedPackages = updatedSet)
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

    private fun executeBatchCategorySpeed(category: AppCategory, dlMbps: Float, ulMbps: Float) {
        val targets = targetAppsForCategory(category)
        if (targets.isEmpty()) return
        val limitPair = toLimitPair(dlMbps, ulMbps)
        viewModelScope.launch {
            val currentPrefs = preferencesRepository.preferencesFlow.first()
            lastBatchBackup = currentPrefs.perAppLimits
            val updates = targets.associate { it.packageName to limitPair }
            preferencesRepository.setPerAppLimitsBatch(updates)
            _effects.emit(AppsEffect.ShowBatchUndo(targets.size, category))
        }
    }

    private fun toLimitPair(dlMbps: Float, ulMbps: Float): LimitPair? = when {
        dlMbps < 0f -> LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED)
        dlMbps == 0f -> null
        else -> {
            val dlBps = mbpsToBytesPerSec(dlMbps)
            val ulBps = mbpsToBytesPerSec(ulMbps)
            LimitPair(dlBps, ulBps)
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

    private fun loadApps() {
        loadState.value = LoadState.Loading
        viewModelScope.launch {
            appsRepository.loadLaunchableApps()
                .onSuccess { list -> loadState.value = LoadState.Loaded(list) }
                .onFailure { loadState.value = LoadState.Failed }
        }
    }

    private fun applyPerAppLimit() {
        val current = uiState.value as? AppsUiState.Content ?: return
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
            preferencesRepository.setPerAppLimit(pkg, pair)
        }
    }

    private fun resetPerAppLimit() {
        val pkg = editorDraft.value.editingPackage ?: return
        editorDraft.update {
            it.copy(editingPackage = null, dlInput = "", ulInput = "", inputError = false)
        }
        viewModelScope.launch {
            preferencesRepository.setPerAppLimit(pkg, null)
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
