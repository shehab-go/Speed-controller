package com.shehabgo.speedinternet.feature.apps

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.ui.components.DsAlertVariant
import com.shehabgo.speedinternet.ui.components.DsChip
import com.shehabgo.speedinternet.ui.components.DsChipVariant
import com.shehabgo.speedinternet.ui.components.DsToastAlert
import com.shehabgo.speedinternet.ui.components.EmptyStateCard
import com.shehabgo.speedinternet.ui.components.ErrorActionBanner
import com.shehabgo.speedinternet.ui.components.PocketHairlineDivider
import com.shehabgo.speedinternet.ui.components.PocketScreenHeader
import com.shehabgo.speedinternet.ui.components.ShimmerListPlaceholder
import com.shehabgo.speedinternet.ui.components.SignalStrengthBars
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.Radius600
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme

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
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = msg,
                        actionLabel = resources.getString(R.string.action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.onEvent(AppsEvent.OnUndoLastBatch)
                    }
                }

                AppsEffect.ShowResetDone -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = resources.getString(R.string.snackbar_apps_reset),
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
            val haptic = LocalHapticFeedback.current
            val filterModes = remember {
                listOf(
                    AppFilterMode.ALL_APPS to R.string.apps_filter_all,
                    AppFilterMode.ONLY_SELECTED to R.string.apps_filter_only,
                    AppFilterMode.EXCLUDE_SELECTED to R.string.apps_filter_exclude,
                )
            }

            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .background(scheme.background)
                    .padding(contentPadding),
                contentPadding = PaddingValues(
                    start = SpacingTokens.Spacing500,
                    end = SpacingTokens.Spacing500,
                    top = SpacingTokens.Spacing300,
                    bottom = SpacingTokens.Spacing700,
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
                        PocketScreenHeader(
                            eyebrow = stringResource(R.string.apps_installed_eyebrow, uiState.apps.size),
                            title = stringResource(R.string.nav_apps),
                            subtitle = stringResource(
                                if (uiState.perAppCustomSupported) {
                                    R.string.apps_per_app_supported
                                } else {
                                    R.string.apps_per_app_legacy_note
                                },
                            ),
                            actionIconRes = if (uiState.modifiedCount > 0) R.drawable.ic_close else null,
                            actionContentDescription = stringResource(R.string.apps_reset_all_btn),
                            onActionClick = if (uiState.modifiedCount > 0) {
                                { onEvent(AppsEvent.OnOpenResetAllDialog) }
                            } else null,
                        )

                        AnimatedVisibility(visible = uiState.pendingRoutingChangesCount > 0) {
                            DsToastAlert(
                                message = stringResource(R.string.apps_pending_changes_fmt, uiState.pendingRoutingChangesCount),
                                variant = DsAlertVariant.Info,
                                actionLabel = stringResource(R.string.apps_apply_changes_btn),
                                onAction = { onEvent(AppsEvent.OnApplyPendingRoutingChanges) },
                                onDismiss = { onEvent(AppsEvent.OnDiscardPendingRoutingChanges) },
                            )
                        }

                        AnimatedVisibility(
                            visible = uiState.filterMode == AppFilterMode.ONLY_SELECTED && uiState.selectedPackagesCount == 0,
                        ) {
                            DsToastAlert(
                                message = stringResource(R.string.apps_only_selected_empty_warning),
                                variant = DsAlertVariant.Warning,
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

                        if (uiState.perAppCustomSupported &&
                            !uiState.showModifiedOnly &&
                            uiState.selectedCategory != AppCategory.ALL
                        ) {
                            CategoryBatchActionCard(
                                category = uiState.selectedCategory,
                                onBatchSetSpeed = { dl, ul ->
                                    onEvent(AppsEvent.OnBatchSetCategorySpeed(uiState.selectedCategory, dl, ul))
                                },
                            )
                        }

                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            filterModes.forEachIndexed { index, (mode, labelRes) ->
                                val isSelected = uiState.filterMode == mode
                                SegmentedButton(
                                    selected = isSelected,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onEvent(AppsEvent.OnFilterModeChanged(mode))
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = filterModes.size),
                                    colors = SegmentedButtonDefaults.colors(
                                        activeContainerColor = scheme.primary,
                                        activeContentColor = scheme.onPrimary,
                                        activeBorderColor = scheme.primary,
                                        inactiveContainerColor = scheme.surface,
                                        inactiveContentColor = scheme.onSurfaceVariant,
                                        inactiveBorderColor = scheme.outlineVariant,
                                    ),
                                ) {
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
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
                        )
                    }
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
    val shadowTint = scheme.onSurface.copy(alpha = 0.07f)
    val categoryName = when (category) {
        AppCategory.ALL -> stringResource(R.string.category_all)
        AppCategory.SOCIAL -> stringResource(R.string.category_social)
        AppCategory.MEDIA -> stringResource(R.string.category_media)
        AppCategory.GAMES -> stringResource(R.string.category_games)
        AppCategory.TOOLS -> stringResource(R.string.category_tools)
        AppCategory.SYSTEM -> stringResource(R.string.category_system)
    }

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
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                        tint = scheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.batch_action_title, categoryName),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
            }
            Text(
                text = stringResource(R.string.batch_action_hint),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DsChip(
                    label = "300 Kbps",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSetSpeed(0.3f, 0.15f)
                    },
                    variant = DsChipVariant.Warning,
                )
                DsChip(
                    label = "1 Mbps",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSetSpeed(1f, 0.5f)
                    },
                    variant = DsChipVariant.Warning,
                )
                DsChip(
                    label = "2 Mbps",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSetSpeed(2f, 1f)
                    },
                    variant = DsChipVariant.Warning,
                )
                DsChip(
                    label = "4 Mbps",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSetSpeed(4f, 2f)
                    },
                    variant = DsChipVariant.Warning,
                )
                DsChip(
                    label = stringResource(R.string.badge_app_global),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSetSpeed(0f, 0f)
                    },
                    variant = DsChipVariant.Default,
                )
                DsChip(
                    label = stringResource(R.string.badge_app_blocked),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBatchSetSpeed(-1f, -1f)
                    },
                    variant = DsChipVariant.Error,
                )
            }
        }
    }
}

