# BeeSurf Browser — Matte Frosted Glass, Liquid Widgets & Core Browser Upgrades

Upgrade BeeSurf into a crisp, matte frosted-glass mobile browser matching your reference aesthetics (real-time backdrop blur with zero glossy streaks, plus optional Android 16 Liquid Glass widgets), while delivering direct BYOK Gemini & Muse/Meta AI integration, 1DM+ grade ad/popup defense, unobstructed Infinity Scroll, a clean long-press context menu, and full external app deep linking.

## User Review & Critical Decisions

> [!IMPORTANT]
> Your four Phase 1 preferences have been locked into this plan and override default fallbacks. Review the summary below before clicking Proceed.

- **Home Screen Widgets**: Start clean with Speed Dial shortcuts only; optional Liquid Glass widgets added from the `+ Widgets` gallery appear **below** the Speed Dial grid and can be reordered or removed anytime in edit mode.
- **Address Bar Editing**: Tapping the address bar automatically places the cursor at the **very end of the URL** so you can backspace or edit immediately.
- **External App Links**: Tapping web links handled by installed native apps (such as Telegram, Play Store, or YouTube) displays a **quick frosted confirmation prompt** before launching the external app; custom URI schemes (`tg://`, `market://`, `intent://`, `mailto:`, `tel:`, `upi://`) launch directly with safe fallback handling.
- **Weather Widget Location**: Uses a **manual city search picker** by default with an optional **GPS locate button** (foreground coarse location requested only if tapped), avoiding unsolicited location prompts.

---

## 1. Overview & Core Concept

- **What It Does**: Replaces BeeSurf's artificial gradient glass with genuine real-time backdrop blur powered by Chris Banes' Haze engine, adds an optional modular Liquid Glass widget shelf on the Start Page, switches the AI assistant to direct user-provided API keys for Gemini and OpenRouter (Muse/Meta AI), upgrades the WebView with multi-layer 1DM+ ad/popup blocking, dynamic Infinity Scroll bar insets, a focused long-press context menu with live link previews, and Chrome-grade deep linking.
- **Target Audience / Persona**: Power mobile browser users who want an unobtrusive, premium matte frosted aesthetic, customizable home widgets, reliable ad/redirect protection, and zero-friction web-to-app handoff.
- **Key Value**: Eliminates visual clutter (diagonal streaks, overlapping bars, failing App Check errors, cursor-at-start annoyance, and intrusive gambling pop-unders) in one cohesive upgrade while preserving all existing Web3 Wallet, Video Grabber, Downloads, Extensions, and Tab Manager workflows.

---

## 2. User Experience & Visual Design

### Key User Flows
1. **Live Matte Glass Tuning**: Open Settings → Appearance & Glass → adjust **Translucency** (`0.05`–`0.85`), **Blur** (`0dp`–`35dp`), and **Reflection** (`0.05`–`0.80`) sliders → watch the matte frosted surface, live backdrop blur, and crisp `1dp` hairline border respond immediately across Dark Obsidian and Light Frost modes.
2. **Optional Widget Shelf**: On Home, tap the new **`+ Widgets`** icon next to `+` and Edit on the Speed Dial header → browse the frosted bottom-sheet gallery → tap any of the 6 Android 16 Liquid Glass widgets to append it below Speed Dial → tap Edit to reorder widgets or tap the `X` badge to remove them.
3. **Direct BYOK AI Assistant**: Tap Gemini AI or Muse AI from the center orb → tap the **Gear icon** in the sheet header → paste your Gemini key (`AIza...`) and/or OpenRouter key (`sk-or-...`) plus custom Muse model ID (default `meta-llama/llama-3.3-70b-instruct`) → send prompts with optional active webpage context (if a key is missing, sending automatically prompts you to open AI API Settings).
4. **Unobstructed Infinity Scroll & Long-Press Menu**: Scroll down on any webpage to smoothly auto-hide top and bottom frosted bars (scroll up to reveal); top/bottom webpage padding dynamically tracks visible bar height so site headers and cookie banners are never blocked. Long-press any link or image to open a minimal matte frosted popup showing the bold URL (2–3 lines max) and exact link/image actions, including a dismissible bottom-sheet **Preview** or direct **Save image**.
5. **1DM+ Ad Shield & Deep Links**: Toggle the master AdBlocker switch in Apps & Power Tools (or Settings) to immediately activate or bypass all network, cosmetic, popup, and redirect shields with a live page reload. Tapping custom URI schemes launches the native handler directly; tapping web links with an installed native app opens a crisp frosted confirmation prompt.

