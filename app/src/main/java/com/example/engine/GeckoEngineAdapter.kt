package com.example.engine

import android.content.Context
import android.view.View
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import java.util.concurrent.ConcurrentHashMap

/**
 * GeckoView (Firefox engine) implementation of [BrowserEngineProvider].
 *
 * Step 1 scope: one GeckoSession per tab, page loading, back/forward/reload/stop,
 * and tab state (url, title, progress, loading, canGoBack/canGoForward).
 * Every other method is a documented no-op for now and is implemented in later steps
 * (see docs/geckoview_migration_plan.md). The ViewModel can call all of them safely.
 */
class GeckoEngineAdapter(
    private val context: Context,
    private val callbacks: BrowserEngineCallbacks
) : BrowserEngineProvider {

    private class TabHandle(
        val session: GeckoSession,
        val view: GeckoView,
        val isPrivate: Boolean
    )

    private val tabs = ConcurrentHashMap<String, TabHandle>()
    private var policy: EngineRuntimePolicy = EngineRuntimePolicy()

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
        // Stored now; applied per step (HTTPS-only, DNT, UA, dark mode, DoH) in later steps.
        this.policy = policy
    }

    override fun getOrCreateTabView(tabId: String, isPrivate: Boolean, initialUrl: String?): View {
        tabs[tabId]?.let { return it.view }

        val session = GeckoSession(
            GeckoSessionSettings.Builder().usePrivateMode(isPrivate).build()
        )
        val view = GeckoView(context)

        attachDelegates(session, tabId, isPrivate)
        session.open(runtime(context))
        view.setSession(session)

        tabs[tabId] = TabHandle(session, view, isPrivate)
        updateState(tabId) { it.copy(tabId = tabId, url = initialUrl.orEmpty()) }

        if (!initialUrl.isNullOrBlank()) {
            session.loadUri(initialUrl)
        }
        return view
    }

    override fun loadUrl(tabId: String, url: String) {
        tabs[tabId]?.session?.loadUri(url)
    }

    override fun loadUrlBypassingExternalApp(tabId: String, url: String) {
        // External-app interception is not implemented yet; same as loadUrl for now.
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

    // ---- Step 5-7 (not implemented yet) ----
    override fun findInPage(tabId: String, query: String, forward: Boolean) = Unit
    override fun clearFindInPage(tabId: String) = Unit
    override fun updateVisibleBarInsets(tabId: String, topDp: Int, bottomDp: Int) = Unit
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
        })

        session.setContentDelegate(object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                updateState(tabId) { it.copy(title = title?.takeIf { t -> t.isNotBlank() } ?: it.title) }
            }
        })
    }

    private fun updateState(tabId: String, transform: (TabRenderState) -> TabRenderState) {
        _tabStates.update { current ->
            val old = current[tabId] ?: TabRenderState(tabId = tabId)
            val next = transform(old)
            current + (tabId to next)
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
