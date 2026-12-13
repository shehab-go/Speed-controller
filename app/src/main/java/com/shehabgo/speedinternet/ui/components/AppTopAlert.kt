package com.shehabgo.speedinternet.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.ui.theme.Radius300
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.cardShadowColor
import com.shehabgo.speedinternet.ui.theme.isDarkSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Semantic [SnackbarVisuals] payload rendered by [AppTopAlertHost] as a floating
 * top-of-screen banner below the system status bar.
 */
@Immutable
data class AppAlertVisuals(
    override val message: String,
    val variant: DsAlertVariant = DsAlertVariant.Info,
    val title: String? = null,
    override val actionLabel: String? = null,
    override val withDismissAction: Boolean = false,
    override val duration: SnackbarDuration = SnackbarDuration.Short,
) : SnackbarVisuals

/**
 * Replaces any active alert immediately and displays a semantic top-floating alert.
 */
suspend fun SnackbarHostState.showTopAlert(
    message: String,
    variant: DsAlertVariant = DsAlertVariant.Info,
    title: String? = null,
    actionLabel: String? = null,
    withDismissAction: Boolean = false,
    duration: SnackbarDuration = SnackbarDuration.Short,
): SnackbarResult {
    currentSnackbarData?.dismiss()
    return showSnackbar(
        AppAlertVisuals(
            message = message,
            variant = variant,
            title = title,
            actionLabel = actionLabel,
            withDismissAction = withDismissAction,
            duration = duration,
        ),
    )
}

/**
 * Top-floating alert host designed to sit in a root overlay [Box] at [Alignment.TopCenter].
 *
 * - Respects [statusBarsPadding] so it never collides with system clock/battery icons.
 * - Uses spring slide-down entrance, swipe-up-to-dismiss gesture, and AccessibilityManager-aware timeouts.
 * - Strictly borderless soft-elevated Speed Gauge Utility styling in both Light and Calm Dark themes.
 */
