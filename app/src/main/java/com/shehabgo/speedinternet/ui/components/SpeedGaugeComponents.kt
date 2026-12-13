package com.shehabgo.speedinternet.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.ui.theme.Radius100
import com.shehabgo.speedinternet.ui.theme.Radius300
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.Radius450
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.cardShadowColor
import com.shehabgo.speedinternet.ui.theme.isDarkSurface
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// ==============================================================================
// Speed Gauge Utility — Core Tactile Instrument Components
// Strictly driven by MaterialTheme.colorScheme / typography / shapes (Light & Dark)
// ==============================================================================

private val GaugeScaleTicks = floatArrayOf(0f, 1f, 5f, 10f, 20f, 30f, 50f, 75f, 100f)

fun speedMbpsToGaugeFraction(mbps: Float): Float {
    val clamped = mbps.coerceIn(0f, GaugeScaleTicks.last())
    for (i in 0 until GaugeScaleTicks.lastIndex) {
        val low = GaugeScaleTicks[i]
        val high = GaugeScaleTicks[i + 1]
        if (clamped <= high) {
            val local = if (high > low) (clamped - low) / (high - low) else 0f
            return (i + local) / GaugeScaleTicks.lastIndex.toFloat()
        }
    }
    return 1f
}

/**
 * Floating squircle icon button (46x46dp visual, 48dp accessible touch target)
 * matching the top utility bar in the Speed Gauge Utility system.
 */
@Composable
fun SpeedGaugeSquircleButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.cardShadowColor(lightAlpha = 0.08f, darkAlpha = 0.38f)

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        shape = Radius300,
        color = scheme.surface,
        contentColor = iconTint,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(SpacingTokens.SquircleIconSize)
            .shadow(
                elevation = SpacingTokens.IconElevation,
                shape = Radius300,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            )
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Soft peach directional badge (28x28dp, 8dp corners) used inside the split metric card
 * and below the live speedometer readout.
 */
@Composable
fun DirectionArrowBadge(
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(26.dp)
            .clip(Radius100)
            .background(scheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = scheme.accentForeground,
            modifier = Modifier.size(14.dp),
        )
    }
}

/**
 * Unified floating white Split Download / Upload Metric Card separated by a 1dp hairline.
 * Transitions figure ink from muted (0.00 / idle) to crisp deep ink when active or populated.
 */
