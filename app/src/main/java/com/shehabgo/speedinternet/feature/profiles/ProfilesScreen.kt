package com.shehabgo.speedinternet.feature.profiles

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.model.BudgetCycle
import com.shehabgo.speedinternet.core.model.NetworkProfileRules
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SmartModeTriggerSource
import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.network.DataBudgetPolicy
import com.shehabgo.speedinternet.core.network.DataBudgetStage
import com.shehabgo.speedinternet.core.network.DataBudgetStatus
import com.shehabgo.speedinternet.ui.components.DsAlertVariant
import com.shehabgo.speedinternet.ui.components.ShimmerListPlaceholder
import com.shehabgo.speedinternet.ui.components.SignalStrengthBars
import com.shehabgo.speedinternet.ui.components.SmartModeLockedBanner
import com.shehabgo.speedinternet.ui.components.SpeedGaugeTopHeader
import com.shehabgo.speedinternet.ui.components.SpeedTierStepperControls
import com.shehabgo.speedinternet.ui.components.bytesPerSecToStepperMbps
import com.shehabgo.speedinternet.ui.components.resolveSmartModeDisplayName
import com.shehabgo.speedinternet.ui.components.showTopAlert
import com.shehabgo.speedinternet.feature.smartmodes.smartModeDisplayName
import com.shehabgo.speedinternet.feature.smartmodes.toDrawableRes
import com.shehabgo.speedinternet.ui.theme.Radius200
import com.shehabgo.speedinternet.ui.theme.Radius300
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.MotionTokens
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.Radius600
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.cardShadowColor

@Composable
fun ProfilesRoute(
    viewModel: ProfilesViewModel,
    snackbarHostState: SnackbarHostState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    loadAppIcon: suspend (String) -> ImageBitmap? = { null },
    onOpenSmartModeEditor: (modeId: String?) -> Unit = {},
) {
    val resources by rememberUpdatedState(LocalResources.current)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val saveError = (uiState as? ProfilesUiState.Content)?.saveError == true
    LaunchedEffect(saveError) {
        if (saveError) {
            snackbarHostState.showTopAlert(
                message = resources.getString(R.string.error_native_failed),
                variant = DsAlertVariant.Error,
                actionLabel = resources.getString(R.string.action_retry),
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            viewModel.onEvent(ProfilesEvent.OnDismissSaveError)
        }
    }

    ProfilesScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        contentPadding = contentPadding,
        modifier = modifier,
        loadAppIcon = loadAppIcon,
        onOpenSmartModeEditor = onOpenSmartModeEditor,
    )
}

