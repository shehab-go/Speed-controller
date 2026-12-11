---
name: speed-gauge-utility
description: >-
  Apply the Speed Gauge Utility design system. A bright, tactile mobile VPN and
  network diagnostic utility featuring soft-elevated white surfaces, a concentric
  circular Start/Stop power orb, a split Download/Upload metric card, a
  non-linear 0–100 tangerine speedometer gauge, floating selector and list rows
  with 4-bar signal strength indicators and tangerine active states, compact
  tier tiles, and hairline settings rows. Use this skill when designing,
  re-theming, or building mobile speed tests, VPN controllers, bandwidth
  managers, or network telemetry apps in this visual language.
---

# Speed Gauge Utility

## When this fits

Use this system for focused mobile VPN controllers, internet speed tests, bandwidth limiters, and network diagnostic instruments. The visual language treats the phone as a bright, tactile precision tool: crisp off-white canvas, soft-elevated pure white cards, zero heavy borders, and vivid tangerine orange reserved exclusively for live telemetry, active selection, and primary actions.

## Visual signature

- **Canvas & Surfaces**: Soft cool off-white canvas (`#F7F8FA`) with pure white (`#FFFFFF`) soft-elevated floating surfaces (`0 10px 28px rgba(17, 24, 39, 0.055)`), generous `15–20px` corners, and subtle `#ECEEF2` hairlines only where needed (inside split cards, list dividers, and row trailing dividers).
- **Primary Accent**: Vivid tangerine orange (`#F26422`) used purposefully for:
  - Active circular **Stop** power orb (`#F26422` fill + white icon/label) and idle **Start** icon/label on white orb
  - Active speedometer progress arc and tapered needle
  - Directional arrow icons inside soft peach (`#FFF0E8`) square badges
  - Selected server/profile row pills (`#F26422` fill + white text & white signal bars)
  - Active signal strength bars, settings leading outline icons, and full-width primary CTA pills (`Start Test`, `Try Again`, `Go Premium`)
- **Ink & Contrast**: Crisp deep ink (`#111318`) for active figures, titles, and reached gauge ticks; neutral cool grey (`#9AA1AE`) for idle `0.00` placeholders, unreached ticks, captions, and secondary utility icons.
- **Typography**: Clean geometric sans-serif (`Plus Jakarta Sans` / `Inter` / system sans fallback) with tabular numerals (`tnum`) on all speed readouts and pricing/tier numbers so live updates never jitter.

## Core Component Kit

Reference visual sheet: [ref_05_components.png](./resources/ref_05_components.png)

1. **Top Utility Squircle Buttons**: Symmetric `46×46px` (`15px` radius) floating white squircles with soft ambient shadow and muted `#9AA1AE` `1.8px` stroke icons (back `<`, grid, history book, settings).
2. **Concentric Power Start / Stop Orb**: Large circular button (`116–128px`) with a delicate concentric inner ring (`~9px` inset).
   - **Start (Idle)**: White `#FFFFFF` orb, soft shadow, faint `#ECEEF2` inner ring, tangerine `#F26422` power icon + `Start`.
   - **Stop (Active)**: Vivid tangerine `#F26422` orb, warm orange glow shadow, subtle `rgba(255,255,255,0.22)` inner ring, white `#FFFFFF` power icon + `Stop`.
3. **Split Download / Upload Metric Card**: Single `20px`-rounded white card split by a `1px` vertical `#ECEEF2` divider. Top row pairs bold label + soft peach `#FFF0E8` (`8px` radius) directional badge (`↓` / `↑`); bottom row displays tabular speed (`0.00 mb/s` muted when idle, `10.45 mb/s` / `20.45 mb/s` deep ink when active/complete).
4. **Non-Linear Radial Speedometer (`0–100`)**: `240°` horseshoe gauge (`150°` to `390°`) with flat-ended `26px` track (`#EFF0F3` resting, `#F26422` active sweep), evenly spaced non-linear ticks (`0, 1, 5, 10, 20, 30, 50, 75, 100`), tapered orange needle, and elevated white circular pivot cap.
5. **Floating Server / Profile Row Pills**: `54px` height, `16px` radius. Leading circular icon/flag (`24px`), bold label, trailing **4-bar signal strength indicator** (1–4 tangerine bars vs muted grey), `1px` vertical hairline, and trailing chevron `>` or crown badge.
   - **Selected State**: Entire pill turns solid tangerine `#F26422` with crisp white text, white active signal bars, translucent white inactive bars/divider, and white chevron.
   - **Collapsed Dropdown Trigger**: White pill with leading circular badge, bold label, and trailing chevron `^` (opens a styled in-system sheet/list, never an unstyled OS select).