@Composable
fun SplitSpeedMetricCard(
    downloadLabel: String,
    downloadValue: String,
    downloadUnit: String,
    downloadSubtext: String,
    uploadLabel: String,
    uploadValue: String,
    uploadUnit: String,
    uploadSubtext: String,
    isPopulated: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.cardShadowColor()
    val figureColor by animateColorAsState(
        targetValue = if (isPopulated) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.65f),
        animationSpec = tween(220),
        label = "splitMetricFigureColor",
    )

    Surface(
        shape = Radius500,
        color = scheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = SpacingTokens.CardElevation,
                shape = Radius500,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Download column
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = downloadLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(4.dp))
                    DirectionArrowBadge(iconRes = R.drawable.ic_arrow_downward)
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = downloadValue,
                            style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = figureColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = downloadUnit,
                            style = MaterialTheme.typography.labelMedium,
                            color = figureColor,
                            maxLines = 1,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    Text(
                        text = downloadSubtext,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Hairline vertical divider
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(scheme.outlineVariant),
            )

            // Upload column
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = uploadLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(4.dp))
                    DirectionArrowBadge(iconRes = R.drawable.ic_arrow_upward)
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = uploadValue,
                            style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = figureColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = uploadUnit,
                            style = MaterialTheme.typography.labelMedium,
                            color = figureColor,
                            maxLines = 1,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    Text(
                        text = uploadSubtext,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

enum class SpeedometerVisualMode {
    IDLE,
    CONNECTING,
    MEASURING,
}

/**
 * Non-linear 0–100 radial speedometer gauge (240° horseshoe arc, flat-ended track,
 * tangerine sweep & tapered needle, white elevated pivot cap, and state-aware center slot).
 */
@Composable
fun NonLinearSpeedometerGauge(
    liveSpeedMbps: Float,
    displayValueText: String,
    displayUnitText: String,
    statusLabel: String,
    mode: SpeedometerVisualMode,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    idleActionHint: String? = null,
    @DrawableRes directionIconRes: Int = R.drawable.ic_arrow_downward,
    @DrawableRes actionIconRes: Int = R.drawable.ic_speed,
    actionLabel: String? = null,
    secondaryBadgeText: String? = null,
    isActionDestructive: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()

    val targetFraction = remember(liveSpeedMbps, mode) {
        if (mode == SpeedometerVisualMode.MEASURING) {
            speedMbpsToGaugeFraction(liveSpeedMbps)
        } else {
            0f
        }
    }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessLow,
        ),
        label = "speedGaugeFraction",
    )

    val trackColor = scheme.surfaceContainer
    val activeColor = scheme.accentForeground
    val tickMutedColor = scheme.onSurfaceVariant.copy(alpha = 0.7f)
    val tickReachedColor = scheme.onSurface
    val pivotColor = if (scheme.isDarkSurface) scheme.surfaceContainerHigh else scheme.surface
    val pivotShadowColor = scheme.cardShadowColor(lightAlpha = 0.14f, darkAlpha = 0.55f)
    val tickBaseStyle = MaterialTheme.typography.labelMedium.copy(
        fontSize = 13.sp,
        fontFeatureSettings = "tnum",
    )

    val dialModifier = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .height(206.dp)
            .clip(Radius500)
            .clickable(
                role = Role.Button,
                onClickLabel = actionLabel ?: idleActionHint ?: statusLabel,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    } else {
        Modifier
            .fillMaxWidth()
            .height(206.dp)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = dialModifier
                .semantics {
                    contentDescription = "$displayValueText $displayUnitText · $statusLabel"
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Canvas(
                modifier = Modifier
                    .size(width = 266.dp, height = 206.dp),
            ) {
                val strokeWidthPx = 24.dp.toPx()
                val radius = min(size.width / 2f, size.height / 1.54f) - strokeWidthPx / 2f
                val cx = size.width / 2f
                val cy = strokeWidthPx / 2f + radius
                val arcTopLeft = Offset(cx - radius, cy - radius)
                val arcSize = Size(radius * 2f, radius * 2f)

                // Resting track (240° from 150° to 390°)
                drawArc(
                    color = trackColor,
                    startAngle = 150f,
                    sweepAngle = 240f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Butt),
                )

                // Active tangerine sweep
                if (animatedFraction > 0.002f) {
                    drawArc(
                        color = activeColor,
                        startAngle = 150f,
                        sweepAngle = 240f * animatedFraction,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Butt),
                    )
                }

                // Inner non-linear tick labels (0, 1, 5, 10, 20, 30, 50, 75, 100)
                val labelRadius = radius - strokeWidthPx / 2f - 22.dp.toPx()
                GaugeScaleTicks.forEachIndexed { idx, tickValue ->
                    val deg = 150.0 + idx * 30.0
                    val rad = Math.toRadians(deg)
                    val tx = cx + (labelRadius * cos(rad)).toFloat()
                    val ty = cy + (labelRadius * sin(rad)).toFloat()
                    val isReached = mode == SpeedometerVisualMode.MEASURING && tickValue <= liveSpeedMbps
                    val tickText = tickValue.toInt().toString()
                    val measured = textMeasurer.measure(
                        text = tickText,
                        style = tickBaseStyle.copy(
                            color = if (isReached) tickReachedColor else tickMutedColor,
                            fontWeight = if (isReached) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            x = tx - measured.size.width / 2f,
                            y = ty - measured.size.height / 2f,
                        ),
                    )
                }

                // Tapered tangerine needle
                val needleDeg = 150.0 + 240.0 * animatedFraction
                val needleRad = Math.toRadians(needleDeg)
                val needleLength = (labelRadius - 14.dp.toPx()).coerceAtLeast(32.dp.toPx())
                val baseHalfWidth = 5.5.dp.toPx()

                val tipX = cx + (needleLength * cos(needleRad)).toFloat()
                val tipY = cy + (needleLength * sin(needleRad)).toFloat()
                val perpRad = needleRad + Math.PI / 2.0
                val leftX = cx + (baseHalfWidth * cos(perpRad)).toFloat()
                val leftY = cy + (baseHalfWidth * sin(perpRad)).toFloat()
                val rightX = cx - (baseHalfWidth * cos(perpRad)).toFloat()
                val rightY = cy - (baseHalfWidth * sin(perpRad)).toFloat()

                val needlePath = Path().apply {
                    moveTo(leftX, leftY)
                    lineTo(tipX, tipY)
                    lineTo(rightX, rightY)
                    close()
                }
                drawPath(path = needlePath, color = activeColor)

                // Soft pivot shadow + elevated circular white pivot cap
                drawCircle(
                    color = pivotShadowColor,
                    radius = 13.5.dp.toPx(),
                    center = Offset(cx, cy + 2.5.dp.toPx()),
                )
                drawCircle(
                    color = pivotColor,
                    radius = 12.dp.toPx(),
                    center = Offset(cx, cy),
                )
            }
        }

        // Dynamic Below-Pivot Status / Live Readout Slot
        AnimatedContent(
            targetState = mode,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "gaugeCenterSlot",
        ) { targetMode ->
            when (targetMode) {
                SpeedometerVisualMode.CONNECTING -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(top = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (actionLabel != null && onClick != null) {
                            GaugeActionPill(
                                label = actionLabel,
                                iconRes = actionIconRes,
                                isDestructive = isActionDestructive,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClick()
                                },
                            )
                        }
                    }
                }

                SpeedometerVisualMode.MEASURING -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = displayValueText,
                                style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = displayUnitText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.accentForeground,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DirectionArrowBadge(iconRes = directionIconRes)
                            if (!secondaryBadgeText.isNullOrBlank()) {
                                Text(
                                    text = secondaryBadgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (actionLabel != null && onClick != null) {
                            Spacer(Modifier.height(4.dp))
                            GaugeActionPill(
                                label = actionLabel,
                                iconRes = actionIconRes,
                                isDestructive = isActionDestructive,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClick()
                                },
                            )
                        }
                    }
                }

                SpeedometerVisualMode.IDLE -> {
                    GaugeActionPill(
                        label = actionLabel ?: idleActionHint ?: statusLabel,
                        iconRes = actionIconRes,
                        isDestructive = false,
                        onClick = if (onClick != null) {
                            {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onClick()
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GaugeActionPill(
    label: String,
    @DrawableRes iconRes: Int,
    isDestructive: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val containerColor = if (isDestructive) scheme.errorContainer else scheme.primaryContainer
    val contentColor = if (isDestructive) {
        if (scheme.isDarkSurface) scheme.onErrorContainer else scheme.error
    } else {
        scheme.accentForeground
    }

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = containerColor,
            modifier = modifier.minimumInteractiveComponentSize(),
            content = content,
        )
    } else {
        Surface(
            shape = CircleShape,
            color = containerColor,
            modifier = modifier,
            content = content,
        )
    }
}

/**
 * 4-bar ascending signal / tier strength meter (matching the Speed Gauge Utility component kit).
 */
@Composable
fun SignalStrengthBars(
    level: Int,
    isInverted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val activeColor = if (isInverted) scheme.onPrimary else scheme.accentForeground
    val inactiveColor = if (isInverted) scheme.onPrimary.copy(alpha = 0.36f) else scheme.outline
    val heights = remember { listOf(5.dp, 8.dp, 11.dp, 14.dp) }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
    ) {
        heights.forEachIndexed { index, barHeight ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (index < level.coerceIn(0, 4)) activeColor else inactiveColor),
            )
        }
    }
}

