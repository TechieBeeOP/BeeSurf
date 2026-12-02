# BeeSurf — Mises Chromium Engine Integration Guide

## Current Runtime Transparency

BeeSurf is architected around an engine-agnostic `BrowserEngineProvider` interface (`com.example.engine.BrowserEngineProvider`) designed for **Mises Chromium** (`mises-browser-core` / `mises-browser-chromium`).

Because compiling Chromium/Mises from native C++ source requires Google's `depot_tools`, `gclient`, `GN`, `Ninja`, and ~150 GB of Linux build storage (unavailable in this cloud Gradle container), this build runs on **`AndroidWebViewEngineAdapter`** (Chromium Blink via Android System WebView) for immediate live browsing, ad/tracker interception, media resource detection, compatible content-script injection, and EIP-1193 DApp bridging.

**BeeSurf never falsely claims native Mises Chromium `.crx` background service workers are active while running on the WebView adapter.**

---

## Remaining Steps to Bind Native Mises Chromium

1. **Prepare Native Build Host**
   - Provision an Ubuntu 22.04+ Linux build machine (minimum 32–64 GB RAM, 150 GB free SSD).
   - Install `git`, `python3`, `nodejs`, `yarn`, `ninja-build`, and Chromium `depot_tools`.

2. **Checkout Mises Source Repositories**
   - Clone `https://github.com/mises-id/mises-browser-core`.
   - Configure `.gclient` with `target_os = ['android']` and run `yarn sync` to fetch `mises-browser-chromium` and Chromium third-party dependencies.

3. **Compile Android ARM64 Engine Artifacts**
   - Build Chromium + Mises Extension runtime for Android:
     ```bash
     yarn build Release --target_os android --target_arch arm64
     ```
   - Export the embeddable `WebContents` + `ExtensionService` AAR and JNI `.so` bundle (`libmises_chromium.so`).

4. **Drop Into BeeSurf**
   - Place the compiled AAR inside `app/libs/` and declare it in `app/build.gradle.kts`.
   - Implement `MisesChromiumEngineAdapter : BrowserEngineProvider` mapping:
     - `getOrCreateTabView` -> Mises Chromium `CompositorViewHolder` / `ContentView`
     - `ExtensionRuntimePort` -> Native `ExtensionService` (enabling full Manifest V3 background service workers and `.crx` Chrome Web Store packages)
     - `NetworkRequestInterceptor` -> Chromium `URLLoaderThrottle` / `AdblockRules`
   - Switch `BeeSurfApplication` to instantiate `MisesChromiumEngineAdapter` when `MisesChromiumIntegrationSpec.isNativeLibraryLinked` returns `true`.
