package com.shehabgo.speedinternet.feature.apps

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppFilterMode
import com.shehabgo.speedinternet.core.model.AppRuleScope
import com.shehabgo.speedinternet.core.model.AppThrottleRule
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.ui.components.DefaultStepperTiers
import com.shehabgo.speedinternet.ui.components.DsAlertVariant
import com.shehabgo.speedinternet.ui.components.DsChip
import com.shehabgo.speedinternet.ui.components.DsChipVariant
import com.shehabgo.speedinternet.ui.components.DsSegmentedPillRow
import com.shehabgo.speedinternet.ui.components.EmptyStateCard
import com.shehabgo.speedinternet.ui.components.ErrorActionBanner
import com.shehabgo.speedinternet.ui.components.PocketHairlineDivider
import com.shehabgo.speedinternet.ui.components.STEPPER_MBPS_BLOCKED
import com.shehabgo.speedinternet.ui.components.STEPPER_MBPS_UNLIMITED
import com.shehabgo.speedinternet.ui.components.ShimmerListPlaceholder
import com.shehabgo.speedinternet.ui.components.SignalStrengthBars
import com.shehabgo.speedinternet.ui.components.SmartModeLockedBanner
import com.shehabgo.speedinternet.ui.components.SmartModeStandbyBanner
import com.shehabgo.speedinternet.ui.components.SpeedGaugeTopHeader
import com.shehabgo.speedinternet.ui.components.SpeedTierStepperControls
import com.shehabgo.speedinternet.ui.components.TopFloatingAlertCard
import com.shehabgo.speedinternet.ui.components.formatStepperSpeedLabel
import com.shehabgo.speedinternet.ui.components.resolveSmartModeDisplayName
import com.shehabgo.speedinternet.ui.components.showTopAlert
import com.shehabgo.speedinternet.ui.theme.MotionTokens
import com.shehabgo.speedinternet.ui.theme.Radius300
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.Radius600
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.cardShadowColor
import com.shehabgo.speedinternet.ui.theme.isDarkSurface
import com.shehabgo.speedinternet.ui.theme.tactilePressScale

