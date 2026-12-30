package com.example.engine

import android.content.Context
import android.view.View
import android.view.ViewGroup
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
        supportsAdInterception = false, // enabled in step 4 (uBlock Origin)
        supportsWeb3Eip1193Bridge = false // step 8
    )

    override fun updatePolicy(policy: EngineRuntimePolicy) {
        this.policy = policy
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
                val fileName = URLUtil.guessFileName(url, null, null)
                callbacks.onDownloadRequested(url, fileName, "application/octet-stream")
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

    companion object {
        private const val GECKO_VERSION_SUMMARY = "162.0"

        @Volatile
        private var sRuntime: GeckoRuntime? = null

        /** GeckoRuntime can only be created once per process. */
        private fun runtime(context: Context): GeckoRuntime {
            return sRuntime ?: synchronized(this) {
                sRuntime ?: GeckoRuntime.create(context.applicationContext).also { sRuntime = it }
            }
        }
    }
}
