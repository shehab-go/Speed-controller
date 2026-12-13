package com.shehabgo.speedinternet.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.shehabgo.speedinternet.R

// ==============================================================================
// Speed Gauge Utility Typography System (Manrope Geometric Sans · SIL OFL)
// Live telemetry hero readout: 38sp Bold (tnum)
// Split metric card values: 28sp Bold (tnum)
// Screen titles: 28-30sp Bold tight tracking (LTR only; 0sp tracking in Arabic RTL
// so HarfBuzz/Skia never miscomputes Arabic cursive line widths or breaks ligatures).
// OptIn(ExperimentalTextApi::class) is required for FontVariation.Settings on the
// bundled variable manrope.ttf; stable alternative is bundling static weight TTFs.
// ==============================================================================

@OptIn(ExperimentalTextApi::class)
val ManropeFontFamily = FontFamily(
    Font(
        resId = R.font.manrope,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.manrope,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.manrope,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = R.font.manrope,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
    Font(
        resId = R.font.manrope,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800)),
    ),
)

/**
 * Builds the Material 3 [Typography] adapted to layout script direction:
 * - In Arabic (`isRtl = true`), enforces `0.sp` letter spacing across every style to preserve
 *   connected cursive shaping and accurate line measurement across OEM system Arabic fonts,
 *   and applies [LineBreak.Heading] / [LineBreak.Paragraph] to eliminate orphan word wraps.
 */
fun speedGaugeTypography(isRtl: Boolean = false): Typography {
    fun track(ltrSpacing: TextUnit): TextUnit = if (isRtl) 0.sp else ltrSpacing

    return Typography(
        displayLarge = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 38.sp,
            lineHeight = 44.sp,
            letterSpacing = track((-1.0).sp),
            lineBreak = LineBreak.Heading,
        ),
        displayMedium = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = track((-0.7).sp),
            lineBreak = LineBreak.Heading,
        ),
        displaySmall = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 32.sp,
            letterSpacing = track((-0.5).sp),
            lineBreak = LineBreak.Heading,
        ),
        headlineLarge = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = track((-0.4).sp),
            lineBreak = LineBreak.Heading,
        ),
        headlineMedium = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = track((-0.3).sp),
            lineBreak = LineBreak.Heading,
        ),
        headlineSmall = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            letterSpacing = track((-0.2).sp),
            lineBreak = LineBreak.Heading,
        ),
        titleLarge = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            letterSpacing = track((-0.2).sp),
            lineBreak = LineBreak.Heading,
        ),
        titleMedium = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp,
            lineBreak = LineBreak.Heading,
        ),
        titleSmall = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp,
            lineBreak = LineBreak.Heading,
        ),
        bodyLarge = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            letterSpacing = 0.sp,
            lineBreak = LineBreak.Paragraph,
        ),
        bodyMedium = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp,
            lineBreak = LineBreak.Paragraph,
        ),
        bodySmall = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = track(0.1.sp),
            lineBreak = LineBreak.Paragraph,
        ),
        labelLarge = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = track(0.1.sp),
        ),
        labelMedium = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = track(0.4.sp),
        ),
        labelSmall = TextStyle(
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = track(0.8.sp),
        ),
    )
}

val Typography = speedGaugeTypography(isRtl = false)
