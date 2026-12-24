package com.shehabgo.speedinternet.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.model.SmartModeProfile
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.network.SmartScenario
import com.shehabgo.speedinternet.ui.theme.MotionTokens
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.cardShadowColor
import com.shehabgo.speedinternet.ui.theme.isDarkSurface
import com.shehabgo.speedinternet.ui.theme.tactilePressScale
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

const val STEPPER_MBPS_BLOCKED = -1f
const val STEPPER_MBPS_UNLIMITED = 0f

@Immutable
data class StepperSpeedTier(
    val dlMbps: Float,
    val ulMbps: Float,
    val titleRes: Int,
    val descRes: Int,
)

/**
 * Multi-scale capped speed progression (26 tiers):
 * - 300 Kbps .. 900 Kbps (step 100 Kbps)
 * - 1 Mbps .. 10 Mbps (step 1 Mbps)
 * - 20 Mbps .. 100 Mbps (step 10 Mbps)
 */
val DefaultCappedStepperTiers: List<StepperSpeedTier> = buildList {
    for (kbps in 300..900 step 100) {
        val dl = kbps / 1000f
        val descRes = if (kbps <= 600) R.string.speed_tier_300k_desc else R.string.speed_tier_1mbps_desc
        add(StepperSpeedTier(dl, dl * 0.5f, R.string.speed_tier_300k_title, descRes))
    }
    for (mbps in 1..10) {
        val dl = mbps.toFloat()
        val descRes = when {
            mbps <= 1 -> R.string.speed_tier_1mbps_desc
            mbps <= 3 -> R.string.speed_tier_2mbps_desc
            mbps <= 6 -> R.string.speed_tier_4mbps_desc
            else -> R.string.speed_tier_8mbps_desc
        }
        add(StepperSpeedTier(dl, dl * 0.5f, R.string.speed_tier_4mbps_title, descRes))
    }
    for (mbps in 20..100 step 10) {
        val dl = mbps.toFloat()
        val descRes = if (mbps <= 40) R.string.speed_tier_15mbps_desc else R.string.speed_tier_25mbps_desc
        add(StepperSpeedTier(dl, dl * 0.5f, R.string.speed_tier_25mbps_title, descRes))
    }
}

/**
 * Unified full multi-scale speed progression (28 tiers):
 * - 0 (Blocked / Internet Cut) at start
 * - 300 Kbps .. 100 Mbps progressive middle
 * - ∞ (Unlimited) at top end
 */
val DefaultStepperTiers: List<StepperSpeedTier> = buildList {
    add(
        StepperSpeedTier(
            dlMbps = STEPPER_MBPS_BLOCKED,
            ulMbps = STEPPER_MBPS_BLOCKED,
            titleRes = R.string.speed_tier_blocked_title,
            descRes = R.string.speed_tier_blocked_desc,
        ),
    )
    addAll(DefaultCappedStepperTiers)
    add(
        StepperSpeedTier(
            dlMbps = STEPPER_MBPS_UNLIMITED,
            ulMbps = STEPPER_MBPS_UNLIMITED,
            titleRes = R.string.speed_tier_unlimited_title,
            descRes = R.string.speed_tier_unlimited_desc,
        ),
    )
}

/**
 * Converts persisted bytes/sec into a stepper float sentinel:
 * - [SpeedUnit.BLOCKED] (1L) -> [STEPPER_MBPS_BLOCKED] (-1f)
 * - [SpeedUnit.UNLIMITED] (0L) -> [STEPPER_MBPS_UNLIMITED] (0f)
 * - Positive rate -> decimal Mbps
 */
fun bytesPerSecToStepperMbps(bytesPerSec: Long): Float = when {
    bytesPerSec == SpeedUnit.BLOCKED -> STEPPER_MBPS_BLOCKED
    bytesPerSec <= 0L -> STEPPER_MBPS_UNLIMITED
    else -> bytesPerSec / 125_000f
}

/**
 * Converts a stepper Mbps value into exact bytes/sec:
 * - < 0f ([STEPPER_MBPS_BLOCKED]) -> [SpeedUnit.BLOCKED] (1L)
 * - == 0f ([STEPPER_MBPS_UNLIMITED]) -> [SpeedUnit.UNLIMITED] (0L)
 * - > 0f -> exact rounded bytes/sec (avoids IEEE-754 float truncation like 699 Kbps)
 */