@Composable
fun ProfilesScreen(
    uiState: ProfilesUiState,
    onEvent: (ProfilesEvent) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    loadAppIcon: suspend (String) -> ImageBitmap? = { null },
    onOpenSmartModeEditor: (modeId: String?) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.cardShadowColor()

    when (uiState) {
        ProfilesUiState.Loading -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(scheme.background)
                    .padding(contentPadding)
                    .padding(SpacingTokens.Spacing500),
            ) {
                ShimmerListPlaceholder(itemCount = 3)
            }
        }

        is ProfilesUiState.Content -> {
            val unlimitedLabel = stringResource(R.string.label_unlimited)

            val layoutDirection = LocalLayoutDirection.current
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(scheme.background)
                    .padding(
                        top = contentPadding.calculateTopPadding(),
                        start = contentPadding.calculateStartPadding(layoutDirection),
                        end = contentPadding.calculateEndPadding(layoutDirection),
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = contentPadding.calculateBottomPadding())
                    .padding(horizontal = SpacingTokens.Spacing500, vertical = SpacingTokens.Spacing200),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Spacing300),
            ) {
                val isAutoEnabled = uiState.rules.usePerNetworkProfiles
                val isFullyLockedByMode = uiState.isLockedBySmartMode
                val isWifiLocked = uiState.isWifiLockedBySmartMode
                val isCellularLocked = uiState.isCellularLockedBySmartMode
                val lockedModeName = if (uiState.hasAnyModeLock) {
                    resolveSmartModeDisplayName(
                        activeModeId = uiState.activeModeId,
                        activeScenario = uiState.activeScenario,
                        customModeName = uiState.activeCustomModeName,
                    )
                } else {
                    null
                }
                SpeedGaugeTopHeader(
                    title = stringResource(R.string.profiles_title),
                )

                if (lockedModeName != null) {
                    val bannerDesc = when {
                        isWifiLocked && !isCellularLocked -> stringResource(R.string.smart_mode_standby_wifi_only)
                        isCellularLocked && !isWifiLocked -> stringResource(R.string.smart_mode_standby_cellular_only)
                        else -> stringResource(R.string.smart_mode_locked_profiles_desc)
                    }
                    SmartModeLockedBanner(
                        modeName = lockedModeName,
                        description = bannerDesc,
                        onEditMode = {
                            onOpenSmartModeEditor(uiState.activeModeId ?: uiState.activeScenario?.name)
                        },
                        onSwitchToAuto = {
                            onEvent(ProfilesEvent.OnRestoreAutoMode)
                        },
                    )
                }

                val isAutoTriggeredMode = uiState.activeModeTriggerSource == SmartModeTriggerSource.WIFI ||
                    uiState.activeModeTriggerSource == SmartModeTriggerSource.CELLULAR
                val isToggleDisabled = isFullyLockedByMode && !isAutoTriggeredMode
                val toggleCardAlpha by animateFloatAsState(
                    targetValue = if (isToggleDisabled) 0.55f else 1f,
                    animationSpec = tween(200),
                    label = "profilesToggleAlpha",
                )

                // Floating White Auto-Switch Card (Tangerine Accent when active)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(toggleCardAlpha)
                        .shadow(
                            elevation = SpacingTokens.CardElevation,
                            shape = Radius500,
                            ambientColor = if (isAutoEnabled && !isFullyLockedByMode) scheme.primary.copy(alpha = 0.14f) else shadowTint,
                            spotColor = if (isAutoEnabled && !isFullyLockedByMode) scheme.primary.copy(alpha = 0.14f) else shadowTint,
                        ),
                    colors = CardDefaults.cardColors(containerColor = scheme.surface),
                    shape = Radius500,
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(Radius500)
                            .toggleable(
                                value = isAutoEnabled,
                                enabled = !isToggleDisabled,
                                role = Role.Switch,
                                onValueChange = { onEvent(ProfilesEvent.OnTogglePerNetwork(it)) },
                            )
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val toggleIconBg by animateColorAsState(
                            targetValue = if (isAutoEnabled) scheme.primary else scheme.primaryContainer,
                            animationSpec = tween(220),
                            label = "profilesToggleIconBg",
                        )
                        val toggleIconTint by animateColorAsState(
                            targetValue = if (isAutoEnabled) scheme.onPrimary else scheme.accentForeground,
                            animationSpec = tween(220),
                            label = "profilesToggleIconTint",
                        )
                        Surface(
                            shape = CircleShape,
                            color = toggleIconBg,
                            modifier = Modifier.size(46.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_network_switch),
                                    contentDescription = null,
                                    tint = toggleIconTint,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.profiles_auto_toggle_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (isAutoEnabled) {
                                    stringResource(R.string.profiles_auto_enabled_desc)
                                } else {
                                    stringResource(R.string.profiles_auto_disabled_desc)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = isAutoEnabled,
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
                }

                AnimatedVisibility(
                    visible = !isAutoEnabled,
                    enter = expandVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeIn(tween(180)),
                    exit = shrinkVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeOut(tween(140)),
                ) {
                    Text(
                        text = stringResource(R.string.profiles_auto_hint_off),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                val profileCardAlpha by animateFloatAsState(
                    targetValue = if (isAutoEnabled) 1f else 0.72f,
                    animationSpec = tween(220),
                    label = "profileCardAlpha",
                )

                SmartNetworkProfileCard(
                    iconRes = R.drawable.ic_wifi,
                    title = stringResource(R.string.profiles_wifi_title),
                    subtitle = stringResource(R.string.profiles_wifi_subtitle),
                    isCurrentNetwork = isAutoEnabled && !isWifiLocked && uiState.currentTransport == NetworkTransport.WIFI,
                    limit = uiState.rules.wifiLimit,
                    unit = uiState.preferredUnit,
                    unlimitedLabel = unlimitedLabel,
                    speedControlsEnabled = !isWifiLocked,
                    availableModes = uiState.availableModes,
                    selectedAutoModeId = uiState.rules.wifiAutoModeId,
                    onSelectAutoMode = { modeId ->
                        onEvent(ProfilesEvent.OnSelectAutoMode(ProfileTargetNetwork.WIFI, modeId))
                    },
                    onEditAutoMode = { modeId ->
                        onOpenSmartModeEditor(modeId)
                    },
                    selectedBudgetMb = uiState.dailyWifiBudgetMb,
                    budgetStatus = uiState.wifiBudgetStatus,
                    onSelectBudgetMb = { mb ->
                        onEvent(ProfilesEvent.OnSelectDailyBudget(ProfileTargetNetwork.WIFI, mb))
                    },
                    onConfigureBudget = {
                        onEvent(ProfilesEvent.OnOpenBudgetEditor(ProfileTargetNetwork.WIFI))
                    },
                    onSpeedChange = { dlMbps, ulMbps ->
                        onEvent(ProfilesEvent.OnSelectSpeedMbps(ProfileTargetNetwork.WIFI, dlMbps, ulMbps))
                    },
                    onCustomClick = {
                        onEvent(ProfilesEvent.OnEditProfile(ProfileTargetNetwork.WIFI))
                    },
                    modifier = Modifier
                        .animateContentSize(animationSpec = MotionTokens.SpatialSizeSpring)
                        .alpha(profileCardAlpha),
                )

                SmartNetworkProfileCard(
                    iconRes = R.drawable.ic_cellular,
                    title = stringResource(R.string.profiles_cellular_title),
                    subtitle = stringResource(R.string.profiles_cellular_subtitle),
                    isCurrentNetwork = isAutoEnabled && !isCellularLocked && uiState.currentTransport == NetworkTransport.CELLULAR,
                    limit = uiState.rules.cellularLimit,
                    unit = uiState.preferredUnit,
                    unlimitedLabel = unlimitedLabel,
                    speedControlsEnabled = !isCellularLocked,
                    availableModes = uiState.availableModes,
                    selectedAutoModeId = uiState.rules.cellularAutoModeId,
                    onSelectAutoMode = { modeId ->
                        onEvent(ProfilesEvent.OnSelectAutoMode(ProfileTargetNetwork.CELLULAR, modeId))
                    },
                    onEditAutoMode = { modeId ->
                        onOpenSmartModeEditor(modeId)
                    },
                    selectedBudgetMb = uiState.dailyCellularBudgetMb,
                    budgetStatus = uiState.cellularBudgetStatus,
                    onSelectBudgetMb = { mb ->
                        onEvent(ProfilesEvent.OnSelectDailyBudget(ProfileTargetNetwork.CELLULAR, mb))
                    },
                    onConfigureBudget = {
                        onEvent(ProfilesEvent.OnOpenBudgetEditor(ProfileTargetNetwork.CELLULAR))
                    },
                    onSpeedChange = { dlMbps, ulMbps ->
                        onEvent(ProfilesEvent.OnSelectSpeedMbps(ProfileTargetNetwork.CELLULAR, dlMbps, ulMbps))
                    },
                    onCustomClick = {
                        onEvent(ProfilesEvent.OnEditProfile(ProfileTargetNetwork.CELLULAR))
                    },
                    modifier = Modifier
                        .animateContentSize(animationSpec = MotionTokens.SpatialSizeSpring)
                        .alpha(profileCardAlpha),
                )

                Spacer(modifier = Modifier.height(SpacingTokens.Spacing400))
            }

            uiState.editingTarget?.let { target ->
                val titleRes = when (target) {
                    ProfileTargetNetwork.WIFI -> R.string.profiles_wifi_title
                    ProfileTargetNetwork.CELLULAR -> R.string.profiles_cellular_title
                }
                ProfileLimitEditorDialog(
                    title = stringResource(titleRes),
                    unit = uiState.preferredUnit,
                    dlInput = uiState.dlInput,
                    ulInput = uiState.ulInput,
                    hasError = uiState.inputError,
                    onDlChanged = { onEvent(ProfilesEvent.OnDlChanged(it)) },
                    onUlChanged = { onEvent(ProfilesEvent.OnUlChanged(it)) },
                    onApply = { onEvent(ProfilesEvent.OnApplyProfile) },
                    onDismiss = { onEvent(ProfilesEvent.OnDismissEditor) },
                )
            }

            uiState.budgetEditorTarget?.let { target ->
                val cfg = if (target == ProfileTargetNetwork.WIFI) uiState.wifiBudgetConfig else uiState.cellularBudgetConfig
                val st = if (target == ProfileTargetNetwork.WIFI) uiState.wifiBudgetStatus else uiState.cellularBudgetStatus
                val top = if (target == ProfileTargetNetwork.WIFI) uiState.wifiCycleTopApps else uiState.cellularCycleTopApps
                DataBudgetGuardSheet(
                    target = target,
                    initialConfig = cfg,
                    status = st,
                    cycleTopApps = top,
                    installedApps = uiState.installedApps,
                    loadAppIcon = loadAppIcon,
                    onSave = { updated -> onEvent(ProfilesEvent.OnSaveBudgetConfig(target, updated)) },
                    onResetCounter = { onEvent(ProfilesEvent.OnResetBudgetCounter(target)) },
                    onAddBonus100Mb = { onEvent(ProfilesEvent.OnAddBudgetBonusMb(target, 100)) },
                    onDismiss = { onEvent(ProfilesEvent.OnDismissBudgetEditor) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartNetworkProfileCard(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    isCurrentNetwork: Boolean,
    limit: SpeedLimitConfig,
    unit: SpeedUnit,
    unlimitedLabel: String,
    selectedBudgetMb: Int,
    budgetStatus: DataBudgetStatus,
    onSelectBudgetMb: (Int) -> Unit,
    onConfigureBudget: () -> Unit,
    onSpeedChange: (dlMbps: Float, ulMbps: Float) -> Unit,
    onCustomClick: () -> Unit,
    modifier: Modifier = Modifier,
    speedControlsEnabled: Boolean = true,
    availableModes: List<SmartModeProfile> = emptyList(),
    selectedAutoModeId: String? = null,
    onSelectAutoMode: (String?) -> Unit = {},
    onEditAutoMode: (String) -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val assignedMode = availableModes.firstOrNull { it.id == selectedAutoModeId }
    val effectiveSpeedEnabled = speedControlsEnabled && assignedMode == null
    val currentDlMbps = bytesPerSecToStepperMbps(limit.downloadBytesPerSec)
    val isBlocked = limit.isBlocked
    val shadowTint = when {
        isBlocked -> scheme.error.copy(alpha = 0.12f)
        isCurrentNetwork -> scheme.primary.copy(alpha = 0.14f)
        else -> scheme.cardShadowColor()
    }

    val signalBars = when {
        isBlocked -> 0
        limit.downloadBytesPerSec <= 0L -> 4
        currentDlMbps >= 12f -> 4
        currentDlMbps >= 6f -> 3
        currentDlMbps >= 2f -> 2
        else -> 1
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        shape = Radius500,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = SpacingTokens.CardElevation,
                shape = Radius500,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isCurrentNetwork) scheme.primary else scheme.primaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            tint = if (isCurrentNetwork) scheme.onPrimary else scheme.accentForeground,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isCurrentNetwork) {
                            Surface(
                                shape = Radius200,
                                color = scheme.tertiaryContainer,
                            ) {
                                Text(
                                    text = stringResource(R.string.profiles_connected_now),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SignalStrengthBars(level = signalBars)
                    val speedAlpha by animateFloatAsState(
                        targetValue = if (effectiveSpeedEnabled) 1f else 0.45f,
                        animationSpec = tween(200),
                        label = "profileSpeedAlpha",
                    )
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCustomClick()
                        },
                        enabled = effectiveSpeedEnabled,
                        shape = CircleShape,
                        color = scheme.surfaceContainer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .alpha(speedAlpha),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tune),
                                contentDescription = null,
                                tint = scheme.accentForeground,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(R.string.action_custom_short),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (availableModes.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.profiles_auto_mode_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val isAutoSelected = assignedMode == null
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectAutoMode(null)
                            },
                            shape = CircleShape,
                            color = if (isAutoSelected) scheme.primary else scheme.surfaceContainer,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tune),
                                    contentDescription = null,
                                    tint = if (isAutoSelected) scheme.onPrimary else scheme.accentForeground,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.scenario_auto_personal),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAutoSelected) scheme.onPrimary else scheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }

                        for (mode in availableModes) {
                            val selected = assignedMode?.id == mode.id
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectAutoMode(mode.id)
                                },
                                shape = CircleShape,
                                color = if (selected) scheme.primary else scheme.surfaceContainer,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(mode.icon.toDrawableRes()),
                                        contentDescription = null,
                                        tint = if (selected) scheme.onPrimary else scheme.accentForeground,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = smartModeDisplayName(mode),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) scheme.onPrimary else scheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    if (assignedMode != null) {
                        Surface(
                            shape = Radius300,
                            color = scheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    painter = painterResource(assignedMode.icon.toDrawableRes()),
                                    contentDescription = null,
                                    tint = scheme.accentForeground,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(
                                        R.string.profiles_auto_mode_active_fmt,
                                        smartModeDisplayName(assignedMode),
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.accentForeground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onEditAutoMode(assignedMode.id)
                                    },
                                    shape = CircleShape,
                                    color = scheme.surface,
                                ) {
                                    Text(
                                        text = stringResource(R.string.profiles_auto_mode_edit),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.accentForeground,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val stepperAlpha by animateFloatAsState(
                targetValue = if (effectiveSpeedEnabled) 1f else 0.45f,
                animationSpec = tween(200),
                label = "profileStepperAlpha",
            )
            SpeedTierStepperControls(
                currentDlMbps = currentDlMbps,
                onSpeedChange = onSpeedChange,
                enabled = effectiveSpeedEnabled,
                compact = true,
                showDescription = false,
                modifier = Modifier.alpha(stepperAlpha),
            )

            HorizontalDivider(
                color = scheme.outlineVariant.copy(alpha = 0.25f),
                thickness = 1.dp,
            )

            EmbeddedDataBudgetSection(
                selectedBudgetMb = selectedBudgetMb,
                status = budgetStatus,
                onSelectBudgetMb = onSelectBudgetMb,
                onConfigure = onConfigureBudget,
            )
        }
    }
}

@Composable
private fun EmbeddedDataBudgetSection(
    selectedBudgetMb: Int,
    status: DataBudgetStatus,
    onSelectBudgetMb: (Int) -> Unit,
    onConfigure: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val isActive = selectedBudgetMb > 0
    val cycleLabelRes = when (status.cycle) {
        BudgetCycle.DAILY -> R.string.budget_cycle_daily
        BudgetCycle.WEEKLY -> R.string.budget_cycle_weekly
        BudgetCycle.MONTHLY -> R.string.budget_cycle_monthly
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_bolt),
                contentDescription = null,
                tint = if (isActive) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.budget_guard_compact_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (isActive && status.budgetBytes > 0L) {
                val badgeColor = when (status.stage) {
                    DataBudgetStage.EXCEEDED_100 -> scheme.error
                    DataBudgetStage.WARNING_80 -> scheme.primary
                    else -> scheme.tertiary
                }
                Text(
                    text = "${stringResource(cycleLabelRes)} · ${status.percentUsed}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                )
            }
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onConfigure()
                },
                shape = CircleShape,
                color = scheme.primaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.budget_configure_btn),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.accentForeground,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (presetMb in DataBudgetPolicy.PRESET_BUDGETS_MB) {
                val selected = presetMb == selectedBudgetMb
                val label = when (presetMb) {
                    0 -> stringResource(R.string.budget_off)
                    1024 -> "1 GB"
                    2048 -> "2 GB"
                    5120 -> "5 GB"
                    else -> "$presetMb MB"
                }
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectBudgetMb(presetMb)
                    },
                    shape = CircleShape,
                    color = if (selected) scheme.primary else scheme.surfaceContainer,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.let { base ->
                            if (presetMb > 0) base.copy(textDirection = TextDirection.Ltr) else base
                        },
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) scheme.onPrimary else scheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                    )
                }
            }
            val isCustomValue = selectedBudgetMb > 0 && selectedBudgetMb !in DataBudgetPolicy.PRESET_BUDGETS_MB
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onConfigure()
                },
                shape = CircleShape,
                color = if (isCustomValue) scheme.primary else scheme.surfaceContainer,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(
                    text = if (isCustomValue) {
                        SpeedFormatter.formatBytes(selectedBudgetMb.toLong() * 1024L * 1024L)
                    } else {
                        stringResource(R.string.action_customize)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isCustomValue) scheme.onPrimary else scheme.accentForeground,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = isActive && status.budgetBytes > 0L,
            enter = expandVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeIn(tween(180)),
            exit = shrinkVertically(animationSpec = MotionTokens.SpatialSizeSpring) + fadeOut(tween(140)),
        ) {
            if (isActive && status.budgetBytes > 0L) {
                val progress = (status.percentUsed / 100f).coerceIn(0f, 1f)
                val barColor = when (status.stage) {
                    DataBudgetStage.EXCEEDED_100 -> scheme.error
                    DataBudgetStage.WARNING_80 -> scheme.primary
                    else -> scheme.tertiary
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.budget_used_fmt,
                                SpeedFormatter.formatBytes(status.usedBytes),
                                SpeedFormatter.formatBytes(status.budgetBytes),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = stringResource(
                                R.string.budget_remaining_fmt,
                                SpeedFormatter.formatBytes(status.remainingBytes),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = barColor,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = barColor,
                        trackColor = scheme.surfaceContainer,
                    )
                    val safeDaily = status.dailySafeAllowanceBytes
                    val estMins = status.estimatedMinutesLeft
                    val stageHint = when {
                        status.stage == DataBudgetStage.EXCEEDED_100 -> stringResource(R.string.budget_stage_exceeded)
                        status.stage == DataBudgetStage.WARNING_80 -> stringResource(R.string.budget_stage_warning)
                        safeDaily != null -> stringResource(
                            if (status.isOverDailyPace) R.string.budget_pace_over_fmt else R.string.budget_pace_safe_fmt,
                            SpeedFormatter.formatBytes(safeDaily),
                            status.daysRemainingInCycle,
                        )
                        estMins != null -> stringResource(R.string.budget_eta_mins_fmt, estMins)
                        else -> stringResource(R.string.budget_stage_normal)
                    }
                    Text(
                        text = stageHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status.isOverDailyPace) scheme.error else scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileLimitEditorDialog(
    title: String,
    unit: SpeedUnit,
    dlInput: String,
    ulInput: String,
    hasError: Boolean,
    onDlChanged: (String) -> Unit,
    onUlChanged: (String) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val suffix = when (unit) {
        SpeedUnit.KB_PER_SEC -> "KB/s"
        SpeedUnit.MB_PER_SEC -> "MB/s"
        SpeedUnit.MBPS -> "Mbps"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = Radius600,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.custom_speed_zero_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val scheme = MaterialTheme.colorScheme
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
                    label = { Text(stringResource(R.string.label_download)) },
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
                    label = { Text(stringResource(R.string.label_upload)) },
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
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onApply,
                shape = Radius400,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Preview(name = "Profiles Content Preview", showBackground = true)
@Composable
private fun ProfilesScreenContentPreview() {
    SpeedInternetTheme(darkTheme = false) {
        ProfilesScreen(
            uiState = ProfilesUiState.Content(
                rules = NetworkProfileRules(
                    usePerNetworkProfiles = true,
                    wifiLimit = SpeedLimitConfig(
                        downloadBytesPerSec = 1_000_000L,
                        uploadBytesPerSec = 1_000_000L,
                    ),
                    cellularLimit = SpeedLimitConfig(
                        downloadBytesPerSec = 250_000L,
                        uploadBytesPerSec = 250_000L,
                    ),
                ),
                currentTransport = NetworkTransport.WIFI,
                preferredUnit = SpeedUnit.MBPS,
                editingTarget = null,
                dlInput = "",
                ulInput = "",
                inputError = false,
                saveError = false,
            ),
            onEvent = {},
            contentPadding = PaddingValues(),
        )
    }
}