### Visual Identity & Theme
- **Aesthetic Direction**: **Smooth Matte Frosted Glass** inspired directly by your first reference image—zero diagonal white reflection stripes, zero glossy shimmer sweeps, and zero heavy inner black shadows—paired with soft pill, squircle, and circular Android 16 widget silhouettes from your second reference image.
- **Color Palette & Mood**:
  - **Dark Obsidian Matte Glass**: Uniform smoky frosted base (`#141820` scaled by Translucency) over real-time blurred wallpaper/webpage with a clean `1dp` white border (`#FFFFFF` scaled by Reflection).
  - **Light Frost Matte Glass**: Uniform frosted mist base (`#F8FAFC` scaled by Translucency) over real-time blurred backdrop with a subtle crisp border (`#000000` at soft opacity / subtle white edge reflection).
  - **Accents & Status**: User-selected accent color (Periwinkle default) for active highlights, sliders, and focus cursors; crisp white typography on dark glass and slate `#0F172A` on light glass for high readability.
- **Typography & Hierarchy**: Existing bundled `Plus Jakarta Sans` for display headings, widget clocks, and clean UI copy paired with `JetBrains Mono` for URLs, API settings, and telemetry badges.
- **Component Styling & Layout**: Real-time `Haze` backdrop blur applied uniformly to search bars, URL autocomplete dropdowns, Speed Dial cards, optional widgets, floating bottom navigation capsule, popup menus, context menus, AI sheet, and snackbars. Every interactive control maintains at least `48dp` touch targets and clean edge-to-edge safe-area insets.
- **Interactive Feedback & Motion**: Smooth spring transitions for Infinity Scroll bar reveal/hide, gliding bottom navigation pill (now cleanly matte without diagonal streaks), bottom-sheet slides for the Widget Gallery and Link Preview, and subtle ripple feedback on every tap.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Real-Time Backdrop Blur Engine (`Haze` 1.6.x)**
  - *Chosen Approach*: Integrate Chris Banes' `Haze` (`haze` + `haze-materials`) with a shared `LocalHazeState` sourced from the wallpaper and live browser viewport, driving `HazeStyle` directly from the Translucency, Blur, and Reflection sliders.
  - *Why*: Delivers authentic frosted glass refraction over wallpapers and scrolling content on Android 12+ with graceful translucent fallback on older APIs, completely eliminating artificial painted streaks.
  - *Alternatives Considered*: Keeping custom Canvas gradients + `Modifier.blur()` on parent layers (rejected because it cannot selectively blur only the pixels directly underneath floating cards).

- **Decision 2: Replacing Firebase AI Logic with Direct HTTPS BYOK Clients**
  - *Chosen Approach*: Remove Firebase AI Logic and App Check dependencies/initialization completely, and send direct HTTPS POST requests via OkHttp to the Gemini REST endpoint (`gemini-2.5-flash`) and OpenRouter Chat Completions endpoint (`meta-llama/llama-3.3-70b-instruct` customizable), storing user-entered keys locally in `SharedPreferences`.
  - *Why*: Eliminates App Check 403 / invalid token failures permanently and gives full user control over both Google Gemini and Meta/OpenRouter models.
  - *Alternatives Considered*: Retaining Firebase App Check alongside fallback keys (rejected per your explicit instruction to remove Firebase AI Logic cleanly).

- **Decision 3: Multi-Layer 1DM+ Ad/Popup Shield + Safe Deep Linking**
  - *Chosen Approach*: Combine early `onPageStarted` JS anti-popup/overlay-trap neutralization, `shouldOverrideUrlLoading` / `onCreateWindow` cross-domain betting & pop-under redirect blocking (tracking genuine user gestures vs. automatic redirects), expanded `AdFilterEngine` network rules, and cosmetic CSS hiding + anti-adblock defuser—gated by a single master switch. External app links pass through the redirect shield first, then resolve via explicit manifest `<queries>` and prompt before leaving the browser.
  - *Why*: Stops aggressive betting/gambling click-hijacks without breaking legitimate OAuth/reCAPTCHA popups or intentional Telegram/Play Store links.

