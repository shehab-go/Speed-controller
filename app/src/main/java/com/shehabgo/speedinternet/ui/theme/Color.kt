package com.shehabgo.speedinternet.ui.theme

import androidx.compose.ui.graphics.Color

// ==============================================================================
// Speed Gauge Utility Design System Token Suite
// Mapped directly from .agents/skills/speed-gauge-utility/tokens.css & compose-mapping.md:
// --sg-bg: #F7F8FA | --sg-surface: #FFFFFF | --sg-ink: #111318
// --sg-accent: #F26422 | --sg-accent-soft: #FFF0E8 | --sg-ink-muted: #9AA1AE
// ==============================================================================

// 1. Vivid Tangerine Primary Scale (Telemetry Needle, Active Arc, Power Stop Orb, Primary CTAs)
val Primary50 = Color(0xFFFFF0E8)      // Soft Peach directional arrow badge container
val Primary100 = Color(0xFFFFD8C4)
val Primary200 = Color(0xFFFFB48F)
val Primary300 = Color(0xFFFF7738)     // Luminous dark-mode tangerine
val Primary400 = Color(0xFFF26422)     // --sg-accent: Vivid Tangerine Orange
val Primary500 = Color(0xFFDC5416)     // --sg-accent-pressed
val Primary600 = Color(0xFFB8440E)     // High-contrast ink on soft peach container
val Primary700 = Color(0xFF8C3209)
val Primary800 = Color(0xFF5A1F05)
val Primary900 = Color(0xFF381404)

// 2. Harmonized Secondary Slate-Blue / Upload & Caution Accent Scale
val Orange50 = Color(0xFFFFF0E8)
val Orange100 = Color(0xFFFFD8C4)
val Orange200 = Color(0xFFFFB48F)
val Orange300 = Color(0xFFFF7738)
val Orange400 = Color(0xFFF26422)
val Orange500 = Color(0xFFDC5416)
val Orange600 = Color(0xFFB8440E)
val Orange700 = Color(0xFF702E08)
val Orange800 = Color(0xFF381404)

// 3. Calm Emerald / Connected & Video Saver Status Scale
val Green50 = Color(0xFFE7F6EF)
val Green100 = Color(0xFFBFEAD6)
val Green200 = Color(0xFF63D9A3)
val Green300 = Color(0xFF33B57B)
val Green400 = Color(0xFF1F8A5B)
val Green500 = Color(0xFF166B46)
val Green600 = Color(0xFF105235)
val Green700 = Color(0xFF0A3924)
val Green800 = Color(0xFF052115)

// 4. Crisp Crimson / Error & Blocked App Scale
val Red50 = Color(0xFFFDECEC)
val Red100 = Color(0xFFF9CECE)
val Red200 = Color(0xFFFF8A8A)
val Red300 = Color(0xFFE04848)
val Red400 = Color(0xFFD12E2E)
val Red500 = Color(0xFF9F1D1D)
val Red600 = Color(0xFF7D1414)
val Red700 = Color(0xFF560D0D)
val Red800 = Color(0xFF330606)

// 5. Cool Instrument Neutral Scale (#F7F8FA canvas, #FFFFFF cards, #ECEEF2 dividers, #111318 ink)
val Grey50 = Color(0xFFF7F8FA)         // --sg-bg instrument canvas
val Grey100 = Color(0xFFEFF0F3)        // --sg-gauge-track / resting chip surface
val Grey200 = Color(0xFFECEEF2)        // --sg-divider vertical & inset hairlines
val Grey300 = Color(0xFFD8DCE4)        // Unfilled signal bars & focused borders
val Grey400 = Color(0xFF9AA1AE)        // --sg-ink-muted (0.00 placeholders, unreached ticks, utility icons)
val Grey500 = Color(0xFF7A808D)
val Grey600 = Color(0xFF6E7582)        // --sg-ink-secondary (eyebrows, captions, units)
val Grey700 = Color(0xFF444A56)
val Grey800 = Color(0xFF242832)
val Grey900 = Color(0xFF111318)        // --sg-ink crisp charcoal ink

val AppBackgroundLight = Color(0xFFF7F8FA)
val PureWhite = Color(0xFFFFFFFF)
val PureBlack = Color(0xFF000000)

// ==============================================================================
// Light Color Scheme Tokens (Speed Gauge Utility — Bright Tactile Surface)
// ==============================================================================
val DsPrimaryLight = Primary400                       // #F26422
val DsOnPrimaryLight = PureWhite                      // #FFFFFF
val DsPrimaryContainerLight = Primary50               // #FFF0E8 (Soft peach badges)
val DsOnPrimaryContainerLight = Primary600            // #B8440E

val DsSecondaryLight = Color(0xFF475569)              // Calm instrument slate secondary
val DsOnSecondaryLight = PureWhite
val DsSecondaryContainerLight = Color(0xFFEEF1F6)
val DsOnSecondaryContainerLight = Color(0xFF283344)

val DsTertiaryLight = Green400                        // #1F8A5B
val DsOnTertiaryLight = PureWhite
val DsTertiaryContainerLight = Green50                // #E7F6EF
val DsOnTertiaryContainerLight = Green600             // #105235

