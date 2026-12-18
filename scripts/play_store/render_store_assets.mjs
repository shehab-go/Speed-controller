#!/usr/bin/env node
/**
 * Borderless Play Store Visual Asset Renderer (Zero external npm dependencies).
 * Uses a single Headless Chrome/Edge instance via Chrome DevTools Protocol (Node 24 built-in WebSocket)
 * to render:
 *   - 7 localized Phone Screenshots (1080x1920 PNG) per locale
 *   - 1 localized Feature Graphic (1024x500 PNG) per locale
 *
 * Preserves the exact visual DNA of the first-generation store assets, upgraded to the
 * 100% borderless Speed Gauge Utility design system with bundled IBM Plex Sans Arabic + Manrope fonts.
 *
 * Usage:
 *   node scripts/play_store/render_store_assets.mjs                      # Render all 22 locales -> build/play_store_assets/
 *   node scripts/play_store/render_store_assets.mjs --locales=ar,en-US   # Render specific locales
 *   node scripts/play_store/render_store_assets.mjs --sync-showcase      # Also update store_assets/ar & store_assets/en
 */

import { spawn } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, "..", "..");
const LISTINGS_DIR = path.join(ROOT, "play_store", "listings");
const CAPTURES_DIR = path.join(ROOT, "play_store", "raw_captures");
const FONTS_DIR = path.join(ROOT, "app", "src", "main", "res", "font");
const ICON_PATH = path.join(ROOT, "store_assets", "icon_play_store_512.png");
const DEFAULT_OUT_DIR = path.join(ROOT, "build", "play_store_assets");

const args = process.argv.slice(2);
const localesArg = args.find((a) => a.startsWith("--locales="))?.split("=")[1];
const outArg = args.find((a) => a.startsWith("--out="))?.split("=")[1];
const syncShowcase = args.includes("--sync-showcase");
const OUT_DIR = outArg ? path.resolve(ROOT, outArg) : DEFAULT_OUT_DIR;

function findChrome() {
  const envBin = process.env.CHROME_PATH || process.env.CHROMIUM_PATH;
  if (envBin && fs.existsSync(envBin)) return envBin;
  const candidates = [
    "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
    "C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe",
    "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe",
    "C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe",
    "/usr/bin/google-chrome",
    "/usr/bin/google-chrome-stable",
    "/usr/bin/chromium",
    "/usr/bin/chromium-browser",
  ];
  for (const c of candidates) {
    if (fs.existsSync(c)) return c;
  }
  throw new Error("Chrome/Chromium/Edge executable not found. Set CHROME_PATH.");
}

function toDataUri(filePath, mime) {
  const buf = fs.readFileSync(filePath);
  return `data:${mime};base64,${buf.toString("base64")}`;
}

const FONT_CSS = `
@font-face {
  font-family: 'IBMPlexArabic';
  src: url('${toDataUri(path.join(FONTS_DIR, "ibm_plex_sans_arabic_regular.ttf"), "font/ttf")}') format('truetype');
  font-weight: 400;
}
@font-face {
  font-family: 'IBMPlexArabic';
  src: url('${toDataUri(path.join(FONTS_DIR, "ibm_plex_sans_arabic_medium.ttf"), "font/ttf")}') format('truetype');
  font-weight: 500;
}
@font-face {
  font-family: 'IBMPlexArabic';
  src: url('${toDataUri(path.join(FONTS_DIR, "ibm_plex_sans_arabic_semibold.ttf"), "font/ttf")}') format('truetype');
  font-weight: 600;
}
@font-face {
  font-family: 'IBMPlexArabic';
  src: url('${toDataUri(path.join(FONTS_DIR, "ibm_plex_sans_arabic_bold.ttf"), "font/ttf")}') format('truetype');
  font-weight: 700 800;
}
@font-face {
  font-family: 'ManropeApp';
  src: url('${toDataUri(path.join(FONTS_DIR, "manrope.ttf"), "font/ttf")}') format('truetype');
  font-weight: 400 800;
}
`;