/**
 * Floating selector pill trigger ("SERVER LOCATION" / "ACTIVE PRESET" style) with
 * leading badge icon, bold label, optional subtitle, and trailing up-chevron.
 */
@Composable
fun FloatingSelectorPill(
    eyebrow: String,
    label: String,
    @DrawableRes leadingIconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supportingValue: String? = null,
    isHighlighted: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.cardShadowColor()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = eyebrow.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp),
        )

        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            shape = Radius400,
            color = scheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .heightIn(min = SpacingTokens.ControlHeight)
                .shadow(
                    elevation = SpacingTokens.CardElevation,
                    shape = Radius400,
                    ambientColor = shadowTint,
                    spotColor = shadowTint,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (isHighlighted) scheme.tertiaryContainer else scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(leadingIconRes),
                        contentDescription = null,
                        tint = if (isHighlighted) scheme.tertiary else scheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!supportingValue.isNullOrBlank()) {
                        Text(
                            text = supportingValue,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Icon(
                    painter = painterResource(R.drawable.ic_chevron_up),
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Compact elevated white Tier Tile (18dp radius, e.g., "4 Mbps" / "Data Saver"),
 * flipping to vibrant tangerine when selected.
 */
@Composable
fun CompactTierTile(
    primaryValue: String,
    caption: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.surface,
        animationSpec = tween(180),
        label = "tierTileBg",
    )
    val titleColor by animateColorAsState(
        targetValue = if (selected) scheme.onPrimary else scheme.onSurface,
        animationSpec = tween(180),
        label = "tierTileTitle",
    )
    val captionColor by animateColorAsState(
        targetValue = if (selected) scheme.onPrimary.copy(alpha = 0.86f) else scheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "tierTileCaption",
    )
    val shadowTint = if (selected) scheme.primary.copy(alpha = 0.28f) else scheme.onSurface.copy(alpha = 0.07f)

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        shape = Radius450,
        color = containerColor,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .shadow(
                elevation = SpacingTokens.IconElevation,
                shape = Radius450,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = primaryValue,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = captionColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Concentric circular Start/Stop power orb from the Speed Gauge Utility component kit.
 */
@Composable
fun ConcentricPowerOrb(
    isActive: Boolean,
    isTransitioning: Boolean,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 112,
    showLabel: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    val isDark = scheme.isDarkSurface
    val containerColor by animateColorAsState(
        targetValue = when {
            isActive -> scheme.primary
            isDark -> scheme.surfaceContainerHigh
            else -> scheme.primaryContainer
        },
        animationSpec = tween(220),
        label = "orbBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isActive) scheme.onPrimary else scheme.accentForeground,
        animationSpec = tween(220),
        label = "orbContent",
    )
    val innerDiscColor by animateColorAsState(
        targetValue = when {
            isActive -> scheme.onPrimary.copy(alpha = 0.14f)
            else -> scheme.surface
        },
        animationSpec = tween(220),
        label = "orbDisc",
    )
    val shadowTint = when {
        isActive -> scheme.primary.copy(alpha = if (isDark) 0.48f else 0.44f)
        isDark -> Color.Black.copy(alpha = 0.50f)
        else -> scheme.primary.copy(alpha = 0.24f)
    }
    val isProminent = sizeDp >= 64

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        enabled = !isTransitioning,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(sizeDp.dp)
            .shadow(
                elevation = if (isProminent) 14.dp else 6.dp,
                shape = CircleShape,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            )
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            },
    ) {
        Box(
            modifier = Modifier
                .padding(if (isProminent) 6.dp else 4.dp)
                .clip(CircleShape)
                .background(innerDiscColor),
            contentAlignment = Alignment.Center,
        ) {
            if (isTransitioning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(if (isProminent) 24.dp else 18.dp),
                    color = contentColor,
                    strokeWidth = 2.4.dp,
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_power),
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(if (showLabel) 22.dp else if (isProminent) 28.dp else 20.dp),
                    )
                    if (showLabel && label.isNotBlank()) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            fontWeight = FontWeight.Bold,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Flat canvas Settings Hairline Row matching the component sheet:
 * leading tangerine outline icon, stacked bold title + muted caption, trailing slot,
 * and an inset 1dp bottom hairline divider aligned under the text column.
 */
@Composable
fun SettingsHairlineRow(
    @DrawableRes iconRes: Int,
    title: String,
    caption: String,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val rowModifier = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    } else {
        modifier.fillMaxWidth()
    }

    Row(
        modifier = rowModifier.padding(top = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = scheme.accentForeground,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp),
        )

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                if (trailing != null) {
                    trailing()
                } else if (onClick != null) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (showDivider) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = scheme.outlineVariant,
                )
            }
        }
    }
}

