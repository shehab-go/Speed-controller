# Speed Gauge Utility — Jetpack Compose & Material 3 Mapping

Use this reference when applying the **Speed Gauge Utility** system to an Android Jetpack Compose application using strictly Material 3 tokens (zero hardcoded hex colors inside leaf composables).

## 1. Material 3 ColorScheme Mapping

### Light Scheme (`LightColorScheme`)
| M3 Token | Hex | Role |
| :--- | :--- | :--- |
| `background` | `#F7F8FA` | Soft off-white instrument canvas |
| `surface` | `#FFFFFF` | Elevated cards, squircle icon buttons, idle power orb, resting pills |
| `surfaceContainerLow` | `#FFFFFF` | Split metric card, server/profile row pills, tier tiles |
| `surfaceContainer` | `#EFF0F3` | Unfilled gauge track & resting chip backgrounds |
| `primary` | `#F26422` | Tangerine CTA, active Stop orb, selected row pill, needle, active arc, signal bars, settings icons |
| `onPrimary` | `#FFFFFF` | Labels & icons on tangerine buttons, active orb, and selected row pills |
| `primaryContainer` | `#FFF0E8` | Soft peach directional arrow badges (`↓` / `↑`) |
| `onPrimaryContainer` | `#B8440E` | High-contrast ink/icon on soft peach container |
| `onSurface` | `#111318` | Active speed figures, titles, row labels, reached gauge ticks |
| `onSurfaceVariant` | `#6E7582` | Eyebrows (`SERVER LOCATION`), captions, muted `0.00`, unreached ticks |
| `outline` | `#D8DCE4` | Unfilled signal bars & focused field borders |
| `outlineVariant` | `#ECEEF2` | Split card vertical hairline, concentric orb idle ring, inset settings dividers |

### Dark Scheme (`DarkColorScheme`)
| M3 Token | Hex | Role |
| :--- | :--- | :--- |
| `background` | `#101216` | Deep slate-charcoal instrument canvas |
| `surface` | `#181B21` | Elevated cards, idle power orb, resting pills |
| `surfaceContainerLow` | `#181B21` | Split metric card & tier tiles |
| `surfaceContainer` | `#242832` | Unfilled gauge track & resting chips |
| `primary` | `#FF7738` | Luminous tangerine arc, needle, active orb, selected pills & CTA |
| `onPrimary` | `#FFFFFF` | Labels/icons on active orange controls (use `#1F0B00` if targeting AAA contrast) |
| `primaryContainer` | `#382117` | Warm dark peach arrow badge fill |
| `onPrimaryContainer` | `#FFB48F` | Directional arrow tint on dark peach |
| `onSurface` | `#F4F6FA` | Crisp primary text & active readouts |
| `onSurfaceVariant` | `#9CA4B3` | Muted ticks, `0.00` placeholders, captions |
| `outline` | `#3A4150` | Unfilled signal bars |
| `outlineVariant` | `#262B35` | Hairline vertical split divider & inset settings dividers |

## 2. Shapes & Soft Elevation

- **Top Squircle Icon Buttons**: `RoundedCornerShape(15.dp)`, `size(46.dp)` with `.minimumInteractiveComponentSize()`, `shadowElevation = 6.dp` (light) / `2.dp` (dark).
- **Concentric Power Orb**: `CircleShape`, `size(120.dp)`, `shadowElevation = 12.dp`, plus inner `Box` with `padding(9.dp)` and `border(1.5.dp, innerRingColor, CircleShape)`.
- **Split Metric Card**: `RoundedCornerShape(20.dp)`, `shadowElevation = 10.dp` with soft ambient color.
- **Direction Arrow Badge**: `RoundedCornerShape(8.dp)`, `size(28.dp)`, `color = MaterialTheme.colorScheme.primaryContainer`.
- **Server / Profile Row Pill & Primary CTA**: `RoundedCornerShape(16.dp)`, `heightIn(min = 54.dp)`.
- **Compact Tier Tile**: `RoundedCornerShape(18.dp)`, `shadowElevation = 8.dp`.

## 3. Typography Notes

- Always set `fontFeatureSettings = "tnum"` on `SplitMetricCard`, live gauge readouts, and tier tile values.
- Live speed readout: `38.sp`, `FontWeight.Bold`, `letterSpacing = (-1.0).sp`.
- Metric card value: `28.sp`, `FontWeight.Bold`, `letterSpacing = (-0.6).sp`.
- Eyebrows (`SERVER LOCATION`, `CONNECTING`, `MB/S`): `11–13.sp`, `FontWeight.SemiBold`, `letterSpacing = 0.8.sp`.

## 4. Radial Gauge & Signal Bars Blueprint

```kotlin
private val GaugeTicks = floatArrayOf(0f, 1f, 5f, 10f, 20f, 30f, 50f, 75f, 100f)

fun speedToGaugeFraction(mbps: Float): Float {
    val clamped = mbps.coerceIn(0f, GaugeTicks.last())
    for (i in 0 until GaugeTicks.lastIndex) {
        val low = GaugeTicks[i]
        val high = GaugeTicks[i + 1]
        if (clamped <= high) {
            val local = if (high > low) (clamped - low) / (high - low) else 0f
            return (i + local) / GaugeTicks.lastIndex.toFloat()
        }
    }
    return 1f
}
```

- **Gauge**: Animate `targetFraction` via `animateFloatAsState(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow))`, render `240°` track (`startAngle = 150f`, `Stroke(width = 26.dp.toPx(), cap = StrokeCap.Butt)`), active tangerine arc, tapered needle `Path`, and elevated white `CircleShape` pivot cap (`24.dp`).
- **4-Bar Signal Indicator**: `Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.5.dp))` with 4 rounded bars of heights `5.dp, 8.dp, 11.dp, 14.dp`, width `2.5.dp`, colored `primary` (or `onPrimary` on selected pill) for `index < strength` and `outline` (or `onPrimary.copy(alpha = 0.38f)`) otherwise.
- **Settings Row Inset Divider**: Place `HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)` inside the text `Column` or with `padding(start = 52.dp)` so it aligns directly under the title text, mirroring the component sheet.
