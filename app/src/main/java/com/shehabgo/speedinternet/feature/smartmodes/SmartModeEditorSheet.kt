package com.shehabgo.speedinternet.feature.smartmodes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.AppRuleScope
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.SmartModeIcon
import com.shehabgo.speedinternet.core.model.SmartModeNetworkTrigger
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.network.SmartScenario
import com.shehabgo.speedinternet.core.network.SmartScenarioEngine
import com.shehabgo.speedinternet.ui.components.DsButton
import com.shehabgo.speedinternet.ui.components.DsButtonSize
import com.shehabgo.speedinternet.ui.components.DsButtonVariant
import com.shehabgo.speedinternet.ui.components.DsSegmentedPillRow
import com.shehabgo.speedinternet.ui.components.ShimmerListPlaceholder
import com.shehabgo.speedinternet.ui.components.SpeedTierStepperControls
import com.shehabgo.speedinternet.ui.components.bytesPerSecToStepperMbps
import com.shehabgo.speedinternet.ui.components.formatStepperSpeedLabel
import com.shehabgo.speedinternet.ui.components.mbpsToBytesPerSec
import com.shehabgo.speedinternet.ui.theme.Radius200
import com.shehabgo.speedinternet.ui.theme.Radius300
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.Radius600
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.isDarkSurface

@DrawableRes
fun SmartModeIcon.toDrawableRes(): Int = when (this) {
    SmartModeIcon.LEAF -> R.drawable.ic_leaf
    SmartModeIcon.BOLT -> R.drawable.ic_bolt
    SmartModeIcon.SHIELD -> R.drawable.ic_shield
    SmartModeIcon.SPEED -> R.drawable.ic_speed
    SmartModeIcon.STAR -> R.drawable.ic_star
    SmartModeIcon.APPS -> R.drawable.ic_apps
    SmartModeIcon.WIFI -> R.drawable.ic_wifi
    SmartModeIcon.CELLULAR -> R.drawable.ic_cellular
}

