package com.shehabgo.speedinternet.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.ui.theme.MotionTokens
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
            val minusBg by animateColorAsState(
                targetValue = if (canDecrement) scheme.surfaceContainer else scheme.surfaceContainer.copy(alpha = 0.45f),
                label = "minusBg",
            )
            val minusContentColor by animateColorAsState(
                targetValue = if (canDecrement) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.35f),
                label = "minusColor",
            )

            val minusInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = {
                    if (canDecrement) {
                        val newTier = tiers[displayIndex - 1]
                        haptics.performHapticFeedback(
                            if (newTier.dlMbps < 0f) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
                        )
                        onSpeedChange(newTier.dlMbps, newTier.ulMbps)
                    }
                },
                interactionSource = minusInteraction,
                enabled = canDecrement,
                shape = CircleShape,
                color = minusBg,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .tactilePressScale(minusInteraction, pressedScale = 0.90f, enabled = canDecrement)
                    .size(48.dp)
                    .semantics {
                        role = Role.Button
                        contentDescription = decreaseCd
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.titleLarge,
                        color = minusContentColor,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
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
                        text = stringResource(activeTier.descRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isBlocked) blockedInk else scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            val plusBg by animateColorAsState(
                targetValue = if (canIncrement) scheme.primary else scheme.surfaceContainer.copy(alpha = 0.45f),
                label = "plusBg",
            )
            val plusContentColor by animateColorAsState(
                targetValue = if (canIncrement) scheme.onPrimary else scheme.onSurfaceVariant.copy(alpha = 0.35f),
                label = "plusColor",
            )

            val plusInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = {
                    if (canIncrement) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val newTier = tiers[displayIndex + 1]
                        onSpeedChange(newTier.dlMbps, newTier.ulMbps)
                    }
                },
                interactionSource = plusInteraction,
                enabled = canIncrement,
                shape = CircleShape,
                color = plusBg,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .tactilePressScale(plusInteraction, pressedScale = 0.90f, enabled = canIncrement)
                    .size(48.dp)
                    .semantics {
                        role = Role.Button
                        contentDescription = increaseCd
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.titleLarge,
                        color = plusContentColor,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // Interactive draggable multi-scale slider (300K · 1M · 10M · 100M [· ∞])
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Slider(
                value = displayIndex.toFloat(),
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
                valueRange = 0f..tiers.lastIndex.toFloat(),
                steps = (tiers.size - 2).coerceAtLeast(0),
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
}

/**
 * Speed Gauge Utility Tactile Speed Stepper Card (Dashboard).
 * Floating soft-elevated borderless 20dp card combining [SpeedTierStepperControls]
 * with a header Custom button, optional active profile badge, and 1-tap quick pills.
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
) {
    val haptics = LocalHapticFeedback.current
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

                if (onCustomClick != null) {
                    val customInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCustomClick()
                        },
                        interactionSource = customInteraction,
                        shape = CircleShape,
                        color = scheme.surfaceContainer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .tactilePressScale(customInteraction, pressedScale = 0.93f),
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

            SpeedTierStepperControls(
                currentDlMbps = currentDlMbps,
                onSpeedChange = onSpeedChange,
                tiers = tiers,
                enabled = enabled,
                compact = false,
                showDescription = true,
            )

            // 1-Tap Quick Mode Pills (Saver 1M · Balanced 4M · Open ∞)
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            if (enabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSpeedChange(dl, ul)
                            }
                        },
                        interactionSource = pillInteraction,
                        enabled = enabled,
                        shape = CircleShape,
                        color = pillContainerColor,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .tactilePressScale(pillInteraction, pressedScale = 0.94f, enabled = enabled),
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
