package com.shehabgo.speedinternet.feature.apps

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
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppFilterMode
import com.shehabgo.speedinternet.core.model.AppThrottleRule
import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.ui.components.DefaultCappedStepperTiers
import com.shehabgo.speedinternet.ui.components.DsAlertVariant
import com.shehabgo.speedinternet.ui.components.DsChip
import com.shehabgo.speedinternet.ui.components.DsChipVariant
import com.shehabgo.speedinternet.ui.components.DsSegmentedPillRow
import com.shehabgo.speedinternet.ui.components.EmptyStateCard
import com.shehabgo.speedinternet.ui.components.ErrorActionBanner
import com.shehabgo.speedinternet.ui.components.PocketHairlineDivider
import com.shehabgo.speedinternet.ui.components.ShimmerListPlaceholder
import com.shehabgo.speedinternet.ui.components.SignalStrengthBars
import com.shehabgo.speedinternet.ui.components.SpeedGaugeTopHeader
import com.shehabgo.speedinternet.ui.components.SpeedTierStepperControls
import com.shehabgo.speedinternet.ui.components.TopFloatingAlertCard
import com.shehabgo.speedinternet.ui.components.formatStepperSpeedLabel
import com.shehabgo.speedinternet.ui.components.showTopAlert
import com.shehabgo.speedinternet.ui.theme.MotionTokens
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
) {
    val resources by rememberUpdatedState(LocalResources.current)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is AppsEffect.ShowBatchUndo -> {
                    val catRes = when (effect.category) {
                        AppCategory.ALL -> R.string.category_all
                        AppCategory.SOCIAL -> R.string.category_social
                        AppCategory.MEDIA -> R.string.category_media
                        AppCategory.GAMES -> R.string.category_games
                        AppCategory.TOOLS -> R.string.category_tools
                        AppCategory.SYSTEM -> R.string.category_system
                    }
                    val msg = resources.getString(
                        R.string.snackbar_batch_applied,
                        effect.count,
                        resources.getString(catRes),
                    )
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
        contentState.selectedPackagesCount == 0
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
            var showAdvancedFilters by remember { mutableStateOf(false) }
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
                            onTrailingClick = { showAdvancedFilters = true },
                        )

                        // Sleek compact mode indicator pill if user switched to Selected or Exclude mode
                        if (uiState.perAppCustomSupported && uiState.filterMode != AppFilterMode.ALL_APPS) {
                            Surface(
                                shape = CircleShape,
                                color = scheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (uiState.filterMode == AppFilterMode.ONLY_SELECTED) {
                                                R.string.apps_active_mode_banner_only
                                            } else {
                                                R.string.apps_active_mode_banner_exclude
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = { onEvent(AppsEvent.OnFilterModeChanged(AppFilterMode.ALL_APPS)) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.apps_filter_all),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.accentForeground,
                                        )
                                    }
                                }
                            }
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
                            visible = uiState.perAppCustomSupported &&
                                !uiState.showModifiedOnly &&
                                uiState.selectedCategory != AppCategory.ALL,
                            enter = expandVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeIn(tween(180)),
                            exit = shrinkVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeOut(tween(140)),
                        ) {
                            CategoryBatchActionCard(
                                category = uiState.selectedCategory,
                                onBatchSetSpeed = { dl, ul ->
                                    onEvent(AppsEvent.OnBatchSetCategorySpeed(uiState.selectedCategory, dl, ul))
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
                            perAppCustomSupported = uiState.perAppCustomSupported,
                            loadIcon = loadIcon,
                            onToggleSelection = {
                                onEvent(AppsEvent.OnTogglePackageSelection(rule.packageName))
                            },
                            onQuickBadgeClick = {
                                onEvent(AppsEvent.OnOpenPerAppLimitEditor(rule))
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
                    isBlocked = app.isBlocked,
                    unit = uiState.preferredUnit,
                    dlInput = uiState.dlInput,
                    ulInput = uiState.ulInput,
                    hasError = uiState.inputError,
                    onSelectTier = { dlMbps, ulMbps ->
                        onEvent(AppsEvent.OnSetAppSpeedTier(app.packageName, dlMbps, ulMbps))
                        onEvent(AppsEvent.OnDismissPerAppLimitEditor)
                    },
                    onDlChanged = { onEvent(AppsEvent.OnDlInputChanged(it)) },
                    onUlChanged = { onEvent(AppsEvent.OnUlInputChanged(it)) },
                    onApplyManual = { onEvent(AppsEvent.OnApplyPerAppLimit) },
                    onDismiss = { onEvent(AppsEvent.OnDismissPerAppLimitEditor) },
                )
            }

            uiState.pendingBatchBlock?.let { pending ->
                val catName = when (pending.category) {
                    AppCategory.ALL -> stringResource(R.string.category_all)
                    AppCategory.SOCIAL -> stringResource(R.string.category_social)
                    AppCategory.MEDIA -> stringResource(R.string.category_media)
                    AppCategory.GAMES -> stringResource(R.string.category_games)
                    AppCategory.TOOLS -> stringResource(R.string.category_tools)
                    AppCategory.SYSTEM -> stringResource(R.string.category_system)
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
                            text = stringResource(R.string.apps_batch_block_confirm_desc, pending.affectedCount, catName),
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

            if (showAdvancedFilters) {
                val advSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = { showAdvancedFilters = false },
                    sheetState = advSheetState,
                    containerColor = scheme.background,
                    contentColor = scheme.onSurface,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.apps_advanced_filters_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.apps_routing_mode_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.apps_routing_mode_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                            DsSegmentedPillRow(
                                items = filterModes.map { (mode, res) -> mode to stringResource(res) },
                                selectedItem = uiState.filterMode,
                                onSelect = { onEvent(AppsEvent.OnFilterModeChanged(it)) },
                            )
                        }

                        PocketHairlineDivider()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(Radius400)
                                .toggleable(
                                    value = uiState.showOfflineSystemApps,
                                    role = Role.Switch,
                                    onValueChange = { onEvent(AppsEvent.OnToggleShowOfflineSystemApps(it)) },
                                )
                                .padding(vertical = 6.dp),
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
                                checked = uiState.showOfflineSystemApps,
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

                        if (uiState.modifiedCount > 0) {
                            PocketHairlineDivider()
                            TextButton(
                                onClick = {
                                    showAdvancedFilters = false
                                    onEvent(AppsEvent.OnOpenResetAllDialog)
                                },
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

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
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
    onBatchSetSpeed: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.cardShadowColor()
    val openLabel = stringResource(R.string.stepper_open)
    var batchDlMbps by remember(category) { mutableStateOf(1f) }
    var batchUlMbps by remember(category) { mutableStateOf(0.5f) }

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
                tiers = DefaultCappedStepperTiers,
                compact = true,
                showDescription = false,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSetSpeed(batchDlMbps, batchUlMbps)
                    },
                    shape = Radius400,
                    modifier = Modifier
                        .weight(1.4f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Text(
                        text = stringResource(R.string.action_apply_speed_fmt, selectedSpeedLabel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSetSpeed(0f, 0f)
                    },
                    shape = Radius400,
                    color = scheme.surfaceContainer,
                    modifier = Modifier
                        .weight(0.9f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.badge_app_global),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSetSpeed(-1f, -1f)
                    },
                    shape = Radius400,
                    color = scheme.errorContainer,
                    modifier = Modifier
                        .weight(0.8f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.badge_app_blocked),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onErrorContainer,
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
private fun QuickSpeedPickerSheet(
    appName: String,
    currentDlBps: Long?,
    isBlocked: Boolean,
    unit: SpeedUnit,
    dlInput: String,
    ulInput: String,
    hasError: Boolean,
    onSelectTier: (Float, Float) -> Unit,
    onDlChanged: (String) -> Unit,
    onUlChanged: (String) -> Unit,
    onApplyManual: () -> Unit,
    onDismiss: () -> Unit,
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

    val initialDlMbps = remember(currentDlBps, isBlocked) {
        if (!isBlocked && currentDlBps != null && currentDlBps > 0L) {
            (currentDlBps / 125_000f).coerceIn(0.3f, 100f)
        } else {
            1f
        }
    }
    var draftDlMbps by remember(appName, currentDlBps, isBlocked) { mutableStateOf(initialDlMbps) }
    var draftUlMbps by remember(appName, currentDlBps, isBlocked) { mutableStateOf(initialDlMbps * 0.5f) }

    val isGlobalSelected = currentDlBps == null && !isBlocked
    val draftLabel = formatStepperSpeedLabel(draftDlMbps, openLabel)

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

            // Quick Mode Row: Follow Global vs Block Internet
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val globalSolidLight = isGlobalSelected && !isDark
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTier(0f, 0f)
                    },
                    shape = Radius400,
                    color = when {
                        isGlobalSelected && isDark -> scheme.primaryContainer
                        isGlobalSelected -> scheme.primary
                        else -> scheme.surface
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_wifi),
                            contentDescription = null,
                            tint = when {
                                globalSolidLight -> scheme.onPrimary
                                isGlobalSelected -> scheme.accentForeground
                                else -> scheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.tier_default_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                globalSolidLight -> scheme.onPrimary
                                isGlobalSelected -> scheme.accentForeground
                                else -> scheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                val blockSolidLight = isBlocked && !isDark
                val destructiveInk = if (isDark) scheme.onErrorContainer else scheme.error
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTier(-1f, -1f)
                    },
                    shape = Radius400,
                    color = when {
                        isBlocked && isDark -> scheme.errorContainer
                        isBlocked -> scheme.error
                        else -> scheme.surface
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = null,
                            tint = if (blockSolidLight) scheme.onError else destructiveInk,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.tier_blocked_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (blockSolidLight) scheme.onError else destructiveInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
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
                        tiers = DefaultCappedStepperTiers,
                        compact = true,
                        showDescription = true,
                    )

                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTier(draftDlMbps, draftUlMbps)
                        },
                        shape = Radius400,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize(),
                    ) {
                        Text(
                            text = stringResource(R.string.action_apply_speed_fmt, draftLabel),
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
                            onClick = onApplyManual,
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
private fun AppFloatingPillRow(
    rule: AppThrottleRule,
    filterMode: AppFilterMode,
    preferredUnit: SpeedUnit,
    perAppCustomSupported: Boolean,
    loadIcon: suspend (String) -> ImageBitmap?,
    onToggleSelection: () -> Unit,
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
    val hasCustom = rule.customDownloadBytesPerSec != null && !isBlocked
    val isSelectedPill = hasCustom && !isBlocked

    val signalLevel = remember(rule.customDownloadBytesPerSec, isBlocked) {
        when {
            isBlocked -> 0
            rule.customDownloadBytesPerSec == null -> 4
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

    // Use calm tonal tint (primaryContainer) in both Light and Dark themes so multiple
    // customized rows stay comfortable to scan without a harsh solid-orange wall.
    val containerColor by animateColorAsState(
        targetValue = when {
            isSelectedPill -> scheme.primaryContainer
            isBlocked -> scheme.errorContainer.copy(alpha = if (isDark) 0.72f else 0.55f)
            else -> scheme.surface
        },
        animationSpec = tween(180),
        label = "appRowBg",
    )
    val titleColor = scheme.onSurface
    val subtitleColor = if (isSelectedPill) scheme.accentForeground else scheme.onSurfaceVariant
    val dividerColor = if (isSelectedPill) scheme.accentForeground.copy(alpha = 0.22f) else scheme.outlineVariant
    val shadowTint = scheme.cardShadowColor(lightAlpha = 0.06f, darkAlpha = 0.36f)

    val rowInteraction = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            if (showSelectionCircle && !perAppCustomSupported) {
                onToggleSelection()
            } else {
                onQuickBadgeClick()
            }
        },
        interactionSource = rowInteraction,
        enabled = perAppCustomSupported || showSelectionCircle,
        shape = Radius400,
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .tactilePressScale(
                interactionSource = rowInteraction,
                pressedScale = 0.98f,
                enabled = perAppCustomSupported || showSelectionCircle,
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
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showSelectionCircle) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .toggleable(
                            value = rule.isSelected,
                            role = Role.Checkbox,
                            onValueChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleSelection()
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(
                                if (rule.isSelected) scheme.primary else scheme.surfaceContainer,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (rule.isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(scheme.onPrimary),
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isSelectedPill) scheme.surface else scheme.surfaceContainer),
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
                        tint = if (isSelectedPill) scheme.accentForeground else scheme.onSurfaceVariant,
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
                    isBlocked -> stringResource(R.string.apps_status_blocked)
                    hasCustom -> stringResource(R.string.apps_status_custom)
                    else -> stringResource(R.string.apps_status_global)
                }
                Text(
                    text = statusSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isBlocked) blockedInk else subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (perAppCustomSupported) {
                val badgeText = when {
                    isBlocked -> stringResource(R.string.badge_app_blocked)
                    hasCustom -> SpeedFormatter.formatRate(
                        bytesPerSec = rule.customDownloadBytesPerSec!!,
                        unit = preferredUnit,
                        unlimitedLabel = stringResource(R.string.badge_app_global),
                    )
                    else -> stringResource(R.string.badge_app_global)
                }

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
                            fontWeight = if (isSelectedPill || isBlocked) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                isBlocked -> blockedInk
                                isSelectedPill -> scheme.accentForeground
                                else -> scheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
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
                    tint = if (isSelectedPill) scheme.accentForeground else scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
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
                isBatchSheetOpen = false,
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