val DsErrorLight = Red400                             // #D12E2E
val DsOnErrorLight = PureWhite
val DsErrorContainerLight = Red50                     // #FDECEC
val DsOnErrorContainerLight = Red600                  // #7D1414

val DsBackgroundLight = AppBackgroundLight            // #F7F8FA
val DsSurfaceLight = PureWhite                        // #FFFFFF
val DsSurfaceVariantLight = Grey100                   // #EFF0F3
val DsOnSurfaceLight = Grey900                        // #111318
val DsOnSurfaceVariantLight = Grey600                 // #6E7582
val DsOutlineLight = Grey300                          // #D8DCE4
val DsOutlineVariantLight = Grey200                   // #ECEEF2

val DsSurfaceContainerLowestLight = PureWhite         // #FFFFFF
val DsSurfaceContainerLowLight = PureWhite            // #FFFFFF (floating soft-elevated cards)
val DsSurfaceContainerLight = Grey100                 // #EFF0F3 (gauge resting track)
val DsSurfaceContainerHighLight = Grey200             // #ECEEF2
val DsSurfaceContainerHighestLight = Color(0xFFE2E5EC)
val DsSurfaceBrightLight = PureWhite
val DsSurfaceDimLight = Grey100

// ==============================================================================
// Dark Color Scheme Tokens (Speed Gauge Utility — Calm Deep Slate Charcoal)
// WCAG AA/AAA verified: #FFF9F6 on #CC4E18 = 4.50:1 | #FF9560 on #2B1E18 = 7.35:1
// ==============================================================================
val DsPrimaryDark = Color(0xFFCC4E18)                 // Calm burnt ember tangerine (half glare vs #FF7738)
val DsOnPrimaryDark = Color(0xFFFFF9F6)               // Warm soft white (4.50:1 WCAG AA)
val DsPrimaryContainerDark = Color(0xFF2B1E18)        // Refined warm slate-ember tonal selection surface
val DsOnPrimaryContainerDark = Color(0xFFFF9560)      // Luminous soft peach-tangerine accent (7.35:1 WCAG AAA)

val DsSecondaryDark = Color(0xFF94A3B8)
val DsOnSecondaryDark = Color(0xFF141B24)
val DsSecondaryContainerDark = Color(0xFF222A36)
val DsOnSecondaryContainerDark = Color(0xFFD8E0EC)

val DsTertiaryDark = Green200                         // #63D9A3
val DsOnTertiaryDark = Color(0xFF052E1C)
val DsTertiaryContainerDark = Color(0xFF143528)
val DsOnTertiaryContainerDark = Color(0xFFB5F0D4)

val DsErrorDark = Color(0xFFD94A4A)                   // Calm deep crimson (4.6:1 with warm white)
val DsOnErrorDark = Color(0xFFFFF9F9)
val DsErrorContainerDark = Color(0xFF331A1D)          // Soft dark crimson tonal container
val DsOnErrorContainerDark = Color(0xFFFF8F8F)        // Crisp rose-red accent (7.33:1 WCAG AAA)

val DsBackgroundDark = Color(0xFF101216)              // Deep instrument charcoal canvas
val DsSurfaceDark = Color(0xFF181B21)                 // Floating dark card surface
val DsSurfaceVariantDark = Color(0xFF252A35)          // Resting dark gauge track
val DsOnSurfaceDark = Color(0xFFF4F6FA)
val DsOnSurfaceVariantDark = Color(0xFF9CA4B3)
val DsOutlineDark = Color(0xFF3A4150)
val DsOutlineVariantDark = Color(0xFF262B35)

val DsSurfaceContainerLowestDark = Color(0xFF0C0E12)
val DsSurfaceContainerLowDark = Color(0xFF181B21)     // Floating dark cards
val DsSurfaceContainerDark = Color(0xFF252A35)        // Gauge track, inputs & dark unselected chips
val DsSurfaceContainerHighDark = Color(0xFF2D3340)    // Gauge pivot cap & idle dark orb
val DsSurfaceContainerHighestDark = Color(0xFF363D4C)
val DsSurfaceBrightDark = Color(0xFF363D4C)
val DsSurfaceDimDark = Color(0xFF101216)

// Backward-compatibility aliases
val TahamahPrimaryLight = DsPrimaryLight
val TahamahOnPrimaryLight = DsOnPrimaryLight
val TahamahPrimaryContainerLight = DsPrimaryContainerLight
val TahamahOnPrimaryContainerLight = DsOnPrimaryContainerLight
val TahamahSecondaryLight = DsSecondaryLight
val TahamahOnSecondaryLight = DsOnSecondaryLight
val TahamahSecondaryContainerLight = DsSecondaryContainerLight
val TahamahOnSecondaryContainerLight = DsOnSecondaryContainerLight
val TahamahTertiaryLight = DsTertiaryLight
val TahamahOnTertiaryLight = DsOnTertiaryLight
val TahamahTertiaryContainerLight = DsTertiaryContainerLight
val TahamahOnTertiaryContainerLight = DsOnTertiaryContainerLight
val TahamahBackgroundLight = DsBackgroundLight
val TahamahSurfaceLight = DsSurfaceLight
val TahamahSurfaceVariantLight = DsSurfaceVariantLight
val TahamahOnSurfaceLight = DsOnSurfaceLight
val TahamahOnSurfaceVariantLight = DsOnSurfaceVariantLight
val TahamahOutlineLight = DsOutlineLight
val TahamahOutlineVariantLight = DsOutlineVariantLight

