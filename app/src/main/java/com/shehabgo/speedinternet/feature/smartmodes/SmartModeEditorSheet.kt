package com.shehabgo.speedinternet.feature.smartmodes

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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

    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden },
    )
    val sheetProperties = remember {
        ModalBottomSheetProperties(
            shouldDismissOnBackPress = false,
            shouldDismissOnClickOutside = false,
        )
    }
    var timePickerTarget by remember { mutableStateOf<Boolean?>(null) } // true = start, false = end

    ModalBottomSheet(
        onDismissRequest = {},
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        properties = sheetProperties,
        containerColor = scheme.surface,
        shape = Radius600,
        dragHandle = null,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(top = SpacingTokens.Spacing400)
                .padding(horizontal = SpacingTokens.Spacing500)
                .padding(bottom = SpacingTokens.Spacing300),
        ) {
            AnimatedContent(
                targetState = uiState.screen,
                transitionSpec = {
                    val forward = targetState == SmartModeSheetScreen.EDITOR
                    val slideIn = slideInHorizontally(animationSpec = tween(220)) { width ->
                        if (forward) width / 6 else -width / 6
                    }
                    val slideOut = slideOutHorizontally(animationSpec = tween(180)) { width ->
                        if (forward) -width / 8 else width / 8
                    }
                    (fadeIn(tween(220)) + slideIn) togetherWith (fadeOut(tween(150)) + slideOut)
                },
                label = "smart_mode_sheet_screen",
            ) { screen ->
                when (screen) {
                    SmartModeSheetScreen.HUB -> {
                        SmartModeHubContent(
                            uiState = uiState,
                            onEvent = onEvent,
                        )
                    }

                    SmartModeSheetScreen.EDITOR -> {
                        val draft = uiState.editingDraft
                        if (draft != null) {
                            SmartModeFocusedEditorContent(
                                draft = draft,
                                uiState = uiState,
                                loadAppIcon = loadAppIcon,
                                onEvent = onEvent,
                                onOpenStartTimePicker = { timePickerTarget = true },
                                onOpenEndTimePicker = { timePickerTarget = false },
                            )
                        }
                    }
                }
            }
        }
    }

    // Per-App Speed Override Dialog
    val editingApp = uiState.editingAppRow
    val currentDraft = uiState.editingDraft
    if (editingApp != null && currentDraft != null) {
        ModeAppSpeedDialog(
            appName = editingApp.displayName,
            initialLimit = editingApp.effectiveLimit ?: currentDraft.defaultAppLimit,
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
    if (pickingStart != null && currentDraft != null) {
        val currentMinutes = if (pickingStart) currentDraft.scheduleStartMinute else currentDraft.scheduleEndMinute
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
private fun SmartModeHubContent(
    uiState: SmartModeEditorUiState,
    onEvent: (SmartModeEditorEvent) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val customModes = remember(uiState.modes) { uiState.modes.filter { it.isCustomMode } }
    val builtInModes = remember(uiState.modes) { uiState.modes.filter { !it.isCustomMode } }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Clean Hub Header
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
            IconButton(
                onClick = { onEvent(SmartModeEditorEvent.Dismiss) },
                enabled = !uiState.isSaving,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.action_dismiss),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }

        // Scrollable Hub Sections
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 280.dp, max = 500.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Section 1: Custom Modes + Create New Card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.smart_mode_section_custom),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = CircleShape,
                        color = scheme.surfaceContainer,
                    ) {
                        Text(
                            text = "${customModes.size}/${SmartModeProfile.MAX_CUSTOM_MODES}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                if (customModes.isEmpty()) {
                    Surface(
                        shape = Radius400,
                        color = scheme.surfaceContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.smart_mode_create_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                } else {
                    for (mode in customModes) {
                        ModeHubCard(
                            mode = mode,
                            selectedAppsCount = uiState.modeAppCounts[mode.id] ?: mode.appOverrides.size,
                            isActive = uiState.activeModeId == mode.id,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onEvent(SmartModeEditorEvent.StartEditMode(mode.id))
                            },
                        )
                    }
                }
            }

            // Section 2: Built-in Modes
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.smart_mode_section_builtin),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurfaceVariant,
                )

                for (mode in builtInModes) {
                    ModeHubCard(
                        mode = mode,
                        selectedAppsCount = uiState.modeAppCounts[mode.id] ?: mode.appOverrides.size,
                        isActive = uiState.activeModeId == mode.id,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEvent(SmartModeEditorEvent.StartEditMode(mode.id))
                        },
                    )
                }
            }
        }

        // Sticky Hub Footer: Dismiss + Primary "New Custom Mode"
        if (uiState.canCreateMore) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onEvent(SmartModeEditorEvent.Dismiss)
                    },
                    shape = Radius400,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.surfaceContainer,
                        contentColor = scheme.onSurface,
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 0.dp,
                        pressedElevation = 0.dp,
                        focusedElevation = 0.dp,
                        hoveredElevation = 0.dp,
                    ),
                    modifier = Modifier
                        .weight(0.36f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = SpacingTokens.ControlHeight),
                ) {
                    Text(
                        text = stringResource(R.string.action_dismiss),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DsButton(
                    text = stringResource(R.string.smart_mode_create_title),
                    onClick = { onEvent(SmartModeEditorEvent.StartCreateMode) },
                    icon = {
                        Text(
                            text = "+",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onPrimary,
                        )
                    },
                    modifier = Modifier.weight(0.64f),
                )
            }
        } else {
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onEvent(SmartModeEditorEvent.Dismiss)
                },
                shape = Radius400,
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.surfaceContainer,
                    contentColor = scheme.onSurface,
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                    hoveredElevation = 0.dp,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .heightIn(min = SpacingTokens.ControlHeight),
            ) {
                Text(
                    text = stringResource(R.string.action_dismiss),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ModeHubCard(
    mode: SmartModeProfile,
    selectedAppsCount: Int,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val summary = buildModeSummaryText(mode = mode, selectedAppsCount = selectedAppsCount)
    val autoBadge = when {
        mode.scheduleEnabled -> "${SmartScenarioEngine.formatMinuteOfDay(mode.scheduleStartMinute)}–${SmartScenarioEngine.formatMinuteOfDay(mode.scheduleEndMinute)}"
        mode.networkTrigger == SmartModeNetworkTrigger.CELLULAR -> stringResource(R.string.rule_scope_cellular)
        mode.networkTrigger == SmartModeNetworkTrigger.WIFI -> stringResource(R.string.smart_mode_trigger_wifi)
        else -> null
    }

    Surface(
        onClick = onClick,
        shape = Radius400,
        color = scheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = if (isActive) scheme.primary else scheme.primaryContainer,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(mode.icon.toDrawableRes()),
                        contentDescription = null,
                        tint = if (isActive) scheme.onPrimary else scheme.accentForeground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = smartModeDisplayName(mode),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isActive) {
                        StatusPillBadge(
                            label = stringResource(R.string.smart_mode_badge_active),
                            backgroundColor = scheme.primaryContainer,
                            textColor = scheme.accentForeground,
                        )
                    } else if (!mode.isCustomMode && mode.isCustomized) {
                        StatusPillBadge(
                            label = stringResource(R.string.smart_mode_badge_custom),
                            backgroundColor = scheme.surface,
                            textColor = scheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (autoBadge != null) {
                        StatusPillBadge(
                            label = autoBadge,
                            backgroundColor = scheme.surface,
                            textColor = scheme.accentForeground,
                        )
                    }
                }
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun StatusPillBadge(
    label: String,
    backgroundColor: Color,
    textColor: Color,
) {
    Surface(
        shape = Radius200,
        color = backgroundColor,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun buildModeSummaryText(
    mode: SmartModeProfile,
    selectedAppsCount: Int,
): String {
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
    val base = stringResource(R.string.smart_mode_summary_speed_fmt, speedLabel, scopeLabel)
    val appsText = stringResource(R.string.settings_scenario_selected_count_fmt, selectedAppsCount)
    return "$base · $appsText"
}

@Composable
private fun SmartModeFocusedEditorContent(
    draft: SmartModeProfile,
    uiState: SmartModeEditorUiState,
    loadAppIcon: suspend (String) -> ImageBitmap?,
    onEvent: (SmartModeEditorEvent) -> Unit,
    onOpenStartTimePicker: () -> Unit,
    onOpenEndTimePicker: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val summary = buildModeSummaryText(mode = draft, selectedAppsCount = uiState.selectedAppsCount)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Clean Contextual Header (Back + Icon/Title/Summary + Single Relevant Action)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!uiState.openedDirectlyToEditor) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onEvent(SmartModeEditorEvent.CancelEditor)
                    },
                    enabled = !uiState.isSaving,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = stringResource(R.string.smart_mode_back_to_modes),
                        tint = scheme.onSurface,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = 180f },
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = scheme.primaryContainer,
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(draft.icon.toDrawableRes()),
                        contentDescription = null,
                        tint = scheme.accentForeground,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = if (uiState.isCreatingNew) {
                        stringResource(R.string.smart_mode_create_title)
                    } else {
                        smartModeDisplayName(draft)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Single contextual trailing action
            val builtIn = draft.builtInScenario
            when {
                !uiState.isCreatingNew && draft.isCustomMode -> {
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEvent(SmartModeEditorEvent.RequestDeleteCustomMode(draft.id))
                        },
                        enabled = !uiState.isSaving,
                        shape = CircleShape,
                        color = scheme.errorContainer,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(
                            text = stringResource(R.string.smart_mode_delete_action),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (scheme.isDarkSurface) scheme.onErrorContainer else scheme.error,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }

                !uiState.isCreatingNew && builtIn != null && draft.isCustomized -> {
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEvent(SmartModeEditorEvent.ResetBuiltInMode(builtIn))
                        },
                        enabled = !uiState.isSaving,
                        shape = CircleShape,
                        color = scheme.surfaceContainer,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_scenario_reset_auto),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.accentForeground,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }

                uiState.isCreatingNew || uiState.openedDirectlyToEditor -> {
                    IconButton(
                        onClick = { onEvent(SmartModeEditorEvent.CancelEditor) },
                        enabled = !uiState.isSaving,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.action_cancel),
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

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

        // Generous Focused Tab Content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 300.dp, max = 440.dp),
        ) {
            when (uiState.activeTab) {
                SmartModeEditorTab.SPEED_RULES -> SpeedRulesTab(
                    mode = draft,
                    isCreatingNew = uiState.isCreatingNew,
                    onEvent = onEvent,
                )

                SmartModeEditorTab.APPS -> AppsTab(
                    mode = draft,
                    uiState = uiState,
                    loadAppIcon = loadAppIcon,
                    onEvent = onEvent,
                )

                SmartModeEditorTab.AUTOMATION -> AutomationTab(
                    mode = draft,
                    onEvent = onEvent,
                    onOpenStartTimePicker = onOpenStartTimePicker,
                    onOpenEndTimePicker = onOpenEndTimePicker,
                )
            }
        }

        // Sticky Footer: Explicit Cancel + Primary Create/Save
        val primaryLabel = if (uiState.isCreatingNew) {
            stringResource(R.string.smart_mode_create_action)
        } else {
            stringResource(R.string.action_save)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onEvent(SmartModeEditorEvent.CancelEditor)
                },
                enabled = !uiState.isSaving,
                shape = Radius400,
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.surfaceContainer,
                    contentColor = scheme.onSurface,
                    disabledContainerColor = scheme.surfaceContainer.copy(alpha = 0.55f),
                    disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                    hoveredElevation = 0.dp,
                ),
                modifier = Modifier
                    .weight(0.40f)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = SpacingTokens.ControlHeight),
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DsButton(
                text = primaryLabel,
                onClick = { onEvent(SmartModeEditorEvent.SaveCurrentMode) },
                enabled = uiState.canSaveCurrent,
                modifier = Modifier.weight(0.60f),
            )
        }
    }
}

