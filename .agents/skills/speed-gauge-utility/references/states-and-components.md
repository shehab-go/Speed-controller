# Speed Gauge Utility — Components, Gauge Math & State Specification

## 1. Component Kit Anatomy

### A. Top Utility Squircle Buttons
- **Placement**: Symmetric start/end alignment (`padding: 0 20px`), safely below system status bar insets.
- **Dimensions**: `46×46px` visual squircle (`>= 48dp` accessible touch target on Android).
- **Shape & Surface**: `15px` corner radius (`--sg-radius-icon-btn`), `#FFFFFF` surface, `--sg-shadow-icon-btn`, zero border.
- **Icons**: `20–22px` clean `1.8px` rounded-stroke icons (back chevron `<`, 4-square grid, open book/history, gear, crown, gift, lifebuoy, speedometer) in `--sg-ink-muted` (`#9AA1AE`).

### B. Concentric Power Start / Stop Orb
- **Dimensions**: `116–128px` outer circle; inner concentric ring inset by `9–10px` (`1.5px` stroke).
- **Start (Idle) State**:
  - Outer fill: `#FFFFFF`, ambient shadow `0 12px 32px rgba(17, 24, 39, 0.08)`.
  - Inner concentric ring: `#ECEEF2` (`1.5px`).
  - Center stack: `24px` power icon + `Start` (`14px` SemiBold) in `#F26422`.
- **Stop (Active) State**:
  - Outer fill: `#F26422`, warm glow shadow `0 14px 30px rgba(242, 100, 34, 0.34)`.
  - Inner concentric ring: `rgba(255, 255, 255, 0.24)` (`1.5px`).
  - Center stack: `24px` power icon + `Stop` (`14px` SemiBold) in `#FFFFFF`.
- **Transitioning State**: Disable taps (`enabled = false`) and animate the inner concentric ring or render an inline spinner to prevent double-clicks.

### C. Split Download / Upload Metric Card
- **Container**: Unified `#FFFFFF` card, `20px` radius, `--sg-shadow-card`.
- **Layout**: Two equal columns divided by a `1px` vertical `--sg-divider` (`#ECEEF2`) rule.
- **Per-Column Structure**:
  - Top row: `Download` / `Upload` (`15px` SemiBold `#111318`) left-aligned + soft peach badge (`28×28px`, `8px` radius, `#FFF0E8`) holding a `15px` `#F26422` directional arrow (`↓` / `↑`).
  - Bottom row: Tabular numeric readout (`28px` Bold, `tnum`, `-0.03em` tracking) + `mb/s` (`14px` SemiBold).
  - Idle / empty value (`0.00 mb/s`) uses `--sg-ink-muted` (`#9AA1AE`); active/completed values (`10.45 mb/s`, `20.45 mb/s`) switch to `--sg-ink` (`#111318`).

