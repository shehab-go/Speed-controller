package com.shehabgo.speedinternet.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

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

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = Shapes,
        content = content,
    )
}
