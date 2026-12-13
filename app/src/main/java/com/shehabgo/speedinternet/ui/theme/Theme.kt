package com.shehabgo.speedinternet.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

private val DarkColorScheme = darkColorScheme(
    primary = DsPrimaryDark,
    onPrimary = DsOnPrimaryDark,
    primaryContainer = DsPrimaryContainerDark,
    onPrimaryContainer = DsOnPrimaryContainerDark,
    secondary = DsSecondaryDark,
    onSecondary = DsOnSecondaryDark,
    secondaryContainer = DsSecondaryContainerDark,
    onSecondaryContainer = DsOnSecondaryContainerDark,
    tertiary = DsTertiaryDark,
    onTertiary = DsOnTertiaryDark,
    tertiaryContainer = DsTertiaryContainerDark,
    onTertiaryContainer = DsOnTertiaryContainerDark,
    error = DsErrorDark,
    onError = DsOnErrorDark,
    errorContainer = DsErrorContainerDark,
    onErrorContainer = DsOnErrorContainerDark,
    background = DsBackgroundDark,
    onBackground = DsOnSurfaceDark,
    surface = DsSurfaceDark,
    surfaceVariant = DsSurfaceVariantDark,
    surfaceDim = DsSurfaceDimDark,
    surfaceBright = DsSurfaceBrightDark,
    surfaceContainerLowest = DsSurfaceContainerLowestDark,
    surfaceContainerLow = DsSurfaceContainerLowDark,
    surfaceContainer = DsSurfaceContainerDark,
    surfaceContainerHigh = DsSurfaceContainerHighDark,
    surfaceContainerHighest = DsSurfaceContainerHighestDark,
    onSurface = DsOnSurfaceDark,
    onSurfaceVariant = DsOnSurfaceVariantDark,
    outline = DsOutlineDark,
    outlineVariant = DsOutlineVariantDark,
)

private val LightColorScheme = lightColorScheme(
    primary = DsPrimaryLight,
    onPrimary = DsOnPrimaryLight,
    primaryContainer = DsPrimaryContainerLight,
    onPrimaryContainer = DsOnPrimaryContainerLight,
    secondary = DsSecondaryLight,
    onSecondary = DsOnSecondaryLight,
    secondaryContainer = DsSecondaryContainerLight,
    onSecondaryContainer = DsOnSecondaryContainerLight,
    tertiary = DsTertiaryLight,
    onTertiary = DsOnTertiaryLight,
    tertiaryContainer = DsTertiaryContainerLight,
    onTertiaryContainer = DsOnTertiaryContainerLight,
    error = DsErrorLight,
    onError = DsOnErrorLight,
    errorContainer = DsErrorContainerLight,
    onErrorContainer = DsOnErrorContainerLight,
    background = DsBackgroundLight,
    onBackground = DsOnSurfaceLight,
    surface = DsSurfaceLight,
    surfaceVariant = DsSurfaceVariantLight,
    surfaceDim = DsSurfaceDimLight,
    surfaceBright = DsSurfaceBrightLight,
    surfaceContainerLowest = DsSurfaceContainerLowestLight,
    surfaceContainerLow = DsSurfaceContainerLowLight,
    surfaceContainer = DsSurfaceContainerLight,
    surfaceContainerHigh = DsSurfaceContainerHighLight,
    surfaceContainerHighest = DsSurfaceContainerHighestLight,
    onSurface = DsOnSurfaceLight,
    onSurfaceVariant = DsOnSurfaceVariantLight,
    outline = DsOutlineLight,
    outlineVariant = DsOutlineVariantLight,
)

@Composable
fun SpeedInternetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Speed Gauge Utility tangerine & elevated white palette takes precedence
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val typography = remember(isRtl) { speedGaugeTypography(isRtl = isRtl) }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = Shapes,
        content = content,
    )
}

/** True when the active Material 3 color scheme is a dark theme. */
val ColorScheme.isDarkSurface: Boolean
    get() = background.luminance() < 0.5f

/**
 * High-contrast luminous brand accent for icons, small labels, gauge sweep,
 * and badges rendered directly over dark surfaces; stays vivid [primary] in Light Mode.
 */
val ColorScheme.accentForeground: Color
    get() = if (isDarkSurface) onPrimaryContainer else primary

/**
 * Theme-aware ambient shadow tint: soft dark charcoal in Light Mode and deep black in
 * Dark Mode, preventing bright white ghost halos around elevated dark cards and pivots.
 */
fun ColorScheme.cardShadowColor(
    lightAlpha: Float = 0.07f,
    darkAlpha: Float = 0.42f,
): Color = if (isDarkSurface) Color.Black.copy(alpha = darkAlpha) else onSurface.copy(alpha = lightAlpha)
