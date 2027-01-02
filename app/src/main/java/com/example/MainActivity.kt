package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.AiAssistantMode
import com.example.data.db.DownloadStatus
import com.example.data.prefs.WallpaperOption
import com.example.engine.FileUploadBridge
import com.example.engine.UrlResolver
import com.example.ui.browser.BrowserScreen
import com.example.ui.browser.FindInPageBar
import com.example.ui.features.PopupConfirmDialog
import com.example.ui.features.AdBlockerScreen
import com.example.ui.features.BookmarksScreen
import com.example.ui.features.DAppConsentDialog
import com.example.ui.features.DownloadsScreen
import com.example.ui.features.ExtensionsQuickPickerDialog
import com.example.ui.features.ExtensionsScreen
import com.example.ui.features.GeckoAddonInstallDialog
import com.example.ui.features.GeckoAddonPopupDialog
import com.example.ui.features.GeminiAssistantSheet
import com.example.ui.features.HistoryScreen
import com.example.ui.features.ProfileAndBackupSheet
import com.example.ui.features.SiteSecuritySheet
import com.example.ui.features.VideoGrabberPopupOverlay
import com.example.ui.features.VideoGrabberScreen
import com.example.ui.features.Web3WalletScreen
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.home.HomeScreen
import com.example.ui.navigation.ActionMenuItemType
import com.example.ui.navigation.AppsPowerToolsOverlay
import com.example.ui.navigation.BottomGlassNavBar
import com.example.ui.navigation.CenterActionMenuOverlay
import com.example.ui.navigation.PowerToolAction
import com.example.ui.navigation.BrowserMenuItemId
import com.example.ui.navigation.BrowserToolsMenuOverlay
import com.example.ui.navigation.TabsPopupOverlay
import com.example.ui.settings.SettingsScreen
import com.example.ui.tabs.VerticalTabManagerScreen
import com.example.ui.theme.AccentOption
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.BeeSurfTheme
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.ForceLightTheme
import com.example.ui.theme.LocalHazeState
import com.example.viewmodel.AppScreen
import com.example.viewmodel.BeeSurfViewModel
import dev.chrisbanes.haze.HazeState

class MainActivity : ComponentActivity() {

    private val viewModel: BeeSurfViewModel by viewModels()

    private var pendingPermCallback: ((Map<String, Boolean>) -> Unit)? = null

    private val runtimePermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val cb = pendingPermCallback
            pendingPermCallback = null
            cb?.invoke(results)
        }

    private val fileUploadLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            FileUploadBridge.onResult(result.resultCode, result.data)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        FileUploadBridge.launcher = { intent -> fileUploadLauncher.launch(intent) }
        FileUploadBridge.runtimePermissionLauncher = { perms, callback ->
            pendingPermCallback = callback
            runtimePermissionsLauncher.launch(perms)
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        // Request the highest supported display refresh rate (e.g. 120Hz) so scrolling stays fluid across all themes
        runCatching {
            val currentDisplay = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            val modes = currentDisplay?.supportedModes
            if (!modes.isNullOrEmpty()) {
                val curMode = currentDisplay.mode
                val sameResModes = modes.filter {
                    it.physicalWidth == curMode.physicalWidth && it.physicalHeight == curMode.physicalHeight
                }
                val bestMode = (if (sameResModes.isNotEmpty()) sameResModes else modes.toList())
                    .maxByOrNull { it.refreshRate }
                if (bestMode != null) {
                    val lp = window.attributes
                    lp.preferredDisplayModeId = bestMode.modeId
                    window.attributes = lp
                }
            }
        }

        handleExternalIntent(intent)

        setContent {
            BeeSurfAppRoot(viewModel = viewModel)
        }
    }

    override fun onDestroy() {
        FileUploadBridge.launcher = null
        FileUploadBridge.runtimePermissionLauncher = null
        pendingPermCallback = null
        if (isFinishing) FileUploadBridge.cancel()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleExternalIntent(intent)
    }

    private fun handleExternalIntent(intent: Intent?) {
        if (intent == null) return
        val dataUrl = intent.dataString
        if (intent.action == Intent.ACTION_VIEW && !dataUrl.isNullOrBlank() && UrlResolver.isSafeBrowsableUrl(dataUrl)) {
            viewModel.openUrlOrSearch(dataUrl, openInNewTab = true)
        } else if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            if (shared.isNotEmpty()) {
                val urlMatch = Regex("https?://\\S+").find(shared)?.value
                val target = urlMatch ?: shared
                viewModel.openUrlOrSearch(target, openInNewTab = true)
            }
        }
    }
}

