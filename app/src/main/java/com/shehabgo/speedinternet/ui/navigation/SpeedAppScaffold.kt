package com.shehabgo.speedinternet.ui.navigation

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.data.DailyUsageStore
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.model.VpnConnectionState
import com.shehabgo.speedinternet.core.model.VpnErrorType
import com.shehabgo.speedinternet.core.network.SpeedControlVpnService
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import com.shehabgo.speedinternet.core.review.ReviewEligibilityPolicy
import com.shehabgo.speedinternet.core.review.ReviewTrigger
import com.shehabgo.speedinternet.core.update.InAppUpdateFeedback
import com.shehabgo.speedinternet.core.update.InAppUpdateState
import com.shehabgo.speedinternet.feature.apps.AppsRoute
import com.shehabgo.speedinternet.feature.apps.AppsViewModel
import com.shehabgo.speedinternet.feature.dashboard.DashboardRoute
import com.shehabgo.speedinternet.feature.dashboard.DashboardViewModel
import com.shehabgo.speedinternet.feature.onboarding.OnboardingScreen
import com.shehabgo.speedinternet.feature.profiles.ProfilesRoute
import com.shehabgo.speedinternet.feature.profiles.ProfilesViewModel
import com.shehabgo.speedinternet.feature.settings.SettingsRoute
import com.shehabgo.speedinternet.feature.settings.SettingsViewModel
import com.shehabgo.speedinternet.feature.smartmodes.SmartModeEditorEffect
import com.shehabgo.speedinternet.feature.smartmodes.SmartModeEditorEvent
import com.shehabgo.speedinternet.feature.smartmodes.SmartModeEditorSheet
import com.shehabgo.speedinternet.feature.smartmodes.SmartModeEditorViewModel
import com.shehabgo.speedinternet.ui.components.AppTopAlertHost
import com.shehabgo.speedinternet.ui.components.ConcentricPowerOrb
import com.shehabgo.speedinternet.ui.components.DsAlertVariant
import com.shehabgo.speedinternet.ui.components.VpnDisclosureDialog
import com.shehabgo.speedinternet.ui.components.showTopAlert
import com.shehabgo.speedinternet.ui.theme.MotionTokens
import com.shehabgo.speedinternet.ui.theme.Radius300
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.rememberIsReducedMotionEnabled
import com.shehabgo.speedinternet.ui.theme.tactilePressScale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

enum class AppDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
) {
    DASHBOARD("dashboard", R.string.nav_dashboard, R.drawable.ic_speed),
    APPS("apps", R.string.nav_apps, R.drawable.ic_apps),
    PROFILES("profiles", R.string.nav_profiles, R.drawable.ic_tune),
    SETTINGS("settings", R.string.nav_settings, R.drawable.ic_settings),
}