@Composable
fun AppsRoute(
    viewModel: AppsViewModel,
    appsRepository: InstalledAppsRepository,
    snackbarHostState: SnackbarHostState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onOpenSmartModeEditor: (modeId: String?) -> Unit = {},
) {
    val resources by rememberUpdatedState(LocalResources.current)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is AppsEffect.ShowBatchUndo -> {
                    val msg = when (val target = effect.target) {
                        is BatchTarget.Category -> {
                            val catRes = when (target.category) {
                                AppCategory.ALL -> R.string.category_all
                                AppCategory.SOCIAL -> R.string.category_social
                                AppCategory.MEDIA -> R.string.category_media
                                AppCategory.GAMES -> R.string.category_games
                                AppCategory.TOOLS -> R.string.category_tools
                                AppCategory.SYSTEM -> R.string.category_system
                            }
                            resources.getString(
                                R.string.snackbar_batch_applied,
                                effect.count,
                                resources.getString(catRes),
                            )
                        }
                        BatchTarget.SelectedApps -> {
                            resources.getString(
                                R.string.snackbar_batch_selected_applied,
                                effect.count,
                            )
                        }
                    }
                    val result = snackbarHostState.showTopAlert(
                        message = msg,
                        variant = DsAlertVariant.Success,
                        actionLabel = resources.getString(R.string.action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.onEvent(AppsEvent.OnUndoLastBatch)
                    }
                }

                AppsEffect.ShowResetDone -> {
                    val result = snackbarHostState.showTopAlert(
                        message = resources.getString(R.string.snackbar_apps_reset),
                        variant = DsAlertVariant.Info,
                        actionLabel = resources.getString(R.string.action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.onEvent(AppsEvent.OnUndoLastBatch)
                    }
                }
            }
        }
    }

    val contentState = uiState as? AppsUiState.Content
    val isEmptyOnlySelected = contentState?.filterMode == AppFilterMode.ONLY_SELECTED &&
        contentState.selectedPackagesCount == 0 &&
        !contentState.isSelectionSheetOpen
    LaunchedEffect(isEmptyOnlySelected) {
        if (isEmptyOnlySelected) {
            snackbarHostState.showTopAlert(
                message = resources.getString(R.string.apps_only_selected_empty_warning),
                variant = DsAlertVariant.Warning,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
        }
    }

    AppsScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        loadIcon = appsRepository::loadAppIcon,
        contentPadding = contentPadding,
        modifier = modifier,
        onOpenSmartModeEditor = onOpenSmartModeEditor,
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
// OptIn(ExperimentalMaterial3Api::class) is required for Material 3 ModalBottomSheet and SegmentedButton.
// Stable alternative: AlertDialog + FilterChip row.
@Composable
fun AppsScreen(
    uiState: AppsUiState,
    onEvent: (AppsEvent) -> Unit,
    loadIcon: suspend (String) -> ImageBitmap?,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onOpenSmartModeEditor: (modeId: String?) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme

    when (uiState) {
        AppsUiState.Loading -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(scheme.background)
                    .padding(contentPadding)
                    .padding(SpacingTokens.Spacing500),
            ) {
                ShimmerListPlaceholder(itemCount = 6)
            }
        }

        AppsUiState.Error -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(scheme.background)
                    .padding(contentPadding)
                    .padding(SpacingTokens.Spacing500),
            ) {
                ErrorActionBanner(
                    message = stringResource(R.string.apps_error_title),
                    actionLabel = stringResource(R.string.action_retry),
                    onActionClick = { onEvent(AppsEvent.OnRetryLoad) },
                )
            }
        }

        is AppsUiState.Empty -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(scheme.background)
                    .padding(contentPadding)
                    .padding(SpacingTokens.Spacing500),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EmptyStateCard(
                    iconRes = R.drawable.ic_apps,
                    title = stringResource(R.string.apps_empty_title),
                    description = stringResource(R.string.apps_empty_desc),
                    actionLabel = stringResource(R.string.action_clear_filter),
                    onActionClick = { onEvent(AppsEvent.OnClearFilters) },
                )
            }
        }

        is AppsUiState.Content -> {
            val filterModes = remember {
                listOf(
                    AppFilterMode.ALL_APPS to R.string.apps_filter_all,
                    AppFilterMode.ONLY_SELECTED to R.string.apps_filter_only,
                    AppFilterMode.EXCLUDE_SELECTED to R.string.apps_filter_exclude,
                )
            }

            val layoutDirection = LocalLayoutDirection.current
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(scheme.background),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = contentPadding.calculateTopPadding(),
                            start = contentPadding.calculateStartPadding(layoutDirection),
                            end = contentPadding.calculateEndPadding(layoutDirection),
                        ),
                    contentPadding = PaddingValues(
                        start = SpacingTokens.Spacing500,
                        end = SpacingTokens.Spacing500,
                        top = SpacingTokens.Spacing200 + if (uiState.pendingRoutingChangesCount > 0) 76.dp else 0.dp,
                        bottom = contentPadding.calculateBottomPadding() + SpacingTokens.Spacing700,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                item(key = "apps_controls_header", contentType = "header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SpeedGaugeTopHeader(
                            title = stringResource(R.string.nav_apps),
                            trailingIconRes = R.drawable.ic_tune,
                            trailingContentDescription = stringResource(R.string.apps_advanced_filters_title),
                            trailingIconTint = if (uiState.filterMode != AppFilterMode.ALL_APPS || uiState.showOfflineSystemApps) {
                                scheme.accentForeground
                            } else {
                                scheme.onSurfaceVariant
                            },
                            onTrailingClick = { onEvent(AppsEvent.OnOpenSelectionSheet) },
                        )

                        val activeModeName = resolveSmartModeDisplayName(
                            activeModeId = uiState.activeModeId,
                            activeScenario = uiState.activeScenario,
                            customModeName = uiState.activeCustomModeName,
                        )
                        if (activeModeName != null && uiState.isLockedOnCurrentTransport) {
                            SmartModeLockedBanner(
                                modeName = activeModeName,
                                description = stringResource(R.string.smart_mode_locked_apps_desc),
                                onEditMode = {
                                    onOpenSmartModeEditor(uiState.activeModeId ?: uiState.activeScenario?.name)
                                },
                                onSwitchToAuto = {
                                    onEvent(AppsEvent.OnRestoreAutoMode)
                                },
                            )
                        } else if (activeModeName != null && uiState.isSmartModeStandby) {
                            val standbyDesc = when (uiState.activeModeScope) {
                                AppRuleScope.WIFI -> stringResource(R.string.smart_mode_standby_wifi_only)
                                AppRuleScope.CELLULAR -> stringResource(R.string.smart_mode_standby_cellular_only)
                                AppRuleScope.ALL -> stringResource(R.string.smart_mode_locked_apps_desc)
                            }
                            SmartModeStandbyBanner(
                                modeName = activeModeName,
                                scopeDescription = standbyDesc,
                                onEditMode = {
                                    onOpenSmartModeEditor(uiState.activeModeId ?: uiState.activeScenario?.name)
                                },
                                onDisableMode = {
                                    onEvent(AppsEvent.OnRestoreAutoMode)
                                },
                            )
                        }

                        // Contextual batch selection bar whenever Only Selected / Exclude mode is active
                        AnimatedVisibility(
                            visible = uiState.filterMode != AppFilterMode.ALL_APPS,
                            enter = expandVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeIn(tween(180)),
                            exit = shrinkVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeOut(tween(140)),
                        ) {
                            val activeCategoryName = when (uiState.selectedCategory) {
                                AppCategory.ALL -> stringResource(R.string.category_all)
                                AppCategory.SOCIAL -> stringResource(R.string.category_social)
                                AppCategory.MEDIA -> stringResource(R.string.category_media)
                                AppCategory.GAMES -> stringResource(R.string.category_games)
                                AppCategory.TOOLS -> stringResource(R.string.category_tools)
                                AppCategory.SYSTEM -> stringResource(R.string.category_system)
                            }
                            val visiblePackages = remember(uiState.apps) {
                                uiState.apps.map { it.packageName }
                            }
                            BatchSelectionScopeBar(
                                filterMode = uiState.filterMode,
                                totalSelectedCount = uiState.selectedPackagesCount,
                                visibleCount = uiState.apps.size,
                                visibleSelectedCount = uiState.visibleSelectedCount,
                                perAppCustomSupported = uiState.perAppCustomSupported,
                                hasSearchQuery = uiState.searchQuery.isNotBlank(),
                                showModifiedOnly = uiState.showModifiedOnly,
                                selectedCategory = uiState.selectedCategory,
                                activeCategoryName = activeCategoryName,
                                onOpenSelectionSheet = { onEvent(AppsEvent.OnOpenSelectionSheet) },
                                onToggleVisibleBatch = { shouldSelect ->
                                    onEvent(
                                        AppsEvent.OnBatchTogglePackageSelection(
                                            packageNames = visiblePackages,
                                            select = shouldSelect,
                                        ),
                                    )
                                },
                                onSwitchToAll = { onEvent(AppsEvent.OnClearAllSelectedPackages) },
                            )
                        }

                        AppSearchField(
                            query = uiState.searchQuery,
                            onQueryChange = { onEvent(AppsEvent.OnSearchQueryChanged(it)) },
                        )

                        CategoryTabsRow(
                            selectedCategory = uiState.selectedCategory,
                            showModifiedOnly = uiState.showModifiedOnly,
                            modifiedCount = uiState.modifiedCount,
                            onCategorySelected = { onEvent(AppsEvent.OnCategoryChanged(it)) },
                            onToggleModifiedOnly = { onEvent(AppsEvent.OnToggleModifiedOnly(it)) },
                        )

                        AnimatedVisibility(
                            visible = !uiState.isLockedBySmartMode &&
                                uiState.perAppCustomSupported &&
                                !uiState.showModifiedOnly &&
                                uiState.selectedCategory != AppCategory.ALL,
                            enter = expandVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeIn(tween(180)),
                            exit = shrinkVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeOut(tween(140)),
                        ) {
                            CategoryBatchActionCard(
                                category = uiState.selectedCategory,
                                lockedScope = uiState.lockedScope,
                                onBatchSelect = { selection, scope ->
                                    onEvent(
                                        AppsEvent.OnBatchSetCategorySelection(
                                            uiState.selectedCategory,
                                            selection,
                                            scope,
                                        ),
                                    )
                                },
                            )
                        }

                        // On Android 7-9 (where per-app speed caps aren't available), keep routing mode inline
                        if (!uiState.perAppCustomSupported) {
                            DsSegmentedPillRow(
                                items = filterModes.map { (mode, res) -> mode to stringResource(res) },
                                selectedItem = uiState.filterMode,
                                onSelect = { onEvent(AppsEvent.OnFilterModeChanged(it)) },
                            )
                        }
                    }
                }

                if (uiState.apps.isEmpty()) {
                    item(key = "apps_empty_inline", contentType = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = SpacingTokens.Spacing600),
                            contentAlignment = Alignment.Center,
                        ) {
                            EmptyStateCard(
                                iconRes = R.drawable.ic_apps,
                                title = stringResource(R.string.apps_empty_title),
                                description = stringResource(R.string.apps_empty_desc),
                                actionLabel = stringResource(R.string.action_clear_filter),
                                onActionClick = { onEvent(AppsEvent.OnClearFilters) },
                            )
                        }
                    }
                } else {
                    items(
                        items = uiState.apps,
                        key = { rule -> rule.packageName },
                        contentType = { "app_rule_item" },
                    ) { rule ->
                        AppFloatingPillRow(
                            rule = rule,
                            filterMode = uiState.filterMode,
                            preferredUnit = uiState.preferredUnit,
                            currentTransport = uiState.currentTransport,
                            perAppCustomSupported = uiState.perAppCustomSupported,
                            loadIcon = loadIcon,
                            onToggleSelection = {
                                onEvent(AppsEvent.OnTogglePackageSelection(rule.packageName))
                            },
                            onLongPressSelect = {
                                onEvent(AppsEvent.OnStartSelectionModeWithPackage(rule.packageName))
                            },
                            onQuickBadgeClick = {
                                if (!uiState.isLockedBySmartMode) {
                                    onEvent(AppsEvent.OnOpenPerAppLimitEditor(rule))
                                }
                            },
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(180),
                                placementSpec = MotionTokens.SpatialOffsetSpring,
                                fadeOutSpec = tween(140),
                            ),
                        )
                    }
                }
            }

                // Pinned top floating bar for pending routing changes so it stays reachable while scrolling
                AnimatedVisibility(
                    visible = uiState.pendingRoutingChangesCount > 0,
                    enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(180)),
                    exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(150)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(
                            top = contentPadding.calculateTopPadding() + 10.dp,
                            start = contentPadding.calculateStartPadding(layoutDirection) + 16.dp,
                            end = contentPadding.calculateEndPadding(layoutDirection) + 16.dp,
                        ),
                ) {
                    TopFloatingAlertCard(
                        message = stringResource(R.string.apps_pending_changes_fmt, uiState.pendingRoutingChangesCount),
                        variant = DsAlertVariant.Info,
                        actionLabel = stringResource(R.string.apps_apply_changes_btn),
                        onAction = { onEvent(AppsEvent.OnApplyPendingRoutingChanges) },
                        onDismiss = { onEvent(AppsEvent.OnDiscardPendingRoutingChanges) },
                    )
                }
            }

            uiState.editingRule?.let { app ->
                QuickSpeedPickerSheet(
                    appName = app.displayName,
                    currentDlBps = app.customDownloadBytesPerSec,
                    isUnlimitedOverride = app.isUnlimitedOverride,
                    isBlocked = app.isBlocked,
                    unifiedLimit = app.unifiedLimit,
                    wifiLimit = app.wifiLimit,
                    cellularLimit = app.cellularLimit,
                    currentTransport = uiState.currentTransport,
                    lockedScope = uiState.lockedScope,
                    unit = uiState.preferredUnit,
                    dlInput = uiState.dlInput,
                    ulInput = uiState.ulInput,
                    hasError = uiState.inputError,
                    onSelect = { selection, scope ->
                        onEvent(AppsEvent.OnSetAppSpeedSelection(app.packageName, selection, scope))
                        onEvent(AppsEvent.OnDismissPerAppLimitEditor)
                    },
                    onDlChanged = { onEvent(AppsEvent.OnDlInputChanged(it)) },
                    onUlChanged = { onEvent(AppsEvent.OnUlInputChanged(it)) },
                    onApplyManual = { scope -> onEvent(AppsEvent.OnApplyPerAppLimit(scope)) },
                    onDismiss = { onEvent(AppsEvent.OnDismissPerAppLimitEditor) },
                )
            }

            uiState.pendingBatchBlock?.let { pending ->
                val blockDesc = when (val target = pending.target) {
                    is BatchTarget.Category -> {
                        val catName = when (target.category) {
                            AppCategory.ALL -> stringResource(R.string.category_all)
                            AppCategory.SOCIAL -> stringResource(R.string.category_social)
                            AppCategory.MEDIA -> stringResource(R.string.category_media)
                            AppCategory.GAMES -> stringResource(R.string.category_games)
                            AppCategory.TOOLS -> stringResource(R.string.category_tools)
                            AppCategory.SYSTEM -> stringResource(R.string.category_system)
                        }
                        stringResource(R.string.apps_batch_block_confirm_desc, pending.affectedCount, catName)
                    }
                    BatchTarget.SelectedApps -> {
                        stringResource(R.string.apps_batch_block_selected_desc, pending.affectedCount)
                    }
                }
                AlertDialog(
                    onDismissRequest = { onEvent(AppsEvent.OnDismissBatchBlock) },
                    shape = Radius600,
                    containerColor = scheme.surface,
                    title = {
                        Text(
                            text = stringResource(R.string.apps_batch_block_confirm_title, pending.affectedCount),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    text = {
                        Text(
                            text = blockDesc,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = { onEvent(AppsEvent.OnConfirmBatchBlock) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = scheme.error,
                                contentColor = scheme.onError,
                            ),
                            shape = Radius400,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.action_confirm_block))
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { onEvent(AppsEvent.OnDismissBatchBlock) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    },
                )
            }

            if (uiState.isSelectionSheetOpen) {
                AppSelectionBottomSheet(
                    filterMode = uiState.filterMode,
                    selectedCount = uiState.selectedPackagesCount,
                    modifiedCount = uiState.modifiedCount,
                    categoryCounts = uiState.categoryCounts,
                    perAppCustomSupported = uiState.perAppCustomSupported,
                    showOfflineSystemApps = uiState.showOfflineSystemApps,
                    lockedScope = uiState.lockedScope,
                    filterModes = filterModes,
                    onFilterModeChange = { onEvent(AppsEvent.OnFilterModeChanged(it)) },
                    onBatchApplyToSelected = { selection, scope ->
                        onEvent(AppsEvent.OnBatchSetSelectedAppsSelection(selection, scope))
                    },
                    onQuickSelectCategory = { cat, modOnly ->
                        onEvent(AppsEvent.OnQuickSelectCategory(cat, modOnly))
                    },
                    onClearSelection = {
                        onEvent(AppsEvent.OnDismissSelectionSheet)
                        onEvent(AppsEvent.OnClearAllSelectedPackages)
                    },
                    onToggleOfflineSystemApps = { onEvent(AppsEvent.OnToggleShowOfflineSystemApps(it)) },
                    onResetAllCustomLimits = {
                        onEvent(AppsEvent.OnDismissSelectionSheet)
                        onEvent(AppsEvent.OnOpenResetAllDialog)
                    },
                    onDismiss = { onEvent(AppsEvent.OnDismissSelectionSheet) },
                )
            }

            if (uiState.isResetAllDialogOpen) {
                AlertDialog(
                    onDismissRequest = { onEvent(AppsEvent.OnDismissResetAllDialog) },
                    shape = Radius600,
                    containerColor = scheme.surface,
                    title = {
                        Text(
                            text = stringResource(R.string.apps_reset_all_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.apps_reset_all_desc),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = { onEvent(AppsEvent.OnConfirmResetAll) },
                            shape = Radius400,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.action_reset))
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { onEvent(AppsEvent.OnDismissResetAllDialog) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun CategoryTabsRow(
    selectedCategory: AppCategory,
    showModifiedOnly: Boolean,
    modifiedCount: Int,
    onCategorySelected: (AppCategory) -> Unit,
    onToggleModifiedOnly: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val categories = remember {
        listOf(
            AppCategory.ALL to R.string.category_all,
            AppCategory.SOCIAL to R.string.category_social,
            AppCategory.MEDIA to R.string.category_media,
            AppCategory.GAMES to R.string.category_games,
            AppCategory.TOOLS to R.string.category_tools,
            AppCategory.SYSTEM to R.string.category_system,
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (modifiedCount > 0) {
            DsChip(
                label = stringResource(R.string.category_modified, modifiedCount),
                onClick = { onToggleModifiedOnly(!showModifiedOnly) },
                variant = if (showModifiedOnly) DsChipVariant.Selected else DsChipVariant.Warning,
            )
        }
        categories.forEach { (cat, labelRes) ->
            val isSelected = !showModifiedOnly && cat == selectedCategory
            DsChip(
                label = stringResource(labelRes),
                onClick = { onCategorySelected(cat) },
                variant = if (isSelected) DsChipVariant.Selected else DsChipVariant.Default,
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else null,
            )
        }
    }
}

@Composable
private fun CategoryBatchActionCard(
    category: AppCategory,
    onBatchSelect: (AppSpeedSelection, AppRuleScope) -> Unit,
    modifier: Modifier = Modifier,
    lockedScope: AppRuleScope? = null,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.cardShadowColor()
    val openLabel = stringResource(R.string.stepper_open)
    var batchDlMbps by remember(category) { mutableFloatStateOf(1f) }
    var batchUlMbps by remember(category) { mutableFloatStateOf(0.5f) }
    val defaultScope = when (lockedScope) {
        AppRuleScope.WIFI -> AppRuleScope.CELLULAR
        AppRuleScope.CELLULAR -> AppRuleScope.WIFI
        else -> AppRuleScope.ALL
    }
    var batchScope by remember(category, lockedScope) { mutableStateOf(defaultScope) }

    val categoryName = when (category) {
        AppCategory.ALL -> stringResource(R.string.category_all)
        AppCategory.SOCIAL -> stringResource(R.string.category_social)
        AppCategory.MEDIA -> stringResource(R.string.category_media)
        AppCategory.GAMES -> stringResource(R.string.category_games)
        AppCategory.TOOLS -> stringResource(R.string.category_tools)
        AppCategory.SYSTEM -> stringResource(R.string.category_system)
    }
    val selectedSpeedLabel = formatStepperSpeedLabel(batchDlMbps, openLabel)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = SpacingTokens.CardElevation,
                shape = Radius500,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            ),
        shape = Radius500,
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_speed),
                        contentDescription = null,
                        tint = scheme.accentForeground,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.batch_action_title, categoryName),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stringResource(R.string.batch_action_hint),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            val batchScopeItems = when (lockedScope) {
                AppRuleScope.WIFI -> listOf(AppRuleScope.CELLULAR to stringResource(R.string.rule_scope_cellular))
                AppRuleScope.CELLULAR -> listOf(AppRuleScope.WIFI to stringResource(R.string.rule_scope_wifi))
                else -> listOf(
                    AppRuleScope.ALL to stringResource(R.string.rule_scope_all),
                    AppRuleScope.WIFI to stringResource(R.string.rule_scope_wifi),
                    AppRuleScope.CELLULAR to stringResource(R.string.rule_scope_cellular),
                )
            }
            if (batchScopeItems.size > 1) {
                DsSegmentedPillRow(
                    items = batchScopeItems,
                    selectedItem = batchScope,
                    onSelect = { batchScope = it },
                )
            }

            SpeedTierStepperControls(
                currentDlMbps = batchDlMbps,
                onSpeedChange = { dl, ul ->
                    batchDlMbps = dl
                    batchUlMbps = ul
                },
                onDraggingSpeedPreview = { dl, ul ->
                    batchDlMbps = dl
                    batchUlMbps = ul
                },
                tiers = DefaultStepperTiers,
                compact = true,
                showDescription = false,
            )

            val batchBtnBg by animateColorAsState(
                targetValue = when {
                    batchDlMbps < 0f -> scheme.error
                    batchDlMbps == 0f -> scheme.tertiary
                    else -> scheme.primary
                },
                animationSpec = tween(180),
                label = "catBatchBtnBg",
            )
            val batchBtnFg by animateColorAsState(
                targetValue = when {
                    batchDlMbps < 0f -> scheme.onError
                    batchDlMbps == 0f -> scheme.onTertiary
                    else -> scheme.onPrimary
                },
                animationSpec = tween(180),
                label = "catBatchBtnFg",
            )
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBatchSelect(stepperMbpsToAppSpeedSelection(batchDlMbps, batchUlMbps), batchScope)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = batchBtnBg,
                    contentColor = batchBtnFg,
                ),
                shape = Radius400,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
            ) {
                Text(
                    text = if (batchDlMbps < 0f) {
                        stringResource(R.string.action_block_internet)
                    } else {
                        stringResource(R.string.action_apply_speed_fmt, selectedSpeedLabel)
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val isDark = scheme.isDarkSurface
            val unlimitedInk = if (isDark) scheme.onTertiaryContainer else scheme.tertiary
            val blockedInk = if (isDark) scheme.onErrorContainer else scheme.error
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val autoInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSelect(AppSpeedSelection.FollowGlobal, batchScope)
                    },
                    interactionSource = autoInteraction,
                    shape = Radius400,
                    color = scheme.surfaceContainer,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .tactilePressScale(autoInteraction, pressedScale = 0.94f),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.tier_default_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val openInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSelect(AppSpeedSelection.Unlimited, batchScope)
                    },
                    interactionSource = openInteraction,
                    shape = Radius400,
                    color = scheme.tertiaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .tactilePressScale(openInteraction, pressedScale = 0.94f),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.tier_unlimited_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = unlimitedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val blockInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSelect(AppSpeedSelection.Blocked, batchScope)
                    },
                    interactionSource = blockInteraction,
                    shape = Radius400,
                    color = scheme.errorContainer,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .tactilePressScale(blockInteraction, pressedScale = 0.94f),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.tier_blocked_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = blockedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickSpeedPickerSheet(
    appName: String,
    currentDlBps: Long?,
    isUnlimitedOverride: Boolean,
    isBlocked: Boolean,
    unit: SpeedUnit,
    dlInput: String,
    ulInput: String,
    hasError: Boolean,
    onSelect: (AppSpeedSelection, AppRuleScope) -> Unit,
    onDlChanged: (String) -> Unit,
    onUlChanged: (String) -> Unit,
    onApplyManual: (AppRuleScope) -> Unit,
    onDismiss: () -> Unit,
    unifiedLimit: LimitPair? = null,
    wifiLimit: LimitPair? = null,
    cellularLimit: LimitPair? = null,
    currentTransport: NetworkTransport = NetworkTransport.WIFI,
    lockedScope: AppRuleScope? = null,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.isDarkSurface
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showManualInput by remember { mutableStateOf(false) }
    val suffix = when (unit) {
        SpeedUnit.KB_PER_SEC -> "KB/s"
        SpeedUnit.MB_PER_SEC -> "MB/s"
        SpeedUnit.MBPS -> "Mbps"
    }
    val openLabel = stringResource(R.string.stepper_open)
    val blockedLabel = stringResource(R.string.stepper_blocked)

    val hasSplit = wifiLimit != null || cellularLimit != null
    var selectedScope by remember(appName, hasSplit, currentTransport, lockedScope) {
        mutableStateOf(
            when (lockedScope) {
                AppRuleScope.WIFI -> AppRuleScope.CELLULAR
                AppRuleScope.CELLULAR -> AppRuleScope.WIFI
                else -> if (hasSplit) {
                    if (currentTransport == NetworkTransport.CELLULAR) AppRuleScope.CELLULAR else AppRuleScope.WIFI
                } else {
                    AppRuleScope.ALL
                }
            },
        )
    }

    val effectiveUnified = unifiedLimit ?: if (!hasSplit && (currentDlBps != null || isBlocked || isUnlimitedOverride)) {
        when {
            isBlocked -> LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED)
            isUnlimitedOverride -> LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED)
            else -> LimitPair(currentDlBps ?: 0L, ((currentDlBps ?: 0L) * 0.5).toLong())
        }
    } else {
        null
    }
    val scopeLimit: LimitPair? = when (selectedScope) {
        AppRuleScope.ALL -> effectiveUnified
        AppRuleScope.WIFI -> wifiLimit ?: effectiveUnified
        AppRuleScope.CELLULAR -> cellularLimit ?: effectiveUnified
    }
    val scopeIsBlocked = scopeLimit != null &&
        (scopeLimit.downloadBytesPerSec == SpeedUnit.BLOCKED || scopeLimit.uploadBytesPerSec == SpeedUnit.BLOCKED)
    val scopeIsUnlimited = scopeLimit != null &&
        scopeLimit.downloadBytesPerSec == SpeedUnit.UNLIMITED &&
        scopeLimit.uploadBytesPerSec == SpeedUnit.UNLIMITED
    val scopeDlBps = scopeLimit?.downloadBytesPerSec?.takeIf { !scopeIsBlocked && !scopeIsUnlimited }
    val isGlobalSelected = scopeLimit == null

    val initialDlMbps = remember(scopeDlBps, scopeIsBlocked, scopeIsUnlimited) {
        when {
            scopeIsBlocked -> STEPPER_MBPS_BLOCKED
            scopeIsUnlimited -> STEPPER_MBPS_UNLIMITED
            scopeDlBps != null && scopeDlBps > 0L -> (scopeDlBps / 125_000f).coerceIn(0.3f, 100f)
            else -> 1f
        }
    }
    var draftDlMbps by remember(appName, selectedScope, scopeLimit) { mutableFloatStateOf(initialDlMbps) }
    var draftUlMbps by remember(appName, selectedScope, scopeLimit) {
        mutableFloatStateOf(if (initialDlMbps > 0f) initialDlMbps * 0.5f else initialDlMbps)
    }

    val draftLabel = formatStepperSpeedLabel(draftDlMbps, openLabel, blockedLabel)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.background,
        contentColor = scheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_apps),
                        contentDescription = null,
                        tint = scheme.accentForeground,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appName,
                        style = MaterialTheme.typography.titleLarge,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.quick_picker_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            PocketHairlineDivider()

            // Per-Network Rule Scope: All Networks · Wi-Fi · Mobile Data (constrained if one scope is locked)
            val pickerScopeItems = when (lockedScope) {
                AppRuleScope.WIFI -> listOf(
                    AppRuleScope.CELLULAR to (stringResource(R.string.rule_scope_cellular) + if (cellularLimit != null) " •" else ""),
                )
                AppRuleScope.CELLULAR -> listOf(
                    AppRuleScope.WIFI to (stringResource(R.string.rule_scope_wifi) + if (wifiLimit != null) " •" else ""),
                )
                else -> listOf(
                    AppRuleScope.ALL to stringResource(R.string.rule_scope_all),
                    AppRuleScope.WIFI to (stringResource(R.string.rule_scope_wifi) + if (wifiLimit != null) " •" else ""),
                    AppRuleScope.CELLULAR to (stringResource(R.string.rule_scope_cellular) + if (cellularLimit != null) " •" else ""),
                )
            }
            if (pickerScopeItems.size > 1) {
                DsSegmentedPillRow(
                    items = pickerScopeItems,
                    selectedItem = selectedScope,
                    onSelect = { selectedScope = it },
                )
            }

            // Quick Mode Row: Auto (Follow Global) · Open ∞ (Unlimited) · Block
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val unlimitedInk = if (isDark) scheme.onTertiaryContainer else scheme.tertiary
                val destructiveInk = if (isDark) scheme.onErrorContainer else scheme.error

                QuickModeOptionPill(
                    label = stringResource(R.string.tier_default_title),
                    iconRes = R.drawable.ic_wifi,
                    selected = isGlobalSelected,
                    selectedBg = scheme.primaryContainer,
                    selectedInk = scheme.accentForeground,
                    idleInk = scheme.onSurface,
                    idleIconTint = scheme.onSurfaceVariant,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(AppSpeedSelection.FollowGlobal, selectedScope)
                    },
                    modifier = Modifier.weight(1f),
                )

                QuickModeOptionPill(
                    label = stringResource(R.string.tier_unlimited_title),
                    iconRes = R.drawable.ic_speed,
                    selected = scopeIsUnlimited,
                    selectedBg = scheme.tertiaryContainer,
                    selectedInk = unlimitedInk,
                    idleInk = unlimitedInk,
                    idleIconTint = unlimitedInk,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(AppSpeedSelection.Unlimited, selectedScope)
                    },
                    modifier = Modifier.weight(1f),
                )

                QuickModeOptionPill(
                    label = stringResource(R.string.tier_blocked_title),
                    iconRes = R.drawable.ic_close,
                    selected = scopeIsBlocked,
                    selectedBg = scheme.errorContainer,
                    selectedInk = destructiveInk,
                    idleInk = destructiveInk,
                    idleIconTint = destructiveInk,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(AppSpeedSelection.Blocked, selectedScope)
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            // Full Progressive 300 Kbps – 100 Mbps Stepper & Interactive Slider
            Surface(
                shape = Radius500,
                color = scheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.quick_picker_custom_scale_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurfaceVariant,
                    )

                    SpeedTierStepperControls(
                        currentDlMbps = draftDlMbps,
                        onSpeedChange = { dl, ul ->
                            draftDlMbps = dl
                            draftUlMbps = ul
                        },
                        onDraggingSpeedPreview = { dl, ul ->
                            draftDlMbps = dl
                            draftUlMbps = ul
                        },
                        tiers = DefaultStepperTiers,
                        compact = true,
                        showDescription = true,
                    )

                    val applyBtnBg by animateColorAsState(
                        targetValue = when {
                            draftDlMbps < 0f -> scheme.error
                            draftDlMbps == 0f -> scheme.tertiary
                            else -> scheme.primary
                        },
                        animationSpec = tween(180),
                        label = "pickerApplyBtnBg",
                    )
                    val applyBtnFg by animateColorAsState(
                        targetValue = when {
                            draftDlMbps < 0f -> scheme.onError
                            draftDlMbps == 0f -> scheme.onTertiary
                            else -> scheme.onPrimary
                        },
                        animationSpec = tween(180),
                        label = "pickerApplyBtnFg",
                    )
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(stepperMbpsToAppSpeedSelection(draftDlMbps, draftUlMbps), selectedScope)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = applyBtnBg,
                            contentColor = applyBtnFg,
                        ),
                        shape = Radius400,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize(),
                    ) {
                        Text(
                            text = if (draftDlMbps < 0f) {
                                stringResource(R.string.action_block_internet)
                            } else {
                                stringResource(R.string.action_apply_speed_fmt, draftLabel)
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            TextButton(
                onClick = { showManualInput = !showManualInput },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
            ) {
                Text(
                    text = stringResource(R.string.label_advanced_manual_input),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.accentForeground,
                )
            }

            AnimatedVisibility(visible = showManualInput) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.custom_speed_zero_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    val borderlessInputColors = TextFieldDefaults.colors(
                        focusedContainerColor = scheme.surfaceContainer,
                        unfocusedContainerColor = scheme.surfaceContainer,
                        errorContainerColor = scheme.errorContainer.copy(alpha = 0.45f),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        errorIndicatorColor = Color.Transparent,
                        focusedTextColor = scheme.onSurface,
                        unfocusedTextColor = scheme.onSurface,
                    )
                    TextField(
                        value = dlInput,
                        onValueChange = onDlChanged,
                        label = { Text(stringResource(R.string.custom_speed_dl_label)) },
                        suffix = { Text(suffix) },
                        isError = hasError,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = Radius400,
                        colors = borderlessInputColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextField(
                        value = ulInput,
                        onValueChange = onUlChanged,
                        label = { Text(stringResource(R.string.custom_speed_ul_label)) },
                        suffix = { Text(suffix) },
                        isError = hasError,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = Radius400,
                        colors = borderlessInputColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (hasError) {
                        Text(
                            text = stringResource(R.string.custom_speed_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.error,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onApplyManual(selectedScope) },
                            shape = Radius400,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.action_apply))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AppSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.cardShadowColor()

    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = stringResource(R.string.apps_search_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.action_clear_filter),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
        } else null,
        shape = Radius400,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = scheme.surface,
            unfocusedContainerColor = scheme.surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            focusedTextColor = scheme.onSurface,
            unfocusedTextColor = scheme.onSurface,
        ),
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = SpacingTokens.IconElevation,
                shape = Radius400,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            ),
    )
}

