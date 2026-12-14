package com.shehabgo.speedinternet.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Centralized Speed Gauge Utility Motion System.
 *
 * Design & Thermal Rules:
 * 1. Event-driven ONLY — zero infinite idle animations so CPU/GPU drops to 0% at rest.
 * 2. GPU-accelerated transforms via [graphicsLayer] (no relayout or recomposition loops).
 * 3. Respects Android system "Remove animations" (ANIMATOR_DURATION_SCALE == 0f).
 */
object MotionTokens {
    const val TAB_TRANSITION_MS = 230
    const val BADGE_TRANSITION_MS = 200
    const val SHOCKWAVE_DURATION_MS = 520

    val PressSpring: FiniteAnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium,
    )

    val IconPopSpring: FiniteAnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMedium,
    )

    val SpatialSizeSpring: FiniteAnimationSpec<IntSize> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    val SpatialOffsetSpring: FiniteAnimationSpec<IntOffset> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    val SubtleFadeSpec: FiniteAnimationSpec<Float> = tween(durationMillis = TAB_TRANSITION_MS)
}

/**
 * Checks whether the user has disabled system animations ("Remove animations" / Reduced Motion).
 */
@Composable
fun rememberIsReducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * GPU-accelerated tactile spring press-scale feedback (0.94f on press -> snappy spring release).
 * Runs purely in the graphicsLayer draw phase with zero layout passes and zero idle CPU usage.
 */
fun Modifier.tactilePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.94f,
    enabled: Boolean = true,
): Modifier = composed {
    val reducedMotion = rememberIsReducedMotionEnabled()
    val isPressed by interactionSource.collectIsPressedAsState()
    val targetScale = if (enabled && isPressed && !reducedMotion) pressedScale else 1f
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (reducedMotion) snap() else MotionTokens.PressSpring,
        label = "tactilePressScale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
