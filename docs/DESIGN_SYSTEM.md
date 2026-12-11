# Design System — Speed Gauge Utility

Speed Control VPN uses a bespoke Material 3 visual language called **Speed Gauge Utility**, built for instant readability, tactile physicality, and seamless Light/Dark + LTR/RTL parity.

---

## 1. Visual Language & Color Tokens

Defined in `app/src/main/java/com/shehabgo/speedinternet/ui/theme/`:

| Token Role | Light Mode | Dark Mode | Purpose |
| --- | --- | --- | --- |
| **Signature Tangerine (`primary`)** | `#F26422` | `#FF7838` | Active speedometer arc, raised power orb, active pills & switches |
| **Porcelain / Obsidian Canvas (`background`)** | `#F7F8FA` | `#0F1218` | Calm utility canvas that elevates floating white/slate cards |
| **Elevated Surface (`surface`)** | `#FFFFFF` | `#171C26` | Metric cards, stepper container, profile cards, and sheets |
| **Primary Ink (`onSurface`)** | `#11141C` | `#F4F6FB` | High-contrast tabular speed readouts and headings |
| **Muted Label (`onSurfaceVariant`)** | `#646D82` | `#9CA6BA` | Secondary captions, limits, and metadata |

---

## 2. Core Signature Components

- **Non-Linear `0–100 Mbps` Speedometer (`SpeedGaugeComponents.kt`):**
  - Maps low speeds (`0 → 1 → 5 → 10 Mbps`) across generous angular space so everyday throttling caps (`300 Kbps`, `1 Mbps`, `4 Mbps`) show unmistakable needle movement while still scaling up to `100 Mbps`.
- **Raised `ConcentricPowerOrb` (`SpeedAppScaffold.kt` & `DsComponents.kt`):**
  - Enlarged `70dp` tactile power orb protruding `18dp` above the bottom bar hairline, serving as the single unambiguous Start/Stop affordance across all tabs (eliminating duplicate action buttons).
- **27-Tier `TactileSpeedStepper` (`TactileSpeedStepper.kt`):**
  - Multi-scale progression tailored to real mobile bandwidth needs:
    - `300, 400, 500, 600, 700, 800, 900 Kbps` (`+100K` steps for ultra-saving chat)
    - `1, 2, 3, 4, 5, 6, 7, 8, 9, 10 Mbps` (`+1M` steps for balanced browsing & video)
    - `20, 30, 40, 50, 60, 70, 80, 90, 100 Mbps` (`+10M` steps for high-speed caps)
    - `∞ Unlimited`
  - Includes an animated RTL-safe progress track (`300K · 1M · 10M · 100M · ∞`) and contextual usage captions.
- **Unified Telemetry Sparkline (`SpeedSparklineCard`):**
  - Consolidates live throughput curve, `Active Flows` pill, and `Session Total` download/upload counters in one cohesive elevated card.

---

## 3. Accessibility, RTL & Typography

- **Typography (`Type.kt`):** Uses geometric **Manrope** (`res/font/manrope.ttf`) with tabular numerals (`tnum`) so live `0.00 → 4.01 Mbps` numbers never jitter horizontally.
- **Full Arabic RTL Parity:** Every screen, `ModalBottomSheet`, `AlertDialog`, notification action, and Quick Settings tile mirrors naturally in Arabic (`values-ar/strings.xml`) with zero truncated segmented labels.
- **Accessibility:**
  - All interactive controls meet or exceed the `48×48dp` minimum touch target size.
  - Toggle rows merge descendant semantics (`semantics(mergeDescendants = true)`) so TalkBack reads the title, caption, and switch state as a single clear control.
  - Tested up to `200%` system font scale and landscape orientation without clipped controls.
