package com.shehabgo.speedinternet.feature.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SmartModeTriggerSource
import com.shehabgo.speedinternet.feature.smartmodes.smartModeDisplayName
import com.shehabgo.speedinternet.feature.smartmodes.toDrawableRes
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.data.WeeklyAppUsage
import com.shehabgo.speedinternet.core.model.LastSessionSummary
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedPreset
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.TrafficSnapshot
import com.shehabgo.speedinternet.core.model.VpnConnectionState
import com.shehabgo.speedinternet.core.model.VpnErrorType
import com.shehabgo.speedinternet.core.network.DataBudgetStage
import com.shehabgo.speedinternet.core.network.DataBudgetStatus
import com.shehabgo.speedinternet.core.network.SmartInsight
import com.shehabgo.speedinternet.core.network.SmartScenario
import com.shehabgo.speedinternet.core.network.SmartSpeedTestRecommendation
import com.shehabgo.speedinternet.core.network.SpeedTestEngine
import com.shehabgo.speedinternet.core.network.SpeedTestError
import com.shehabgo.speedinternet.core.network.SpeedTestPhase
import com.shehabgo.speedinternet.core.network.SpeedTestRecommendationKind
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import com.shehabgo.speedinternet.feature.apps.QuickSpeedPickerSheet
import com.shehabgo.speedinternet.ui.components.DsAlertVariant
import com.shehabgo.speedinternet.ui.components.DsButton
import com.shehabgo.speedinternet.ui.components.DsButtonSize
import com.shehabgo.speedinternet.ui.components.DsButtonVariant
import com.shehabgo.speedinternet.ui.components.DsChip
import com.shehabgo.speedinternet.ui.components.DsChipVariant
import com.shehabgo.speedinternet.ui.components.NonLinearSpeedometerGauge
import com.shehabgo.speedinternet.ui.components.PocketHairlineDivider
import com.shehabgo.speedinternet.ui.components.ShimmerListPlaceholder
import com.shehabgo.speedinternet.ui.components.SpeedGaugeTopHeader
import com.shehabgo.speedinternet.ui.components.SpeedSparklineCard
import com.shehabgo.speedinternet.ui.components.SpeedometerVisualMode
import com.shehabgo.speedinternet.ui.components.SplitSpeedMetricCard
import com.shehabgo.speedinternet.ui.components.TactileSpeedStepper
import com.shehabgo.speedinternet.ui.components.VpnDisclosureDialog
import com.shehabgo.speedinternet.ui.components.bytesPerSecToStepperMbps
import com.shehabgo.speedinternet.ui.components.formatStepperSpeedLabel
import com.shehabgo.speedinternet.ui.components.showTopAlert
import com.shehabgo.speedinternet.ui.theme.MotionTokens
import com.shehabgo.speedinternet.ui.theme.Radius300
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.cardShadowColor
import com.shehabgo.speedinternet.ui.theme.isDarkSurface
import com.shehabgo.speedinternet.ui.theme.tactilePressScale
import java.util.Locale

