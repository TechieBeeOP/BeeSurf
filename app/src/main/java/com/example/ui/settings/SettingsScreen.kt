package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.prefs.DohProviderOption
import com.example.data.prefs.SearchEngineOption
import com.example.data.prefs.UserPreferences
import com.example.data.prefs.WallpaperOption
import com.example.engine.EngineCapabilities
import com.example.engine.MisesChromiumIntegrationSpec
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarBoldDuotoneIcon
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.home.HomeWallpaperBackdrop
import com.example.ui.theme.AccentOption
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.LocalHazeState
import com.example.wallet.SupportedWeb3Networks
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlin.math.roundToInt

/**
 * BeeSurf Settings Screen faithfully reproducing Reference Image 4:
 * - Dark Obsidian navy surface with Back arrow and Settings title
 * - Side-by-side "Profile & Sync" frosted glass card & "Appearance & Glass" card with live Translucency & Blur sliders
 * - 6 expandable functional settings categories with pastel rounded-square icons and real persisted controls
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    engineCapabilities: EngineCapabilities,
    extensionCount: Int,
    activeFilterRuleCount: Int,
    onBack: () -> Unit,
    onOpenProfileSheet: () -> Unit,
    onPickCustomWallpaper: () -> Unit,
    onTranslucencyChange: (Float) -> Unit,
    onBlurChange: (Float) -> Unit,
    onReflectionChange: (Float) -> Unit,
    onThemeModeChange: (String) -> Unit,
    onAccentColorChange: (String) -> Unit,
    onWallpaperChange: (String) -> Unit,
    onSpeedDialLayoutChange: (String) -> Unit,
    onToggleGreetingWidget: (Boolean) -> Unit,
    onToggleSpeedDialWidget: (Boolean) -> Unit,
    onSearchEngineChange: (String) -> Unit,
    browserEngineId: String = "webview",
    onBrowserEngineChange: (String) -> Unit = {},
    onWeb3ChainChange: (String) -> Unit,
    onCustomRpcSave: (String) -> Unit,
    onToggleDappInjection: (Boolean) -> Unit,
    onOpenWeb3Wallet: () -> Unit,
    onOpenExtensions: () -> Unit,
    onToggleAdBlocker: (Boolean) -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onToggleDoNotTrack: (Boolean) -> Unit,
    onToggleBlock3pCookies: (Boolean) -> Unit,
    onDohProviderChange: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClearCacheAndCookies: () -> Unit,
    onOpenAdBlocker: () -> Unit,
    onToggleWifiOnlyDownloads: (Boolean) -> Unit,
    onToggleAutoDetectMedia: (Boolean) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenVideoGrabber: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleAutoCaptcha: (Boolean) -> Unit = {},
    onCaptchaApiKeySave: (String) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val glassStyle = LocalGlassStyle.current
    val settingsHazeState = remember { HazeState() }
    val themeMode = AppThemeMode.fromId(preferences.themeModeId)
    var expandedKey by remember { mutableStateOf<String?>(null) }
    var customRpcDraft by remember(preferences.customRpcUrl) { mutableStateOf(preferences.customRpcUrl) }
    var captchaApiKeyDraft by remember(preferences.captchaSolverApiKey) { mutableStateOf(preferences.captchaSolverApiKey) }

    val primaryTextColor = if (glassStyle.isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val secondaryTextColor = if (glassStyle.isDark) Color(0xFFCBD5E1) else Color(0xFF334155)
    val backdropTint = if (glassStyle.isDark) {
        Color(0xFF0F172A).copy(alpha = 0.55f)
    } else {
        Color(0xFFFFFFFF).copy(alpha = 0.65f)
    }
    val backdropFallbackTint = if (glassStyle.isDark) {
        Color(0xFF0F172A).copy(alpha = 0.72f)
    } else {
        Color(0xFFFFFFFF).copy(alpha = 0.78f)
    }
    val backdropOverlayHazeStyle = remember(backdropTint, backdropFallbackTint, glassStyle.isDark) {
        HazeStyle(
            backgroundColor = if (glassStyle.isDark) Color(0xFF0F172A) else Color(0xFFFFFFFF),
            tints = listOf(HazeTint(backdropTint)),
            blurRadius = 16.dp,
            noiseFactor = 0.02f,
            fallbackTint = HazeTint(backdropFallbackTint)
        )
    }

    CompositionLocalProvider(LocalHazeState provides settingsHazeState) {
    Box(modifier = modifier.fillMaxSize()) {
        // Active Home Page wallpaper visible behind Settings, acting as real-time Haze blur source
        HomeWallpaperBackdrop(
            preferences = preferences,
            blurBoost = 0.dp,
            showAtmosphericScrim = false,
            modifier = Modifier
                .fillMaxSize()
                .then(if (com.example.ui.theme.LocalGlassStyle.current.isGlassyUi) Modifier.hazeSource(settingsHazeState) else Modifier)
        )
        // Smooth translucent frosted glass overlay (16dp blur) keeping all text crisp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeEffect(state = settingsHazeState, style = backdropOverlayHazeStyle)
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("settings_list"),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Settings Header
            item(key = "settings_header") {
                Row(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_back_button")
                    ) {
                        SolarBoldDuotoneIcon(
                            kind = SolarIconKind.BACK,
                            tint = primaryTextColor,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                            size = 24.dp
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 23.sp
                        ),
                        color = primaryTextColor
                    )
                }
            }

            // Dual Hero Glass Cards matching Reference Image 4 (Profile & Sync | Appearance & Glass)
            item(key = "settings_hero_cards") {
                Row(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Left Card: Profile & Sync (Frosted silver glass)
                    LiquidGlassSurface(
                        modifier = Modifier
                            .weight(0.94f)
                            .height(244.dp)
                            .testTag("settings_profile_card")
                            .clickable(role = Role.Button, onClick = onOpenProfileSheet),
                        shape = RoundedCornerShape(22.dp),
                        tone = GlassTone.FROSTED_LIGHT,
                        elevation = 12.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, GlassWhite.copy(alpha = 0.7f), CircleShape)
                            ) {
                                if (preferences.profileAvatarUri.isNotBlank()) {
                                    AsyncImage(
                                        model = preferences.profileAvatarUri,
                                        contentDescription = stringResource(R.string.cd_profile_avatar),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_default_avatar_1796185646792),
                                        contentDescription = stringResource(R.string.cd_profile_avatar),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_profile_sync),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 17.sp
                                    ),
                                    color = if (glassStyle.isDark) GlassWhite else Color(0xFF0F172A)
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "(Logged in as ${preferences.profileName})",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                    color = if (glassStyle.isDark) GlassWhite.copy(alpha = 0.84f) else Color(0xFF334155),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Right Card: Appearance & Glass with live Translucency, Blur & Reflection Sliders
                    LiquidGlassSurface(
                        modifier = Modifier
                            .weight(1.06f)
                            .height(244.dp),
                        shape = RoundedCornerShape(22.dp),
                        tone = GlassTone.OBSIDIAN_PANEL,
                        elevation = 12.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (glassStyle.isDark) Color(0xFF101524).copy(alpha = 0.72f)
                                        else Color(0xFFDFE7F5).copy(alpha = 0.76f)
                                    )
                                    .clickable {
                                        val next = when (themeMode) {
                                            AppThemeMode.DARK_OBSIDIAN -> AppThemeMode.LIGHT_FROST
                                            AppThemeMode.LIGHT_FROST -> AppThemeMode.GLASSY_LIGHT
                                            AppThemeMode.GLASSY_LIGHT -> AppThemeMode.GLASSY_DARK
                                            AppThemeMode.GLASSY_DARK -> AppThemeMode.DARK_OBSIDIAN
                                        }
                                        onThemeModeChange(next.id)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_appearance_glass),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "(Current: ${themeMode.displayLabel})",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val translucencyPct = (preferences.glassTranslucency.coerceIn(0.05f, 0.85f) * 100f).roundToInt()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_translucency),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$translucencyPct%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Slider(
                                    value = preferences.glassTranslucency.coerceIn(0.05f, 0.85f),
                                    onValueChange = onTranslucencyChange,
                                    valueRange = 0.05f..0.85f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = glassStyle.accentColor,
                                        activeTrackColor = glassStyle.accentColor,
                                        inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier
                                        .height(24.dp)
                                        .testTag("settings_translucency_slider")
                                )

                                val blurInt = preferences.glassBlurDp.coerceIn(0f, 35f).roundToInt()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_blur),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${blurInt}dp",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Slider(
                                    value = preferences.glassBlurDp.coerceIn(0f, 35f),
                                    onValueChange = onBlurChange,
                                    valueRange = 0f..35f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = glassStyle.accentColor,
                                        activeTrackColor = glassStyle.accentColor,
                                        inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier
                                        .height(24.dp)
                                        .testTag("settings_blur_slider")
                                )

                                val reflectionPct = (preferences.glassReflection.coerceIn(0.05f, 0.80f) * 100f).roundToInt()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_reflection),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$reflectionPct%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Slider(
                                    value = preferences.glassReflection.coerceIn(0.05f, 0.80f),
                                    onValueChange = onReflectionChange,
                                    valueRange = 0.05f..0.80f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = glassStyle.accentColor,
                                        activeTrackColor = glassStyle.accentColor,
                                        inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier
                                        .height(24.dp)
                                        .testTag("settings_reflection_slider")
                                )
                            }
                        }
                    }
                }
            }

            // Category 1: Start Page Widgets (Customize Home) — Cyan / Sky Blue #38BDF8
            item(key = "cat_start_page") {
                ExpandableSettingsCategory(
                    title = stringResource(R.string.settings_start_page_widgets),
                    subtitle = stringResource(R.string.settings_customize_home),
                    icon = SolarIconKind.WIDGETS,
                    iconColor = Color(0xFF38BDF8),
                    titleColor = primaryTextColor,
                    subtitleColor = secondaryTextColor,
                    isDark = glassStyle.isDark,
                    expanded = expandedKey == "start_page",
                    onToggleExpand = { expandedKey = if (expandedKey == "start_page") null else "start_page" },
                    testTag = "settings_cat_start_page"
                ) {
                    SettingsSwitchRow("Show Welcome Greeting", preferences.showGreetingWidget, onToggleGreetingWidget)
                    SettingsSwitchRow("Show Speed Dial Section", preferences.showSpeedDialWidget, onToggleSpeedDialWidget)

                    SectionMiniLabel("Theme Mode")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeModeId == mode.id,
                                onClick = { onThemeModeChange(mode.id) },
                                label = { Text(mode.displayLabel) }
                            )
                        }
                    }

                    SectionMiniLabel("Accent Color")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentOption.entries.forEach { opt ->
                            FilterChip(
                                selected = preferences.accentColorId == opt.id,
                                onClick = { onAccentColorChange(opt.id) },
                                label = { Text(opt.label) }
                            )
                        }
                    }

                    SectionMiniLabel("Home Background Wallpaper")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WallpaperOption.entries.filter { it != WallpaperOption.CUSTOM_URI }.forEach { wp ->
                            FilterChip(
                                selected = preferences.wallpaperId == wp.id,
                                onClick = { onWallpaperChange(wp.id) },
                                label = { Text(wp.label) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onPickCustomWallpaper,
                        modifier = Modifier.testTag("settings_pick_wallpaper_button")
                    ) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.IMAGE,
                            tint = MaterialTheme.colorScheme.primary,
                            contentDescription = null,
                            size = 18.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pick Custom Photo Wallpaper")
                    }

                    SectionMiniLabel("Speed Dial Layout")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = preferences.speedDialLayout == "BENTO",
                            onClick = { onSpeedDialLayoutChange("BENTO") },
                            label = { Text("Liquid Bento") }
                        )
                        FilterChip(
                            selected = preferences.speedDialLayout == "GRID",
                            onClick = { onSpeedDialLayoutChange("GRID") },
                            label = { Text("Compact List") }
                        )
                    }

                    SectionMiniLabel("Default Search Engine")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SearchEngineOption.entries.forEach { eng ->
                            FilterChip(
                                selected = preferences.searchEngineId == eng.id,
                                onClick = { onSearchEngineChange(eng.id) },
                                label = { Text(eng.displayName) }
                            )
                        }
                    }

                    SectionMiniLabel("Browser Engine")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = browserEngineId == "webview",
                            onClick = { onBrowserEngineChange("webview") },
                            label = { Text("Android WebView") }
                        )
                        FilterChip(
                            selected = browserEngineId == "gecko",
                            onClick = { onBrowserEngineChange("gecko") },
                            label = { Text("Firefox (GeckoView)") }
                        )
                    }
                    Text(
                        "Restart BeeSurf after changing the engine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor
                    )
                }
            }

            // Category 2: Web3 Wallet & Crypto — Amber / Gold #FBBF24
            item(key = "cat_web3") {
                ExpandableSettingsCategory(
                    title = stringResource(R.string.settings_web3_wallet_crypto),
                    subtitle = SupportedWeb3Networks.byId(preferences.activeWeb3ChainId).name,
                    icon = SolarIconKind.WALLET,
                    iconColor = Color(0xFFFBBF24),
                    titleColor = primaryTextColor,
                    subtitleColor = secondaryTextColor,
                    isDark = glassStyle.isDark,
                    expanded = expandedKey == "web3",
                    onToggleExpand = { expandedKey = if (expandedKey == "web3") null else "web3" },
                    testTag = "settings_cat_web3"
                ) {
                    SettingsSwitchRow(
                        label = "Inject EIP-1193 DApp Provider (window.ethereum)",
                        checked = preferences.dappInjectionEnabled,
                        onCheckedChange = onToggleDappInjection
                    )
                    SectionMiniLabel("Active Blockchain Network")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SupportedWeb3Networks.all.forEach { net ->
                            FilterChip(
                                selected = preferences.activeWeb3ChainId == net.id,
                                onClick = { onWeb3ChainChange(net.id) },
                                label = { Text(net.name) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customRpcDraft,
                        onValueChange = { customRpcDraft = it },
                        label = { Text("Custom HTTPS RPC Override (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { onCustomRpcSave(customRpcDraft) }) {
                            Text("Save RPC")
                        }
                        Button(
                            onClick = onOpenWeb3Wallet,
                            colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                        ) {
                            Text("Open Web3 Wallet")
                        }
                    }
                }
            }

            // Category 3: Extensions — Purple #A855F7
            item(key = "cat_extensions") {
                ExpandableSettingsCategory(
                    title = stringResource(R.string.settings_extensions),
                    subtitle = "$extensionCount installed • Chrome polyfill active",
                    icon = SolarIconKind.EXTENSIONS,
                    iconColor = Color(0xFFA855F7),
                    titleColor = primaryTextColor,
                    subtitleColor = secondaryTextColor,
                    isDark = glassStyle.isDark,
                    expanded = expandedKey == "extensions",
                    onToggleExpand = { expandedKey = if (expandedKey == "extensions") null else "extensions" },
                    testTag = "settings_cat_extensions"
                ) {
                    Text(
                        text = "Runtime: ${engineCapabilities.displayName}. BeeSurf automatically resolves _locales/en/messages.json and injects chrome.runtime, chrome.storage.local, and chrome.i18n shims so uploaded .zip/.crx extensions toggle ON and run seamlessly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor
                    )
                    Button(
                        onClick = onOpenExtensions,
                        colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                    ) {
                        Text("Open Extensions Manager")
                    }
                }
            }

            // Category 4: Security & Ad Blocker (Dns-over-HTTPS) — Emerald Green #34D399 shield-check
            item(key = "cat_security") {
                ExpandableSettingsCategory(
                    title = stringResource(R.string.settings_security_ad_blocker),
                    subtitle = stringResource(R.string.settings_doh_subtitle),
                    icon = SolarIconKind.SHIELD,
                    iconColor = Color(0xFF34D399),
                    titleColor = primaryTextColor,
                    subtitleColor = secondaryTextColor,
                    isDark = glassStyle.isDark,
                    expanded = expandedKey == "security",
                    onToggleExpand = { expandedKey = if (expandedKey == "security") null else "security" },
                    testTag = "settings_cat_security"
                ) {
                    SettingsSwitchRow("Ad & Tracker Blocker ($activeFilterRuleCount rules)", preferences.adBlockerEnabled, onToggleAdBlocker)
                    SettingsSwitchRow("Auto-Captcha Solver (Gemini AI + Widget Bridge)", preferences.autoCaptchaEnabled, onToggleAutoCaptcha)
                    OutlinedTextField(
                        value = captchaApiKeyDraft,
                        onValueChange = { captchaApiKeyDraft = it },
                        label = { Text("Captcha API Key (NopeCHA / CapSolver / 2Captcha — optional)") },
                        placeholder = { Text("Optional key for reCAPTCHA, hCaptcha, Turnstile") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_captcha_api_key_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onCaptchaApiKeySave(captchaApiKeyDraft) },
                            modifier = Modifier.testTag("settings_captcha_api_key_save")
                        ) {
                            Text("Save Captcha Key")
                        }
                    }

                    HorizontalDivider(color = secondaryTextColor.copy(alpha = 0.22f))

                    SettingsSwitchRow("HTTPS-Only Upgrade Protection", preferences.httpsOnlyEnabled, onToggleHttpsOnly)
                    SettingsSwitchRow("Send Do Not Track (DNT: 1)", preferences.doNotTrackEnabled, onToggleDoNotTrack)
                    SettingsSwitchRow("Block Third-Party Cookies", preferences.blockThirdPartyCookies, onToggleBlock3pCookies)

                    SectionMiniLabel("Secure DNS-over-HTTPS Preference")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DohProviderOption.entries.forEach { doh ->
                            FilterChip(
                                selected = preferences.dohProviderId == doh.id,
                                onClick = { onDohProviderChange(doh.id) },
                                label = { Text(doh.label) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onClearHistory) { Text("Clear History") }
                        OutlinedButton(onClick = onClearCacheAndCookies) { Text("Clear Cache & Cookies") }
                    }
                    Button(
                        onClick = onOpenAdBlocker,
                        colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                    ) {
                        Text("Manage Filter Lists")
                    }
                }
            }

            // Category 5: Downloads & Video Grabber — Blue #60A5FA
            item(key = "cat_downloads") {
                ExpandableSettingsCategory(
                    title = stringResource(R.string.settings_downloads_video_grabber),
                    subtitle = if (preferences.wifiOnlyDownloads) "Wi-Fi Only • Media Sniffer" else "All Networks • Media Sniffer",
                    icon = SolarIconKind.DOWNLOADS,
                    iconColor = Color(0xFF60A5FA),
                    titleColor = primaryTextColor,
                    subtitleColor = secondaryTextColor,
                    isDark = glassStyle.isDark,
                    expanded = expandedKey == "downloads",
                    onToggleExpand = { expandedKey = if (expandedKey == "downloads") null else "downloads" },
                    testTag = "settings_cat_downloads"
                ) {
                    SettingsSwitchRow("Download Over Wi-Fi Only", preferences.wifiOnlyDownloads, onToggleWifiOnlyDownloads)
                    SettingsSwitchRow("Auto-Detect Non-DRM Page Videos", preferences.autoDetectMedia, onToggleAutoDetectMedia)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onOpenDownloads,
                            colors = ButtonDefaults.buttonColors(containerColor = glassStyle.accentColor)
                        ) {
                            Text("Download Manager")
                        }
                        OutlinedButton(onClick = onOpenVideoGrabber) {
                            Text("Video Grabber")
                        }
                    }
                }
            }

            // Category 6: About BeeSurf (Developed by TechieBeeOP) — Rose #FB7185 info-circle
            item(key = "cat_about") {
                ExpandableSettingsCategory(
                    title = stringResource(R.string.settings_about_beesurf),
                    subtitle = stringResource(R.string.settings_developed_by),
                    icon = SolarIconKind.INFO_CIRCLE,
                    iconColor = Color(0xFFFB7185),
                    titleColor = primaryTextColor,
                    subtitleColor = secondaryTextColor,
                    isDark = glassStyle.isDark,
                    expanded = expandedKey == "about",
                    onToggleExpand = { expandedKey = if (expandedKey == "about") null else "about" },
                    testTag = "settings_cat_about"
                ) {
                    Text(
                        text = "BeeSurf Browser v1.0.0 — Crafted by TechieBeeOP",
                        style = MaterialTheme.typography.titleSmall,
                        color = primaryTextColor
                    )
                    Text(
                        text = "Active Engine: ${engineCapabilities.displayName}\nMises Native Linked: ${MisesChromiumIntegrationSpec.isNativeLibraryLinked}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = secondaryTextColor
                    )
                    HorizontalDivider(color = secondaryTextColor.copy(alpha = 0.25f))
                    Text(
                        text = "Mises Chromium Integration Path (see MISES_INTEGRATION.md):",
                        style = MaterialTheme.typography.labelLarge,
                        color = primaryTextColor
                    )
                    MisesChromiumIntegrationSpec.integrationSteps.forEach { step ->
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryTextColor
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun ExpandableSettingsCategory(
    title: String,
    subtitle: String?,
    icon: SolarIconKind,
    iconColor: Color,
    titleColor: Color,
    subtitleColor: Color,
    isDark: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    val rotation by animateFloatAsState(targetValue = if (expanded) 180f else 0f, label = "chevron")
    val collapsedBg = if (isDark) {
        Color(0xFF0F172A).copy(alpha = 0.84f)
    } else {
        Color(0xFFFFFFFF).copy(alpha = 0.88f)
    }
    val expandedBg = if (isDark) {
        Color(0xFF0F172A).copy(alpha = 0.90f)
    } else {
        Color(0xFFFFFFFF).copy(alpha = 0.94f)
    }

    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (expanded) expandedBg else collapsedBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
                .clickable(role = Role.Button, onClick = onToggleExpand)
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Borderless 28dp Solar Bold Duotone icon rendered directly on the frosted glass surface
            SolarBoldDuotoneIcon(
                kind = icon,
                tint = iconColor,
                contentDescription = title,
                size = 28.dp
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp
                    ),
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            SolarLineDuotoneIcon(
                kind = SolarIconKind.CHEVRON_DOWN,
                tint = subtitleColor,
                contentDescription = if (expanded) "Collapse" else "Expand",
                size = 22.dp,
                modifier = Modifier.rotate(rotation)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp, top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SectionMiniLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