fun mbpsToBytesPerSec(mbps: Float): Long {
    if (mbps < 0f) return SpeedUnit.BLOCKED
    if (mbps == 0f) return SpeedUnit.UNLIMITED
    return (mbps.toDouble() * 125_000.0).roundToLong().coerceAtLeast(SpeedUnit.MIN_LIMIT_BYTES_PER_SEC)
}

/**
 * Finds the nearest tier index in [tiers] for [currentDlMbps].
 */
fun nearestStepperTierIndex(
    currentDlMbps: Float,
    tiers: List<StepperSpeedTier> = DefaultStepperTiers,
): Int {
    if (tiers.isEmpty()) return 0
    if (currentDlMbps < 0f) {
        return tiers.indexOfFirst { it.dlMbps < 0f }.takeIf { it >= 0 } ?: 0
    }
    if (currentDlMbps == 0f) {
        return tiers.indexOfFirst { it.dlMbps == 0f }.takeIf { it >= 0 } ?: tiers.lastIndex
    }
    val cappedIndices = tiers.indices.filter { tiers[it].dlMbps > 0f }
    return cappedIndices.minByOrNull { idx -> abs(tiers[idx].dlMbps - currentDlMbps) } ?: 0
}

/**
 * Formats a stepper Mbps value into (numberPart, unitPart) suitable for tabular display readouts.
 */
fun formatStepperSpeedParts(
    dlMbps: Float,
    openLabel: String,
    blockedLabel: String = "0",
): Pair<String, String> = when {
    dlMbps < 0f -> "0" to blockedLabel
    dlMbps == 0f -> "∞" to openLabel
    dlMbps < 0.95f -> (dlMbps * 1000f).roundToInt().toString() to "Kbps"
    abs(dlMbps - dlMbps.roundToInt().toFloat()) < 0.05f -> dlMbps.roundToInt().toString() to "Mbps"
    else -> String.format(Locale.US, "%.1f", dlMbps) to "Mbps"
}

/**
 * Formats a stepper Mbps value into a compact single-line label (e.g. "0 · Cut", "300 Kbps", "4 Mbps", "∞ Open").
 */
fun formatStepperSpeedLabel(
    dlMbps: Float,
    openLabel: String,
    blockedLabel: String = "0",
): String {
    val (num, unit) = formatStepperSpeedParts(dlMbps, openLabel, blockedLabel)
    return if (dlMbps < 0f) "$num · $unit" else "$num $unit"
}

/**
 * Reusable interactive multi-scale speed stepper + draggable slider (`300K · 1M · 10M · 100M [· ∞]`).
 *
 * Used consistently across Dashboard, Network Profiles (Wi-Fi / Mobile), Per-App Speed Picker,
 * and Category Batch Controls so users have the exact same progressive control everywhere.
 *
 * Dragging updates the readout locally at 60fps with tactile ticks and commits only once on release,
 * preventing DataStore write or snackbar spam.
 */
