package com.example.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.net.Uri
import android.webkit.URLUtil
import android.widget.FrameLayout
import com.example.extensions.gecko.GeckoAddonManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import org.json.JSONArray
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CompletableDeferred
import org.mozilla.geckoview.WebExtension
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebResponse
import java.util.concurrent.ConcurrentHashMap

/**
 * GeckoView (Firefox engine) implementation of [BrowserEngineProvider].
 *
 * Done so far: one GeckoSession per tab, page loading, back/forward/reload/stop,
 * tab state, bar insets (content starts below the address bar and ends above the bottom bar),
 * downloads routed to the grabber list, and popups / target=_blank opened as new BeeSurf tabs.
 * Remaining methods are no-ops until their step (see docs/geckoview_migration_plan.md).
 */
class GeckoEngineAdapter(
    private val context: Context,
    private val callbacks: BrowserEngineCallbacks
) : BrowserEngineProvider {

    private class TabHandle(
        val session: GeckoSession,
        var view: GeckoView,
        val container: FrameLayout,
        val isPrivate: Boolean,
        var backend: Int
    )

    private val lastReportedScrollY = ConcurrentHashMap<String, Int>()

    init {
        statusListener = { message -> callbacks.onEngineNotice(message) }
        GeckoAddonManager.setNoticeListener { message -> callbacks.onEngineNotice(message) }
        GeckoAddonManager.setOpenTabListener { url -> callbacks.onOpenInNewTabRequested(url, false) }
        mediaCandidateListener = { json -> handleDetectedMediaJson(json) }
    }

    /** URLs requested before the tab's view existed; loaded when the view is created. */
    private val pendingUrls = ConcurrentHashMap<String, String>()

    private val tabs = ConcurrentHashMap<String, TabHandle>()
    private val desktopModeByTab = ConcurrentHashMap<String, Boolean>()
    private val insets = ConcurrentHashMap<String, Pair<Int, Int>>()
    private val lastScrollY = ConcurrentHashMap<String, Int>()
    private val inspectedMediaByTab = ConcurrentHashMap<String, MutableSet<String>>()
    private val emittedMediaByTab = ConcurrentHashMap<String, MutableSet<String>>()
    private val mediaScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var lastActiveTabId: String = ""
    private fun markTabActive(tabId: String) {
        val prev = lastActiveTabId
        lastActiveTabId = tabId
        val rt = sRuntime ?: return
        if (prev.isNotBlank() && prev != tabId) {
            tabs[prev]?.session?.let { runCatching { rt.webExtensionController.setTabActive(it, false) } }
        }
        tabs[tabId]?.session?.let { runCatching { rt.webExtensionController.setTabActive(it, true) } }
    }
    private var policy: EngineRuntimePolicy = EngineRuntimePolicy()
    private val density: Float = context.resources.displayMetrics.density

    private val _tabStates = MutableStateFlow<Map<String, TabRenderState>>(emptyMap())
    override val tabStates: StateFlow<Map<String, TabRenderState>> = _tabStates.asStateFlow()

    private val _activePopupWebView = MutableStateFlow<PopupWebViewState?>(null)
    override val activePopupWebView: StateFlow<PopupWebViewState?> = _activePopupWebView.asStateFlow()

    override val capabilities: EngineCapabilities = EngineCapabilities(
        engineId = "gecko",
        displayName = "GeckoView (Firefox)",
        versionSummary = GECKO_VERSION_SUMMARY,
        isNativeMisesChromium = false,
        supportsNativeCrxBackgroundWorkers = false,
        supportsContentScriptExtensions = true,
        supportsHardwareAcceleration = true,
        supportsAdInterception = true, // Full Firefox AMO add-on service + uBlock Origin via GeckoAddonManager
        supportsWeb3Eip1193Bridge = false // step 8
    )

    // Runs after all properties above are initialised
    init {
        activeAdapters.add(this)
        snifferReady = { tabs.forEach { (id, handle) -> attachSniffer(handle.session, id) } }
        web3Ready = { tabs.forEach { (id, handle) -> attachWeb3Bridge(handle.session, id) } }
        web3MessageListener = { json, sender ->
            val matchedTabId = tabs.entries.firstOrNull { it.value.session === sender.session }?.key ?: lastActiveTabId
            handleWeb3NativeMessage(json, matchedTabId)
        }
        // Warm up Gecko and its add-ons at app start, so heavy extensions (MetaMask)
        // have time to start their background page before the user opens them.
        Handler(Looper.getMainLooper()).post { runCatching { runtime(context) } }
    }

    override fun updatePolicy(policy: EngineRuntimePolicy) {
        this.policy = policy
    }

    override fun setTabDesktopMode(tabId: String, desktop: Boolean) {
        desktopModeByTab[tabId] = desktop
        applyDesktopMode(tabId, reloadAfter = true)
    }

    /**
     * Desktop View switches the user agent and the viewport for this tab's session.
     * The page reloads so the server sends the desktop layout.
     */
    private fun applyDesktopMode(tabId: String, reloadAfter: Boolean = true) {
        val handle = tabs[tabId] ?: return
        val desktop = desktopModeByTab[tabId] ?: false
        handle.session.settings.setUserAgentMode(
            if (desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        )
        handle.session.settings.setViewportMode(
            if (desktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        )
        if (reloadAfter) handle.session.reload()
    }

    override fun getOrCreateTabView(tabId: String, isPrivate: Boolean, initialUrl: String?): View {
        tabs[tabId]?.let {
            markTabActive(tabId)
            if (!it.session.isOpen) recoverSession(tabId)
            return it.container
        }

        val session = GeckoSession(
            GeckoSessionSettings.Builder().usePrivateMode(isPrivate).build()
        )
        val initialBackend = GeckoView.BACKEND_TEXTURE_VIEW
        val view = GeckoView(context).apply {
            setViewBackend(initialBackend)
            coverUntilFirstPaint(android.graphics.Color.TRANSPARENT)
        }
        val density = context.resources.displayMetrics.density
        val triggerPx = (92f * density)
        val maxPullPx = (130f * density)
        val restingTopPx = (18f * density)
        val indicatorSizePx = (40f * density).toInt()
        val indicatorPadPx = (8f * density).toInt()

        val refreshIndicator = android.widget.ProgressBar(context).apply {
            isIndeterminate = true
            visibility = View.GONE
            elevation = 16f * density
            setPadding(indicatorPadPx, indicatorPadPx, indicatorPadPx, indicatorPadPx)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(android.graphics.Color.argb(235, 255, 255, 255))
                setStroke((1f * density).toInt().coerceAtLeast(1), android.graphics.Color.argb(40, 15, 23, 42))
            }
            indeterminateTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#2563EB"))
        }

        val container = object : FrameLayout(context) {
            private var startY = 0f
            private var startX = 0f
            private var pulling = false
            private var armed = false
            private var refreshing = false

            private fun hideIndicator() {
                refreshing = false
                armed = false
                pulling = false
                refreshIndicator.animate()
                    .translationY(-indicatorSizePx.toFloat())
                    .alpha(0f)
                    .setDuration(180L)
                    .withEndAction {
                        refreshIndicator.visibility = View.GONE
                        refreshIndicator.alpha = 1f
                    }
                    .start()
            }

            private var downAtTop = false

            override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        startY = ev.rawY
                        startX = ev.rawX
                        downAtTop = (lastScrollY[tabId] ?: 0) <= 2
                        pulling = false
                        armed = false
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val atTop = downAtTop && (lastScrollY[tabId] ?: 0) <= 2
                        if (!refreshing && ev.pointerCount == 1 && atTop) {
                            val dy = ev.rawY - startY
                            val dx = kotlin.math.abs(ev.rawX - startX)
                            if (dy > 20f * density && dy > dx * 1.4f) {
                                pulling = true
                                val pull = (dy * 0.55f).coerceAtMost(maxPullPx)
                                refreshIndicator.visibility = View.VISIBLE
                                refreshIndicator.alpha = (pull / triggerPx).coerceIn(0.25f, 1f)
                                refreshIndicator.translationY = -indicatorSizePx + pull + restingTopPx
                                val sc = 0.72f + 0.28f * (pull / triggerPx).coerceIn(0f, 1f)
                                refreshIndicator.scaleX = sc
                                refreshIndicator.scaleY = sc
                                armed = pull >= triggerPx
                            } else if (pulling && dy <= 4f * density) {
                                pulling = false
                                armed = false
                                refreshIndicator.visibility = View.GONE
                            }
                        } else if (pulling && (lastScrollY[tabId] ?: 0) > 2) {
                            pulling = false
                            armed = false
                            refreshIndicator.visibility = View.GONE
                        }
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        if (pulling && armed && !refreshing && ev.actionMasked == android.view.MotionEvent.ACTION_UP) {
                            refreshing = true
                            pulling = false
                            armed = false
                            refreshIndicator.visibility = View.VISIBLE
                            refreshIndicator.alpha = 1f
                            refreshIndicator.scaleX = 1f
                            refreshIndicator.scaleY = 1f
                            refreshIndicator.animate().translationY(restingTopPx).setDuration(150L).start()
                            runCatching { session.reload() }
                            postDelayed({ hideIndicator() }, 1200L)
                        } else if (pulling) {
                            hideIndicator()
                        }
                    }
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            addView(
                view,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            addView(
                refreshIndicator,
                FrameLayout.LayoutParams(indicatorSizePx, indicatorSizePx).apply {
                    gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL
                }
            )
        }

        attachDelegates(session, tabId, isPrivate)
        session.setPromptDelegate(object : GeckoSession.PromptDelegate {
            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                val allowMultiple = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    val opened = FileUploadBridge.openForGecko(
                        context = context,
                        acceptTypes = prompt.mimeTypes,
                        allowMultiple = allowMultiple
                    ) { uris ->
                        if (uris.isNullOrEmpty()) {
                            result.complete(prompt.dismiss())
                        } else if (allowMultiple) {
                            result.complete(prompt.confirm(context, uris))
                        } else {
                            result.complete(prompt.confirm(context, uris.first()))
                        }
                    }
                    if (!opened) {
                        result.complete(prompt.dismiss())
                    }
                }
                return result
            }
        })
        session.setPermissionDelegate(object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                val needed = permissions?.filter {
                    androidx.core.content.ContextCompat.checkSelfPermission(context, it) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                }.orEmpty()
                if (needed.isEmpty()) {
                    callback.grant()
                    return
                }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    val started = FileUploadBridge.requestPermissions(needed.toTypedArray()) { results ->
                        if (results.values.all { it }) {
                            callback.grant()
                        } else {
                            callback.reject()
                        }
                    }
                    if (!started) callback.reject()
                }
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int>? {
                return when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> {
                        val fine = androidx.core.content.ContextCompat.checkSelfPermission(
                            context,
                            android.Manifest.permission.ACCESS_FINE_LOCATION
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                        val coarse = androidx.core.content.ContextCompat.checkSelfPermission(
                            context,
                            android.Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                        if (fine || coarse) {
                            GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                        } else {
                            val res = GeckoResult<Int>()
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                val started = FileUploadBridge.requestPermissions(
                                    arrayOf(
                                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                                        android.Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                ) { map ->
                                    val ok = map.values.any { it }
                                    res.complete(
                                        if (ok) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                                        else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                                    )
                                }
                                if (!started) res.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                            }
                            res
                        }
                    }
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE,
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION,
                    GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS ->
                        GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                    else ->
                        GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                }
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) {
                val chosenVideo = video?.firstOrNull()
                val chosenAudio = audio?.firstOrNull()
                val required = mutableListOf<String>()
                if (chosenVideo != null &&
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        context,
                        android.Manifest.permission.CAMERA
                    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    required.add(android.Manifest.permission.CAMERA)
                }
                if (chosenAudio != null &&
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        context,
                        android.Manifest.permission.RECORD_AUDIO
                    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    required.add(android.Manifest.permission.RECORD_AUDIO)
                }
                if (required.isEmpty()) {
                    callback.grant(chosenVideo, chosenAudio)
                    return
                }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    val started = FileUploadBridge.requestPermissions(required.toTypedArray()) { results ->
                        val v = if (chosenVideo != null &&
                            (results[android.Manifest.permission.CAMERA] == true ||
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                    context,
                                    android.Manifest.permission.CAMERA
                                ) == android.content.pm.PackageManager.PERMISSION_GRANTED)
                        ) chosenVideo else null
                        val a = if (chosenAudio != null &&
                            (results[android.Manifest.permission.RECORD_AUDIO] == true ||
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                    context,
                                    android.Manifest.permission.RECORD_AUDIO
                                ) == android.content.pm.PackageManager.PERMISSION_GRANTED)
                        ) chosenAudio else null
                        if (v != null || a != null) {
                            callback.grant(v, a)
                        } else {
                            callback.reject()
                        }
                    }
                    if (!started) callback.reject()
                }
            }
        })
        session.open(runtime(context))
        GeckoAddonManager.attachSession(session)
        attachSniffer(session, tabId)
        attachWeb3Bridge(session, tabId)
        view.setSession(session)

        tabs[tabId] = TabHandle(session, view, container, isPrivate, initialBackend)
        markTabActive(tabId)
        applyDesktopMode(tabId, reloadAfter = false)
        applyInsets(tabId)
        val requested = pendingUrls.remove(tabId) ?: initialUrl
        // A restored tab must never re-run an add-on package link (it re-opens the install dialog).
        val startUrl = if (requested != null && isXpiUrl(requested)) AMO_HOME else requested
        updateState(tabId) { it.copy(tabId = tabId, url = startUrl.orEmpty()) }

        if (!startUrl.isNullOrBlank() && startUrl != "about:blank") {
            session.loadUri(startUrl)
        }
        return container
    }

    override fun updateVisibleBarInsets(tabId: String, topDp: Int, bottomDp: Int) {
        insets[tabId] = topDp.coerceIn(0, 180) to bottomDp.coerceIn(0, 160)
        applyInsets(tabId)
    }

    private fun applyInsets(tabId: String) {
        val handle = tabs[tabId] ?: return
        val (topDp, bottomDp) = insets[tabId] ?: return
        handle.container.post {
            handle.container.setPadding(
                0,
                (topDp * density).toInt(),
                0,
                (bottomDp * density).toInt()
            )
        }
    }

    override fun loadUrl(tabId: String, url: String) {
        markTabActive(tabId)
        val handle = tabs[tabId]
        if (handle == null) {
            pendingUrls[tabId] = url
            return
        }
        if (!handle.session.isOpen) recoverSession(tabId)
        handle.session.loadUri(url)
    }

    override fun loadUrlBypassingExternalApp(tabId: String, url: String) {
        loadUrl(tabId, url)
    }

    override fun goBack(tabId: String) {
        tabs[tabId]?.session?.goBack()
    }

    override fun goForward(tabId: String) {
        tabs[tabId]?.session?.goForward()
    }

    override fun reload(tabId: String) {
        tabs[tabId]?.session?.reload()
    }

    override fun stopLoading(tabId: String) {
        tabs[tabId]?.session?.stop()
    }

    override fun findInPage(tabId: String, query: String, forward: Boolean) {
        val session = tabs[tabId]?.session ?: return
        if (query.isBlank()) {
            runCatching { session.finder.clear() }
            return
        }
        runCatching {
            val flags = if (forward) 0 else GeckoSession.FINDER_FIND_BACKWARDS
            session.finder.displayFlags =
                GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL or GeckoSession.FINDER_DISPLAY_DIM_PAGE
            session.finder.find(query, flags)
        }
    }

    override fun clearFindInPage(tabId: String) {
        runCatching { tabs[tabId]?.session?.finder?.clear() }
    }
    override fun scanActivePageMedia(tabId: String) {
        lastActiveTabId = tabId
        // Allow re-emitting URLs on manual scan
        inspectedMediaByTab[tabId]?.clear()
        emittedMediaByTab[tabId]?.clear()
        runCatching {
            mediaPort?.postMessage(JSONObject().put("type", "scan"))
        }
    }

    override fun clearMediaForTab(tabId: String) {
        inspectedMediaByTab.remove(tabId)
        emittedMediaByTab.remove(tabId)
        callbacks.onMediaClearedForTab(tabId)
    }
    override fun closePopupWebView() {
        _activePopupWebView.value = null
    }
    override fun resolveDAppRequest(tabId: String, requestId: String, resultJson: String?, errorMessage: String?) {
        val pending = pendingDAppResults.remove(requestId) ?: return
        val response = JSONObject().apply {
            if (errorMessage != null) {
                put("errorMessage", errorMessage)
            } else {
                put("resultJson", resultJson ?: "null")
            }
        }
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            pending.complete(response)
        }
    }
    override fun captureThumbnail(tabId: String) = Unit
    override fun clearBrowsingCacheAndCookies(clearCookies: Boolean) = Unit

    override fun destroyTab(tabId: String) {
        pendingUrls.remove(tabId)
        val handle = tabs.remove(tabId) ?: return
        insets.remove(tabId)
        lastScrollY.remove(tabId)
        inspectedMediaByTab.remove(tabId)
        emittedMediaByTab.remove(tabId)
        handle.view.releaseSession()
        handle.session.close()
        _tabStates.update { it - tabId }
    }

    /** Ensures GeckoRuntime and [GeckoAddonManager] are ready before opening the Add-ons screen. */
    fun ensureAddonRuntimeReady() {
        runtime(context)
        GeckoAddonManager.refreshInstalledAddons()
    }

    override fun releaseAll() {
        tabs.keys.toList().forEach { destroyTab(it) }
        _activePopupWebView.value = null
    }

    // ---- internals ----

    /** Android may kill or crash Gecko's content process, which leaves a blank page. Reopen and reload. */
    private fun recoverSession(tabId: String) {
        val handle = tabs[tabId] ?: return
        val url = _tabStates.value[tabId]?.url.orEmpty()
        val session = handle.session
        if (!session.isOpen) {
            session.open(runtime(context))
            GeckoAddonManager.attachSession(session)
            attachSniffer(session, tabId)
            attachWeb3Bridge(session, tabId)
            handle.view.releaseSession()
            handle.view.setSession(session)
            applyDesktopMode(tabId, reloadAfter = false)
        }
        if (url.startsWith("http") || url.startsWith("moz-extension:")) session.loadUri(url)
    }

    /** Media messages from this tab's content script are attributed to this tab. */
    private fun attachSniffer(session: GeckoSession, tabId: String) {
        val extension = snifferExtension ?: return
        runCatching {
            session.webExtensionController.setMessageDelegate(
                extension,
                object : WebExtension.MessageDelegate {
                    override fun onMessage(
                        nativeApp: String,
                        message: Any,
                        sender: WebExtension.MessageSender
                    ): GeckoResult<Any>? {
                        val json = message as? JSONObject ?: return null
                        if (json.optString("type") == "media") handleDetectedMediaJson(json, tabId)
                        return null
                    }
                },
                MEDIA_NATIVE_APP
            )
        }
    }

    private fun handleWeb3NativeMessage(json: JSONObject, tabId: String): GeckoResult<Any>? {
        if (json.optString("type") != "dapp_request") return null
        val requestId = json.optString("requestId")
        val method = json.optString("method")
        val paramsJson = json.optString("paramsJson", "[]")
        val originHost = json.optString("originHost").ifBlank { "unknown origin" }
        if (method == "wallet_getPermissions" || method == "eth_accounts") {
            return GeckoResult.fromValue(JSONObject().put("resultJson", "[]"))
        }
        if (method == "wallet_revokePermissions") {
            return GeckoResult.fromValue(JSONObject().put("resultJson", "null"))
        }
        val allowed = setOf(
            "eth_requestAccounts",
            "eth_accounts",
            "wallet_requestPermissions",
            "personal_sign",
            "eth_signTypedData_v4",
            "wallet_switchEthereumChain",
            "wallet_addEthereumChain"
        )
        if (method !in allowed) {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(
                    context,
                    "Web3 unsupported: $method",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
            return GeckoResult.fromValue(
                JSONObject().put("errorMessage", "Method not supported by BeeSurf Wallet: $method")
            )
        }
        pendingDAppResults.remove(requestId)?.complete(JSONObject().put("errorMessage", "Superseded"))
        val result = GeckoResult<Any>()
        pendingDAppResults[requestId] = result
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(
                context,
                "Web3 request: $method ($originHost)",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            callbacks.onDAppRequest(
                DAppBridgeRequest(
                    requestId = requestId,
                    tabId = tabId,
                    originHost = originHost,
                    method = method,
                    payloadPreview = paramsJson
                )
            )
        }
        return result
    }

    private fun attachWeb3Bridge(session: GeckoSession, tabId: String) {
        val extension = web3Extension ?: return
        runCatching {
            session.webExtensionController.setMessageDelegate(
                extension,
                object : WebExtension.MessageDelegate {
                    override fun onMessage(
                        nativeApp: String,
                        message: Any,
                        sender: WebExtension.MessageSender
                    ): GeckoResult<Any>? {
                        val json = message as? JSONObject ?: return null
                        return handleWeb3NativeMessage(json, tabId)
                    }
                },
                WEB3_NATIVE_APP
            )
        }
    }

    private fun isXpiUrl(url: String): Boolean = XPI_URL_REGEX.containsMatchIn(url)

    private fun attachDelegates(session: GeckoSession, tabId: String, isPrivate: Boolean) {
        session.setProgressDelegate(object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                lastActiveTabId = tabId
                // A new session reports about:blank first; it must not overwrite the tab's real URL.
                if (url == "about:blank" || isXpiUrl(url)) return
                if (url.startsWith("http")) {
                    inspectedMediaByTab.remove(tabId)
                    emittedMediaByTab.remove(tabId)
                    callbacks.onMediaClearedForTab(tabId)
                }
                updateState(tabId) { it.copy(url = url, isLoading = true, progress = 0) }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                updateState(tabId) { it.copy(isLoading = false, progress = 100) }
                val state = _tabStates.value[tabId]
                if (success && state != null && state.url.startsWith("http")) {
                    callbacks.onPageCommittedHistory(tabId, isPrivate, state.url, state.title)
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                updateState(tabId) { it.copy(progress = progress) }
            }
        })

        session.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            // Keeps the address bar correct on single-page sites that change URL without reloading
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val current = url ?: return
                if (current == "about:blank" || isXpiUrl(current)) return
                updateState(tabId) { it.copy(url = current, isSecureHttps = !current.startsWith("http://")) }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                updateState(tabId) { it.copy(canGoBack = canGoBack) }
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                updateState(tabId) { it.copy(canGoForward = canGoForward) }
            }

            // window.open / target=_blank / popup: open as a new BeeSurf tab and deny the raw popup
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                // Script-only targets (javascript:) are not pages; ignore them
                if (!uri.startsWith("javascript:", ignoreCase = true)) {
                    callbacks.onPopupConfirmRequested(uri, isPrivate)
                }
                return null
            }
        })

        session.setScrollDelegate(object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                lastScrollY[tabId] = scrollY
                val lastReported = lastReportedScrollY[tabId] ?: scrollY
                val dy = scrollY - lastReported
                if (kotlin.math.abs(dy) >= 24 || (scrollY <= 4 && lastReported > 4)) {
                    lastReportedScrollY[tabId] = scrollY
                    callbacks.onScrollDirectionChanged(tabId, dy, scrollY)
                }
            }
        })

        session.setContentDelegate(object : GeckoSession.ContentDelegate {
            override fun onCrash(session: GeckoSession) = recoverSession(tabId)

            override fun onKill(session: GeckoSession) = recoverSession(tabId)

            override fun onTitleChange(session: GeckoSession, title: String?) {
                updateState(tabId) { it.copy(title = title?.takeIf { t -> t.isNotBlank() } ?: it.title) }
            }

            // Long-press on links, images, and linked images (YouTube, Google, etc.)
            override fun onContextMenu(
                session: GeckoSession,
                screenX: Int,
                screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement
            ) {
                val link = element.linkUri?.trim()?.takeIf { it.isNotBlank() }
                val image = element.srcUri?.trim()?.takeIf {
                    it.isNotBlank() && element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE
                } ?: element.srcUri?.trim()?.takeIf {
                    it.isNotBlank() && (it.startsWith("http") || it.startsWith("data:image")) && element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_NONE
                }
                if (link == null && image == null) return
                val hitType = when {
                    link != null && image != null -> WebLongPressHitType.IMAGE_LINK
                    image != null -> WebLongPressHitType.IMAGE
                    else -> WebLongPressHitType.LINK
                }
                val label = element.title?.takeIf { it.isNotBlank() }
                    ?: element.altText?.takeIf { it.isNotBlank() }
                callbacks.onWebLongPress(
                    tabId,
                    WebLongPressTarget(
                        linkUrl = link,
                        linkText = label,
                        imageUrl = image,
                        hitType = hitType
                    )
                )
            }

            // Responses Gecko cannot display (files, archives, video downloads) arrive here
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val url = response.uri
                val contentType = response.headers.entries
                    .firstOrNull { it.key.equals("content-type", ignoreCase = true) }
                    ?.value
                    ?.substringBefore(';')
                    ?.trim()
                    .orEmpty()
                val contentDisposition = response.headers.entries
                    .firstOrNull { it.key.equals("content-disposition", ignoreCase = true) }
                    ?.value
                    .orEmpty()
                val isXpiAddon = contentType.contains("application/x-xpinstall", ignoreCase = true) ||
                    Regex("""\.xpi(\?|$|#)|addons\.mozilla\.org/firefox/downloads/""", RegexOption.IGNORE_CASE)
                        .containsMatchIn(url)
                if (isXpiAddon) {
                    GeckoAddonManager.installFromXpiUrl(url)
                    return
                }
                val fileName = buildDownloadName(
                    url = url,
                    pageTitle = _tabStates.value[tabId]?.title.orEmpty(),
                    contentDisposition = contentDisposition,
                    mimeType = contentType
                )
                val resolvedMime = contentType.takeIf { it.isNotBlank() && !it.equals("application/octet-stream", ignoreCase = true) }
                    ?: mimeForName(fileName)
                callbacks.onDownloadRequested(url, fileName, resolvedMime)
            }
        })
    }

    private fun updateState(tabId: String, transform: (TabRenderState) -> TabRenderState) {
        _tabStates.update { current ->
            val old = current[tabId] ?: TabRenderState(tabId = tabId)
            current + (tabId to transform(old))
        }
        _tabStates.value[tabId]?.let { callbacks.onTabStateUpdated(it) }
    }

    /**
     * Builds a readable file name. Many download endpoints (for example APK mirrors) put an opaque
     * or Base64 token in the URL path, so the raw segment is not usable as a name.
     * Order: page title -> Base64-decoded package name -> URL file name. Extension comes from the URL.
     */
    private fun buildDownloadName(
        url: String,
        pageTitle: String,
        contentDisposition: String = "",
        mimeType: String = ""
    ): String {
        // 1. Prefer exact filename from HTTP Content-Disposition header (works on every site)
        val fromHeader = parseContentDispositionFilename(contentDisposition)

        // 2. Otherwise use the decoded URL file segment when it looks like a real file name
        val rawSegment = Uri.parse(url).lastPathSegment.orEmpty()
        val decodedSegment = Uri.decode(rawSegment).trim()
        val fromToken = decodePackageToken(rawSegment)
        val genericNames = setOf("download", "file", "get", "index", "watch", "stream", "play", "view", "attachment", "bin")
        val decodedBase = decodedSegment.substringBeforeLast('.').trim()
        val fromUrlSegment = decodedSegment.takeIf { seg ->
            fromToken == null &&
                seg.isNotBlank() &&
                seg.contains('.') &&
                decodedBase.isNotBlank() &&
                decodedBase.lowercase() !in genericNames &&
                !seg.equals("downloadfile.bin", ignoreCase = true)
        }

        // 3. Fall back to Android's URLUtil.guessFileName, then Base64 token, then page title
        val guessed = URLUtil.guessFileName(
            url,
            contentDisposition.ifBlank { null },
            mimeType.ifBlank { null }
        ).takeIf { it.isNotBlank() && !it.equals("downloadfile.bin", ignoreCase = true) }

        val fromTitle = pageTitle
            .split('|', '-', '–', '—')
            .first()
            .trim()
            .takeIf { it.isNotBlank() && !it.equals("New Tab", ignoreCase = true) }

        val chosen = fromHeader ?: fromUrlSegment ?: fromToken ?: guessed ?: fromTitle ?: "download"
        val cleanChosen = chosen
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .replace(Regex("\\s+"), " ")
            .trim()

        val chosenExt = cleanChosen.substringAfterLast('.', "").lowercase()
            .takeIf { cleanChosen.contains('.') && it.length in 1..6 && it.all { ch -> ch.isLetterOrDigit() } }
        val urlExt = decodedSegment.substringAfterLast('.', "").lowercase()
            .takeIf { decodedSegment.contains('.') && it.length in 1..6 && it.all { ch -> ch.isLetterOrDigit() } }
        val ext = when {
            chosenExt != null -> chosenExt
            url.contains("/XAPK/", ignoreCase = true) -> "xapk"
            urlExt != null -> urlExt
            url.contains("apk", ignoreCase = true) -> "apk"
            else -> "bin"
        }

        val base = (if (chosenExt != null) cleanChosen.substringBeforeLast('.') else cleanChosen)
            .trim()
            .take(150)
            .ifBlank { "download" }

        return "$base.$ext"
    }

    private fun parseContentDispositionFilename(header: String): String? {
        if (header.isBlank()) return null
        // RFC 5987 UTF-8 filename* (e.g., filename*=UTF-8''My%20File.mkv)
        Regex("""filename\*\s*=\s*(?:UTF-8''|utf-8'')([^;\r\n]+)""", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)?.let { encoded ->
                val decoded = Uri.decode(encoded.trim().trim('"', '\''))
                if (decoded.isNotBlank()) return decoded
            }
        // Standard filename="..." or filename=...
        Regex("""filename\s*=\s*(?:"([^"]+)"|([^;\r\n]+))""", RegexOption.IGNORE_CASE)
            .find(header)?.let { match ->
                val value = match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
                    ?: match.groupValues.getOrNull(2).orEmpty()
                val decoded = Uri.decode(value.trim().trim('"', '\''))
                if (decoded.isNotBlank()) return decoded
            }
        return null
    }

    /** Returns the decoded text if the token is Base64 of a Java-style package name, else null. */
    private fun decodePackageToken(token: String): String? {
        if (token.length < 8) return null
        return try {
            val decoded = String(android.util.Base64.decode(token, android.util.Base64.DEFAULT), Charsets.UTF_8)
            if (Regex("^[a-z][a-z0-9_]*(\\.[a-z0-9_]+)+$").matches(decoded)) decoded else null
        } catch (_: Exception) {
            null
        }
    }

    private fun mimeForName(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "apk" -> "application/vnd.android.package-archive"
        "xapk" -> "application/octet-stream"
        "mp4" -> "video/mp4"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }

    private fun handleDetectedMediaJson(json: JSONObject, sourceTabId: String? = null) {
        if (!policy.autoDetectMedia) return
        val url = json.optString("url").trim()
        if (url.isBlank()) return
        if (MediaStreamInspector.classifyUrl(url) == MediaStreamInspector.CandidateKind.IGNORE) return

        val tabId = sourceTabId ?: lastActiveTabId.ifBlank { tabs.keys.firstOrNull().orEmpty() }
        if (tabId.isBlank()) return

        val seen = inspectedMediaByTab.computeIfAbsent(tabId) { ConcurrentHashMap.newKeySet() }
        if (!seen.add(url)) return

        val tabState = _tabStates.value[tabId]
        val referer = json.optString("referer").ifBlank { tabState?.url.orEmpty() }
        val pageTitle = json.optString("title").ifBlank { tabState?.title.orEmpty() }.ifBlank { "Video" }
        val host = UrlResolver.extractDisplayHost(referer.ifBlank { url })
        val userAgent = json.optString("userAgent")
        val duration = json.optDouble("duration", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val quality = json.optString("quality", "")
        val isDrm = json.optBoolean("isDrm", false)

        val headers = MediaRequestHeaders(
            referer = referer,
            userAgent = userAgent,
            cookie = json.optString("cookie")
        )

        mediaScope.launch {
            val resources = MediaStreamInspector.inspectCandidate(
                url = url,
                pageTitle = pageTitle,
                sourcePageHost = host,
                headers = headers,
                hintQuality = quality,
                hintDurationSec = duration,
                isDrm = isDrm
            )
            val emitted = emittedMediaByTab.computeIfAbsent(tabId) { ConcurrentHashMap.newKeySet() }
            resources.forEach { res ->
                if (emitted.add(res.url)) {
                    callbacks.onMediaDetected(tabId, res)
                }
            }
        }
    }

    companion object {
        private const val GECKO_VERSION_SUMMARY = "162.0"

        @Volatile
        private var sRuntime: GeckoRuntime? = null

        /** Shows install status inside the app (no Logcat needed). Set by the latest adapter instance. */
        @Volatile
        private var statusListener: ((String) -> Unit)? = null

        private const val MEDIA_SNIFFER_URI = "resource://android/assets/beesurf_media_sniffer/"
        private const val MEDIA_NATIVE_APP = "beesurf_media"
        private const val WEB3_WALLET_URI = "resource://android/assets/beesurf_web3_wallet/"
        private const val WEB3_NATIVE_APP = "beesurf_web3"
        private const val COOKIE_SYNC_URI = "resource://android/assets/beesurf_cookie_sync/"
        private const val COOKIE_NATIVE_APP = "beesurf_cookies"

        private val pendingCookieResults = java.util.concurrent.ConcurrentHashMap<String, CompletableDeferred<JSONObject>>()

        @Volatile
        private var cookiePort: WebExtension.Port? = null

        @Volatile
        private var cookiePortReady: CompletableDeferred<WebExtension.Port>? = null

        private val pendingDAppResults = java.util.concurrent.ConcurrentHashMap<String, GeckoResult<Any>>()

        @Volatile
        private var web3Extension: WebExtension? = null

        @Volatile
        private var web3Ready: (() -> Unit)? = null

        @Volatile
        private var web3MessageListener: ((JSONObject, WebExtension.MessageSender) -> GeckoResult<Any>?)? = null

        @Volatile
        private var mediaCandidateListener: ((JSONObject) -> Unit)? = null

        @Volatile
        private var mediaPort: WebExtension.Port? = null

        @Volatile
        private var snifferExtension: WebExtension? = null

        @Volatile
        private var snifferReady: (() -> Unit)? = null

        private const val AMO_HOME = "https://addons.mozilla.org/android/"
        private val XPI_URL_REGEX = Regex(
            """\.xpi(\?|$|#)|addons\.mozilla\.org/firefox/downloads/""",
            RegexOption.IGNORE_CASE
        )

        @Volatile
        private var useGlassyTextureBackend: Boolean = false

        private val activeAdapters = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(java.util.WeakHashMap<GeckoEngineAdapter, Boolean>()))

        fun setGlassyTextureBackend(enabled: Boolean) {
            // Keep GeckoView permanently on BACKEND_TEXTURE_VIEW across all 4 themes so
            // Dark Obsidian and Light Frost never render a black screen inside Jetpack Compose.
            useGlassyTextureBackend = true
        }

        fun isRuntimeAttached(): Boolean = sRuntime != null

        private fun installBuiltInMediaSniffer(runtime: GeckoRuntime) {
            runtime.webExtensionController.installBuiltIn(MEDIA_SNIFFER_URI).accept(
                { extension ->
                    extension?.setMessageDelegate(object : WebExtension.MessageDelegate {
                        override fun onConnect(port: WebExtension.Port) {
                            mediaPort = port
                        }

                        override fun onMessage(
                            nativeApp: String,
                            message: Any,
                            sender: WebExtension.MessageSender
                        ): GeckoResult<Any>? {
                            val json = message as? JSONObject ?: return null
                            if (json.optString("type") == "media") {
                                mediaCandidateListener?.invoke(json)
                            }
                            return null
                        }
                    }, MEDIA_NATIVE_APP)
                    snifferExtension = extension
                    snifferReady?.invoke()
                },
                { error ->
                    android.util.Log.w("GeckoEngine", "Built-in media sniffer install failed", error)
                }
            )
        }

        private fun parseWeb3Message(message: Any): JSONObject? = when (message) {
            is JSONObject -> message
            is Map<*, *> -> JSONObject(message.entries.associate { (k, v) -> k.toString() to v })
            is String -> runCatching { JSONObject(message) }.getOrNull()
            else -> null
        }

        private fun showWeb3DiagToast(text: String) {
            Handler(Looper.getMainLooper()).post {
                val appCtx = activeAdapters.firstOrNull()?.context
                if (appCtx != null) {
                    android.widget.Toast.makeText(appCtx, text, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }

        private fun installBuiltInWeb3Wallet(runtime: GeckoRuntime) {
            runtime.webExtensionController.ensureBuiltIn(WEB3_WALLET_URI, "beesurf-web3-wallet@beesurf.local").accept(
                { extension ->
                    extension?.setMessageDelegate(object : WebExtension.MessageDelegate {
                        override fun onMessage(
                            nativeApp: String,
                            message: Any,
                            sender: WebExtension.MessageSender
                        ): GeckoResult<Any>? {
                            val json = parseWeb3Message(message) ?: return null
                            val method = json.optString("method")
                            showWeb3DiagToast("Web3 req: $method")
                            val res = web3MessageListener?.invoke(json, sender)
                            showWeb3DiagToast("Web3 resp queued: $method")
                            return res
                        }

                        override fun onConnect(port: WebExtension.Port) {
                            port.setDelegate(object : WebExtension.PortDelegate {
                                override fun onPortMessage(message: Any, port: WebExtension.Port) {
                                    val json = parseWeb3Message(message) ?: return
                                    val reqId = json.optString("requestId")
                                    val method = json.optString("method")
                                    showWeb3DiagToast("Web3 port req: $method")
                                    val result = web3MessageListener?.invoke(json, port.sender)
                                    result?.accept(
                                        { value ->
                                            val reply = (value as? JSONObject) ?: JSONObject()
                                            if (reqId.isNotBlank()) reply.put("requestId", reqId)
                                            runCatching { port.postMessage(reply) }
                                            showWeb3DiagToast("Web3 port resp: $method")
                                        },
                                        { err ->
                                            val reply = JSONObject()
                                            if (reqId.isNotBlank()) reply.put("requestId", reqId)
                                            reply.put("errorMessage", err?.message ?: "Bridge error")
                                            runCatching { port.postMessage(reply) }
                                        }
                                    )
                                }
                            })
                        }
                    }, WEB3_NATIVE_APP)
                    web3Extension = extension
                    showWeb3DiagToast("Web3 ext v1.2.0 ready")
                    web3Ready?.invoke()
                },
                { error ->
                    android.util.Log.w("GeckoEngine", "Built-in Web3 wallet extension install failed", error)
                    Handler(Looper.getMainLooper()).post {
                        val appCtx = sRuntime?.let { _ -> activeAdapters.firstOrNull()?.context }
                        if (appCtx != null) {
                            android.widget.Toast.makeText(
                                appCtx,
                                "Web3 ext install failed: ${error?.message ?: "unknown"}",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            )
        }

        private fun installBuiltInCookieSync(runtime: GeckoRuntime) {
            runtime.webExtensionController.installBuiltIn(COOKIE_SYNC_URI).accept(
                { extension ->
                    extension?.setMessageDelegate(object : WebExtension.MessageDelegate {
                        override fun onConnect(port: WebExtension.Port) {
                            port.setDelegate(object : WebExtension.PortDelegate {
                                override fun onPortMessage(message: Any, port: WebExtension.Port) {
                                    val json = message as? JSONObject ?: return
                                    val reqId = json.optString("requestId")
                                    if (reqId.isNotBlank()) {
                                        pendingCookieResults.remove(reqId)?.complete(json)
                                    }
                                }

                                override fun onDisconnect(port: WebExtension.Port) {
                                    if (cookiePort === port) {
                                        cookiePort = null
                                    }
                                }
                            })
                            cookiePort = port
                            cookiePortReady?.complete(port)
                        }
                    }, COOKIE_NATIVE_APP)
                },
                { error ->
                    android.util.Log.w("GeckoEngine", "Built-in cookie sync extension install failed", error)
                }
            )
        }

        private suspend fun awaitCookiePort(timeoutMs: Long = 5_000L): WebExtension.Port? {
            cookiePort?.let { return it }
            val deferred = cookiePortReady ?: CompletableDeferred<WebExtension.Port>().also { cookiePortReady = it }
            return withTimeoutOrNull(timeoutMs) { deferred.await() }
        }

        suspend fun exportAllCookiesJson(timeoutMs: Long = 10_000L): JSONArray? {
            val port = awaitCookiePort(5_000L) ?: return null
            val requestId = UUID.randomUUID().toString()
            val deferred = CompletableDeferred<JSONObject>()
            pendingCookieResults[requestId] = deferred
            return try {
                port.postMessage(
                    JSONObject().apply {
                        put("cmd", "export_cookies")
                        put("requestId", requestId)
                    }
                )
                val res = withTimeoutOrNull(timeoutMs) { deferred.await() }
                res?.optJSONArray("cookies")
            } catch (e: Exception) {
                android.util.Log.w("GeckoEngine", "Cookie export failed", e)
                null
            } finally {
                pendingCookieResults.remove(requestId)
            }
        }

        suspend fun importCookiesJson(cookies: JSONArray, timeoutMs: Long = 20_000L): Pair<Int, Int> {
            val port = awaitCookiePort(5_000L) ?: return 0 to cookies.length()
            val requestId = UUID.randomUUID().toString()
            val deferred = CompletableDeferred<JSONObject>()
            pendingCookieResults[requestId] = deferred
            return try {
                port.postMessage(
                    JSONObject().apply {
                        put("cmd", "import_cookies")
                        put("requestId", requestId)
                        put("cookies", cookies)
                    }
                )
                val res = withTimeoutOrNull(timeoutMs) { deferred.await() }
                val imported = res?.optInt("imported", 0) ?: 0
                val failed = res?.optInt("failed", 0) ?: 0
                imported to failed
            } catch (e: Exception) {
                android.util.Log.w("GeckoEngine", "Cookie import failed", e)
                0 to cookies.length()
            } finally {
                pendingCookieResults.remove(requestId)
            }
        }

        /** GeckoRuntime can only be created once per process. */
        private fun runtime(context: Context): GeckoRuntime {
            return sRuntime ?: synchronized(this) {
                sRuntime ?: GeckoRuntime.create(
                    context.applicationContext,
                    GeckoRuntimeSettings.Builder()
                        .extensionsProcessEnabled(true)
                        .extensionsProcessCrashThreshold(10)
                        .extensionsWebAPIEnabled(true)
                        .build()
                ).also {
                    sRuntime = it
                    GeckoAddonManager.attachRuntime(it, ensureDefaultUblock = true)
                    installBuiltInMediaSniffer(it)
                    installBuiltInWeb3Wallet(it)
                    installBuiltInCookieSync(it)
                }
            }
        }
    }
                           }
