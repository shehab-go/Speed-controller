package com.shehabgo.speedinternet.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
data class StepperSpeedTier(
    val dlMbps: Float,
    val ulMbps: Float,
    val titleRes: Int,
    val descRes: Int,
)

/**
 * Multi-scale speed progression:
 * - 300 Kbps .. 900 Kbps (step 100 Kbps)
 * - 1 Mbps .. 10 Mbps (step 1 Mbps)
 * - 20 Mbps .. 100 Mbps (step 10 Mbps)
 * - Unlimited (0f)
 */
val DefaultStepperTiers: List<StepperSpeedTier> = buildList {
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
    add(StepperSpeedTier(0f, 0f, R.string.speed_tier_unlimited_title, R.string.speed_tier_unlimited_desc))
}

/**
 * Speed Gauge Utility Tactile Speed Stepper.
 * Floating soft-elevated white 20dp card with circular [-] / [+] controls,
 * tangerine primary accent, tabular numeric readout, and animated multi-scale progress bar.
 */
@Composable
fun TactileSpeedStepper(
    currentDlMbps: Float,
    onSpeedChange: (dlMbps: Float, ulMbps: Float) -> Unit,
    modifier: Modifier = Modifier,
    preferredUnit: SpeedUnit = SpeedUnit.MBPS,
    tiers: List<StepperSpeedTier> = DefaultStepperTiers,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.onSurface.copy(alpha = 0.07f)

    val currentIndex = remember(currentDlMbps, tiers) {
        if (currentDlMbps <= 0f) {
            tiers.indexOfFirst { it.dlMbps == 0f }.takeIf { it >= 0 } ?: (tiers.size - 1)
        } else {
            val cappedIndices = tiers.indices.filter { tiers[it].dlMbps > 0f }
            cappedIndices.minByOrNull { idx -> abs(tiers[idx].dlMbps - currentDlMbps) } ?: 0
        }
    }

    val activeTier = tiers[currentIndex.coerceIn(0, tiers.lastIndex)]
    val canDecrement = enabled && currentIndex > 0
    val canIncrement = enabled && currentIndex < tiers.lastIndex
    val decreaseCd = stringResource(R.string.cd_decrease_speed_limit)
    val increaseCd = stringResource(R.string.cd_increase_speed_limit)

    val progressFraction by animateFloatAsState(
        targetValue = if (tiers.size <= 1) 1f else (currentIndex.toFloat() / (tiers.size - 1).toFloat()).coerceIn(0.03f, 1f),
        animationSpec = tween(durationMillis = 200),
        label = "stepperProgress",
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
                .padding(SpacingTokens.Spacing400),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Spacing300),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Spacing200),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_speed),
                    contentDescription = null,
                    tint = scheme.primary,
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

                Surface(
                    onClick = {
                        if (canDecrement) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val newTier = tiers[currentIndex - 1]
                            onSpeedChange(newTier.dlMbps, newTier.ulMbps)
                        }
                    },
                    enabled = canDecrement,
                    shape = CircleShape,
                    color = minusBg,
                    border = BorderStroke(1.dp, scheme.outlineVariant),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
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
                        targetState = activeTier,
                        transitionSpec = {
                            val targetOrder = if (targetState.dlMbps <= 0f) Float.MAX_VALUE else targetState.dlMbps
                            val initialOrder = if (initialState.dlMbps <= 0f) Float.MAX_VALUE else initialState.dlMbps
                            if (targetOrder > initialOrder) {
                                (slideInVertically { height -> height / 2 } + fadeIn(tween(160))) togetherWith
                                    (slideOutVertically { height -> -height / 2 } + fadeOut(tween(120)))
                            } else {
                                (slideInVertically { height -> -height / 2 } + fadeIn(tween(160))) togetherWith
                                    (slideOutVertically { height -> height / 2 } + fadeOut(tween(120)))
                            }
                        },
                        label = "stepperDigit",
                    ) { targetTier ->
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            val numberText = when {
                                targetTier.dlMbps <= 0f -> "∞"
                                targetTier.dlMbps < 1f -> (targetTier.dlMbps * 1000f).roundToInt().toString()
                                else -> targetTier.dlMbps.roundToInt().toString()
                            }
                            val unitText = when {
                                targetTier.dlMbps <= 0f -> stringResource(R.string.stepper_open)
                                targetTier.dlMbps < 1f -> "Kbps"
                                else -> "Mbps"
                            }
                            Text(
                                text = numberText,
                                style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = unitText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.primary,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                    }

                    Text(
                        text = stringResource(activeTier.descRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val plusBg by animateColorAsState(
                    targetValue = if (canIncrement) scheme.primary else scheme.surfaceContainer.copy(alpha = 0.45f),
                    label = "plusBg",
                )
                val plusContentColor by animateColorAsState(
                    targetValue = if (canIncrement) scheme.onPrimary else scheme.onSurfaceVariant.copy(alpha = 0.35f),
                    label = "plusColor",
                )

                Surface(
                    onClick = {
                        if (canIncrement) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val newTier = tiers[currentIndex + 1]
                            onSpeedChange(newTier.dlMbps, newTier.ulMbps)
                        }
                    },
                    enabled = canIncrement,
                    shape = CircleShape,
                    color = plusBg,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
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

            // Sleek multi-scale progress track (300K · 1M · 10M · 100M · ∞)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainer),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(scheme.primary),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    listOf("300K", "1M", "10M", "100M", "∞").forEach { milestone ->
                        Text(
                            text = milestone,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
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
