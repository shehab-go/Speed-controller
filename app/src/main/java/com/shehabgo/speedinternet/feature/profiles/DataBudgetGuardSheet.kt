package com.shehabgo.speedinternet.feature.profiles

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.data.WeeklyAppUsage
import com.shehabgo.speedinternet.core.model.AppInfo
import com.shehabgo.speedinternet.core.model.BudgetCycle
import com.shehabgo.speedinternet.core.model.BudgetExceededAction
import com.shehabgo.speedinternet.core.model.BudgetWarningAction
import com.shehabgo.speedinternet.core.model.NetworkBudgetConfig
import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.network.DataBudgetStage
import com.shehabgo.speedinternet.core.network.DataBudgetStatus
import com.shehabgo.speedinternet.ui.components.DsButton
import com.shehabgo.speedinternet.ui.components.DsSegmentedPillRow
import com.shehabgo.speedinternet.ui.theme.Radius200
import com.shehabgo.speedinternet.ui.theme.Radius300
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.Radius600
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.isDarkSurface
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataBudgetGuardSheet(
    target: ProfileTargetNetwork,
    initialConfig: NetworkBudgetConfig,
    status: DataBudgetStatus,
    cycleTopApps: List<WeeklyAppUsage>,
    installedApps: List<AppInfo>,
    loadAppIcon: suspend (String) -> ImageBitmap?,
    onSave: (NetworkBudgetConfig) -> Unit,
    onResetCounter: () -> Unit,
    onAddBonus100Mb: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var cycle by remember(target, initialConfig) { mutableStateOf(initialConfig.cycle) }
    var resetDayOfMonth by remember(target, initialConfig) { mutableIntStateOf(initialConfig.resetDayOfMonth) }
    var useGbUnit by remember(target, initialConfig) { mutableStateOf(initialConfig.budgetMb >= 1024 && initialConfig.budgetMb % 1024 == 0) }
    var budgetInput by remember(target, initialConfig) {
        mutableStateOf(
            when {
                initialConfig.budgetMb <= 0 -> ""
                initialConfig.budgetMb >= 1024 && initialConfig.budgetMb % 1024 == 0 -> (initialConfig.budgetMb / 1024).toString()
                else -> initialConfig.budgetMb.toString()
            },
        )
    }
    var offsetInputMb by remember(target, initialConfig) {
        mutableStateOf(
            if (initialConfig.priorUsedOffsetBytes > 0L) {
                (initialConfig.priorUsedOffsetBytes / (1024L * 1024L)).toString()
            } else {
                ""
            },
        )
    }
    var warnPct by remember(target, initialConfig) { mutableIntStateOf(initialConfig.warningThresholdPercent) }
    var warnAction by remember(target, initialConfig) { mutableStateOf(initialConfig.warningAction) }
    var exceededAction by remember(target, initialConfig) { mutableStateOf(initialConfig.exceededAction) }
    var overrideUnlimited by remember(target, initialConfig) { mutableStateOf(initialConfig.overrideUnlimitedAppsOnExceeded) }
    var exemptPackages by remember(target, initialConfig) { mutableStateOf(initialConfig.exemptPackages) }
    var showExemptPicker by remember { mutableStateOf(false) }
    var exemptSearch by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = scheme.primaryContainer,
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(
                                if (target == ProfileTargetNetwork.WIFI) R.drawable.ic_wifi else R.drawable.ic_cellular,
                            ),
                            contentDescription = null,
                            tint = scheme.accentForeground,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(
                        if (target == ProfileTargetNetwork.WIFI) {
                            R.string.budget_sheet_title_wifi
                        } else {
                            R.string.budget_sheet_title_cellular
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
                    )
                }
            }

            // Scrollable body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Live Status & Quick Actions Card
                if (status.budgetBytes > 0L) {
                    val barColor = when (status.stage) {
                        DataBudgetStage.EXCEEDED_100 -> scheme.error
                        DataBudgetStage.WARNING_80 -> scheme.primary
                        else -> scheme.tertiary
                    }
                    val progress = (status.percentUsed / 100f).coerceIn(0f, 1f)
                    Surface(
                        shape = Radius400,
                        color = scheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.budget_remaining_fmt,
                                        SpeedFormatter.formatBytes(status.remainingBytes),
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    text = "${status.percentUsed}%",
                                    style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Ltr),
                                    fontWeight = FontWeight.Bold,
                                    color = barColor,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                color = barColor,
                                trackColor = scheme.surface,
                            )
                            val safeDaily = status.dailySafeAllowanceBytes
                            if (safeDaily != null) {
                                Text(
                                    text = stringResource(
                                        if (status.isOverDailyPace) R.string.budget_pace_over_fmt else R.string.budget_pace_safe_fmt,
                                        SpeedFormatter.formatBytes(safeDaily),
                                        status.daysRemainingInCycle,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (status.isOverDailyPace) scheme.error else scheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    onClick = onResetCounter,
                                    shape = Radius300,
                                    color = scheme.surface,
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                        Text(
                                            text = stringResource(R.string.budget_reset_counter),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.onSurface,
                                        )
                                    }
                                }
                                Surface(
                                    onClick = onAddBonus100Mb,
                                    shape = Radius300,
                                    color = scheme.primaryContainer,
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                        Text(
                                            text = stringResource(R.string.budget_extend_100mb),
                                            style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.accentForeground,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Cycle Selector
                SectionLabel(stringResource(R.string.budget_cycle_label))
                DsSegmentedPillRow(
                    items = listOf(
                        BudgetCycle.DAILY to stringResource(R.string.budget_cycle_daily),
                        BudgetCycle.WEEKLY to stringResource(R.string.budget_cycle_weekly),
                        BudgetCycle.MONTHLY to stringResource(R.string.budget_cycle_monthly),
                    ),
                    selectedItem = cycle,
                    onSelect = { cycle = it },
                )

                if (cycle == BudgetCycle.MONTHLY) {
                    Surface(
                        shape = Radius400,
                        color = scheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.budget_reset_day_fmt, resetDayOfMonth),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SmallRoundBtn("-") { resetDayOfMonth = (resetDayOfMonth - 1).coerceIn(1, 28) }
                                SmallRoundBtn("+") { resetDayOfMonth = (resetDayOfMonth + 1).coerceIn(1, 28) }
                            }
                        }
                    }
                }

                // Custom Size Input
                SectionLabel(stringResource(R.string.budget_custom_size_label))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextField(
                        value = budgetInput,
                        onValueChange = { raw ->
                            budgetInput = raw.filter { it.isDigit() || it == '.' }.take(7)
                        },
                        placeholder = { Text(stringResource(R.string.budget_custom_size_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = Radius400,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = scheme.surfaceContainer,
                            unfocusedContainerColor = scheme.surfaceContainer,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    UnitTogglePill("MB", !useGbUnit) {
                        if (useGbUnit) {
                            val v = budgetInput.toDoubleOrNull()
                            if (v != null && v > 0) budgetInput = (v * 1024.0).roundToInt().toString()
                            useGbUnit = false
                        }
                    }
                    UnitTogglePill("GB", useGbUnit) {
                        if (!useGbUnit) {
                            val v = budgetInput.toDoubleOrNull()
                            if (v != null && v > 0) {
                                val gb = v / 1024.0
                                budgetInput = if (gb % 1.0 == 0.0) gb.roundToInt().toString() else String.format(Locale.US, "%.1f", gb)
                            }
                            useGbUnit = true
                        }
                    }
                }

                // Prior Used Offset (MB)
                TextField(
                    value = offsetInputMb,
                    onValueChange = { offsetInputMb = it.filter { ch -> ch.isDigit() }.take(7) },
                    label = { Text(stringResource(R.string.budget_offset_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = Radius400,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = scheme.surfaceContainer,
                        unfocusedContainerColor = scheme.surfaceContainer,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Warning Threshold & Action
                SectionLabel(stringResource(R.string.budget_warning_rule_label))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (pct in NetworkBudgetConfig.WARNING_THRESHOLD_OPTIONS) {
                        val label = if (pct == 0) stringResource(R.string.budget_off) else "$pct%"
                        OptionPill(
                            label = label,
                            selected = warnPct == pct,
                            onClick = { warnPct = pct },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (warnPct > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OptionPill(
                            label = stringResource(R.string.budget_action_alert_only),
                            selected = warnAction == BudgetWarningAction.ALERT_ONLY,
                            onClick = { warnAction = BudgetWarningAction.ALERT_ONLY },
                            modifier = Modifier.weight(1f),
                        )
                        OptionPill(
                            label = "2 Mbps",
                            selected = warnAction == BudgetWarningAction.THROTTLE_2M,
                            onClick = { warnAction = BudgetWarningAction.THROTTLE_2M },
                            modifier = Modifier.weight(1f),
                        )
                        OptionPill(
                            label = "1 Mbps",
                            selected = warnAction == BudgetWarningAction.THROTTLE_1M,
                            onClick = { warnAction = BudgetWarningAction.THROTTLE_1M },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Exceeded Action (100%)
                SectionLabel(stringResource(R.string.budget_exceeded_rule_label))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OptionPill(
                        label = stringResource(R.string.budget_action_alert_only),
                        selected = exceededAction == BudgetExceededAction.ALERT_ONLY,
                        onClick = { exceededAction = BudgetExceededAction.ALERT_ONLY },
                        modifier = Modifier.weight(1f),
                    )
                    OptionPill(
                        label = "300 Kbps",
                        selected = exceededAction == BudgetExceededAction.THROTTLE_300K,
                        onClick = { exceededAction = BudgetExceededAction.THROTTLE_300K },
                        modifier = Modifier.weight(1f),
                    )
                    OptionPill(
                        label = stringResource(R.string.budget_action_block),
                        selected = exceededAction == BudgetExceededAction.BLOCK_INTERNET,
                        onClick = { exceededAction = BudgetExceededAction.BLOCK_INTERNET },
                        isDestructive = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Override unlimited apps toggle
                if (exceededAction != BudgetExceededAction.ALERT_ONLY) {
                    Surface(
                        onClick = { overrideUnlimited = !overrideUnlimited },
                        shape = Radius400,
                        color = scheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                role = Role.Switch
                                toggleableState = ToggleableState(overrideUnlimited)
                            },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.budget_override_unlimited_label),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = overrideUnlimited,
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

                    // Emergency Exempt Apps
                    Surface(
                        onClick = { showExemptPicker = !showExemptPicker },
                        shape = Radius400,
                        color = scheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.budget_exempt_apps_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.budget_exempt_apps_desc_fmt, exemptPackages.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                painter = painterResource(
                                    if (showExemptPicker) R.drawable.ic_chevron_up else R.drawable.ic_chevron_right,
                                ),
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    AnimatedVisibility(visible = showExemptPicker) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextField(
                                value = exemptSearch,
                                onValueChange = { exemptSearch = it },
                                placeholder = { Text(stringResource(R.string.apps_search_hint)) },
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
                            val q = exemptSearch.trim().lowercase()
                            val filtered = remember(installedApps, q, exemptPackages) {
                                installedApps
                                    .filter { q.isEmpty() || it.displayName.lowercase().contains(q) }
                                    .sortedWith(
                                        compareByDescending<AppInfo> { it.packageName in exemptPackages }
                                            .thenBy { it.displayName.lowercase() },
                                    )
                            }
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                items(items = filtered, key = { it.packageName }) { app ->
                                    val isExempt = app.packageName in exemptPackages
                                    var icon by remember(app.packageName) { mutableStateOf<ImageBitmap?>(null) }
                                    LaunchedEffect(app.packageName) { icon = loadAppIcon(app.packageName) }
                                    Surface(
                                        shape = Radius300,
                                        color = if (isExempt) scheme.primaryContainer else scheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(Radius300)
                                            .clickable {
                                                val next = exemptPackages.toMutableSet()
                                                if (!next.add(app.packageName)) next.remove(app.packageName)
                                                exemptPackages = next
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            if (icon != null) {
                                                Image(
                                                    bitmap = icon!!,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(26.dp).clip(CircleShape),
                                                )
                                            }
                                            Text(
                                                text = app.displayName,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = if (isExempt) FontWeight.Bold else FontWeight.Normal,
                                                color = scheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (isExempt) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_check),
                                                    contentDescription = null,
                                                    tint = scheme.accentForeground,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Top 3 Cycle Consumers
                if (cycleTopApps.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.budget_top_apps_title))
                    Surface(
                        shape = Radius400,
                        color = scheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (item in cycleTopApps.take(3)) {
                                val appLabel = remember(item.packageName, installedApps) {
                                    installedApps.firstOrNull { it.packageName == item.packageName }?.displayName
                                        ?: item.packageName.substringAfterLast('.')
                                }
                                var icon by remember(item.packageName) { mutableStateOf<ImageBitmap?>(null) }
                                LaunchedEffect(item.packageName) { icon = loadAppIcon(item.packageName) }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (icon != null) {
                                        Image(
                                            bitmap = icon!!,
                                            contentDescription = null,
                                            modifier = Modifier.size(26.dp).clip(CircleShape),
                                        )
                                    }
                                    Text(
                                        text = appLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = SpeedFormatter.formatBytes(item.totalBytes),
                                        style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.accentForeground,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Save CTA
            DsButton(
                text = stringResource(R.string.action_save),
                onClick = {
                    val rawSize = budgetInput.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
                    val computedMb = if (useGbUnit) (rawSize * 1024.0).roundToInt() else rawSize.roundToInt()
                    val clampedMb = computedMb.coerceIn(0, NetworkBudgetConfig.MAX_BUDGET_MB)
                    val offsetMb = offsetInputMb.trim().toLongOrNull() ?: 0L
                    onSave(
                        initialConfig.copy(
                            budgetMb = clampedMb,
                            cycle = cycle,
                            resetDayOfMonth = resetDayOfMonth,
                            warningThresholdPercent = warnPct,
                            warningAction = warnAction,
                            exceededAction = exceededAction,
                            overrideUnlimitedAppsOnExceeded = overrideUnlimited,
                            exemptPackages = exemptPackages,
                            priorUsedOffsetBytes = (offsetMb * 1024L * 1024L).coerceAtLeast(0L),
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun OptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDestructive: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val bg = when {
        selected && isDestructive -> scheme.error
        selected -> scheme.primary
        else -> scheme.surfaceContainer
    }
    val fg = when {
        selected && isDestructive -> scheme.onError
        selected -> scheme.onPrimary
        isDestructive -> if (scheme.isDarkSurface) scheme.onErrorContainer else scheme.error
        else -> scheme.onSurface
    }
    Surface(
        onClick = onClick,
        shape = Radius300,
        color = bg,
        modifier = modifier.minimumInteractiveComponentSize(),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun UnitTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = Radius300,
        color = if (selected) scheme.primary else scheme.surfaceContainer,
        modifier = Modifier.minimumInteractiveComponentSize(),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SmallRoundBtn(label: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = scheme.surface,
        modifier = Modifier.size(36.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
        }
    }
}
