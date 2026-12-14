package com.shehabgo.speedinternet.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.ui.theme.MotionTokens
import com.shehabgo.speedinternet.ui.theme.Radius200
import com.shehabgo.speedinternet.ui.theme.Radius300
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.cardShadowColor
import com.shehabgo.speedinternet.ui.theme.isDarkSurface
import com.shehabgo.speedinternet.ui.theme.tactilePressScale

// ==============================================================================
// Structural Primitives (Header, Section Header, Hairline) — Speed Gauge Utility
// ==============================================================================

/**
 * Unified Speed Gauge Utility top utility bar used identically across all 4 primary tabs
 * (Dashboard, Apps, Networks, Settings).
 *
 * Keeps a consistent 46dp minimum height, centered bold title, optional single-line caption,
 * and symmetrical 46dp leading/trailing squircle slots so tab switching never jumps vertically.
 */
@Composable
fun SpeedGaugeTopHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @DrawableRes subtitleIconRes: Int? = null,
    subtitleAccent: Boolean = false,
    onSubtitleClick: (() -> Unit)? = null,
    @DrawableRes leadingIconRes: Int? = null,
    leadingContentDescription: String? = null,
    leadingIconTint: Color? = null,
    onLeadingClick: (() -> Unit)? = null,
    @DrawableRes trailingIconRes: Int? = null,
    trailingContentDescription: String? = null,
    trailingIconTint: Color? = null,
    onTrailingClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SpacingTokens.SquircleIconSize),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (leadingIconRes != null && onLeadingClick != null) {
            SpeedGaugeSquircleButton(
                iconRes = leadingIconRes,
                contentDescription = leadingContentDescription ?: title,
                onClick = onLeadingClick,
                iconTint = leadingIconTint ?: scheme.onSurfaceVariant,
            )
        } else {
            Spacer(modifier = Modifier.width(SpacingTokens.SquircleIconSize))
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                val subtitleColor = if (subtitleAccent) scheme.accentForeground else scheme.onSurfaceVariant
                val subtitleModifier = if (onSubtitleClick != null) {
                    Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onSubtitleClick)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                } else {
                    Modifier.padding(top = 1.dp)
                }
                Row(
                    modifier = subtitleModifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                ) {
                    if (subtitleIconRes != null) {
                        Icon(
                            painter = painterResource(subtitleIconRes),
                            contentDescription = null,
                            tint = subtitleColor,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = subtitleColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (trailingIconRes != null && onTrailingClick != null) {
            SpeedGaugeSquircleButton(
                iconRes = trailingIconRes,
                contentDescription = trailingContentDescription ?: title,
                onClick = onTrailingClick,
                iconTint = trailingIconTint ?: scheme.onSurfaceVariant,
            )
        } else {
            Spacer(modifier = Modifier.width(SpacingTokens.SquircleIconSize))
        }
    }
}

@Composable
fun PocketScreenHeader(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @DrawableRes actionIconRes: Int? = null,
    actionContentDescription: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Spacing100),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = eyebrow.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (actionIconRes != null && onActionClick != null) {
                SpeedGaugeSquircleButton(
                    iconRes = actionIconRes,
                    contentDescription = actionContentDescription ?: title,
                    onClick = onActionClick,
                )
            }
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PocketSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun PocketHairlineDivider(
    modifier: Modifier = Modifier,
) {
    HorizontalDivider(
        modifier = modifier.fillMaxWidth(),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

// ==============================================================================
// 1. Speed Gauge Utility Chip Component (Soft-Elevated White / Vivid Tangerine)
// ==============================================================================

enum class DsChipVariant {
    Default,
    Selected,
    Success,
    Warning,
    Error,
}

@Composable
fun DsChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: DsChipVariant = DsChipVariant.Default,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    val isDark = scheme.isDarkSurface
    val interactionSource = remember { MutableInteractionSource() }
    val targetContainer = when (variant) {
        DsChipVariant.Default -> if (isDark) scheme.surfaceContainer else scheme.surface
        DsChipVariant.Selected -> scheme.primary
        DsChipVariant.Success -> scheme.tertiaryContainer
        DsChipVariant.Warning -> scheme.primaryContainer
        DsChipVariant.Error -> scheme.errorContainer
    }
    val targetContent = when (variant) {
        DsChipVariant.Default -> scheme.onSurface
        DsChipVariant.Selected -> scheme.onPrimary
        DsChipVariant.Success -> scheme.onTertiaryContainer
        DsChipVariant.Warning -> scheme.onPrimaryContainer
        DsChipVariant.Error -> scheme.onErrorContainer
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = tween(180),
        label = "dsChipBg",
    )
    val contentColor by animateColorAsState(
        targetValue = targetContent,
        animationSpec = tween(180),
        label = "dsChipContent",
    )

    val shadowTint = when (variant) {
        DsChipVariant.Selected -> scheme.primary.copy(alpha = if (isDark) 0.30f else 0.25f)
        else -> scheme.cardShadowColor(lightAlpha = 0.06f, darkAlpha = 0.30f)
    }

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        enabled = enabled,
        color = containerColor,
        contentColor = contentColor,
        shape = Radius300,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .tactilePressScale(interactionSource, pressedScale = 0.94f, enabled = enabled)
            .shadow(
                elevation = 4.dp,
                shape = Radius300,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            )
            .semantics { role = Role.Button },
    ) {
        Row(
            modifier = Modifier
                .animateContentSize(animationSpec = MotionTokens.SpatialSizeSpring)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            leadingIcon?.invoke()
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (variant == DsChipVariant.Selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            trailingIcon?.invoke()
        }
    }
}

// ==============================================================================
// 2. Speed Gauge Utility Alert Banner (Theme-aware Light & Dark)
// ==============================================================================

enum class DsAlertVariant {
    Info,
    Success,
    Warning,
    Error,
}

@Composable
fun DsToastAlert(
    message: String,
    variant: DsAlertVariant,
    modifier: Modifier = Modifier,
    title: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    val containerColor = when (variant) {
        DsAlertVariant.Info -> scheme.primaryContainer
        DsAlertVariant.Success -> scheme.tertiaryContainer
        DsAlertVariant.Warning -> scheme.primaryContainer
        DsAlertVariant.Error -> scheme.errorContainer
    }

    val accentColor = when (variant) {
        DsAlertVariant.Info -> scheme.primary
        DsAlertVariant.Success -> scheme.tertiary
        DsAlertVariant.Warning -> scheme.primary
        DsAlertVariant.Error -> scheme.error
    }

    val onContainerColor = when (variant) {
        DsAlertVariant.Info -> scheme.onPrimaryContainer
        DsAlertVariant.Success -> scheme.onTertiaryContainer
        DsAlertVariant.Warning -> scheme.onPrimaryContainer
        DsAlertVariant.Error -> scheme.onErrorContainer
    }

    val actionTextColor = when (variant) {
        DsAlertVariant.Info -> scheme.onPrimary
        DsAlertVariant.Success -> scheme.onTertiary
        DsAlertVariant.Warning -> scheme.onPrimary
        DsAlertVariant.Error -> scheme.onError
    }

    val iconRes = when (variant) {
        DsAlertVariant.Info -> R.drawable.ic_speed
        DsAlertVariant.Success -> R.drawable.ic_check
        DsAlertVariant.Warning -> R.drawable.ic_warning
        DsAlertVariant.Error -> R.drawable.ic_warning
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = containerColor,
        contentColor = onContainerColor,
        shape = Radius400,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = onContainerColor,
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainerColor,
                )
            }

            if (actionLabel != null && onAction != null) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAction()
                    },
                    shape = Radius200,
                    color = accentColor,
                    contentColor = actionTextColor,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.action_dismiss),
                        tint = onContainerColor.copy(alpha = 0.78f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

// ==============================================================================
// 3. Speed Gauge Utility Pill CTA Button Suite
// ==============================================================================

enum class DsButtonSize {
    Large,   // 54dp height - Primary Speed Gauge Pill CTA
    Medium,  // 46dp height - Compact Pill CTA ("Go Premium" style)
    Small,   // 38dp visual height with 48dp accessible touch target
}

enum class DsButtonVariant {
    Filled,
    Outlined,
    Ghost,
    Destructive,
}

@Composable
fun DsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: DsButtonSize = DsButtonSize.Large,
    variant: DsButtonVariant = DsButtonVariant.Filled,
    icon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    val minHeight = when (size) {
        DsButtonSize.Large -> SpacingTokens.ControlHeight
        DsButtonSize.Medium -> 46.dp
        DsButtonSize.Small -> 38.dp
    }

    val textStyle = when (size) {
        DsButtonSize.Large -> MaterialTheme.typography.labelLarge
        DsButtonSize.Medium -> MaterialTheme.typography.labelLarge
        DsButtonSize.Small -> MaterialTheme.typography.labelMedium
    }

    val shape = when (size) {
        DsButtonSize.Large -> Radius400
        DsButtonSize.Medium -> Radius300
        DsButtonSize.Small -> Radius200
    }

    val contentPadding = when (size) {
        DsButtonSize.Large -> PaddingValues(horizontal = 20.dp, vertical = 14.dp)
        DsButtonSize.Medium -> PaddingValues(horizontal = 16.dp, vertical = 10.dp)
        DsButtonSize.Small -> PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    }

    when (variant) {
        DsButtonVariant.Filled, DsButtonVariant.Destructive -> {
            val isDestructive = variant == DsButtonVariant.Destructive
            val accent = if (isDestructive) scheme.error else scheme.primary
            val colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = if (isDestructive) scheme.onError else scheme.onPrimary,
                disabledContainerColor = scheme.surfaceContainer,
                disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.55f),
            )
            val shadowTint = if (enabled) accent.copy(alpha = 0.30f) else Color.Transparent
            val btnInteraction = remember { MutableInteractionSource() }

            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
                interactionSource = btnInteraction,
                enabled = enabled,
                colors = colors,
                shape = shape,
                contentPadding = contentPadding,
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                    hoveredElevation = 0.dp,
                ),
                modifier = modifier
                    .minimumInteractiveComponentSize()
                    .tactilePressScale(btnInteraction, pressedScale = 0.96f, enabled = enabled)
                    .heightIn(min = minHeight)
                    .shadow(
                        elevation = if (enabled) 10.dp else 0.dp,
                        shape = shape,
                        ambientColor = shadowTint,
                        spotColor = shadowTint,
                    ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    icon?.invoke()
                    Text(
                        text = text,
                        style = textStyle,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        DsButtonVariant.Outlined -> {
            val shadowTint = scheme.cardShadowColor(lightAlpha = 0.06f, darkAlpha = 0.32f)
            val btnInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                interactionSource = btnInteraction,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.surface,
                    contentColor = scheme.primary,
                    disabledContainerColor = scheme.surfaceContainer,
                    disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                    hoveredElevation = 0.dp,
                ),
                shape = shape,
                contentPadding = contentPadding,
                modifier = modifier
                    .minimumInteractiveComponentSize()
                    .tactilePressScale(btnInteraction, pressedScale = 0.96f, enabled = enabled)
                    .heightIn(min = minHeight)
                    .shadow(
                        elevation = 4.dp,
                        shape = shape,
                        ambientColor = shadowTint,
                        spotColor = shadowTint,
                    ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    icon?.invoke()
                    Text(
                        text = text,
                        style = textStyle,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        DsButtonVariant.Ghost -> {
            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                enabled = enabled,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = scheme.primary,
                    disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                ),
                shape = shape,
                contentPadding = contentPadding,
                modifier = modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = minHeight),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    icon?.invoke()
                    Text(
                        text = text,
                        style = textStyle,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SpeedGaugeDsPreview() {
    SpeedInternetTheme(darkTheme = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SpeedGaugeTopHeader(
                title = "Speed Control",
                subtitle = "Wi-Fi Network",
                leadingIconRes = R.drawable.ic_shield,
                leadingContentDescription = "Privacy",
                onLeadingClick = {},
                trailingIconRes = R.drawable.ic_tune,
                trailingContentDescription = "Filters",
                onTrailingClick = {},
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsChip(label = "4 Mbps", onClick = {}, variant = DsChipVariant.Selected)
                DsChip(label = "8 Mbps", onClick = {}, variant = DsChipVariant.Default)
            }
            DsButton(text = "Start Speed Control", onClick = {}, modifier = Modifier.fillMaxWidth())
        }
    }
}