const ICON_DATA_URI = toDataUri(ICON_PATH, "image/png");

function esc(str) {
  return String(str ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function fontStackFor(locale) {
  if (locale === "ar" || locale === "fa" || locale === "ur") {
    return "'IBMPlexArabic', 'Segoe UI', 'Noto Sans Arabic', sans-serif";
  }
  return "'ManropeApp', 'Segoe UI', 'Noto Sans', 'Noto Sans CJK SC', 'Noto Sans JP', 'Noto Sans KR', 'Noto Sans Devanagari', 'Noto Sans Bengali', 'Noto Sans Thai', sans-serif";
}

function lineHeightFor(locale) {
  if (["ar", "fa", "ur", "hi-IN", "bn-BD", "th"].includes(locale)) return "1.24";
  return "1.12";
}

const SLIDE_CONFIG = {
  "01_hero_live_gauge": {
    capture: "01_dash_top.webp",
    calloutPos: "top-float",
    accentIcon: `<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M12 14l4-4"/><path d="M3.34 19a10 10 0 1 1 17.32 0"/></svg>`,
    darkSlide: false,
  },
  "02_smart_modes": {
    capture: "02_dash_smart.webp",
    calloutPos: "side-low",
    accentIcon: `<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/></svg>`,
    darkSlide: false,
  },
  "03_per_app_control": {
    capture: "03_apps.webp",
    calloutPos: "side-mid",
    accentIcon: `<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><rect x="3" y="3" width="7" height="7" rx="2"/><rect x="14" y="3" width="7" height="7" rx="2"/><rect x="3" y="14" width="7" height="7" rx="2"/><rect x="14" y="14" width="7" height="7" rx="2"/></svg>`,
    darkSlide: false,
  },
  "04_networks_budget": {
    capture: "04_networks.webp",
    calloutPos: "side-low",
    accentIcon: `<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M5 12.55a11 11 0 0 1 14.08 0"/><path d="M1.42 9a16 16 0 0 1 21.16 0"/><path d="M8.53 16.11a6 6 0 0 1 6.95 0"/><circle cx="12" cy="20" r="1.3" fill="currentColor"/></svg>`,
    darkSlide: false,
  },
  "05_live_monitor": {
    capture: "02_dash_smart.webp",
    calloutPos: "side-mid",
    accentIcon: `<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg>`,
    darkSlide: false,
  },
  "06_settings_tile": {
    capture: "05_settings.webp",
    calloutPos: "side-low",
    accentIcon: `<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><line x1="4" y1="21" x2="4" y2="14"/><line x1="4" y1="10" x2="4" y2="3"/><line x1="12" y1="21" x2="12" y2="12"/><line x1="12" y1="8" x2="12" y2="3"/><line x1="20" y1="21" x2="20" y2="16"/><line x1="20" y1="12" x2="20" y2="3"/><line x1="1" y1="14" x2="7" y2="14"/><line x1="9" y1="8" x2="15" y2="8"/><line x1="17" y1="16" x2="23" y2="16"/></svg>`,
    darkSlide: false,
  },
  "07_global_dark_privacy": {
    capture: "06_dash_dark.webp",
    secondaryCapture: "05_settings.webp",
    calloutPos: "side-low",
    accentIcon: `<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>`,
    darkSlide: true,
  },
};

function buildSlideHtml(listing, slide, captures) {
  const cfg = SLIDE_CONFIG[slide.id] || SLIDE_CONFIG["01_hero_live_gauge"];
  const isRtl = listing.dir === "rtl";
  const fontStack = fontStackFor(listing.locale);
  const lh = lineHeightFor(listing.locale);
  const phoneSrc = captures[cfg.capture];
  const secondarySrc = cfg.secondaryCapture ? captures[cfg.secondaryCapture] : null;
  const isDark = cfg.darkSlide;

  // Dynamic font size so longer German/Russian/Indic headlines never overflow 2 lines
  const maxLineLen = Math.max((slide.titleLine1 || "").length, (slide.titleLine2 || "").length);
  const headlinePx = maxLineLen > 24 ? 62 : maxLineLen > 19 ? 68 : 74;

  const calloutSideStyle =
    cfg.calloutPos === "top-float"
      ? `top: 525px; ${isRtl ? "left: 56px;" : "right: 56px;"}`
      : cfg.calloutPos === "side-mid"
        ? `top: 1030px; ${isRtl ? "right: 52px;" : "left: 52px;"}`
        : `bottom: ${slide.cta ? "175px" : "92px"}; ${isRtl ? "left: 52px;" : "right: 52px;"}`;

  return `<!DOCTYPE html>
<html lang="${esc(listing.locale)}" dir="${esc(listing.dir)}">
<head>
<meta charset="utf-8">
<style>
${FONT_CSS}
* { box-sizing: border-box; margin: 0; padding: 0; }
html, body {
  width: 1080px;
  height: 1920px;
  overflow: hidden;
  font-family: ${fontStack};
  background: ${
    isDark
      ? "radial-gradient(circle at 50% 10%, rgba(242,92,25,0.22) 0%, rgba(16,19,26,0) 48%), linear-gradient(180deg, #131722 0%, #0E1119 100%)"
      : "radial-gradient(circle at 50% 8%, rgba(242,92,25,0.14) 0%, rgba(250,250,251,0) 46%), linear-gradient(180deg, #FFFBF8 0%, #F4F5F8 100%)"
  };
  color: ${isDark ? "#F5F7FA" : "#14171F"};
  position: relative;
}

/* Concentric Speedometer Arcs (signature first-gen DNA, completely borderless) */
.ring {
  position: absolute;
  left: 50%;
  top: 1080px;
  transform: translate(-50%, -50%);
  border-radius: 50%;
  border: 2.5px dashed ${isDark ? "rgba(255,149,96,0.13)" : "rgba(242,92,25,0.12)"};
  pointer-events: none;
}
.ring.r1 { width: 820px; height: 820px; }
.ring.r2 { width: 1060px; height: 1060px; opacity: 0.72; }
.ring.r3 { width: 1320px; height: 1320px; opacity: 0.45; }

.header {
  position: relative;
  z-index: 5;
  padding: 78px 64px 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
}

.top-badge {
  display: inline-flex;
  align-items: center;
  gap: 12px;
  padding: 13px 28px;
  border-radius: 999px;
  background: ${isDark ? "rgba(242,92,25,0.18)" : "rgba(242,92,25,0.10)"};
  color: ${isDark ? "#FF9B6A" : "#D94D12"};
  font-size: 25px;
  font-weight: 700;
  box-shadow: ${isDark ? "0 10px 28px rgba(0,0,0,0.35)" : "0 8px 24px rgba(242,92,25,0.09)"};
  margin-bottom: 30px;
}
.top-badge .dot {
  width: 11px;
  height: 11px;
  border-radius: 50%;
  background: #F25C19;
  box-shadow: 0 0 12px rgba(242,92,25,0.7);
}

.headline {
  font-size: ${headlinePx}px;
  font-weight: 800;
  line-height: ${lh};
  letter-spacing: ${isRtl ? "0" : "-1.2px"};
  max-width: 960px;
}
.headline .line1 {
  display: block;
  color: ${isDark ? "#FFFFFF" : "#14171F"};
}
.headline .line2 {
  display: block;
  color: ${isDark ? "#FF7A3D" : "#F25C19"};
  margin-top: 6px;
}

.subtitle {
  margin-top: 22px;
  font-size: 29px;
  font-weight: 500;
  line-height: 1.42;
  color: ${isDark ? "#A4AEC0" : "#5A6270"};
  max-width: 880px;
}

/* Secondary peeking phone for Slide 7 Dark + Light comparison */
.phone-back {
  position: absolute;
  top: 590px;
  ${isRtl ? "left: 78px;" : "right: 78px;"}
  width: 540px;
  border-radius: 54px;
  background: #1B1F2A;
  padding: 15px;
  transform: rotate(${isRtl ? "-7deg" : "7deg"});
  box-shadow: 0 36px 90px rgba(0,0,0,0.55);
  z-index: 3;
  opacity: 0.92;
}
.phone-back img {
  display: block;
  width: 100%;
  border-radius: 41px;
}

/* Primary realistic phone chassis (zero outer border, soft multi-layer shadow) */
.phone-stage {
  position: absolute;
  top: ${slide.cta ? "495px" : "510px"};
  left: ${secondarySrc ? (isRtl ? "58%" : "42%") : "50%"};
  transform: translateX(-50%);
  width: ${secondarySrc ? "585px" : "642px"};
  border-radius: 60px;
  background: #14171F;
  padding: 16px;
  box-shadow: ${
    isDark
      ? "0 44px 110px rgba(0,0,0,0.72), 0 12px 36px rgba(242,92,25,0.16)"
      : "0 42px 96px rgba(20,23,31,0.22), 0 12px 30px rgba(242,92,25,0.10)"
  };
  z-index: 4;
}
.phone-screen {
  position: relative;
  width: 100%;
  border-radius: 46px;
  overflow: hidden;
  background: ${isDark ? "#12151C" : "#FAFAFB"};
}
.phone-screen img {
  display: block;
  width: 100%;
  height: auto;
}
.camera-dot {
  position: absolute;
  top: 14px;
  left: 50%;
  transform: translateX(-50%);
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: #0B0D12;
  z-index: 10;
}

/* Borderless Floating Magnified Callout Card */
.callout {
  position: absolute;
  ${calloutSideStyle}
  z-index: 8;
  min-width: 390px;
  max-width: 470px;
  padding: 24px 28px;
  border-radius: 32px;
  background: ${isDark ? "rgba(30,35,48,0.96)" : "rgba(255,255,255,0.97)"};
  box-shadow: ${
    isDark
      ? "0 28px 70px rgba(0,0,0,0.65), 0 8px 24px rgba(242,92,25,0.16)"
      : "0 28px 66px rgba(20,23,31,0.15), 0 8px 22px rgba(242,92,25,0.09)"
  };
  display: flex;
  align-items: center;
  gap: 20px;
}
.callout-icon {
  width: 64px;
  height: 64px;
  border-radius: 22px;
  background: ${isDark ? "rgba(242,92,25,0.20)" : "rgba(242,92,25,0.12)"};
  color: ${isDark ? "#FF844B" : "#F25C19"};
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.callout-text {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.callout-title {
  font-size: 22px;
  font-weight: 700;
  color: ${isDark ? "#A4AEC0" : "#646C7C"};
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.callout-value {
  font-size: 32px;
  font-weight: 800;
  color: ${isDark ? "#FFFFFF" : "#14171F"};
  line-height: 1.18;
  unicode-bidi: isolate;
}
.callout-sub {
  font-size: 20px;
  font-weight: 600;
  color: ${isDark ? "#FF9560" : "#F25C19"};
}

/* Optional Hero Bottom CTA Pill (Slide 1 signature touch) */
.bottom-cta {
  position: absolute;
  bottom: 58px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 9;
  display: inline-flex;
  align-items: center;
  gap: 12px;
  padding: 22px 46px;
  border-radius: 999px;
  background: linear-gradient(135deg, #FF6E2E 0%, #E84E10 100%);
  color: #FFFFFF;
  font-size: 30px;
  font-weight: 800;
  white-space: nowrap;
  box-shadow: 0 20px 44px rgba(242,92,25,0.38);
}
</style>
</head>
<body>
  <div class="ring r1"></div>
  <div class="ring r2"></div>
  <div class="ring r3"></div>

  <div class="header">
    <div class="top-badge">
      <span class="dot"></span>
      <span>${esc(slide.badge)}</span>
    </div>
    <h1 class="headline">
      <span class="line1">${esc(slide.titleLine1)}</span>
      <span class="line2">${esc(slide.titleLine2)}</span>
    </h1>
    <p class="subtitle">${esc(slide.subtitle)}</p>
  </div>

  ${
    secondarySrc
      ? `<div class="phone-back"><img src="${secondarySrc}" alt=""></div>`
      : ""
  }

  <div class="phone-stage">
    <div class="phone-screen">
      <div class="camera-dot"></div>
      <img src="${phoneSrc}" alt="">
    </div>
  </div>

  <div class="callout">
    <div class="callout-icon">${cfg.accentIcon}</div>
    <div class="callout-text">
      <div class="callout-title">${esc(slide.calloutTitle)}</div>
      <div class="callout-value"${
        /[0-9→←∞]/.test(slide.calloutValue || "") && !/[\u0600-\u06FF]/.test(slide.calloutValue || "")
          ? ' dir="ltr"'
          : ""
      }>${esc(slide.calloutValue)}</div>
      <div class="callout-sub">${esc(slide.calloutSub)}</div>
    </div>
  </div>

  ${
    slide.cta
      ? `<div class="bottom-cta">
           <svg width="26" height="26" viewBox="0 0 24 24" fill="currentColor"><polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/></svg>
           <span>${esc(slide.cta)}</span>
         </div>`
      : ""
  }
</body>
</html>`;
}

function buildFeatureGraphicHtml(listing, captures) {
  const isRtl = listing.dir === "rtl";
  const fontStack = fontStackFor(listing.locale);
  const lh = lineHeightFor(listing.locale);
  const fg = listing.featureGraphic;
  const maxLen = Math.max((fg.headlineLine1 || "").length, (fg.headlineLine2 || "").length);
  const hPx = maxLen > 20 ? 44 : maxLen > 16 ? 48 : 54;

  return `<!DOCTYPE html>
<html lang="${esc(listing.locale)}" dir="${esc(listing.dir)}">
<head>
<meta charset="utf-8">
<style>
${FONT_CSS}
* { box-sizing: border-box; margin: 0; padding: 0; }
html, body {
  width: 1024px;
  height: 500px;
  overflow: hidden;
  font-family: ${fontStack};
  background: radial-gradient(circle at ${isRtl ? "24%" : "76%"} 50%, rgba(242,92,25,0.28) 0%, rgba(15,18,26,0) 56%),
              linear-gradient(135deg, #161A24 0%, #0D1017 100%);
  color: #FFFFFF;
  position: relative;
}
.ring {
  position: absolute;
  top: 250px;
  ${isRtl ? "left: 235px;" : "right: 235px;"}
  transform: translate(${isRtl ? "-50%" : "50%"}, -50%);
  border-radius: 50%;
  border: 1.5px dashed rgba(255,140,82,0.18);
}
.ring.r1 { width: 420px; height: 420px; }
.ring.r2 { width: 580px; height: 580px; opacity: 0.65; }

.phone-wrap {
  position: absolute;
  top: 26px;
  ${isRtl ? "left: 56px;" : "right: 56px;"}
  width: 288px;
  border-radius: 38px;
  background: #1B202C;
  padding: 10px;
  transform: rotate(${isRtl ? "-6deg" : "6deg"});
  box-shadow: 0 28px 70px rgba(0,0,0,0.65), 0 0 40px rgba(242,92,25,0.20);
}
.phone-wrap img {
  display: block;
  width: 100%;
  border-radius: 30px;
}

.copy {
  position: absolute;
  top: 0;
  bottom: 0;
  ${isRtl ? "right: 54px; left: 385px;" : "left: 54px; right: 385px;"}
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: flex-start;
  gap: 20px;
}

.brand-row {
  display: flex;
  align-items: center;
  gap: 16px;
}
.app-icon {
  width: 68px;
  height: 68px;
  border-radius: 18px;
  box-shadow: 0 12px 30px rgba(242,92,25,0.42);
}
.badge {
  padding: 10px 20px;
  border-radius: 999px;
  background: rgba(242,92,25,0.18);
  color: #FF9C6E;
  font-size: 19px;
  font-weight: 700;
}

.fg-headline {
  font-size: ${hPx}px;
  font-weight: 800;
  line-height: ${lh};
}
.fg-headline .l1 { display: block; color: #FFFFFF; }
.fg-headline .l2 { display: block; color: #FF6E2E; margin-top: 4px; }

.pills {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 18px;
  border-radius: 999px;
  background: rgba(255,255,255,0.08);
  color: #E7ECF5;
  font-size: 17px;
  font-weight: 700;
}
.pill .pdot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #F25C19;
}
</style>
</head>
<body>
  <div class="ring r1"></div>
  <div class="ring r2"></div>
  <div class="phone-wrap">
    <img src="${captures["01_dash_top.webp"]}" alt="">
  </div>
  <div class="copy">
    <div class="brand-row">
      <img class="app-icon" src="${ICON_DATA_URI}" alt="">
      <div class="badge">${esc(fg.badge)}</div>
    </div>
    <div class="fg-headline">
      <span class="l1">${esc(fg.headlineLine1)}</span>
      <span class="l2">${esc(fg.headlineLine2)}</span>
    </div>
    <div class="pills">
      ${(fg.pills || [])
        .slice(0, 3)
        .map((p) => `<span class="pill"><span class="pdot"></span>${esc(p)}</span>`)
        .join("")}
    </div>
  </div>
</body>
</html>`;
}

async function launchCdpBrowser() {
  const chromeBin = findChrome();
  const proc = spawn(
    chromeBin,
    [
      "--headless=new",
      "--remote-debugging-port=0",
      "--disable-gpu",
      "--no-sandbox",
      "--disable-dev-shm-usage",
      "--hide-scrollbars",
      "--force-device-scale-factor=1",
      "about:blank",
    ],
    { stdio: ["ignore", "pipe", "pipe"] }
  );

  const wsUrl = await new Promise((resolve, reject) => {
    let stderr = "";
    const timer = setTimeout(() => reject(new Error(`Chrome startup timeout. stderr=${stderr}`)), 20000);
    proc.stderr.on("data", (chunk) => {
      stderr += chunk.toString();
      const match = stderr.match(/DevTools listening on (ws:\/\/[^\s]+)/);
      if (match) {
        clearTimeout(timer);
        resolve(match[1]);
      }
    });
    proc.on("exit", (code) => {
      clearTimeout(timer);
      reject(new Error(`Chrome exited prematurely (${code}): ${stderr}`));
    });
  });

  // Fetch first page target WebSocket URL
  const port = new URL(wsUrl).port;
  const targets = await fetch(`http://127.0.0.1:${port}/json/list`).then((r) => r.json());
  const pageTarget = targets.find((t) => t.type === "page") || targets[0];
  if (!pageTarget?.webSocketDebuggerUrl) {
    throw new Error("Could not locate Chrome page target WebSocket URL");
  }

  const ws = new WebSocket(pageTarget.webSocketDebuggerUrl);
  await new Promise((res, rej) => {
    ws.addEventListener("open", res, { once: true });
    ws.addEventListener("error", rej, { once: true });
  });

  let nextId = 1;
  const pending = new Map();
  ws.addEventListener("message", (evt) => {
    const msg = JSON.parse(evt.data);
    if (msg.id && pending.has(msg.id)) {
      const { resolve, reject } = pending.get(msg.id);
      pending.delete(msg.id);
      if (msg.error) reject(new Error(msg.error.message));
      else resolve(msg.result);
    }
  });

  function send(method, params = {}) {
    const id = nextId++;
    return new Promise((resolve, reject) => {
      pending.set(id, { resolve, reject });
      ws.send(JSON.stringify({ id, method, params }));
    });
  }

  await send("Page.enable");
  const { frameTree } = await send("Page.getFrameTree");
  const frameId = frameTree.frame.id;

  return {
    async renderPng(html, width, height, destPath) {
      await send("Emulation.setDeviceMetricsOverride", {
        width,
        height,
        deviceScaleFactor: 1,
        mobile: false,
      });
      await send("Page.setDocumentContent", { frameId, html });
      await send("Runtime.evaluate", {
        expression: `Promise.all([
          document.fonts.ready,
          ...Array.from(document.images).map(img => img.complete ? Promise.resolve() : new Promise(r => { img.onload = r; img.onerror = r; }))
        ]).then(() => new Promise(r => requestAnimationFrame(() => requestAnimationFrame(r))))`,
        awaitPromise: true,
      });
      const { data } = await send("Page.captureScreenshot", {
        format: "png",
        clip: { x: 0, y: 0, width, height, scale: 1 },
      });
      fs.mkdirSync(path.dirname(destPath), { recursive: true });
      fs.writeFileSync(destPath, Buffer.from(data, "base64"));
    },
    close() {
      try {
        ws.close();
      } catch {}
      try {
        proc.kill();
      } catch {}
    },
  };
}

async function main() {
  const allListingFiles = fs
    .readdirSync(LISTINGS_DIR)
    .filter((f) => f.endsWith(".json"))
    .sort();
  const filterSet = localesArg ? new Set(localesArg.split(",").map((s) => s.trim())) : null;
  const targetFiles = allListingFiles.filter(
    (f) => !filterSet || filterSet.has(f.replace(/\.json$/, ""))
  );

  if (targetFiles.length === 0) {
    throw new Error("No listing JSON files found to render.");
  }

  const t0 = Date.now();
  const browser = await launchCdpBrowser();
  let totalImages = 0;

  try {
    for (const file of targetFiles) {
      const listing = JSON.parse(fs.readFileSync(path.join(LISTINGS_DIR, file), "utf8"));
      const locale = listing.locale;
      const capDir = path.join(CAPTURES_DIR, locale);
      if (!fs.existsSync(capDir)) {
        throw new Error(`Missing raw captures for ${locale} in ${capDir}`);
      }
      const captures = {};
      for (const name of fs.readdirSync(capDir)) {
        if (name.endsWith(".webp")) {
          captures[name] = toDataUri(path.join(capDir, name), "image/webp");
        }
      }

      const outLocaleDir = path.join(OUT_DIR, locale);
      const screenshotsDir = path.join(outLocaleDir, "phoneScreenshots");
      fs.mkdirSync(screenshotsDir, { recursive: true });

      // 1. Render 7 Phone Screenshots (1080x1920)
      for (const slide of listing.slides) {
        const html = buildSlideHtml(listing, slide, captures);
        await browser.renderPng(html, 1080, 1920, path.join(screenshotsDir, `${slide.id}.png`));
        totalImages++;
      }

      // 2. Render Feature Graphic (1024x500)
      const fgHtml = buildFeatureGraphicHtml(listing, captures);
      await browser.renderPng(fgHtml, 1024, 500, path.join(outLocaleDir, "featureGraphic.png"));
      totalImages++;

      // Optional: sync AR & EN showcase folder inside repo (store_assets/ar & store_assets/en)
      if (syncShowcase && (locale === "ar" || locale === "en-US")) {
        const showcaseFolder = locale === "ar" ? "ar" : "en";
        const dst = path.join(ROOT, "store_assets", showcaseFolder);
        fs.mkdirSync(dst, { recursive: true });
        for (const f of fs.readdirSync(dst)) {
          if (f.endsWith(".png")) fs.unlinkSync(path.join(dst, f));
        }
        for (const slide of listing.slides) {
          fs.copyFileSync(
            path.join(screenshotsDir, `${slide.id}.png`),
            path.join(dst, `${slide.id}.png`)
          );
        }
        fs.copyFileSync(
          path.join(outLocaleDir, "featureGraphic.png"),
          path.join(dst, `feature_graphic_${showcaseFolder}.png`)
        );
      }

      console.log(`Rendered ${locale} (7 slides + featureGraphic)`);
    }
  } finally {
    browser.close();
  }

  console.log(`Done! Rendered ${totalImages} PNGs across ${targetFiles.length} locales in ${((Date.now() - t0) / 1000).toFixed(1)}s -> ${OUT_DIR}`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