@Composable
private fun BeeSurfAppRoot(viewModel: BeeSurfViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val closedTabs by viewModel.closedTabs.collectAsStateWithLifecycle()
    val speedDial by viewModel.speedDial.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val extensions by viewModel.extensions.collectAsStateWithLifecycle()
    val geckoAddons by viewModel.geckoAddons.collectAsStateWithLifecycle()
    val pendingGeckoInstallPrompt by viewModel.pendingGeckoInstallPrompt.collectAsStateWithLifecycle()
    val activeGeckoAddonPopup by viewModel.activeGeckoAddonPopup.collectAsStateWithLifecycle()
    val isExtensionsPickerOpen by viewModel.isExtensionsPickerOpen.collectAsStateWithLifecycle()
    val isGeckoAddonBusy by viewModel.isGeckoAddonBusy.collectAsStateWithLifecycle()
    val amoCatalog by viewModel.amoCatalog.collectAsStateWithLifecycle()
    val isAmoLoading by viewModel.isAmoLoading.collectAsStateWithLifecycle()
    val amoError by viewModel.amoError.collectAsStateWithLifecycle()
    val amoSearchQuery by viewModel.amoSearchQuery.collectAsStateWithLifecycle()
    val amoFilter by viewModel.amoFilter.collectAsStateWithLifecycle()
    val filterRules by viewModel.filterRules.collectAsStateWithLifecycle()
    val engineTabStates by viewModel.engineTabStates.collectAsStateWithLifecycle()
    val activePopupWebView by viewModel.activePopupWebView.collectAsStateWithLifecycle()
    val walletState by viewModel.walletState.collectAsStateWithLifecycle()
    val aiAssistantState by viewModel.aiAssistantState.collectAsStateWithLifecycle()
    val homeWidgetsState by viewModel.homeWidgetsState.collectAsStateWithLifecycle()

    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val rootHazeState = remember { HazeState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Zero-permission Photo Picker for custom wallpaper
    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.updateWallpaper(WallpaperOption.CUSTOM_URI.id, uri.toString())
            viewModel.showMessage("Custom wallpaper applied")
        }
    }

    // Zero-permission Photo Picker for profile avatar
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.updateProfileAvatarUri(uri.toString())
            viewModel.showMessage("Profile avatar updated")
        }
    }

    // SAF picker for inspecting Chrome .crx / .zip extension packages
    val extensionFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.inspectAndAddExtensionFromUri(uri)
        }
    }

    // SAF picker for installing signed Mozilla Firefox .xpi add-on packages
    val extensionXpiPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.installGeckoAddonFromFileUri(uri)
        }
    }

    // SAF launchers & passphrase state for Local Profile JSON Export / Import
    var pendingExportIncludeLogins by remember { mutableStateOf(false) }
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var showExportPassphraseDialog by remember { mutableStateOf(false) }
    var exportPassDraft by remember { mutableStateOf("") }
    var pendingImportUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var showImportPassphraseDialog by remember { mutableStateOf(false) }
    var importPassDraft by remember { mutableStateOf("") }

    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            viewModel.exportProfileBackupToUri(
                uri = uri,
                includeLogins = pendingExportIncludeLogins,
                passphrase = pendingExportPassphrase
            )
        }
        pendingExportPassphrase = null
        exportPassDraft = ""
    }
    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.isBackupUriEncrypted(uri) { isEncrypted ->
                if (isEncrypted) {
                    pendingImportUri = uri
                    importPassDraft = ""
                    showImportPassphraseDialog = true
                } else {
                    viewModel.importProfileBackupFromUri(uri, null)
                }
            }
        }
    }

    // System Voice Search launcher
    val voiceSearchLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                viewModel.openUrlOrSearch(spoken)
            }
        }
    }

    // Runtime notification permission on Android 13+ for download progress alerts
    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    // Optional coarse location permission requested only when the user taps GPS in Weather widget
    val weatherLocationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.fetchWeatherWithGps()
        } else {
            viewModel.showMessage("Location permission denied — pick a city manually")
        }
    }

    fun requestWeatherGpsLocation() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.fetchWeatherWithGps()
        } else {
            weatherLocationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    fun ensureDownloadNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val activeTab = tabs.firstOrNull { it.id == uiState.activeTabId } ?: tabs.firstOrNull()
    val activeRenderState = activeTab?.let { engineTabStates[it.id] }
    val activeTabDetectedMedia = uiState.detectedMediaByTab[uiState.activeTabId].orEmpty()
    val activeTabFullMediaCount = remember(activeTabDetectedMedia) {
        activeTabDetectedMedia.count { !it.isSmallPreview }
    }
    val pinnedExtensions = remember(extensions) {
        extensions.filter { it.isEnabled && it.pinnedToToolbar }
    }

    // Global back handling for overlays & Browser history
    BackHandler(
        enabled = activePopupWebView != null ||
            uiState.pendingExternalAppPrompt != null ||
            uiState.longPressTarget != null ||
            uiState.isVideoGrabberPopupOpen ||
            uiState.isAiAssistantOpen ||
            uiState.isActionMenuOpen ||
            uiState.isTabsPopupOpen ||
            uiState.isAppsDrawerOpen ||
            uiState.isProfileSheetOpen ||
            uiState.isSiteSecurityOpen ||
            uiState.currentScreen != AppScreen.HOME
    ) {
        viewModel.navigateBack()
    }

    val activeThemeMode = AppThemeMode.fromId(preferences.themeModeId)
    LaunchedEffect(activeThemeMode.isGlassy) {
        com.example.engine.GeckoEngineAdapter.setGlassyTextureBackend(activeThemeMode.isGlassy)
    }

    var isWeb3WalletPopupOpen by remember { mutableStateOf(false) }
    var isWeb3WalletPopupMinimized by remember { mutableStateOf(false) }
    var walletBubbleOffsetX by remember { mutableStateOf(0f) }
    var walletBubbleOffsetY by remember { mutableStateOf(0f) }

    BeeSurfTheme(
        themeMode = activeThemeMode,
        accentOption = AccentOption.fromId(preferences.accentColorId),
        translucency = preferences.glassTranslucency,
        blurRadiusDp = preferences.glassBlurDp,
        reflection = preferences.glassReflection
    ) {
        CompositionLocalProvider(LocalHazeState provides rootHazeState) {
        val baseGlassStyle = LocalGlassStyle.current
        val view = LocalView.current
        val useLightSystemBars = when (uiState.currentScreen) {
            AppScreen.HOME -> false // Home always displays photographic dark-scrim wallpaper
            AppScreen.BROWSER -> activeRenderState?.isPageLight ?: !baseGlassStyle.isDark
            else -> !baseGlassStyle.isDark
        }
        SideEffect {
            val window = (context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = useLightSystemBars
            insetsController.isAppearanceLightNavigationBars = useLightSystemBars
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when (uiState.currentScreen) {
                AppScreen.HOME -> {
                    HomeScreen(
                        preferences = preferences,
                        speedDialItems = speedDial,
                        widgetsState = homeWidgetsState,
                        shouldFocusSearch = uiState.isSearchOmniboxFocused,
                        isBlurredOverlayActive = uiState.isActionMenuOpen ||
                            uiState.isTabsPopupOpen ||
                            uiState.isAppsDrawerOpen ||
                            uiState.isAiAssistantOpen,
                        onConsumeSearchFocus = viewModel::consumeSearchFocus,
                        onOpenSettings = { viewModel.navigateTo(AppScreen.SETTINGS) },
                        onOpenProfile = { viewModel.setProfileSheetOpen(true) },
                        onSubmitQuery = { viewModel.openUrlOrSearch(it) },
                        onSelectSearchEngine = viewModel::updateSearchEngine,
                        onVoiceSearchClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search in BeeSurf")
                            }
                            runCatching { voiceSearchLauncher.launch(intent) }
                                .onFailure { viewModel.showMessage("Voice recognition is not available on this device") }
                        },
                        onVisualSearchClick = {
                            viewModel.openUrlOrSearch("https://lens.google.com/upload")
                        },
                        onShortcutClick = { shortcut -> viewModel.openUrlOrSearch(shortcut.url) },
                        onAddShortcut = viewModel::addSpeedDialShortcut,
                        onUpdateShortcut = viewModel::updateSpeedDialShortcut,
                        onDeleteShortcut = viewModel::deleteSpeedDialShortcut,
                        onMoveShortcut = viewModel::moveSpeedDialOrder,
                        onAddWidget = viewModel::addHomeWidget,
                        onRemoveWidget = viewModel::removeHomeWidget,
                        onMoveWidget = viewModel::moveHomeWidget,
                        onToggleClockVariant = viewModel::toggleClockAnalogMode,
                        onSearchWeatherCities = viewModel::searchWeatherCities,
                        onSelectWeatherCity = viewModel::selectWeatherCity,
                        onRequestWeatherGps = ::requestWeatherGpsLocation,
                        onRefreshWeather = viewModel::refreshWeather,
                        onUpdateQuickEvent = viewModel::updateQuickEvent,
                        onUpdateDockShortcut = viewModel::updateDockShortcut
                    )
                }

                AppScreen.BROWSER -> {
                    BrowserScreen(
                        activeTab = activeTab,
                        onSwipeTab = { step ->
                            val group = tabs.filter { it.isPrivate == (activeTab?.isPrivate == true) }
                            val index = group.indexOfFirst { it.id == activeTab?.id }
                            if (index >= 0) group.getOrNull(index + step)?.let(viewModel::selectTab)
                        },
                        renderState = activeRenderState,
                        preferences = preferences,
                        bookmarks = bookmarks,
                        history = history,
                        pinnedExtensions = pinnedExtensions,
                        detectedMediaCount = activeTabFullMediaCount,
                        activePopupWebView = activePopupWebView,
                        onClosePopupWebView = viewModel::closePopupWebView,
                        isBlurredOverlayActive = uiState.isActionMenuOpen ||
                            uiState.isTabsPopupOpen ||
                            uiState.isAppsDrawerOpen ||
                            uiState.isAiAssistantOpen ||
                            uiState.isVideoGrabberPopupOpen ||
                            activePopupWebView != null,
                        isChromeVisible = uiState.isBrowserChromeVisible ||
                            uiState.isActionMenuOpen ||
                            uiState.isTabsPopupOpen ||
                            uiState.isAppsDrawerOpen,
                        shouldFocusAddressBar = uiState.isSearchOmniboxFocused,
                        longPressTarget = uiState.longPressTarget,
                        pendingExternalAppPrompt = uiState.pendingExternalAppPrompt,
                        onConsumeAddressFocus = viewModel::consumeSearchFocus,
                        onVisibleBarInsetsChanged = viewModel::updateVisibleBarInsets,
                        getTabWebView = viewModel::getOrCreateActiveTabView,
                        onOpenProfile = { viewModel.toggleBrowserToolsMenu() },
                        onOpenSiteSecurity = { viewModel.setSiteSecurityOpen(true) },
                        onOpenVideoGrabber = viewModel::openVideoGrabberPopup,
                        onToggleBookmark = viewModel::toggleBookmarkForActivePage,
                        onNavigateUrl = { viewModel.openUrlOrSearch(it) },
                        onReloadOrStop = viewModel::reloadOrStopActiveTab,
                        onOpenExtensions = { viewModel.openExtensionsPicker() },
                        onDismissLongPress = viewModel::dismissLongPress,
                        onLongPressOpenInApp = viewModel::openUrlInExternalApp,
                        onLongPressOpenNewTab = { url ->
                            viewModel.dismissLongPress()
                            viewModel.openUrlOrSearch(url, openInNewTab = true, isPrivate = false)
                        },
                        onLongPressOpenBackgroundTab = { url ->
                            viewModel.dismissLongPress()
                            viewModel.openUrlInBackgroundTab(url)
                        },
                        onLongPressOpenIncognitoTab = { url ->
                            viewModel.dismissLongPress()
                            viewModel.openUrlOrSearch(url, openInNewTab = true, isPrivate = true)
                        },
                        onLongPressCopyText = { text, label ->
                            viewModel.dismissLongPress()
                            clipboardManager.setText(AnnotatedString(text))
                            viewModel.showMessage("$label copied to clipboard")
                        },
                        onLongPressSaveImage = { imageUrl ->
                            ensureDownloadNotifPermission()
                            viewModel.saveImageFromLongPress(imageUrl)
                        },
                        onConfirmExternalApp = viewModel::confirmExternalAppPrompt,
                        onStayInBrowserForExternalApp = viewModel::stayInBrowserForExternalApp,
                        onDismissExternalAppPrompt = viewModel::dismissExternalAppPrompt
                    )
                }

                AppScreen.TABS -> {
                    VerticalTabManagerScreen(
                        tabs = tabs,
                        closedTabs = closedTabs,
                        activeTabId = uiState.activeTabId,
                        showPrivate = uiState.showPrivateTabsInManager,
                        onTogglePrivate = viewModel::setPrivateTabsFilter,
                        onSelectTab = viewModel::selectTab,
                        onCloseTab = viewModel::closeTab,
                        onDuplicateTab = viewModel::duplicateTab,
                        onMoveTab = viewModel::moveTabOrder,
                        onNewTab = { isPriv -> viewModel.createNewTab(isPrivate = isPriv) },
                        onRestoreClosedTab = viewModel::restoreClosedTab,
                        onCloseAllPrivate = viewModel::closeAllPrivateTabs,
                        onBack = { viewModel.navigateBack() }
                    )
                }

                AppScreen.SETTINGS -> {
                    SettingsScreen(
                        preferences = preferences,
                        engineCapabilities = viewModel.engineCapabilities,
                        extensionCount = extensions.size,
                        activeFilterRuleCount = filterRules.count { it.isEnabled },
                        onBack = { viewModel.navigateBack() },
                        onOpenProfileSheet = { viewModel.setProfileSheetOpen(true) },
                        onPickCustomWallpaper = {
                            wallpaperPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onTranslucencyChange = viewModel::updateGlassTranslucency,
                        onBlurChange = viewModel::updateGlassBlurDp,
                        onReflectionChange = viewModel::updateGlassReflection,
                        onThemeModeChange = viewModel::updateThemeMode,
                        onAccentColorChange = viewModel::updateAccentColor,
                        onWallpaperChange = { id -> viewModel.updateWallpaper(id) },
                        onSpeedDialLayoutChange = viewModel::updateSpeedDialLayout,
                        onToggleGreetingWidget = viewModel::updateShowGreetingWidget,
                        onToggleSpeedDialWidget = viewModel::updateShowSpeedDialWidget,
                        onSearchEngineChange = viewModel::updateSearchEngine,
                        browserEngineId = viewModel.activeEngineId,
                        onBrowserEngineChange = viewModel::setBrowserEngine,
                        onWeb3ChainChange = viewModel::selectWeb3Network,
                        onCustomRpcSave = {
                            viewModel.updateCustomRpcUrl(it)
                            viewModel.showMessage("Custom RPC preference saved")
                        },
                        onToggleDappInjection = viewModel::updateDappInjectionEnabled,
                        onOpenWeb3Wallet = { viewModel.navigateTo(AppScreen.WEB3_WALLET) },
                        onOpenExtensions = { viewModel.navigateTo(AppScreen.EXTENSIONS) },
                        onToggleAdBlocker = viewModel::updateAdBlockerEnabled,
                        onToggleHttpsOnly = viewModel::updateHttpsOnlyEnabled,
                        onToggleDoNotTrack = viewModel::updateDoNotTrackEnabled,
                        onToggleBlock3pCookies = viewModel::updateBlockThirdPartyCookies,
                        onDohProviderChange = viewModel::updateDohProvider,
                        onClearHistory = viewModel::clearHistory,
                        onClearCacheAndCookies = { viewModel.clearCacheAndCookies(clearCookies = true) },
                        onOpenAdBlocker = { viewModel.navigateTo(AppScreen.AD_BLOCKER) },
                        onToggleWifiOnlyDownloads = viewModel::updateWifiOnlyDownloads,
                        onToggleAutoDetectMedia = viewModel::updateAutoDetectMedia,
                        onOpenDownloads = { viewModel.navigateTo(AppScreen.DOWNLOADS) },
                        onOpenVideoGrabber = { viewModel.navigateTo(AppScreen.VIDEO_GRABBER) }
                    )
                }

                AppScreen.WEB3_WALLET -> {
                    val savedCustomNets = remember(preferences.customWeb3NetworksJson) {
                        com.example.wallet.SupportedWeb3Networks.parseCustomNetworks(preferences.customWeb3NetworksJson)
                    }
                    val savedHiddenNets = remember(preferences.hiddenWeb3NetworkIds) {
                        preferences.hiddenWeb3NetworkIds.split(",").filter { it.isNotBlank() }.toSet()
                    }
                    val savedHiddenTokens = remember(preferences.hiddenWeb3TokenIds) {
                        preferences.hiddenWeb3TokenIds.split(",").filter { it.isNotBlank() }.toSet()
                    }
                    LaunchedEffect(savedCustomNets, savedHiddenNets) {
                        com.example.wallet.SupportedWeb3Networks.syncState(savedCustomNets, savedHiddenNets)
                    }
                    Web3WalletScreen(
                        walletState = walletState,
                        activeChainId = preferences.activeWeb3ChainId,
                        onBack = { viewModel.navigateBack() },
                        onCreateWallet = viewModel::createWallet,
                        onImportMnemonic = viewModel::importWalletMnemonic,
                        onImportPrivateKey = viewModel::importWalletPrivateKey,
                        onImportWatchAddress = viewModel::importWatchOnlyAddress,
                        onUnlock = viewModel::unlockWallet,
                        onLock = viewModel::lockWallet,
                        onDismissNewMnemonic = viewModel::clearNewlyCreatedMnemonic,
                        onAddAccount = viewModel::addWalletAccount,
                        onSelectAccount = viewModel::selectWalletAccount,
                        onSelectNetwork = viewModel::selectWeb3Network,
                        onRefreshRpc = { viewModel.refreshWalletRpcTelemetry() },
                        onLookupErc20Metadata = viewModel::lookupErc20Metadata,
                        onClearErc20Lookup = viewModel::clearErc20Lookup,
                        onAddCustomToken = viewModel::addCustomErc20Token,
                        onRemoveCustomToken = viewModel::removeCustomErc20Token,
                        onEstimateSendGas = viewModel::estimateSendGas,
                        onConfirmSend = viewModel::sendEvmTransaction,
                        onClearSendTxState = viewModel::clearSendTxState,
                        onResetVault = viewModel::resetVault,
                        onOpenInBrowser = { url -> viewModel.openUrlOrSearch(url) },
                        onNotify = viewModel::showMessage,
                        hiddenNetworkIds = savedHiddenNets,
                        hiddenTokenIds = savedHiddenTokens,
                        onAddCustomNetwork = viewModel::addCustomWeb3Network,
                        onRemoveNetwork = viewModel::removeOrHideWeb3Network,
                        onRestoreDefaultNetworks = viewModel::restoreDefaultWeb3Networks,
                        onHideToken = viewModel::hideWeb3Token,
                        onRestoreHiddenTokens = viewModel::restoreHiddenWeb3Tokens
                    )
                }

                AppScreen.EXTENSIONS -> {
                    ExtensionsScreen(
                        extensions = extensions,
                        capabilities = viewModel.engineCapabilities,
                        geckoAddons = geckoAddons,
                        amoCatalog = amoCatalog,
                        isAmoLoading = isAmoLoading,
                        amoError = amoError,
                        amoSearchQuery = amoSearchQuery,
                        amoFilter = amoFilter,
                        isGeckoAddonBusy = isGeckoAddonBusy,
                        onBack = { viewModel.navigateBack() },
                        onPickExtensionArchive = {
                            extensionFilePicker.launch(arrayOf("application/zip", "application/x-chrome-extension", "application/octet-stream", "*/*"))
                        },
                        onPickXpiArchive = {
                            extensionXpiPicker.launch(arrayOf("application/x-xpinstall", "application/zip", "application/octet-stream", "*/*"))
                        },
                        onCreateUserScript = viewModel::createUserScriptExtension,
                        onToggleEnabled = viewModel::setExtensionEnabled,
                        onTogglePinned = viewModel::setExtensionPinned,
                        onRemove = viewModel::removeExtension,
                        onRefreshGeckoAddons = viewModel::refreshGeckoAddons,
                        onUpdateAllGeckoAddons = viewModel::updateAllGeckoAddons,
                        onToggleGeckoAddonEnabled = viewModel::setGeckoAddonEnabled,
                        onToggleGeckoAddonPrivate = viewModel::setGeckoAddonPrivateBrowsing,
                        onUninstallGeckoAddon = viewModel::uninstallGeckoAddon,
                        onOpenGeckoAddonPopup = viewModel::openGeckoAddonPopup,
                        onOpenGeckoAddonPage = viewModel::openGeckoAddonPage,
                        onOpenOfficialAmoStore = viewModel::openOfficialAmoStore,
                        onAmoSearchQueryChange = viewModel::updateAmoSearchQuery,
                        onAmoSearchSubmit = viewModel::searchAmoAddons,
                        onAmoFilterSelect = { filter -> viewModel.loadAmoCatalog(filter, forceReload = true) },
                        onInstallAmoAddon = viewModel::installGeckoAddonFromAmo
                    )
                }

                AppScreen.DOWNLOADS -> {
                    ForceLightTheme {
                    DownloadsScreen(
                        downloads = downloads,
                        preferences = preferences,
                        onBack = { viewModel.navigateBack() },
                        onEnqueueManualUrl = { url, name ->
                            ensureDownloadNotifPermission()
                            viewModel.startDownload(url, name, "application/octet-stream")
                        },
                        onPause = viewModel.downloadManager::pauseDownload,
                        onResume = viewModel.downloadManager::resumeDownload,
                        onCancel = viewModel.downloadManager::cancelDownload,
                        onDelete = viewModel.downloadManager::deleteDownloadRecord,
                        onDeleteWithOption = viewModel.downloadManager::deleteDownloadRecord,
                        onOpenFile = { entity ->
                            if (!viewModel.downloadManager.openDownloadedFile(entity)) {
                                viewModel.showMessage("No compatible viewer app found for ${entity.fileName}")
                            }
                        },
                        onShareFile = { entity ->
                            if (!viewModel.downloadManager.shareDownloadedFile(entity)) {
                                viewModel.showMessage("Unable to share ${entity.fileName}")
                            }
                        },
                        onUpdateMaxConcurrent = viewModel::updateMaxConcurrentDownloads,
                        onUpdatePartsPerFile = viewModel::updateDownloadPartsPerFile,
                        onToggleSpeedLimit = viewModel::updateSpeedLimitEnabled,
                        onUpdateSpeedLimitKb = viewModel::updateSpeedLimitKbPerSec,
                        onToggleApplySpeedLimitToAll = viewModel::updateApplySpeedLimitToAll,
                        onOpenAdBlocker = { viewModel.navigateTo(AppScreen.AD_BLOCKER) },
                        onOpenVideoGrabber = { viewModel.navigateTo(AppScreen.VIDEO_GRABBER) }
                    )
                    }
                }

                AppScreen.VIDEO_GRABBER, AppScreen.VIDEO_HUB -> {
                    val mediaList = activeTabDetectedMedia.filterNot { it.isSmallPreview }
                    val savedVideos = downloads.filter {
                        it.status == DownloadStatus.COMPLETED &&
                            (it.mimeType.startsWith("video/") || it.mimeType.startsWith("audio/"))
                    }
                    VideoGrabberScreen(
                        isVideoHubMode = uiState.currentScreen == AppScreen.VIDEO_HUB,
                        detectedMedia = mediaList,
                        completedMediaDownloads = savedVideos,
                        onBack = { viewModel.navigateBack() },
                        onRescanActiveTab = viewModel::resetAndRescanActiveTabMedia,
                        onQueueDownload = { res ->
                            ensureDownloadNotifPermission()
                            viewModel.downloadDetectedMedia(res)
                        },
                        onPlayExternal = { url, _ ->
                            viewModel.openUrlOrSearch(url, openInNewTab = true)
                        },
                        onOpenLocalFile = { entity ->
                            viewModel.downloadManager.openDownloadedFile(entity)
                        },
                        onOpenCastPicker = {
                            if (!viewModel.downloadManager.openSystemCastPicker()) {
                                viewModel.showMessage("System Cast settings unavailable on this device")
                            }
                        }
                    )
                }

                AppScreen.BOOKMARKS -> {
                    BookmarksScreen(
                        bookmarks = bookmarks,
                        onBack = { viewModel.navigateBack() },
                        onOpenUrl = { viewModel.openUrlOrSearch(it) },
                        onAddBookmark = viewModel::addBookmark,
                        onDeleteBookmark = viewModel::deleteBookmark,
                        preferences = preferences
                    )
                }

                AppScreen.HISTORY -> {
                    HistoryScreen(
                        history = history,
                        onBack = { viewModel.navigateBack() },
                        onOpenUrl = { viewModel.openUrlOrSearch(it) },
                        onDeleteItem = viewModel::deleteHistoryItem,
                        onClearAll = viewModel::clearHistory,
                        preferences = preferences
                    )
                }

                AppScreen.AD_BLOCKER -> {
                    AdBlockerScreen(
                        preferences = preferences,
                        filterRules = filterRules,
                        sessionBlockedCount = uiState.totalSessionBlocked,
                        onBack = { viewModel.navigateBack() },
                        onToggleAdBlocker = viewModel::updateAdBlockerEnabled,
                        onToggleHttpsOnly = viewModel::updateHttpsOnlyEnabled,
                        onToggleDnt = viewModel::updateDoNotTrackEnabled,
                        onAddRule = viewModel::addFilterRule,
                        onToggleRule = viewModel::toggleFilterRule,
                        onDeleteRule = viewModel::deleteFilterRule
                    )
                }
            }

            // Show floating Liquid Glass Bottom Navigation, Center Action Menu & Tabs Popup on HOME and BROWSER screens
            val showFloatingBottomBar = uiState.currentScreen == AppScreen.HOME || uiState.currentScreen == AppScreen.BROWSER
            if (showFloatingBottomBar) {
                val floatingChromeGlassStyle = baseGlassStyle

                val activePageUrl = activeRenderState?.url?.ifBlank { activeTab?.url } ?: activeTab?.url.orEmpty()
                val activePageTitle = activeRenderState?.title?.ifBlank { activeTab?.title } ?: activeTab?.title.orEmpty()
                val isCurrentPageBookmarked = activePageUrl.startsWith("http") &&
                    bookmarks.any { it.url.equals(activePageUrl, ignoreCase = true) }
                val activeExtensionCount = extensions.count { it.isEnabled }
                val activeDownloadsCount = downloads.count {
                    it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
                }

                CompositionLocalProvider(LocalGlassStyle provides floatingChromeGlassStyle) {
                    CenterActionMenuOverlay(
                        visible = uiState.isActionMenuOpen,
                        activeExtensionCount = activeExtensionCount,
                        onDismiss = viewModel::dismissActionMenu,
                        onSelect = { item ->
                            when (item) {
                                ActionMenuItemType.NEW_TAB -> {
                                    viewModel.dismissActionMenu()
                                    isWeb3WalletPopupOpen = true
                                    isWeb3WalletPopupMinimized = false
                                }
                                ActionMenuItemType.VIDEO_GRABBER -> {
                                    viewModel.dismissActionMenu()
                                    if (uiState.currentScreen == AppScreen.BROWSER) {
                                        viewModel.openVideoGrabberPopup()
                                    } else {
                                        viewModel.navigateTo(AppScreen.VIDEO_GRABBER)
                                    }
                                }
                                ActionMenuItemType.EXTENSIONS -> {
                                    viewModel.dismissActionMenu()
                                    viewModel.openExtensionsPicker()
                                }
                                ActionMenuItemType.GEMINI_AI -> {
                                    viewModel.openAiAssistant(AiAssistantMode.GEMINI)
                                }
                                ActionMenuItemType.MUSE_AI -> {
                                    viewModel.openAiAssistant(AiAssistantMode.MUSE)
                                }
                                ActionMenuItemType.BROWSER_MENU -> {
                                    viewModel.hideBrowserChrome()
                                }
                            }
                        }
                    )

                    AppsPowerToolsOverlay(
                        visible = uiState.isAppsDrawerOpen,
                        bookmarkCount = bookmarks.size,
                        activeDownloadsCount = activeDownloadsCount,
                        adBlockerEnabled = preferences.adBlockerEnabled,
                        desktopModeEnabled = uiState.activeTabId in uiState.desktopModeTabIds,
                        isLightThemeMode = AppThemeMode.fromId(preferences.themeModeId).let { it == AppThemeMode.LIGHT_FROST || it == AppThemeMode.GLASSY_LIGHT },
                        isCurrentPageBookmarked = isCurrentPageBookmarked,
                        onDismiss = viewModel::dismissAppsDrawer,
                        onAction = { action ->
                            when (action) {
                                PowerToolAction.WEB3_WALLET -> viewModel.navigateTo(AppScreen.WEB3_WALLET)
                                PowerToolAction.BOOKMARKS -> viewModel.navigateTo(AppScreen.BOOKMARKS)
                                PowerToolAction.DOWNLOADS -> viewModel.navigateTo(AppScreen.DOWNLOADS)
                                PowerToolAction.EXTENSIONS -> viewModel.navigateTo(AppScreen.EXTENSIONS)
                                PowerToolAction.TOGGLE_AD_BLOCKER -> viewModel.toggleAdBlockerLive()
                                PowerToolAction.FIND_IN_PAGE -> {
                                    viewModel.dismissAppsDrawer()
                                    viewModel.openFindInPage()
                                }
                                PowerToolAction.TOGGLE_DESKTOP_VIEW -> viewModel.toggleDesktopModeLive()
                                PowerToolAction.TOGGLE_AUTO_THEME -> viewModel.toggleDayNightMode()
                                PowerToolAction.SETTINGS -> viewModel.navigateTo(AppScreen.SETTINGS)
                                PowerToolAction.HISTORY -> viewModel.navigateTo(AppScreen.HISTORY)
                                PowerToolAction.SAVE_PAGE -> {
                                    viewModel.dismissAppsDrawer()
                                    if (activePageUrl.startsWith("http")) {
                                        viewModel.toggleBookmarkForActivePage()
                                    } else {
                                        viewModel.navigateTo(AppScreen.BOOKMARKS)
                                    }
                                }
                                PowerToolAction.SHARE_PAGE -> {
                                    viewModel.dismissAppsDrawer()
                                    if (activePageUrl.startsWith("http")) {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, activePageTitle.ifBlank { "Shared from BeeSurf" })
                                            putExtra(Intent.EXTRA_TEXT, activePageUrl)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(shareIntent, "Share page"))
                                        }.onFailure {
                                            viewModel.showMessage("No share target available")
                                        }
                                    } else {
                                        viewModel.showMessage("Open a website first to share it")
                                    }
                                }
                            }
                        }
                    )

                    BrowserToolsMenuOverlay(
                        visible = uiState.isBrowserToolsMenuOpen && uiState.currentScreen == AppScreen.BROWSER,
                        orderCsv = preferences.browserMenuOrderCsv,
                        hiddenCsv = preferences.browserMenuHiddenCsv,
                        canGoBack = activeRenderState?.canGoBack == true,
                        canGoForward = activeRenderState?.canGoForward == true,
                        isBookmarked = bookmarks.any { it.url == activeRenderState?.url },
                        adBlockerEnabled = preferences.adBlockerEnabled,
                        isDarkMode = preferences.themeModeId != "AURA_LIGHT",
                        isDesktopMode = uiState.activeTabId in uiState.desktopModeTabIds,
                        onSaveOrder = viewModel::updateBrowserMenuOrderCsv,
                        onSaveHidden = viewModel::updateBrowserMenuHiddenCsv,
                        onBack = viewModel::goBackInActiveTab,
                        onForward = viewModel::goForwardInActiveTab,
                        onToggleBookmark = viewModel::toggleBookmarkForActivePage,
                        onRefresh = viewModel::reloadOrStopActiveTab,
                        onOpenSettings = { viewModel.navigateTo(AppScreen.SETTINGS) },
                        onItemClick = { item ->
                            val currentUrl = activeRenderState?.url.orEmpty()
                            val activeTab = tabs.firstOrNull { it.id == uiState.activeTabId }
                            when (item) {
                                BrowserMenuItemId.INCOGNITO -> viewModel.createNewTab(isPrivate = true, url = "about:blank", navigateToHomeIfBlank = false)
                                BrowserMenuItemId.CLONE_TAB -> activeTab?.let { viewModel.duplicateTab(it) }
                                BrowserMenuItemId.BLOCK_ADS -> viewModel.toggleAdBlockerLive()
                                BrowserMenuItemId.DARK_MODE -> {
                                    val next = if (preferences.themeModeId == "AURA_LIGHT") "DARK_OBSIDIAN" else "AURA_LIGHT"
                                    viewModel.updateThemeMode(next)
                                }
                                BrowserMenuItemId.DESKTOP_SITE -> viewModel.toggleDesktopModeLive()
                                BrowserMenuItemId.FIND_IN_PAGE -> viewModel.openFindInPage()
                                BrowserMenuItemId.TRANSLATE -> if (currentUrl.startsWith("http")) {
                                    val enc = android.net.Uri.encode(currentUrl)
                                    viewModel.openUrlOrSearch("https://translate.google.com/translate?sl=auto&tl=bn&u=$enc", openInNewTab = true)
                                }
                                BrowserMenuItemId.VIEW_SOURCE -> if (currentUrl.startsWith("http")) {
                                    viewModel.openUrlOrSearch("view-source:$currentUrl", openInNewTab = true)
                                }
                                BrowserMenuItemId.COPY_LINK -> if (currentUrl.isNotBlank()) {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("URL", currentUrl))
                                    viewModel.showMessage("Link copied")
                                }
                                BrowserMenuItemId.COPY_ALL_LINKS -> {
                                    val allUrls = tabs.map { it.url }.filter { it.startsWith("http") }.joinToString("\n")
                                    if (allUrls.isNotBlank()) {
                                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText("All Tab URLs", allUrls))
                                        viewModel.showMessage("All tab links copied")
                                    }
                                }
                                BrowserMenuItemId.SHARE_LINK -> if (currentUrl.isNotBlank()) {
                                    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_TEXT, currentUrl)
                                    }
                                    runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Share link")) }
                                }
                                BrowserMenuItemId.ADD_BOOKMARK -> viewModel.toggleBookmarkForActivePage()
                                BrowserMenuItemId.BOOKMARK_ALL -> {
                                    tabs.filter { it.url.startsWith("http") }.forEach {
                                        viewModel.addBookmark(it.title.ifBlank { it.url }, it.url, "Tabs")
                                    }
                                    viewModel.showMessage("All tabs bookmarked")
                                }
                                BrowserMenuItemId.HISTORY -> viewModel.navigateTo(AppScreen.HISTORY)
                                BrowserMenuItemId.BOOKMARKS -> viewModel.navigateTo(AppScreen.BOOKMARKS)
                                BrowserMenuItemId.DOWNLOADS -> viewModel.navigateTo(AppScreen.DOWNLOADS)
                                BrowserMenuItemId.CLEAR_DATA -> viewModel.clearCacheAndCookies(clearCookies = true)
                                BrowserMenuItemId.ADBLOCK_FILTERS -> viewModel.navigateTo(AppScreen.AD_BLOCKER)
                                BrowserMenuItemId.SITE_SETTINGS -> viewModel.setSiteSecurityOpen(true)
                                BrowserMenuItemId.SETTINGS -> viewModel.navigateTo(AppScreen.SETTINGS)
                                BrowserMenuItemId.ABOUT -> viewModel.navigateTo(AppScreen.SETTINGS)
                                BrowserMenuItemId.EXIT_BROWSER -> (context as? android.app.Activity)?.finish()
                            }
                        },
                        onDismiss = viewModel::dismissBrowserToolsMenu
                    )

                    TabsPopupOverlay(
                        visible = uiState.isTabsPopupOpen,
                        tabs = tabs,
                        closedTabs = closedTabs,
                        activeTabId = uiState.activeTabId,
                        showPrivate = uiState.showPrivateTabsInManager,
                        onTogglePrivate = viewModel::setPrivateTabsFilter,
                        onSelectTab = viewModel::selectTab,
                        onCloseTab = viewModel::closeTab,
                        onNewTab = { isPriv -> viewModel.createNewTab(isPrivate = isPriv) },
                        onRestoreClosedTab = { closed ->
                            viewModel.dismissTabsPopup()
                            viewModel.restoreClosedTab(closed)
                        },
                        onCloseAllPrivate = viewModel::closeAllPrivateTabs,
                        onDismiss = viewModel::dismissTabsPopup
                    )

                    val anyNavOverlayOpen = uiState.isActionMenuOpen ||
                        uiState.isBrowserToolsMenuOpen ||
                        uiState.isTabsPopupOpen ||
                        uiState.isAppsDrawerOpen ||
                        uiState.isAiAssistantOpen ||
                        uiState.isVideoGrabberPopupOpen

                    BottomGlassNavBar(
                        isActionMenuOpen = uiState.isActionMenuOpen,
                        isHomeActive = uiState.currentScreen == AppScreen.HOME,
                        isTabsActive = uiState.isTabsPopupOpen,
                        isAppsActive = uiState.isAppsDrawerOpen,
                        isSearchActive = uiState.isSearchOmniboxFocused,
                        isCollapsed = uiState.currentScreen == AppScreen.BROWSER &&
                            !uiState.isBrowserChromeVisible &&
                            !anyNavOverlayOpen,
                        canGoBack = activeRenderState?.canGoBack == true,
                        canGoForward = activeRenderState?.canGoForward == true,
                        tabCount = tabs.size,
                        onHomeClick = { viewModel.navigateTo(AppScreen.HOME) },
                        onSearchClick = { viewModel.requestSearchFocus() },
                        onCenterOrbClick = viewModel::toggleActionMenu,
                        onTabsClick = viewModel::toggleTabsPopup,
                        onAppsClick = viewModel::toggleAppsDrawer,
                        onBackClick = {
                            viewModel.dismissActionMenu()
                            viewModel.goBackInActiveTab()
                        },
                        onForwardClick = {
                            viewModel.dismissActionMenu()
                            viewModel.goForwardInActiveTab()
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    if (uiState.currentScreen == AppScreen.BROWSER && !uiState.isBrowserChromeVisible && !anyNavOverlayOpen) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(72.dp)
                                .pointerInput(Unit) {
                                    var totalDrag = 0f
                                    detectVerticalDragGestures(
                                        onDragStart = { totalDrag = 0f },
                                        onVerticalDrag = { _, dragAmount ->
                                            totalDrag += dragAmount
                                            if (totalDrag < -24f) {
                                                viewModel.showBrowserChrome()
                                                totalDrag = 0f
                                            }
                                        }
                                    )
                                }
                        )
                    }
                }
            }

            // In-app Gemini AI / Muse AI Assistant Sheet (BYOK Direct HTTPS)
            GeminiAssistantSheet(
                visible = uiState.isAiAssistantOpen,
                aiState = aiAssistantState,
                activePageTitle = activeRenderState?.title?.ifBlank { activeTab?.title } ?: activeTab?.title,
                activePageUrl = activeRenderState?.url?.ifBlank { activeTab?.url } ?: activeTab?.url,
                onSwitchMode = viewModel::switchAiAssistantMode,
                onSendPrompt = viewModel::sendAiPrompt,
                onSaveApiConfig = viewModel::saveAiApiConfig,
                onDismissMissingKeyPrompt = viewModel::dismissAiMissingKeyPrompt,
                onClearChat = viewModel::clearAiChat,
                onCopiedNotice = viewModel::showMessage,
                onDismiss = viewModel::dismissAiAssistant
            )

            FindInPageBar(
                visible = uiState.isFindInPageOpen,
                onFind = { query, forward -> viewModel.findInActiveTab(query, forward) },
                onClose = viewModel::closeFindInPage
            )

            if (isExtensionsPickerOpen) {
                ExtensionsQuickPickerDialog(
                    addons = geckoAddons,
                    isGeckoActive = viewModel.engineCapabilities.engineId == "gecko",
                    onSelectAddon = { addon -> viewModel.openGeckoAddonPopup(addon.id) },
                    onOpenManageScreen = { viewModel.navigateTo(AppScreen.EXTENSIONS) },
                    onOpenAmoStore = { viewModel.openOfficialAmoStore() },
                    onDismiss = { viewModel.dismissExtensionsPicker() }
                )
            }

            activeGeckoAddonPopup?.let { addonPopup ->
                GeckoAddonPopupDialog(
                    popup = addonPopup,
                    onOpenInTab = { url ->
                        viewModel.closeGeckoAddonPopup()
                        // MetaMask's full-page UI is home.html, not the small popup page
                        val target = if (addonPopup.name.contains("metamask", ignoreCase = true)) {
                            url.substringBefore('?').substringBefore('#').substringBeforeLast('/') + "/home.html"
                        } else {
                            url
                        }
                        viewModel.openGeckoAddonPage(target)
                    },
                    onDismiss = {
                        viewModel.closeGeckoAddonPopup()
                    }
                )
            }

            pendingGeckoInstallPrompt?.let { addonPrompt ->
                GeckoAddonInstallDialog(
                    prompt = addonPrompt,
                    onConfirm = { allowPrivate ->
                        viewModel.respondToGeckoInstallPrompt(allow = true, allowPrivateBrowsing = allowPrivate)
                    },
                    onDismiss = {
                        viewModel.dismissGeckoInstallPrompt()
                    }
                )
            }

            PopupConfirmDialog(
                prompt = uiState.pendingPopup,
                onConfirm = viewModel::confirmPendingPopup,
                onDismiss = viewModel::dismissPendingPopup
            )

            // 1DM-style Floating Liquid Glass "File(s) detected!" Video Grabber Popup
            VideoGrabberPopupOverlay(
                visible = uiState.isVideoGrabberPopupOpen,
                detectedMedia = activeTabDetectedMedia,
                convertTsToMp4 = uiState.convertTsToMp4,
                onToggleConvertTsToMp4 = viewModel::setConvertTsToMp4,
                onDownloadSingle = { res, customName, convertTs, wifiOnly, startImmediately ->
                    if (startImmediately) ensureDownloadNotifPermission()
                    viewModel.downloadDetectedMedia(
                        resource = res,
                        customFileName = customName,
                        convertTsToMp4 = convertTs,
                        wifiOnly = wifiOnly,
                        startImmediately = startImmediately
                    )
                },
                onDownloadBatch = { items, convertTs ->
                    ensureDownloadNotifPermission()
                    viewModel.downloadDetectedMediaBatch(items, convertTs)
                },
                onStreamInNewTab = viewModel::streamDetectedMediaInNewTab,
                onResetAndRescan = viewModel::resetAndRescanActiveTabMedia,
                onClearAll = viewModel::clearDetectedMediaForActiveTab,
                onNotify = viewModel::showMessage,
                onDismiss = viewModel::dismissVideoGrabberPopup
            )

            // Frosted Matte Snackbar notifications positioned cleanly above floating nav capsule
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (showFloatingBottomBar) 82.dp else 16.dp, start = 16.dp, end = 16.dp)
            ) { data ->
                LiquidGlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    tone = GlassTone.OBSIDIAN_PANEL,
                    elevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = data.visuals.message,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (baseGlassStyle.isDark) GlassWhite else Color(0xFF0F172A),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }

        // Modal Sheets & Security Dialogs
        if (uiState.isProfileSheetOpen) {
            ProfileAndBackupSheet(
                preferences = preferences,
                onDismiss = { viewModel.setProfileSheetOpen(false) },
                onSaveProfileName = viewModel::updateProfileName,
                onPickAvatarPhoto = {
                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onExportBackupJson = { includeLogins ->
                    pendingExportIncludeLogins = includeLogins
                    if (includeLogins) {
                        exportPassDraft = ""
                        showExportPassphraseDialog = true
                    } else {
                        pendingExportPassphrase = null
                        exportBackupLauncher.launch("beesurf_backup.json")
                    }
                },
                onImportBackupJson = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) }
            )
        }

        if (showExportPassphraseDialog) {
            AlertDialog(
                onDismissRequest = { showExportPassphraseDialog = false },
                title = { Text("Encrypt Login Backup") },
                text = {
                    OutlinedTextField(
                        value = exportPassDraft,
                        onValueChange = { exportPassDraft = it },
                        label = { Text("Backup Passphrase (min 4 chars)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = exportPassDraft.length >= 4,
                        onClick = {
                            pendingExportPassphrase = exportPassDraft
                            showExportPassphraseDialog = false
                            exportBackupLauncher.launch("beesurf_backup.json")
                        }
                    ) { Text("Continue") }
                },
                dismissButton = {
                    TextButton(onClick = { showExportPassphraseDialog = false }) { Text("Cancel") }
                }
            )
        }

        if (showImportPassphraseDialog) {
            AlertDialog(
                onDismissRequest = {
                    showImportPassphraseDialog = false
                    pendingImportUri = null
                },
                title = { Text("Unlock Encrypted Backup") },
                text = {
                    OutlinedTextField(
                        value = importPassDraft,
                        onValueChange = { importPassDraft = it },
                        label = { Text("Backup Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = importPassDraft.isNotBlank(),
                        onClick = {
                            val targetUri = pendingImportUri
                            val pass = importPassDraft
                            showImportPassphraseDialog = false
                            pendingImportUri = null
                            importPassDraft = ""
                            if (targetUri != null) {
                                viewModel.importProfileBackupFromUri(targetUri, pass)
                            }
                        }
                    ) { Text("Restore") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showImportPassphraseDialog = false
                        pendingImportUri = null
                    }) { Text("Cancel") }
                }
            )
        }

        if (uiState.isSiteSecurityOpen) {
            val host = UrlResolver.extractDisplayHost(activeRenderState?.url ?: activeTab?.url.orEmpty())
            SiteSecuritySheet(
                host = host,
                isSecureHttps = activeRenderState?.isSecureHttps != false,
                blockedOnPage = activeRenderState?.blockedCountOnPage ?: 0,
                onDismiss = { viewModel.setSiteSecurityOpen(false) },
                onSavePermissions = { js, cookies, adBlock ->
                    viewModel.saveSitePermission(host, js, cookies, adBlock)
                }
            )
        }

        // Floating Web3 Wallet Popup Overlay (never opens or creates a browser tab)
        if (isWeb3WalletPopupOpen && !isWeb3WalletPopupMinimized) {
            val savedCustomNets = remember(preferences.customWeb3NetworksJson) {
                com.example.wallet.SupportedWeb3Networks.parseCustomNetworks(preferences.customWeb3NetworksJson)
            }
            val savedHiddenNets = remember(preferences.hiddenWeb3NetworkIds) {
                preferences.hiddenWeb3NetworkIds.split(",").filter { it.isNotBlank() }.toSet()
            }
            val savedHiddenTokens = remember(preferences.hiddenWeb3TokenIds) {
                preferences.hiddenWeb3TokenIds.split(",").filter { it.isNotBlank() }.toSet()
            }
            LaunchedEffect(savedCustomNets, savedHiddenNets) {
                com.example.wallet.SupportedWeb3Networks.syncState(savedCustomNets, savedHiddenNets)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.50f)),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = if (baseGlassStyle.isDark) Color(0xFF0E1320) else Color(0xFFF8FAFC),
                    shadowElevation = 24.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .fillMaxHeight(0.86f)
                        .clip(RoundedCornerShape(28.dp))
                        .border(
                            1.dp,
                            if (baseGlassStyle.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
                            RoundedCornerShape(28.dp)
                        )
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (baseGlassStyle.isDark) Color(0xFF141B2D) else Color(0xFFEEF2F8))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                com.example.ui.glass.SolarLineDuotoneIcon(
                                    kind = com.example.ui.glass.SolarIconKind.WALLET,
                                    tint = Color(0xFFF59E0B),
                                    contentDescription = "Web3 Wallet",
                                    size = 20.dp
                                )
                                androidx.compose.material3.Text(
                                    text = "Web3 Wallet",
                                    color = if (baseGlassStyle.isDark) Color.White else Color(0xFF0F172A),
                                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                    )
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                androidx.compose.material3.IconButton(
                                    onClick = { isWeb3WalletPopupMinimized = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(14.dp)
                                            .height(2.5.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(if (baseGlassStyle.isDark) Color.White.copy(alpha = 0.85f) else Color(0xFF334155))
                                    )
                                }
                                androidx.compose.material3.IconButton(
                                    onClick = {
                                        isWeb3WalletPopupOpen = false
                                        isWeb3WalletPopupMinimized = false
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    com.example.ui.glass.SolarLineDuotoneIcon(
                                        kind = com.example.ui.glass.SolarIconKind.CLOSE,
                                        tint = if (baseGlassStyle.isDark) Color.White.copy(alpha = 0.85f) else Color(0xFF334155),
                                        contentDescription = "Close Wallet Popup",
                                        size = 18.dp
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            Web3WalletScreen(
                                walletState = walletState,
                                activeChainId = preferences.activeWeb3ChainId,
                                onBack = { isWeb3WalletPopupMinimized = true },
                                onCreateWallet = viewModel::createWallet,
                                onImportMnemonic = viewModel::importWalletMnemonic,
                                onImportPrivateKey = viewModel::importWalletPrivateKey,
                                onImportWatchAddress = viewModel::importWatchOnlyAddress,
                                onUnlock = viewModel::unlockWallet,
                                onLock = viewModel::lockWallet,
                                onDismissNewMnemonic = viewModel::clearNewlyCreatedMnemonic,
                                onAddAccount = viewModel::addWalletAccount,
                                onSelectAccount = viewModel::selectWalletAccount,
                                onSelectNetwork = viewModel::selectWeb3Network,
                                onRefreshRpc = { viewModel.refreshWalletRpcTelemetry() },
                                onLookupErc20Metadata = viewModel::lookupErc20Metadata,
                                onClearErc20Lookup = viewModel::clearErc20Lookup,
                                onAddCustomToken = viewModel::addCustomErc20Token,
                                onRemoveCustomToken = viewModel::removeCustomErc20Token,
                                onEstimateSendGas = viewModel::estimateSendGas,
                                onConfirmSend = viewModel::sendEvmTransaction,
                                onClearSendTxState = viewModel::clearSendTxState,
                                onResetVault = viewModel::resetVault,
                                onOpenInBrowser = { url ->
                                    isWeb3WalletPopupMinimized = true
                                    viewModel.openUrlOrSearch(url)
                                },
                                onNotify = viewModel::showMessage,
                                hiddenNetworkIds = savedHiddenNets,
                                hiddenTokenIds = savedHiddenTokens,
                                onAddCustomNetwork = viewModel::addCustomWeb3Network,
                                onRemoveNetwork = viewModel::removeOrHideWeb3Network,
                                onRestoreDefaultNetworks = viewModel::restoreDefaultWeb3Networks,
                                onHideToken = viewModel::hideWeb3Token,
                                onRestoreHiddenTokens = viewModel::restoreHiddenWeb3Tokens
                            )
                        }
                    }
                }
            }
        }

        // Draggable Floating Bubble when Web3 Wallet popup is minimized (strictly NOT a tab)
        if (isWeb3WalletPopupOpen && isWeb3WalletPopupMinimized) {
            Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 14.dp)
                    .offset { IntOffset(walletBubbleOffsetX.roundToInt(), walletBubbleOffsetY.roundToInt()) }
                    .size(56.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(
                        if (baseGlassStyle.isDark) Color(0xEE182034) else Color(0xEEFFFFFF)
                    )
                    .border(
                        1.5.dp,
                        Color(0xFFF59E0B).copy(alpha = 0.85f),
                        androidx.compose.foundation.shape.CircleShape
                    )
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            walletBubbleOffsetX += dragAmount.x
                            walletBubbleOffsetY += dragAmount.y
                        }
                    }
                    .clickable { isWeb3WalletPopupMinimized = false },
                contentAlignment = Alignment.Center
            ) {
                com.example.ui.glass.SolarLineDuotoneIcon(
                    kind = com.example.ui.glass.SolarIconKind.WALLET,
                    tint = Color(0xFFF59E0B),
                    contentDescription = "Restore Web3 Wallet Popup",
                    size = 26.dp
                )
            }
            }
        }

        uiState.pendingDAppRequest?.let { req ->
            DAppConsentDialog(
                request = req,
                onApprove = viewModel::approveDAppRequest,
                onReject = viewModel::rejectDAppRequest
            )
        }

        if (!preferences.onboardingCompleted) {
            com.example.ui.features.OnboardingScreen(
                adBlockerEnabled = preferences.adBlockerEnabled,
                onToggleAdBlocker = viewModel::updateAdBlockerEnabled,
                onComplete = viewModel::completeOnboarding
            )
        }
        }
    }
}
