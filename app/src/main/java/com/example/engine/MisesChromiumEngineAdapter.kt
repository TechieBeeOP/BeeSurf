package com.example.engine

/**
 * Integration contract descriptor for the native Mises Chromium Engine (`mises-browser-core` /
 * `mises-browser-chromium`).
 *
 * This class transparently documents the native availability status so BeeSurf never falsely claims
 * Chromium/Mises native `.so`/`.aar` binaries are active when compiled in a standard Gradle-only
 * environment. Once the Mises Android ARM64 Chromium artifacts are compiled via `gclient` + `GN` +
 * `Ninja`, implement `BrowserEngineProvider` here and swap the provider inside `BeeSurfApplication`.
 */
object MisesChromiumIntegrationSpec {

    const val REPO_CORE = "https://github.com/mises-id/mises-browser-core"
    const val REPO_CHROMIUM = "https://github.com/mises-id/mises-browser-chromium"

    val isNativeLibraryLinked: Boolean
        get() = try {
            Class.forName("site.mises.browser.MisesEngineBridge")
            true
        } catch (_: ClassNotFoundException) {
            false
        }

    val integrationSteps: List<String> = listOf(
        "1. Clone mises-browser-core on an Ubuntu Linux host (64GB+ RAM, 150GB+ disk) with depot_tools, GN, Ninja, and Android NDK.",
        "2. Configure .gclient with target_os = ['android'] and sync mises-browser-chromium.",
        "3. Build the Android ARM64 Chromium/Mises library target (yarn build Release --target_os android --target_arch arm64).",
        "4. Package the resulting Chromium Blink/V8/Extensions AAR + JNI .so libraries into app/libs/mises-chromium.aar.",
        "5. Implement MisesChromiumEngineAdapter : BrowserEngineProvider binding Chrome ExtensionService & WebContents and activate it in BeeSurfApplication."
    )
}
