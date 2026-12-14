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
// Speed Gauge Utility Dual-Script Typography System (SIL OFL 1.1)
// - Arabic (RTL): IBM Plex Sans Arabic static weights (400 / 500 / 600 / 700)
//   for crisp multi-weight hierarchy from Android 7 (API 24) through Android 16,
//   paired with 0.sp tracking and generous Arabic line heights.
// - English (LTR): Manrope Geometric Sans variable font.
//   OptIn(ExperimentalTextApi::class) is required for FontVariation.Settings on the
//   bundled variable manrope.ttf; static weight TTFs (like IBM Plex Sans Arabic)
//   require no opt-in.
// ==============================================================================

val IbmPlexSansArabicFontFamily = FontFamily(
    Font(resId = R.font.ibm_plex_sans_arabic_regular, weight = FontWeight.Normal),
    Font(resId = R.font.ibm_plex_sans_arabic_medium, weight = FontWeight.Medium),
    Font(resId = R.font.ibm_plex_sans_arabic_semibold, weight = FontWeight.SemiBold),
    Font(resId = R.font.ibm_plex_sans_arabic_bold, weight = FontWeight.Bold),
    Font(resId = R.font.ibm_plex_sans_arabic_bold, weight = FontWeight.ExtraBold),
)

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
 * Builds the Material 3 [Typography] tailored to the active script direction:
 * - Arabic (`isRtl = true`): Uses [IbmPlexSansArabicFontFamily] with `0.sp` letter spacing,
 *   elevated vertical line heights for tall Arabic ascenders/descenders, optically balanced
 *   label sizes (`labelSmall = 12.sp`), and [LineBreak.Heading] / [LineBreak.Paragraph].
 * - English (`isRtl = false`): Uses [ManropeFontFamily] with crisp geometric tracking.
 */
fun speedGaugeTypography(isRtl: Boolean = false): Typography {
    val family = if (isRtl) IbmPlexSansArabicFontFamily else ManropeFontFamily
    fun track(ltrSpacing: TextUnit): TextUnit = if (isRtl) 0.sp else ltrSpacing

    return Typography(
        displayLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 38.sp,
            lineHeight = 44.sp,
            letterSpacing = track((-1.0).sp),
            lineBreak = LineBreak.Heading,
        ),
        displayMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = track((-0.7).sp),
            lineBreak = LineBreak.Heading,
        ),
        displaySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = if (isRtl) 34.sp else 32.sp,
            letterSpacing = track((-0.5).sp),
            lineBreak = LineBreak.Heading,
        ),
        headlineLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = if (isRtl) 32.sp else 28.sp,
            letterSpacing = track((-0.4).sp),
            lineBreak = LineBreak.Heading,
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = if (isRtl) 32.sp else 28.sp,
            letterSpacing = track((-0.3).sp),
            lineBreak = LineBreak.Heading,
        ),
        headlineSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = if (isRtl) 28.sp else 25.sp,
            letterSpacing = track((-0.2).sp),
            lineBreak = LineBreak.Heading,
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
            lineHeight = if (isRtl) 28.sp else 25.sp,
            letterSpacing = track((-0.2).sp),
            lineBreak = LineBreak.Heading,
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            lineHeight = if (isRtl) 26.sp else 23.sp,
            letterSpacing = 0.sp,
            lineBreak = LineBreak.Heading,
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = if (isRtl) 23.sp else 21.sp,
            letterSpacing = 0.sp,
            lineBreak = LineBreak.Heading,
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = if (isRtl) 26.sp else 24.sp,
            letterSpacing = 0.sp,
            lineBreak = LineBreak.Paragraph,
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = if (isRtl) 22.sp else 20.sp,
            letterSpacing = 0.sp,
            lineBreak = LineBreak.Paragraph,
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = if (isRtl) 21.sp else 19.sp,
            letterSpacing = track(0.1.sp),
            lineBreak = LineBreak.Paragraph,
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = if (isRtl) 14.5.sp else 14.sp,
            lineHeight = if (isRtl) 22.sp else 20.sp,
            letterSpacing = track(0.1.sp),
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.5.sp,
            lineHeight = if (isRtl) 19.sp else 17.sp,
            letterSpacing = track(0.3.sp),
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = if (isRtl) 12.sp else 11.5.sp,
            lineHeight = if (isRtl) 17.sp else 15.sp,
            letterSpacing = track(0.5.sp),
        ),
    )
}

val Typography = speedGaugeTypography(isRtl = false)