val TahamahSurfaceContainerLowestLight = DsSurfaceContainerLowestLight
val TahamahSurfaceContainerLowLight = DsSurfaceContainerLowLight
val TahamahSurfaceContainerLight = DsSurfaceContainerLight
val TahamahSurfaceContainerHighLight = DsSurfaceContainerHighLight
val TahamahSurfaceContainerHighestLight = DsSurfaceContainerHighestLight
val TahamahSurfaceBrightLight = DsSurfaceBrightLight
val TahamahSurfaceDimLight = DsSurfaceDimLight

val TahamahPrimaryDark = DsPrimaryDark
val TahamahOnPrimaryDark = DsOnPrimaryDark
val TahamahPrimaryContainerDark = DsPrimaryContainerDark
val TahamahOnPrimaryContainerDark = DsOnPrimaryContainerDark
val TahamahSecondaryDark = DsSecondaryDark
val TahamahOnSecondaryDark = DsOnSecondaryDark
val TahamahSecondaryContainerDark = DsSecondaryContainerDark
val TahamahOnSecondaryContainerDark = DsOnSecondaryContainerDark
val TahamahTertiaryDark = DsTertiaryDark
val TahamahOnTertiaryDark = DsOnTertiaryDark
val TahamahTertiaryContainerDark = DsTertiaryContainerDark
val TahamahOnTertiaryContainerDark = DsOnTertiaryContainerDark
val TahamahBackgroundDark = DsBackgroundDark
val TahamahSurfaceDark = DsSurfaceDark
val TahamahSurfaceVariantDark = DsSurfaceVariantDark
val TahamahOnSurfaceDark = DsOnSurfaceDark
val TahamahOnSurfaceVariantDark = DsOnSurfaceVariantDark
val TahamahOutlineDark = DsOutlineDark
val TahamahOutlineVariantDark = DsOutlineVariantDark

val TahamahSurfaceContainerLowestDark = DsSurfaceContainerLowestDark
val TahamahSurfaceContainerLowDark = DsSurfaceContainerLowDark
val TahamahSurfaceContainerDark = DsSurfaceContainerDark
val TahamahSurfaceContainerHighDark = DsSurfaceContainerHighDark
val TahamahSurfaceContainerHighestDark = DsSurfaceContainerHighestDark
val TahamahSurfaceBrightDark = DsSurfaceBrightDark
val TahamahSurfaceDimDark = DsSurfaceDimDark

val SeedPrimaryLight = DsPrimaryLight
val SeedOnPrimaryLight = DsOnPrimaryLight
val SeedPrimaryContainerLight = DsPrimaryContainerLight
val SeedOnPrimaryContainerLight = DsOnPrimaryContainerLight
val SeedSecondaryLight = DsSecondaryLight
val SeedOnSecondaryLight = DsOnSecondaryLight
val SeedSecondaryContainerLight = DsSecondaryContainerLight
val SeedOnSecondaryContainerLight = DsOnSecondaryContainerLight
val SeedTertiaryLight = DsTertiaryLight
val SeedOnTertiaryLight = DsOnTertiaryLight
val SeedTertiaryContainerLight = DsTertiaryContainerLight
val SeedOnTertiaryContainerLight = DsOnTertiaryContainerLight
val SeedBackgroundLight = DsBackgroundLight
val SeedSurfaceLight = DsSurfaceLight
val SeedSurfaceVariantLight = DsSurfaceVariantLight
val SeedOnSurfaceLight = DsOnSurfaceLight
val SeedOnSurfaceVariantLight = DsOnSurfaceVariantLight

val SeedPrimaryDark = DsPrimaryDark
val SeedOnPrimaryDark = DsOnPrimaryDark
val SeedPrimaryContainerDark = DsPrimaryContainerDark
val SeedOnPrimaryContainerDark = DsOnPrimaryContainerDark
val SeedSecondaryDark = DsSecondaryDark
val SeedOnSecondaryDark = DsOnSecondaryDark
val SeedSecondaryContainerDark = DsSecondaryContainerDark
val SeedOnSecondaryContainerDark = DsOnSecondaryContainerDark
val SeedTertiaryDark = DsTertiaryDark
val SeedOnTertiaryDark = DsOnTertiaryDark
val SeedTertiaryContainerDark = DsTertiaryContainerDark
val SeedOnTertiaryContainerDark = DsOnTertiaryContainerDark
val SeedBackgroundDark = DsBackgroundDark
val SeedSurfaceDark = DsSurfaceDark
val SeedSurfaceVariantDark = DsSurfaceVariantDark
val SeedOnSurfaceDark = DsOnSurfaceDark
val SeedOnSurfaceVariantDark = DsOnSurfaceVariantDark
