package com.shehabgo.speedinternet.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shehabgo.speedinternet.BuildConfig
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.model.AppLanguage
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.ThemeMode
import com.shehabgo.speedinternet.core.update.InAppUpdateState
import com.shehabgo.speedinternet.ui.components.DsAlertVariant
import com.shehabgo.speedinternet.ui.components.DsSegmentedPillRow
import com.shehabgo.speedinternet.ui.components.PocketHairlineDivider
import com.shehabgo.speedinternet.ui.components.PocketSectionHeader
import com.shehabgo.speedinternet.ui.components.PrivacyPolicyDialog
import com.shehabgo.speedinternet.ui.components.SettingsHairlineRow
import com.shehabgo.speedinternet.ui.components.ShimmerListPlaceholder
import com.shehabgo.speedinternet.ui.components.SpeedGaugeTopHeader
import com.shehabgo.speedinternet.ui.components.VpnDisclosureDialog
import com.shehabgo.speedinternet.ui.components.showTopAlert
import com.shehabgo.speedinternet.ui.theme.Radius200
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.Radius600
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.cardShadowColor
import kotlinx.coroutines.launch

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    updateState: InAppUpdateState = InAppUpdateState.Idle,
    onCheckForUpdates: () -> Unit = {},
    onCompleteUpdate: () -> Unit = {},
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
    updateState: InAppUpdateState = InAppUpdateState.Idle,
    onCheckForUpdates: () -> Unit = {},
    onCompleteUpdate: () -> Unit = {},
    onNotificationPermissionDenied: () -> Unit = {},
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
                                )
                            }

                            val languages = remember {
                                listOf(AppLanguage.ARABIC, AppLanguage.ENGLISH, AppLanguage.SYSTEM)
                            }
                            val langItems = languages.map { lang ->
                                val label = when (lang) {
                                    AppLanguage.ARABIC -> stringResource(R.string.settings_lang_ar)
                                    AppLanguage.ENGLISH -> stringResource(R.string.settings_lang_en)
                                    AppLanguage.SYSTEM -> stringResource(R.string.settings_lang_system)
                                }
                                lang to label
                            }
                            DsSegmentedPillRow(
                                items = langItems,
                                selectedItem = uiState.appLanguage,
                                onSelect = { onEvent(SettingsEvent.OnSelectLanguage(it)) },
                            )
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
                        showDivider = false,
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

            if (showPrivacyPolicyDialog) {
                PrivacyPolicyDialog(
                    onDismiss = { showPrivacyPolicyDialog = false },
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