/**
 * RTL-safe pill segmented selector replacing Material3 SingleChoiceSegmentedButtonRow
 * to guarantee symmetrical corner radii and zero border clipping in Arabic & English.
 */
@Composable
fun <T> DsSegmentedPillRow(
    items: List<Pair<T, String>>,
    selectedItem: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    Surface(
        shape = Radius400,
        color = scheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (item, label) ->
                val isSelected = item == selectedItem
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) scheme.primary else Color.Transparent,
                    animationSpec = tween(180),
                    label = "segBg",
                )
                val txtColor by animateColorAsState(
                    targetValue = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                    animationSpec = tween(180),
                    label = "segTxt",
                )

                Surface(
                    onClick = {
                        if (!isSelected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(item)
                        }
                    },
                    shape = Radius300,
                    color = bgColor,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 40.dp)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = txtColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SpeedGaugeKitPreview() {
    SpeedInternetTheme {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SplitSpeedMetricCard(
                downloadLabel = "Download",
                downloadValue = "20.45",
                downloadUnit = "mb/s",
                downloadSubtext = "Limit: 4 Mbps",
                uploadLabel = "Upload",
                uploadValue = "19.30",
                uploadUnit = "mb/s",
                uploadSubtext = "Limit: 2 Mbps",
                isPopulated = true,
            )
            NonLinearSpeedometerGauge(
                liveSpeedMbps = 20.45f,
                displayValueText = "20.45",
                displayUnitText = "MB/S",
                statusLabel = "Speed Control Active",
                mode = SpeedometerVisualMode.MEASURING,
            )
            SettingsHairlineRow(
                iconRes = R.drawable.ic_settings,
                title = "Label",
                caption = "Caption",
                onClick = {},
            )
        }
    }
}