@Composable
fun SpeedAppScaffold(
    preferences: AppPreferences,
    preferencesRepository: SpeedPreferencesRepository,
    installedAppsRepository: InstalledAppsRepository,
    modifier: Modifier = Modifier,
    dailyUsageStore: DailyUsageStore? = null,
    autoTriggerVpnStart: Boolean = false,
    onAutoTriggerConsumed: () -> Unit = {},
    updateState: InAppUpdateState = InAppUpdateState.Idle,
    updateFeedback: Flow<InAppUpdateFeedback> = emptyFlow(),
    onCheckForUpdates: (Boolean) -> Unit = {},
    onCompleteUpdate: () -> Unit = {},
    onMaybeRequestReview: (ReviewTrigger, () -> Boolean) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDisclosureDialog by remember { mutableStateOf(false) }

    if (!preferences.hasCompletedOnboarding) {
        OnboardingScreen(
            onFinished = {
                coroutineScope.launch {
                    preferencesRepository.setOnboardingCompleted(true)
                }
            },
            onSelectLanguage = { lang ->
                coroutineScope.launch {
                    preferencesRepository.setAppLanguage(lang)
                }
            },
            modifier = modifier,
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppDestination.DASHBOARD.route

    val smartModeEditorVm: SmartModeEditorViewModel = viewModel(
        factory = SmartModeEditorViewModel.Factory(
            appContext = context.applicationContext,
            preferencesRepository = preferencesRepository,
            appsRepository = installedAppsRepository,
        ),
    )
    val smartModeEditorState by smartModeEditorVm.uiState.collectAsStateWithLifecycle()

    val connectionState by VpnStateHolder.connectionState.collectAsStateWithLifecycle()
    val lastSessionSummary by VpnStateHolder.lastSessionSummary.collectAsStateWithLifecycle()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        // Notification degrades gracefully if denied; VPN keeps functioning
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val vpnLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            requestNotificationPermissionIfNeeded()
            ContextCompat.startForegroundService(
                context,
                SpeedControlVpnService.startServiceIntent(context),
            )
        } else {
            VpnStateHolder.setError(VpnErrorType.PERMISSION_DENIED)
        }
    }

    fun launchVpnPrepare() {
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            vpnLauncher.launch(prepareIntent)
        } else {
            requestNotificationPermissionIfNeeded()
            ContextCompat.startForegroundService(
                context,
                SpeedControlVpnService.startServiceIntent(context),
            )
        }
    }

    fun handleToggleVpn() {
        if (connectionState.isTransitioning) return
        if (connectionState.isActive) {
            context.startService(SpeedControlVpnService.stopServiceIntent(context))
        } else {
            if (!preferences.hasAcceptedVpnDisclosure) {
                showDisclosureDialog = true
            } else {
                launchVpnPrepare()
            }
        }
    }

    LaunchedEffect(autoTriggerVpnStart) {
        if (autoTriggerVpnStart) {
            onAutoTriggerConsumed()
            if (!connectionState.isActive && !connectionState.isTransitioning) {
                handleToggleVpn()
            }
        }
    }

    val resources by rememberUpdatedState(LocalResources.current)
    LaunchedEffect(smartModeEditorVm) {
        smartModeEditorVm.effects.collect { effect ->
            when (effect) {
                SmartModeEditorEffect.Saved -> snackbarHostState.showTopAlert(
                    message = resources.getString(R.string.settings_scenario_apps_saved),
                    variant = DsAlertVariant.Success,
                    duration = SnackbarDuration.Short,
                )
                SmartModeEditorEffect.ResetToAuto -> snackbarHostState.showTopAlert(
                    message = resources.getString(R.string.settings_scenario_reset_auto_msg),
                    variant = DsAlertVariant.Info,
                    duration = SnackbarDuration.Short,
                )
                SmartModeEditorEffect.Deleted -> snackbarHostState.showTopAlert(
                    message = resources.getString(R.string.smart_mode_deleted_msg),
                    variant = DsAlertVariant.Info,
                    duration = SnackbarDuration.Short,
                )
                SmartModeEditorEffect.CapturedCurrentSetup -> snackbarHostState.showTopAlert(
                    message = resources.getString(R.string.smart_mode_captured_msg),
                    variant = DsAlertVariant.Success,
                    duration = SnackbarDuration.Short,
                )
                SmartModeEditorEffect.Error -> snackbarHostState.showTopAlert(
                    message = resources.getString(R.string.error_native_failed),
                    variant = DsAlertVariant.Error,
                    duration = SnackbarDuration.Short,
                )
            }
        }
    }
    val latestOnCheckForUpdates by rememberUpdatedState(onCheckForUpdates)
    val latestOnCompleteUpdate by rememberUpdatedState(onCompleteUpdate)
    val latestOnMaybeRequestReview by rememberUpdatedState(onMaybeRequestReview)
    val latestShowDisclosure by rememberUpdatedState(showDisclosureDialog)
    val latestConnectionState by rememberUpdatedState(connectionState)
    val latestAutoTrigger by rememberUpdatedState(autoTriggerVpnStart)
    var hasRunInitialUpdateCheck by rememberSaveable { mutableStateOf(false) }
    var lastRecordedSessionEndedAtMs by rememberSaveable { mutableLongStateOf(-1L) }
    var lastRecordedErrorType by remember { mutableStateOf<VpnErrorType?>(null) }

    LaunchedEffect(lastSessionSummary, connectionState) {
        val summary = lastSessionSummary ?: return@LaunchedEffect
        if (connectionState is VpnConnectionState.Disconnected &&
            summary.endedAtEpochMs != lastRecordedSessionEndedAtMs
        ) {
            lastRecordedSessionEndedAtMs = summary.endedAtEpochMs
            val totalBytes = summary.totalDownloadedBytes + summary.totalUploadedBytes
            if (ReviewEligibilityPolicy.isSuccessfulVpnSession(summary.durationMs, totalBytes)) {
                runCatching { preferencesRepository.recordSuccessfulVpnSession() }
                latestOnMaybeRequestReview(ReviewTrigger.VPN_SESSION_COMPLETED) {
                    latestShowDisclosure || latestAutoTrigger || latestConnectionState.isTransitioning
                }
            }
        }
    }

    LaunchedEffect(connectionState) {
        val error = (connectionState as? VpnConnectionState.Error)?.errorType
        if (error != null && error != VpnErrorType.PERMISSION_DENIED && error != lastRecordedErrorType) {
            lastRecordedErrorType = error
            runCatching { preferencesRepository.recordVpnErrorForReview() }
        } else if (error == null) {
            lastRecordedErrorType = null
        }
    }

    LaunchedEffect(autoTriggerVpnStart) {
        if (autoTriggerVpnStart) {
            // Skip auto-prompt on Quick Settings Tile launch so it never clashes with VPN dialog
            hasRunInitialUpdateCheck = true
        } else if (!hasRunInitialUpdateCheck) {
            hasRunInitialUpdateCheck = true
            latestOnCheckForUpdates(false)
        }
    }

    LaunchedEffect(updateFeedback) {
        updateFeedback.collectLatest { feedback ->
            when (feedback) {
                InAppUpdateFeedback.DownloadReady -> {
                    val result = snackbarHostState.showTopAlert(
                        title = resources.getString(R.string.update_ready_title),
                        message = resources.getString(R.string.update_ready_message),
                        variant = DsAlertVariant.Success,
                        actionLabel = resources.getString(R.string.action_restart),
                        withDismissAction = true,
                        duration = SnackbarDuration.Indefinite,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        latestOnCompleteUpdate()
                    }
                }

                InAppUpdateFeedback.UpToDate -> {
                    snackbarHostState.showTopAlert(
                        message = resources.getString(R.string.update_status_up_to_date),
                        variant = DsAlertVariant.Success,
                        duration = SnackbarDuration.Short,
                    )
                }

                InAppUpdateFeedback.BlockedByZeroSpeed -> {
                    snackbarHostState.showTopAlert(
                        message = resources.getString(R.string.update_blocked_by_zero_speed),
                        variant = DsAlertVariant.Warning,
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                }

                InAppUpdateFeedback.NotSupported -> {
                    snackbarHostState.showTopAlert(
                        message = resources.getString(R.string.update_not_supported_source),
                        variant = DsAlertVariant.Info,
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                }

                InAppUpdateFeedback.CheckFailed -> {
                    val result = snackbarHostState.showTopAlert(
                        message = resources.getString(R.string.update_check_failed),
                        variant = DsAlertVariant.Error,
                        actionLabel = resources.getString(R.string.action_retry),
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        latestOnCheckForUpdates(true)
                    }
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
            ),
            bottomBar = {
                SpeedGaugeBottomNavBar(
                    currentRoute = currentRoute,
                    connectionState = connectionState,
                    onNavigate = { route ->
                        if (currentRoute != route) {
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    onTogglePower = ::handleToggleVpn,
                )
            },
        ) { innerPadding ->
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val reducedMotion = rememberIsReducedMotionEnabled()

            fun routeOrder(route: String?): Int = when (route) {
                AppDestination.DASHBOARD.route -> 0
                AppDestination.APPS.route -> 1
                AppDestination.PROFILES.route -> 2
                AppDestination.SETTINGS.route -> 3
                else -> 0
            }

            NavHost(
                navController = navController,
                startDestination = AppDestination.DASHBOARD.route,
                modifier = Modifier.fillMaxSize(),
                enterTransition = {
                    if (reducedMotion) {
                        EnterTransition.None
                    } else {
                        val forward = routeOrder(targetState.destination.route) >= routeOrder(initialState.destination.route)
                        val dir = (if (forward) 1 else -1) * (if (isRtl) -1 else 1)
                        fadeIn(tween(MotionTokens.TAB_TRANSITION_MS)) +
                            slideInHorizontally(tween(MotionTokens.TAB_TRANSITION_MS)) { fullWidth ->
                                (fullWidth * 0.06f * dir).toInt()
                            }
                    }
                },
                exitTransition = {
                    if (reducedMotion) {
                        ExitTransition.None
                    } else {
                        val forward = routeOrder(targetState.destination.route) >= routeOrder(initialState.destination.route)
                        val dir = (if (forward) 1 else -1) * (if (isRtl) -1 else 1)
                        fadeOut(tween(160)) +
                            slideOutHorizontally(tween(200)) { fullWidth ->
                                (-fullWidth * 0.05f * dir).toInt()
                            }
                    }
                },
                popEnterTransition = {
                    if (reducedMotion) {
                        EnterTransition.None
                    } else {
                        val forward = routeOrder(targetState.destination.route) >= routeOrder(initialState.destination.route)
                        val dir = (if (forward) 1 else -1) * (if (isRtl) -1 else 1)
                        fadeIn(tween(MotionTokens.TAB_TRANSITION_MS)) +
                            slideInHorizontally(tween(MotionTokens.TAB_TRANSITION_MS)) { fullWidth ->
                                (fullWidth * 0.06f * dir).toInt()
                            }
                    }
                },
                popExitTransition = {
                    if (reducedMotion) {
                        ExitTransition.None
                    } else {
                        val forward = routeOrder(targetState.destination.route) >= routeOrder(initialState.destination.route)
                        val dir = (if (forward) 1 else -1) * (if (isRtl) -1 else 1)
                        fadeOut(tween(160)) +
                            slideOutHorizontally(tween(200)) { fullWidth ->
                                (-fullWidth * 0.05f * dir).toInt()
                            }
                    }
                },
            ) {
                composable(AppDestination.DASHBOARD.route) {
                    val vm: DashboardViewModel = viewModel(
                        factory = DashboardViewModel.Factory(
                            preferencesRepository = preferencesRepository,
                            appsRepository = installedAppsRepository,
                            dailyUsageStore = dailyUsageStore,
                        ),
                    )
                    DashboardRoute(
                        viewModel = vm,
                        appsRepository = installedAppsRepository,
                        onToggleVpn = ::handleToggleVpn,
                        onNavigateToProfiles = {
                            if (currentRoute != AppDestination.PROFILES.route) {
                                navController.navigate(AppDestination.PROFILES.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        snackbarHostState = snackbarHostState,
                        contentPadding = innerPadding,
                        onSpeedTestCompleted = { isDashboardSheetOpen ->
                            latestOnMaybeRequestReview(ReviewTrigger.SPEED_TEST_COMPLETED) {
                                isDashboardSheetOpen() || latestShowDisclosure || latestAutoTrigger || latestConnectionState.isTransitioning
                            }
                        },
                        onOpenSmartModeEditor = { modeId, openCreateNew ->
                            smartModeEditorVm.onEvent(SmartModeEditorEvent.Open(modeId, openCreateNew))
                        },
                    )
                }

                composable(AppDestination.APPS.route) {
                    val vm: AppsViewModel = viewModel(
                        factory = AppsViewModel.Factory(
                            appsRepository = installedAppsRepository,
                            preferencesRepository = preferencesRepository,
                        ),
                    )
                    AppsRoute(
                        viewModel = vm,
                        appsRepository = installedAppsRepository,
                        snackbarHostState = snackbarHostState,
                        contentPadding = innerPadding,
                        onOpenSmartModeEditor = { modeId ->
                            smartModeEditorVm.onEvent(SmartModeEditorEvent.Open(modeId, false))
                        },
                    )
                }

                composable(AppDestination.PROFILES.route) {
                    val vm: ProfilesViewModel = viewModel(
                        factory = ProfilesViewModel.Factory(
                            preferencesRepository = preferencesRepository,
                            dailyUsageStore = dailyUsageStore,
                            appsRepository = installedAppsRepository,
                        ),
                    )
                    ProfilesRoute(
                        viewModel = vm,
                        snackbarHostState = snackbarHostState,
                        contentPadding = innerPadding,
                        loadAppIcon = { pkg -> installedAppsRepository.loadAppIcon(pkg) },
                        onOpenSmartModeEditor = { modeId ->
                            smartModeEditorVm.onEvent(SmartModeEditorEvent.Open(modeId, false))
                        },
                    )
                }

                composable(AppDestination.SETTINGS.route) {
                    val vm: SettingsViewModel = viewModel(
                        factory = SettingsViewModel.Factory(
                            preferencesRepository = preferencesRepository,
                            appsRepository = installedAppsRepository,
                        ),
                    )
                    SettingsRoute(
                        viewModel = vm,
                        appsRepository = installedAppsRepository,
                        snackbarHostState = snackbarHostState,
                        contentPadding = innerPadding,
                        updateState = updateState,
                        onCheckForUpdates = { latestOnCheckForUpdates(true) },
                        onCompleteUpdate = latestOnCompleteUpdate,
                        onOpenSmartModeEditor = { modeId, openCreateNew ->
                            smartModeEditorVm.onEvent(SmartModeEditorEvent.Open(modeId, openCreateNew))
                        },
                    )
                }
            }
        }

        AppTopAlertHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }

    if (showDisclosureDialog) {
        VpnDisclosureDialog(
            onAccept = {
                showDisclosureDialog = false
                coroutineScope.launch {
                    preferencesRepository.setVpnDisclosureAccepted(true)
                }
                launchVpnPrepare()
            },
            onDismiss = {
                showDisclosureDialog = false
            },
        )
    }

    SmartModeEditorSheet(
        uiState = smartModeEditorState,
        onEvent = smartModeEditorVm::onEvent,
        loadAppIcon = { pkg -> installedAppsRepository.loadAppIcon(pkg) },
    )
}

@Composable
private fun SpeedGaugeBottomNavBar(
    currentRoute: String,
    connectionState: VpnConnectionState,
    onNavigate: (String) -> Unit,
    onTogglePower: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val isActive = connectionState.isActive
    val isTransitioning = connectionState.isTransitioning

    val actionDesc = when {
        isTransitioning -> stringResource(R.string.status_connecting)
        isActive -> stringResource(R.string.action_stop_vpn)
        else -> stringResource(R.string.action_start_vpn)
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp),
            color = scheme.surface,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = scheme.outlineVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceAround,
                ) {
                    SpeedGaugeNavItem(
                        destination = AppDestination.DASHBOARD,
                        isSelected = currentRoute == AppDestination.DASHBOARD.route,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigate(AppDestination.DASHBOARD.route)
                        },
                        modifier = Modifier.weight(1f),
                    )

                    SpeedGaugeNavItem(
                        destination = AppDestination.APPS,
                        isSelected = currentRoute == AppDestination.APPS.route,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigate(AppDestination.APPS.route)
                        },
                        modifier = Modifier.weight(1f),
                    )

                    Spacer(modifier = Modifier.width(84.dp))

                    SpeedGaugeNavItem(
                        destination = AppDestination.PROFILES,
                        isSelected = currentRoute == AppDestination.PROFILES.route,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigate(AppDestination.PROFILES.route)
                        },
                        modifier = Modifier.weight(1f),
                    )

                    SpeedGaugeNavItem(
                        destination = AppDestination.SETTINGS,
                        isSelected = currentRoute == AppDestination.SETTINGS.route,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigate(AppDestination.SETTINGS.route)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Raised prominent hero Start/Stop orb protruding cleanly above the bar hairline
        val shortOrbLabel = stringResource(
            if (isActive) R.string.action_stop_short else R.string.action_start_short,
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            ConcentricPowerOrb(
                isActive = isActive,
                isTransitioning = isTransitioning,
                label = shortOrbLabel,
                contentDescription = actionDesc,
                onClick = onTogglePower,
                sizeDp = 74,
                showLabel = true,
            )
        }
    }
}

@Composable
private fun SpeedGaugeNavItem(
    destination: AppDestination,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val reducedMotion = rememberIsReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) scheme.accentForeground else scheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 180),
        label = "navColor",
    )
    val pillBg by animateColorAsState(
        targetValue = if (isSelected) scheme.primaryContainer else scheme.surface,
        animationSpec = tween(durationMillis = 180),
        label = "navPillBg",
    )
    val pillHorizontalPadding by animateDpAsState(
        targetValue = if (isSelected) 14.dp else 8.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "navPillWidth",
    )
    val iconScale = remember { Animatable(1f) }
    LaunchedEffect(isSelected) {
        if (isSelected && !reducedMotion) {
            iconScale.snapTo(0.86f)
            iconScale.animateTo(1f, animationSpec = MotionTokens.IconPopSpring)
        } else {
            iconScale.snapTo(1f)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .tactilePressScale(interactionSource, pressedScale = 0.92f)
            .clip(Radius300)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .minimumInteractiveComponentSize()
            .semantics {
                role = Role.Tab
                selected = isSelected
            },
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(pillBg)
                .padding(horizontal = pillHorizontalPadding, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(destination.iconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = iconScale.value
                        scaleY = iconScale.value
                    },
            )
        }
        Text(
            text = stringResource(destination.labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
