<p align="center">
  <img src="head.jpg" width="100%" alt="BeeSurf Banner" />
</p>

<h1 align="center">BeeSurf</h1>

<p align="center">
  <strong>Dual-Engine Liquid Glass Browser for Android</strong><br/>
  Powered by Mozilla GeckoView (Firefox) &amp; Android WebView — with native Firefox Add-ons, Speed Dial, Video Grabber, Web3 Wallet, and a 1DM+-style Download Manager inside a translucent frosted-glass interface.
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white" />
  <img alt="Min SDK" src="https://img.shields.io/badge/minSdk-26-blue" />
  <img alt="Target SDK" src="https://img.shields.io/badge/targetSdk-36-2563EB" />
  <img alt="Engine" src="https://img.shields.io/badge/GeckoView-162.0%20%28arm64--v8a%29-FF7139?logo=firefox&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Release" src="https://img.shields.io/github/v/release/TechieBeeOP/BeeSurf?label=latest" />
</p>

---

## ✨ Features

### 🎨 Interface & Customization
- 🫧 **Liquid Glass UI**: Translucent frosted-glass surfaces powered by Haze with live blur, reflection highlights, and adjustable translucency.
- 🌗 **Adaptive Themes**: Switch between **Dark Obsidian**, **Light Frost**, or **System Adaptive** themes, plus custom wallpaper backdrops.
- ⚡ **Speed Dial & Bento Widgets**: Quick-access shortcuts in a clean bento grid with weather, clock/focus, battery, storage, and event widgets on the Home screen.
- 🔍 **Search & URL Bar**: Choose your search engine, use voice or visual search, and enjoy edge-to-edge scrolling with auto-hiding floating bottom navigation that protects sticky site controls on every website.
- 🗂️ **Tabs Popup & Gestures**: Switch, create, close, restore, and swipe between regular or private tabs without leaving your current page.

### 🌐 Dual Browser Engine
- 🦊 **Mozilla GeckoView 162.0 (Default)**: Runs real Firefox rendering with isolated extensions process support (`extensionsProcessEnabled`), `mozAddonManager` Web API, desktop/mobile viewport switching, and tab-active notifications.
- 🤖 **Android WebView (Fallback)**: Seamless engine selector in Settings so you can switch between GeckoView and Android WebView anytime.
- 🖱️ **Long-Press Context Menu**: Long-press links, images, or linked images on any site (including YouTube and image galleries) to open in new/background/private tabs, open in app, copy links, or save images.

### 🧩 Firefox Add-ons & Extension Hub
- 🛍️ **Official AMO Store Integration**: Browse, search, and install Android-compatible signed WebExtensions directly from `addons.mozilla.org` (API v5) inside BeeSurf.
- 📦 **Auto-Install `.xpi` Packages**: Downloading `.xpi` add-on links from AMO automatically triggers BeeSurf's native permission prompt (no external Firefox redirect or clutter in the download grabber).
- 🪟 **Mises-Style Quick Picker & Live Popups**: Open the compact frosted-glass Extensions picker from **Quick Actions** to launch live interactive popup windows for any installed extension (e.g., **MetaMask**, **uBlock Origin**, **SandVPN**, **AdBlocker**) right over your webpage, with a **Full Tab** option.
- 🛠️ **Full Extensions Manager**: Manage installed Firefox add-ons, toggle private browsing access, check updates, install local `.xpi` files via SAF, or manage legacy scripts/packages from **Apps & Power Tools** or **Settings**.

### ⬇️ Downloads & Video Grabber
- 📥 **1DM+-Style Download Manager** *(Always Light Frosted Glass)*:
  - Dedicated light frosted-glass interface for crisp readability regardless of app dark mode.
  - Scrollable non-truncated status tabs: **ALL**, **DOWNLOADING**, **FINISHED**, **ERROR**.
  - Sorting (**Newest / Name / Size**), search, type filter drawer (**Compressed, Documents, Music, Videos, Subtitles, Photos, Programs, Others**), and original filename preservation via HTTP `Content-Disposition` / URL decoding.
  - Controls for max concurrent downloads, multi-part threads per file, speed limiting, pause/resume/retry/clear actions, `Resume: Yes/No` indicators, battery optimization shortcut, and folder permissions.
- 🎬 **Multi-Quality Video Grabber**: Built-in GeckoView WebExtension media sniffer (`beesurf_media_sniffer`) + Android WebView probe detects playable non-DRM MP4/WebM/HLS streams, including multiple resolutions embedded in inline `<script>` tags.

### 🛡️ Privacy, Library & Web3
- 🛡️ **Ad-Blocker & DoH**: Built-in ad/tracker shield with custom filter rules, **uBlock Origin** auto-bootstrap on GeckoView, HTTPS-only controls, and DNS-over-HTTPS support.
- 👛 **Built-in Web3 Wallet**: Manage a multi-chain crypto wallet alongside crypto wallet browser extensions directly inside BeeSurf.
- 🔖 **Frosted-Glass Bookmarks & History**: Matching blurred wallpaper backdrop, glass search pill, and frosted cards for fast browsing library access.
- 🧰 **Apps & Power Tools**: Quick access to Web3 Wallet, Bookmarks, Downloads, Extensions, Ad-Blocker, Find in Page, Desktop View, Theme toggle, History, Share, and Settings.

## 📸 Screens

<p align="center">
  <img src="screenshots/1.png" width="260" alt="Screen 1" />
  <img src="screenshots/2.png" width="260" alt="Screen 2" />
  <img src="screenshots/3.png" width="260" alt="Screen 3" />
</p>

## 🚀 Installation

1. Open the **[Releases](../../releases)** page.
2. Download the latest `BeeSurf-vX.Y.Z.apk` file (`arm64-v8a`).
3. Install it on your Android device (Android 8.0 / API 26 or newer; allow installation from unknown sources if prompted).

## 🏗️ Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material 3, Haze (real-time frosted blur), Coil
- **Browser Engines**: Mozilla GeckoView `162.0` (`arm64-v8a`) + Android WebView
- **State & Storage**: MVVM (`BeeSurfViewModel`), StateFlow, Room Database, DataStore / SharedPreferences
- **Networking & Media**: OkHttp 4, AMO API v5, HLS Download Processor, Multi-part Download Service
- **Extensions**: Native `WebExtensionController` + built-in `beesurf_media_sniffer` WebExtension

## 🛠️ Build from source

**Requirements**

- Android Studio (latest stable) or GitHub Actions CI
- JDK 17
- Android SDK (`compileSdk 37`, `targetSdk 36`, `minSdk 26`)
- Gradle wrapper (included in the repository)

**Steps**

```bash
git clone [https://github.com/TechieBeeOP/BeeSurf.git](https://github.com/TechieBeeOP/BeeSurf.git)
cd BeeSurf
./gradlew assembleRelease
```

---

<p align="center">
  Built with 💜 by <a href="https://github.com/TechieBeeOP">TechieBeeOP</a>
</p>
