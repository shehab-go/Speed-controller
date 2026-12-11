package com.shehabgo.speedinternet.feature.profiles

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.model.NetworkProfileRules
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.ui.components.DsChip
import com.shehabgo.speedinternet.ui.components.DsChipVariant
import com.shehabgo.speedinternet.ui.components.EmptyStateCard
import com.shehabgo.speedinternet.ui.components.ErrorActionBanner
import com.shehabgo.speedinternet.ui.components.PocketHairlineDivider
import com.shehabgo.speedinternet.ui.components.PocketScreenHeader
import com.shehabgo.speedinternet.ui.components.ShimmerListPlaceholder
import com.shehabgo.speedinternet.ui.components.SignalStrengthBars
import com.shehabgo.speedinternet.ui.theme.Radius200
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.Radius600
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme

@Composable
fun ProfilesRoute(
    viewModel: ProfilesViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ProfilesScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        contentPadding = contentPadding,
        modifier = modifier,
    )
}

@Composable
fun ProfilesScreen(
    uiState: ProfilesUiState,
    onEvent: (ProfilesEvent) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.onSurface.copy(alpha = 0.07f)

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
            val currentNetworkLabel = when (uiState.currentTransport) {
                NetworkTransport.WIFI -> stringResource(R.string.network_wifi)
                NetworkTransport.CELLULAR -> stringResource(R.string.network_cellular)
                NetworkTransport.OTHER -> stringResource(R.string.network_other)
                NetworkTransport.NONE -> stringResource(R.string.network_none)
            }

            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(scheme.background)
                    .padding(contentPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = SpacingTokens.Spacing500, vertical = SpacingTokens.Spacing300),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Spacing400),
            ) {
                PocketScreenHeader(
                    eyebrow = currentNetworkLabel,
                    title = stringResource(R.string.profiles_title),
                    subtitle = stringResource(R.string.profiles_auto_toggle_desc),
                )

                AnimatedVisibility(visible = uiState.saveError) {
                    ErrorActionBanner(
                        message = stringResource(R.string.error_native_failed),
                        actionLabel = stringResource(R.string.action_retry),
                        onActionClick = { onEvent(ProfilesEvent.OnDismissSaveError) },
                    )
                }

                // Floating White Auto-Switch Card (Tangerine Accent when active)
                val isAutoEnabled = uiState.rules.usePerNetworkProfiles
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = SpacingTokens.CardElevation,
                            shape = Radius500,
                            ambientColor = if (isAutoEnabled) scheme.primary.copy(alpha = 0.14f) else shadowTint,
                            spotColor = if (isAutoEnabled) scheme.primary.copy(alpha = 0.14f) else shadowTint,
                        ),
                    colors = CardDefaults.cardColors(containerColor = scheme.surface),
                    border = if (isAutoEnabled) BorderStroke(1.2.dp, scheme.primary.copy(alpha = 0.45f)) else null,
                    shape = Radius500,
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(Radius500)
                            .toggleable(
                                value = isAutoEnabled,
                                role = Role.Switch,
                                onValueChange = { onEvent(ProfilesEvent.OnTogglePerNetwork(it)) },
                            )
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isAutoEnabled) scheme.primary else scheme.primaryContainer,
                            modifier = Modifier.size(46.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_network_switch),
                                    contentDescription = null,
                                    tint = if (isAutoEnabled) scheme.onPrimary else scheme.primary,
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
                                uncheckedBorderColor = scheme.outline,
                            ),
                        )
                    }
                }

                if (!isAutoEnabled) {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_speed,
                        title = stringResource(R.string.profiles_global_limit_title),
                        description = stringResource(R.string.profiles_empty_note),
                        actionLabel = stringResource(R.string.profiles_enable_auto_cta),
                        onActionClick = { onEvent(ProfilesEvent.OnTogglePerNetwork(true)) },
                    )
                } else {
                    SmartNetworkProfileCard(
                        iconRes = R.drawable.ic_wifi,
                        title = stringResource(R.string.profiles_wifi_title),
                        subtitle = stringResource(R.string.profiles_wifi_subtitle),
                        isCurrentNetwork = uiState.currentTransport == NetworkTransport.WIFI,
                        limit = uiState.rules.wifiLimit,
                        unit = uiState.preferredUnit,
                        unlimitedLabel = unlimitedLabel,
                        presetOptions = listOf(0L, 15L, 8L, 4L, 2L),
                        onSelectPreset = { mbps ->
                            onEvent(ProfilesEvent.OnSelectPresetSpeed(ProfileTargetNetwork.WIFI, mbps))
                        },
                        onCustomClick = {
                            onEvent(ProfilesEvent.OnEditProfile(ProfileTargetNetwork.WIFI))
                        },
                    )

                    SmartNetworkProfileCard(
                        iconRes = R.drawable.ic_cellular,
                        title = stringResource(R.string.profiles_cellular_title),
                        subtitle = stringResource(R.string.profiles_cellular_subtitle),
                        isCurrentNetwork = uiState.currentTransport == NetworkTransport.CELLULAR,
                        limit = uiState.rules.cellularLimit,
                        unit = uiState.preferredUnit,
                        unlimitedLabel = unlimitedLabel,
                        presetOptions = listOf(1L, 2L, 4L, 8L, 0L),
                        onSelectPreset = { mbps ->
                            onEvent(ProfilesEvent.OnSelectPresetSpeed(ProfileTargetNetwork.CELLULAR, mbps))
                        },
                        onCustomClick = {
                            onEvent(ProfilesEvent.OnEditProfile(ProfileTargetNetwork.CELLULAR))
                        },
                    )
                }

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
    presetOptions: List<Long>,
    onSelectPreset: (Long) -> Unit,
    onCustomClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val currentMbps = if (limit.downloadBytesPerSec <= 0L) 0L else limit.downloadBytesPerSec / 125_000L
    val dlFormatted = SpeedFormatter.formatRate(limit.downloadBytesPerSec, unit, unlimitedLabel)
    val shadowTint = if (isCurrentNetwork) scheme.primary.copy(alpha = 0.14f) else scheme.onSurface.copy(alpha = 0.07f)

    val signalBars = when {
        limit.downloadBytesPerSec <= 0L -> 4
        currentMbps >= 12L -> 4
        currentMbps >= 6L -> 3
        currentMbps >= 2L -> 2
        else -> 1
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        border = if (isCurrentNetwork) BorderStroke(1.5.dp, scheme.primary.copy(alpha = 0.55f)) else null,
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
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
                            tint = if (isCurrentNetwork) scheme.onPrimary else scheme.primary,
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
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SignalStrengthBars(level = signalBars)
                    Text(
                        text = dlFormatted,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                        maxLines = 1,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.profiles_select_speed_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presetOptions.forEach { mbps ->
                        val isSelected = (mbps == 0L && limit.downloadBytesPerSec <= 0L) ||
                            (mbps > 0L && currentMbps == mbps)
                        val label = when (mbps) {
                            0L -> stringResource(R.string.profiles_unlimited_speed)
                            else -> "$mbps Mbps"
                        }

                        DsChip(
                            label = label,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectPreset(mbps)
                            },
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

                    DsChip(
                        label = stringResource(R.string.profiles_custom_speed),
                        onClick = onCustomClick,
                        variant = DsChipVariant.Default,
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
                OutlinedTextField(
                    value = dlInput,
                    onValueChange = onDlChanged,
                    label = { Text(stringResource(R.string.label_download)) },
                    suffix = { Text(suffix) },
                    isError = hasError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = Radius400,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = ulInput,
                    onValueChange = onUlChanged,
                    label = { Text(stringResource(R.string.label_upload)) },
                    suffix = { Text(suffix) },
                    isError = hasError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = Radius400,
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