@Composable
fun smartModeDisplayName(profile: SmartModeProfile): String = when (profile.builtInScenario) {
    SmartScenario.DATA_SAVER -> stringResource(R.string.scenario_data_saver)
    SmartScenario.GAMING_PING -> stringResource(R.string.scenario_gaming)
    SmartScenario.NIGHT_SLEEP -> stringResource(R.string.scenario_night)
    null -> profile.customName.ifBlank { stringResource(R.string.smart_mode_custom_default_name) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartModeEditorSheet(
    uiState: SmartModeEditorUiState,
    onEvent: (SmartModeEditorEvent) -> Unit,
    loadAppIcon: suspend (String) -> ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    if (!uiState.isOpen) return
    val selectedMode = uiState.selectedMode ?: return

    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var timePickerTarget by remember { mutableStateOf<Boolean?>(null) } // true = start, false = end

    ModalBottomSheet(
        onDismissRequest = { onEvent(SmartModeEditorEvent.Dismiss) },
        sheetState = sheetState,
        containerColor = scheme.surface,
        shape = Radius600,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(scheme.onSurfaceVariant.copy(alpha = 0.28f)),
            )
        },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = SpacingTokens.Spacing500)
                .padding(bottom = SpacingTokens.Spacing300),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_custom_scenarios_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (uiState.canCreateMore) {
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEvent(SmartModeEditorEvent.OpenCreateDialog)
                        },
                        shape = CircleShape,
                        color = scheme.primaryContainer,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(
                            text = stringResource(R.string.smart_mode_new_btn),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.accentForeground,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                IconButton(
                    onClick = { onEvent(SmartModeEditorEvent.Dismiss) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.action_dismiss),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }

            // Mode selector strip (3 built-ins + up to 3 custom modes)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (mode in uiState.modes) {
                    val isSelected = mode.id == selectedMode.id
                    val isDirty = mode.id in uiState.dirtyModeIds
                    val label = smartModeDisplayName(mode)
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEvent(SmartModeEditorEvent.SelectMode(mode.id))
                        },
                        shape = CircleShape,
                        color = if (isSelected) scheme.primary else scheme.surfaceContainer,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .semantics {
                                role = Role.Tab
                                selected = isSelected
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(mode.icon.toDrawableRes()),
                                contentDescription = null,
                                tint = if (isSelected) scheme.onPrimary else scheme.accentForeground,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (isDirty) "$label •" else label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) scheme.onPrimary else scheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Live Summary Card
            LiveModeSummaryCard(
                mode = selectedMode,
                selectedAppsCount = uiState.selectedAppsCount,
            )

            // 3-Tab Segmented Navigation
            val tabItems = listOf(
                SmartModeEditorTab.SPEED_RULES to stringResource(R.string.smart_mode_tab_rules),
                SmartModeEditorTab.APPS to stringResource(R.string.smart_mode_tab_apps),
                SmartModeEditorTab.AUTOMATION to stringResource(R.string.smart_mode_tab_auto),
            )
            DsSegmentedPillRow(
                items = tabItems,
                selectedItem = uiState.activeTab,
                onSelect = { onEvent(SmartModeEditorEvent.SelectTab(it)) },
            )

            // Tab Content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 380.dp),
            ) {
                when (uiState.activeTab) {
                    SmartModeEditorTab.SPEED_RULES -> SpeedRulesTab(
                        mode = selectedMode,
                        onEvent = onEvent,
                    )

                    SmartModeEditorTab.APPS -> AppsTab(
                        mode = selectedMode,
                        uiState = uiState,
                        loadAppIcon = loadAppIcon,
                        onEvent = onEvent,
                    )

                    SmartModeEditorTab.AUTOMATION -> AutomationTab(
                        mode = selectedMode,
                        onEvent = onEvent,
                        onOpenStartTimePicker = { timePickerTarget = true },
                        onOpenEndTimePicker = { timePickerTarget = false },
                    )
                }
            }

            // Sticky Save Button
            val saveLabel = if (uiState.dirtyModeIds.size > 1) {
                stringResource(R.string.smart_mode_save_count_fmt, uiState.dirtyModeIds.size)
            } else {
                stringResource(R.string.action_save)
            }
            DsButton(
                text = saveLabel,
                onClick = { onEvent(SmartModeEditorEvent.SaveAll) },
                enabled = !uiState.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // Per-App Speed Override Dialog
    val editingApp = uiState.editingAppRow
    if (editingApp != null) {
        ModeAppSpeedDialog(
            appName = editingApp.displayName,
            initialLimit = editingApp.effectiveLimit ?: selectedMode.defaultAppLimit,
            onApply = { newLimit ->
                onEvent(SmartModeEditorEvent.SetSingleAppSpeed(editingApp.packageName, newLimit))
            },
            onRemove = {
                onEvent(SmartModeEditorEvent.SetSingleAppSpeed(editingApp.packageName, null))
            },
            onDismiss = { onEvent(SmartModeEditorEvent.DismissAppSpeedPicker) },
        )
    }

    // Time Picker Dialog
    val pickingStart = timePickerTarget
    if (pickingStart != null) {
        val currentMinutes = if (pickingStart) selectedMode.scheduleStartMinute else selectedMode.scheduleEndMinute
        val timePickerState = rememberTimePickerState(
            initialHour = currentMinutes / 60,
            initialMinute = currentMinutes % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { timePickerTarget = null },
            shape = Radius600,
            containerColor = scheme.surface,
            title = {
                Text(
                    text = stringResource(
                        if (pickingStart) R.string.smart_mode_schedule_start else R.string.smart_mode_schedule_end,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val minutes = timePickerState.hour * 60 + timePickerState.minute
                        if (pickingStart) {
                            onEvent(SmartModeEditorEvent.UpdateScheduleStart(minutes))
                        } else {
                            onEvent(SmartModeEditorEvent.UpdateScheduleEnd(minutes))
                        }
                        timePickerTarget = null
                    },
                    shape = Radius400,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(stringResource(R.string.action_apply))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { timePickerTarget = null },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Create Custom Mode Dialog
    if (uiState.isCreateDialogOpen) {
        CreateCustomModeDialog(
            onCreate = { name, icon, capture ->
                onEvent(SmartModeEditorEvent.CreateCustomMode(name, icon, capture))
            },
            onDismiss = { onEvent(SmartModeEditorEvent.DismissCreateDialog) },
        )
    }

    // Delete Custom Mode Confirmation Dialog
    val deleteId = uiState.pendingDeleteModeId
    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { onEvent(SmartModeEditorEvent.CancelDeleteCustomMode) },
            shape = Radius600,
            containerColor = scheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.smart_mode_delete_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.smart_mode_delete_desc),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = { onEvent(SmartModeEditorEvent.ConfirmDeleteCustomMode) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.error,
                        contentColor = scheme.onError,
                    ),
                    shape = Radius400,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(stringResource(R.string.smart_mode_delete_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { onEvent(SmartModeEditorEvent.CancelDeleteCustomMode) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun LiveModeSummaryCard(
    mode: SmartModeProfile,
    selectedAppsCount: Int,
) {
    val scheme = MaterialTheme.colorScheme
    val openLabel = stringResource(R.string.stepper_open)
    val blockedLabel = stringResource(R.string.stepper_blocked)
    val speedLabel = formatStepperSpeedLabel(
        dlMbps = bytesPerSecToStepperMbps(mode.globalLimit.downloadBytesPerSec),
        openLabel = openLabel,
        blockedLabel = blockedLabel,
    )
    val scopeLabel = when (mode.networkScope) {
        AppRuleScope.ALL -> stringResource(R.string.rule_scope_all)
        AppRuleScope.WIFI -> stringResource(R.string.rule_scope_wifi)
        AppRuleScope.CELLULAR -> stringResource(R.string.rule_scope_cellular)
    }
    val autoBadge = when {
        mode.scheduleEnabled -> "${SmartScenarioEngine.formatMinuteOfDay(mode.scheduleStartMinute)}–${SmartScenarioEngine.formatMinuteOfDay(mode.scheduleEndMinute)}"
        mode.networkTrigger == SmartModeNetworkTrigger.CELLULAR -> stringResource(R.string.rule_scope_cellular)
        mode.networkTrigger == SmartModeNetworkTrigger.WIFI -> stringResource(R.string.smart_mode_trigger_wifi)
        else -> null
    }

    Surface(
        shape = Radius400,
        color = scheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.smart_mode_summary_speed_fmt, speedLabel, scopeLabel),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.settings_scenario_selected_count_fmt, selectedAppsCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (autoBadge != null) {
                Surface(
                    shape = Radius200,
                    color = scheme.primaryContainer,
                ) {
                    Text(
                        text = autoBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.accentForeground,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedRulesTab(
    mode: SmartModeProfile,
    onEvent: (SmartModeEditorEvent) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (mode.isCustomMode) {
            TextField(
                value = mode.customName,
                onValueChange = { onEvent(SmartModeEditorEvent.UpdateCustomName(it)) },
                placeholder = { Text(stringResource(R.string.smart_mode_name_hint)) },
                singleLine = true,
                shape = Radius400,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = scheme.surfaceContainer,
                    unfocusedContainerColor = scheme.surfaceContainer,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            IconPickerRow(
                selectedIcon = mode.icon,
                onSelectIcon = { onEvent(SmartModeEditorEvent.UpdateIcon(it)) },
            )
        }

        // Global Speed Stepper Card
        Surface(
            shape = Radius400,
            color = scheme.surfaceContainer.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.smart_mode_global_speed),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Surface(
                        onClick = { onEvent(SmartModeEditorEvent.CaptureCurrentSetup) },
                        shape = CircleShape,
                        color = scheme.primaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.smart_mode_capture_current),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.accentForeground,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
                SpeedTierStepperControls(
                    currentDlMbps = bytesPerSecToStepperMbps(mode.globalLimit.downloadBytesPerSec),
                    onSpeedChange = { dlMbps, ulMbps ->
                        val dlBps = mbpsToBytesPerSec(dlMbps)
                        val ulBps = if (dlBps == SpeedUnit.BLOCKED || dlBps == SpeedUnit.UNLIMITED) {
                            dlBps
                        } else {
                            mbpsToBytesPerSec(ulMbps)
                        }
                        onEvent(
                            SmartModeEditorEvent.UpdateGlobalLimit(
                                SpeedLimitConfig(
                                    downloadBytesPerSec = dlBps,
                                    uploadBytesPerSec = ulBps,
                                    presetId = SpeedLimitConfig.PRESET_CUSTOM_ID,
                                ),
                            ),
                        )
                    },
                    compact = true,
                    showDescription = false,
                )
            }
        }

        // Network Scope
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.smart_mode_network_scope),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurfaceVariant,
            )
            val scopes = listOf(
                AppRuleScope.ALL to stringResource(R.string.rule_scope_all),
                AppRuleScope.WIFI to stringResource(R.string.rule_scope_wifi),
                AppRuleScope.CELLULAR to stringResource(R.string.rule_scope_cellular),
            )
            DsSegmentedPillRow(
                items = scopes,
                selectedItem = mode.networkScope,
                onSelect = { onEvent(SmartModeEditorEvent.UpdateNetworkScope(it)) },
            )
            val scopeHintRes = when (mode.networkScope) {
                AppRuleScope.ALL -> R.string.smart_mode_scope_hint_all
                AppRuleScope.WIFI -> R.string.smart_mode_scope_hint_wifi
                AppRuleScope.CELLULAR -> R.string.smart_mode_scope_hint_cellular
            }
            Text(
                text = stringResource(scopeHintRes),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }

        // Video Data Saver Toggle
        Surface(
            onClick = { onEvent(SmartModeEditorEvent.ToggleVideoSaver(!mode.enableVideoSaver)) },
            shape = Radius400,
            color = scheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    role = Role.Switch
                    toggleableState = ToggleableState(mode.enableVideoSaver)
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_video_saver),
                    contentDescription = null,
                    tint = scheme.accentForeground,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_video_saver_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                }
                Switch(
                    checked = mode.enableVideoSaver,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = scheme.onPrimary,
                        checkedTrackColor = scheme.primary,
                        uncheckedThumbColor = scheme.onSurfaceVariant,
                        uncheckedTrackColor = scheme.surface,
                        uncheckedBorderColor = Color.Transparent,
                    ),
                )
            }
        }
    }
}

@Composable
private fun AppsTab(
    mode: SmartModeProfile,
    uiState: SmartModeEditorUiState,
    loadAppIcon: suspend (String) -> ImageBitmap?,
    onEvent: (SmartModeEditorEvent) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val openLabel = stringResource(R.string.stepper_open)
    val blockedLabel = stringResource(R.string.stepper_blocked)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Default speed for newly toggled apps
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.smart_mode_default_app_speed),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurfaceVariant,
            )
            val defaults = listOf(
                LimitPair(SmartScenarioEngine.BPS_1M_DL, SmartScenarioEngine.BPS_1M_UL) to "1 Mbps",
                LimitPair(SmartScenarioEngine.BPS_2M_DL, SmartScenarioEngine.BPS_2M_UL) to "2 Mbps",
                LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED) to "∞ $openLabel",
                LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED) to blockedLabel,
            )
            for ((pair, label) in defaults) {
                val active = mode.defaultAppLimit == pair
                Surface(
                    onClick = { onEvent(SmartModeEditorEvent.UpdateDefaultAppLimit(pair)) },
                    shape = CircleShape,
                    color = if (active) scheme.primary else scheme.surfaceContainer,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (active) scheme.onPrimary else scheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Search
        TextField(
            value = uiState.searchQuery,
            onValueChange = { onEvent(SmartModeEditorEvent.SearchChanged(it)) },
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
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        // Category Filter Row + Clear action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChipPill(
                label = stringResource(R.string.settings_scenario_selected_count_fmt, uiState.selectedAppsCount),
                selected = uiState.showSelectedOnly,
                onClick = { onEvent(SmartModeEditorEvent.SelectCategoryFilter(null, !uiState.showSelectedOnly)) },
            )
            FilterChipPill(
                label = stringResource(R.string.category_all),
                selected = !uiState.showSelectedOnly && uiState.selectedCategory == null,
                onClick = { onEvent(SmartModeEditorEvent.SelectCategoryFilter(null, false)) },
            )
            FilterChipPill(
                label = stringResource(R.string.category_media),
                selected = !uiState.showSelectedOnly && uiState.selectedCategory == AppCategory.MEDIA,
                onClick = { onEvent(SmartModeEditorEvent.SelectCategoryFilter(AppCategory.MEDIA, false)) },
            )
            FilterChipPill(
                label = stringResource(R.string.category_social),
                selected = !uiState.showSelectedOnly && uiState.selectedCategory == AppCategory.SOCIAL,
                onClick = { onEvent(SmartModeEditorEvent.SelectCategoryFilter(AppCategory.SOCIAL, false)) },
            )
            FilterChipPill(
                label = stringResource(R.string.category_games),
                selected = !uiState.showSelectedOnly && uiState.selectedCategory == AppCategory.GAMES,
                onClick = { onEvent(SmartModeEditorEvent.SelectCategoryFilter(AppCategory.GAMES, false)) },
            )
            if (uiState.selectedAppsCount > 0) {
                TextButton(
                    onClick = { onEvent(SmartModeEditorEvent.ClearAllApps) },
                ) {
                    Text(
                        text = stringResource(R.string.action_clear_filter),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.accentForeground,
                    )
                }
            }
        }

        // Apps List
        when {
            uiState.isLoadingApps -> {
                Box(modifier = Modifier.fillMaxWidth().height(180.dp)) {
                    ShimmerListPlaceholder(itemCount = 3)
                }
            }

            uiState.loadError -> {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.error_native_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Button(onClick = { onEvent(SmartModeEditorEvent.RetryLoadApps) }, shape = Radius400) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }

            uiState.filteredApps.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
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
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(
                        items = uiState.filteredApps,
                        key = { it.packageName },
                        contentType = { "mode_app_row" },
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
                                .clickable { onEvent(SmartModeEditorEvent.ToggleApp(app.packageName)) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                                                modifier = Modifier.size(16.dp),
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
                                if (app.effectiveLimit != null) {
                                    val isBlocked = app.effectiveLimit.downloadBytesPerSec == SpeedUnit.BLOCKED
                                    val isOpen = app.effectiveLimit.downloadBytesPerSec == SpeedUnit.UNLIMITED
                                    val badgeBg = when {
                                        isBlocked -> scheme.errorContainer
                                        isOpen -> scheme.tertiaryContainer
                                        else -> scheme.surface
                                    }
                                    val badgeInk = when {
                                        isBlocked -> if (scheme.isDarkSurface) scheme.onErrorContainer else scheme.error
                                        isOpen -> if (scheme.isDarkSurface) scheme.onTertiaryContainer else scheme.tertiary
                                        else -> scheme.accentForeground
                                    }
                                    Surface(
                                        onClick = { onEvent(SmartModeEditorEvent.OpenAppSpeedPicker(app.packageName)) },
                                        shape = Radius200,
                                        color = badgeBg,
                                    ) {
                                        Text(
                                            text = formatStepperSpeedLabel(
                                                dlMbps = bytesPerSecToStepperMbps(app.effectiveLimit.downloadBytesPerSec),
                                                openLabel = openLabel,
                                                blockedLabel = blockedLabel,
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeInk,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                if (app.isSelected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = scheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_check),
                                                contentDescription = null,
                                                tint = scheme.onPrimary,
                                                modifier = Modifier.size(13.dp),
                                            )
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(scheme.surface),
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
private fun AutomationTab(
    mode: SmartModeProfile,
    onEvent: (SmartModeEditorEvent) -> Unit,
    onOpenStartTimePicker: () -> Unit,
    onOpenEndTimePicker: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Time Schedule Card
        Surface(
            shape = Radius400,
            color = scheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.smart_mode_schedule_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.smart_mode_schedule_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = mode.scheduleEnabled,
                        onCheckedChange = { onEvent(SmartModeEditorEvent.ToggleSchedule(it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = scheme.onPrimary,
                            checkedTrackColor = scheme.primary,
                            uncheckedThumbColor = scheme.onSurfaceVariant,
                            uncheckedTrackColor = scheme.surface,
                            uncheckedBorderColor = Color.Transparent,
                        ),
                    )
                }

                if (mode.scheduleEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TimeWindowButton(
                            label = stringResource(R.string.smart_mode_schedule_start),
                            timeText = SmartScenarioEngine.formatMinuteOfDay(mode.scheduleStartMinute),
                            onClick = onOpenStartTimePicker,
                            modifier = Modifier.weight(1f),
                        )
                        TimeWindowButton(
                            label = stringResource(R.string.smart_mode_schedule_end),
                            timeText = SmartScenarioEngine.formatMinuteOfDay(mode.scheduleEndMinute),
                            onClick = onOpenEndTimePicker,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Network Auto-Trigger Card (Off / Mobile Data / Wi-Fi)
        Surface(
            shape = Radius400,
            color = scheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(
                            if (mode.networkTrigger == SmartModeNetworkTrigger.WIFI) R.drawable.ic_wifi else R.drawable.ic_cellular,
                        ),
                        contentDescription = null,
                        tint = scheme.accentForeground,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.smart_mode_auto_network_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.smart_mode_auto_network_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                DsSegmentedPillRow(
                    items = listOf(
                        SmartModeNetworkTrigger.NONE to stringResource(R.string.smart_mode_auto_network_off),
                        SmartModeNetworkTrigger.CELLULAR to stringResource(R.string.rule_scope_cellular),
                        SmartModeNetworkTrigger.WIFI to stringResource(R.string.smart_mode_trigger_wifi),
                    ),
                    selectedItem = mode.networkTrigger,
                    onSelect = { onEvent(SmartModeEditorEvent.UpdateNetworkTrigger(it)) },
                )
            }
        }

        // Lock Manual Controls Toggle Card
        Surface(
            onClick = { onEvent(SmartModeEditorEvent.ToggleLockManualControls(!mode.lockManualControls)) },
            shape = Radius400,
            color = scheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    role = Role.Switch
                    toggleableState = ToggleableState(mode.lockManualControls)
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_shield),
                    contentDescription = null,
                    tint = scheme.accentForeground,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.smart_mode_lock_controls_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.smart_mode_lock_controls_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = mode.lockManualControls,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = scheme.onPrimary,
                        checkedTrackColor = scheme.primary,
                        uncheckedThumbColor = scheme.onSurfaceVariant,
                        uncheckedTrackColor = scheme.surface,
                        uncheckedBorderColor = Color.Transparent,
                    ),
                )
            }
        }

        // Reset or Delete Action
        val builtIn = mode.builtInScenario
        if (builtIn != null) {
            if (mode.isCustomized) {
                DsButton(
                    text = stringResource(R.string.settings_scenario_reset_auto),
                    onClick = { onEvent(SmartModeEditorEvent.ResetBuiltInMode(builtIn)) },
                    variant = DsButtonVariant.Ghost,
                    size = DsButtonSize.Medium,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            DsButton(
                text = stringResource(R.string.smart_mode_delete_action),
                onClick = { onEvent(SmartModeEditorEvent.RequestDeleteCustomMode(mode.id)) },
                variant = DsButtonVariant.Destructive,
                size = DsButtonSize.Medium,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TimeWindowButton(
    label: String,
    timeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = Radius300,
        color = scheme.surface,
        modifier = modifier.minimumInteractiveComponentSize(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = timeText,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = scheme.accentForeground,
            )
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) scheme.primary else scheme.surfaceContainer,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) scheme.onPrimary else scheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun IconPickerRow(
    selectedIcon: SmartModeIcon,
    onSelectIcon: (SmartModeIcon) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (icon in SmartModeIcon.entries) {
            val isSelected = icon == selectedIcon
            Surface(
                onClick = { onSelectIcon(icon) },
                shape = CircleShape,
                color = if (isSelected) scheme.primary else scheme.surfaceContainer,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(icon.toDrawableRes()),
                        contentDescription = null,
                        tint = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeAppSpeedDialog(
    appName: String,
    initialLimit: LimitPair,
    onApply: (LimitPair) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var draftPair by remember(initialLimit) { mutableStateOf(initialLimit) }
    val openLabel = stringResource(R.string.stepper_open)
    val blockedLabel = stringResource(R.string.stepper_blocked)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = Radius600,
        containerColor = scheme.surface,
        title = {
            Text(
                text = appName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SpeedTierStepperControls(
                    currentDlMbps = bytesPerSecToStepperMbps(draftPair.downloadBytesPerSec),
                    onSpeedChange = { dlMbps, ulMbps ->
                        val dlBps = mbpsToBytesPerSec(dlMbps)
                        val ulBps = if (dlBps == SpeedUnit.BLOCKED || dlBps == SpeedUnit.UNLIMITED) {
                            dlBps
                        } else {
                            mbpsToBytesPerSec(ulMbps)
                        }
                        draftPair = LimitPair(dlBps, ulBps)
                    },
                    compact = true,
                    showDescription = false,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        LimitPair(SmartScenarioEngine.BPS_1M_DL, SmartScenarioEngine.BPS_1M_UL) to "1M",
                        LimitPair(SmartScenarioEngine.BPS_2M_DL, SmartScenarioEngine.BPS_2M_UL) to "2M",
                        LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED) to "∞ $openLabel",
                        LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED) to blockedLabel,
                    ).forEach { (pair, label) ->
                        val selected = draftPair == pair
                        Surface(
                            onClick = { draftPair = pair },
                            shape = Radius300,
                            color = if (selected) scheme.primary else scheme.surfaceContainer,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) scheme.onPrimary else scheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(draftPair) },
                shape = Radius400,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onRemove,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(
                    text = stringResource(R.string.smart_mode_remove_app),
                    color = scheme.error,
                )
            }
        },
    )
}

@Composable
private fun CreateCustomModeDialog(
    onCreate: (String, SmartModeIcon, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf(SmartModeIcon.STAR) }
    var captureCurrent by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = Radius600,
        containerColor = scheme.surface,
        title = {
            Text(
                text = stringResource(R.string.smart_mode_create_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(
                    value = name,
                    onValueChange = { name = it.take(28) },
                    placeholder = { Text(stringResource(R.string.smart_mode_name_hint)) },
                    singleLine = true,
                    shape = Radius400,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = scheme.surfaceContainer,
                        unfocusedContainerColor = scheme.surfaceContainer,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                IconPickerRow(
                    selectedIcon = icon,
                    onSelectIcon = { icon = it },
                )
                Surface(
                    onClick = { captureCurrent = !captureCurrent },
                    shape = Radius400,
                    color = scheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.smart_mode_copy_current_toggle),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = captureCurrent,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = scheme.onPrimary,
                                checkedTrackColor = scheme.primary,
                                uncheckedThumbColor = scheme.onSurfaceVariant,
                                uncheckedTrackColor = scheme.surface,
                                uncheckedBorderColor = Color.Transparent,
                            ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, icon, captureCurrent) },
                enabled = name.trim().isNotEmpty(),
                shape = Radius400,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(stringResource(R.string.smart_mode_create_action))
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