@Composable
fun AppTopAlertHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val currentData = hostState.currentSnackbarData
    val accessibilityManager = LocalAccessibilityManager.current

    LaunchedEffect(currentData) {
        if (currentData != null) {
            val hasAction = currentData.visuals.actionLabel != null || currentData.visuals.withDismissAction
            val baseMillis = when (currentData.visuals.duration) {
                SnackbarDuration.Indefinite -> Long.MAX_VALUE
                SnackbarDuration.Long -> 6_500L
                SnackbarDuration.Short -> 3_500L
            }
            val effectiveMillis = if (baseMillis == Long.MAX_VALUE) {
                Long.MAX_VALUE
            } else {
                accessibilityManager?.calculateRecommendedTimeoutMillis(
                    originalTimeoutMillis = baseMillis,
                    containsIcons = true,
                    containsText = true,
                    containsControls = hasAction,
                ) ?: baseMillis
            }
            if (effectiveMillis != Long.MAX_VALUE) {
                delay(effectiveMillis)
                currentData.dismiss()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedContent(
            targetState = currentData,
            transitionSpec = {
                (
                    slideInVertically(
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        initialOffsetY = { -it - 40 },
                    ) + fadeIn(animationSpec = tween(180))
                    ) togetherWith (
                    slideOutVertically(
                        animationSpec = tween(durationMillis = 190),
                        targetOffsetY = { -it - 40 },
                    ) + fadeOut(animationSpec = tween(150))
                    )
            },
            contentKey = { data ->
                if (data == null) null else System.identityHashCode(data)
            },
            label = "topFloatingAlert",
        ) { data ->
            if (data != null) {
                val appVisuals = data.visuals as? AppAlertVisuals
                val variant = appVisuals?.variant ?: DsAlertVariant.Info
                val title = appVisuals?.title
                SwipeableTopAlertContainer(
                    onDismiss = { data.dismiss() },
                ) {
                    TopFloatingAlertCard(
                        message = data.visuals.message,
                        variant = variant,
                        title = title,
                        actionLabel = data.visuals.actionLabel,
                        onAction = if (data.visuals.actionLabel != null) {
                            { data.performAction() }
                        } else {
                            null
                        },
                        onDismiss = if (data.visuals.withDismissAction) {
                            { data.dismiss() }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipeableTopAlertContainer(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offsetY = remember { Animatable(0f) }
    val dismissThresholdPx = remember(density) { with(density) { -36.dp.toPx() } }

    Box(
        modifier = Modifier
            .offset { IntOffset(0, offsetY.value.roundToInt()) }
            .pointerInput(onDismiss) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (offsetY.value <= dismissThresholdPx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        } else {
                            scope.launch {
                                offsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch { offsetY.animateTo(0f) }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        val next = (offsetY.value + dragAmount).coerceIn(-160f, 18f)
                        scope.launch { offsetY.snapTo(next) }
                    },
                )
            },
    ) {
        content()
    }
}

/**
 * Soft-elevated, borderless floating top notification banner used by [AppTopAlertHost]
 * and sticky contextual bars (e.g., pending VPN routing changes in AppsScreen).
 */
@Composable
fun TopFloatingAlertCard(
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
    val isDark = scheme.isDarkSurface

    val cardContainerColor = if (isDark) scheme.surfaceContainerHigh else scheme.surface
    val shadowTint = scheme.cardShadowColor(lightAlpha = 0.16f, darkAlpha = 0.58f)

    val badgeContainerColor = when (variant) {
        DsAlertVariant.Success -> scheme.tertiaryContainer
        DsAlertVariant.Error -> scheme.errorContainer
        DsAlertVariant.Info,
        DsAlertVariant.Warning,
        -> scheme.primaryContainer
    }
    val badgeIconTint = when (variant) {
        DsAlertVariant.Success -> if (isDark) scheme.onTertiaryContainer else scheme.tertiary
        DsAlertVariant.Error -> if (isDark) scheme.onErrorContainer else scheme.error
        DsAlertVariant.Info,
        DsAlertVariant.Warning,
        -> scheme.accentForeground
    }
    val actionBgColor = when (variant) {
        DsAlertVariant.Success -> if (isDark) scheme.tertiaryContainer else scheme.tertiary
        DsAlertVariant.Error -> if (isDark) scheme.errorContainer else scheme.error
        DsAlertVariant.Info,
        DsAlertVariant.Warning,
        -> scheme.primary
    }
    val actionTextColor = when (variant) {
        DsAlertVariant.Success -> if (isDark) scheme.onTertiaryContainer else scheme.onTertiary
        DsAlertVariant.Error -> if (isDark) scheme.onErrorContainer else scheme.onError
        DsAlertVariant.Info,
        DsAlertVariant.Warning,
        -> scheme.onPrimary
    }
    val iconRes = when (variant) {
        DsAlertVariant.Info -> R.drawable.ic_speed
        DsAlertVariant.Success -> R.drawable.ic_check
        DsAlertVariant.Warning -> R.drawable.ic_warning
        DsAlertVariant.Error -> R.drawable.ic_warning
    }
    val regionMode = if (variant == DsAlertVariant.Error) {
        LiveRegionMode.Assertive
    } else {
        LiveRegionMode.Polite
    }

    Surface(
        modifier = modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .shadow(
                elevation = 14.dp,
                shape = Radius500,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            )
            .semantics { liveRegion = regionMode },
        color = cardContainerColor,
        contentColor = scheme.onSurface,
        shape = Radius500,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(badgeContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = badgeIconTint,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!title.isNullOrBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (title.isNullOrBlank()) FontWeight.Medium else FontWeight.Normal,
                    color = if (title.isNullOrBlank()) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (actionLabel != null && onAction != null) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAction()
                    },
                    shape = Radius300,
                    color = actionBgColor,
                    contentColor = actionTextColor,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (onDismiss != null) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.action_dismiss),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Preview(name = "Top Alert Light", showBackground = true)
@Composable
private fun TopFloatingAlertLightPreview() {
    SpeedInternetTheme(darkTheme = false) {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TopFloatingAlertCard(
                message = "Limit saved (4 Mbps) — tap Start to activate",
                variant = DsAlertVariant.Info,
                actionLabel = "Start Now",
                onAction = {},
            )
            TopFloatingAlertCard(
                message = "Updated 6 apps in Social",
                variant = DsAlertVariant.Success,
                actionLabel = "Undo",
                onAction = {},
            )
            TopFloatingAlertCard(
                message = "VPN permission was denied by the system.",
                variant = DsAlertVariant.Error,
                actionLabel = "Retry",
                onAction = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "Top Alert Dark", showBackground = true)
@Composable
private fun TopFloatingAlertDarkPreview() {
    SpeedInternetTheme(darkTheme = true) {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TopFloatingAlertCard(
                message = "تم حفظ الحد (4 Mbps) — اضغط تشغيل للتفعيل",
                variant = DsAlertVariant.Info,
                actionLabel = "تشغيل الآن",
                onAction = {},
            )
            TopFloatingAlertCard(
                message = "تعذر تشغيل خدمة VPN المحلية.",
                variant = DsAlertVariant.Error,
                actionLabel = "إعادة المحاولة",
                onAction = {},
                onDismiss = {},
            )
        }
    }
}