### D. Radial Speedometer Gauge (`0 – 100`)
- **Geometry**:
  - Arc span: `240°` horseshoe starting at `150°` (`0`) and ending at `390°` (`100`), with `270°` (12 o'clock) aligned to `20`.
  - Track width: `24–28px`, flat (`butt`) stroke caps (`#EFF0F3` resting track, `#F26422` active progress sweep).
- **Non-Linear Scale Mapping**:
  Nine ticks spaced every `30°` so lower speeds retain high visual precision:

  | Tick Value | Arc Fraction | Angle (deg) |
  | :--------- | :----------- | :---------- |
  | `0`        | `0.000`      | `150°`      |
  | `1`        | `0.125`      | `180°`      |
  | `5`        | `0.250`      | `210°`      |
  | `10`       | `0.375`      | `240°`      |
  | `20`       | `0.500`      | `270°` (top center) |
  | `30`       | `0.625`      | `300°`      |
  | `50`       | `0.750`      | `330°`      |
  | `75`       | `0.875`      | `360°`      |
  | `100`      | `1.000`      | `390°`      |

  Piecewise linear interpolation between adjacent ticks `[t_i, t_{i+1}]`:
  ```text
  fraction = (i + (v - t_i) / (t_{i+1} - t_i)) / 8
  sweepAngle = 240 * clamp(fraction, 0, 1)
  ```
- **Needle & Pivot**: Tapered `#F26422` triangle anchored at the gauge center, topped by a `24–26px` elevated `#FFFFFF` circular pivot cap (`--sg-shadow-pivot`).
- **Tick Color Shift**: Ticks `<= liveValue` render in `#111318` Bold; unreached ticks remain `#9AA1AE` Medium.

### E. Floating Server / Profile Row Pills & Signal Bars
- **Container**: Full-width pill (`min-height: 54px`, `16px` radius, horizontal padding `14–16px`).
- **Anatomy**:
  1. Leading `24px` circular flag / icon badge.
  2. Primary label (`15–16px` SemiBold, single-line ellipsis).
  3. Trailing **4-bar ascending signal meter** (bar heights `5px, 8px, 11px, 14px`, width `2.5px`, gap `2.5px`, rounded tops):
     - On resting white row: filled bars `#F26422`, unfilled bars `#D8DCE4`.
     - On selected tangerine row: filled bars `#FFFFFF`, unfilled bars `rgba(255, 255, 255, 0.38)`.
  4. Subtle vertical hairline divider (`1px × 20px`): `#ECEEF2` on white row, `rgba(255,255,255,0.28)` on tangerine row.
  5. Trailing affordance: chevron `>` (standard) or crown icon (premium/featured) in `#9AA1AE` / `#F26422` (resting) or `#FFFFFF` (selected).
- **Selected State**: Container background switches from `#FFFFFF` (`--sg-shadow-card`) to `#F26422` (`--sg-shadow-cta`), text and trailing icons switch to `#FFFFFF`.
- **Dropdown Trigger Variant**: White pill with leading circular icon/flag, bold label, and trailing chevron `^` (omitting signal bars and divider).

### F. Compact Tier Tiles, Compact CTA & Settings Hairline Rows
- **Compact Tier / Summary Tile**: White elevated card (`18px` radius, `padding: 16px 20px`), centered bold primary value (`16–18px` `#111318`, e.g., `$0.99` or `4 Mbps`) above a muted caption (`12–13px` `#9AA1AE`, e.g., `Daily`).
- **Compact Pill CTA**: `44px` height (`>= 48dp` touch target), `14px` radius, `#F26422` fill, `#FFFFFF` leading icon + SemiBold label (`Go Premium`), subtle orange shadow.
- **Settings Hairline Row**: Transparent/flat row on `#F7F8FA` canvas (`min-height: 60px`), leading `22px` `#F26422` outline icon (top-aligned with label), stacked `Label` (`15–16px` SemiBold `#111318`) + `Caption` (`13px` `#8E95A2`), trailing muted chevron `>`, and a `1px` `#E8EBF0` bottom divider inset to align with the text start edge.

## 2. Four-State Diagnostic Transition Matrix

| Element | 1. Idle | 2. Connecting | 3. Measuring | 4. Completed |
| :--- | :--- | :--- | :--- | :--- |
| **Download Metric** | `0.00 mb/s` (muted) | `0.00 mb/s` (muted) | `0.00 mb/s` (or live) | `20.45 mb/s` (ink) |
| **Upload Metric** | `0.00 mb/s` (muted) | `0.00 mb/s` (muted) | `0.00 mb/s` (muted) | `19.30 mb/s` (ink) |
| **Gauge Arc** | Empty (`0°`) | Empty (`0°`) | Active orange sweep | Empty (`0°`) |
| **Needle Angle** | `150°` (`0`) | `150°` (`0`) | Animated to live value | Smooth settle to `150°` |
| **Below-Gauge Slot** | Empty | `CONNECTING` (uppercase) | `20.45` + `MB/S` + peach badge | Empty |
| **Location Selector** | Visible | Hidden / faded out | Hidden / faded out | Visible |
| **Primary CTA** | `Start Test` | Hidden / disabled | Hidden | `Try Again` |

## 3. Accessibility & Layout Resilience

- Minimum `48dp` (`44px`) touch targets on all squircle icon buttons, rows, selector pills, and CTAs.
- Use `min-height` rather than fixed heights so text scaling up to 200% wraps cleanly without clipping.
- Pair tangerine color cues with explicit text/icon semantics (`Start`/`Stop`, `CONNECTING`, signal-level content descriptions).
- Mirror chevrons, directional padding, and inset settings dividers automatically in RTL locales while keeping numeric speed strings cleanly formatted.
