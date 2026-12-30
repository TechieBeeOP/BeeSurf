package com.example.engine

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.net.Uri
import android.webkit.URLUtil
import android.widget.FrameLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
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
        val view: GeckoView,
        val container: FrameLayout,
        val isPrivate: Boolean
    )

    init {
        statusListener = { message -> callbacks.onEngineNotice(message) }
    }

    private val tabs = ConcurrentHashMap<String, TabHandle>()
    private val insets = ConcurrentHashMap<String, Pair<Int, Int>>()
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
        supportsAdInterception = true, // uBlock Origin installed in runtime() (step 4)
        supportsWeb3Eip1193Bridge = false // step 8
    )

    override fun updatePolicy(policy: EngineRuntimePolicy) {
        val changed = this.policy.desktopModeEnabled != policy.desktopModeEnabled
        this.policy = policy
        if (changed) {
            tabs.keys.toList().forEach { applyDesktopMode(it) }
        }
    }

    /**
     * Desktop View switches the user agent and the viewport for this tab's session.
     * The page reloads so the server sends the desktop layout.
     */
    private fun applyDesktopMode(tabId: String, reloadAfter: Boolean = true) {
        val handle = tabs[tabId] ?: return
        val desktop = policy.desktopModeEnabled
        handle.session.settings.setUserAgentMode(
            if (desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        )
        handle.session.settings.setViewportMode(
            if (desktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        )
        if (reloadAfter) handle.session.reload()
    }

    override fun getOrCreateTabView(tabId: String, isPrivate: Boolean, initialUrl: String?): View {
        tabs[tabId]?.let { return it.container }

        val session = GeckoSession(
            GeckoSessionSettings.Builder().usePrivateMode(isPrivate).build()
        )
        val view = GeckoView(context)
        val container = FrameLayout(context).apply {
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
        }

        attachDelegates(session, tabId, isPrivate)
        session.open(runtime(context))
        view.setSession(session)

        tabs[tabId] = TabHandle(session, view, container, isPrivate)
        applyDesktopMode(tabId, reloadAfter = false)
        applyInsets(tabId)
        updateState(tabId) { it.copy(tabId = tabId, url = initialUrl.orEmpty()) }

        if (!initialUrl.isNullOrBlank()) {
            session.loadUri(initialUrl)
        }
        return container
    }

    override fun updateVisibleBarInsets(tabId: String, topDp: Int, bottomDp: Int) {
        insets[tabId] = topDp.coerceIn(0, 120) to bottomDp.coerceIn(0, 140)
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
        tabs[tabId]?.session?.loadUri(url)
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

    // ---- Later steps (not implemented yet) ----
    override fun findInPage(tabId: String, query: String, forward: Boolean) = Unit
    override fun clearFindInPage(tabId: String) = Unit
    override fun scanActivePageMedia(tabId: String) = Unit
    override fun clearMediaForTab(tabId: String) = Unit
    override fun closePopupWebView() {
        _activePopupWebView.value = null
    }
    override fun resolveDAppRequest(tabId: String, requestId: String, resultJson: String?, errorMessage: String?) = Unit
    override fun captureThumbnail(tabId: String) = Unit
    override fun clearBrowsingCacheAndCookies(clearCookies: Boolean) = Unit

    override fun destroyTab(tabId: String) {
        val handle = tabs.remove(tabId) ?: return
        insets.remove(tabId)
        handle.view.releaseSession()
        handle.session.close()
        _tabStates.update { it - tabId }
    }

    override fun releaseAll() {
        tabs.keys.toList().forEach { destroyTab(it) }
        _activePopupWebView.value = null
    }

    // ---- internals ----

    private fun attachDelegates(session: GeckoSession, tabId: String, isPrivate: Boolean) {
        session.setProgressDelegate(object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                updateState(tabId) { it.copy(url = url, isLoading = true, progress = 0) }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                updateState(tabId) { it.copy(isLoading = false, progress = 100) }
                val state = _tabStates.value[tabId]
                if (success && state != null && state.url.isNotBlank()) {
                    callbacks.onPageCommittedHistory(tabId, isPrivate, state.url, state.title)
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                updateState(tabId) { it.copy(progress = progress) }
            }
        })

        session.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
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

        session.setContentDelegate(object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                updateState(tabId) { it.copy(title = title?.takeIf { t -> t.isNotBlank() } ?: it.title) }
            }

            // Responses Gecko cannot display (files, archives, video downloads) arrive here
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val url = response.uri
                val fileName = buildDownloadName(url, _tabStates.value[tabId]?.title.orEmpty())
                callbacks.onDownloadRequested(url, fileName, mimeForName(fileName))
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
    private fun buildDownloadName(url: String, pageTitle: String): String {
        val lastSegment = Uri.parse(url).lastPathSegment.orEmpty()
        val ext = when {
            url.contains("/XAPK/", ignoreCase = true) -> "xapk"
            lastSegment.substringAfterLast('.', "").isNotBlank() ->
                lastSegment.substringAfterLast('.').lowercase()
            url.contains("apk", ignoreCase = true) -> "apk"
            else -> "bin"
        }

        val fromTitle = pageTitle
            .split('|', '-', '–', '—')
            .first()
            .trim()
            .takeIf { it.isNotBlank() && !it.equals("New Tab", ignoreCase = true) }

        val fromToken = decodePackageToken(lastSegment)

        val base = (fromTitle ?: fromToken ?: URLUtil.guessFileName(url, null, null).substringBeforeLast('.'))
            .replace(Regex("[\\/:*?"<>|]"), "_")
            .replace(Regex("\s+"), " ")
            .take(80)
            .ifBlank { "download" }

        return "$base.$ext"
    }

    /** Returns the decoded text if the token is Base64 of a Java-style package name, else null. */
    private fun decodePackageToken(token: String): String? {
        if (token.length < 8) return null
        return try {
            val decoded = String(android.util.Base64.decode(token, android.util.Base64.DEFAULT), Charsets.UTF_8)
            if (Regex("^[a-z][a-z0-9_]*(\.[a-z0-9_]+)+$").matches(decoded)) decoded else null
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

    companion object {
        private const val GECKO_VERSION_SUMMARY = "162.0"

        @Volatile
        private var sRuntime: GeckoRuntime? = null

        /** Shows install status inside the app (no Logcat needed). Set by the latest adapter instance. */
        @Volatile
        private var statusListener: ((String) -> Unit)? = null

        private const val UBO_XPI_URL = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"

        /** GeckoRuntime can only be created once per process. */
        private fun runtime(context: Context): GeckoRuntime {
            return sRuntime ?: synchronized(this) {
                sRuntime ?: GeckoRuntime.create(context.applicationContext).also {
                    sRuntime = it
                    installUblockOrigin(it)
                }
            }
        }

        /**
         * Installs uBlock Origin from AMO once per runtime and enables it in private browsing.
         * Failure is logged and browsing continues.
         */
        private fun installUblockOrigin(runtime: GeckoRuntime) {
            runtime.webExtensionController.install(UBO_XPI_URL).accept(
                { extension ->
                    if (extension != null) {
                        runtime.webExtensionController
                            .setAllowedInPrivateBrowsing(extension, true)
                            .accept(
                                {
                                    android.util.Log.i("GeckoEngine", "uBlock Origin installed (private browsing enabled): ${extension.id}")
                                    statusListener?.invoke("uBlock Origin is active")
                                },
                                { error ->
                                    android.util.Log.w("GeckoEngine", "uBlock Origin private browsing enable failed", error)
                                    statusListener?.invoke("uBlock Origin is active (normal mode)")
                                }
                            )
                    } else {
                        android.util.Log.i("GeckoEngine", "uBlock Origin installed: null")
                        statusListener?.invoke("uBlock Origin is active")
                    }
                },
                { error ->
                    android.util.Log.w("GeckoEngine", "uBlock Origin install failed", error)
                    statusListener?.invoke("uBlock Origin not loaded: ${error?.message ?: "unknown error"}")
                }
            )
        }
    }
                           }