@Composable
fun DashboardRoute(
    viewModel: DashboardViewModel,
    appsRepository: InstalledAppsRepository,
    onToggleVpn: () -> Unit,
    onNavigateToProfiles: () -> Unit,
    snackbarHostState: SnackbarHostState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onSpeedTestCompleted: (isDashboardSheetOpen: () -> Boolean) -> Unit = {},
    onOpenSmartModeEditor: (modeId: String?, openCreateNew: Boolean) -> Unit = { _, _ -> },
) {
    val resources by rememberUpdatedState(LocalResources.current)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Demand-driven per-UID telemetry: active ONLY while Dashboard is visible on screen.
    DisposableEffect(lifecycleOwner) {
        var acquired = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (!acquired) {
                        acquired = true
                        VpnStateHolder.acquireUidMonitorObserver()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (acquired) {
                        acquired = false
                        VpnStateHolder.releaseUidMonitorObserver()
                    }
                }
                else -> Unit
            }
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            acquired = true
            VpnStateHolder.acquireUidMonitorObserver()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (acquired) {
                acquired = false
                VpnStateHolder.releaseUidMonitorObserver()
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                DashboardEffect.ToggleVpn -> onToggleVpn()
                is DashboardEffect.ShowLimitFeedback -> {
                    val unit = (viewModel.uiState.value as? DashboardUiState.Content)?.preferredUnit
                        ?: SpeedUnit.MBPS
                    val unlimited = resources.getString(R.string.label_unlimited)
                    val blocked = resources.getString(R.string.label_blocked_short)
                    val isBlocked = effect.downloadBytesPerSec == SpeedUnit.BLOCKED
                    val formatted = SpeedFormatter.formatRate(effect.downloadBytesPerSec, unit, unlimited, blocked)
                    val msg = if (isBlocked) {
                        resources.getString(
                            if (effect.isVpnActive) R.string.snackbar_limit_blocked_live else R.string.snackbar_limit_blocked_idle,
                        )
                    } else {
                        resources.getString(
                            if (effect.isVpnActive) R.string.snackbar_limit_applied_live else R.string.snackbar_limit_saved_idle,
                            formatted,
                        )
                    }
                    val variant = when {
                        isBlocked -> DsAlertVariant.Warning
                        effect.isVpnActive -> DsAlertVariant.Success
                        else -> DsAlertVariant.Info
                    }
                    val result = snackbarHostState.showTopAlert(
                        message = msg,
                        variant = variant,
                        actionLabel = if (!effect.isVpnActive) resources.getString(R.string.action_start_now) else null,
                        duration = if (effect.isVpnActive && !isBlocked) SnackbarDuration.Short else SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed && !effect.isVpnActive) {
                        onToggleVpn()
                    }
                }
                is DashboardEffect.ShowSpeedTestError -> {
                    val errorRes = when (effect.error) {
                        SpeedTestError.NO_INTERNET -> R.string.speed_test_error_no_internet
                        SpeedTestError.TIMEOUT -> R.string.speed_test_error_timeout
                        SpeedTestError.SERVER_UNREACHABLE -> R.string.speed_test_error_server
                    }
                    val result = snackbarHostState.showTopAlert(
                        message = resources.getString(errorRes),
                        variant = DsAlertVariant.Error,
                        actionLabel = resources.getString(R.string.action_retry),
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.onEvent(DashboardEvent.OnStartSpeedTest)
                    }
                }
                DashboardEffect.SpeedTestCompleted -> {
                    onSpeedTestCompleted {
                        val content = viewModel.uiState.value as? DashboardUiState.Content
                        content != null && (
                            content.isCustomSheetOpen ||
                                content.editingActiveApp != null ||
                                content.isDisclosureDialogOpen ||
                                content.speedTestState.isRunning
                            )
                    }
                }
                is DashboardEffect.ShowScenarioApplied -> {
                    val scenarioName = when (effect.scenario) {
                        SmartScenario.DATA_SAVER -> resources.getString(R.string.scenario_data_saver)
                        SmartScenario.GAMING_PING -> resources.getString(R.string.scenario_gaming)
                        SmartScenario.NIGHT_SLEEP -> resources.getString(R.string.scenario_night)
                        null -> effect.customModeName ?: resources.getString(R.string.smart_mode_custom_default_name)
                    }
                    val msg = resources.getString(R.string.scenario_applied_fmt, scenarioName)
                    val result = snackbarHostState.showTopAlert(
                        message = msg,
                        variant = DsAlertVariant.Success,
                        actionLabel = resources.getString(R.string.action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.onEvent(DashboardEvent.OnRestoreAutoScenario)
                    }
                }
                DashboardEffect.ShowAutoModeRestored -> {
                    snackbarHostState.showTopAlert(
                        message = resources.getString(R.string.scenario_auto_restored),
                        variant = DsAlertVariant.Info,
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }

    val contentState = uiState as? DashboardUiState.Content
    val connError = (contentState?.connectionState as? VpnConnectionState.Error)?.errorType
    val persistenceError = contentState?.persistenceError == true
    LaunchedEffect(connError, persistenceError) {
        if (connError != null || persistenceError) {
            val errorMsgRes = when (connError) {
                VpnErrorType.PERMISSION_DENIED -> R.string.error_permission_denied
                VpnErrorType.REVOKED_BY_SYSTEM_OR_OTHER_VPN -> R.string.error_revoked
                VpnErrorType.TUN_ESTABLISH_FAILED -> R.string.error_tun_failed
                VpnErrorType.NATIVE_ENGINE_FAILED -> R.string.error_native_failed
                VpnErrorType.FOREGROUND_START_NOT_ALLOWED -> R.string.error_foreground_not_allowed
                null -> R.string.error_native_failed
            }
            val result = snackbarHostState.showTopAlert(
                message = resources.getString(errorMsgRes),
                variant = DsAlertVariant.Error,
                actionLabel = resources.getString(R.string.action_retry),
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            viewModel.onEvent(DashboardEvent.OnDismissError)
            if (result == SnackbarResult.ActionPerformed && connError != null) {
                onToggleVpn()
            }
        }
    }

    DashboardScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        loadIcon = appsRepository::loadAppIcon,
        loadLabel = appsRepository::loadAppLabel,
        onNavigateToProfiles = onNavigateToProfiles,
        onOpenSmartModeEditor = onOpenSmartModeEditor,
        contentPadding = contentPadding,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
// OptIn(ExperimentalMaterial3Api::class) is required for Material 3 ModalBottomSheet.
// Stable alternative: replace ModalBottomSheet with a standard AlertDialog / Dialog surface.
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onEvent: (DashboardEvent) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    loadIcon: suspend (String) -> ImageBitmap? = { null },
    loadLabel: suspend (String) -> String = { it.substringAfterLast('.') },
    onNavigateToProfiles: () -> Unit = {},
    onOpenSmartModeEditor: (modeId: String?, openCreateNew: Boolean) -> Unit = { _, _ -> },
) {
    val scheme = MaterialTheme.colorScheme

    when (uiState) {
        DashboardUiState.Loading -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(scheme.background)
                    .padding(contentPadding)
                    .padding(SpacingTokens.Spacing500),
            ) {
                ShimmerListPlaceholder(itemCount = 4)
            }
        }

        is DashboardUiState.Content -> {
            val unlimitedLabel = stringResource(R.string.label_unlimited)
            val blockedLabel = stringResource(R.string.label_blocked_short)
            val dlLimitLabel by remember(uiState.activeLimit.downloadBytesPerSec, uiState.preferredUnit, unlimitedLabel, blockedLabel) {
                derivedStateOf {
                    SpeedFormatter.formatRate(
                        uiState.activeLimit.downloadBytesPerSec,
                        uiState.preferredUnit,
                        unlimitedLabel,
                        blockedLabel,
                    )
                }
            }
            val ulLimitLabel by remember(uiState.activeLimit.uploadBytesPerSec, uiState.preferredUnit, unlimitedLabel, blockedLabel) {
                derivedStateOf {
                    SpeedFormatter.formatRate(
                        uiState.activeLimit.uploadBytesPerSec,
                        uiState.preferredUnit,
                        unlimitedLabel,
                        blockedLabel,
                    )
                }
            }

            val isActive = uiState.connectionState.isActive
            val isTransitioning = uiState.connectionState.isTransitioning
            val testState = uiState.speedTestState
            val isSpeedTesting = testState.isRunning
            val hasCompletedTest = testState.phase == SpeedTestPhase.COMPLETED

            val liveDlBps = uiState.trafficSnapshot.downloadSpeedBytesPerSec
            val liveUlBps = uiState.trafficSnapshot.uploadSpeedBytesPerSec
            val liveDlMbps = remember(liveDlBps) { (liveDlBps * 8.0 / 1_000_000.0).toFloat() }
            val liveUlMbps = remember(liveUlBps) { (liveUlBps * 8.0 / 1_000_000.0).toFloat() }

            // Show speed-test values only while testing or during the brief post-test summary
            // (when VPN is active, DashboardViewModel automatically returns to live traffic after 5s
            // and clears any previous offline test immediately upon connecting).
            val showTestMetrics = isSpeedTesting || hasCompletedTest

            val shownDlMbps = when {
                showTestMetrics -> testState.downloadMbps
                isActive -> liveDlMbps
                else -> 0f
            }
            val shownUlMbps = when {
                showTestMetrics -> testState.uploadMbps
                isActive -> liveUlMbps
                else -> 0f
            }
            val (dlDisplayValue, dlDisplayUnit) = remember(shownDlMbps, isActive, showTestMetrics) {
                if (showTestMetrics || isActive) {
                    SpeedTestEngine.formatSpeedDisplay(shownDlMbps)
                } else {
                    "0.00" to "Mbps"
                }
            }
            val (ulDisplayValue, ulDisplayUnit) = remember(shownUlMbps, isActive, showTestMetrics) {
                if (showTestMetrics || isActive) {
                    SpeedTestEngine.formatSpeedDisplay(shownUlMbps)
                } else {
                    "0.00" to "Mbps"
                }
            }

            val gaugeLiveMbps = when {
                isSpeedTesting -> testState.liveGaugeMbps
                showTestMetrics -> testState.downloadMbps
                isActive -> liveDlMbps
                else -> 0f
            }
            val (gaugeDisplayValue, gaugeDisplayUnit) = remember(gaugeLiveMbps, isActive, showTestMetrics) {
                if (showTestMetrics || isActive) {
                    SpeedTestEngine.formatSpeedDisplay(gaugeLiveMbps)
                } else {
                    "0.00" to "Mbps"
                }
            }

            val totalDlFormatted = remember(uiState.trafficSnapshot.totalDownloadedBytes) {
                SpeedFormatter.formatBytes(uiState.trafficSnapshot.totalDownloadedBytes)
            }
            val totalUlFormatted = remember(uiState.trafficSnapshot.totalUploadedBytes) {
                SpeedFormatter.formatBytes(uiState.trafficSnapshot.totalUploadedBytes)
            }

            val shortNetworkName = when (uiState.physicalTransport) {
                NetworkTransport.WIFI -> stringResource(R.string.network_wifi)
                NetworkTransport.CELLULAR -> stringResource(R.string.network_cellular)
                NetworkTransport.OTHER -> stringResource(R.string.network_other)
                NetworkTransport.NONE -> stringResource(R.string.network_none)
            }
            val networkIconRes = when (uiState.physicalTransport) {
                NetworkTransport.WIFI -> R.drawable.ic_wifi
                NetworkTransport.CELLULAR -> R.drawable.ic_cellular
                else -> R.drawable.ic_shield
            }

            val gaugeMode = when {
                testState.phase == SpeedTestPhase.PINGING -> SpeedometerVisualMode.CONNECTING
                isSpeedTesting || showTestMetrics -> SpeedometerVisualMode.MEASURING
                isTransitioning -> SpeedometerVisualMode.CONNECTING
                isActive -> SpeedometerVisualMode.MEASURING
                else -> SpeedometerVisualMode.IDLE
            }

            val gaugeStatusLabel = when {
                testState.phase == SpeedTestPhase.PINGING -> stringResource(R.string.speed_test_pinging)
                testState.phase == SpeedTestPhase.DOWNLOADING -> stringResource(R.string.speed_test_downloading)
                testState.phase == SpeedTestPhase.UPLOADING -> stringResource(R.string.speed_test_uploading)
                uiState.connectionState == VpnConnectionState.Connecting -> stringResource(R.string.status_connecting)
                uiState.connectionState == VpnConnectionState.Disconnecting -> stringResource(R.string.status_disconnecting)
                uiState.connectionState is VpnConnectionState.Connected -> stringResource(
                    R.string.network_subtitle_active,
                    SpeedFormatter.formatDuration(uiState.elapsedMs),
                )
                uiState.connectionState is VpnConnectionState.Error -> stringResource(R.string.status_error)
                else -> stringResource(R.string.status_disconnected)
            }

            val gaugeDirectionIcon = if (testState.phase == SpeedTestPhase.UPLOADING) {
                R.drawable.ic_arrow_upward
            } else {
                R.drawable.ic_arrow_downward
            }

            val gaugeSecondaryBadge = when (testState.phase) {
                SpeedTestPhase.DOWNLOADING -> stringResource(R.string.speed_test_downloading)
                SpeedTestPhase.UPLOADING -> stringResource(R.string.speed_test_uploading)
                SpeedTestPhase.COMPLETED -> {
                    val ping = testState.pingMs ?: 0
                    if (showTestMetrics && ping > 0) {
                        when {
                            testState.measuredViaVpn -> stringResource(R.string.speed_test_via_vpn_fmt, ping)
                            isActive -> stringResource(R.string.speed_test_line_speed_fmt, ping)
                            else -> stringResource(R.string.speed_test_ping_fmt, ping)
                        }
                    } else {
                        null
                    }
                }
                else -> null
            }

            val gaugeActionLabel = when {
                isSpeedTesting -> stringResource(R.string.action_stop_test)
                hasCompletedTest && showTestMetrics -> stringResource(R.string.action_test_again)
                else -> stringResource(R.string.action_test_speed)
            }
            val gaugeActionIcon = if (isSpeedTesting) R.drawable.ic_close else R.drawable.ic_speed
            val onGaugeAction: () -> Unit = {
                if (isSpeedTesting) {
                    onEvent(DashboardEvent.OnCancelSpeedTest)
                } else {
                    onEvent(DashboardEvent.OnStartSpeedTest)
                }
            }

            var showPrivacyInfo by remember { mutableStateOf(false) }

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
                // 1. Unified Top Utility Bar (Privacy shield + centered title + symmetrical balance spacer)
                SpeedGaugeTopHeader(
                    title = stringResource(R.string.dashboard_header_title),
                    subtitle = if (isActive) SpeedFormatter.formatDuration(uiState.elapsedMs) else null,
                    subtitleAccent = isActive,
                    leadingIconRes = R.drawable.ic_shield,
                    leadingContentDescription = stringResource(R.string.disclosure_title),
                    leadingIconTint = if (isActive) scheme.accentForeground else scheme.onSurfaceVariant,
                    onLeadingClick = { showPrivacyInfo = true },
                )

                // 2. Top Split Download / Upload Metric Card
                SplitSpeedMetricCard(
                    downloadLabel = stringResource(R.string.label_download),
                    downloadValue = dlDisplayValue,
                    downloadUnit = dlDisplayUnit,
                    downloadSubtext = stringResource(R.string.label_speed_limit_fmt, dlLimitLabel),
                    uploadLabel = stringResource(R.string.label_upload),
                    uploadValue = ulDisplayValue,
                    uploadUnit = ulDisplayUnit,
                    uploadSubtext = stringResource(R.string.label_speed_limit_fmt, ulLimitLabel),
                    isPopulated = showTestMetrics || isActive || uiState.trafficSnapshot.totalDownloadedBytes > 0L,
                )

                // 3. Centerpiece Non-Linear 0–100 Radial Speedometer Gauge (Hero Speed Test CTA + Buttonless Network Caption)
                NonLinearSpeedometerGauge(
                    liveSpeedMbps = gaugeLiveMbps,
                    displayValueText = gaugeDisplayValue,
                    displayUnitText = gaugeDisplayUnit,
                    statusLabel = gaugeStatusLabel,
                    mode = gaugeMode,
                    onClick = onGaugeAction,
                    directionIconRes = gaugeDirectionIcon,
                    actionIconRes = gaugeActionIcon,
                    actionLabel = gaugeActionLabel,
                    secondaryBadgeText = gaugeSecondaryBadge,
                    isActionDestructive = isSpeedTesting,
                    networkLabel = shortNetworkName,
                    networkIconRes = networkIconRes,
                    isNetworkHighlighted = isActive || uiState.usePerNetworkProfiles,
                )

                // 3b. Smart Post-Speed-Test Recommendation (1-tap apply, dismissible, 0 borders)
                val speedRec = uiState.speedTestRecommendation
                AnimatedVisibility(
                    visible = speedRec != null,
                    enter = expandVertically(MotionTokens.SpatialSizeSpring) + fadeIn(tween(180)),
                    exit = shrinkVertically(MotionTokens.SpatialSizeSpring) + fadeOut(tween(140)),
                ) {
                    if (speedRec != null) {
                        SmartSpeedTestRecommendationCard(
                            recommendation = speedRec,
                            onApply = {
                                onEvent(
                                    DashboardEvent.OnApplySpeedTestRecommendation(
                                        dlMbps = speedRec.suggestedDlMbps,
                                        ulMbps = speedRec.suggestedUlMbps,
                                    ),
                                )
                            },
                            onDismiss = { onEvent(DashboardEvent.OnDismissSpeedTestRecommendation) },
                        )
                    }
                }

                // 4. Tactile Instant Speed Stepper (Locked while a Smart Mode is active)
                val activeModeKey = uiState.activeModeId ?: uiState.activeScenario?.name
                val activeModeName = com.shehabgo.speedinternet.ui.components.resolveSmartModeDisplayName(
                    activeModeId = uiState.activeModeId,
                    activeScenario = uiState.activeScenario,
                    modes = uiState.smartModes,
                )
                val managedBadge = if (!uiState.isLockedBySmartMode && uiState.usePerNetworkProfiles) {
                    when (uiState.physicalTransport) {
                        NetworkTransport.WIFI -> stringResource(R.string.dashboard_managed_by_wifi)
                        NetworkTransport.CELLULAR -> stringResource(R.string.dashboard_managed_by_cellular)
                        else -> null
                    }
                } else {
                    null
                }

                val onApplySpeed = remember(onEvent) {
                    { dlMbps: Float, ulMbps: Float ->
                        onEvent(DashboardEvent.OnApplySpeedMbps(dlMbps, ulMbps))
                    }
                }
                val onOpenCustomSheet = remember(onEvent) {
                    { onEvent(DashboardEvent.OnOpenCustomSheet) }
                }
                val onEditLockedMode = remember(onOpenSmartModeEditor, activeModeKey) {
                    { onOpenSmartModeEditor(activeModeKey, false) }
                }
                val onSwitchToAuto = remember(onEvent) {
                    { onEvent(DashboardEvent.OnRestoreAutoScenario) }
                }
                val onSelectMode = remember(onEvent) {
                    { modeId: String -> onEvent(DashboardEvent.OnApplySmartMode(modeId)) }
                }
                val onEditMode = remember(onOpenSmartModeEditor) {
                    { modeId: String -> onOpenSmartModeEditor(modeId, false) }
                }
                val onOpenCustomize = remember(onOpenSmartModeEditor) {
                    { onOpenSmartModeEditor(null, false) }
                }

                val standbyDesc = if (uiState.isSmartModeStandby) {
                    when (uiState.activeModeScope) {
                        com.shehabgo.speedinternet.core.model.AppRuleScope.WIFI ->
                            stringResource(R.string.smart_mode_standby_wifi_only)
                        com.shehabgo.speedinternet.core.model.AppRuleScope.CELLULAR ->
                            stringResource(R.string.smart_mode_standby_cellular_only)
                        com.shehabgo.speedinternet.core.model.AppRuleScope.ALL -> null
                    }
                } else {
                    null
                }

                TactileSpeedStepper(
                    currentDlMbps = bytesPerSecToStepperMbps(uiState.activeLimit.downloadBytesPerSec),
                    preferredUnit = uiState.preferredUnit,
                    onSpeedChange = onApplySpeed,
                    onCustomClick = onOpenCustomSheet,
                    managedProfileBadge = managedBadge,
                    lockedByModeName = if (uiState.isLockedBySmartMode) activeModeName else null,
                    standbyModeName = if (uiState.isSmartModeStandby) activeModeName else null,
                    standbyModeDescription = standbyDesc,
                    onEditLockedMode = onEditLockedMode,
                    onSwitchToAuto = onSwitchToAuto,
                )

                // 4b. One-Tap Smart Scenarios & Custom Modes strip (tap = activate, long-press = customize)
                SmartScenariosStrip(
                    modes = uiState.smartModes,
                    activeModeId = activeModeKey,
                    isStandby = uiState.isSmartModeStandby,
                    triggerSource = uiState.activeModeTriggerSource,
                    onSelectAuto = onSwitchToAuto,
                    onSelectMode = onSelectMode,
                    onEditMode = onEditMode,
                    onOpenCustomize = onOpenCustomize,
                )

                // 4c. Live Daily Cellular Data Budget Guard banner (when enabled on Cellular)
                AnimatedVisibility(
                    visible = uiState.dataBudgetStatus.stage != DataBudgetStage.INACTIVE,
                    enter = expandVertically(MotionTokens.SpatialSizeSpring) + fadeIn(tween(180)),
                    exit = shrinkVertically(MotionTokens.SpatialSizeSpring) + fadeOut(tween(140)),
                ) {
                    if (uiState.dataBudgetStatus.stage != DataBudgetStage.INACTIVE) {
                        DataBudgetStatusBanner(
                            status = uiState.dataBudgetStatus,
                            onClick = onNavigateToProfiles,
                            onExtendBonus100Mb = {
                                onEvent(DashboardEvent.OnExtendBudgetBonus(uiState.dataBudgetStatus.transport, 100))
                            },
                        )
                    }
                }

                // Optional Last Session Summary (when idle after stopping a session)
                val summary = uiState.lastSessionSummary
                AnimatedVisibility(visible = !isActive && summary != null) {
                    if (summary != null) {
                        LastSessionSummaryCard(
                            summary = summary,
                            onDismiss = { onEvent(DashboardEvent.OnDismissLastSessionSummary) },
                        )
                    }
                }

                // 5b. On-Device Smart Consumption Insight (hidden while a Smart Mode locks rules)
                val insight = if (uiState.isLockedBySmartMode) null else uiState.smartInsight
                AnimatedVisibility(
                    visible = insight != null,
                    enter = expandVertically(MotionTokens.SpatialSizeSpring) + fadeIn(tween(200)),
                    exit = shrinkVertically(MotionTokens.SpatialSizeSpring) + fadeOut(tween(150)),
                ) {
                    if (insight != null) {
                        SmartConsumptionInsightCard(
                            insight = insight,
                            onApplyAppCap = { pkg, dlMbps ->
                                onEvent(
                                    DashboardEvent.OnApplySmartInsightLimit(
                                        packageName = pkg,
                                        dlMbps = dlMbps,
                                        ulMbps = (dlMbps * 0.5f).coerceAtLeast(0.15f),
                                    ),
                                )
                            },
                            onBlockApp = { pkg ->
                                onEvent(DashboardEvent.OnBlockSmartInsightApp(pkg))
                            },
                            onEnableVideoSaver = {
                                onEvent(DashboardEvent.OnEnableVideoSaver)
                            },
                            onDismiss = {
                                onEvent(DashboardEvent.OnDismissSmartInsight(insight.id))
                            },
                        )
                    }
                }

                // 6. Unified Live Traffic & Session Totals Card (while active or after traffic)
                val hasTraffic = isActive ||
                    uiState.trafficSnapshot.totalDownloadedBytes > 0L ||
                    uiState.trafficSnapshot.totalUploadedBytes > 0L

                if (hasTraffic) {
                    SpeedSparklineCard(
                        history = uiState.trafficSnapshot.history,
                        totalDownloadedFormatted = totalDlFormatted,
                        totalUploadedFormatted = totalUlFormatted,
                        activeSessions = uiState.trafficSnapshot.activeTcpSessions +
                            uiState.trafficSnapshot.activeUdpSessions,
                        bottomContent = if (isActive && uiState.supportsLiveAppTraffic) {
                            {
                                LiveActiveAppsTrafficSection(
                                    items = uiState.activeAppsTraffic,
                                    selectedFilter = uiState.activeAppsFilter,
                                    sessionAppsCount = uiState.sessionAppsCount,
                                    preferredUnit = uiState.preferredUnit,
                                    loadIcon = loadIcon,
                                    onSelectFilter = { filter ->
                                        onEvent(DashboardEvent.OnSelectActiveAppsFilter(filter))
                                    },
                                    onAppClick = { item ->
                                        if (!uiState.isLockedBySmartMode) {
                                            onEvent(DashboardEvent.OnOpenActiveAppEditor(item))
                                        }
                                    },
                                )
                            }
                        } else {
                            null
                        },
                    )
                }

                // 7. 7-Day Local Top Consumers Card (persisted on-device, zero cloud)
                AnimatedVisibility(
                    visible = uiState.weeklyTopApps.isNotEmpty(),
                    enter = expandVertically(MotionTokens.SpatialSizeSpring) + fadeIn(tween(180)),
                    exit = shrinkVertically(MotionTokens.SpatialSizeSpring) + fadeOut(tween(140)),
                ) {
                    if (uiState.weeklyTopApps.isNotEmpty()) {
                        WeeklyTopAppsCard(
                            items = uiState.weeklyTopApps,
                            loadIcon = loadIcon,
                            loadLabel = loadLabel,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(SpacingTokens.Spacing400))
            }

            if (showPrivacyInfo) {
                VpnDisclosureDialog(
                    onAccept = { showPrivacyInfo = false },
                    onDismiss = { showPrivacyInfo = false },
                    readOnlyMode = true,
                )
            }

            uiState.editingActiveApp?.let { editingApp ->
                val pkg = editingApp.packageName
                if (pkg != null) {
                    val systemLabel = stringResource(R.string.app_android_system)
                    QuickSpeedPickerSheet(
                        appName = editingApp.displayName.ifBlank { systemLabel },
                        currentDlBps = editingApp.customDownloadBytesPerSec,
                        isUnlimitedOverride = editingApp.isUnlimitedOverride,
                        isBlocked = editingApp.isBlocked,
                        unifiedLimit = uiState.editingActiveAppUnifiedLimit,
                        wifiLimit = uiState.editingActiveAppWifiLimit,
                        cellularLimit = uiState.editingActiveAppCellularLimit,
                        currentTransport = uiState.physicalTransport,
                        lockedScope = uiState.lockedAppScope,
                        unit = uiState.preferredUnit,
                        dlInput = uiState.activeAppDlInput,
                        ulInput = uiState.activeAppUlInput,
                        hasError = uiState.activeAppInputError,
                        onSelect = { selection, scope ->
                            onEvent(DashboardEvent.OnSetActiveAppSpeedSelection(pkg, selection, scope))
                            onEvent(DashboardEvent.OnDismissActiveAppEditor)
                        },
                        onDlChanged = { onEvent(DashboardEvent.OnActiveAppDlChanged(it)) },
                        onUlChanged = { onEvent(DashboardEvent.OnActiveAppUlChanged(it)) },
                        onApplyManual = { scope -> onEvent(DashboardEvent.OnApplyActiveAppManualLimit(scope)) },
                        onDismiss = { onEvent(DashboardEvent.OnDismissActiveAppEditor) },
                    )
                }
            }

            if (uiState.isCustomSheetOpen) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = { onEvent(DashboardEvent.OnDismissCustomSheet) },
                    sheetState = sheetState,
                    containerColor = scheme.background,
                    contentColor = scheme.onSurface,
                ) {
                    CustomSpeedSheetContent(
                        unit = uiState.preferredUnit,
                        dlInput = uiState.customDlInput,
                        ulInput = uiState.customUlInput,
                        hasError = uiState.customInputError,
                        onDlChanged = { onEvent(DashboardEvent.OnCustomDlChanged(it)) },
                        onUlChanged = { onEvent(DashboardEvent.OnCustomUlChanged(it)) },
                        onApplyUploadRatio = { onEvent(DashboardEvent.OnApplyUploadRatio(it)) },
                        onApply = { onEvent(DashboardEvent.OnApplyCustomSpeed) },
                        onCancel = { onEvent(DashboardEvent.OnDismissCustomSheet) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveActiveAppsTrafficSection(
    items: List<ActiveAppTrafficItem>,
    selectedFilter: ActiveAppsFilter,
    sessionAppsCount: Int,
    preferredUnit: SpeedUnit,
    loadIcon: suspend (String) -> ImageBitmap?,
    onSelectFilter: (ActiveAppsFilter) -> Unit,
    onAppClick: (ActiveAppTrafficItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    var isExpanded by remember(selectedFilter) { mutableStateOf(false) }
    val visibleItems = remember(items, isExpanded) {
        if (isExpanded || items.size <= MAX_COLLAPSED_ACTIVE_APPS) {
            items
        } else {
            items.take(MAX_COLLAPSED_ACTIVE_APPS)
        }
    }
    val hiddenCount = (items.size - MAX_COLLAPSED_ACTIVE_APPS).coerceAtLeast(0)

    val filters = remember {
        listOf(
            ActiveAppsFilter.LIVE to R.string.live_active_apps_filter_live,
            ActiveAppsFilter.SESSION to R.string.live_active_apps_filter_session,
            ActiveAppsFilter.DOWNLOAD to R.string.live_active_apps_filter_download,
            ActiveAppsFilter.UPLOAD to R.string.live_active_apps_filter_upload,
        )
    }

    val titleRes = when (selectedFilter) {
        ActiveAppsFilter.LIVE -> R.string.live_active_apps_title
        ActiveAppsFilter.SESSION -> R.string.live_active_apps_title_session
        ActiveAppsFilter.DOWNLOAD -> R.string.live_active_apps_title_download
        ActiveAppsFilter.UPLOAD -> R.string.live_active_apps_title_upload
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = MotionTokens.SpatialSizeSpring),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PocketHairlineDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (items.isNotEmpty()) {
                Surface(
                    shape = CircleShape,
                    color = scheme.primaryContainer,
                ) {
                    Text(
                        text = items.size.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = scheme.accentForeground,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }

        // Compact 4-lens filter strip (0 borders, horizontalScroll for 200% font scale resilience)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            filters.forEach { (filter, labelRes) ->
                val selected = filter == selectedFilter
                val chipInteraction = remember { MutableInteractionSource() }
                val bg by animateColorAsState(
                    targetValue = if (selected) scheme.primary else scheme.surfaceContainer,
                    animationSpec = tween(160),
                    label = "activeAppFilterBg",
                )
                val fg by animateColorAsState(
                    targetValue = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                    animationSpec = tween(160),
                    label = "activeAppFilterFg",
                )
                Surface(
                    onClick = {
                        if (!selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectFilter(filter)
                        }
                    },
                    interactionSource = chipInteraction,
                    shape = CircleShape,
                    color = bg,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tactilePressScale(chipInteraction, pressedScale = 0.94f),
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = fg,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        if (items.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(
                        if (selectedFilter == ActiveAppsFilter.LIVE) {
                            R.string.live_active_apps_idle
                        } else {
                            R.string.live_active_apps_empty_lens
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (selectedFilter == ActiveAppsFilter.LIVE && sessionAppsCount > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    val viewSessionInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectFilter(ActiveAppsFilter.SESSION)
                        },
                        interactionSource = viewSessionInteraction,
                        shape = CircleShape,
                        color = scheme.primaryContainer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .tactilePressScale(viewSessionInteraction, pressedScale = 0.95f),
                    ) {
                        Text(
                            text = stringResource(R.string.live_active_apps_view_session_fmt, sessionAppsCount),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.accentForeground,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                visibleItems.forEach { item ->
                    ActiveAppTrafficRow(
                        item = item,
                        filter = selectedFilter,
                        preferredUnit = preferredUnit,
                        loadIcon = loadIcon,
                        onClick = { onAppClick(item) },
                    )
                }
            }

            if (hiddenCount > 0) {
                TextButton(
                    onClick = { isExpanded = !isExpanded },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize(),
                ) {
                    Text(
                        text = if (isExpanded) {
                            stringResource(R.string.live_active_apps_show_less)
                        } else {
                            stringResource(R.string.live_active_apps_show_more_fmt, hiddenCount)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.accentForeground,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveAppTrafficRow(
    item: ActiveAppTrafficItem,
    filter: ActiveAppsFilter,
    preferredUnit: SpeedUnit,
    loadIcon: suspend (String) -> ImageBitmap?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.isDarkSurface
    val haptic = LocalHapticFeedback.current
    val systemLabel = stringResource(R.string.app_android_system)
    val unlimitedLabel = stringResource(R.string.label_unlimited)
    val resolvedName = item.displayName.ifBlank { systemLabel }
    val iconBitmap by produceState<ImageBitmap?>(initialValue = null, item.packageName) {
        value = item.packageName?.let { loadIcon(it) }
    }
    val animatedShare by animateFloatAsState(
        targetValue = item.relativeShare.coerceIn(0.06f, 1f),
        animationSpec = tween(durationMillis = 260),
        label = "activeAppShareBar",
    )

    val primaryMetric = remember(item, filter) {
        when (filter) {
            ActiveAppsFilter.LIVE -> SpeedFormatter.formatLiveSpeed(item.combinedBytesPerSec)
            ActiveAppsFilter.SESSION -> SpeedFormatter.formatBytes(item.totalBytes)
            ActiveAppsFilter.DOWNLOAD -> SpeedFormatter.formatBytes(item.downloadedBytes)
            ActiveAppsFilter.UPLOAD -> SpeedFormatter.formatBytes(item.uploadedBytes)
        }
    }
    val secondaryMetric = remember(item, filter) {
        when (filter) {
            ActiveAppsFilter.LIVE -> SpeedFormatter.formatBytes(item.totalBytes)
            ActiveAppsFilter.SESSION -> {
                if (item.combinedBytesPerSec > 0L) {
                    "${SpeedFormatter.formatLiveSpeed(item.combinedBytesPerSec)} · ${item.sharePercent}%"
                } else {
                    "${item.sharePercent}%"
                }
            }
            ActiveAppsFilter.DOWNLOAD -> {
                if (item.downloadBytesPerSec > 0L) {
                    "${SpeedFormatter.formatLiveSpeed(item.downloadBytesPerSec)} · ${item.sharePercent}%"
                } else {
                    "${item.sharePercent}%"
                }
            }
            ActiveAppsFilter.UPLOAD -> {
                if (item.uploadBytesPerSec > 0L) {
                    "${SpeedFormatter.formatLiveSpeed(item.uploadBytesPerSec)} · ${item.sharePercent}%"
                } else {
                    "${item.sharePercent}%"
                }
            }
        }
    }

    val barColor = when {
        filter == ActiveAppsFilter.UPLOAD -> scheme.secondary
        filter == ActiveAppsFilter.LIVE && item.combinedBytesPerSec <= 0L -> scheme.onSurfaceVariant.copy(alpha = 0.35f)
        else -> scheme.primary
    }
    val primaryMetricColor = when {
        filter == ActiveAppsFilter.UPLOAD -> scheme.onSurface
        filter == ActiveAppsFilter.LIVE && item.combinedBytesPerSec <= 0L -> scheme.onSurfaceVariant
        else -> scheme.accentForeground
    }

    val ruleBadge: Triple<String, Color, Color>? = when {
        item.isBlocked -> Triple(
            stringResource(R.string.tier_blocked_title),
            scheme.errorContainer,
            if (isDark) scheme.onErrorContainer else scheme.error,
        )
        item.isUnlimitedOverride -> Triple(
            "∞",
            scheme.tertiaryContainer,
            if (isDark) scheme.onTertiaryContainer else scheme.tertiary,
        )
        item.hasCustomCap -> Triple(
            SpeedFormatter.formatRate(item.customDownloadBytesPerSec ?: 0L, preferredUnit, unlimitedLabel),
            scheme.primaryContainer,
            scheme.accentForeground,
        )
        else -> null
    }

    val isClickable = !item.packageName.isNullOrBlank()
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        shape = Radius300,
        color = scheme.surfaceContainer.copy(alpha = 0.52f),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .tactilePressScale(interactionSource, pressedScale = 0.98f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(Radius300)
                .then(
                    if (isClickable) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onClick()
                            },
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(scheme.surface),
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
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = resolvedName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (filter != ActiveAppsFilter.LIVE && item.combinedBytesPerSec > 0L) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(scheme.primary),
                        )
                    }
                    if (ruleBadge != null) {
                        val (badgeLabel, badgeBg, badgeFg) = ruleBadge
                        Surface(
                            shape = CircleShape,
                            color = badgeBg,
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = badgeFg,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(scheme.surface),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedShare)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(barColor),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = primaryMetric,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum",
                        textDirection = TextDirection.Ltr,
                    ),
                    fontWeight = FontWeight.Bold,
                    color = primaryMetricColor,
                    maxLines = 1,
                )
                Text(
                    text = secondaryMetric,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                        textDirection = TextDirection.Ltr,
                    ),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

private const val MAX_COLLAPSED_ACTIVE_APPS = 5

@Composable
private fun SmartSpeedTestRecommendationCard(
    recommendation: SmartSpeedTestRecommendation,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val (measuredValue, measuredUnit) = SpeedTestEngine.formatSpeedDisplay(recommendation.measuredMbps)
    val measuredText = "$measuredValue $measuredUnit"
    val message = when (recommendation.kind) {
        SpeedTestRecommendationKind.CELLULAR_SAVER ->
            stringResource(R.string.smart_rec_cellular_fmt, measuredText)
        SpeedTestRecommendationKind.WIFI_BALANCE ->
            stringResource(R.string.smart_rec_wifi_fmt, measuredText)
        SpeedTestRecommendationKind.SLOW_LINE_UNLIMITED ->
            stringResource(R.string.smart_rec_slow_line_fmt, measuredText)
    }
    val actionLabel = when (recommendation.kind) {
        SpeedTestRecommendationKind.CELLULAR_SAVER ->
            stringResource(R.string.smart_rec_apply_mbps_fmt, "4 Mbps")
        SpeedTestRecommendationKind.WIFI_BALANCE ->
            stringResource(R.string.smart_rec_apply_mbps_fmt, "8 Mbps")
        SpeedTestRecommendationKind.SLOW_LINE_UNLIMITED ->
            stringResource(R.string.smart_rec_apply_unlimited)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = SpacingTokens.CardElevation,
                shape = Radius500,
                ambientColor = scheme.primary.copy(alpha = 0.12f),
                spotColor = scheme.primary.copy(alpha = 0.12f),
            ),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        shape = Radius500,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = scheme.primaryContainer,
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_bolt),
                            contentDescription = null,
                            tint = scheme.accentForeground,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.action_dismiss),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            DsButton(
                text = actionLabel,
                onClick = onApply,
                variant = DsButtonVariant.Filled,
                size = DsButtonSize.Small,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SmartConsumptionInsightCard(
    insight: SmartInsight,
    onApplyAppCap: (packageName: String, dlMbps: Float) -> Unit,
    onBlockApp: (packageName: String) -> Unit,
    onEnableVideoSaver: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isUrgent = insight is SmartInsight.ScreenOffDrain ||
        insight is SmartInsight.UploadSpike ||
        insight is SmartInsight.AnomalySpike
    val badgeBg = if (isUrgent) scheme.errorContainer else scheme.primaryContainer
    val badgeFg = if (isUrgent) scheme.onErrorContainer else scheme.accentForeground
    val badgeLabel = when (insight) {
        is SmartInsight.ScreenOffDrain -> stringResource(R.string.smart_insight_badge_screen_off)
        is SmartInsight.UploadSpike -> stringResource(R.string.smart_insight_badge_upload)
        is SmartInsight.DominantDrainer -> stringResource(R.string.smart_insight_badge_dominant)
        is SmartInsight.CellularVideoSaverTip -> stringResource(R.string.smart_insight_badge_tip)
        is SmartInsight.AnomalySpike -> stringResource(R.string.smart_insight_badge_anomaly)
    }
    val bodyText = when (insight) {
        is SmartInsight.ScreenOffDrain -> stringResource(
            R.string.smart_insight_screen_off_body_fmt,
            insight.appName,
            SpeedFormatter.formatBytes(insight.drainedBytes),
        )
        is SmartInsight.UploadSpike -> stringResource(
            R.string.smart_insight_upload_body_fmt,
            insight.appName,
            SpeedFormatter.formatBytes(insight.uploadedBytes),
        )
        is SmartInsight.DominantDrainer -> stringResource(
            R.string.smart_insight_dominant_body_fmt,
            insight.appName,
            insight.sharePercent,
            SpeedFormatter.formatBytes(insight.sessionBytes),
        )
        is SmartInsight.CellularVideoSaverTip -> stringResource(
            R.string.smart_insight_cellular_body_fmt,
            SpeedFormatter.formatBytes(insight.sessionDownloadBytes),
        )
        is SmartInsight.AnomalySpike -> stringResource(
            R.string.smart_insight_anomaly_body_fmt,
            insight.appName,
            SpeedFormatter.formatBytes(insight.todayBytes),
            insight.multiplierRounded,
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = SpacingTokens.CardElevation,
                shape = Radius500,
                ambientColor = if (isUrgent) scheme.error.copy(alpha = 0.12f) else scheme.primary.copy(alpha = 0.12f),
                spotColor = if (isUrgent) scheme.error.copy(alpha = 0.12f) else scheme.primary.copy(alpha = 0.12f),
            ),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        shape = Radius500,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = Radius300,
                    color = badgeBg,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            painter = painterResource(if (isUrgent) R.drawable.ic_warning else R.drawable.ic_bolt),
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.action_dismiss),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Text(
                text = bodyText,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
            )

            val openLabel = stringResource(R.string.stepper_open)
            val blockedLabel = stringResource(R.string.stepper_blocked)
            when (insight) {
                is SmartInsight.ScreenOffDrain -> {
                    val cap = insight.suggestedCapMbps
                    if (cap != null) {
                        val capText = formatStepperSpeedLabel(cap, openLabel, blockedLabel)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DsButton(
                                text = stringResource(R.string.smart_insight_action_limit_fmt, capText),
                                onClick = { onApplyAppCap(insight.packageName, cap) },
                                variant = DsButtonVariant.Filled,
                                size = DsButtonSize.Small,
                                modifier = Modifier.weight(1f),
                            )
                            DsButton(
                                text = stringResource(R.string.smart_insight_action_block),
                                onClick = { onBlockApp(insight.packageName) },
                                variant = DsButtonVariant.Destructive,
                                size = DsButtonSize.Small,
                            )
                        }
                    } else {
                        DsButton(
                            text = stringResource(R.string.smart_insight_action_block),
                            onClick = { onBlockApp(insight.packageName) },
                            variant = DsButtonVariant.Destructive,
                            size = DsButtonSize.Small,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                is SmartInsight.UploadSpike -> {
                    val cap = insight.suggestedCapMbps
                    if (cap != null) {
                        val capText = formatStepperSpeedLabel(cap, openLabel, blockedLabel)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DsButton(
                                text = stringResource(R.string.smart_insight_action_limit_fmt, capText),
                                onClick = { onApplyAppCap(insight.packageName, cap) },
                                variant = DsButtonVariant.Filled,
                                size = DsButtonSize.Small,
                                modifier = Modifier.weight(1f),
                            )
                            DsButton(
                                text = stringResource(R.string.smart_insight_action_block),
                                onClick = { onBlockApp(insight.packageName) },
                                variant = DsButtonVariant.Destructive,
                                size = DsButtonSize.Small,
                            )
                        }
                    } else {
                        DsButton(
                            text = stringResource(R.string.smart_insight_action_block),
                            onClick = { onBlockApp(insight.packageName) },
                            variant = DsButtonVariant.Destructive,
                            size = DsButtonSize.Small,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                is SmartInsight.DominantDrainer -> {
                    val capText = formatStepperSpeedLabel(insight.suggestedCapMbps, openLabel, blockedLabel)
                    DsButton(
                        text = stringResource(R.string.smart_insight_action_limit_fmt, capText),
                        onClick = { onApplyAppCap(insight.packageName, insight.suggestedCapMbps) },
                        variant = DsButtonVariant.Filled,
                        size = DsButtonSize.Small,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is SmartInsight.CellularVideoSaverTip -> {
                    DsButton(
                        text = stringResource(R.string.smart_insight_action_enable_video_saver),
                        onClick = onEnableVideoSaver,
                        variant = DsButtonVariant.Filled,
                        size = DsButtonSize.Small,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is SmartInsight.AnomalySpike -> {
                    val cap = insight.suggestedCapMbps
                    if (cap != null) {
                        val capText = formatStepperSpeedLabel(cap, openLabel, blockedLabel)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DsButton(
                                text = stringResource(R.string.smart_insight_action_limit_fmt, capText),
                                onClick = { onApplyAppCap(insight.packageName, cap) },
                                variant = DsButtonVariant.Filled,
                                size = DsButtonSize.Small,
                                modifier = Modifier.weight(1f),
                            )
                            DsButton(
                                text = stringResource(R.string.smart_insight_action_block),
                                onClick = { onBlockApp(insight.packageName) },
                                variant = DsButtonVariant.Destructive,
                                size = DsButtonSize.Small,
                            )
                        }
                    } else {
                        DsButton(
                            text = stringResource(R.string.smart_insight_action_block),
                            onClick = { onBlockApp(insight.packageName) },
                            variant = DsButtonVariant.Destructive,
                            size = DsButtonSize.Small,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SmartScenariosStrip(
    modes: List<SmartModeProfile>,
    activeModeId: String?,
    isStandby: Boolean,
    triggerSource: SmartModeTriggerSource,
    onSelectAuto: () -> Unit,
    onSelectMode: (String) -> Unit,
    onEditMode: (String) -> Unit,
    onOpenCustomize: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val isAutoSelected = activeModeId == null
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectAuto()
            },
            shape = CircleShape,
            color = if (isAutoSelected) scheme.primary else scheme.surface,
            modifier = Modifier
                .shadow(
                    elevation = if (isAutoSelected) 4.dp else 2.dp,
                    shape = CircleShape,
                    ambientColor = scheme.cardShadowColor(),
                    spotColor = scheme.cardShadowColor(),
                )
                .minimumInteractiveComponentSize(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tune),
                    contentDescription = null,
                    tint = if (isAutoSelected) scheme.onPrimary else scheme.accentForeground,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.scenario_auto_personal),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isAutoSelected) scheme.onPrimary else scheme.onSurface,
                    maxLines = 1,
                )
            }
        }

        for (profile in modes) {
            val isSelected = activeModeId == profile.id
            val isSelectedStandby = isSelected && isStandby
            val baseLabel = smartModeDisplayName(profile)
            val triggerSuffix = if (isSelected && triggerSource != SmartModeTriggerSource.MANUAL) " •" else ""
            val standbySuffix = if (isSelectedStandby) " (${stringResource(R.string.smart_mode_standby_badge)})" else ""
            val pillBg = when {
                isSelected && !isSelectedStandby -> scheme.primary
                isSelectedStandby -> scheme.primaryContainer
                else -> scheme.surface
            }
            val pillContent = when {
                isSelected && !isSelectedStandby -> scheme.onPrimary
                isSelectedStandby -> scheme.accentForeground
                else -> scheme.onSurface
            }
            Surface(
                shape = CircleShape,
                color = pillBg,
                modifier = Modifier
                    .shadow(
                        elevation = if (isSelected && !isSelectedStandby) 4.dp else 2.dp,
                        shape = CircleShape,
                        ambientColor = scheme.cardShadowColor(),
                        spotColor = scheme.cardShadowColor(),
                    )
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectMode(profile.id)
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onEditMode(profile.id)
                        },
                    )
                    .minimumInteractiveComponentSize(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(profile.icon.toDrawableRes()),
                        contentDescription = null,
                        tint = if (isSelected && !isSelectedStandby) scheme.onPrimary else scheme.accentForeground,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "$baseLabel$triggerSuffix$standbySuffix",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = pillContent,
                        maxLines = 1,
                    )
                }
            }
        }

        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOpenCustomize()
            },
            shape = CircleShape,
            color = scheme.primaryContainer,
            modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tune),
                    contentDescription = stringResource(R.string.settings_custom_scenarios_title),
                    tint = scheme.accentForeground,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun DataBudgetStatusBanner(
    status: DataBudgetStatus,
    onClick: () -> Unit,
    onExtendBonus100Mb: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val barColor = when (status.stage) {
        DataBudgetStage.EXCEEDED_100 -> scheme.error
        DataBudgetStage.WARNING_80 -> scheme.primary
        else -> scheme.tertiary
    }
    val progress = (status.percentUsed / 100f).coerceIn(0f, 1f)

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = SpacingTokens.CardElevation,
                shape = Radius500,
                ambientColor = scheme.cardShadowColor(),
                spotColor = scheme.cardShadowColor(),
            ),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        shape = Radius500,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        if (status.transport == NetworkTransport.WIFI) {
                            R.string.budget_guard_wifi_title
                        } else {
                            R.string.budget_guard_title
                        },
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = "${SpeedFormatter.formatBytes(status.usedBytes)} / ${SpeedFormatter.formatBytes(status.budgetBytes)}",
                    style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr),
                    color = barColor,
                    fontWeight = FontWeight.Bold,
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = barColor,
                trackColor = scheme.surfaceContainer,
            )
            val estMins = status.estimatedMinutesLeft
            val safeDaily = status.dailySafeAllowanceBytes
            val subtitle = when {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.isOverDailyPace) scheme.error else scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (status.stage == DataBudgetStage.EXCEEDED_100) {
                    Surface(
                        onClick = onExtendBonus100Mb,
                        shape = CircleShape,
                        color = scheme.primaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.budget_extend_100mb),
                            style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
                            fontWeight = FontWeight.Bold,
                            color = scheme.accentForeground,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyTopAppsCard(
    items: List<WeeklyAppUsage>,
    loadIcon: suspend (String) -> ImageBitmap?,
    loadLabel: suspend (String) -> String,
) {
    val scheme = MaterialTheme.colorScheme
    val maxBytes = (items.maxOfOrNull { it.totalBytes } ?: 1L).coerceAtLeast(1L)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = SpacingTokens.CardElevation,
                shape = Radius500,
                ambientColor = scheme.cardShadowColor(),
                spotColor = scheme.cardShadowColor(),
            ),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        shape = Radius500,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.weekly_top_apps_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            for (item in items) {
                var iconBitmap by remember(item.packageName) { mutableStateOf<ImageBitmap?>(null) }
                var displayLabel by remember(item.packageName) {
                    mutableStateOf(item.packageName.substringAfterLast('.'))
                }
                LaunchedEffect(item.packageName) {
                    iconBitmap = loadIcon(item.packageName)
                    displayLabel = loadLabel(item.packageName)
                }
                val share = (item.totalBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.08f, 1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (iconBitmap != null) {
                        Image(
                            bitmap = iconBitmap!!,
                            contentDescription = null,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape),
                        )
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = scheme.surfaceContainer,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_apps),
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = displayLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = SpeedFormatter.formatBytes(item.totalBytes),
                                style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { share },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = scheme.primary,
                            trackColor = scheme.surfaceContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LastSessionSummaryCard(
    summary: LastSessionSummary,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.cardShadowColor()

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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.last_session_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            R.string.last_session_duration_fmt,
                            SpeedFormatter.formatDuration(summary.durationMs),
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.action_dismiss),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            PocketHairlineDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${stringResource(R.string.label_download)}: ${SpeedFormatter.formatBytes(summary.totalDownloadedBytes)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.accentForeground,
                )
                Text(
                    text = "${stringResource(R.string.label_upload)}: ${SpeedFormatter.formatBytes(summary.totalUploadedBytes)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomSpeedSheetContent(
    unit: SpeedUnit,
    dlInput: String,
    ulInput: String,
    hasError: Boolean,
    onDlChanged: (String) -> Unit,
    onUlChanged: (String) -> Unit,
    onApplyUploadRatio: (Float?) -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit,
) {
    val unitSuffix = when (unit) {
        SpeedUnit.KB_PER_SEC -> "KB/s"
        SpeedUnit.MB_PER_SEC -> "MB/s"
        SpeedUnit.MBPS -> "Mbps"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.custom_speed_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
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
            label = { Text(stringResource(R.string.custom_speed_dl_label)) },
            suffix = { Text(unitSuffix) },
            singleLine = true,
            isError = hasError,
            shape = Radius400,
            colors = borderlessInputColors,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        TextField(
            value = ulInput,
            onValueChange = onUlChanged,
            label = { Text(stringResource(R.string.custom_speed_ul_label)) },
            suffix = { Text(unitSuffix) },
            singleLine = true,
            isError = hasError,
            shape = Radius400,
            colors = borderlessInputColors,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.custom_upload_ratio_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DsChip(
                label = stringResource(R.string.custom_upload_half),
                onClick = { onApplyUploadRatio(0.5f) },
                variant = DsChipVariant.Default,
            )
            DsChip(
                label = stringResource(R.string.custom_upload_equal),
                onClick = { onApplyUploadRatio(1.0f) },
                variant = DsChipVariant.Default,
            )
            DsChip(
                label = stringResource(R.string.custom_upload_unlimited),
                onClick = { onApplyUploadRatio(null) },
                variant = DsChipVariant.Default,
            )
        }
        if (hasError) {
            Text(
                text = stringResource(R.string.custom_speed_invalid),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsButton(
                text = stringResource(R.string.action_cancel),
                onClick = onCancel,
                size = DsButtonSize.Medium,
                variant = DsButtonVariant.Ghost,
            )
            Spacer(modifier = Modifier.size(8.dp))
            DsButton(
                text = stringResource(R.string.action_apply),
                onClick = onApply,
                size = DsButtonSize.Medium,
                variant = DsButtonVariant.Filled,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Preview(showBackground = true)
@Composable
private fun DashboardIdlePreview() {
    SpeedInternetTheme {
        DashboardScreen(
            uiState = DashboardUiState.Content(
                connectionState = VpnConnectionState.Disconnected,
                trafficSnapshot = TrafficSnapshot(),
                lastSessionSummary = null,
                physicalTransport = NetworkTransport.WIFI,
                activeLimit = SpeedLimitConfig(500_000L, 250_000L, "data_saver"),
                preferredUnit = SpeedUnit.MBPS,
                hasAcceptedDisclosure = true,
                presets = SpeedPreset.defaults,
                elapsedMs = 0L,
                usePerNetworkProfiles = false,
                blockQuicUdp443 = false,
                isVideoSaverDismissed = false,
                isCustomSheetOpen = false,
                isDisclosureDialogOpen = false,
                customDlInput = "",
                customUlInput = "",
                customInputError = false,
                persistenceError = false,
            ),
            onEvent = {},
            contentPadding = PaddingValues(0.dp),
        )
    }
}

@Preview(showBackground = true, locale = "ar", fontScale = 2.0f)
@Composable
private fun DashboardRtlLargeFontPreview() {
    SpeedInternetTheme(darkTheme = true) {
        DashboardScreen(
            uiState = DashboardUiState.Content(
                connectionState = VpnConnectionState.Connected(
                    connectedSinceEpochMs = 1_000L,
                    networkTransport = NetworkTransport.CELLULAR,
                    activeDownloadLimitBytesPerSec = 2_556_250L,
                    activeUploadLimitBytesPerSec = 1_250_000L,
                ),
                trafficSnapshot = TrafficSnapshot(
                    downloadSpeedBytesPerSec = 2_556_250L,
                    uploadSpeedBytesPerSec = 1_200_000L,
                    totalDownloadedBytes = 42_500_000L,
                    totalUploadedBytes = 6_400_000L,
                    activeTcpSessions = 5,
                    activeUdpSessions = 2,
                ),
                lastSessionSummary = null,
                physicalTransport = NetworkTransport.CELLULAR,
                activeLimit = SpeedLimitConfig(2_556_250L, 1_250_000L, "data_saver"),
                preferredUnit = SpeedUnit.MBPS,
                hasAcceptedDisclosure = true,
                presets = SpeedPreset.defaults,
                elapsedMs = 125_000L,
                usePerNetworkProfiles = false,
                blockQuicUdp443 = true,
                isVideoSaverDismissed = false,
                isCustomSheetOpen = false,
                isDisclosureDialogOpen = false,
                customDlInput = "",
                customUlInput = "",
                customInputError = false,
                persistenceError = false,
            ),
            onEvent = {},
            contentPadding = PaddingValues(0.dp),
        )
    }
}