- **Decision 4: Live Data Sources for Optional Home Widgets**
  - *Chosen Approach*:
    - **Weather**: Keyless Open-Meteo geocoding + forecast API with manual city search and optional foreground `ACCESS_COARSE_LOCATION` GPS button.
    - **Battery & Storage**: Real Android `BatteryManager` sticky broadcast + `StatFs` internal storage stats.
    - **Mini Media Controller**: Android `AudioManager` media key dispatch (`Play/Pause`, `Next`) + active playback detection and `MediaSessionManager` metadata read when available, ensuring controls always function without requiring invasive special permissions.
    - **Calendar & Social Dock**: Real current-week calendar calculation with editable local quick event pill, and a customizable 4–5 shortcut dock persisted as local JSON in `SharedPreferences`.
  - *Why*: Every widget displays live device or network data with zero hardcoded fakes and strict Play Policy permission compliance.

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram

```text
┌──────────────────────────────────────────────────────────────────────────────┐
│                           BeeSurf UI & Haze Layer                            │
│  ┌──────────────────────────────┐     ┌───────────────────────────────────┐  │
│  │  Backdrop Source (hazeSource)│────▶│  Shared LocalHazeState +          │  │
│  │  • Home Wallpaper            │     │  LocalGlassStyle                  │  │
│  │  • Live WebView Viewport     │     │  (Translucency / Blur / Reflect)  │  │
│  └──────────────────────────────┘     └─────────────────┬─────────────────┘  │
│                                                         ▼                    │
│  ┌────────────────────────────────────────────────────────────────────────┐  │
│  │         Matte Frosted Glass Chrome & Surfaces (hazeEffect)             │  │
│  │  • Home + Speed Dial + Optional Widget Shelf (6 Liquid Glass Widgets)  │  │
│  │  • Browser Top Bar (End-Cursor URL) & Bottom Nav (Infinity Scroll)     │  │
│  │  • Long-Press Context Dialog + Link Preview Sheet + App Link Prompt    │  │
│  │  • AI Assistant Sheet (Gear -> Gemini & OpenRouter API Key Settings)   │  │
│  └────────────────────────────────────────────────────────────────────────┘  │
└───────────────────────────────┬─────────────────────────────┬────────────────┘
                                ▼                             ▼
┌─────────────────────────────────────────┐ ┌──────────────────────────────────┐
│      ViewModel & Local Persistence      │ │   WebView Engine & Shield Layer  │
│  • SharedPreferences + DataStore:       │ │  • Custom Scroll-Aware WebView   │
│    - Glass sliders (T / B / R)          │ │    (Infinity Scroll delta -> UI) │
│    - Master AdBlock flag (default ON)   │ │  • Dynamic Bar-Height CSS Insets │
│    - Active Widgets JSON & Widget Prefs │ │  • 1DM+ Shield: JS Popup Trap,   │
│    - Gemini Key, Muse Key & Model Name  │ │    Redirect Blocker, Cosmetic CSS│
│  • Room DB (Tabs, History, Bookmarks,   │ │  • Long-Press HitTest + JS Probe │
│    Speed Dial, Filter Rules, Downloads) │ │  • Deep Link & Scheme Resolver   │
└───────────────────┬─────────────────────┘ └──────────────────────────────────┘
                    ▼
┌──────────────────────────────────────────────────────────────────────────────┐
│                     Direct HTTPS Network & System Bridges                    │
│  • OkHttp -> Gemini API (gemini-2.5-flash) & OpenRouter Chat Completions     │
│  • OkHttp -> Open-Meteo Geocoding & Forecast API (Live Weather Widget)       │
│  • Android DownloadManager + MediaStore (HTTP/HTTPS & Base64 Image Save)     │
│  • Android BatteryManager, StatFs, AudioManager & PackageManager (<queries>) │
└──────────────────────────────────────────────────────────────────────────────┘
```

