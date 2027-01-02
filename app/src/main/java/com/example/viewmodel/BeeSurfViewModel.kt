package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.view.View
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BeeSurfApplication
import com.example.ai.AiApiPreferences
import com.example.ai.AiAssistantMode
import com.example.ai.AiAssistantUiState
import com.example.ai.GeminiAssistantController
import com.example.data.db.BookmarkEntity
import com.example.data.db.ClosedTabEntity
import com.example.data.db.DownloadEntity
import com.example.data.db.ExtensionCompat
import com.example.data.db.ExtensionEntity
import com.example.data.db.FilterRuleEntity
import com.example.data.db.HistoryEntity
import com.example.data.db.SitePermissionEntity
import com.example.data.db.SpeedDialEntity
import com.example.data.db.TabEntity
import com.example.data.prefs.SearchEngineOption
import com.example.data.prefs.UserPreferences
import com.example.engine.AndroidWebViewEngineAdapter
import com.example.engine.BrowserEngineCallbacks
import com.example.engine.BrowserEngineProvider
import com.example.engine.DAppBridgeRequest
import com.example.engine.DetectedMediaResource
import com.example.engine.EngineCapabilities
import com.example.engine.BrowserEngineSelector
import com.example.engine.EngineRuntimePolicy
import com.example.engine.GeckoEngineAdapter
import com.example.engine.ExternalAppLinkHelper
import com.example.engine.PendingExternalAppPrompt
import com.example.engine.PendingPopupPrompt
import com.example.engine.PopupWebViewState
import com.example.engine.TabRenderState
import com.example.engine.UrlResolver
import com.example.engine.WebLongPressTarget
import com.example.extensions.ExtensionPackageInspector
import com.example.extensions.gecko.AmoAddonCatalogItem
import com.example.extensions.gecko.AmoStoreClient
import com.example.extensions.gecko.GeckoAddonItem
import com.example.extensions.gecko.GeckoAddonManager
import com.example.extensions.gecko.GeckoAddonPopupState
import com.example.extensions.gecko.PendingAddonInstallPrompt
import com.example.ui.theme.AppThemeMode
import com.example.wallet.ChainFamily
import com.example.wallet.CustomErc20Token
import com.example.wallet.Erc20TokenMetadata
import com.example.wallet.GasEstimateResult
import com.example.wallet.LiveWalletTelemetry
import com.example.wallet.SupportedWeb3Networks
import com.example.wallet.UnlockedVaultData
import com.example.wallet.WalletAccount
import com.example.wallet.WalletTokenAsset
import com.example.wallet.Web3CryptoEngine
import com.example.wallet.Web3RpcClient
import com.example.widgets.CitySearchResult
import com.example.widgets.HomeWidgetType
import com.example.widgets.HomeWidgetsState
import com.example.widgets.HomeWidgetsStore
import com.example.widgets.WeatherWidgetClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class AppScreen {
    HOME,
    BROWSER,
    TABS,
    SETTINGS,
    WEB3_WALLET,
    EXTENSIONS,
    DOWNLOADS,
    VIDEO_GRABBER,
    VIDEO_HUB,
    BOOKMARKS,
    HISTORY,
    AD_BLOCKER
}

data class Erc20LookupUiState(
    val isLoading: Boolean = false,
    val metadata: Erc20TokenMetadata? = null,
    val error: String? = null
)

data class SendTxUiState(
    val isEstimatingGas: Boolean = false,
    val gasEstimate: GasEstimateResult? = null,
    val isSending: Boolean = false,
    val txHash: String? = null,
    val error: String? = null
)

data class WalletUiState(
    val hasVault: Boolean = false,
    val isUnlocked: Boolean = false,
    val vaultData: UnlockedVaultData? = null,
    val newlyCreatedMnemonic: String? = null,
    val telemetry: LiveWalletTelemetry? = null,
    val customTokens: List<CustomErc20Token> = emptyList(),
    val erc20Lookup: Erc20LookupUiState = Erc20LookupUiState(),
    val sendTxState: SendTxUiState = SendTxUiState(),
    val isLoadingRpc: Boolean = false,
    val rpcError: String? = null,
    val authError: String? = null
) {
    val activeAccount: WalletAccount?
        get() = vaultData?.accounts?.firstOrNull { it.id == vaultData.activeAccountId }
            ?: vaultData?.accounts?.firstOrNull()
}

data class BeeSurfUiState(
    val currentScreen: AppScreen = AppScreen.HOME,
    val previousScreen: AppScreen = AppScreen.HOME,
    val activeTabId: String = "",
    val isActionMenuOpen: Boolean = false,
    val isTabsPopupOpen: Boolean = false,
    val isAppsDrawerOpen: Boolean = false,
    val isAiAssistantOpen: Boolean = false,
    val isVideoGrabberPopupOpen: Boolean = false,
    val isFindInPageOpen: Boolean = false,
    val convertTsToMp4: Boolean = true,
    val isProfileSheetOpen: Boolean = false,
    val isBrowserToolsMenuOpen: Boolean = false,
    val isSiteSecurityOpen: Boolean = false,
    val isSearchOmniboxFocused: Boolean = false,
    val showPrivateTabsInManager: Boolean = false,
    val detectedMediaByTab: Map<String, List<DetectedMediaResource>> = emptyMap(),
    val pendingDAppRequest: DAppBridgeRequest? = null,
    val pendingDAppQueue: List<DAppBridgeRequest> = emptyList(),
    val snackbarMessage: String? = null,
    val totalSessionBlocked: Int = 0,
    val isBrowserChromeVisible: Boolean = true,
    val desktopModeTabIds: Set<String> = emptySet(),
    val longPressTarget: WebLongPressTarget? = null,
    val pendingExternalAppPrompt: PendingExternalAppPrompt? = null,
    val pendingPopup: PendingPopupPrompt? = null
)

class BeeSurfViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as BeeSurfApplication
    private val repository = app.repository
    private val adFilterEngine = app.adFilterEngine
    val downloadManager = app.downloadManager
    private val keyVault = app.web3KeyVault
    private val rpcClient = app.web3RpcClient

    private val _uiState = MutableStateFlow(BeeSurfUiState())
    val uiState: StateFlow<BeeSurfUiState> = _uiState.asStateFlow()

    private val _walletState = MutableStateFlow(
        WalletUiState(
            hasVault = keyVault.hasVault(),
            customTokens = keyVault.loadAllCustomTokens()
        )
    )
    val walletState: StateFlow<WalletUiState> = _walletState.asStateFlow()

    private val aiApiPreferences = AiApiPreferences(app.applicationContext)
    private val aiController = GeminiAssistantController(viewModelScope, aiApiPreferences)
    val aiAssistantState: StateFlow<AiAssistantUiState> = aiController.state

    private val homeWidgetsStore = HomeWidgetsStore(app.applicationContext)
    private val weatherClient = WeatherWidgetClient(app.applicationContext)
    val homeWidgetsState: StateFlow<HomeWidgetsState> = homeWidgetsStore.state

    val preferences: StateFlow<UserPreferences> = repository.preferences.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val tabs: StateFlow<List<TabEntity>> = repository.tabs
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val closedTabs: StateFlow<List<ClosedTabEntity>> = repository.closedTabs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val speedDial: StateFlow<List<SpeedDialEntity>> = repository.speedDial
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryEntity>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = repository.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val extensions: StateFlow<List<ExtensionEntity>> = repository.extensions
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val filterRules: StateFlow<List<FilterRuleEntity>> = repository.filterRules
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sitePermissions: StateFlow<List<SitePermissionEntity>> = repository.sitePermissions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val engineCallbacks = object : BrowserEngineCallbacks {
        override fun onTabStateUpdated(state: TabRenderState) {
            viewModelScope.launch(Dispatchers.IO) {
                val existing = tabs.value.firstOrNull { it.id == state.tabId } ?: return@launch
                if (existing.url != state.url || existing.title != state.title || existing.thumbnailPath != state.thumbnailPath) {
                    repository.upsertTab(
                        existing.copy(
                            url = state.url.ifBlank { existing.url },
                            title = state.title.ifBlank { existing.title },
                            thumbnailPath = state.thumbnailPath ?: existing.thumbnailPath,
                            lastAccessedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }

        override fun onPageCommittedHistory(tabId: String, isPrivate: Boolean, url: String, title: String) {
            if (!isPrivate && url.startsWith("http")) {
                viewModelScope.launch(Dispatchers.IO) {
                    repository.recordHistory(title, url)
                }
            }
        }

        override fun onAdBlocked(tabId: String, ruleId: Long, host: String) {
            _uiState.update { it.copy(totalSessionBlocked = it.totalSessionBlocked + 1) }
            if (ruleId > 0L) {
                viewModelScope.launch(Dispatchers.IO) {
                    repository.incrementFilterHit(ruleId)
                }
            }
        }

        override fun onMediaDetected(tabId: String, resource: DetectedMediaResource) {
            _uiState.update { current ->
                val list = current.detectedMediaByTab[tabId].orEmpty()
                if (list.any { it.url == resource.url }) current
                else current.copy(detectedMediaByTab = current.detectedMediaByTab + (tabId to (listOf(resource) + list)))
            }
        }

        override fun onMediaClearedForTab(tabId: String) {
            _uiState.update { current ->
                if (!current.detectedMediaByTab.containsKey(tabId)) current
                else current.copy(detectedMediaByTab = current.detectedMediaByTab - tabId)
            }
        }

        override fun onDownloadRequested(url: String, suggestedFileName: String, mimeType: String) {
            if (!UrlResolver.isSafeBrowsableUrl(url)) return
            val tabId = _uiState.value.activeTabId
            val ext = suggestedFileName.substringAfterLast('.', "").lowercase()
                .ifBlank { mimeType.substringAfter('/', "file").lowercase() }
            val resource = DetectedMediaResource(
                id = "dl-" + url.hashCode().toString(),
                url = url,
                title = suggestedFileName.substringBeforeLast('.', suggestedFileName),
                format = ext,
                qualityLabel = "File",
                mimeType = mimeType,
                sourcePageHost = UrlResolver.extractDisplayHost(url),
                isHlsPlaylist = false
            )
            _uiState.update { current ->
                val list = current.detectedMediaByTab[tabId].orEmpty()
                if (list.any { it.url == resource.url }) current
                else current.copy(detectedMediaByTab = current.detectedMediaByTab + (tabId to (listOf(resource) + list)))
            }
            // Open the "File(s) detected" popup right away so the user confirms before anything starts
            _uiState.update { it.copy(isVideoGrabberPopupOpen = true) }
        }

        override fun onDAppRequest(request: DAppBridgeRequest) {
            if (request.method == "eth_accounts") {
                val wallet = _walletState.value
                val acc = if (wallet.isUnlocked) wallet.activeAccount?.evmAddress.orEmpty() else ""
                val arrJson = if (acc.isNotBlank()) JSONArray().put(acc).toString() else "[]"
                engine.resolveDAppRequest(request.tabId, request.requestId, arrJson, null)
                return
            }
            if (request.method == "eth_chainId" || request.method == "net_version") {
                viewModelScope.launch(Dispatchers.IO) {
                    val prefs = repository.preferences.preferencesFlow.first()
                    val net = SupportedWeb3Networks.byId(prefs.activeWeb3ChainId)
                    val out = if (request.method == "eth_chainId") {
                        JSONObject.quote(net.chainIdHex)
                    } else {
                        JSONObject.quote(net.chainId.toString())
                    }
                    withContext(Dispatchers.Main) {
                        engine.resolveDAppRequest(request.tabId, request.requestId, out, null)
                    }
                }
                return
            }
            val readOnlyRpcMethods = setOf(
                "eth_gasPrice",
                "eth_maxPriorityFeePerGas",
                "eth_feeHistory",
                "eth_blockNumber",
                "eth_getBalance",
                "eth_call",
                "eth_estimateGas",
                "eth_getTransactionCount",
                "eth_getTransactionReceipt",
                "eth_getTransactionByHash",
                "eth_getCode"
            )
            if (request.method in readOnlyRpcMethods) {
                viewModelScope.launch(Dispatchers.IO) {
                    val prefs = repository.preferences.preferencesFlow.first()
                    val net = SupportedWeb3Networks.byId(prefs.activeWeb3ChainId)
                    val rpcUrl = net.defaultRpcUrl
                    val res = runCatching {
                        val payload = JSONObject()
                            .put("jsonrpc", "2.0")
                            .put("id", 1)
                            .put("method", request.method)
                            .put("params", runCatching { JSONArray(request.payloadPreview) }.getOrDefault(JSONArray()))
                        val mediaType = "application/json; charset=utf-8".toMediaType()
                        val body = payload.toString().toRequestBody(mediaType)
                        val httpReq = okhttp3.Request.Builder().url(rpcUrl).post(body).build()
                        val client = okhttp3.OkHttpClient()
                        client.newCall(httpReq).execute().use { resp ->
                            val text = resp.body?.string().orEmpty()
                            val json = JSONObject(text)
                            if (json.has("error") && !json.isNull("error")) {
                                Pair<String?, String?>(null, json.optJSONObject("error")?.optString("message") ?: "RPC error")
                            } else {
                                val rawResult = json.opt("result")
                                val resultJson = when (rawResult) {
                                    is String -> JSONObject.quote(rawResult)
                                    null, JSONObject.NULL -> "null"
                                    else -> rawResult.toString()
                                }
                                Pair<String?, String?>(resultJson, null)
                            }
                        }
                    }.getOrElse { err ->
                        if (request.method == "eth_gasPrice") {
                            Pair<String?, String?>("\"0x3b9aca00\"", null)
                        } else {
                            Pair(null, err.message ?: "RPC request failed")
                        }
                    }
                    withContext(Dispatchers.Main) {
                        engine.resolveDAppRequest(request.tabId, request.requestId, res.first, res.second)
                    }
                }
                return
            }
            _uiState.update { state ->
                if (state.pendingDAppRequest == null) {
                    state.copy(pendingDAppRequest = request)
                } else if (state.pendingDAppRequest.requestId == request.requestId ||
                    state.pendingDAppQueue.any { it.requestId == request.requestId }
                ) {
                    state
                } else {
                    state.copy(pendingDAppQueue = state.pendingDAppQueue + request)
                }
            }
        }

        override fun onScrollDirectionChanged(tabId: String, dy: Int, scrollY: Int) {
            if (tabId != _uiState.value.activeTabId) return
            when {
                scrollY < 48 || dy < -32 -> {
                    if (!_uiState.value.isBrowserChromeVisible) {
                        _uiState.update { it.copy(isBrowserChromeVisible = true) }
                    }
                }
                dy > 38 && scrollY > 160 -> {
                    if (_uiState.value.isBrowserChromeVisible) {
                        _uiState.update { it.copy(isBrowserChromeVisible = false) }
                    }
                }
            }
        }

        override fun onWebLongPress(tabId: String, target: WebLongPressTarget) {
            if (tabId == _uiState.value.activeTabId) {
                _uiState.update { it.copy(longPressTarget = target) }
            }
        }

        override fun onExternalAppPromptRequested(prompt: PendingExternalAppPrompt) {
            _uiState.update { it.copy(pendingExternalAppPrompt = prompt) }
        }

        override fun onPopupConfirmRequested(url: String, isPrivate: Boolean) {
            _uiState.update { it.copy(pendingPopup = PendingPopupPrompt(url, isPrivate)) }
        }

        override fun onOpenInNewTabRequested(url: String, isPrivate: Boolean) {
            openUrlOrSearch(url, openInNewTab = true, isPrivate = isPrivate)
        }

        override fun onEngineNotice(message: String) {
            showMessage(message)
        }
    }

    /** Engine chosen in Settings; applied on next app start. */
    val activeEngineId: String = BrowserEngineSelector.read(app.applicationContext)

    val engine: BrowserEngineProvider = if (activeEngineId == BrowserEngineSelector.GECKO) {
        GeckoEngineAdapter(
            context = app.applicationContext,
            callbacks = engineCallbacks
        )
    } else {
        AndroidWebViewEngineAdapter(
            context = app.applicationContext,
            adFilterEngine = adFilterEngine,
            callbacks = engineCallbacks
        )
    }

    fun setBrowserEngine(engineId: String) {
        BrowserEngineSelector.write(app.applicationContext, engineId)
        showMessage("Engine saved. Restart BeeSurf to apply.")
    }

    val engineCapabilities: EngineCapabilities get() = engine.capabilities
    val engineTabStates: StateFlow<Map<String, TabRenderState>> get() = engine.tabStates
    val activePopupWebView: StateFlow<PopupWebViewState?> get() = engine.activePopupWebView

    fun closePopupWebView() {
        engine.closePopupWebView()
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.seedDefaultsIfEmpty()
            val existingTabs = repository.getAllTabsOnce()
            if (existingTabs.isEmpty()) {
                val initialId = createNewTabInternal(url = "about:blank", title = "Home", isPrivate = false)
                _uiState.update { it.copy(activeTabId = initialId) }
            } else {
                _uiState.update { it.copy(activeTabId = existingTabs.first().id) }
            }
        }

        // Keep AdFilterEngine synced with Room filter rules
        viewModelScope.launch {
            filterRules.collect { rules ->
                adFilterEngine.updateRules(rules)
            }
        }

        // Keep BrowserEngine policy synced with user preferences, extensions, wallet state, and AI/Captcha keys
        viewModelScope.launch {
            combine(preferences, extensions, walletState, aiApiPreferences.config) { prefs, exts, wallet, aiCfg ->
                val net = SupportedWeb3Networks.byId(prefs.activeWeb3ChainId)
                val theme = AppThemeMode.fromId(prefs.themeModeId)
                EngineRuntimePolicy(
                    adBlockerEnabled = prefs.adBlockerEnabled,
                    httpsOnlyEnabled = prefs.httpsOnlyEnabled,
                    doNotTrackEnabled = prefs.doNotTrackEnabled,
                    blockThirdPartyCookies = prefs.blockThirdPartyCookies,
                    autoDetectMedia = prefs.autoDetectMedia,
                    dappInjectionEnabled = prefs.dappInjectionEnabled,
                    activeEvmChainIdHex = net.chainIdHex,
                    activeEvmAddress = wallet.activeAccount?.evmAddress,
                    darkModePreferred = theme != AppThemeMode.LIGHT_FROST && theme != AppThemeMode.GLASSY_LIGHT,
                    desktopModeEnabled = prefs.desktopModeEnabled,
                    enabledContentExtensions = exts.filter { it.isEnabled },
                    autoCaptchaEnabled = prefs.autoCaptchaEnabled,
                    geminiApiKey = aiCfg.geminiApiKey,
                    geminiModelName = aiCfg.geminiModelName,
                    captchaSolverApiKey = prefs.captchaSolverApiKey
                )
            }.collect { policy ->
                engine.updatePolicy(policy)
            }
        }

        // Refresh weather automatically if user already added the Weather widget
        if (HomeWidgetType.WEATHER in homeWidgetsStore.state.value.activeWidgets &&
            homeWidgetsStore.state.value.weather.currentTempC == null
        ) {
            refreshWeather()
        }
    }

    // --- Navigation & Screen Routing ---

    fun navigateTo(screen: AppScreen) {
        if (_uiState.value.currentScreen == AppScreen.BROWSER && _uiState.value.activeTabId.isNotBlank()) {
            engine.captureThumbnail(_uiState.value.activeTabId)
        }
        _uiState.update {
            it.copy(
                previousScreen = if (it.currentScreen != screen) it.currentScreen else it.previousScreen,
                currentScreen = screen,
                isActionMenuOpen = false,
                isTabsPopupOpen = false,
                isAppsDrawerOpen = false,
                isAiAssistantOpen = false,
                isVideoGrabberPopupOpen = false,
                isProfileSheetOpen = false,
                isBrowserToolsMenuOpen = false,
                isSiteSecurityOpen = false,
                isBrowserChromeVisible = true,
                longPressTarget = null,
                pendingExternalAppPrompt = null
            )
        }
    }

    fun navigateBack(): Boolean {
        if (engine.activePopupWebView.value != null) {
            engine.closePopupWebView()
            return true
        }
        val state = _uiState.value
        if (state.pendingExternalAppPrompt != null) {
            _uiState.update { it.copy(pendingExternalAppPrompt = null) }
            return true
        }
        if (state.longPressTarget != null) {
            _uiState.update { it.copy(longPressTarget = null) }
            return true
        }
        if (state.isVideoGrabberPopupOpen) {
            _uiState.update { it.copy(isVideoGrabberPopupOpen = false) }
            return true
        }
        if (state.isAiAssistantOpen) {
            _uiState.update { it.copy(isAiAssistantOpen = false) }
            return true
        }
        if (state.isActionMenuOpen) {
            _uiState.update { it.copy(isActionMenuOpen = false) }
            return true
        }
        if (state.isTabsPopupOpen) {
            _uiState.update { it.copy(isTabsPopupOpen = false) }
            return true
        }
        if (state.isAppsDrawerOpen || state.isProfileSheetOpen || state.isSiteSecurityOpen || state.isBrowserToolsMenuOpen) {
            _uiState.update {
                it.copy(
                    isAppsDrawerOpen = false,
                    isProfileSheetOpen = false,
                    isSiteSecurityOpen = false,
                    isBrowserToolsMenuOpen = false
                )
            }
            return true
        }
        if (state.currentScreen == AppScreen.BROWSER) {
            val activeRender = engineTabStates.value[state.activeTabId]
            if (activeRender?.canGoBack == true) {
                engine.goBack(state.activeTabId)
                return true
            }
            val activeTab = tabs.value.firstOrNull { it.id == state.activeTabId }
            if (activeTab != null) {
                val hasOtherTabs = tabs.value.any { it.id != activeTab.id }
                closeTab(activeTab)
                if (!hasOtherTabs) {
                    navigateTo(AppScreen.HOME)
                }
            } else {
                navigateTo(AppScreen.HOME)
            }
            return true
        }
        if (state.currentScreen != AppScreen.HOME) {
            val target = when (state.previousScreen) {
                AppScreen.BROWSER -> if (activeTabHasLoadedUrl()) AppScreen.BROWSER else AppScreen.HOME
                else -> AppScreen.HOME
            }
            _uiState.update { it.copy(currentScreen = target) }
            return true
        }
        return false
    }

    fun toggleActionMenu() {
        _uiState.update {
            it.copy(
                isActionMenuOpen = !it.isActionMenuOpen,
                isTabsPopupOpen = false,
                isAppsDrawerOpen = false,
                isAiAssistantOpen = false
            )
        }
    }

    fun dismissActionMenu() {
        _uiState.update { it.copy(isActionMenuOpen = false) }
    }

    fun toggleTabsPopup() {
        _uiState.update {
            it.copy(
                isTabsPopupOpen = !it.isTabsPopupOpen,
                isActionMenuOpen = false,
                isAppsDrawerOpen = false,
                isAiAssistantOpen = false
            )
        }
    }

    fun dismissTabsPopup() {
        _uiState.update { it.copy(isTabsPopupOpen = false) }
    }

    fun toggleAppsDrawer() {
        _uiState.update {
            it.copy(
                isAppsDrawerOpen = !it.isAppsDrawerOpen,
                isActionMenuOpen = false,
                isTabsPopupOpen = false,
                isAiAssistantOpen = false
            )
        }
    }

    fun dismissAppsDrawer() {
        _uiState.update { it.copy(isAppsDrawerOpen = false) }
    }

    fun openAppsPowerToolsFromQuickActions() {
        _uiState.update {
            it.copy(
                isActionMenuOpen = false,
                isTabsPopupOpen = false,
                isAiAssistantOpen = false,
                isAppsDrawerOpen = true
            )
        }
    }

    fun openAiAssistant(mode: AiAssistantMode) {
        aiController.setMode(mode)
        _uiState.update {
            it.copy(
                isActionMenuOpen = false,
                isTabsPopupOpen = false,
                isAppsDrawerOpen = false,
                isAiAssistantOpen = true
            )
        }
    }

    fun switchAiAssistantMode(mode: AiAssistantMode) {
        aiController.setMode(mode)
    }

    fun dismissAiAssistant() {
        _uiState.update { it.copy(isAiAssistantOpen = false) }
    }

    fun sendAiPrompt(prompt: String, includePageContext: Boolean) {
        val activeTab = tabs.value.firstOrNull { it.id == _uiState.value.activeTabId }
        val render = activeTab?.let { engineTabStates.value[it.id] }
        val url = if (includePageContext) (render?.url?.ifBlank { activeTab?.url } ?: activeTab?.url) else null
        val title = if (includePageContext) (render?.title?.ifBlank { activeTab?.title } ?: activeTab?.title) else null
        aiController.sendPrompt(rawPrompt = prompt, pageTitle = title, pageUrl = url)
    }

    fun clearAiChat() {
        aiController.clearConversation()
    }

    fun saveAiApiConfig(geminiKey: String, geminiModel: String, museKey: String, museModel: String) {
        aiController.saveApiConfig(geminiKey, geminiModel, museKey, museModel)
        showMessage("AI API keys & model saved locally")
    }

    fun dismissAiMissingKeyPrompt() {
        aiController.dismissMissingKeyPrompt()
    }

    fun openVideoGrabberPopup() {
        val activeId = _uiState.value.activeTabId
        _uiState.update {
            it.copy(
                isVideoGrabberPopupOpen = true,
                isActionMenuOpen = false,
                isTabsPopupOpen = false,
                isAppsDrawerOpen = false,
                isAiAssistantOpen = false
            )
        }
        if (activeId.isNotBlank()) {
            engine.scanActivePageMedia(activeId)
        }
    }

    fun dismissVideoGrabberPopup() {
        _uiState.update { it.copy(isVideoGrabberPopupOpen = false) }
    }

    fun setConvertTsToMp4(enabled: Boolean) {
        _uiState.update { it.copy(convertTsToMp4 = enabled) }
    }

    fun clearDetectedMediaForActiveTab() {
        val activeId = _uiState.value.activeTabId
        if (activeId.isNotBlank()) {
            engine.clearMediaForTab(activeId)
            showMessage("Cleared detected files list")
        }
    }

    fun resetAndRescanActiveTabMedia() {
        val activeId = _uiState.value.activeTabId
        if (activeId.isNotBlank()) {
            engine.clearMediaForTab(activeId)
            engine.scanActivePageMedia(activeId)
            showMessage("Re-scanning page for full videos & HLS streams...")
        }
    }

    fun setProfileSheetOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isProfileSheetOpen = open,
                isActionMenuOpen = false,
                isTabsPopupOpen = false,
                isAppsDrawerOpen = false,
                isAiAssistantOpen = false,
                isVideoGrabberPopupOpen = false
            )
        }
    }

    fun toggleBrowserToolsMenu() {
        _uiState.update {
            it.copy(
                isBrowserToolsMenuOpen = !it.isBrowserToolsMenuOpen,
                isActionMenuOpen = false,
                isTabsPopupOpen = false,
                isAppsDrawerOpen = false,
                isProfileSheetOpen = false
            )
        }
    }

    fun dismissBrowserToolsMenu() {
        _uiState.update { it.copy(isBrowserToolsMenuOpen = false) }
    }

    fun updateBrowserMenuOrderCsv(csv: String) = viewModelScope.launch {
        repository.preferences.updateBrowserMenuOrderCsv(csv)
    }

    fun updateBrowserMenuHiddenCsv(csv: String) = viewModelScope.launch {
        repository.preferences.updateBrowserMenuHiddenCsv(csv)
    }

    fun setSiteSecurityOpen(open: Boolean) {
        _uiState.update { it.copy(isSiteSecurityOpen = open) }
    }

    fun requestSearchFocus() {
        _uiState.update {
            it.copy(
                isActionMenuOpen = false,
                isTabsPopupOpen = false,
                isAppsDrawerOpen = false,
                isAiAssistantOpen = false,
                isSearchOmniboxFocused = true
            )
        }
    }

    fun consumeSearchFocus() {
        _uiState.update { it.copy(isSearchOmniboxFocused = false) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    // --- Browsing & Tabs ---

    fun confirmPendingPopup() {
        val prompt = _uiState.value.pendingPopup ?: return
        _uiState.update { it.copy(pendingPopup = null) }
        openUrlOrSearch(prompt.url, openInNewTab = true, isPrivate = prompt.isPrivate)
    }

    fun dismissPendingPopup() {
        _uiState.update { it.copy(pendingPopup = null) }
    }

    fun openUrlOrSearch(rawInput: String, openInNewTab: Boolean = false, isPrivate: Boolean = false) {
        val prefs = preferences.value
        val engineOption = SearchEngineOption.fromId(prefs.searchEngineId)
        val resolvedUrl = UrlResolver.resolveInput(rawInput, engineOption, prefs.httpsOnlyEnabled)
        if (resolvedUrl == "about:blank") return

        viewModelScope.launch {
            val tabId = if (openInNewTab || _uiState.value.activeTabId.isBlank()) {
                createNewTabInternal(url = resolvedUrl, title = UrlResolver.extractDisplayHost(resolvedUrl).ifBlank { "Loading..." }, isPrivate = isPrivate)
            } else {
                val id = _uiState.value.activeTabId
                val currentTab = tabs.value.firstOrNull { it.id == id }
                if (currentTab != null) {
                    repository.upsertTab(currentTab.copy(url = resolvedUrl, lastAccessedAt = System.currentTimeMillis()))
                }
                id
            }
            _uiState.update {
                it.copy(
                    activeTabId = tabId,
                    currentScreen = AppScreen.BROWSER,
                    isActionMenuOpen = false,
                    isTabsPopupOpen = false,
                    isAppsDrawerOpen = false,
                    isBrowserChromeVisible = true,
                    longPressTarget = null
                )
            }
            engine.loadUrl(tabId, resolvedUrl)
        }
    }

    fun updateVisibleBarInsets(topDp: Int, bottomDp: Int) {
        val activeId = _uiState.value.activeTabId
        if (activeId.isNotBlank()) {
            engine.updateVisibleBarInsets(activeId, topDp, bottomDp)
        }
    }

    fun dismissLongPress() {
        _uiState.update { it.copy(longPressTarget = null) }
    }

    fun openUrlInExternalApp(url: String) {
        _uiState.update { it.copy(longPressTarget = null) }
        val launched = ExternalAppLinkHelper.openUrlInExternalApp(app, url)
        if (!launched) {
            showMessage("No compatible external app found for this link")
        }
    }

    fun openUrlInBackgroundTab(rawUrl: String) {
        val prefs = preferences.value
        val resolvedUrl = UrlResolver.resolveInput(rawUrl, SearchEngineOption.fromId(prefs.searchEngineId), prefs.httpsOnlyEnabled)
        if (resolvedUrl == "about:blank") return
        viewModelScope.launch {
            val id = createNewTabInternal(
                url = resolvedUrl,
                title = UrlResolver.extractDisplayHost(resolvedUrl).ifBlank { "Background Tab" },
                isPrivate = false
            )
            engine.getOrCreateTabView(id, isPrivate = false, initialUrl = resolvedUrl)
            showMessage("Opened in background tab")
        }
    }

    fun saveImageFromLongPress(imageUrl: String) {
        _uiState.update { it.copy(longPressTarget = null) }
        downloadManager.saveImageFromBrowser(imageUrl) { _, message ->
            showMessage(message)
        }
    }

    fun confirmExternalAppPrompt() {
        val prompt = _uiState.value.pendingExternalAppPrompt ?: return
        _uiState.update { it.copy(pendingExternalAppPrompt = null) }
        runCatching {
            app.startActivity(prompt.launchIntent)
        }.onFailure {
            showMessage("Could not launch ${prompt.appLabel}")
        }
    }

    fun stayInBrowserForExternalApp() {
        val prompt = _uiState.value.pendingExternalAppPrompt ?: return
        _uiState.update { it.copy(pendingExternalAppPrompt = null) }
        engine.loadUrlBypassingExternalApp(prompt.tabId, prompt.url)
    }

    fun dismissExternalAppPrompt() {
        _uiState.update { it.copy(pendingExternalAppPrompt = null) }
    }

    fun getOrCreateActiveTabView(tabId: String, isPrivate: Boolean, initialUrl: String?): View {
        return engine.getOrCreateTabView(tabId, isPrivate, initialUrl)
    }

    fun openFindInPage() {
        _uiState.update { it.copy(isFindInPageOpen = true) }
    }

    fun closeFindInPage() {
        _uiState.update { it.copy(isFindInPageOpen = false) }
        val id = _uiState.value.activeTabId
        if (id.isNotBlank()) engine.clearFindInPage(id)
    }

    fun findInActiveTab(query: String, forward: Boolean) {
        val id = _uiState.value.activeTabId
        if (id.isNotBlank()) engine.findInPage(id, query, forward)
    }

    fun goBackInActiveTab() {
        val id = _uiState.value.activeTabId
        if (id.isNotBlank()) engine.goBack(id)
    }

    fun goForwardInActiveTab() {
        val id = _uiState.value.activeTabId
        if (id.isNotBlank()) engine.goForward(id)
    }

    fun reloadOrStopActiveTab() {
        val id = _uiState.value.activeTabId
        if (id.isBlank()) return
        val render = engineTabStates.value[id]
        if (render?.isLoading == true) engine.stopLoading(id) else engine.reload(id)
    }

    fun createNewTab(isPrivate: Boolean = false, url: String = "about:blank", navigateToHomeIfBlank: Boolean = true) {
        viewModelScope.launch {
            val id = createNewTabInternal(url = url, title = if (isPrivate) "Private Tab" else "New Tab", isPrivate = isPrivate)
            _uiState.update {
                it.copy(
                    activeTabId = id,
                    showPrivateTabsInManager = isPrivate,
                    currentScreen = if (url == "about:blank" && navigateToHomeIfBlank) AppScreen.HOME else AppScreen.BROWSER,
                    isActionMenuOpen = false,
                    isTabsPopupOpen = false
                )
            }
            if (url != "about:blank") engine.loadUrl(id, url)
        }
    }

    private suspend fun createNewTabInternal(url: String, title: String, isPrivate: Boolean): String {
        val id = "tab_${UUID.randomUUID().toString().take(8)}"
        val order = (tabs.value.maxOfOrNull { it.sortOrder } ?: -1) + 1
        repository.upsertTab(TabEntity(id = id, url = url, title = title, isPrivate = isPrivate, sortOrder = order))
        return id
    }

    fun selectTab(tab: TabEntity) {
        _uiState.update {
            it.copy(
                activeTabId = tab.id,
                currentScreen = if (tab.url.isBlank() || tab.url == "about:blank") AppScreen.HOME else AppScreen.BROWSER,
                isActionMenuOpen = false,
                isTabsPopupOpen = false
            )
        }
    }

    fun closeTab(tab: TabEntity) {
        viewModelScope.launch {
            if (!tab.isPrivate && tab.url.startsWith("http")) {
                repository.recordClosedTab(tab.url, tab.title)
            }
            engine.destroyTab(tab.id)
            repository.deleteTab(tab.id)

            val remaining = tabs.value.filterNot { it.id == tab.id }
            if (remaining.isEmpty()) {
                val freshId = createNewTabInternal("about:blank", "Home", false)
                _uiState.update { it.copy(activeTabId = freshId) }
            } else if (_uiState.value.activeTabId == tab.id) {
                _uiState.update { it.copy(activeTabId = remaining.first().id) }
            }
        }
    }

    fun duplicateTab(tab: TabEntity) {
        viewModelScope.launch {
            val id = createNewTabInternal(url = tab.url, title = tab.title, isPrivate = tab.isPrivate)
            _uiState.update { it.copy(activeTabId = id) }
            if (tab.url.startsWith("http")) {
                engine.loadUrl(id, tab.url)
            }
            showMessage("Duplicated tab")
        }
    }

    fun moveTabOrder(tab: TabEntity, delta: Int) {
        viewModelScope.launch {
            val sameGroup = tabs.value.filter { it.isPrivate == tab.isPrivate }.sortedBy { it.sortOrder }.toMutableList()
            val idx = sameGroup.indexOfFirst { it.id == tab.id }
            val targetIdx = (idx + delta).coerceIn(0, sameGroup.lastIndex)
            if (idx == -1 || idx == targetIdx) return@launch
            val moved = sameGroup.removeAt(idx)
            sameGroup.add(targetIdx, moved)
            val reindexed = sameGroup.mapIndexed { i, t -> t.copy(sortOrder = i) }
            repository.upsertTabs(reindexed)
        }
    }

    fun restoreClosedTab(closedTab: ClosedTabEntity) {
        viewModelScope.launch {
            repository.consumeClosedTab(closedTab.id)
            val id = createNewTabInternal(url = closedTab.url, title = closedTab.title, isPrivate = false)
            _uiState.update { it.copy(activeTabId = id, currentScreen = AppScreen.BROWSER) }
            engine.loadUrl(id, closedTab.url)
        }
    }

    fun closeAllPrivateTabs() {
        viewModelScope.launch {
            tabs.value.filter { it.isPrivate }.forEach { engine.destroyTab(it.id) }
            repository.deleteAllPrivateTabs()
            showMessage("Closed all private tabs and cleared ephemeral cache")
        }
    }

    fun setPrivateTabsFilter(showPrivate: Boolean) {
        _uiState.update { it.copy(showPrivateTabsInManager = showPrivate) }
    }

    private fun activeTabHasLoadedUrl(): Boolean {
        val active = tabs.value.firstOrNull { it.id == _uiState.value.activeTabId }
        return active != null && active.url.startsWith("http")
    }

    // --- Bookmarks & History ---

    fun toggleBookmarkForActivePage() {
        val tab = tabs.value.firstOrNull { it.id == _uiState.value.activeTabId } ?: return
        val render = engineTabStates.value[tab.id]
        val url = render?.url?.ifBlank { tab.url } ?: tab.url
        val title = render?.title?.ifBlank { tab.title } ?: tab.title
        if (!url.startsWith("http")) {
            showMessage("Open a website first to bookmark it")
            return
        }
        viewModelScope.launch {
            val added = repository.toggleBookmark(title, url)
            showMessage(if (added) "Saved to Bookmarks" else "Removed from Bookmarks")
        }
    }

    fun addBookmark(title: String, url: String, folder: String) {
        val cleanUrl = UrlResolver.resolveInput(url, SearchEngineOption.GOOGLE, preferences.value.httpsOnlyEnabled)
        viewModelScope.launch {
            repository.addBookmark(title.ifBlank { UrlResolver.extractDisplayHost(cleanUrl) }, cleanUrl, folder.ifBlank { "General" })
            showMessage("Bookmark added")
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { repository.deleteBookmark(id) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteHistoryItem(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            showMessage("Browsing history cleared")
        }
    }

    fun clearCacheAndCookies(clearCookies: Boolean) {
        engine.clearBrowsingCacheAndCookies(clearCookies)
        showMessage(if (clearCookies) "Cleared cache, cookies, and form data" else "Cleared browser cache")
    }

    // --- Speed Dial Customization ---

    fun addSpeedDialShortcut(title: String, rawUrl: String, iconKey: String) {
        val cleanUrl = UrlResolver.resolveInput(rawUrl, SearchEngineOption.GOOGLE, preferences.value.httpsOnlyEnabled)
        viewModelScope.launch {
            val nextOrder = (speedDial.value.maxOfOrNull { it.sortOrder } ?: -1) + 1
            repository.addSpeedDial(
                title = title.trim().ifBlank { UrlResolver.extractDisplayHost(cleanUrl) },
                url = cleanUrl,
                iconKey = iconKey.ifBlank { title.take(3).uppercase() },
                sortOrder = nextOrder
            )
            showMessage("Added Speed Dial shortcut")
        }
    }

    fun updateSpeedDialShortcut(item: SpeedDialEntity, newTitle: String, newUrl: String, newIconKey: String) {
        val cleanUrl = UrlResolver.resolveInput(newUrl, SearchEngineOption.GOOGLE, preferences.value.httpsOnlyEnabled)
        viewModelScope.launch {
            repository.updateSpeedDial(
                item.copy(
                    title = newTitle.trim().ifBlank { item.title },
                    url = cleanUrl,
                    iconKey = newIconKey.ifBlank { item.iconKey }
                )
            )
        }
    }

    fun deleteSpeedDialShortcut(id: Long) {
        viewModelScope.launch { repository.deleteSpeedDial(id) }
    }

    fun moveSpeedDialOrder(item: SpeedDialEntity, delta: Int) {
        viewModelScope.launch {
            val ordered = speedDial.value.sortedBy { it.sortOrder }.toMutableList()
            val idx = ordered.indexOfFirst { it.id == item.id }
            val targetIdx = (idx + delta).coerceIn(0, ordered.lastIndex)
            if (idx == -1 || idx == targetIdx) return@launch
            val moved = ordered.removeAt(idx)
            ordered.add(targetIdx, moved)
            ordered.forEachIndexed { i, entry ->
                repository.updateSpeedDial(entry.copy(sortOrder = i))
            }
        }
    }

    // --- Settings & Appearance ---

    fun toggleDayNightMode() {
        viewModelScope.launch {
            val current = AppThemeMode.fromId(preferences.value.themeModeId)
            val next = if (current == AppThemeMode.LIGHT_FROST) AppThemeMode.DARK_OBSIDIAN else AppThemeMode.LIGHT_FROST
            repository.preferences.updateThemeMode(next.id)
            showMessage("Switched to ${next.displayLabel}")
        }
    }

    fun updateGlassTranslucency(v: Float) = viewModelScope.launch { repository.preferences.updateGlassTranslucency(v) }
    fun updateGlassBlurDp(v: Float) = viewModelScope.launch { repository.preferences.updateGlassBlurDp(v) }
    fun updateGlassReflection(v: Float) = viewModelScope.launch { repository.preferences.updateGlassReflection(v) }
    fun updateThemeMode(id: String) = viewModelScope.launch { repository.preferences.updateThemeMode(id) }

    // --- Optional Home Liquid Glass Widgets ---

    fun addHomeWidget(type: HomeWidgetType) {
        homeWidgetsStore.addWidget(type)
        showMessage("Added ${type.title} widget")
        if (type == HomeWidgetType.WEATHER && homeWidgetsStore.state.value.weather.currentTempC == null) {
            refreshWeather()
        }
    }

    fun removeHomeWidget(type: HomeWidgetType) {
        homeWidgetsStore.removeWidget(type)
        showMessage("Removed ${type.title} widget")
    }

    fun moveHomeWidget(type: HomeWidgetType, delta: Int) {
        homeWidgetsStore.moveWidget(type, delta)
    }

    fun toggleClockAnalogMode() {
        homeWidgetsStore.toggleClockAnalogMode()
    }

    suspend fun searchWeatherCities(query: String): List<CitySearchResult> {
        return runCatching { weatherClient.searchCities(query) }.getOrDefault(emptyList())
    }

    fun selectWeatherCity(city: CitySearchResult) {
        viewModelScope.launch {
            homeWidgetsStore.setWeatherLoading(true)
            weatherClient.fetchForecast(city.displayName, city.latitude, city.longitude)
                .onSuccess { data ->
                    homeWidgetsStore.updateWeatherData(data)
                }
                .onFailure { err ->
                    homeWidgetsStore.setWeatherLoading(false, err.message ?: "Weather update failed")
                    showMessage(err.message ?: "Could not load weather for ${city.displayName}")
                }
        }
    }

    fun refreshWeather() {
        val current = homeWidgetsStore.state.value.weather
        viewModelScope.launch {
            homeWidgetsStore.setWeatherLoading(true)
            weatherClient.fetchForecast(current.cityName, current.latitude, current.longitude)
                .onSuccess { data ->
                    homeWidgetsStore.updateWeatherData(data)
                }
                .onFailure { err ->
                    homeWidgetsStore.setWeatherLoading(false, err.message ?: "Weather unavailable")
                }
        }
    }

    fun fetchWeatherWithGps() {
        viewModelScope.launch {
            homeWidgetsStore.setWeatherLoading(true)
            weatherClient.fetchForecastForCurrentLocation()
                .onSuccess { data ->
                    homeWidgetsStore.updateWeatherData(data)
                    showMessage("Weather updated for ${data.cityName}")
                }
                .onFailure { err ->
                    homeWidgetsStore.setWeatherLoading(false, err.message)
                    showMessage(err.message ?: "Could not get GPS weather — pick a city manually")
                }
        }
    }

    fun updateQuickEvent(title: String, time: String) {
        homeWidgetsStore.updateQuickEvent(title, time)
    }

    fun updateDockShortcut(index: Int, label: String, glyph: String, url: String) {
        homeWidgetsStore.updateDockShortcut(index, label, glyph, url)
    }
    fun updateAccentColor(id: String) = viewModelScope.launch { repository.preferences.updateAccentColor(id) }
    fun updateWallpaper(id: String, customUri: String? = null) = viewModelScope.launch { repository.preferences.updateWallpaper(id, customUri) }
    fun updateSpeedDialLayout(layout: String) = viewModelScope.launch { repository.preferences.updateSpeedDialLayout(layout) }
    fun updateShowGreetingWidget(show: Boolean) = viewModelScope.launch { repository.preferences.updateShowGreetingWidget(show) }
    fun updateShowSpeedDialWidget(show: Boolean) = viewModelScope.launch { repository.preferences.updateShowSpeedDialWidget(show) }
    fun updateSearchEngine(id: String) = viewModelScope.launch { repository.preferences.updateSearchEngine(id) }
    fun updateProfileName(name: String) = viewModelScope.launch { repository.preferences.updateProfileName(name) }
    fun updateProfileAvatarUri(uri: String) = viewModelScope.launch { repository.preferences.updateProfileAvatarUri(uri) }
    fun updateAdBlockerEnabled(enabled: Boolean) = viewModelScope.launch { repository.preferences.updateAdBlockerEnabled(enabled) }
    fun completeOnboarding() = viewModelScope.launch { repository.preferences.setOnboardingCompleted(true) }

    fun toggleAdBlockerLive() {
        viewModelScope.launch {
            val next = !preferences.value.adBlockerEnabled
            repository.preferences.updateAdBlockerEnabled(next)
            showMessage(if (next) "Ad-Blocker Shield On" else "Ad-Blocker Shield Off")
        }
    }

    fun toggleDesktopModeLive() {
        val tabId = _uiState.value.activeTabId
        if (tabId.isBlank()) return
        val currentSet = _uiState.value.desktopModeTabIds
        val next = tabId !in currentSet
        val updatedSet = if (next) currentSet + tabId else currentSet - tabId
        _uiState.update { it.copy(desktopModeTabIds = updatedSet) }
        engine.setTabDesktopMode(tabId, next)
        showMessage(if (next) "Desktop View active for this tab" else "Mobile View active for this tab")
    }
    fun updateHttpsOnlyEnabled(enabled: Boolean) = viewModelScope.launch { repository.preferences.updateHttpsOnlyEnabled(enabled) }
    fun updateDoNotTrackEnabled(enabled: Boolean) = viewModelScope.launch { repository.preferences.updateDoNotTrackEnabled(enabled) }
    fun updateBlockThirdPartyCookies(enabled: Boolean) = viewModelScope.launch { repository.preferences.updateBlockThirdPartyCookies(enabled) }
    fun updateDohProvider(id: String) = viewModelScope.launch { repository.preferences.updateDohProvider(id) }
    fun updateWifiOnlyDownloads(enabled: Boolean) = viewModelScope.launch { repository.preferences.updateWifiOnlyDownloads(enabled) }
    fun updateAutoDetectMedia(enabled: Boolean) = viewModelScope.launch { repository.preferences.updateAutoDetectMedia(enabled) }
    fun updateDappInjectionEnabled(enabled: Boolean) = viewModelScope.launch { repository.preferences.updateDappInjectionEnabled(enabled) }
    fun updateCustomRpcUrl(url: String) = viewModelScope.launch { repository.preferences.updateCustomRpcUrl(url) }
    fun updateWalletAutoLockMinutes(mins: Int) = viewModelScope.launch { repository.preferences.updateWalletAutoLockMinutes(mins) }
    fun updateAutoCaptchaEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.preferences.updateAutoCaptchaEnabled(enabled)
        showMessage(if (enabled) "Auto-Captcha Solver enabled" else "Auto-Captcha Solver paused")
    }
    fun updateCaptchaSolverApiKey(apiKey: String) = viewModelScope.launch {
        repository.preferences.updateCaptchaSolverApiKey(apiKey)
        showMessage(if (apiKey.isBlank()) "Captcha solver API key cleared" else "Captcha solver API key saved")
    }

    fun addFilterRule(pattern: String, category: String) {
        viewModelScope.launch {
            repository.addFilterRule(pattern, category)
            showMessage("Filter rule saved")
        }
    }

    fun toggleFilterRule(id: Long, enabled: Boolean) = viewModelScope.launch { repository.setFilterRuleEnabled(id, enabled) }
    fun deleteFilterRule(id: Long) = viewModelScope.launch { repository.deleteFilterRule(id) }

    fun saveSitePermission(host: String, js: Boolean, cookies: Boolean, adBlock: Boolean) {
        viewModelScope.launch {
            repository.upsertSitePermission(
                SitePermissionEntity(host = host, javascriptAllowed = js, cookiesAllowed = cookies, adBlockerEnabled = adBlock)
            )
            if (!adBlock) {
                repository.addFilterRule(host, "ALLOWLIST")
            }
            showMessage("Updated permissions for $host")
        }
    }

    // --- Profile Local JSON Backup (with optional encrypted login cookies) ---

    fun isBackupUriEncrypted(uri: Uri, onResult: (Boolean) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val encrypted = try {
                val raw = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                com.example.data.repository.BackupCrypto.isEncryptedEnvelope(raw)
            } catch (_: Exception) {
                false
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onResult(encrypted)
            }
        }
    }

    fun exportProfileBackupToUri(uri: Uri, includeLogins: Boolean = false, passphrase: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cookies = if (includeLogins) {
                    GeckoEngineAdapter.exportAllCookiesJson()
                } else {
                    null
                }
                val json = repository.exportLocalBackupJson(
                    cookies = cookies,
                    passphrase = if (includeLogins) passphrase else null,
                    context = app
                )
                app.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                val msg = if (includeLogins && cookies != null) {
                    "Encrypted backup exported (${cookies.length()} cookies saved)"
                } else if (includeLogins) {
                    "Encrypted backup exported (no GeckoView cookies found yet)"
                } else {
                    "Local profile backup exported"
                }
                showMessage(msg)
            } catch (e: Exception) {
                showMessage("Export failed: ${e.message}")
            }
        }
    }

    fun importProfileBackupFromUri(uri: Uri, passphrase: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val raw = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException("Empty file")
                val summary = repository.importLocalBackupJson(raw, passphrase, app)
                var cookieMsg = ""
                if (summary.cookies != null && summary.cookies.length() > 0) {
                    val (imported, failed) = GeckoEngineAdapter.importCookiesJson(summary.cookies)
                    cookieMsg = ", $imported logins/cookies restored" + if (failed > 0) " ($failed skipped)" else ""
                }
                val extras = buildList {
                    if (summary.avatarRestored) add("avatar")
                    if (summary.wallpaperRestored) add("wallpaper")
                }.joinToString(", ").let { if (it.isNotEmpty()) ", $it" else "" }
                showMessage(
                    "Restored settings, ${summary.bookmarksRestored} bookmarks, ${summary.historyRestored} history, ${summary.tabsRestored} tabs, ${summary.speedDialRestored} shortcuts$extras$cookieMsg"
                )
            } catch (e: Exception) {
                showMessage("Import failed: ${e.message}")
            }
        }
    }

    // --- Downloads & Video Grabber ---

    fun startDownload(url: String, fileName: String, mimeType: String) {
        if (!UrlResolver.isSafeBrowsableUrl(url)) {
            showMessage("Unsupported download URL scheme")
            return
        }
        downloadManager.enqueueDownload(
            url = url,
            suggestedFileName = fileName,
            mimeType = mimeType,
            wifiOnly = preferences.value.wifiOnlyDownloads,
            convertTsToMp4 = _uiState.value.convertTsToMp4
        )
        showMessage("Downloading $fileName to Downloads/BeeSurf")
    }

    fun downloadDetectedMedia(
        resource: DetectedMediaResource,
        customFileName: String? = null,
        convertTsToMp4: Boolean = _uiState.value.convertTsToMp4,
        wifiOnly: Boolean = preferences.value.wifiOnlyDownloads,
        startImmediately: Boolean = true
    ) {
        if (resource.isDrmProtected) {
            showMessage("DRM-protected stream cannot be downloaded")
            return
        }
        val label = customFileName?.trim()?.takeIf { it.isNotBlank() } ?: resource.title
        downloadManager.enqueueDetectedMedia(
            resource = resource,
            customFileName = label,
            convertTsToMp4 = convertTsToMp4,
            wifiOnly = wifiOnly,
            startImmediately = startImmediately
        )
        // Remove queued item from the detected list on both GeckoView & WebView
        _uiState.update { current ->
            val updated = current.detectedMediaByTab.mapValues { (_, items) ->
                items.filterNot { it.url == resource.url }
            }.filterValues { it.isNotEmpty() }
            current.copy(detectedMediaByTab = updated)
        }
        val suffix = if (resource.isHlsPlaylist && resource.segmentCount > 0) {
            " (${resource.segmentCount} parts)"
        } else {
            ""
        }
        showMessage(
            if (startImmediately) "Started download: $label$suffix"
            else "Added to queue: $label$suffix"
        )
    }

    fun updateMaxConcurrentDownloads(count: Int) =
        viewModelScope.launch { repository.preferences.updateMaxConcurrentDownloads(count) }

    fun updateDownloadPartsPerFile(parts: Int) =
        viewModelScope.launch { repository.preferences.updateDownloadPartsPerFile(parts) }

    fun updateSpeedLimitEnabled(enabled: Boolean) =
        viewModelScope.launch { repository.preferences.updateSpeedLimitEnabled(enabled) }

    fun updateSpeedLimitKbPerSec(kb: Int) =
        viewModelScope.launch { repository.preferences.updateSpeedLimitKbPerSec(kb) }

    fun updateApplySpeedLimitToAll(apply: Boolean) =
        viewModelScope.launch { repository.preferences.updateApplySpeedLimitToAll(apply) }

    fun downloadDetectedMediaBatch(
        resources: List<DetectedMediaResource>,
        convertTsToMp4: Boolean = _uiState.value.convertTsToMp4
    ) {
        val valid = resources.filterNot { it.isDrmProtected }
        if (valid.isEmpty()) return
        valid.forEach { res ->
            downloadManager.enqueueDetectedMedia(
                resource = res,
                customFileName = null,
                convertTsToMp4 = convertTsToMp4,
                wifiOnly = preferences.value.wifiOnlyDownloads
            )
        }
        val queuedUrls = valid.map { it.url }.toSet()
        _uiState.update { current ->
            val updated = current.detectedMediaByTab.mapValues { (_, items) ->
                items.filterNot { it.url in queuedUrls }
            }.filterValues { it.isNotEmpty() }
            current.copy(detectedMediaByTab = updated)
        }
        showMessage("Queued ${valid.size} video download(s) to Downloads/BeeSurf")
    }

    fun streamDetectedMediaInNewTab(resource: DetectedMediaResource) {
        _uiState.update { it.copy(isVideoGrabberPopupOpen = false) }
        openUrlOrSearch(resource.url, openInNewTab = true)
    }

    fun triggerMediaScanOnActiveTab() {
        val id = _uiState.value.activeTabId
        if (id.isNotBlank()) {
            engine.scanActivePageMedia(id)
            showMessage("Scanning active page for playable non-DRM media...")
        }
    }

    // --- Mozilla Firefox Add-ons (GeckoView + Official AMO API v5) ---

    val geckoAddons: StateFlow<List<GeckoAddonItem>> = GeckoAddonManager.installedAddons
    val pendingGeckoInstallPrompt: StateFlow<PendingAddonInstallPrompt?> = GeckoAddonManager.pendingInstallPrompt
    val isGeckoAddonBusy: StateFlow<Boolean> = GeckoAddonManager.isBusy
    val activeGeckoAddonPopup: StateFlow<GeckoAddonPopupState?> = GeckoAddonManager.activePopup

    private val _isExtensionsPickerOpen = MutableStateFlow(false)
    val isExtensionsPickerOpen: StateFlow<Boolean> = _isExtensionsPickerOpen.asStateFlow()

    fun openExtensionsPicker() {
        refreshGeckoAddons()
        _isExtensionsPickerOpen.value = true
    }

    fun dismissExtensionsPicker() {
        _isExtensionsPickerOpen.value = false
    }

    private val _amoCatalog = MutableStateFlow<List<AmoAddonCatalogItem>>(emptyList())
    val amoCatalog: StateFlow<List<AmoAddonCatalogItem>> = _amoCatalog.asStateFlow()

    private val _isAmoLoading = MutableStateFlow(false)
    val isAmoLoading: StateFlow<Boolean> = _isAmoLoading.asStateFlow()

    private val _amoError = MutableStateFlow<String?>(null)
    val amoError: StateFlow<String?> = _amoError.asStateFlow()

    private val _amoSearchQuery = MutableStateFlow("")
    val amoSearchQuery: StateFlow<String> = _amoSearchQuery.asStateFlow()

    private val _amoFilter = MutableStateFlow("popular")
    val amoFilter: StateFlow<String> = _amoFilter.asStateFlow()

    fun refreshGeckoAddons() {
        val geckoAdapter = engine as? GeckoEngineAdapter
        if (geckoAdapter != null) {
            geckoAdapter.ensureAddonRuntimeReady()
        } else {
            GeckoAddonManager.refreshInstalledAddons()
        }
    }

    fun updateAmoSearchQuery(query: String) {
        _amoSearchQuery.value = query
    }

    fun loadAmoCatalog(filter: String = _amoFilter.value, forceReload: Boolean = false) {
        _amoFilter.value = filter
        if (!forceReload && _amoCatalog.value.isNotEmpty() && _amoSearchQuery.value.isBlank() && filter == _amoFilter.value) {
            // Still reload if caller switched filter or catalog is empty
        }
        viewModelScope.launch {
            _isAmoLoading.value = true
            _amoError.value = null
            val query = _amoSearchQuery.value.trim()
            val result = when {
                query.isNotEmpty() -> AmoStoreClient.searchAndroidAddons(query)
                filter == "recommended" -> AmoStoreClient.fetchRecommendedAndroidAddons()
                else -> AmoStoreClient.fetchPopularAndroidAddons()
            }
            result.onSuccess { list ->
                _amoCatalog.value = list
            }.onFailure { err ->
                _amoError.value = err.message ?: "Could not load addons.mozilla.org"
            }
            _isAmoLoading.value = false
        }
    }

    fun searchAmoAddons(query: String) {
        _amoSearchQuery.value = query
        loadAmoCatalog(filter = _amoFilter.value, forceReload = true)
    }

    fun installGeckoAddonFromAmo(item: AmoAddonCatalogItem) {
        val geckoAdapter = engine as? GeckoEngineAdapter
        if (geckoAdapter == null) {
            showMessage("Switch engine to GeckoView (Firefox) in Settings to install Firefox add-ons.")
            return
        }
        geckoAdapter.ensureAddonRuntimeReady()
        GeckoAddonManager.installFromXpiUrl(item.xpiDownloadUrl)
    }

    fun installGeckoAddonFromFileUri(uri: Uri) {
        val geckoAdapter = engine as? GeckoEngineAdapter
        if (geckoAdapter == null) {
            showMessage("Switch engine to GeckoView (Firefox) in Settings to install .xpi files.")
            return
        }
        geckoAdapter.ensureAddonRuntimeReady()
        GeckoAddonManager.installFromFileUri(app, uri)
    }

    fun setGeckoAddonEnabled(addonId: String, enabled: Boolean) {
        GeckoAddonManager.setEnabled(addonId, enabled)
    }

    fun setGeckoAddonPrivateBrowsing(addonId: String, allowed: Boolean) {
        GeckoAddonManager.setAllowedInPrivateBrowsing(addonId, allowed)
    }

    fun uninstallGeckoAddon(addonId: String) {
        GeckoAddonManager.uninstall(addonId)
    }

    fun updateAllGeckoAddons() {
        val geckoAdapter = engine as? GeckoEngineAdapter
        if (geckoAdapter == null) {
            showMessage("Switch engine to GeckoView (Firefox) in Settings to update add-ons.")
            return
        }
        geckoAdapter.ensureAddonRuntimeReady()
        GeckoAddonManager.updateAllAddons()
    }

    fun respondToGeckoInstallPrompt(allow: Boolean, allowPrivateBrowsing: Boolean) {
        GeckoAddonManager.respondToInstallPrompt(allow, allowPrivateBrowsing)
    }

    fun dismissGeckoInstallPrompt() {
        GeckoAddonManager.dismissInstallPrompt()
    }

    fun openOfficialAmoStore() {
        openUrlOrSearch(AmoStoreClient.OFFICIAL_AMO_ANDROID_STORE_URL, openInNewTab = true)
    }

    fun openGeckoAddonPopup(addonId: String) {
        val geckoAdapter = engine as? GeckoEngineAdapter
        if (geckoAdapter == null) {
            showMessage("Switch engine to GeckoView (Firefox) in Settings to open add-on popups.")
            return
        }
        geckoAdapter.ensureAddonRuntimeReady()
        GeckoAddonManager.openExtensionPopup(addonId)
    }

    fun closeGeckoAddonPopup() {
        GeckoAddonManager.closeActivePopup()
    }

    fun openGeckoAddonPage(url: String) {
        if (url.isNotBlank()) {
            openUrlOrSearch(url, openInNewTab = true)
        }
    }

    // --- Extensions Manager ---

    fun inspectAndAddExtensionFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = ExtensionPackageInspector.inspectFromUri(app, uri)
            result.onSuccess { ext ->
                repository.upsertExtension(ext)
                showMessage("Installed extension: ${ext.name}")
            }.onFailure { err ->
                showMessage("Package inspection failed: ${err.message}")
            }
        }
    }

    fun createUserScriptExtension(name: String, hostPattern: String, jsCode: String) {
        viewModelScope.launch {
            val ext = ExtensionPackageInspector.createUserContentScriptExtension(name, hostPattern, jsCode)
            repository.upsertExtension(ext)
            showMessage("Added content script extension: ${ext.name}")
        }
    }

    fun setExtensionEnabled(ext: ExtensionEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.setExtensionEnabled(ext.id, enabled)
            showMessage(if (enabled) "Enabled ${ext.name}" else "Disabled ${ext.name}")
        }
    }

    fun setExtensionPinned(id: String, pinned: Boolean) {
        viewModelScope.launch { repository.setExtensionPinned(id, pinned) }
    }

    fun removeExtension(id: String) {
        viewModelScope.launch {
            repository.deleteExtension(id)
            showMessage("Extension removed")
        }
    }

    // --- Encrypted Web3 Wallet & Live RPC ---

    fun createWallet(pin: String, label: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val (mnemonic, vaultData) = keyVault.createNewVault(pin, label.ifBlank { "Account 1" })
                _walletState.value = WalletUiState(
                    hasVault = true,
                    isUnlocked = true,
                    vaultData = vaultData,
                    newlyCreatedMnemonic = mnemonic,
                    customTokens = keyVault.loadAllCustomTokens()
                )
                refreshWalletRpcTelemetry()
            } catch (e: Exception) {
                _walletState.update { it.copy(authError = e.message ?: "Could not create wallet") }
            }
        }
    }

    fun importWalletMnemonic(pin: String, mnemonic: String, label: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val vaultData = keyVault.importVaultFromMnemonic(pin, mnemonic, label.ifBlank { "Imported Wallet" })
                _walletState.value = WalletUiState(
                    hasVault = true,
                    isUnlocked = true,
                    vaultData = vaultData,
                    customTokens = keyVault.loadAllCustomTokens()
                )
                refreshWalletRpcTelemetry()
            } catch (e: Exception) {
                _walletState.update { it.copy(authError = e.message ?: "Invalid recovery phrase") }
            }
        }
    }

    fun importWalletPrivateKey(pin: String, privateKeyHex: String, label: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val vaultData = keyVault.importVaultFromPrivateKey(pin, privateKeyHex, label.ifBlank { "Imported Key" })
                _walletState.value = WalletUiState(
                    hasVault = true,
                    isUnlocked = true,
                    vaultData = vaultData,
                    customTokens = keyVault.loadAllCustomTokens()
                )
                refreshWalletRpcTelemetry()
            } catch (e: Exception) {
                _walletState.update { it.copy(authError = e.message ?: "Invalid private key") }
            }
        }
    }

    fun importWatchOnlyAddress(pin: String, address: String, label: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val vaultData = keyVault.importWatchOnlyVault(pin, address, label.ifBlank { "Watch Account" })
                _walletState.value = WalletUiState(
                    hasVault = true,
                    isUnlocked = true,
                    vaultData = vaultData,
                    customTokens = keyVault.loadAllCustomTokens()
                )
                refreshWalletRpcTelemetry()
            } catch (e: Exception) {
                _walletState.update { it.copy(authError = e.message ?: "Invalid wallet address") }
            }
        }
    }

    fun unlockWallet(pin: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val unlocked = keyVault.unlock(pin)
            if (unlocked == null) {
                val lockSecs = keyVault.remainingLockoutSeconds()
                val msg = if (lockSecs > 0) {
                    "Too many wrong PIN attempts. Try again in ${lockSecs}s."
                } else {
                    "Incorrect PIN"
                }
                _walletState.update { it.copy(authError = msg) }
            } else {
                _walletState.value = WalletUiState(
                    hasVault = true,
                    isUnlocked = true,
                    vaultData = unlocked,
                    customTokens = keyVault.loadAllCustomTokens()
                )
                refreshWalletRpcTelemetry()
            }
        }
    }

    fun lockWallet() {
        _walletState.value = WalletUiState(
            hasVault = keyVault.hasVault(),
            isUnlocked = false,
            customTokens = _walletState.value.customTokens
        )
    }

    fun clearNewlyCreatedMnemonic() {
        _walletState.update { it.copy(newlyCreatedMnemonic = null) }
    }

    fun addWalletAccount(label: String) {
        val current = _walletState.value.vaultData ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val updated = keyVault.addDerivedAccount(current, label)
            _walletState.update { it.copy(vaultData = updated) }
            refreshWalletRpcTelemetry()
        }
    }

    fun selectWalletAccount(accountId: String) {
        val current = _walletState.value.vaultData ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val updated = keyVault.selectAccount(current, accountId)
            _walletState.update { it.copy(vaultData = updated) }
            refreshWalletRpcTelemetry()
        }
    }

    fun selectWeb3Network(chainId: String) {
        viewModelScope.launch {
            repository.preferences.updateActiveWeb3Chain(chainId)
            refreshWalletRpcTelemetry(overrideChainId = chainId)
        }
    }

    fun refreshWalletRpcTelemetry(overrideChainId: String? = null) {
        val account = _walletState.value.activeAccount ?: return
        val prefs = preferences.value
        val chainId = overrideChainId ?: prefs.activeWeb3ChainId
        val network = SupportedWeb3Networks.byId(chainId)
        val customForChain = _walletState.value.customTokens.filter { it.chainId == network.id }
        viewModelScope.launch {
            _walletState.update { it.copy(isLoadingRpc = true, rpcError = null) }
            val result = rpcClient.fetchTelemetry(network, account, prefs.customRpcUrl, customForChain)
            result.onSuccess { telemetry ->
                _walletState.update { it.copy(isLoadingRpc = false, telemetry = telemetry, rpcError = null) }
            }.onFailure { err ->
                _walletState.update {
                    it.copy(
                        isLoadingRpc = false,
                        rpcError = err.message ?: "Network RPC unreachable"
                    )
                }
            }
        }
    }

    fun lookupErc20Metadata(contractAddress: String) {
        val prefs = preferences.value
        val network = SupportedWeb3Networks.byId(prefs.activeWeb3ChainId)
        viewModelScope.launch {
            _walletState.update { it.copy(erc20Lookup = Erc20LookupUiState(isLoading = true)) }
            val res = rpcClient.fetchErc20Metadata(network, contractAddress, prefs.customRpcUrl)
            res.onSuccess { meta ->
                _walletState.update { it.copy(erc20Lookup = Erc20LookupUiState(isLoading = false, metadata = meta)) }
            }.onFailure { err ->
                _walletState.update {
                    it.copy(erc20Lookup = Erc20LookupUiState(isLoading = false, error = err.message ?: "Lookup failed"))
                }
            }
        }
    }

    fun clearErc20Lookup() {
        _walletState.update { it.copy(erc20Lookup = Erc20LookupUiState()) }
    }

    fun addCustomErc20Token(contractAddress: String, symbol: String, name: String, decimals: Int) {
        val prefs = preferences.value
        val network = SupportedWeb3Networks.byId(prefs.activeWeb3ChainId)
        if (network.family != ChainFamily.EVM) {
            showMessage("Custom ERC-20 tokens require an EVM network")
            return
        }
        val cleanAddr = contractAddress.trim()
        val cleanSym = symbol.trim().uppercase()
        if (!Web3CryptoEngine.isValidEvmAddress(cleanAddr) || cleanSym.isBlank()) {
            showMessage("Enter a valid 0x contract address and token symbol")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val token = CustomErc20Token(
                chainId = network.id,
                contractAddress = Web3CryptoEngine.toEip55Checksum(cleanAddr),
                symbol = cleanSym.take(16),
                name = name.trim().ifBlank { cleanSym }.take(40),
                decimals = decimals.coerceIn(0, 36)
            )
            val updatedList = keyVault.addCustomToken(token)
            _walletState.update {
                it.copy(customTokens = updatedList, erc20Lookup = Erc20LookupUiState())
            }
            showMessage("Added ${token.symbol} on ${network.name}")
            refreshWalletRpcTelemetry()
        }
    }

    fun removeCustomErc20Token(contractAddress: String) {
        val network = SupportedWeb3Networks.byId(preferences.value.activeWeb3ChainId)
        viewModelScope.launch(Dispatchers.IO) {
            val updated = keyVault.removeCustomToken(network.id, contractAddress)
            _walletState.update { it.copy(customTokens = updated) }
            showMessage("Removed custom token")
            refreshWalletRpcTelemetry()
        }
    }

    fun estimateSendGas(token: WalletTokenAsset, toAddress: String, amountText: String) {
        val account = _walletState.value.activeAccount ?: return
        val prefs = preferences.value
        val network = SupportedWeb3Networks.byId(prefs.activeWeb3ChainId)
        if (network.family != ChainFamily.EVM || account.evmAddress.isBlank()) return
        val amountRaw = Web3RpcClient.parseUserAmountToRaw(amountText, token.decimals) ?: java.math.BigInteger.ZERO
        viewModelScope.launch {
            _walletState.update { it.copy(sendTxState = it.sendTxState.copy(isEstimatingGas = true, error = null)) }
            val res = rpcClient.estimateGasAndFee(
                network = network,
                fromAddress = account.evmAddress,
                toAddress = toAddress,
                token = token,
                amountRaw = amountRaw,
                customRpcUrl = prefs.customRpcUrl
            )
            res.onSuccess { est ->
                _walletState.update {
                    it.copy(sendTxState = it.sendTxState.copy(isEstimatingGas = false, gasEstimate = est))
                }
            }.onFailure { err ->
                _walletState.update {
                    it.copy(sendTxState = it.sendTxState.copy(isEstimatingGas = false, error = err.message))
                }
            }
        }
    }

    fun sendEvmTransaction(token: WalletTokenAsset, toAddress: String, amountText: String) {
        val wallet = _walletState.value
        val account = wallet.activeAccount ?: return
        if (account.isWatchOnly) {
            _walletState.update { it.copy(sendTxState = it.sendTxState.copy(error = "Watch-only account cannot sign transactions")) }
            return
        }
        val privHex = wallet.vaultData?.privateKeysByAccountId?.get(account.id)
        if (privHex.isNullOrBlank()) {
            _walletState.update { it.copy(sendTxState = it.sendTxState.copy(error = "Private key unavailable in vault")) }
            return
        }
        val cleanTo = toAddress.trim()
        if (!Web3CryptoEngine.isValidEvmAddress(cleanTo)) {
            _walletState.update { it.copy(sendTxState = it.sendTxState.copy(error = "Enter a valid 0x recipient address")) }
            return
        }
        val amountRaw = Web3RpcClient.parseUserAmountToRaw(amountText, token.decimals)
        if (amountRaw == null || amountRaw <= java.math.BigInteger.ZERO) {
            _walletState.update { it.copy(sendTxState = it.sendTxState.copy(error = "Enter a valid amount greater than 0")) }
            return
        }
        if (amountRaw > token.rawBalance) {
            _walletState.update { it.copy(sendTxState = it.sendTxState.copy(error = "Insufficient ${token.symbol} balance")) }
            return
        }

        val prefs = preferences.value
        val network = SupportedWeb3Networks.byId(prefs.activeWeb3ChainId)
        val cachedGas = wallet.sendTxState.gasEstimate

        viewModelScope.launch {
            _walletState.update { it.copy(sendTxState = it.sendTxState.copy(isSending = true, error = null, txHash = null)) }
            val result = rpcClient.sendSignedEvmTransaction(
                network = network,
                fromAddress = account.evmAddress,
                privateKeyHex = privHex,
                toAddress = cleanTo,
                token = token,
                amountRaw = amountRaw,
                gasEstimateOverride = cachedGas,
                customRpcUrl = prefs.customRpcUrl
            )
            result.onSuccess { txHash ->
                _walletState.update {
                    it.copy(sendTxState = it.sendTxState.copy(isSending = false, txHash = txHash, error = null))
                }
                showMessage("Transaction broadcast to ${network.name}")
                refreshWalletRpcTelemetry()
            }.onFailure { err ->
                _walletState.update {
                    it.copy(sendTxState = it.sendTxState.copy(isSending = false, error = err.message ?: "Broadcast failed"))
                }
            }
        }
    }

    fun clearSendTxState() {
        _walletState.update { it.copy(sendTxState = SendTxUiState()) }
    }

    fun resetVault() {
        keyVault.deleteVault()
        _walletState.value = WalletUiState(
            hasVault = false,
            isUnlocked = false,
            customTokens = _walletState.value.customTokens
        )
        showMessage("Local encrypted wallet vault wiped")
    }

    // --- DApp EIP-1193 Consent Resolution ---

    fun approveDAppRequest() {
        val req = _uiState.value.pendingDAppRequest ?: return
        val wallet = _walletState.value
        if (!wallet.isUnlocked || wallet.activeAccount == null || wallet.activeAccount!!.evmAddress.isBlank()) {
            engine.resolveDAppRequest(req.tabId, req.requestId, null, "Unlock BeeSurf Web3 Wallet with an EVM account first")
            _uiState.update { state ->
                state.copy(
                    pendingDAppRequest = state.pendingDAppQueue.firstOrNull(),
                    pendingDAppQueue = if (state.pendingDAppQueue.isNotEmpty()) state.pendingDAppQueue.drop(1) else emptyList()
                )
            }
            showMessage("Unlock Web3 Wallet to approve DApp request")
            return
        }
        val activeAcc = wallet.activeAccount!!
        when (req.method) {
            "eth_requestAccounts", "eth_accounts" -> {
                val arrJson = JSONArray().put(activeAcc.evmAddress).toString()
                engine.resolveDAppRequest(req.tabId, req.requestId, arrJson, null)
            }
            "wallet_requestPermissions" -> {
                val caveats = JSONArray().put(
                    JSONObject()
                        .put("type", "restrictReturnedAccounts")
                        .put("value", JSONArray().put(activeAcc.evmAddress))
                )
                val perm = JSONArray().put(
                    JSONObject()
                        .put("parentCapability", "eth_accounts")
                        .put("caveats", caveats)
                ).toString()
                engine.resolveDAppRequest(req.tabId, req.requestId, perm, null)
            }
            "wallet_getPermissions" -> {
                val caveats = JSONArray().put(
                    JSONObject()
                        .put("type", "restrictReturnedAccounts")
                        .put("value", JSONArray().put(activeAcc.evmAddress))
                )
                val perm = JSONArray().put(
                    JSONObject()
                        .put("parentCapability", "eth_accounts")
                        .put("caveats", caveats)
                ).toString()
                engine.resolveDAppRequest(req.tabId, req.requestId, perm, null)
            }
            "wallet_revokePermissions" -> {
                engine.resolveDAppRequest(req.tabId, req.requestId, "null", null)
            }
            "wallet_switchEthereumChain" -> {
                val rawChain = runCatching {
                    JSONArray(req.payloadPreview).optJSONObject(0)?.optString("chainId").orEmpty()
                }.getOrDefault("").trim().lowercase()
                val parsedChainLong = if (rawChain.startsWith("0x")) {
                    rawChain.removePrefix("0x").toLongOrNull(16)
                } else {
                    rawChain.toLongOrNull(10)
                }
                val match = SupportedWeb3Networks.all.firstOrNull { net ->
                    val netHex = net.chainIdHex.lowercase()
                    val netLong = netHex.removePrefix("0x").toLongOrNull(16)
                    netHex == rawChain || (parsedChainLong != null && netLong == parsedChainLong)
                }
                if (match != null) {
                    selectWeb3Network(match.id)
                }
                // Always resolve cleanly so DApps like PancakeSwap don't abort connection on chain-switch
                engine.resolveDAppRequest(req.tabId, req.requestId, "null", null)
            }
            "wallet_addEthereumChain" -> {
                runCatching {
                    val obj = JSONArray(req.payloadPreview).optJSONObject(0)
                    val rawChain = obj?.optString("chainId").orEmpty().trim().lowercase()
                    val chainIdLong = if (rawChain.startsWith("0x")) {
                        rawChain.removePrefix("0x").toLongOrNull(16)
                    } else {
                        rawChain.toLongOrNull(10)
                    }
                    val chainName = obj?.optString("chainName").orEmpty()
                    val rpcUrls = obj?.optJSONArray("rpcUrls")
                    val rpcUrl = (0 until (rpcUrls?.length() ?: 0))
                        .map { rpcUrls?.optString(it).orEmpty().trim() }
                        .firstOrNull { SupportedWeb3Networks.isValidRpcUrl(it) }
                        .orEmpty()
                    val symbol = obj?.optJSONObject("nativeCurrency")?.optString("symbol").orEmpty().ifBlank { "ETH" }
                    val explorer = obj?.optJSONArray("blockExplorerUrls")?.optString(0).orEmpty()
                    val looksTestnet = chainName.contains("test", ignoreCase = true) ||
                        chainName.contains("sepolia", ignoreCase = true) ||
                        chainName.contains("holesky", ignoreCase = true) ||
                        chainName.contains("amoy", ignoreCase = true) ||
                        chainName.contains("devnet", ignoreCase = true)
                    if (chainIdLong != null && chainIdLong > 0L && rpcUrl.isNotBlank()) {
                        addCustomWeb3Network(
                            name = chainName.ifBlank { "Chain $chainIdLong" },
                            rpcUrl = rpcUrl,
                            chainId = chainIdLong,
                            symbol = symbol,
                            explorerBaseUrl = explorer,
                            isTestnet = looksTestnet
                        )
                    }
                }
                engine.resolveDAppRequest(req.tabId, req.requestId, "null", null)
            }
            "personal_sign" -> {
                val privHex = wallet.vaultData?.privateKeysByAccountId?.get(activeAcc.id)
                if (privHex.isNullOrBlank()) {
                    engine.resolveDAppRequest(req.tabId, req.requestId, null, "Watch-only account cannot sign messages")
                } else {
                    val sig = Web3CryptoEngine.signPersonalMessageDeterministic(req.payloadPreview, privHex)
                    engine.resolveDAppRequest(req.tabId, req.requestId, JSONObject.quote(sig), null)
                }
            }
            "eth_signTypedData_v4" -> {
                engine.resolveDAppRequest(
                    req.tabId,
                    req.requestId,
                    null,
                    "Full EIP-712 typed-data signing is disabled until structured hashing is enabled for safety."
                )
            }
            else -> {
                engine.resolveDAppRequest(req.tabId, req.requestId, null, "Unsupported DApp method")
            }
        }
        _uiState.update { state ->
            state.copy(
                pendingDAppRequest = state.pendingDAppQueue.firstOrNull(),
                pendingDAppQueue = if (state.pendingDAppQueue.isNotEmpty()) state.pendingDAppQueue.drop(1) else emptyList()
            )
        }
    }

    fun addCustomWeb3Network(
        name: String,
        rpcUrl: String,
        chainId: Long,
        symbol: String,
        explorerBaseUrl: String,
        isTestnet: Boolean
    ) {
        if (!SupportedWeb3Networks.isValidRpcUrl(rpcUrl)) {
            showMessage("Custom RPC URL must use https:// (or http://localhost)")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = repository.preferences.preferencesFlow.first()
            val current = SupportedWeb3Networks.parseCustomNetworks(prefs.customWeb3NetworksJson).toMutableList()
            val id = "eip155:$chainId"
            current.removeAll { it.id == id }
            current.add(
                com.example.wallet.Web3Network(
                    id = id,
                    name = name.trim().ifBlank { "Chain $chainId" },
                    symbol = symbol.trim().uppercase().ifBlank { "ETH" },
                    family = com.example.wallet.ChainFamily.EVM,
                    chainId = chainId,
                    chainIdHex = "0x${chainId.toString(16)}",
                    defaultRpcUrl = rpcUrl.trim(),
                    explorerBaseUrl = explorerBaseUrl.trim(),
                    explorerTxBaseUrl = explorerBaseUrl.trim(),
                    isTestnet = isTestnet,
                    isCustom = true
                )
            )
            val hidden = prefs.hiddenWeb3NetworkIds.split(",").filter { it.isNotBlank() && it != id }.toSet()
            SupportedWeb3Networks.syncState(current, hidden)
            repository.preferences.updateCustomWeb3NetworksJson(SupportedWeb3Networks.serializeCustomNetworks(current))
            repository.preferences.updateHiddenWeb3NetworkIds(hidden.joinToString(","))
            repository.preferences.updateActiveWeb3Chain(id)
            showMessage("Added network: ${name.trim()}")
            refreshWalletRpcTelemetry()
        }
    }

    fun removeOrHideWeb3Network(networkId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = repository.preferences.preferencesFlow.first()
            val custom = SupportedWeb3Networks.parseCustomNetworks(prefs.customWeb3NetworksJson).toMutableList()
            val hidden = prefs.hiddenWeb3NetworkIds.split(",").filter { it.isNotBlank() }.toMutableSet()
            val isCustom = custom.any { it.id == networkId }
            val activeCount = SupportedWeb3Networks.all.size
            if (activeCount <= 1 && SupportedWeb3Networks.all.first().id == networkId) {
                showMessage("Keep at least one active network")
                return@launch
            }
            if (isCustom) {
                custom.removeAll { it.id == networkId }
                repository.preferences.updateCustomWeb3NetworksJson(SupportedWeb3Networks.serializeCustomNetworks(custom))
            } else {
                hidden.add(networkId)
                repository.preferences.updateHiddenWeb3NetworkIds(hidden.joinToString(","))
            }
            SupportedWeb3Networks.syncState(custom, hidden)
            if (prefs.activeWeb3ChainId == networkId) {
                repository.preferences.updateActiveWeb3Chain(SupportedWeb3Networks.all.first().id)
            }
            showMessage(if (isCustom) "Network removed" else "Network hidden")
            refreshWalletRpcTelemetry()
        }
    }

    fun restoreDefaultWeb3Networks() {
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = repository.preferences.preferencesFlow.first()
            val custom = SupportedWeb3Networks.parseCustomNetworks(prefs.customWeb3NetworksJson)
            SupportedWeb3Networks.syncState(custom, emptySet())
            repository.preferences.updateHiddenWeb3NetworkIds("")
            showMessage("Default networks restored")
            refreshWalletRpcTelemetry()
        }
    }

    fun hideWeb3Token(tokenId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = repository.preferences.preferencesFlow.first()
            val hidden = prefs.hiddenWeb3TokenIds.split(",").filter { it.isNotBlank() }.toMutableSet()
            hidden.add(tokenId)
            repository.preferences.updateHiddenWeb3TokenIds(hidden.joinToString(","))
            showMessage("Token hidden")
        }
    }

    fun restoreHiddenWeb3Tokens() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.preferences.updateHiddenWeb3TokenIds("")
            showMessage("Hidden tokens restored")
        }
    }

    fun hideBrowserChrome() {
        _uiState.update { it.copy(isActionMenuOpen = false, isBrowserChromeVisible = false) }
    }

    fun showBrowserChrome() {
        _uiState.update { it.copy(isBrowserChromeVisible = true) }
    }

    fun rejectDAppRequest() {
        val req = _uiState.value.pendingDAppRequest ?: return
        engine.resolveDAppRequest(req.tabId, req.requestId, null, "User rejected request")
        _uiState.update { state ->
            state.copy(
                pendingDAppRequest = state.pendingDAppQueue.firstOrNull(),
                pendingDAppQueue = if (state.pendingDAppQueue.isNotEmpty()) state.pendingDAppQueue.drop(1) else emptyList()
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        engine.releaseAll()
    }
}
