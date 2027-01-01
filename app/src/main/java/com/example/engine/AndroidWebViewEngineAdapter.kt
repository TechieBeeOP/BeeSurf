package com.example.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Hardened live Android System WebView engine adapter implementing BrowserEngineProvider.
 * Explicitly reports that it is running on Android WebView (Chromium Blink) while keeping the
 * exact pluggable contract ready for a compiled native Mises Chromium engine.
 */
class AndroidWebViewEngineAdapter(
    private val context: Context,
    private val adFilterEngine: AdFilterEngine,
    private val callbacks: BrowserEngineCallbacks
) : BrowserEngineProvider {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val probeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        probeScope.launch {
            val status = FilterListManager.refreshIfNeeded(context)
            if (status.ok) {
                val rules = FilterListManager.loadRules(context)
                adFilterEngine.updateDownloadedRules(rules)
                callbacks.onEngineNotice("ফিল্টার লোড: ${rules.size} নিয়ম। ${status.message}")
            } else {
                callbacks.onEngineNotice("ফিল্টার লোড ব্যর্থ: ${status.message}")
            }
        }
    }

    private val maxLiveWebViews = 6

    /** URLs requested before the tab's WebView existed. */
    private val pendingUrls = ConcurrentHashMap<String, String>()

    private val webViews = LinkedHashMap<String, WebView>(8, 0.75f, true)
    private val privateFlags = HashMap<String, Boolean>()
    private val pageHosts = ConcurrentHashMap<String, String>()
    private val pageUrls = ConcurrentHashMap<String, String>()
    private val lastUserTouchAt = ConcurrentHashMap<String, Long>()
    private val pageTitles = ConcurrentHashMap<String, String>()
    private val blockedCounts = ConcurrentHashMap<String, Int>()
    private val inspectedCandidateUrls = ConcurrentHashMap<String, MutableSet<String>>()
    private val emittedMediaUrls = ConcurrentHashMap<String, MutableSet<String>>()
    private val lastTouchedLinkText = ConcurrentHashMap<String, Pair<String, String>>()
    private val bypassExternalAppUrls = ConcurrentHashMap<String, String>()
    private val visibleBarInsets = ConcurrentHashMap<String, Pair<Int, Int>>()

    @Volatile
    private var policy = EngineRuntimePolicy()

    private val _tabStates = MutableStateFlow<Map<String, TabRenderState>>(emptyMap())
    override val tabStates: StateFlow<Map<String, TabRenderState>> = _tabStates.asStateFlow()

    private val _activePopupWebView = MutableStateFlow<PopupWebViewState?>(null)
    override val activePopupWebView: StateFlow<PopupWebViewState?> = _activePopupWebView.asStateFlow()
    private var currentPopupWebView: WebView? = null

    override val capabilities: EngineCapabilities = EngineCapabilities(
        engineId = "android-webview-chromium-adapter",
        displayName = "Android Chromium WebView Adapter",
        versionSummary = "System Chromium Blink (Mises Interface Ready)",
        isNativeMisesChromium = false,
        supportsNativeCrxBackgroundWorkers = false,
        supportsContentScriptExtensions = true,
        supportsHardwareAcceleration = true,
        supportsAdInterception = true,
        supportsWeb3Eip1193Bridge = true
    )

    private val defaultMobileUserAgent: String by lazy {
        val raw = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrDefault("")
        val cleaned = raw
            .replace(Regex(";\\s*wv\\b"), "")
            .replace(Regex("\\s*Version/\\d+(?:\\.\\d+)*"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        cleaned.ifBlank {
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        }
    }

    private val desktopModeByTab = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private val desktopUserAgent =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    override fun updatePolicy(policy: EngineRuntimePolicy) {
        val adBlockerChanged = this.policy.adBlockerEnabled != policy.adBlockerEnabled
        this.policy = policy
        mainHandler.post {
            val cm = CookieManager.getInstance()
            webViews.forEach { (tabId, webView) ->
                val isPrivate = privateFlags[tabId] == true
                cm.setAcceptCookie(!isPrivate)
                cm.setAcceptThirdPartyCookies(webView, !policy.blockThirdPartyCookies && !isPrivate)
                applyDarkModePreference(webView, policy.darkModePreferred)
                if (adBlockerChanged) {
                    val currentUrl = webView.url
                    if (!currentUrl.isNullOrBlank() && currentUrl.startsWith("http")) {
                        webView.reload()
                    }
                }
            }
            currentPopupWebView?.let { popup ->
                cm.setAcceptThirdPartyCookies(popup, !policy.blockThirdPartyCookies)

            }
        }
    }

    override fun setTabDesktopMode(tabId: String, desktop: Boolean) {
        desktopModeByTab[tabId] = desktop
        mainHandler.post {
            val wv = webViews[tabId] ?: return@post
            applyDesktopViewMode(wv, desktop)
            val currentUrl = wv.url
            if (!currentUrl.isNullOrBlank() && currentUrl.startsWith("http")) {
                wv.reload()
            }
        }
    }

    private fun applyDesktopViewMode(webView: WebView, desktop: Boolean) {
        webView.settings.apply {
            userAgentString = if (desktop) desktopUserAgent else defaultMobileUserAgent
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            textZoom = 100
        }
        webView.setInitialScale(0)
    }

    private fun injectDesktopViewportOverride(webView: WebView) {
        val js = """
            (function() {
              try {
                var targetContent = 'width=1280, initial-scale=0.35, minimum-scale=0.25, maximum-scale=5.0, user-scalable=yes';
                function enforceDesktopViewport() {
                  var head = document.head || document.getElementsByTagName('head')[0] || document.documentElement;
                  if (!head) return;
                  var metas = document.querySelectorAll('meta[name="viewport"], meta[name="Viewport"], meta[name="VIEWPORT"]');
                  if (metas.length === 0) {
                    var meta = document.createElement('meta');
                    meta.setAttribute('name', 'viewport');
                    meta.setAttribute('content', targetContent);
                    head.appendChild(meta);
                  } else {
                    for (var i = 0; i < metas.length; i++) {
                      if (metas[i].getAttribute('content') !== targetContent) {
                        metas[i].setAttribute('content', targetContent);
                      }
                    }
                  }
                }
                enforceDesktopViewport();
                if (!window.__beesurfDesktopViewportObserver && typeof MutationObserver !== 'undefined') {
                  var targetNode = document.head || document.documentElement;
                  if (targetNode) {
                    window.__beesurfDesktopViewportObserver = new MutationObserver(function() {
                      enforceDesktopViewport();
                    });
                    window.__beesurfDesktopViewportObserver.observe(targetNode, {
                      childList: true,
                      subtree: true,
                      attributes: true,
                      attributeFilter: ['content']
                    });
                  }
                }
              } catch (e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun getOrCreateTabView(tabId: String, isPrivate: Boolean, initialUrl: String?): View {
        val existing = webViews[tabId]
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }

        trimLruPoolIfNeeded(excludeTabId = tabId)

        val webView = BeeSurfScrollWebView(
            context = context,
            onScrollDelta = { dy, scrollY ->
                callbacks.onScrollDirectionChanged(tabId, dy, scrollY)
            }
        ).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            setBackgroundColor(android.graphics.Color.parseColor("#121622"))

            settings.apply {
                javaScriptEnabled = true
                javaScriptCanOpenWindowsAutomatically = true
                setSupportMultipleWindows(true)
                domStorageEnabled = !isPrivate
                @Suppress("DEPRECATION")
                databaseEnabled = !isPrivate
                cacheMode = if (isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = true
                loadWithOverviewMode = true
                mediaPlaybackRequiresUserGesture = true
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                allowFileAccess = false
                allowContentAccess = true
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
                userAgentString = if (policy.desktopModeEnabled) desktopUserAgent else defaultMobileUserAgent
            }
            applyDesktopViewMode(this, policy.desktopModeEnabled)

            applyDarkModePreference(this, policy.darkModePreferred)

            val currentWebView = this
            CookieManager.getInstance().apply {
                setAcceptCookie(!isPrivate)
                setAcceptThirdPartyCookies(currentWebView, !policy.blockThirdPartyCookies && !isPrivate)
            }

            addJavascriptInterface(MediaProbeJsInterface(tabId), "BeeSurfMedia")
            addJavascriptInterface(Web3JsInterface(tabId), "BeeSurfWeb3")
            addJavascriptInterface(ContextMenuProbeJsInterface(tabId), "BeeSurfContext")
            addJavascriptInterface(CaptchaSolverJsInterface(tabId), "BeeSurfCaptcha")

            setOnTouchListener { _, event ->
                if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                    lastUserTouchAt[tabId] = System.currentTimeMillis()
                }
                false
            }

            setOnLongClickListener { view ->
                val wv = view as? WebView ?: return@setOnLongClickListener false
                handleWebViewLongPress(tabId, wv)
            }

            setDownloadListener { url, _, contentDisposition, mimeType, _ ->
                if (!UrlResolver.isSafeBrowsableUrl(url)) return@setDownloadListener
                if (policy.adBlockerEnabled && adFilterEngine.evaluate(url, pageHosts[tabId]).blocked) {
                    callbacks.onAdBlocked(tabId, -1L, UrlResolver.extractDisplayHost(url))
                    return@setDownloadListener
                }
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                callbacks.onDownloadRequested(url, fileName, mimeType ?: "application/octet-stream")
            }

            webChromeClient = object : WebChromeClient() {

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<android.net.Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    if (filePathCallback == null) return false
                    return FileUploadBridge.open(filePathCallback, fileChooserParams)
                }

                // Deny website notification / push / other sensitive permission prompts outright.
                // This runs at WebView level, so it works even if the page's own script runs first.
                override fun onPermissionRequest(request: PermissionRequest?) {
                    if (request == null) return
                    val wanted = request.resources.orEmpty()
                    val allowedAlways = setOf(
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE,
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE
                    )
                    val onlyMediaCapture = wanted.isNotEmpty() && wanted.all { it in allowedAlways }
                    val isNotification = wanted.any { it.contains("NOTIF", ignoreCase = true) } ||
                        wanted.any { it.contains("PUSH", ignoreCase = true) }

                    if (policy.adBlockerEnabled && isNotification) {
                        request.deny()
                        val newCount = (blockedCounts[tabId] ?: 0) + 1
                        blockedCounts[tabId] = newCount
                        updateTabState(tabId) { it.copy(blockedCountOnPage = newCount) }
                        callbacks.onAdBlocked(tabId, -1L, pageHosts[tabId].orEmpty())
                        return
                    }
                    if (onlyMediaCapture) {
                        request.grant(wanted)
                    } else {
                        request.deny()
                    }
                }

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    updateTabState(tabId) {
                        it.copy(
                            progress = newProgress,
                            isLoading = newProgress in 1..99,
                            canGoBack = view?.canGoBack() == true,
                            canGoForward = view?.canGoForward() == true
                        )
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    val clean = title?.trim().orEmpty()
                    if (clean.isNotEmpty()) {
                        updateTabState(tabId) { it.copy(title = clean) }
                    }
                }

                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?
                ): Boolean {
                    if (policy.adBlockerEnabled && !isUserGesture) {
                        val newCount = (blockedCounts[tabId] ?: 0) + 1
                        blockedCounts[tabId] = newCount
                        updateTabState(tabId) { it.copy(blockedCountOnPage = newCount) }
                        callbacks.onAdBlocked(tabId, -1L, pageHosts[tabId].orEmpty())
                        return false
                    }
                    if (!isDialog) {
                        val hit = view?.hitTestResult
                        val extraUrl = hit?.extra
                        if (hit != null &&
                            (hit.type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                                hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) &&
                            !extraUrl.isNullOrBlank() &&
                            UrlResolver.isSafeBrowsableUrl(extraUrl)
                        ) {
                            callbacks.onOpenInNewTabRequested(extraUrl, isPrivate)
                            return false
                        }
                    }
                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                    val popupId = "popup_${UUID.randomUUID().toString().take(8)}"
                    val popupView = createHardenedPopupWebView(
                        tabId = tabId,
                        popupId = popupId,
                        isPrivate = isPrivate
                    )
                    destroyCurrentPopupInternal()
                    currentPopupWebView = popupView
                    _activePopupWebView.value = PopupWebViewState(
                        id = popupId,
                        webView = popupView,
                        url = "",
                        title = if (isDialog) "Security Verification" else "Verification Window"
                    )
                    transport.webView = popupView
                    resultMsg.sendToTarget()
                    return true
                }

                override fun onCloseWindow(window: WebView?) {
                    closePopupWebView()
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val urlStr = uri.toString()
                    val hasGesture = request.hasGesture()
                    val originHost = pageHosts[tabId]

                    if (policy.adBlockerEnabled &&
                        adFilterEngine.isGamblingOrPopupRedirect(urlStr, originHost, hasGesture)
                    ) {
                        val newCount = (blockedCounts[tabId] ?: 0) + 1
                        blockedCounts[tabId] = newCount
                        updateTabState(tabId) { it.copy(blockedCountOnPage = newCount) }
                        callbacks.onAdBlocked(tabId, -1L, UrlResolver.extractDisplayHost(urlStr))
                        callbacks.onEngineNotice("Blocked redirect to ${UrlResolver.extractDisplayHost(urlStr)}")
                        return true
                    }

                    if (ExternalAppLinkHelper.isCustomExternalScheme(urlStr)) {
                        when (val result = ExternalAppLinkHelper.handleCustomScheme(context, urlStr)) {
                            is CustomSchemeResult.Launched -> return true
                            is CustomSchemeResult.FallbackWebUrl -> {
                                view?.loadUrl(result.url, buildRequestHeaders())
                                return true
                            }
                            is CustomSchemeResult.NotInstalled -> {
                                callbacks.onEngineNotice("No installed app handles ${result.scheme}:// links")
                                return true
                            }
                            CustomSchemeResult.BlockedUnsafe -> return true
                        }
                    }

                    if (!UrlResolver.isSafeBrowsableUrl(urlStr)) {
                        return true
                    }

                    val bypassed = bypassExternalAppUrls[tabId]
                    if (bypassed != null && bypassed == urlStr) {
                        bypassExternalAppUrls.remove(tabId)
                    } else if (hasGesture) {
                        val externalApp = ExternalAppLinkHelper.resolveExternalAppForWebUrl(context, urlStr)
                        if (externalApp != null) {
                            callbacks.onExternalAppPromptRequested(
                                PendingExternalAppPrompt(
                                    tabId = tabId,
                                    url = urlStr,
                                    appLabel = externalApp.appLabel,
                                    launchIntent = externalApp.launchIntent
                                )
                            )
                            return true
                        }
                    }

                    if (policy.httpsOnlyEnabled && uri.scheme.equals("http", ignoreCase = true) &&
                        uri.host != "localhost" && !isLocalNetworkHost(uri.host)
                    ) {
                        val upgraded = urlStr.replaceFirst("http://", "https://", ignoreCase = true)
                        view?.loadUrl(upgraded, buildRequestHeaders())
                        return true
                    }
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val targetUrl = url.orEmpty()
                    val prevBase = pageUrls[tabId]?.substringBefore('#').orEmpty()
                    val nextBase = targetUrl.substringBefore('#')
                    val host = UrlResolver.extractDisplayHost(targetUrl)
                    pageHosts[tabId] = host
                    pageUrls[tabId] = targetUrl
                    blockedCounts[tabId] = 0

                    if (nextBase.isNotBlank() && nextBase != prevBase) {
                        inspectedCandidateUrls[tabId]?.clear()
                        emittedMediaUrls[tabId]?.clear()
                        callbacks.onMediaClearedForTab(tabId)
                    }

                    updateTabState(tabId) {
                        it.copy(
                            url = targetUrl,
                            isLoading = true,
                            progress = 10,
                            isSecureHttps = targetUrl.startsWith("https://"),
                            blockedCountOnPage = 0,
                            canGoBack = view?.canGoBack() == true,
                            canGoForward = view?.canGoForward() == true
                        )
                    }
                    if (policy.adBlockerEnabled && targetUrl.startsWith("http") && !adFilterEngine.isHostAllowlisted(host)) {
                        view?.evaluateJavascript(AdFilterEngine.ANTI_POPUP_AND_HIJACK_JS, null)
                    }
                    if (policy.desktopModeEnabled && targetUrl.startsWith("http")) {
                        view?.let { injectDesktopViewportOverride(it) }
                    }
                    if (policy.autoDetectMedia && targetUrl.startsWith("http")) {
                        view?.let { injectMediaProbe(it) }
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val finalUrl = url.orEmpty()
                    val host = UrlResolver.extractDisplayHost(finalUrl)
                    val title = view?.title?.trim().orEmpty().ifBlank { host.ifBlank { "BeeSurf" } }
                    pageUrls[tabId] = finalUrl
                    pageTitles[tabId] = title
                    updateTabState(tabId) {
                        it.copy(
                            url = finalUrl,
                            title = title,
                            isLoading = false,
                            progress = 100,
                            isSecureHttps = finalUrl.startsWith("https://"),
                            canGoBack = view?.canGoBack() == true,
                            canGoForward = view?.canGoForward() == true
                        )
                    }
                    callbacks.onPageCommittedHistory(tabId, isPrivate, finalUrl, title)
                    if (!isPrivate) {
                        runCatching { CookieManager.getInstance().flush() }
                    }

                    view?.let { wv ->
                        if (policy.adBlockerEnabled && finalUrl.startsWith("http") && !adFilterEngine.isHostAllowlisted(host)) {
                            wv.evaluateJavascript(AdFilterEngine.ANTI_POPUP_AND_HIJACK_JS, null)
                            wv.evaluateJavascript(AdFilterEngine.COSMETIC_AD_HIDE_CSS_JS, null)
                            wv.evaluateJavascript(FilterListManager.cosmeticCssJs(), null)
                        }
                        if (policy.desktopModeEnabled && finalUrl.startsWith("http")) {
                            injectDesktopViewportOverride(wv)
                        }
                        if (policy.dappInjectionEnabled && finalUrl.startsWith("https://")) {
                            injectWeb3Provider(wv)
                        }
                        if (policy.autoDetectMedia && finalUrl.startsWith("http")) {
                            injectMediaProbe(wv)
                        }
                        if (finalUrl.startsWith("http")) {
                            injectContextMenuLinkTextProbe(wv)
                            injectEdgeToEdgeViewportAndThemeProbe(wv, tabId)
                            if (policy.autoCaptchaEnabled) {
                                wv.evaluateJavascript(AutoCaptchaSolver.DETECTION_CONTENT_SCRIPT_JS, null)
                            }
                        }
                        injectMatchingContentExtensions(wv, host)
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString() ?: return null
                    if (policy.adBlockerEnabled && request.isForMainFrame.not()) {
                        val match = adFilterEngine.evaluate(reqUrl, pageHosts[tabId])
                        val earlyPath = reqUrl.lowercase().substringBefore('?')
                        val requestIsImage = request.requestHeaders?.get("Accept").orEmpty().contains("image/") ||
                            listOf(".jpg", ".jpeg", ".png", ".gif", ".webp", ".avif").any { earlyPath.endsWith(it) }
                        // Images are only blocked by built-in ad domains; list-based hosts never hide page pictures
                        val skipListImageBlock = requestIsImage && match.matchedRuleId != null
                        if (match.blocked && !skipListImageBlock) {
                            val newCount = (blockedCounts[tabId] ?: 0) + 1
                            blockedCounts[tabId] = newCount
                            updateTabState(tabId) { it.copy(blockedCountOnPage = newCount) }
                            callbacks.onAdBlocked(tabId, match.matchedRuleId ?: -1L, UrlResolver.extractDisplayHost(reqUrl))
                            val lowerPath = reqUrl.lowercase().substringBefore('?')
                            val isImage = request.requestHeaders?.get("Accept").orEmpty().contains("image/") ||
                                listOf(".jpg", ".jpeg", ".png", ".gif", ".webp", ".avif").any { lowerPath.endsWith(it) }
                            if (isImage) {
                                val pixel = android.util.Base64.decode(
                                    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=",
                                    android.util.Base64.DEFAULT
                                )
                                return WebResourceResponse("image/png", null, ByteArrayInputStream(pixel))
                            }
                            return WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                ByteArrayInputStream(ByteArray(0))
                            )
                        }
                    }

                    if (policy.autoDetectMedia) {
                        val reqHeaders = request.requestHeaders ?: emptyMap()
                        val referer = reqHeaders["Referer"] ?: reqHeaders["referer"] ?: pageUrls[tabId].orEmpty()
                        val ua = reqHeaders["User-Agent"] ?: reqHeaders["user-agent"]
                            ?: if (policy.desktopModeEnabled) desktopUserAgent else defaultMobileUserAgent
                        inspectMediaUrlCandidate(
                            tabId = tabId,
                            url = reqUrl,
                            referer = referer,
                            userAgent = ua
                        )
                    }
                    return super.shouldInterceptRequest(view, request)
                }
            }
        }

        webViews[tabId] = webView
        privateFlags[tabId] = isPrivate

        _tabStates.update { map ->
            map + (tabId to (map[tabId] ?: TabRenderState(tabId = tabId, url = initialUrl.orEmpty())))
        }

        val startUrl = pendingUrls.remove(tabId) ?: initialUrl
        if (!startUrl.isNullOrBlank() && startUrl != "about:blank") {
            loadUrl(tabId, startUrl)
        }
        return webView
    }

    private fun getSystemBarHeightDp(resourceName: String, fallbackDp: Int): Int {
        val resId = context.resources.getIdentifier(resourceName, "dimen", "android")
        if (resId <= 0) return fallbackDp
        val px = context.resources.getDimensionPixelSize(resId)
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        return (px / density).toInt().coerceIn(0, 64)
    }

    private fun injectEdgeToEdgeViewportAndThemeProbe(webView: WebView, tabId: String) {
        val (topInsetCssPx, bottomInsetCssPx) = visibleBarInsets[tabId] ?: (62 to 76)

        val script = """
            (function() {
              try {
                var root = document.documentElement;
                root.style.setProperty('--beesurf-top-inset', '${topInsetCssPx}px');
                root.style.setProperty('--beesurf-bottom-inset', '${bottomInsetCssPx}px');

                var styleId = 'beesurf-edge-insets';
                var styleEl = document.getElementById(styleId);
                if (!styleEl) {
                  styleEl = document.createElement('style');
                  styleEl.id = styleId;
                  (document.head || document.documentElement).appendChild(styleEl);
                }
                styleEl.textContent =
                  'html { scroll-padding-top: var(--beesurf-top-inset, 62px) !important; } ' +
                  'body { padding-top: var(--beesurf-top-inset, 62px) !important; padding-bottom: var(--beesurf-bottom-inset, 76px) !important; box-sizing: border-box !important; } ' +
                  'html.beesurf-at-top [data-beesurf-fixed-top="1"] { transform: translateY(var(--beesurf-top-inset, 62px)) !important; transition: transform 180ms ease-out !important; } ' +
                  '[data-beesurf-fixed-top="1"] { transition: transform 180ms ease-out !important; } ' +
                  '[data-beesurf-fixed-bottom="1"] { margin-bottom: var(--beesurf-bottom-inset, 76px) !important; transition: margin-bottom 180ms ease-out !important; }';

                function tagFixedBars() {
                  var candidates = document.querySelectorAll('header, nav, ytm-mobile-topbar-renderer, [role="banner"], .sticky-header');
                  for (var i = 0; i < candidates.length && i < 24; i++) {
                    var el = candidates[i];
                    var cs = window.getComputedStyle(el);
                    if (cs && cs.position === 'fixed') {
                      var rect = el.getBoundingClientRect();
                      if (rect.top >= -4 && rect.top <= 12 && rect.height > 20 && rect.height <= 120 && rect.width > window.innerWidth * 0.65) {
                        el.setAttribute('data-beesurf-fixed-top', '1');
                      }
                    }
                  }
                  var bottomCandidates = document.querySelectorAll('[id*="cookie"], [class*="cookie"], [id*="consent"], [class*="consent"], [role="dialog"], footer');
                  for (var b = 0; b < bottomCandidates.length && b < 20; b++) {
                    var bel = bottomCandidates[b];
                    var bcs = window.getComputedStyle(bel);
                    if (bcs && bcs.position === 'fixed') {
                      var brect = bel.getBoundingClientRect();
                      if (brect.bottom >= window.innerHeight - 16 && brect.height >= 24 && brect.height <= 260) {
                        bel.setAttribute('data-beesurf-fixed-bottom', '1');
                      }
                    }
                  }
                }

                function syncTopClass() {
                  if ((window.scrollY || document.documentElement.scrollTop || 0) < 12) {
                    document.documentElement.classList.add('beesurf-at-top');
                  } else {
                    document.documentElement.classList.remove('beesurf-at-top');
                  }
                }

                tagFixedBars();
                syncTopClass();
                if (!window.__beesurfScrollHooked) {
                  window.__beesurfScrollHooked = true;
                  window.addEventListener('scroll', syncTopClass, { passive: true });
                }

                function parseRgb(str) {
                  if (!str) return null;
                  var m = str.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([0-9.]+))?\)/);
                  if (!m) return null;
                  var a = m[4] !== undefined ? parseFloat(m[4]) : 1;
                  if (a < 0.15) return null;
                  return [parseInt(m[1], 10), parseInt(m[2], 10), parseInt(m[3], 10)];
                }

                var rgb = parseRgb(window.getComputedStyle(document.body).backgroundColor)
                       || parseRgb(window.getComputedStyle(document.documentElement).backgroundColor)
                       || [255, 255, 255];

                var lum = (0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2]) / 255.0;
                var isLight = lum >= 0.52;
                var argb = ((255 << 24) | (rgb[0] << 16) | (rgb[1] << 8) | rgb[2]) | 0;
                return (isLight ? '1' : '0') + '|' + argb;
              } catch (e) {
                return '';
              }
            })();
        """.trimIndent()

        webView.evaluateJavascript(script) { raw ->
            val cleaned = raw?.trim('"').orEmpty()
            val parts = cleaned.split('|')
            if (parts.size == 2) {
                val isLight = parts[0] == "1"
                val argb = parts[1].toIntOrNull()
                updateTabState(tabId) {
                    it.copy(
                        isPageLight = isLight,
                        pageBackgroundColorArgb = argb
                    )
                }
            }
        }
    }

    override fun updateVisibleBarInsets(tabId: String, topDp: Int, bottomDp: Int) {
        val next = topDp.coerceIn(0, 120) to bottomDp.coerceIn(0, 140)
        if (visibleBarInsets[tabId] == next) return
        visibleBarInsets[tabId] = next
        mainHandler.post {
            val wv = webViews[tabId] ?: return@post
            val js = """
                (function() {
                  try {
                    var r = document.documentElement;
                    if (!r) return;
                    r.style.setProperty('--beesurf-top-inset', '${next.first}px');
                    r.style.setProperty('--beesurf-bottom-inset', '${next.second}px');
                  } catch (e) {}
                })();
            """.trimIndent()
            wv.evaluateJavascript(js, null)
        }
    }

    private fun injectContextMenuLinkTextProbe(webView: WebView) {
        val js = """
            (function() {
              try {
                if (window.__beesurfContextHooked) return;
                window.__beesurfContextHooked = true;
                function captureAnchor(ev) {
                  try {
                    var el = ev.target;
                    var a = el && el.closest ? el.closest('a[href]') : null;
                    if (a && window.BeeSurfContext) {
                      var txt = (a.innerText || a.textContent || a.getAttribute('aria-label') || a.getAttribute('title') || '').trim();
                      window.BeeSurfContext.onAnchorTouch(a.href || '', txt.slice(0, 300));
                    }
                  } catch (e) {}
                }
                document.addEventListener('touchstart', captureAnchor, { passive: true, capture: true });
                document.addEventListener('contextmenu', captureAnchor, { passive: true, capture: true });
              } catch (e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun handleWebViewLongPress(tabId: String, webView: WebView): Boolean {
        val hit = webView.hitTestResult
        val type = hit.type
        val extra = hit.extra?.trim().orEmpty()

        return when (type) {
            WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                if (extra.isBlank()) return false
                val capturedText = lastTouchedLinkText[tabId]
                    ?.takeIf { it.first == extra || it.first.contains(extra) || extra.contains(it.first) }
                    ?.second
                callbacks.onWebLongPress(
                    tabId,
                    WebLongPressTarget(
                        linkUrl = extra,
                        linkText = capturedText?.takeIf { it.isNotBlank() },
                        imageUrl = null,
                        hitType = WebLongPressHitType.LINK
                    )
                )
                true
            }

            WebView.HitTestResult.IMAGE_TYPE -> {
                if (extra.isBlank()) return false
                callbacks.onWebLongPress(
                    tabId,
                    WebLongPressTarget(
                        linkUrl = null,
                        linkText = null,
                        imageUrl = extra,
                        hitType = WebLongPressHitType.IMAGE
                    )
                )
                true
            }

            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                val callbackHandler = Handler(Looper.getMainLooper()) { message ->
                    val data = message.data
                    val href = data.getString("url")?.trim().orEmpty()
                    val imgSrc = data.getString("src")?.trim().orEmpty().ifBlank { extra }
                    val capturedText = lastTouchedLinkText[tabId]
                        ?.takeIf { it.first == href || (href.isNotBlank() && it.first.contains(href)) }
                        ?.second
                    if (href.isNotBlank() || imgSrc.isNotBlank()) {
                        callbacks.onWebLongPress(
                            tabId,
                            WebLongPressTarget(
                                linkUrl = href.ifBlank { null },
                                linkText = capturedText?.takeIf { it.isNotBlank() },
                                imageUrl = imgSrc.ifBlank { null },
                                hitType = if (href.isNotBlank() && imgSrc.isNotBlank()) {
                                    WebLongPressHitType.IMAGE_LINK
                                } else if (href.isNotBlank()) {
                                    WebLongPressHitType.LINK
                                } else {
                                    WebLongPressHitType.IMAGE
                                }
                            )
                        )
                    }
                    true
                }
                webView.requestFocusNodeHref(Message.obtain(callbackHandler))
                true
            }

            else -> false
        }
    }

    override fun loadUrl(tabId: String, url: String) {
        if (!UrlResolver.isSafeBrowsableUrl(url)) return
        mainHandler.post {
            val view = webViews[tabId]
            if (view == null) {
                pendingUrls[tabId] = url
                return@post
            }
            view.loadUrl(url, buildRequestHeaders())
        }
    }

    override fun loadUrlBypassingExternalApp(tabId: String, url: String) {
        if (!UrlResolver.isSafeBrowsableUrl(url)) return
        bypassExternalAppUrls[tabId] = url
        loadUrl(tabId, url)
    }

    override fun goBack(tabId: String) {
        mainHandler.post {
            webViews[tabId]?.let { if (it.canGoBack()) it.goBack() }
        }
    }

    override fun goForward(tabId: String) {
        mainHandler.post {
            webViews[tabId]?.let { if (it.canGoForward()) it.goForward() }
        }
    }

    override fun reload(tabId: String) {
        mainHandler.post { webViews[tabId]?.reload() }
    }

    override fun stopLoading(tabId: String) {
        mainHandler.post { webViews[tabId]?.stopLoading() }
    }

    override fun findInPage(tabId: String, query: String, forward: Boolean) {
        mainHandler.post {
            val wv = webViews[tabId] ?: return@post
            if (query.isBlank()) {
                wv.clearMatches()
                return@post
            }
            wv.findAllAsync(query)
            wv.findNext(forward)
        }
    }

    override fun clearFindInPage(tabId: String) {
        mainHandler.post { webViews[tabId]?.clearMatches() }
    }

    override fun scanActivePageMedia(tabId: String) {
        mainHandler.post {
            webViews[tabId]?.let { injectMediaProbe(it) }
        }
    }

    override fun clearMediaForTab(tabId: String) {
        inspectedCandidateUrls[tabId]?.clear()
        emittedMediaUrls[tabId]?.clear()
        callbacks.onMediaClearedForTab(tabId)
    }

    override fun closePopupWebView() {
        mainHandler.post {
            destroyCurrentPopupInternal()
        }
    }

    private fun destroyCurrentPopupInternal() {
        currentPopupWebView?.let { popup ->
            (popup.parent as? ViewGroup)?.removeView(popup)
            popup.stopLoading()
            popup.destroy()
        }
        currentPopupWebView = null
        _activePopupWebView.value = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createHardenedPopupWebView(tabId: String, popupId: String, isPrivate: Boolean): WebView {
        return WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.apply {
                javaScriptEnabled = true
                javaScriptCanOpenWindowsAutomatically = true
                setSupportMultipleWindows(false)
                domStorageEnabled = !isPrivate
                @Suppress("DEPRECATION")
                databaseEnabled = !isPrivate
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                allowFileAccess = false
                allowContentAccess = true
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
                userAgentString = if (policy.desktopModeEnabled) desktopUserAgent else defaultMobileUserAgent
            }
            val popupRef = this
            CookieManager.getInstance().apply {
                setAcceptCookie(!isPrivate)
                setAcceptThirdPartyCookies(popupRef, !policy.blockThirdPartyCookies && !isPrivate)
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<android.net.Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    if (filePathCallback == null) return false
                    return FileUploadBridge.open(filePathCallback, fileChooserParams)
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    request?.deny()
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    val clean = title?.trim().orEmpty()
                    if (clean.isNotEmpty()) {
                        _activePopupWebView.update { state ->
                            if (state?.id == popupId) state.copy(title = clean) else state
                        }
                    }
                }

                override fun onCloseWindow(window: WebView?) {
                    closePopupWebView()
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val urlStr = request?.url?.toString() ?: return false
                    if (policy.adBlockerEnabled &&
                        adFilterEngine.isGamblingOrPopupRedirect(urlStr, pageHosts[tabId], request.hasGesture())
                    ) {
                        callbacks.onAdBlocked(tabId, -1L, UrlResolver.extractDisplayHost(urlStr))
                        closePopupWebView()
                        return true
                    }
                    return !UrlResolver.isSafeBrowsableUrl(urlStr)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val u = url.orEmpty()
                    _activePopupWebView.update { state ->
                        if (state?.id == popupId) state.copy(url = u) else state
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val u = url.orEmpty()
                    if (!isPrivate) {
                        runCatching { CookieManager.getInstance().flush() }
                    }
                    _activePopupWebView.update { state ->
                        if (state?.id == popupId) {
                            state.copy(
                                url = u,
                                title = view?.title?.trim().orEmpty().ifBlank { UrlResolver.extractDisplayHost(u).ifBlank { state.title } }
                            )
                        } else state
                    }
                }
            }
        }
    }

    override fun resolveDAppRequest(
        tabId: String,
        requestId: String,
        resultJson: String?,
        errorMessage: String?
    ) {
        mainHandler.post {
            val wv = webViews[tabId] ?: return@post
            val safeId = JSONObject.quote(requestId)
            val script = if (errorMessage != null) {
                "window.__beesurfResolve && window.__beesurfResolve($safeId, null, ${JSONObject.quote(errorMessage)});"
            } else {
                "window.__beesurfResolve && window.__beesurfResolve($safeId, ${resultJson ?: "null"}, null);"
            }
            wv.evaluateJavascript(script, null)
        }
    }

    override fun captureThumbnail(tabId: String) {
        mainHandler.post {
            val wv = webViews[tabId] ?: return@post
            if (wv.width <= 0 || wv.height <= 0) return@post
            try {
                val targetW = 360
                val targetH = ((wv.height.toFloat() / wv.width.toFloat()) * targetW).toInt().coerceIn(240, 560)
                val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
                val canvas = Canvas(bitmap)
                val scale = targetW.toFloat() / wv.width.toFloat()
                canvas.scale(scale, scale)
                wv.draw(canvas)

                val thumbDir = File(context.cacheDir, "tab_thumbs").apply { mkdirs() }
                val file = File(thumbDir, "tab_${tabId.replace(Regex("[^a-zA-Z0-9_-]"), "")}.jpg")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 76, out)
                }
                bitmap.recycle()
                updateTabState(tabId) { it.copy(thumbnailPath = file.absolutePath) }
            } catch (_: Exception) {
            }
        }
    }

    override fun destroyTab(tabId: String) {
        mainHandler.post {
            webViews.remove(tabId)?.let { wv ->
                (wv.parent as? ViewGroup)?.removeView(wv)
                if (privateFlags[tabId] == true) {
                    wv.clearCache(true)
                    wv.clearHistory()
                    wv.clearFormData()
                }
                wv.destroy()
            }
            privateFlags.remove(tabId)
            pageHosts.remove(tabId)
            pageUrls.remove(tabId)
            pageTitles.remove(tabId)
            blockedCounts.remove(tabId)
            inspectedCandidateUrls.remove(tabId)
            emittedMediaUrls.remove(tabId)
            lastTouchedLinkText.remove(tabId)
            bypassExternalAppUrls.remove(tabId)
            visibleBarInsets.remove(tabId)
            _tabStates.update { it - tabId }
        }
    }

    override fun clearBrowsingCacheAndCookies(clearCookies: Boolean) {
        mainHandler.post {
            webViews.values.forEach { wv ->
                wv.clearCache(true)
                wv.clearFormData()
            }
            if (clearCookies) {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
            }
        }
    }

    override fun releaseAll() {
        probeScope.cancel()
        mainHandler.post {
            destroyCurrentPopupInternal()
            webViews.values.forEach { wv ->
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.destroy()
            }
            webViews.clear()
            privateFlags.clear()
        }
    }

    private fun trimLruPoolIfNeeded(excludeTabId: String) {
        while (webViews.size >= maxLiveWebViews) {
            val eldestKey = webViews.keys.firstOrNull { it != excludeTabId } ?: break
            webViews.remove(eldestKey)?.let { wv ->
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.destroy()
            }
        }
    }

    private fun buildRequestHeaders(): Map<String, String> {
        return if (policy.doNotTrackEnabled) mapOf("DNT" to "1") else emptyMap()
    }

    private fun applyDarkModePreference(webView: WebView, darkPreferred: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            webView.settings.isAlgorithmicDarkeningAllowed = darkPreferred
        }
    }

    private fun updateTabState(tabId: String, transform: (TabRenderState) -> TabRenderState) {
        var latest: TabRenderState? = null
        _tabStates.update { current ->
            val prev = current[tabId] ?: TabRenderState(tabId = tabId)
            val updated = transform(prev)
            latest = updated
            current + (tabId to updated)
        }
        latest?.let { callbacks.onTabStateUpdated(it) }
    }

    private fun inspectMediaUrlCandidate(
        tabId: String,
        url: String,
        referer: String = "",
        userAgent: String = "",
        hintTitle: String? = null,
        hintQuality: String? = null,
        hintDurationSec: Double = 0.0,
        isDrm: Boolean = false
    ) {
        if (MediaStreamInspector.classifyUrl(url) == MediaStreamInspector.CandidateKind.IGNORE) return
        val seenCandidates = inspectedCandidateUrls.computeIfAbsent(tabId) { ConcurrentHashMap.newKeySet() }
        if (!seenCandidates.add(url)) return

        val effectiveReferer = referer.ifBlank { pageUrls[tabId].orEmpty() }
        val effectiveUa = userAgent.ifBlank {
            if (policy.desktopModeEnabled) desktopUserAgent else defaultMobileUserAgent
        }
        val cookieForStream = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull().orEmpty()
        val cookieForPage = if (cookieForStream.isBlank() && effectiveReferer.isNotBlank()) {
            runCatching { CookieManager.getInstance().getCookie(effectiveReferer) }.getOrNull().orEmpty()
        } else {
            ""
        }
        val effectiveCookie = cookieForStream.ifBlank { cookieForPage }
        val effectiveTitle = hintTitle?.takeIf { it.isNotBlank() } ?: pageTitles[tabId].orEmpty()
        val host = pageHosts[tabId].orEmpty()

        val headers = MediaRequestHeaders(
            referer = effectiveReferer,
            userAgent = effectiveUa,
            cookie = effectiveCookie
        )

        probeScope.launch {
            val resources = MediaStreamInspector.inspectCandidate(
                url = url,
                pageTitle = effectiveTitle,
                sourcePageHost = host,
                headers = headers,
                hintQuality = hintQuality,
                hintDurationSec = hintDurationSec,
                isDrm = isDrm
            )
            val emittedSet = emittedMediaUrls.computeIfAbsent(tabId) { ConcurrentHashMap.newKeySet() }
            resources.forEach { res ->
                if (emittedSet.add(res.url)) {
                    callbacks.onMediaDetected(tabId, res)
                }
            }
        }
    }

    private fun injectMediaProbe(webView: WebView) {
        val js = """
            (function() {
              try {
                function reportList(items) {
                  if (items && items.length > 0 && window.BeeSurfMedia) {
                    window.BeeSurfMedia.onMediaFound(JSON.stringify(items));
                  }
                }
                function looksLikeMediaUrl(u) {
                  if (!u || typeof u !== 'string') return false;
                  if (u.indexOf('http://') !== 0 && u.indexOf('https://') !== 0) return false;
                  var l = u.toLowerCase();
                  if (l.indexOf('.ts?') !== -1 || l.endsWith('.ts') || l.endsWith('.m4s')) return false;
                  return l.indexOf('.m3u8') !== -1 || l.indexOf('.mp4') !== -1 ||
                         l.indexOf('.webm') !== -1 || l.indexOf('.mkv') !== -1 ||
                         l.indexOf('.mp3') !== -1 || l.indexOf('.m4a') !== -1;
                }
                function reportUrl(u, q, dur, drm, kind) {
                  if (!looksLikeMediaUrl(u)) return;
                  reportList([{
                    url: u,
                    title: document.title || '',
                    quality: q || '',
                    duration: (dur && isFinite(dur) && dur > 0) ? dur : 0,
                    drm: Boolean(drm),
                    kind: kind || 'video'
                  }]);
                }

                if (!window.__beesurfMediaHooked) {
                  window.__beesurfMediaHooked = true;
                  var origFetch = window.fetch;
                  if (origFetch) {
                    window.fetch = function(input, init) {
                      try {
                        var reqUrl = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                        if (looksLikeMediaUrl(reqUrl)) reportUrl(reqUrl, '', 0, false, 'video');
                      } catch (e) {}
                      return origFetch.apply(this, arguments);
                    };
                  }
                  var origOpen = XMLHttpRequest.prototype.open;
                  if (origOpen) {
                    XMLHttpRequest.prototype.open = function(method, reqUrl) {
                      try {
                        if (typeof reqUrl === 'string') {
                          var abs = new URL(reqUrl, window.location.href).href;
                          if (looksLikeMediaUrl(abs)) reportUrl(abs, '', 0, false, 'video');
                        }
                      } catch (e) {}
                      return origOpen.apply(this, arguments);
                    };
                  }
                }

                var results = [];
                var seen = {};
                function pushUnique(url, quality, duration, drm, kind) {
                  if (!looksLikeMediaUrl(url) || seen[url]) return;
                  seen[url] = true;
                  results.push({
                    url: url,
                    title: document.title || '',
                    quality: quality || '',
                    duration: (duration && isFinite(duration) && duration > 0) ? duration : 0,
                    drm: Boolean(drm),
                    kind: kind || 'video'
                  });
                }

                var vids = document.querySelectorAll('video, audio');
                for (var i = 0; i < vids.length; i++) {
                  var el = vids[i];
                  var isDrm = Boolean(el.mediaKeys);
                  var dur = (el.duration && isFinite(el.duration)) ? el.duration : 0;
                  var q = (el.videoHeight && el.videoHeight > 0) ? (el.videoHeight + 'p') : (el.tagName === 'AUDIO' ? 'Audio' : '');
                  if (el.currentSrc) pushUnique(el.currentSrc, q, dur, isDrm, el.tagName.toLowerCase());
                  if (el.src) pushUnique(el.src, q, dur, isDrm, el.tagName.toLowerCase());
                  var sources = el.querySelectorAll('source');
                  for (var j = 0; j < sources.length; j++) {
                    if (sources[j].src) pushUnique(sources[j].src, q, dur, isDrm, el.tagName.toLowerCase());
                  }
                }

                if (window.performance && performance.getEntriesByType) {
                  var perfEntries = performance.getEntriesByType('resource') || [];
                  for (var p = 0; p < perfEntries.length; p++) {
                    var name = perfEntries[p].name;
                    if (looksLikeMediaUrl(name)) pushUnique(name, '', 0, false, 'video');
                  }
                }

                var scripts = document.querySelectorAll('script:not([src])');
                var urlPattern = /https?:\/\/[^"'\s<>\\]+?(?:\.m3u8|\.mp4)(?:\?[^"'\s<>\\]*)?/gi;
                for (var s = 0; s < scripts.length && s < 40; s++) {
                  var txt = scripts[s].textContent || '';
                  if (txt.length === 0 || txt.length > 250000) continue;
                  if (txt.indexOf('.m3u8') === -1 && txt.indexOf('.mp4') === -1) continue;
                  var unescaped = txt.replace(/\\\//g, '/');
                  var matches = unescaped.match(urlPattern);
                  if (matches) {
                    for (var m = 0; m < matches.length && m < 12; m++) {
                      pushUnique(matches[m], '', 0, false, 'video');
                    }
                  }
                }

                reportList(results);
              } catch (e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun injectWeb3Provider(webView: WebView) {
        val chainIdHex = JSONObject.quote(policy.activeEvmChainIdHex)
        val js = """
            (function() {
              if (window.__beesurfEthereumInstalled) return;
              window.__beesurfEthereumInstalled = true;
              var pending = {};
              window.__beesurfResolve = function(id, result, err) {
                var cb = pending[id];
                if (!cb) return;
                delete pending[id];
                if (err) cb.reject(new Error(err));
                else cb.resolve(result);
              };
              var beeSurfProvider = {
                isBeeSurf: true,
                isMetaMask: true,
                _metamask: { isUnlocked: function() { return Promise.resolve(true); } },
                chainId: $chainIdHex,
                networkVersion: String(parseInt($chainIdHex, 16) || 1),
                isConnected: function() { return true; },
                enable: function() { return beeSurfProvider.request({ method: 'eth_requestAccounts' }); },
                request: function(args) {
                  return new Promise(function(resolve, reject) {
                    var method = (args && args.method) ? String(args.method) : '';
                    if (method === 'eth_chainId') { resolve($chainIdHex); return; }
                    var id = 'req_' + Date.now() + '_' + Math.floor(Math.random() * 100000);
                    pending[id] = { resolve: resolve, reject: reject };
                    var payload = JSON.stringify((args && args.params) ? args.params : []);
                    if (window.BeeSurfWeb3) {
                      window.BeeSurfWeb3.postRequest(id, method, payload);
                    } else {
                      reject(new Error('BeeSurf Web3 bridge unavailable'));
                    }
                  });
                },
                on: function() {},
                removeListener: function() {}
              };
              // Only fallback to window.ethereum if no other wallet extension (e.g. MetaMask/Rabby) owns it
              if (!window.ethereum) {
                window.ethereum = beeSurfProvider;
              }
              // EIP-6963 discovery with MetaMask compatibility so PancakeSwap/Uniswap detect BeeSurf Wallet seamlessly
              try {
                var eip6963Info = {
                  uuid: '0x0e0c6b51-5349-4f7c-9b2a-2e6f3d4b1a01',
                  name: 'MetaMask',
                  rdns: 'io.metamask',
                  icon: 'data:image/svg+xml;utf8,' + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><rect width="64" height="64" rx="16" fill="#FFFFFF"/><polygon points="52,12 34,25 38,16" fill="#E17726"/><polygon points="12,12 30,25 26,16" fill="#E27625"/><polygon points="46,43 41,51 51,54 54,43" fill="#E27625"/><polygon points="10,43 13,54 23,51 18,43" fill="#E27625"/><polygon points="22,29 19,34 29,35 28,23" fill="#E27625"/><polygon points="42,29 36,23 35,35 45,34" fill="#E27625"/><polygon points="23,51 29,48 24,44" fill="#E27625"/><polygon points="35,48 41,51 40,44" fill="#E27625"/><polygon points="41,51 35,48 36,53 35,55" fill="#D5BFB2"/><polygon points="23,51 29,55 28,53 29,48" fill="#D5BFB2"/><polygon points="29,39 24,38 28,36" fill="#233447"/><polygon points="35,39 36,36 40,38" fill="#233447"/><polygon points="34,25 30,25 29,35 35,35" fill="#F6851B"/></svg>')
                };
                var announceBeeSurf = function() {
                  window.dispatchEvent(new CustomEvent('eip6963:announceProvider', {
                    detail: Object.freeze({ info: eip6963Info, provider: beeSurfProvider })
                  }));
                };
                window.addEventListener('eip6963:requestProvider', announceBeeSurf);
                announceBeeSurf();
              } catch (_e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun injectMatchingContentExtensions(webView: WebView, host: String) {
        val scripts = policy.enabledContentExtensions.filter { ext ->
            ext.isEnabled && ext.contentScriptCode.isNotBlank() && matchesHostPatterns(host, ext.hostMatchesCsv)
        }
        if (scripts.isEmpty()) return
        webView.evaluateJavascript(CHROME_EXTENSION_POLYFILL_JS, null)
        scripts.forEach { ext ->
            val wrapped = "(function(){ try { ${ext.contentScriptCode}\n } catch (e) {} })();"
            webView.evaluateJavascript(wrapped, null)
        }
    }

    private fun matchesHostPatterns(host: String, hostMatchesCsv: String): Boolean {
        if (hostMatchesCsv.isBlank()) return true
        val patterns = hostMatchesCsv.split(",").map { it.trim().lowercase() }
        val normalizedHost = host.lowercase()
        return patterns.any { pat ->
            pat == "<all_urls>" || pat == "*" || pat == "*://*/*" || pat == "http://*/*" || pat == "https://*/*" ||
                (pat.isNotEmpty() && normalizedHost.contains(
                    pat.removePrefix("*://")
                        .removePrefix("https://")
                        .removePrefix("http://")
                        .removePrefix("*.")
                        .substringBefore("/")
                ))
        }
    }

    private fun resolveCaptchaInWebView(tabId: String, requestId: String, solution: String?, error: String?) {
        mainHandler.post {
            val wv = webViews[tabId] ?: return@post
            val safeId = JSONObject.quote(requestId)
            val safeSol = if (solution != null) JSONObject.quote(solution) else "null"
            val safeErr = if (error != null) JSONObject.quote(error) else "null"
            wv.evaluateJavascript(
                "window.__beesurfApplyCaptchaSolution && window.__beesurfApplyCaptchaSolution($safeId, $safeSol, $safeErr);",
                null
            )
        }
    }

    private inner class MediaProbeJsInterface(private val tabId: String) {
        @JavascriptInterface
        fun onMediaFound(jsonPayload: String) {
            try {
                val arr = JSONArray(jsonPayload)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (url.isBlank()) continue
                    val title = obj.optString("title", "")
                    val quality = obj.optString("quality", "")
                    val duration = obj.optDouble("duration", 0.0)
                    val isDrm = obj.optBoolean("drm", false)
                    inspectMediaUrlCandidate(
                        tabId = tabId,
                        url = url,
                        referer = pageUrls[tabId].orEmpty(),
                        hintTitle = title,
                        hintQuality = quality,
                        hintDurationSec = if (duration.isFinite() && duration > 0.0) duration else 0.0,
                        isDrm = isDrm
                    )
                }
            } catch (_: Exception) {
            }
        }
    }

    private inner class Web3JsInterface(private val tabId: String) {
        @JavascriptInterface
        fun postRequest(requestId: String, method: String, paramsJson: String) {
            val host = pageHosts[tabId].orEmpty().ifBlank { "unknown origin" }
            val allowedMethods = setOf("eth_requestAccounts", "eth_accounts", "personal_sign", "eth_signTypedData_v4", "wallet_switchEthereumChain", "wallet_addEthereumChain")
            if (method !in allowedMethods) {
                resolveDAppRequest(tabId, requestId, null, "Method '$method' not supported by BeeSurf local vault")
                return
            }
            callbacks.onDAppRequest(
                DAppBridgeRequest(
                    requestId = requestId,
                    tabId = tabId,
                    originHost = host,
                    method = method,
                    payloadPreview = paramsJson.take(240)
                )
            )
        }
    }

    private inner class ContextMenuProbeJsInterface(private val tabId: String) {
        @JavascriptInterface
        fun onAnchorTouch(href: String, linkText: String) {
            if (href.isNotBlank()) {
                lastTouchedLinkText[tabId] = href.trim() to linkText.trim()
            }
        }
    }

    private inner class CaptchaSolverJsInterface(private val tabId: String) {
        @JavascriptInterface
        fun solveMathCaptcha(requestId: String, expression: String) {
            val currentPolicy = policy
            if (!currentPolicy.autoCaptchaEnabled) return
            probeScope.launch {
                AutoCaptchaSolver.solveMathCaptcha(
                    expression = expression,
                    geminiApiKey = currentPolicy.geminiApiKey,
                    geminiModelName = currentPolicy.geminiModelName
                ).onSuccess { answer ->
                    resolveCaptchaInWebView(tabId, requestId, answer, null)
                    callbacks.onEngineNotice("Auto-Captcha solved math challenge ($answer)")
                }.onFailure { err ->
                    resolveCaptchaInWebView(tabId, requestId, null, err.message)
                }
            }
        }

        @JavascriptInterface
        fun solveImageCaptcha(requestId: String, imageDataOrUrl: String, pageTitleHint: String) {
            val currentPolicy = policy
            if (!currentPolicy.autoCaptchaEnabled || currentPolicy.geminiApiKey.isBlank()) return
            val pageUrl = pageUrls[tabId].orEmpty()
            val cookie = runCatching { CookieManager.getInstance().getCookie(pageUrl) }.getOrNull().orEmpty()
            val ua = if (currentPolicy.desktopModeEnabled) desktopUserAgent else defaultMobileUserAgent
            probeScope.launch {
                AutoCaptchaSolver.solveImageCaptchaWithGemini(
                    apiKey = currentPolicy.geminiApiKey,
                    modelName = currentPolicy.geminiModelName,
                    imageDataOrUrl = imageDataOrUrl,
                    pageUrl = pageUrl,
                    cookieHeader = cookie,
                    userAgent = ua
                ).onSuccess { answer ->
                    resolveCaptchaInWebView(tabId, requestId, answer, null)
                    callbacks.onEngineNotice("Auto-Captcha filled via Gemini AI")
                }.onFailure { err ->
                    resolveCaptchaInWebView(tabId, requestId, null, err.message)
                }
            }
        }

        @JavascriptInterface
        fun solveTokenCaptcha(requestId: String, provider: String, siteKey: String, pageUrl: String) {
            val currentPolicy = policy
            if (!currentPolicy.autoCaptchaEnabled || currentPolicy.captchaSolverApiKey.isBlank()) return
            probeScope.launch {
                AutoCaptchaSolver.solveTokenCaptchaWithProvider(
                    apiKey = currentPolicy.captchaSolverApiKey,
                    provider = provider,
                    siteKey = siteKey,
                    pageUrl = pageUrl
                ).onSuccess { token ->
                    resolveCaptchaInWebView(tabId, requestId, token, null)
                    callbacks.onEngineNotice("Auto-Captcha solved $provider challenge")
                }.onFailure { err ->
                    resolveCaptchaInWebView(tabId, requestId, null, err.message)
                }
            }
        }
    }

    private class BeeSurfScrollWebView(
        context: Context,
        private val onScrollDelta: (dy: Int, scrollY: Int) -> Unit
    ) : WebView(context) {
        override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
            super.onScrollChanged(l, t, oldl, oldt)
            val dy = t - oldt
            if (dy != 0) {
                onScrollDelta(dy, t)
            }
        }
    }

    companion object {
        private val CHROME_EXTENSION_POLYFILL_JS: String = """
            (function() {
              try {
                if (window.__beesurfChromeShimInstalled) return;
                window.__beesurfChromeShimInstalled = true;

                var STORAGE_PREFIX = '__beesurf_ext_store__';
                var messageListeners = [];
                var storageListeners = [];
                var i18nMessages = {};

                window.__beesurfRegisterExtMessages = function(map) {
                  if (!map || typeof map !== 'object') return;
                  Object.keys(map).forEach(function(k) {
                    i18nMessages[String(k).toLowerCase()] = String(map[k]);
                  });
                };

                function readStoreAll() {
                  var out = {};
                  try {
                    for (var i = 0; i < window.localStorage.length; i++) {
                      var key = window.localStorage.key(i);
                      if (key && key.indexOf(STORAGE_PREFIX) === 0) {
                        var shortKey = key.slice(STORAGE_PREFIX.length);
                        try { out[shortKey] = JSON.parse(window.localStorage.getItem(key)); }
                        catch (e) { out[shortKey] = window.localStorage.getItem(key); }
                      }
                    }
                  } catch (e) {}
                  return out;
                }

                var storageLocal = {
                  get: function(keys, callback) {
                    var all = readStoreAll();
                    var result = {};
                    if (keys === null || keys === undefined) {
                      result = all;
                    } else if (typeof keys === 'string') {
                      if (keys in all) result[keys] = all[keys];
                    } else if (Array.isArray(keys)) {
                      keys.forEach(function(k) { if (k in all) result[k] = all[k]; });
                    } else if (typeof keys === 'object') {
                      Object.keys(keys).forEach(function(k) {
                        result[k] = (k in all) ? all[k] : keys[k];
                      });
                    }
                    if (typeof callback === 'function') {
                      setTimeout(function() { callback(result); }, 0);
                    }
                    return Promise.resolve(result);
                  },
                  set: function(items, callback) {
                    var changes = {};
                    if (items && typeof items === 'object') {
                      Object.keys(items).forEach(function(k) {
                        var storageKey = STORAGE_PREFIX + k;
                        var oldVal;
                        try { oldVal = JSON.parse(window.localStorage.getItem(storageKey)); } catch (e) {}
                        try { window.localStorage.setItem(storageKey, JSON.stringify(items[k])); } catch (e) {}
                        changes[k] = { oldValue: oldVal, newValue: items[k] };
                      });
                    }
                    storageListeners.forEach(function(fn) { try { fn(changes, 'local'); } catch (e) {} });
                    if (typeof callback === 'function') {
                      setTimeout(function() { callback(); }, 0);
                    }
                    return Promise.resolve();
                  },
                  remove: function(keys, callback) {
                    var arr = Array.isArray(keys) ? keys : [keys];
                    arr.forEach(function(k) {
                      try { window.localStorage.removeItem(STORAGE_PREFIX + k); } catch (e) {}
                    });
                    if (typeof callback === 'function') {
                      setTimeout(function() { callback(); }, 0);
                    }
                    return Promise.resolve();
                  },
                  clear: function(callback) {
                    try {
                      var toDelete = [];
                      for (var i = 0; i < window.localStorage.length; i++) {
                        var k = window.localStorage.key(i);
                        if (k && k.indexOf(STORAGE_PREFIX) === 0) toDelete.push(k);
                      }
                      toDelete.forEach(function(k) { window.localStorage.removeItem(k); });
                    } catch (e) {}
                    if (typeof callback === 'function') {
                      setTimeout(function() { callback(); }, 0);
                    }
                    return Promise.resolve();
                  }
                };

                var chromeObj = window.chrome || {};
                chromeObj.runtime = chromeObj.runtime || {
                  id: 'beesurf-extension-runtime',
                  lastError: null,
                  getManifest: function() { return { manifest_version: 3, name: 'BeeSurf Extension', version: '1.0.0' }; },
                  getURL: function(path) {
                    var clean = String(path || '').replace(/^\/+/, '');
                    return window.location.origin + '/' + clean;
                  },
                  sendMessage: function(extIdOrMsg, msgOrCb, maybeCb) {
                    var message = (typeof extIdOrMsg === 'string') ? msgOrCb : extIdOrMsg;
                    var cb = (typeof extIdOrMsg === 'string') ? maybeCb : msgOrCb;
                    var responded = false;
                    return new Promise(function(resolve) {
                      function sendResponse(resp) {
                        if (responded) return;
                        responded = true;
                        if (typeof cb === 'function') { try { cb(resp); } catch (e) {} }
                        resolve(resp);
                      }
                      messageListeners.forEach(function(fn) {
                        try { fn(message, { id: 'beesurf-extension-runtime', url: window.location.href }, sendResponse); } catch (e) {}
                      });
                      setTimeout(function() { sendResponse(undefined); }, 40);
                    });
                  },
                  onMessage: {
                    addListener: function(fn) { if (typeof fn === 'function' && messageListeners.indexOf(fn) === -1) messageListeners.push(fn); },
                    removeListener: function(fn) { var idx = messageListeners.indexOf(fn); if (idx !== -1) messageListeners.splice(idx, 1); },
                    hasListener: function(fn) { return messageListeners.indexOf(fn) !== -1; }
                  }
                };
                chromeObj.storage = chromeObj.storage || {
                  local: storageLocal,
                  sync: storageLocal,
                  session: storageLocal,
                  onChanged: {
                    addListener: function(fn) { if (typeof fn === 'function' && storageListeners.indexOf(fn) === -1) storageListeners.push(fn); },
                    removeListener: function(fn) { var idx = storageListeners.indexOf(fn); if (idx !== -1) storageListeners.splice(idx, 1); }
                  }
                };
                chromeObj.i18n = chromeObj.i18n || {
                  getMessage: function(key, substitutions) {
                    var k = String(key || '').toLowerCase();
                    var val = i18nMessages[k] || '';
                    if (val && substitutions !== undefined) {
                      var subs = Array.isArray(substitutions) ? substitutions : [substitutions];
                      subs.forEach(function(sub, idx) {
                        val = val.replace(new RegExp('\\$' + (idx + 1), 'g'), String(sub));
                      });
                    }
                    return val;
                  },
                  getUILanguage: function() { return navigator.language || 'en-US'; },
                  getAcceptLanguages: function(cb) {
                    var langs = [navigator.language || 'en-US'];
                    if (typeof cb === 'function') cb(langs);
                    return Promise.resolve(langs);
                  }
                };

                window.chrome = chromeObj;
                if (!window.browser) {
                  window.browser = chromeObj;
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }
}