@Composable
fun SpeedTierStepperControls(
    currentDlMbps: Float,
    onSpeedChange: (dlMbps: Float, ulMbps: Float) -> Unit,
    modifier: Modifier = Modifier,
    tiers: List<StepperSpeedTier> = DefaultStepperTiers,
    enabled: Boolean = true,
    compact: Boolean = false,
    showDescription: Boolean = true,
    onDraggingSpeedPreview: ((dlMbps: Float, ulMbps: Float) -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    val settledIndex = remember(currentDlMbps, tiers) {
        nearestStepperTierIndex(currentDlMbps, tiers)
    }
    var draggingIndex by remember(tiers) { mutableStateOf<Int?>(null) }

    val displayIndex = (draggingIndex ?: settledIndex).coerceIn(0, tiers.lastIndex)
    val activeTier = tiers[displayIndex]

    // Preserve exact custom value readout (e.g. 1.5 Mbps or 350 Kbps) when idle and not matching a standard tier.
    val displayedDlMbps = if (draggingIndex != null) {
        activeTier.dlMbps
    } else if (currentDlMbps > 0f && activeTier.dlMbps > 0f && abs(activeTier.dlMbps - currentDlMbps) > 0.05f) {
        currentDlMbps
    } else {
        activeTier.dlMbps
    }

    val canDecrement = enabled && displayIndex > 0
    val canIncrement = enabled && displayIndex < tiers.lastIndex
    val decreaseCd = stringResource(R.string.cd_decrease_speed_limit)
    val increaseCd = stringResource(R.string.cd_increase_speed_limit)
    val sliderCd = stringResource(R.string.cd_speed_scale_slider)
    val openLabel = stringResource(R.string.stepper_open)
    val blockedLabel = stringResource(R.string.stepper_blocked)
    val isBlocked = displayedDlMbps < 0f
    val blockedInk = if (scheme.isDarkSurface) scheme.onErrorContainer else scheme.error
    val sliderAccent by animateColorAsState(
        targetValue = if (isBlocked) scheme.error else scheme.primary,
        animationSpec = tween(180),
        label = "sliderAccent",
    )
    val trackAccent by animateColorAsState(
        targetValue = if (isBlocked) blockedInk else scheme.accentForeground,
        animationSpec = tween(180),
        label = "trackAccent",
    )
    val readoutNumberColor by animateColorAsState(
        targetValue = if (isBlocked) blockedInk else scheme.onSurface,
        animationSpec = tween(180),
        label = "readoutNumberColor",
    )
    val readoutUnitColor by animateColorAsState(
        targetValue = if (isBlocked) blockedInk else scheme.accentForeground,
        animationSpec = tween(180),
        label = "readoutUnitColor",
    )

    val hasBlockedTier = remember(tiers) { tiers.any { it.dlMbps < 0f } }
    val hasUnlimitedTier = remember(tiers) { tiers.any { it.dlMbps == 0f } }
    val milestones = remember(hasBlockedTier, hasUnlimitedTier) {
        buildList {
            if (hasBlockedTier) add("0")
            add("300K")
            add("1M")
            add("10M")
            add("100M")
            if (hasUnlimitedTier) add("∞")
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else SpacingTokens.Spacing200),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            StepperCircleActionButton(
                symbol = "−",
                contentDescription = decreaseCd,
                enabled = canDecrement,
                isPrimary = false,
                onClick = {
                    val newTier = tiers[displayIndex - 1]
                    haptics.performHapticFeedback(
                        if (newTier.dlMbps < 0f) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
                    )
                    onSpeedChange(newTier.dlMbps, newTier.ulMbps)
                },
            )

            StepperSpeedReadout(
                displayedDlMbps = displayedDlMbps,
                descRes = activeTier.descRes,
                openLabel = openLabel,
                blockedLabel = blockedLabel,
                compact = compact,
                showDescription = showDescription,
                isBlocked = isBlocked,
                readoutNumberColor = readoutNumberColor,
                readoutUnitColor = readoutUnitColor,
                blockedInk = blockedInk,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
            )

            StepperCircleActionButton(
                symbol = "+",
                contentDescription = increaseCd,
                enabled = canIncrement,
                isPrimary = true,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val newTier = tiers[displayIndex + 1]
                    onSpeedChange(newTier.dlMbps, newTier.ulMbps)
                },
            )
        }

        StepperMilestoneSlider(
            displayIndex = displayIndex,
            tierCount = tiers.size,
            enabled = enabled,
            sliderCd = sliderCd,
            sliderAccent = sliderAccent,
            trackAccent = trackAccent,
            isBlocked = isBlocked,
            blockedInk = blockedInk,
            milestones = milestones,
            onValueChange = { raw ->
                val snapped = raw.roundToInt().coerceIn(0, tiers.lastIndex)
                val previous = draggingIndex ?: settledIndex
                val previewTier = tiers[snapped]
                if (snapped != previous) {
                    haptics.performHapticFeedback(
                        if (previewTier.dlMbps < 0f) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
                    )
                }
                draggingIndex = snapped
                onDraggingSpeedPreview?.invoke(previewTier.dlMbps, previewTier.ulMbps)
            },
            onValueChangeFinished = {
                val committed = draggingIndex
                draggingIndex = null
                if (committed != null) {
                    val tier = tiers[committed.coerceIn(0, tiers.lastIndex)]
                    onSpeedChange(tier.dlMbps, tier.ulMbps)
                }
            },
        )
    }
}

