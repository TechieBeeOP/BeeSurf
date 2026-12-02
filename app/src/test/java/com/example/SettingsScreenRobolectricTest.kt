package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import com.example.data.prefs.UserPreferences
import com.example.engine.EngineCapabilities
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.AccentOption
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.BeeSurfTheme
import com.example.ui.theme.LocalHazeState
import dev.chrisbanes.haze.HazeState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsScreenRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun expandAllSixSettingsCategories_doesNotCrash_andShowsControls() {
        composeTestRule.setContent {
            val hazeState = remember { HazeState() }
            BeeSurfTheme(
                themeMode = AppThemeMode.DARK_OBSIDIAN,
                accentOption = AccentOption.entries.first(),
                translucency = 0.5f,
                blurRadiusDp = 16f,
                reflection = 0.25f
            ) {
                CompositionLocalProvider(LocalHazeState provides hazeState) {
                    SettingsScreen(
                        preferences = UserPreferences(),
                        engineCapabilities = EngineCapabilities(
                            engineId = "webview",
                            displayName = "Android WebView",
                            versionSummary = "Test",
                            isNativeMisesChromium = false,
                            supportsNativeCrxBackgroundWorkers = false,
                            supportsContentScriptExtensions = true,
                            supportsHardwareAcceleration = true,
                            supportsAdInterception = true,
                            supportsWeb3Eip1193Bridge = true
                        ),
                        extensionCount = 0,
                        activeFilterRuleCount = 12,
                        onBack = {},
                        onOpenProfileSheet = {},
                        onPickCustomWallpaper = {},
                        onTranslucencyChange = {},
                        onBlurChange = {},
                        onReflectionChange = {},
                        onThemeModeChange = {},
                        onAccentColorChange = {},
                        onWallpaperChange = {},
                        onSpeedDialLayoutChange = {},
                        onToggleGreetingWidget = {},
                        onToggleSpeedDialWidget = {},
                        onSearchEngineChange = {},
                        onWeb3ChainChange = {},
                        onCustomRpcSave = {},
                        onToggleDappInjection = {},
                        onOpenWeb3Wallet = {},
                        onOpenExtensions = {},
                        onToggleAdBlocker = {},
                        onToggleHttpsOnly = {},
                        onToggleDoNotTrack = {},
                        onToggleBlock3pCookies = {},
                        onDohProviderChange = {},
                        onClearHistory = {},
                        onClearCacheAndCookies = {},
                        onOpenAdBlocker = {},
                        onToggleWifiOnlyDownloads = {},
                        onToggleAutoDetectMedia = {},
                        onOpenDownloads = {},
                        onOpenVideoGrabber = {}
                    )
                }
            }
        }

        val categories = listOf(
            Triple("cat_start_page", "settings_cat_start_page", "Theme Mode"),
            Triple("cat_web3", "settings_cat_web3", "Active Blockchain Network"),
            Triple("cat_extensions", "settings_cat_extensions", "Open Extensions Manager"),
            Triple("cat_security", "settings_cat_security", "Manage Filter Lists"),
            Triple("cat_downloads", "settings_cat_downloads", "Download Manager"),
            Triple("cat_about", "settings_cat_about", "BeeSurf Browser v1.0.0 — Crafted by TechieBeeOP")
        )

        for ((itemKey, headerTag, expectedChildText) in categories) {
            composeTestRule.onNodeWithTag("settings_list").performScrollToKey(itemKey)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag(headerTag).performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText(expectedChildText, substring = true).assertExists()
            // Collapse again cleanly
            composeTestRule.onNodeWithTag("settings_list").performScrollToKey(itemKey)
            composeTestRule.onNodeWithTag(headerTag).performClick()
            composeTestRule.waitForIdle()
        }
    }
}