@Composable
private fun SpeedRulesTab(
    mode: SmartModeProfile,
    isCreatingNew: Boolean,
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
            // Cohesive Identity Card (Name + Required Hint + Icon Picker)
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
                    TextField(
                        value = mode.customName,
                        onValueChange = { onEvent(SmartModeEditorEvent.UpdateCustomName(it)) },
                        placeholder = { Text(stringResource(R.string.smart_mode_name_hint)) },
                        singleLine = true,
                        shape = Radius400,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = scheme.surface,
                            unfocusedContainerColor = scheme.surface,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isCreatingNew && mode.customName.trim().isEmpty()) {
                        Text(
                            text = stringResource(R.string.smart_mode_name_required_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.accentForeground,
                        )
                    }
                    IconPickerRow(
                        selectedIcon = mode.icon,
                        onSelectIcon = { onEvent(SmartModeEditorEvent.UpdateIcon(it)) },
                        unselectedContainerColor = scheme.surface,
                    )
                }
            }
        }

        // Global Speed Stepper Card
        Surface(
            shape = Radius400,
            color = scheme.surfaceContainer,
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

        // Network Scope Card
        Surface(
            shape = Radius400,
            color = scheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.smart_mode_network_scope),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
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
        }

        // Video Data Saver Toggle Card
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
                Box(modifier = Modifier.fillMaxWidth().height(200.dp)) {
                    ShimmerListPlaceholder(itemCount = 4)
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
                        .heightIn(max = 280.dp),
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
    unselectedContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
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
                color = if (isSelected) scheme.primary else unselectedContainerColor,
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
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onRemove,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(
                        text = stringResource(R.string.smart_mode_remove_app),
                        color = scheme.error,
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
    )
}