@Composable
private fun StepperCircleActionButton(
    symbol: String,
    contentDescription: String,
    enabled: Boolean,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val backgroundColor by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.surfaceContainer.copy(alpha = 0.45f)
            isPrimary -> scheme.primary
            else -> scheme.surfaceContainer
        },
        label = if (isPrimary) "plusBg" else "minusBg",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.35f)
            isPrimary -> scheme.onPrimary
            else -> scheme.onSurface
        },
        label = if (isPrimary) "plusColor" else "minusColor",
    )
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = { if (enabled) onClick() },
        interactionSource = interactionSource,
        enabled = enabled,
        shape = CircleShape,
        color = backgroundColor,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .tactilePressScale(interactionSource, pressedScale = 0.90f, enabled = enabled)
            .size(48.dp)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = symbol,
                style = MaterialTheme.typography.titleLarge,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun StepperSpeedReadout(
    displayedDlMbps: Float,
    descRes: Int,
    openLabel: String,
    blockedLabel: String,
    compact: Boolean,
    showDescription: Boolean,
    isBlocked: Boolean,
    readoutNumberColor: Color,
    readoutUnitColor: Color,
    blockedInk: Color,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AnimatedContent(
            targetState = displayedDlMbps,
            transitionSpec = {
                fun orderKey(v: Float): Float = when {
                    v < 0f -> -1f
                    v == 0f -> Float.MAX_VALUE
                    else -> v
                }
                if (orderKey(targetState) > orderKey(initialState)) {
                    (slideInVertically { height -> height / 3 } + fadeIn(tween(140))) togetherWith
                        (slideOutVertically { height -> -height / 3 } + fadeOut(tween(100)))
                } else {
                    (slideInVertically { height -> -height / 3 } + fadeIn(tween(140))) togetherWith
                        (slideOutVertically { height -> height / 3 } + fadeOut(tween(100)))
                }
            },
            label = "stepperDigit",
        ) { targetDlMbps ->
            val (numberText, unitText) = formatStepperSpeedParts(targetDlMbps, openLabel, blockedLabel)
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = numberText,
                    style = (
                        if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium
                        ).copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = readoutNumberColor,
                    maxLines = 1,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = unitText,
                    style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = readoutUnitColor,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = if (compact) 3.dp else 4.dp),
                )
            }
        }

        if (showDescription) {
            Text(
                text = stringResource(descRes),
                style = MaterialTheme.typography.bodySmall,
                color = if (isBlocked) blockedInk else scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StepperMilestoneSlider(
    displayIndex: Int,
    tierCount: Int,
    enabled: Boolean,
    sliderCd: String,
    sliderAccent: Color,
    trackAccent: Color,
    isBlocked: Boolean,
    blockedInk: Color,
    milestones: List<String>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val maxIndex = (tierCount - 1).coerceAtLeast(0)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Slider(
            value = displayIndex.toFloat(),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0f..maxIndex.toFloat(),
            steps = (tierCount - 2).coerceAtLeast(0),
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = sliderAccent,
                activeTrackColor = trackAccent,
                inactiveTrackColor = scheme.surfaceContainer,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
                disabledThumbColor = scheme.onSurfaceVariant.copy(alpha = 0.35f),
                disabledActiveTrackColor = scheme.onSurfaceVariant.copy(alpha = 0.25f),
                disabledInactiveTrackColor = scheme.surfaceContainer.copy(alpha = 0.45f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = sliderCd },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            milestones.forEach { milestone ->
                val highlightZero = isBlocked && milestone == "0"
                Text(
                    text = milestone,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = if (highlightZero) FontWeight.Bold else FontWeight.Normal,
                    color = if (highlightZero) blockedInk else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun resolveSmartModeDisplayName(
    activeModeId: String?,
    activeScenario: SmartScenario?,
    customModeName: String? = null,
    modes: List<SmartModeProfile> = emptyList(),
): String? {
    if (activeModeId == null && activeScenario == null) return null
    val resolvedScenario = activeScenario ?: SmartScenario.entries.firstOrNull { it.name == activeModeId }
    return when (resolvedScenario) {
        SmartScenario.DATA_SAVER -> stringResource(R.string.scenario_data_saver)
        SmartScenario.GAMING_PING -> stringResource(R.string.scenario_gaming)
        SmartScenario.NIGHT_SLEEP -> stringResource(R.string.scenario_night)
        null -> customModeName?.takeIf { it.isNotBlank() }
            ?: modes.firstOrNull { it.id == activeModeId }?.customName?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.smart_mode_custom_default_name)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartModeLockedBanner(
    modeName: String,
    description: String,
    onEditMode: () -> Unit,
    onSwitchToAuto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = Radius400,
        color = scheme.primaryContainer.copy(alpha = 0.72f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_shield),
                    contentDescription = null,
                    tint = scheme.accentForeground,
                    modifier = Modifier.size(18.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.smart_mode_locked_by_fmt, modeName),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.accentForeground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val editInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onEditMode()
                    },
                    interactionSource = editInteraction,
                    shape = CircleShape,
                    color = scheme.primary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tactilePressScale(editInteraction, pressedScale = 0.94f),
                ) {
                    Text(
                        text = stringResource(R.string.smart_mode_action_edit),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
                val autoInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSwitchToAuto()
                    },
                    interactionSource = autoInteraction,
                    shape = CircleShape,
                    color = scheme.surface,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tactilePressScale(autoInteraction, pressedScale = 0.94f),
                ) {
                    Text(
                        text = stringResource(R.string.smart_mode_action_unlock_auto),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartModeStandbyBanner(
    modeName: String,
    scopeDescription: String,
    onEditMode: () -> Unit,
    onDisableMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = Radius400,
        color = scheme.surfaceContainer.copy(alpha = 0.82f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_shield),
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.smart_mode_standby_title_fmt, modeName),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = scopeDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val editInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onEditMode()
                    },
                    interactionSource = editInteraction,
                    shape = CircleShape,
                    color = scheme.primaryContainer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tactilePressScale(editInteraction, pressedScale = 0.94f),
                ) {
                    Text(
                        text = stringResource(R.string.smart_mode_action_edit),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.accentForeground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
                val disableInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDisableMode()
                    },
                    interactionSource = disableInteraction,
                    shape = CircleShape,
                    color = scheme.surface,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .tactilePressScale(disableInteraction, pressedScale = 0.94f),
                ) {
                    Text(
                        text = stringResource(R.string.smart_mode_action_disable),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

/**
 * Speed Gauge Utility Tactile Speed Stepper Card (Dashboard).
 * Floating soft-elevated borderless 20dp card combining [SpeedTierStepperControls]
 * with a header Custom button, optional active profile badge, and 1-tap quick pills.
 * When [lockedByModeName] is provided, all direct speed controls are cleanly disabled
 * and replaced with a [SmartModeLockedBanner]. When [standbyModeName] is provided,
 * controls remain fully interactive and a calm [SmartModeStandbyBanner] explains scope.
 */
@Composable
fun TactileSpeedStepper(
    currentDlMbps: Float,
    onSpeedChange: (dlMbps: Float, ulMbps: Float) -> Unit,
    modifier: Modifier = Modifier,
    preferredUnit: SpeedUnit = SpeedUnit.MBPS,
    tiers: List<StepperSpeedTier> = DefaultStepperTiers,
    enabled: Boolean = true,
    onCustomClick: (() -> Unit)? = null,
    managedProfileBadge: String? = null,
    lockedByModeName: String? = null,
    lockedDescription: String? = null,
    standbyModeName: String? = null,
    standbyModeDescription: String? = null,
    onEditLockedMode: (() -> Unit)? = null,
    onSwitchToAuto: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.cardShadowColor()
    val isLocked = !lockedByModeName.isNullOrBlank()
    val effectiveEnabled = enabled && !isLocked
    val controlsAlpha by animateFloatAsState(
        targetValue = if (effectiveEnabled) 1f else 0.50f,
        animationSpec = tween(200),
        label = "stepperLockAlpha",
    )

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
                .animateContentSize(animationSpec = MotionTokens.SpatialSizeSpring)
                .padding(SpacingTokens.Spacing400),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Spacing300),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Spacing200),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_speed),
                        contentDescription = null,
                        tint = scheme.accentForeground,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.stepper_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (isLocked) {
                    Surface(
                        shape = CircleShape,
                        color = scheme.primaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_shield),
                                contentDescription = null,
                                tint = scheme.accentForeground,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(R.string.smart_mode_locked_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.accentForeground,
                                maxLines = 1,
                            )
                        }
                    }
                } else if (onCustomClick != null) {
                    val customInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCustomClick()
                        },
                        interactionSource = customInteraction,
                        enabled = effectiveEnabled,
                        shape = CircleShape,
                        color = scheme.surfaceContainer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .tactilePressScale(customInteraction, pressedScale = 0.93f, enabled = effectiveEnabled),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tune),
                                contentDescription = null,
                                tint = scheme.accentForeground,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.action_custom_short),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (isLocked && onEditLockedMode != null && onSwitchToAuto != null) {
                SmartModeLockedBanner(
                    modeName = lockedByModeName.orEmpty(),
                    description = lockedDescription ?: stringResource(R.string.smart_mode_locked_dashboard_desc),
                    onEditMode = onEditLockedMode,
                    onSwitchToAuto = onSwitchToAuto,
                )
            } else {
                if (!standbyModeName.isNullOrBlank() &&
                    !standbyModeDescription.isNullOrBlank() &&
                    onEditLockedMode != null &&
                    onSwitchToAuto != null
                ) {
                    SmartModeStandbyBanner(
                        modeName = standbyModeName,
                        scopeDescription = standbyModeDescription,
                        onEditMode = onEditLockedMode,
                        onDisableMode = onSwitchToAuto,
                    )
                }
                if (!managedProfileBadge.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = scheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = managedProfileBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.accentForeground,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            SpeedTierStepperControls(
                currentDlMbps = currentDlMbps,
                onSpeedChange = onSpeedChange,
                tiers = tiers,
                enabled = effectiveEnabled,
                compact = false,
                showDescription = true,
                modifier = Modifier.alpha(controlsAlpha),
            )

            // 1-Tap Quick Mode Pills (Saver 1M · Balanced 4M · Open ∞)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(controlsAlpha),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val quickOptions = listOf(
                    Triple(stringResource(R.string.quick_preset_save), 1f, 0.5f),
                    Triple(stringResource(R.string.quick_preset_balanced), 4f, 2f),
                    Triple(stringResource(R.string.quick_preset_open), 0f, 0f),
                )
                quickOptions.forEach { (pillLabel, dl, ul) ->
                    val isMatched = if (dl == STEPPER_MBPS_UNLIMITED) {
                        currentDlMbps == STEPPER_MBPS_UNLIMITED
                    } else {
                        currentDlMbps > 0f && abs(currentDlMbps - dl) < 0.05f
                    }
                    val pillInteraction = remember { MutableInteractionSource() }
                    val pillContainerColor by animateColorAsState(
                        targetValue = if (isMatched) scheme.primary else scheme.surfaceContainer,
                        animationSpec = tween(200),
                        label = "quickPresetBg",
                    )
                    val pillTextColor by animateColorAsState(
                        targetValue = if (isMatched) scheme.onPrimary else scheme.onSurface,
                        animationSpec = tween(200),
                        label = "quickPresetText",
                    )
                    Surface(
                        onClick = {
                            if (effectiveEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSpeedChange(dl, ul)
                            }
                        },
                        interactionSource = pillInteraction,
                        enabled = effectiveEnabled,
                        shape = CircleShape,
                        color = pillContainerColor,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .tactilePressScale(pillInteraction, pressedScale = 0.94f, enabled = effectiveEnabled),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = pillLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isMatched) FontWeight.Bold else FontWeight.SemiBold,
                                color = pillTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TactileSpeedStepperPreview() {
    SpeedInternetTheme {
        TactileSpeedStepper(
            currentDlMbps = 0.4f,
            onSpeedChange = { _, _ -> },
            modifier = Modifier.padding(16.dp),
        )
    }
}