private data class AppSpeedOption(
    val dlMbps: Float,
    val ulMbps: Float,
    val titleRes: Int,
    val descRes: Int,
    val iconRes: Int,
)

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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showManualInput by remember { mutableStateOf(false) }
    val suffix = when (unit) {
        SpeedUnit.KB_PER_SEC -> "KB/s"
        SpeedUnit.MB_PER_SEC -> "MB/s"
        SpeedUnit.MBPS -> "Mbps"
    }

    val options = remember {
        listOf(
            AppSpeedOption(0f, 0f, R.string.tier_default_title, R.string.tier_default_desc, R.drawable.ic_wifi),
            AppSpeedOption(0.3f, 0.15f, R.string.speed_tier_300k_title, R.string.speed_tier_300k_desc, R.drawable.ic_speed),
            AppSpeedOption(1f, 0.5f, R.string.speed_tier_1mbps_title, R.string.speed_tier_1mbps_desc, R.drawable.ic_speed),
            AppSpeedOption(2f, 1f, R.string.speed_tier_2mbps_title, R.string.speed_tier_2mbps_desc, R.drawable.ic_shield),
            AppSpeedOption(4f, 2f, R.string.speed_tier_4mbps_title, R.string.speed_tier_4mbps_desc, R.drawable.ic_speed),
            AppSpeedOption(8f, 4f, R.string.speed_tier_8mbps_title, R.string.speed_tier_8mbps_desc, R.drawable.ic_shield),
            AppSpeedOption(15f, 7.5f, R.string.speed_tier_15mbps_title, R.string.speed_tier_15mbps_desc, R.drawable.ic_speed),
            AppSpeedOption(-1f, -1f, R.string.tier_blocked_title, R.string.tier_blocked_desc, R.drawable.ic_close),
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
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                        tint = scheme.primary,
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

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEach { opt ->
                    val isSelected = when {
                        opt.dlMbps == -1f -> isBlocked
                        opt.dlMbps == 0f -> currentDlBps == null && !isBlocked
                        else -> {
                            val targetBps = (opt.dlMbps * 125_000L).toLong()
                            currentDlBps != null && kotlin.math.abs(currentDlBps - targetBps) < 50_000L
                        }
                    }
                    val isDestructive = opt.dlMbps == -1f

                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTier(opt.dlMbps, opt.ulMbps)
                        },
                        shape = Radius400,
                        color = when {
                            isSelected && isDestructive -> scheme.error
                            isSelected -> scheme.primary
                            else -> scheme.surface
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                painter = painterResource(opt.iconRes),
                                contentDescription = null,
                                tint = when {
                                    isSelected -> scheme.onPrimary
                                    isDestructive -> scheme.error
                                    else -> scheme.primary
                                },
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(opt.titleRes),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isSelected -> scheme.onPrimary
                                        isDestructive -> scheme.error
                                        else -> scheme.onSurface
                                    },
                                )
                                Text(
                                    text = stringResource(opt.descRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) scheme.onPrimary.copy(alpha = 0.85f) else scheme.onSurfaceVariant,
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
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
                    OutlinedTextField(
                        value = dlInput,
                        onValueChange = onDlChanged,
                        label = { Text(stringResource(R.string.custom_speed_dl_label)) },
                        suffix = { Text(suffix) },
                        isError = hasError,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = Radius400,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = ulInput,
                        onValueChange = onUlChanged,
                        label = { Text(stringResource(R.string.custom_speed_ul_label)) },
                        suffix = { Text(suffix) },
                        isError = hasError,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = Radius400,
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
    val shadowTint = scheme.onSurface.copy(alpha = 0.07f)

    OutlinedTextField(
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
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = scheme.surface,
            unfocusedContainerColor = scheme.surface,
            focusedBorderColor = scheme.primary,
            unfocusedBorderColor = Color.Transparent,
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

    val containerColor by animateColorAsState(
        targetValue = if (isSelectedPill) scheme.primary else scheme.surface,
        animationSpec = tween(180),
        label = "appRowBg",
    )
    val titleColor = if (isSelectedPill) scheme.onPrimary else scheme.onSurface
    val subtitleColor = if (isSelectedPill) scheme.onPrimary.copy(alpha = 0.82f) else scheme.onSurfaceVariant
    val dividerColor = if (isSelectedPill) scheme.onPrimary.copy(alpha = 0.28f) else scheme.outlineVariant
    val shadowTint = if (isSelectedPill) scheme.primary.copy(alpha = 0.26f) else scheme.onSurface.copy(alpha = 0.06f)

    Surface(
        onClick = {
            if (showSelectionCircle && !perAppCustomSupported) {
                onToggleSelection()
            } else {
                onQuickBadgeClick()
            }
        },
        enabled = perAppCustomSupported || showSelectionCircle,
        shape = Radius400,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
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
                                when {
                                    rule.isSelected && isSelectedPill -> scheme.onPrimary
                                    rule.isSelected -> scheme.primary
                                    else -> Color.Transparent
                                },
                            )
                            .border(
                                width = 1.5.dp,
                                color = when {
                                    isSelectedPill -> scheme.onPrimary
                                    rule.isSelected -> scheme.primary
                                    else -> scheme.outline
                                },
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (rule.isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelectedPill) scheme.primary else scheme.onPrimary),
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isSelectedPill) scheme.onPrimary.copy(alpha = 0.16f) else scheme.surfaceContainer),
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
                        tint = if (isSelectedPill) scheme.onPrimary else scheme.onSurfaceVariant,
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
                Text(
                    text = rule.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (perAppCustomSupported) {
                val badgeText = when {
                    isBlocked -> stringResource(R.string.badge_app_blocked)
                    hasCustom -> {
                        val bps = rule.customDownloadBytesPerSec!!
                        val kbps = (bps * 8.0) / 1000.0
                        if (kbps < 950.0) "${kbps.toInt()} Kbps"
                        else "${(kbps / 1000.0).toInt().coerceAtLeast(1)} Mbps"
                    }
                    else -> stringResource(R.string.badge_app_global)
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    SignalStrengthBars(
                        level = signalLevel,
                        isInverted = isSelectedPill,
                    )
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = when {
                            isBlocked -> scheme.error
                            isSelectedPill -> scheme.onPrimary
                            else -> scheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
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
                    tint = if (isSelectedPill) scheme.onPrimary else scheme.onSurfaceVariant,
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