@Composable
private fun QuickModeOptionPill(
    label: String,
    iconRes: Int,
    selected: Boolean,
    selectedBg: Color,
    selectedInk: Color,
    idleInk: Color,
    idleIconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) selectedBg else scheme.surface,
        animationSpec = tween(180),
        label = "quickModeBg",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) selectedInk else idleInk,
        animationSpec = tween(180),
        label = "quickModeText",
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) selectedInk else idleIconTint,
        animationSpec = tween(180),
        label = "quickModeIcon",
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = Radius400,
        color = bgColor,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .tactilePressScale(interactionSource, pressedScale = 0.94f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
// OptIn(ExperimentalMaterial3Api, ExperimentalLayoutApi) is required for M3 ModalBottomSheet and FlowRow.
// Stable alternative: AlertDialog + horizontal scrollable Row.
@Composable
private fun AppSelectionBottomSheet(
    filterMode: AppFilterMode,
    selectedCount: Int,
    modifiedCount: Int,
    categoryCounts: Map<AppCategory, Int>,
    perAppCustomSupported: Boolean,
    showOfflineSystemApps: Boolean,
    lockedScope: AppRuleScope? = null,
    filterModes: List<Pair<AppFilterMode, Int>>,
    onFilterModeChange: (AppFilterMode) -> Unit,
    onBatchApplyToSelected: (AppSpeedSelection, AppRuleScope) -> Unit,
    onQuickSelectCategory: (AppCategory?, Boolean) -> Unit,
    onClearSelection: () -> Unit,
    onToggleOfflineSystemApps: (Boolean) -> Unit,
    onResetAllCustomLimits: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.isDarkSurface
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val openLabel = stringResource(R.string.stepper_open)

    var draftDlMbps by remember { mutableFloatStateOf(4f) }
    var draftUlMbps by remember { mutableFloatStateOf(2f) }
    val defaultBatchScope = when (lockedScope) {
        AppRuleScope.WIFI -> AppRuleScope.CELLULAR
        AppRuleScope.CELLULAR -> AppRuleScope.WIFI
        else -> AppRuleScope.ALL
    }
    var selectedBatchScope by remember(lockedScope) { mutableStateOf(defaultBatchScope) }
    val draftLabel = formatStepperSpeedLabel(draftDlMbps, openLabel)

    val quickSelectCategories = remember {
        listOf(
            AppCategory.SOCIAL to R.string.category_social,
            AppCategory.MEDIA to R.string.category_media,
            AppCategory.GAMES to R.string.category_games,
            AppCategory.TOOLS to R.string.category_tools,
            AppCategory.SYSTEM to R.string.category_system,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.background,
        contentColor = scheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val isSelectionActive = filterMode != AppFilterMode.ALL_APPS && selectedCount > 0

            // Section 1: Smart Header + Live Selection Status Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.apps_advanced_filters_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = if (isSelectionActive) scheme.primaryContainer else scheme.surfaceContainer,
                ) {
                    Text(
                        text = if (isSelectionActive) {
                            stringResource(R.string.apps_selection_badge_count_fmt, selectedCount)
                        } else {
                            stringResource(R.string.apps_selection_badge_all)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelectionActive) scheme.accentForeground else scheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            // Section 2: Selection Mode Segmented Pill + Live Single-Line Mode Hint
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.apps_routing_mode_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                DsSegmentedPillRow(
                    items = filterModes.map { (mode, res) -> mode to stringResource(res) },
                    selectedItem = filterMode,
                    onSelect = { mode ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onFilterModeChange(mode)
                    },
                )
                AnimatedContent(
                    targetState = filterMode,
                    transitionSpec = {
                        fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = "selectionModeHint",
                ) { mode ->
                    val hintRes = when (mode) {
                        AppFilterMode.ALL_APPS -> R.string.apps_mode_hint_all
                        AppFilterMode.ONLY_SELECTED -> R.string.apps_mode_hint_only
                        AppFilterMode.EXCLUDE_SELECTED -> R.string.apps_mode_hint_exclude
                    }
                    Text(
                        text = stringResource(hintRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            // Section 3: Adaptive Selection Action Hub
            if (isSelectionActive) {
                if (perAppCustomSupported) {
                    val unlimitedInk = if (isDark) scheme.onTertiaryContainer else scheme.tertiary
                    val blockedInk = if (isDark) scheme.onErrorContainer else scheme.error

                    Surface(
                        shape = Radius500,
                        color = scheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(scheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_speed),
                                        contentDescription = null,
                                        tint = scheme.accentForeground,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.apps_selected_batch_speed_title_fmt, selectedCount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            val sheetScopeItems = when (lockedScope) {
                                AppRuleScope.WIFI -> listOf(AppRuleScope.CELLULAR to stringResource(R.string.rule_scope_cellular))
                                AppRuleScope.CELLULAR -> listOf(AppRuleScope.WIFI to stringResource(R.string.rule_scope_wifi))
                                else -> listOf(
                                    AppRuleScope.ALL to stringResource(R.string.rule_scope_all),
                                    AppRuleScope.WIFI to stringResource(R.string.rule_scope_wifi),
                                    AppRuleScope.CELLULAR to stringResource(R.string.rule_scope_cellular),
                                )
                            }
                            if (sheetScopeItems.size > 1) {
                                DsSegmentedPillRow(
                                    items = sheetScopeItems,
                                    selectedItem = selectedBatchScope,
                                    onSelect = { selectedBatchScope = it },
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val autoInteraction = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onBatchApplyToSelected(AppSpeedSelection.FollowGlobal, selectedBatchScope)
                                    },
                                    interactionSource = autoInteraction,
                                    shape = Radius400,
                                    color = scheme.surfaceContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .tactilePressScale(autoInteraction, pressedScale = 0.94f),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.tier_default_title),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                val openInteraction = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onBatchApplyToSelected(AppSpeedSelection.Unlimited, selectedBatchScope)
                                    },
                                    interactionSource = openInteraction,
                                    shape = Radius400,
                                    color = scheme.tertiaryContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .tactilePressScale(openInteraction, pressedScale = 0.94f),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.tier_unlimited_title),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = unlimitedInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                val blockInteraction = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onBatchApplyToSelected(AppSpeedSelection.Blocked, selectedBatchScope)
                                    },
                                    interactionSource = blockInteraction,
                                    shape = Radius400,
                                    color = scheme.errorContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .tactilePressScale(blockInteraction, pressedScale = 0.94f),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.tier_blocked_title),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = blockedInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            SpeedTierStepperControls(
                                currentDlMbps = draftDlMbps,
                                onSpeedChange = { dl, ul ->
                                    draftDlMbps = dl
                                    draftUlMbps = ul
                                },
                                onDraggingSpeedPreview = { dl, ul ->
                                    draftDlMbps = dl
                                    draftUlMbps = ul
                                },
                                tiers = DefaultStepperTiers,
                                compact = true,
                                showDescription = false,
                            )

                            val selApplyBg by animateColorAsState(
                                targetValue = when {
                                    draftDlMbps < 0f -> scheme.error
                                    draftDlMbps == 0f -> scheme.tertiary
                                    else -> scheme.primary
                                },
                                animationSpec = tween(180),
                                label = "selApplyBtnBg",
                            )
                            val selApplyFg by animateColorAsState(
                                targetValue = when {
                                    draftDlMbps < 0f -> scheme.onError
                                    draftDlMbps == 0f -> scheme.onTertiary
                                    else -> scheme.onPrimary
                                },
                                animationSpec = tween(180),
                                label = "selApplyBtnFg",
                            )
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onBatchApplyToSelected(stepperMbpsToAppSpeedSelection(draftDlMbps, draftUlMbps), selectedBatchScope)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = selApplyBg,
                                    contentColor = selApplyFg,
                                ),
                                shape = Radius400,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize(),
                            ) {
                                Text(
                                    text = when {
                                        draftDlMbps < 0f -> stringResource(R.string.action_block_selected_fmt, selectedCount)
                                        draftDlMbps == 0f -> stringResource(R.string.action_apply_open_selected_fmt, selectedCount)
                                        else -> stringResource(
                                            R.string.apps_apply_speed_to_selected_fmt,
                                            draftLabel,
                                            selectedCount,
                                        )
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                val clearSelInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClearSelection()
                    },
                    interactionSource = clearSelInteraction,
                    shape = Radius400,
                    color = scheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .tactilePressScale(clearSelInteraction, pressedScale = 0.97f),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.apps_clear_selection_full),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                // Zero selected apps: Quick-Select by Category + Direct CTA when in Selected/Exclude mode
                val availableQuickCats = remember(categoryCounts) {
                    quickSelectCategories.filter { (cat, _) -> (categoryCounts[cat] ?: 0) > 0 }
                }
                if (availableQuickCats.isNotEmpty() || modifiedCount > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.apps_quick_select_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (modifiedCount > 0) {
                                DsChip(
                                    label = stringResource(R.string.category_modified, modifiedCount),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onQuickSelectCategory(null, true)
                                    },
                                    variant = DsChipVariant.Warning,
                                )
                            }
                            availableQuickCats.forEach { (cat, labelRes) ->
                                val count = categoryCounts[cat] ?: 0
                                DsChip(
                                    label = stringResource(
                                        R.string.apps_quick_select_chip_fmt,
                                        stringResource(labelRes),
                                        count,
                                    ),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onQuickSelectCategory(cat, false)
                                    },
                                    variant = DsChipVariant.Default,
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = filterMode != AppFilterMode.ALL_APPS,
                    enter = expandVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeIn(tween(180)),
                    exit = shrinkVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeOut(tween(140)),
                ) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        },
                        shape = Radius400,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize(),
                    ) {
                        Text(
                            text = stringResource(R.string.apps_start_picking_cta),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Section 4: Secondary Utility Options (Quiet Footer)
            PocketHairlineDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Radius400)
                    .toggleable(
                        value = showOfflineSystemApps,
                        role = Role.Switch,
                        onValueChange = onToggleOfflineSystemApps,
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.apps_show_offline_system_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.apps_show_offline_system_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = showOfflineSystemApps,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = scheme.onPrimary,
                        checkedTrackColor = scheme.primary,
                        uncheckedThumbColor = scheme.onSurfaceVariant,
                        uncheckedTrackColor = scheme.surfaceContainer,
                        uncheckedBorderColor = Color.Transparent,
                    ),
                )
            }

            if (modifiedCount > 0) {
                TextButton(
                    onClick = onResetAllCustomLimits,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize(),
                ) {
                    Text(
                        text = stringResource(R.string.apps_reset_all_btn),
                        color = scheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun BatchSelectionScopeBar(
    filterMode: AppFilterMode,
    totalSelectedCount: Int,
    visibleCount: Int,
    visibleSelectedCount: Int,
    perAppCustomSupported: Boolean,
    hasSearchQuery: Boolean,
    showModifiedOnly: Boolean,
    selectedCategory: AppCategory,
    activeCategoryName: String,
    onOpenSelectionSheet: () -> Unit,
    onToggleVisibleBatch: (Boolean) -> Unit,
    onSwitchToAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val allVisibleSelected = visibleCount > 0 && visibleSelectedCount >= visibleCount
    val showSpeedAction = perAppCustomSupported && totalSelectedCount > 0

    val headerText = if (filterMode == AppFilterMode.ONLY_SELECTED) {
        stringResource(R.string.apps_selection_scope_only_fmt, totalSelectedCount)
    } else {
        stringResource(R.string.apps_selection_scope_exclude_fmt, totalSelectedCount)
    }

    val batchActionLabel = if (showSpeedAction) {
        if (allVisibleSelected) {
            stringResource(R.string.apps_scope_deselect_all_short)
        } else {
            stringResource(R.string.apps_scope_select_all_short)
        }
    } else {
        when {
            hasSearchQuery || showModifiedOnly -> {
                if (allVisibleSelected) {
                    stringResource(R.string.apps_batch_deselect_results_fmt, visibleCount)
                } else {
                    stringResource(R.string.apps_batch_select_results_fmt, visibleCount)
                }
            }
            selectedCategory != AppCategory.ALL -> {
                if (allVisibleSelected) {
                    stringResource(R.string.apps_batch_deselect_category_fmt, activeCategoryName)
                } else {
                    stringResource(R.string.apps_batch_select_category_fmt, activeCategoryName, visibleCount)
                }
            }
            else -> {
                if (allVisibleSelected) {
                    stringResource(R.string.apps_batch_deselect_all_fmt, visibleCount)
                } else {
                    stringResource(R.string.apps_batch_select_all_fmt, visibleCount)
                }
            }
        }
    }

    Surface(
        shape = Radius500,
        color = scheme.primaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(Radius300)
                        .clickable(role = Role.Button, onClick = onOpenSelectionSheet)
                        .padding(vertical = 4.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tune),
                        contentDescription = null,
                        tint = scheme.accentForeground,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val closeInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSwitchToAll()
                    },
                    interactionSource = closeInteraction,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tactilePressScale(closeInteraction, pressedScale = 0.90f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(scheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.action_dismiss),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            if (visibleCount > 0 || showSpeedAction) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showSpeedAction) {
                        val speedInteraction = remember { MutableInteractionSource() }
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenSelectionSheet()
                            },
                            interactionSource = speedInteraction,
                            shape = Radius300,
                            color = scheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .tactilePressScale(speedInteraction, pressedScale = 0.96f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_speed),
                                    contentDescription = null,
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.apps_scope_set_speed_fmt, totalSelectedCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (visibleCount > 0) {
                        val primaryBatchInteraction = remember { MutableInteractionSource() }
                        val batchBg by animateColorAsState(
                            targetValue = if (showSpeedAction || allVisibleSelected) scheme.surface else scheme.primary,
                            animationSpec = tween(180),
                            label = "batchSelectBg",
                        )
                        val batchContent by animateColorAsState(
                            targetValue = if (showSpeedAction || allVisibleSelected) scheme.onSurface else scheme.onPrimary,
                            animationSpec = tween(180),
                            label = "batchSelectText",
                        )
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleVisibleBatch(!allVisibleSelected)
                            },
                            interactionSource = primaryBatchInteraction,
                            shape = Radius300,
                            color = batchBg,
                            modifier = (if (showSpeedAction) Modifier else Modifier.weight(1f))
                                .minimumInteractiveComponentSize()
                                .tactilePressScale(primaryBatchInteraction, pressedScale = 0.96f),
                        ) {
                            AnimatedContent(
                                targetState = allVisibleSelected to batchActionLabel,
                                transitionSpec = {
                                    (fadeIn(tween(160)) + scaleIn(initialScale = 0.95f, animationSpec = tween(160))) togetherWith
                                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.95f, animationSpec = tween(120)))
                                },
                                label = "batchSelectLabel",
                            ) { (isAllSelected, label) ->
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (isAllSelected) R.drawable.ic_close else R.drawable.ic_check,
                                        ),
                                        contentDescription = null,
                                        tint = batchContent,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = batchContent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitNetworkMiniBadge(
    @DrawableRes iconRes: Int,
    limit: LimitPair?,
    unit: SpeedUnit,
    isActiveTransport: Boolean,
    unlimitedLabel: String,
    blockedLabel: String,
    autoLabel: String,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.isDarkSurface
    val isBlocked = limit != null &&
        (limit.downloadBytesPerSec == SpeedUnit.BLOCKED || limit.uploadBytesPerSec == SpeedUnit.BLOCKED)
    val isUnlimited = limit != null &&
        limit.downloadBytesPerSec == SpeedUnit.UNLIMITED &&
        limit.uploadBytesPerSec == SpeedUnit.UNLIMITED
    val isNumeric = limit != null && !isBlocked && !isUnlimited

    val label = when {
        isBlocked -> blockedLabel
        isUnlimited -> unlimitedLabel
        limit != null -> SpeedFormatter.formatRate(
            bytesPerSec = limit.downloadBytesPerSec,
            unit = unit,
            unlimitedLabel = unlimitedLabel,
            blockedLabel = blockedLabel,
        )
        else -> autoLabel
    }

    val tint = when {
        !isActiveTransport -> scheme.onSurfaceVariant.copy(alpha = 0.72f)
        isBlocked -> if (isDark) scheme.onErrorContainer else scheme.error
        isUnlimited -> if (isDark) scheme.onTertiaryContainer else scheme.tertiary
        limit != null -> scheme.accentForeground
        else -> scheme.onSurface
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.let { base ->
                if (isNumeric) {
                    base.copy(fontFeatureSettings = "tnum", textDirection = TextDirection.Ltr)
                } else {
                    base
                }
            },
            fontWeight = if (isActiveTransport) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
        )
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(12.dp),
        )
    }
}

@Composable
private fun AppFloatingPillRow(
    rule: AppThrottleRule,
    filterMode: AppFilterMode,
    preferredUnit: SpeedUnit,
    currentTransport: NetworkTransport,
    perAppCustomSupported: Boolean,
    loadIcon: suspend (String) -> ImageBitmap?,
    onToggleSelection: () -> Unit,
    onLongPressSelect: () -> Unit,
    onQuickBadgeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val iconBitmap by produceState<ImageBitmap?>(initialValue = null, rule.packageName) {
        value = loadIcon(rule.packageName)
    }

    val showSelectionCircle = filterMode != AppFilterMode.ALL_APPS
    val isBlocked = rule.isBlocked
    val isUnlimited = rule.isUnlimitedOverride
    val hasCustom = rule.hasCustomCap

    val signalLevel = remember(rule.customDownloadBytesPerSec, isBlocked, isUnlimited) {
        when {
            isBlocked -> 0
            isUnlimited || rule.customDownloadBytesPerSec == null -> 4
            else -> {
                val mbps = (rule.customDownloadBytesPerSec * 8.0) / 1_000_000.0
                when {
                    mbps < 1.5 -> 1
                    mbps < 5.0 -> 2
                    mbps < 12.0 -> 3
                    else -> 4
                }
            }
        }
    }

    val isDark = scheme.isDarkSurface
    val blockedInk = if (isDark) scheme.onErrorContainer else scheme.error
    val unlimitedInk = if (isDark) scheme.onTertiaryContainer else scheme.tertiary

    // Calm tonal surfaces for all 4 app states (Default / Open ∞ / Custom Cap / Blocked)
    val containerColor by animateColorAsState(
        targetValue = when {
            isUnlimited -> scheme.tertiaryContainer.copy(alpha = if (isDark) 0.72f else 0.58f)
            hasCustom -> scheme.primaryContainer
            isBlocked -> scheme.errorContainer.copy(alpha = if (isDark) 0.72f else 0.55f)
            else -> scheme.surface
        },
        animationSpec = tween(180),
        label = "appRowBg",
    )
    val titleColor = scheme.onSurface
    val subtitleColor = when {
        isBlocked -> blockedInk
        isUnlimited -> unlimitedInk
        hasCustom -> scheme.accentForeground
        else -> scheme.onSurfaceVariant
    }
    val dividerColor = when {
        isUnlimited -> unlimitedInk.copy(alpha = 0.22f)
        hasCustom -> scheme.accentForeground.copy(alpha = 0.22f)
        else -> scheme.outlineVariant
    }
    val shadowTint = scheme.cardShadowColor(lightAlpha = 0.06f, darkAlpha = 0.36f)

    val rowInteraction = remember { MutableInteractionSource() }
    Surface(
        shape = Radius400,
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .tactilePressScale(
                interactionSource = rowInteraction,
                pressedScale = 0.98f,
            )
            .heightIn(min = 60.dp)
            .shadow(
                elevation = SpacingTokens.IconElevation,
                shape = Radius400,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(Radius400)
                .combinedClickable(
                    interactionSource = rowInteraction,
                    indication = LocalIndication.current,
                    role = if (showSelectionCircle) Role.Checkbox else Role.Button,
                    onClick = {
                        if (showSelectionCircle) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleSelection()
                        } else if (perAppCustomSupported) {
                            onQuickBadgeClick()
                        }
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressSelect()
                    },
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showSelectionCircle) {
                val ringOuterColor by animateColorAsState(
                    targetValue = if (rule.isSelected) {
                        scheme.primary
                    } else {
                        scheme.onSurfaceVariant.copy(alpha = if (isDark) 0.55f else 0.42f)
                    },
                    animationSpec = tween(180),
                    label = "selectionRingColor",
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(ringOuterColor),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = rule.isSelected,
                        transitionSpec = {
                            (fadeIn(tween(150)) + scaleIn(initialScale = 0.7f, animationSpec = tween(160))) togetherWith
                                (fadeOut(tween(100)) + scaleOut(targetScale = 0.7f, animationSpec = tween(100)))
                        },
                        label = "selectionCheckmark",
                    ) { checked ->
                        if (checked) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = scheme.onPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(containerColor),
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (hasCustom || isUnlimited) scheme.surface else scheme.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = iconBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_apps),
                        contentDescription = null,
                        tint = when {
                            isUnlimited -> unlimitedInk
                            hasCustom -> scheme.accentForeground
                            else -> scheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = rule.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val statusSubtitle = when {
                    filterMode == AppFilterMode.EXCLUDE_SELECTED && rule.isSelected ->
                        stringResource(R.string.apps_status_excluded)
                    filterMode == AppFilterMode.ONLY_SELECTED && !rule.isSelected ->
                        stringResource(R.string.apps_status_not_targeted)
                    rule.hasNetworkSplit -> stringResource(R.string.app_status_split_networks)
                    isBlocked -> stringResource(R.string.apps_status_blocked)
                    isUnlimited -> stringResource(R.string.apps_status_unlimited)
                    hasCustom -> stringResource(R.string.apps_status_custom)
                    else -> stringResource(R.string.apps_status_global)
                }
                Text(
                    text = statusSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (perAppCustomSupported) {
                val badgeText = when {
                    isBlocked -> stringResource(R.string.badge_app_blocked)
                    isUnlimited -> stringResource(R.string.badge_app_unlimited)
                    hasCustom -> SpeedFormatter.formatRate(
                        bytesPerSec = rule.customDownloadBytesPerSec!!,
                        unit = preferredUnit,
                        unlimitedLabel = stringResource(R.string.badge_app_unlimited),
                    )
                    else -> stringResource(R.string.badge_app_global)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = if (showSelectionCircle) {
                        Modifier
                            .clip(Radius300)
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onQuickBadgeClick()
                            }
                            .minimumInteractiveComponentSize()
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    } else {
                        Modifier
                    },
                ) {
                    if (rule.hasNetworkSplit) {
                        val unlimitedShort = stringResource(R.string.badge_app_unlimited)
                        val blockedShort = stringResource(R.string.badge_app_blocked)
                        val autoShort = stringResource(R.string.badge_app_global)
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            SplitNetworkMiniBadge(
                                iconRes = R.drawable.ic_wifi,
                                limit = rule.wifiLimit,
                                unit = preferredUnit,
                                isActiveTransport = currentTransport == NetworkTransport.WIFI,
                                unlimitedLabel = unlimitedShort,
                                blockedLabel = blockedShort,
                                autoLabel = autoShort,
                            )
                            SplitNetworkMiniBadge(
                                iconRes = R.drawable.ic_cellular,
                                limit = rule.cellularLimit,
                                unit = preferredUnit,
                                isActiveTransport = currentTransport == NetworkTransport.CELLULAR,
                                unlimitedLabel = unlimitedShort,
                                blockedLabel = blockedShort,
                                autoLabel = autoShort,
                            )
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            SignalStrengthBars(
                                level = signalLevel,
                                isInverted = false,
                            )
                            AnimatedContent(
                                targetState = badgeText,
                                transitionSpec = {
                                    (fadeIn(tween(MotionTokens.BADGE_TRANSITION_MS)) +
                                        scaleIn(initialScale = 0.88f, animationSpec = tween(MotionTokens.BADGE_TRANSITION_MS))) togetherWith
                                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.88f, animationSpec = tween(120)))
                                },
                                label = "appSpeedBadge",
                            ) { animatedBadge ->
                                Text(
                                    text = animatedBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = if (hasCustom || isUnlimited || isBlocked) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        isBlocked -> blockedInk
                                        isUnlimited -> unlimitedInk
                                        hasCustom -> scheme.accentForeground
                                        else -> scheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(dividerColor),
                    )

                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = when {
                            isUnlimited -> unlimitedInk
                            hasCustom -> scheme.accentForeground
                            else -> scheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Preview(name = "Apps Content Preview", showBackground = true)
@Composable
private fun AppsScreenContentPreview() {
    SpeedInternetTheme(darkTheme = false) {
        AppsScreen(
            uiState = AppsUiState.Content(
                apps = listOf(
                    AppThrottleRule(
                        packageName = "com.google.android.youtube",
                        uid = 10001,
                        displayName = "YouTube",
                        isSystemApp = false,
                        isSelected = true,
                        category = AppCategory.MEDIA,
                        customDownloadBytesPerSec = 500_000L,
                        customUploadBytesPerSec = 250_000L,
                    ),
                    AppThrottleRule(
                        packageName = "com.whatsapp",
                        uid = 10002,
                        displayName = "WhatsApp",
                        isSystemApp = false,
                        isSelected = true,
                        category = AppCategory.SOCIAL,
                        customDownloadBytesPerSec = null,
                        customUploadBytesPerSec = null,
                    ),
                ),
                filterMode = AppFilterMode.ALL_APPS,
                selectedPackagesCount = 0,
                pendingRoutingChangesCount = 0,
                selectedCategory = AppCategory.ALL,
                showModifiedOnly = false,
                modifiedCount = 1,
                searchQuery = "",
                preferredUnit = SpeedUnit.MBPS,
                perAppCustomSupported = true,
                isSelectionSheetOpen = false,
                pendingBatchBlock = null,
                isResetAllDialogOpen = false,
                editingRule = null,
                dlInput = "",
                ulInput = "",
                inputError = false,
            ),
            onEvent = {},
            loadIcon = { null },
            contentPadding = PaddingValues(),
        )
    }
}
