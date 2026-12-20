package com.shehabgo.speedinternet.feature.settings

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shehabgo.speedinternet.BuildConfig
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.model.AppLanguage
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.ThemeMode
import com.shehabgo.speedinternet.core.network.SmartScenario
import com.shehabgo.speedinternet.core.update.InAppUpdateState
import com.shehabgo.speedinternet.feature.profiles.SpeedTileService
import com.shehabgo.speedinternet.ui.components.DsAlertVariant
import com.shehabgo.speedinternet.ui.components.DsSegmentedPillRow
import com.shehabgo.speedinternet.ui.components.LanguagePickerBottomSheet
import com.shehabgo.speedinternet.ui.components.PocketHairlineDivider
import com.shehabgo.speedinternet.ui.components.PocketSectionHeader
import com.shehabgo.speedinternet.ui.components.PrivacyPolicyDialog
import com.shehabgo.speedinternet.ui.components.SettingsHairlineRow
import com.shehabgo.speedinternet.ui.components.ShimmerListPlaceholder
import com.shehabgo.speedinternet.ui.components.SpeedGaugeTopHeader
import com.shehabgo.speedinternet.ui.components.VpnDisclosureDialog
import com.shehabgo.speedinternet.ui.components.showTopAlert
import com.shehabgo.speedinternet.ui.theme.Radius200
import com.shehabgo.speedinternet.ui.theme.Radius300
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.Radius600
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.cardShadowColor
import com.shehabgo.speedinternet.ui.theme.tactilePressScale
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    appsRepository: InstalledAppsRepository? = null,
    updateState: InAppUpdateState = InAppUpdateState.Idle,
    onCheckForUpdates: () -> Unit = {},
    onCompleteUpdate: () -> Unit = {},
    onOpenSmartModeEditor: (modeId: String?, openCreateNew: Boolean) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val resources by rememberUpdatedState(LocalResources.current)
    val coroutineScope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                SettingsEffect.ShowSettingsReset -> {
                    snackbarHostState.showTopAlert(
                        message = resources.getString(R.string.snackbar_settings_reset),
                        variant = DsAlertVariant.Success,
                        duration = SnackbarDuration.Short,
                    )
                }
                SettingsEffect.ShowScenarioAppsSaved -> {
                    snackbarHostState.showTopAlert(
                        message = resources.getString(R.string.settings_scenario_apps_saved),
                        variant = DsAlertVariant.Success,
                        duration = SnackbarDuration.Short,
                    )
                }
                SettingsEffect.ShowScenarioResetToAuto -> {
                    snackbarHostState.showTopAlert(
                        message = resources.getString(R.string.settings_scenario_reset_auto_msg),
                        variant = DsAlertVariant.Info,
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }

    val contentState = uiState as? SettingsUiState.Content
    val saveError = contentState?.saveError == true
    val calibrationMsgRes = contentState?.calibrationSuccessMessageRes
    LaunchedEffect(saveError) {
        if (saveError) {
            snackbarHostState.showTopAlert(
                message = resources.getString(R.string.error_native_failed),
                variant = DsAlertVariant.Error,
                actionLabel = resources.getString(R.string.action_retry),
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            viewModel.onEvent(SettingsEvent.OnDismissError)
        }
    }
    LaunchedEffect(calibrationMsgRes) {
        if (calibrationMsgRes != null) {
            snackbarHostState.showTopAlert(
                message = resources.getString(calibrationMsgRes),
                variant = DsAlertVariant.Success,
                actionLabel = resources.getString(R.string.settings_done),
                duration = SnackbarDuration.Long,
            )
            viewModel.onEvent(SettingsEvent.OnDismissCalibrationMessage)
        }
    }

    SettingsScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        contentPadding = contentPadding,
        modifier = modifier,
        loadAppIcon = { pkg -> appsRepository?.loadAppIcon(pkg) },
        updateState = updateState,
        onCheckForUpdates = onCheckForUpdates,
        onCompleteUpdate = onCompleteUpdate,
        onNotificationPermissionDenied = {
            coroutineScope.launch {
                val result = snackbarHostState.showTopAlert(
                    message = resources.getString(R.string.settings_standby_notif_perm_required),
                    variant = DsAlertVariant.Warning,
                    actionLabel = resources.getString(R.string.nav_settings),
                    withDismissAction = true,
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, BuildConfig.APPLICATION_ID)
                        }
                    } else {
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            "package:${BuildConfig.APPLICATION_ID}".toUri(),
                        )
                    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                }
            }
        },
        onQuickTileFeedback = { messageRes, variant ->
            coroutineScope.launch {
                snackbarHostState.showTopAlert(
                    message = resources.getString(messageRes),
                    variant = variant,
                    duration = SnackbarDuration.Short,
                )
            }
        },
        onOpenSmartModeEditor = onOpenSmartModeEditor,
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
// OptIn(ExperimentalMaterial3Api::class) is required for Material 3 SingleChoiceSegmentedButtonRow.
// Stable alternative: Row of FilterChip composables.
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    loadAppIcon: suspend (String) -> ImageBitmap? = { null },
    updateState: InAppUpdateState = InAppUpdateState.Idle,
    onCheckForUpdates: () -> Unit = {},
    onCompleteUpdate: () -> Unit = {},
    onNotificationPermissionDenied: () -> Unit = {},
    onQuickTileFeedback: (Int, DsAlertVariant) -> Unit = { _, _ -> },
    onOpenSmartModeEditor: (modeId: String?, openCreateNew: Boolean) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.cardShadowColor()

    when (uiState) {
        SettingsUiState.Loading -> {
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

        is SettingsUiState.Content -> {
            var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
            var showOpenSourceDialog by remember { mutableStateOf(false) }
            var showQuickTileGuideDialog by remember { mutableStateOf(false) }
            var showLanguagePickerSheet by remember { mutableStateOf(false) }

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
                SpeedGaugeTopHeader(
                    title = stringResource(R.string.settings_title),
                )

                // Group 1: Appearance & Language Card
                PocketSectionHeader(title = stringResource(R.string.settings_theme_header))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = SpacingTokens.CardElevation,
                            shape = Radius500,
                            ambientColor = shadowTint,
                            spotColor = shadowTint,
                        ),
                    colors = CardDefaults.cardColors(containerColor = scheme.surface),
                    shape = Radius500,
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_theme),
                                    contentDescription = null,
                                    tint = scheme.accentForeground,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.settings_theme_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                )
                            }

                            val themes = remember { listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK) }
                            val themeItems = themes.map { theme ->
                                val label = when (theme) {
                                    ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
                                    ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
                                    ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
                                }
                                theme to label
                            }
                            DsSegmentedPillRow(
                                items = themeItems,
                                selectedItem = uiState.themeMode,
                                onSelect = { onEvent(SettingsEvent.OnSelectTheme(it)) },
                            )
                        }

                        PocketHairlineDivider(modifier = Modifier.padding(horizontal = 16.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_language),
                                    contentDescription = null,
                                    tint = scheme.accentForeground,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.settings_language_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            val activeLangLabel = if (uiState.appLanguage == AppLanguage.SYSTEM) {
                                stringResource(R.string.settings_lang_system)
                            } else {
                                uiState.appLanguage.nativeName
                            }
                            val activeLangSubLabel = if (uiState.appLanguage == AppLanguage.SYSTEM) {
                                stringResource(R.string.settings_language_system)
                            } else if (!uiState.appLanguage.englishName.equals(uiState.appLanguage.nativeName, ignoreCase = true)) {
                                uiState.appLanguage.englishName
                            } else {
                                uiState.appLanguage.code.uppercase(Locale.ROOT)
                            }
                            val langInteraction = remember { MutableInteractionSource() }

                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showLanguagePickerSheet = true
                                },
                                interactionSource = langInteraction,
                                shape = Radius400,
                                color = scheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tactilePressScale(langInteraction, pressedScale = 0.98f)
                                    .heightIn(min = 56.dp)
                                    .semantics { role = Role.Button },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Surface(
                                        shape = Radius300,
                                        color = scheme.primary,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 40.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                        ) {
                                            Text(
                                                text = activeLangLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = scheme.onPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .weight(2f)
                                            .padding(start = 4.dp, end = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = activeLangSubLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(
                                            painter = painterResource(R.drawable.ic_chevron_right),
                                            contentDescription = null,
                                            tint = scheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Group 2: Data Saver & Connection
                PocketSectionHeader(title = stringResource(R.string.settings_engine_info_title))

                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_video_saver,
                        title = stringResource(R.string.settings_video_saver_title),
                        caption = stringResource(R.string.settings_video_saver_desc),
                        showDivider = true,
                        onClick = { onEvent(SettingsEvent.OnToggleBlockQuic(!uiState.blockQuicUdp443)) },
                        modifier = Modifier.semantics {
                            role = Role.Switch
                            toggleableState = ToggleableState(uiState.blockQuicUdp443)
                        },
                        trailing = {
                            Switch(
                                checked = uiState.blockQuicUdp443,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = scheme.onPrimary,
                                    checkedTrackColor = scheme.primary,
                                    uncheckedThumbColor = scheme.onSurfaceVariant,
                                    uncheckedTrackColor = scheme.surfaceContainer,
                                    uncheckedBorderColor = Color.Transparent,
                                ),
                            )
                        },
                    )

                    if (uiState.meteredOptionSupported) {
                        SettingsHairlineRow(
                            iconRes = R.drawable.ic_metered,
                            title = stringResource(R.string.settings_metered_title),
                            caption = stringResource(R.string.settings_metered_desc),
                            showDivider = true,
                            onClick = { onEvent(SettingsEvent.OnToggleMetered(!uiState.markVpnAsMetered)) },
                            modifier = Modifier.semantics {
                                role = Role.Switch
                                toggleableState = ToggleableState(uiState.markVpnAsMetered)
                            },
                            trailing = {
                                Switch(
                                    checked = uiState.markVpnAsMetered,
                                    onCheckedChange = null,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = scheme.onPrimary,
                                        checkedTrackColor = scheme.primary,
                                        uncheckedThumbColor = scheme.onSurfaceVariant,
                                        uncheckedTrackColor = scheme.surfaceContainer,
                                        uncheckedBorderColor = Color.Transparent,
                                    ),
                                )
                            },
                        )
                    }

                    val notifPermissionLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.RequestPermission(),
                    ) { granted ->
                        if (granted) {
                            onEvent(SettingsEvent.OnToggleStandbyNotification(true))
                        } else {
                            onEvent(SettingsEvent.OnToggleStandbyNotification(false))
                            onNotificationPermissionDenied()
                        }
                    }

                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_notifications,
                        title = stringResource(R.string.settings_standby_notif_title),
                        caption = stringResource(R.string.settings_standby_notif_desc),
                        showDivider = true,
                        onClick = {
                            if (uiState.showStandbyNotification) {
                                onEvent(SettingsEvent.OnToggleStandbyNotification(false))
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onEvent(SettingsEvent.OnToggleStandbyNotification(true))
                            }
                        },
                        modifier = Modifier.semantics {
                            role = Role.Switch
                            toggleableState = ToggleableState(uiState.showStandbyNotification)
                        },
                        trailing = {
                            Switch(
                                checked = uiState.showStandbyNotification,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = scheme.onPrimary,
                                    checkedTrackColor = scheme.primary,
                                    uncheckedThumbColor = scheme.onSurfaceVariant,
                                    uncheckedTrackColor = scheme.surfaceContainer,
                                    uncheckedBorderColor = Color.Transparent,
                                ),
                            )
                        },
                    )

                    val tileLabel = stringResource(R.string.tile_speed_control)
                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_speed,
                        title = stringResource(R.string.settings_quick_tile_title),
                        caption = stringResource(
                            if (uiState.isQuickTileAdded) {
                                R.string.settings_quick_tile_added_desc
                            } else {
                                R.string.settings_quick_tile_desc
                            },
                        ),
                        showDivider = true,
                        trailing = if (uiState.isQuickTileAdded) {
                            {
                                Surface(
                                    shape = Radius200,
                                    color = scheme.tertiaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_quick_tile_added_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val statusBarManager = context.getSystemService(StatusBarManager::class.java)
                                if (statusBarManager != null) {
                                    runCatching {
                                        statusBarManager.requestAddTileService(
                                            ComponentName(context, SpeedTileService::class.java),
                                            tileLabel,
                                            android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_speed),
                                            ContextCompat.getMainExecutor(context),
                                        ) { resultCode ->
                                            when (resultCode) {
                                                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> {
                                                    onEvent(SettingsEvent.OnSetQuickTileAdded(true))
                                                    onQuickTileFeedback(
                                                        R.string.settings_quick_tile_msg_added,
                                                        DsAlertVariant.Success,
                                                    )
                                                }
                                                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> {
                                                    onEvent(SettingsEvent.OnSetQuickTileAdded(true))
                                                    onQuickTileFeedback(
                                                        R.string.settings_quick_tile_msg_already_added,
                                                        DsAlertVariant.Info,
                                                    )
                                                }
                                                else -> Unit
                                            }
                                        }
                                    }.onFailure {
                                        showQuickTileGuideDialog = true
                                    }
                                } else {
                                    showQuickTileGuideDialog = true
                                }
                            } else {
                                showQuickTileGuideDialog = true
                            }
                        },
                    )

                    val customScenarioCount = maxOf(uiState.scenarioCustomApps.customizedCount, uiState.customizedModesCount)
                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_tune,
                        title = stringResource(R.string.settings_custom_scenarios_title),
                        caption = if (customScenarioCount > 0) {
                            stringResource(R.string.settings_custom_scenarios_count_fmt, customScenarioCount)
                        } else {
                            stringResource(R.string.settings_custom_scenarios_auto_desc)
                        },
                        showDivider = false,
                        trailing = if (customScenarioCount > 0) {
                            {
                                Surface(
                                    shape = Radius200,
                                    color = scheme.primaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_custom_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.accentForeground,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        onClick = { onOpenSmartModeEditor(null, false) },
                    )
                }

                // Group 3: Advanced, Privacy & Reset Hairline Rows
                PocketSectionHeader(title = stringResource(R.string.settings_about_header))

                Column(modifier = Modifier.fillMaxWidth()) {
                    val updateCaption = when (updateState) {
                        InAppUpdateState.Checking -> stringResource(R.string.update_status_checking)
                        InAppUpdateState.UpToDate -> stringResource(R.string.update_status_up_to_date)
                        is InAppUpdateState.Available -> stringResource(R.string.update_status_available)
                        is InAppUpdateState.Downloading -> {
                            val pct = updateState.progressFraction?.let { (it * 100f).toInt().coerceIn(0, 100) }
                            if (pct != null) {
                                stringResource(R.string.update_status_downloading_fmt, pct)
                            } else {
                                stringResource(R.string.update_status_downloading)
                            }
                        }
                        InAppUpdateState.Downloaded -> stringResource(R.string.update_status_downloaded_tap)
                        InAppUpdateState.BlockedByZeroSpeed -> stringResource(R.string.update_status_blocked_short)
                        InAppUpdateState.Idle,
                        InAppUpdateState.NotSupported,
                        InAppUpdateState.Failed,
                        -> stringResource(R.string.update_current_version_fmt, BuildConfig.VERSION_NAME)
                    }
                    val updateTrailing: (@Composable () -> Unit)? = when (updateState) {
                        InAppUpdateState.Checking -> {
                            {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = scheme.primary,
                                )
                            }
                        }
                        is InAppUpdateState.Downloading -> {
                            val fraction = updateState.progressFraction
                            {
                                if (fraction != null) {
                                    CircularProgressIndicator(
                                        progress = { fraction },
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = scheme.primary,
                                        trackColor = scheme.surfaceContainer,
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = scheme.primary,
                                    )
                                }
                            }
                        }
                        is InAppUpdateState.Available -> {
                            {
                                Surface(
                                    shape = Radius200,
                                    color = scheme.primaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(R.string.update_badge_new),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.accentForeground,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                        InAppUpdateState.Downloaded -> {
                            {
                                Surface(
                                    shape = Radius200,
                                    color = scheme.tertiaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_restart),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                        else -> null
                    }
                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_update,
                        title = stringResource(R.string.settings_check_updates_title),
                        caption = updateCaption,
                        trailing = updateTrailing,
                        onClick = when (updateState) {
                            InAppUpdateState.Checking,
                            is InAppUpdateState.Downloading,
                            -> null
                            InAppUpdateState.Downloaded -> onCompleteUpdate
                            else -> onCheckForUpdates
                        },
                    )
                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_star,
                        title = stringResource(R.string.settings_rate_app_title),
                        caption = stringResource(R.string.settings_rate_app_desc),
                        onClick = {
                            val pkg = BuildConfig.APPLICATION_ID
                            val marketIntent = Intent(
                                Intent.ACTION_VIEW,
                                "market://details?id=$pkg".toUri(),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(marketIntent) }
                                .onFailure {
                                    val webIntent = Intent(
                                        Intent.ACTION_VIEW,
                                        "https://play.google.com/store/apps/details?id=$pkg".toUri(),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    runCatching { context.startActivity(webIntent) }
                                }
                        },
                    )
                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_mail,
                        title = stringResource(R.string.settings_contact_support_title),
                        caption = stringResource(R.string.settings_contact_support_desc),
                        onClick = {
                            val emailIntent = Intent(
                                Intent.ACTION_SENDTO,
                                "mailto:shehabadal9999@gmail.com".toUri(),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(emailIntent) }
                        },
                    )
                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_engine,
                        title = stringResource(R.string.settings_always_on_title),
                        caption = stringResource(R.string.settings_always_on_desc),
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                    )
                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_shield,
                        title = stringResource(R.string.disclosure_title),
                        caption = stringResource(R.string.settings_local_processing),
                        onClick = { onEvent(SettingsEvent.OnOpenDisclosure) },
                    )
                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_leaf,
                        title = stringResource(R.string.label_privacy_policy),
                        caption = stringResource(R.string.settings_privacy_policy_desc),
                        onClick = { showPrivacyPolicyDialog = true },
                    )
                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_engine,
                        title = stringResource(R.string.settings_open_source_title),
                        caption = stringResource(R.string.settings_open_source_desc),
                        onClick = { showOpenSourceDialog = true },
                    )
                    SettingsHairlineRow(
                        iconRes = R.drawable.ic_settings,
                        title = stringResource(R.string.settings_reset_defaults_title),
                        caption = stringResource(R.string.settings_reset_defaults_desc),
                        showDivider = false,
                        onClick = { onEvent(SettingsEvent.OnOpenResetConfirm) },
                    )
                }

                Spacer(modifier = Modifier.height(SpacingTokens.Spacing400))
            }

            if (uiState.isDisclosureSheetOpen) {
                VpnDisclosureDialog(
                    onAccept = { onEvent(SettingsEvent.OnDismissDisclosure) },
                    onDismiss = { onEvent(SettingsEvent.OnDismissDisclosure) },
                    readOnlyMode = true,
                )
            }

            if (showLanguagePickerSheet) {
                LanguagePickerBottomSheet(
                    selectedLanguage = uiState.appLanguage,
                    onSelectLanguage = { lang ->
                        onEvent(SettingsEvent.OnSelectLanguage(lang))
                    },
                    onDismiss = { showLanguagePickerSheet = false },
                )
            }

            if (showPrivacyPolicyDialog) {
                PrivacyPolicyDialog(
                    onDismiss = { showPrivacyPolicyDialog = false },
                )
            }

            if (uiState.scenarioEditor.isOpen) {
                SmartScenariosSettingsSheet(
                    editor = uiState.scenarioEditor,
                    loadAppIcon = loadAppIcon,
                    onSelectScenario = { onEvent(SettingsEvent.OnSelectEditorScenario(it)) },
                    onSearchChanged = { onEvent(SettingsEvent.OnScenarioSearchChanged(it)) },
                    onToggleApp = { onEvent(SettingsEvent.OnToggleScenarioApp(it)) },
                    onResetToAuto = { onEvent(SettingsEvent.OnResetScenarioToAuto) },
                    onSave = { onEvent(SettingsEvent.OnSaveScenarioApps) },
                    onRetry = { onEvent(SettingsEvent.OnRetryLoadScenarioApps) },
                    onDismiss = { onEvent(SettingsEvent.OnDismissScenarioEditor) },
                )
            }

            if (showQuickTileGuideDialog) {
                AlertDialog(
                    onDismissRequest = { showQuickTileGuideDialog = false },
                    shape = Radius600,
                    containerColor = scheme.surface,
                    title = {
                        Text(
                            text = stringResource(R.string.settings_quick_tile_guide_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.settings_quick_tile_guide_body),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = { showQuickTileGuideDialog = false },
                            shape = Radius400,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.settings_done))
                        }
                    },
                )
            }

            if (showOpenSourceDialog) {
                AlertDialog(
                    onDismissRequest = { showOpenSourceDialog = false },
                    shape = Radius600,
                    containerColor = scheme.surface,
                    title = {
                        Text(
                            text = stringResource(R.string.settings_open_source_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.settings_open_source_body),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = { showOpenSourceDialog = false },
                            shape = Radius400,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.settings_done))
                        }
                    },
                )
            }

            if (uiState.isResetConfirmOpen) {
                AlertDialog(
                    onDismissRequest = { onEvent(SettingsEvent.OnDismissResetConfirm) },
                    shape = Radius600,
                    containerColor = scheme.surface,
                    title = {
                        Text(
                            text = stringResource(R.string.settings_reset_confirm_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.settings_reset_confirm_desc),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = { onEvent(SettingsEvent.OnConfirmResetDefaults) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = scheme.error,
                                contentColor = scheme.onError,
                            ),
                            shape = Radius400,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.action_reset))
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { onEvent(SettingsEvent.OnDismissResetConfirm) },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartScenariosSettingsSheet(
    editor: ScenarioEditorState,
    loadAppIcon: suspend (String) -> ImageBitmap?,
    onSelectScenario: (SmartScenario) -> Unit,
    onSearchChanged: (String) -> Unit,
    onToggleApp: (String) -> Unit,
    onResetToAuto: () -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scenarioItems = listOf(
        SmartScenario.DATA_SAVER to stringResource(R.string.scenario_data_saver),
        SmartScenario.GAMING_PING to stringResource(R.string.scenario_gaming),
        SmartScenario.NIGHT_SLEEP to stringResource(R.string.scenario_night),
    )
    val roleHintRes = when (editor.selectedScenario) {
        SmartScenario.DATA_SAVER -> R.string.settings_scenario_hint_saver
        SmartScenario.GAMING_PING -> R.string.settings_scenario_hint_gaming
        SmartScenario.NIGHT_SLEEP -> R.string.settings_scenario_hint_night
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
        shape = Radius600,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = SpacingTokens.Spacing500)
                .padding(bottom = SpacingTokens.Spacing400),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_custom_scenarios_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.action_dismiss),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }

            DsSegmentedPillRow(
                items = scenarioItems,
                selectedItem = editor.selectedScenario,
                onSelect = onSelectScenario,
            )

            Text(
                text = stringResource(roleHintRes),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            TextField(
                value = editor.searchQuery,
                onValueChange = onSearchChanged,
                placeholder = { Text(stringResource(R.string.apps_search_hint)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                },
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = scheme.surfaceContainer,
                    unfocusedContainerColor = scheme.surfaceContainer,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedTextColor = scheme.onSurface,
                    unfocusedTextColor = scheme.onSurface,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_scenario_selected_count_fmt, editor.selectedCount),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Surface(
                        shape = Radius200,
                        color = if (editor.isCustomized) scheme.primaryContainer else scheme.surfaceContainer,
                    ) {
                        Text(
                            text = stringResource(
                                if (editor.isCustomized) R.string.settings_custom_badge else R.string.settings_auto_badge,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (editor.isCustomized) scheme.accentForeground else scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                if (editor.isCustomized) {
                    TextButton(
                        onClick = onResetToAuto,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(stringResource(R.string.settings_scenario_reset_auto))
                    }
                }
            }

            when {
                editor.isLoadingApps -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                    ) {
                        ShimmerListPlaceholder(itemCount = 4)
                    }
                }

                editor.loadError -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.error_native_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onRetry,
                            shape = Radius400,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }

                editor.apps.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_scenario_no_apps),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(
                            items = editor.apps,
                            key = { it.packageName },
                            contentType = { "scenario_app" },
                        ) { app ->
                            var iconBitmap by remember(app.packageName) { mutableStateOf<ImageBitmap?>(null) }
                            LaunchedEffect(app.packageName) {
                                iconBitmap = loadAppIcon(app.packageName)
                            }
                            Surface(
                                shape = Radius400,
                                color = if (app.isSelected) scheme.primaryContainer else scheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(Radius400)
                                    .clickable { onToggleApp(app.packageName) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (iconBitmap != null) {
                                        Image(
                                            bitmap = iconBitmap!!,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape),
                                        )
                                    } else {
                                        Surface(
                                            shape = CircleShape,
                                            color = scheme.surface,
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_apps),
                                                    contentDescription = null,
                                                    tint = scheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = app.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (app.isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = if (app.isSelected) scheme.primary else scheme.surface,
                                        modifier = Modifier.size(24.dp),
                                    ) {
                                        if (app.isSelected) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_check),
                                                    contentDescription = null,
                                                    tint = scheme.onPrimary,
                                                    modifier = Modifier.size(15.dp),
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

            Button(
                onClick = onSave,
                shape = Radius400,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@Preview(name = "Settings Content Preview", showBackground = true)
@Composable
private fun SettingsScreenContentPreview() {
    SpeedInternetTheme(darkTheme = false) {
        SettingsScreen(
            uiState = SettingsUiState.Content(
                appLanguage = AppLanguage.ARABIC,
                themeMode = ThemeMode.LIGHT,
                preferredUnit = SpeedUnit.MBPS,
                blockQuicUdp443 = true,
                markVpnAsMetered = true,
                meteredOptionSupported = true,
                isDisclosureSheetOpen = false,
                isResetConfirmOpen = false,
                saveError = false,
            ),
            onEvent = {},
            contentPadding = PaddingValues(),
        )
    }
}