6. **Compact Tier / Summary Tiles**: Floating `18px`-rounded white cards centering a bold primary value (`$0.99` / `4 Mbps`) above a muted caption (`Daily` / `Data Saver`).
7. **Settings Hairline Rows**: Flat rows on the canvas with a leading tangerine outline icon (`22px`, `#F26422`), stacked bold `Label` + muted `Caption`, trailing muted chevron `>`, and an inset bottom hairline divider aligned beneath the text column.
8. **Primary & Compact Pill CTAs**: Full-width (`54px` height, `16px` radius) or compact (`44px` height, `14px` radius, e.g., `Go Premium`) `#F26422` pills with `#FFFFFF` SemiBold text and soft warm shadow (`0 10px 24px rgba(242,100,34,0.28)`).

## Four-State Diagnostic Flow

Always design and verify all four telemetry states:

1. **Idle / Ready** ([ref_01_idle.png](./resources/ref_01_idle.png)): Muted `0.00 mb/s` top metrics; gauge resting at `0`; location selector and `Start Test` CTA visible.
2. **Connecting** ([ref_02_connecting.png](./resources/ref_02_connecting.png)): Bottom selector and CTA smoothly hide/disable to prevent double-taps; centered tracked uppercase `CONNECTING` status caption appears below the gauge.
3. **Active Measuring** ([ref_03_measuring.png](./resources/ref_03_measuring.png)): Orange arc fills live; passed scale numbers turn `#111318`; below the pivot cap show large tabular readout (`20.45`), uppercase unit (`MB/S`), and soft peach directional badge (`↓` or `↑`).
4. **Completed / Result** ([ref_04_result.png](./resources/ref_04_result.png)): Needle settles back to `0`; top split card locks in dark bold Download and Upload results; selector returns; CTA becomes `Try Again`.

Also cover **Error** (actionable retry banner preserving user selection) and **Empty/Offline** states.

## Reference Files

- Design tokens (light + dark parity): [tokens.css](./tokens.css)
- Interactive visual specimen (4-state gauge + component kit): [preview.html](./preview.html) & [preview.css](./preview.css)
- Detailed component anatomy, signal bars & gauge math: [states-and-components.md](./references/states-and-components.md)
- Android Jetpack Compose & Material 3 mapping: [compose-mapping.md](./references/compose-mapping.md)
- Reference UI screenshots & component sheet: [resources/](./resources/)

## Apply the System

1. Map [tokens.css](./tokens.css) into the target project's existing theme tokens rather than creating a parallel theme. For Android Compose apps, use [compose-mapping.md](./references/compose-mapping.md).
2. Open [preview.html](./preview.html) and [states-and-components.md](./references/states-and-components.md) to verify geometry, concentric orb proportions, signal-bar row states, and non-linear gauge interpolation.
3. Preserve all existing business logic, navigation destinations, permissions, dark-mode parity, RTL mirroring, `>= 48dp`/`44px` touch targets, and system text scaling up to 200%.

## Verify the Result

1. Inspect rendered output at standard phone size (`~390–412dp` width) and narrow/scaled viewports (`320dp` width or elevated font scale).
2. Exercise all four diagnostic states (`Idle` -> `Connecting` -> `Measuring` -> `Completed`), selected vs. unselected pill rows, Start vs. Stop power orb, dropdown dismissal, and error/retry paths.
3. Confirm WCAG AA contrast on white, off-white, soft peach, tangerine orange, and dark-mode equivalents, plus clean safe-area inset handling.