### Data Model & State
- **Glass Appearance State**: `glassTranslucency` (`0.05f..0.85f`), `glassBlurDp` (`0f..35f`), and `glassReflection` (`0.05f..0.80f`) persisted in `SharedPreferences` (synced with `UserPreferences`) and exposed via `LocalGlassStyle` to every frosted surface.
- **Home Widgets State**: Ordered list of `HomeWidgetItem` entries (type enum: `CLOCK_DATE`, `WEATHER`, `WEEKLY_CALENDAR`, `BATTERY_STORAGE`, `MEDIA_CONTROLLER`, `QUICK_DOCK`) plus widget-specific config (`clockAnalogMode`, `weatherCity`, `weatherLat/Lon`, `quickEventTitle`, `quickEventTime`, `dockShortcuts`) serialized to JSON in `SharedPreferences`.
- **AI Credentials & Chat State**: `geminiApiKey`, `museApiKey`, and `museModelName` (default `meta-llama/llama-3.3-70b-instruct`) stored in `SharedPreferences`; chat history and request loading/error state managed by a direct OkHttp `AiAssistantController`.
- **Browser Interaction State**:
  - `BrowserChromeVisibility` (`barsVisibleFraction` / `isBarsCollapsed`) driven by WebView scroll direction and synced back to WebView dynamic padding.
  - `LongPressContextTarget` (`url`, `linkText`, `imageUrl`, `hitType`) driving the frosted context dialog and optional `previewUrl` bottom sheet.
  - `PendingExternalAppLaunch` (`url`, `appLabel`, `targetIntent`) driving the frosted "Open in [App]?" confirmation dialog.

### Interactive Component & State Mapping
- **Appearance & Glass Sliders** → `ViewModel.updateGlassTranslucency / Blur / Reflection` → persists to `SharedPreferences` + emits new `GlassStyle` → every `LiquidGlassSurface` updates `HazeStyle` blur, matte tint alpha, and `1dp` border alpha immediately.
- **Speed Dial `+ Widgets` & Edit Mode** → opens `WidgetPickerBottomSheet` → selecting a widget appends to persisted widget list below Speed Dial; toggling Edit mode reveals Up/Down reorder buttons and `X` remove badges on each widget card.
- **Weather Widget City / GPS Controls** → manual city search queries Open-Meteo Geocoding API and saves selected city; optional GPS icon requests `ACCESS_COARSE_LOCATION` at runtime and resolves coordinates via Android `LocationManager` → fetches live current temp, weather code icon, and 4-day forecast.
- **Address Bar Tap / Focus** → switches to edit mode initializing `TextFieldValue(text = currentUrl, selection = TextRange(currentUrl.length))` and requests focus so the caret sits cleanly at the end.
- **AI Sheet Gear Icon & Send Action** → Gear opens `AiApiSettingsDialog` with masked inputs and Save action; tapping Send checks if the active mode's key is present—if blank, opens the settings dialog with a prompt notice; otherwise dispatches an async OkHttp POST with timeout and transparent error display.
- **Master AdBlocker Toggle** → updates `SharedPreferences` + `EngineRuntimePolicy.adBlockerEnabled` → toggles network interception, cosmetic CSS, anti-popup JS, and redirect blocking across all tabs → reloads the active tab immediately.
- **WebView Long-Press** → captures `HitTestResult` + `requestFocusNodeHref` + JS-captured anchor text → opens frosted `WebLongPressDialog` → handles `Preview` (mini WebView bottom sheet), `Open in App`, `Open in new tab`, `Open in background tab`, `Open in incognito tab`, `Copy link text`, `Copy link`, and `Save image` (HTTP via `DownloadManager` or `data:image` Base64 decoded straight to `Pictures`/`Downloads` via `MediaStore`).
- **WebView Navigation & Deep Links** → `shouldOverrideUrlLoading` first runs the betting/ad redirect guard (when AdBlocker is ON), then intercepts non-HTTP custom schemes to launch directly with `browser_fallback_url` support, and checks known external app hosts via `PackageManager.queryIntentActivities` (filtering out browsers) to surface the confirmation prompt before launching `FLAG_ACTIVITY_NEW_TASK`.

### Key Sequences & Integrations
- **Gemini Direct REST Call**: `POST https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key={key}` with `system_instruction`, conversation history `contents`, and optional attached webpage context.
- **OpenRouter (Muse / Meta AI) Call**: `POST https://openrouter.ai/api/v1/chat/completions` with `Authorization: Bearer {key}`, configurable `model` (`meta-llama/llama-3.3-70b-instruct`), and `messages` array.
- **Live Weather Fetch**: `GET https://geocoding-api.open-meteo.com/v1/search?name={city}&count=5` and `GET https://api.open-meteo.com/v1/forecast?latitude={lat}&longitude={lon}&current=temperature_2m,apparent_temperature,weather_code,is_day&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto`.
