package com.example.engine

import android.content.Intent
import android.net.Uri
import android.view.View
import com.example.data.db.ExtensionEntity
import com.example.data.prefs.SearchEngineOption
import kotlinx.coroutines.flow.StateFlow
import java.net.URLEncoder

data class EngineCapabilities(
    val engineId: String,
    val displayName: String,
    val versionSummary: String,
    val isNativeMisesChromium: Boolean,
    val supportsNativeCrxBackgroundWorkers: Boolean,
    val supportsContentScriptExtensions: Boolean,
    val supportsHardwareAcceleration: Boolean,
    val supportsAdInterception: Boolean,
    val supportsWeb3Eip1193Bridge: Boolean
)

data class TabRenderState(
    val tabId: String,
    val url: String = "",
    val title: String = "New Tab",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSecureHttps: Boolean = true,
    val blockedCountOnPage: Int = 0,
    val thumbnailPath: String? = null,
    val isPageLight: Boolean? = null,
    val pageBackgroundColorArgb: Int? = null
)

data class DetectedMediaResource(
    val id: String,
    val url: String,
    val title: String,
    val format: String,
    val qualityLabel: String,
    val mimeType: String,
    val isDrmProtected: Boolean = false,
    val sourcePageHost: String = "",
    val detectedAt: Long = System.currentTimeMillis(),
    val sizeBytes: Long = -1L,
    val isEstimatedSize: Boolean = false,
    val resolutionLabel: String? = null,
    val videoHeight: Int = 0,
    val durationSeconds: Double = 0.0,
    val segmentCount: Int = 0,
    val isHlsPlaylist: Boolean = false,
    val isSmallPreview: Boolean = false,
    val refererUrl: String = "",
    val userAgent: String = "",
    val cookieHeader: String = "",
    val audioTrackUrl: String? = null
)

data class DAppBridgeRequest(
    val requestId: String,
    val tabId: String,
    val originHost: String,
    val method: String,
    val payloadPreview: String
)

data class PopupWebViewState(
    val id: String,
    val webView: View,
    val url: String = "",
    val title: String = "Verification"
)

data class EngineRuntimePolicy(
    val adBlockerEnabled: Boolean = true,
    val httpsOnlyEnabled: Boolean = true,
    val doNotTrackEnabled: Boolean = true,
    val blockThirdPartyCookies: Boolean = false,
    val autoDetectMedia: Boolean = true,
    val dappInjectionEnabled: Boolean = true,
    val activeEvmChainIdHex: String = "0x1",
    val activeEvmAddress: String? = null,
    val darkModePreferred: Boolean = true,
    val desktopModeEnabled: Boolean = false,
    val enabledContentExtensions: List<ExtensionEntity> = emptyList(),
    val autoCaptchaEnabled: Boolean = true,
    val geminiApiKey: String = "",
    val geminiModelName: String = "gemini-3.5-flash-lite",
    val captchaSolverApiKey: String = ""
)

enum class WebLongPressHitType {
    LINK,
    IMAGE,
    IMAGE_LINK
}

data class WebLongPressTarget(
    val linkUrl: String? = null,
    val linkText: String? = null,
    val imageUrl: String? = null,
    val hitType: WebLongPressHitType
) {
    val displayUrl: String
        get() = linkUrl?.takeIf { it.isNotBlank() } ?: imageUrl.orEmpty()
}

data class PendingExternalAppPrompt(
    val tabId: String,
    val url: String,
    val appLabel: String,
    val launchIntent: Intent
)

data class PendingPopupPrompt(val url: String, val isPrivate: Boolean)

interface BrowserEngineCallbacks {
    fun onPopupConfirmRequested(url: String, isPrivate: Boolean) {}
    fun onTabStateUpdated(state: TabRenderState)
    fun onPageCommittedHistory(tabId: String, isPrivate: Boolean, url: String, title: String)
    fun onAdBlocked(tabId: String, ruleId: Long, host: String)
    fun onMediaDetected(tabId: String, resource: DetectedMediaResource)
    fun onMediaClearedForTab(tabId: String)
    fun onDownloadRequested(url: String, suggestedFileName: String, mimeType: String)
    fun onDAppRequest(request: DAppBridgeRequest)
    fun onScrollDirectionChanged(tabId: String, dy: Int, scrollY: Int) {}
    fun onWebLongPress(tabId: String, target: WebLongPressTarget) {}
    fun onExternalAppPromptRequested(prompt: PendingExternalAppPrompt) {}
    fun onOpenInNewTabRequested(url: String, isPrivate: Boolean) {}
    fun onEngineNotice(message: String) {}
}

/**
 * Engine-agnostic contract allowing BeeSurf to swap between AndroidWebViewEngineAdapter
 * and a future compiled native MisesChromiumEngineAdapter without rewriting UI or ViewModels.
 */
interface BrowserEngineProvider {
    val capabilities: EngineCapabilities
    val tabStates: StateFlow<Map<String, TabRenderState>>
    val activePopupWebView: StateFlow<PopupWebViewState?>

    fun updatePolicy(policy: EngineRuntimePolicy)
    fun getOrCreateTabView(tabId: String, isPrivate: Boolean, initialUrl: String?): View
    fun loadUrl(tabId: String, url: String)
    fun loadUrlBypassingExternalApp(tabId: String, url: String)
    fun goBack(tabId: String)
    fun goForward(tabId: String)
    fun reload(tabId: String)
    fun stopLoading(tabId: String)
    fun findInPage(tabId: String, query: String, forward: Boolean)
    fun clearFindInPage(tabId: String)
    fun setTabDesktopMode(tabId: String, desktop: Boolean) {}
    fun updateVisibleBarInsets(tabId: String, topDp: Int, bottomDp: Int)
    fun scanActivePageMedia(tabId: String)
    fun clearMediaForTab(tabId: String)
    fun closePopupWebView()
    fun resolveDAppRequest(tabId: String, requestId: String, resultJson: String?, errorMessage: String?)
    fun captureThumbnail(tabId: String)
    fun destroyTab(tabId: String)
    fun clearBrowsingCacheAndCookies(clearCookies: Boolean)
    fun releaseAll()
}

object UrlResolver {
    private val domainPattern = Regex(
        "^(?:[a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,}(?::\\d+)?(?:/.*)?$"
    )
    private val ipv4Pattern = Regex(
        "^\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d+)?(?:/.*)?$"
    )

    fun resolveInput(
        rawInput: String,
        searchEngine: SearchEngineOption,
        httpsOnly: Boolean
    ): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "about:blank"

        // Reject unsafe schemes explicitly
        val lower = trimmed.lowercase()
        // Firefox add-on pages open directly, not as a web search
        if (lower.startsWith("moz-extension://")) return trimmed
        if (lower.startsWith("javascript:") || lower.startsWith("file:") || lower.startsWith("content:")) {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            return searchEngine.queryTemplate.format(encoded)
        }

        if (lower.startsWith("https://")) {
            return trimmed
        }
        if (lower.startsWith("http://")) {
            val hostPart = trimmed.removePrefix("http://").substringBefore('/').substringBefore(':')
            return if (httpsOnly && !isLocalNetworkHost(hostPart)) "https://${trimmed.removePrefix("http://")}" else trimmed
        }

        if (!trimmed.contains(" ") && (domainPattern.matches(trimmed) || ipv4Pattern.matches(trimmed) || lower.startsWith("localhost"))) {
            val hostPart = trimmed.substringBefore('/').substringBefore(':')
            val useHttps = httpsOnly && !lower.startsWith("localhost") && !isLocalNetworkHost(hostPart)
            val scheme = if (useHttps) "https://" else "http://"
            return "$scheme$trimmed"
        }

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return searchEngine.queryTemplate.format(encoded)
    }

    fun extractDisplayHost(url: String): String {
        if (url.isBlank() || url == "about:blank") return ""
        return try {
            val uri = Uri.parse(url)
            (uri.host ?: url).removePrefix("www.")
        } catch (_: Exception) {
            url
        }
    }

    fun isSafeBrowsableUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("https://") || lower.startsWith("http://") || lower == "about:blank"
    }
}

/**
 * True for IP literals, private/loopback ranges and local-network names (.local, .lan, single-label
 * hosts). Such servers (BDIX/FTP/router pages) usually serve plain HTTP only, so HTTPS upgrade must skip them.
 */
fun isLocalNetworkHost(rawHost: String?): Boolean {
    val host = rawHost?.trim()?.lowercase()?.removePrefix("[")?.removeSuffix("]") ?: return false
    if (host.isEmpty()) return false
    if (host == "localhost" || host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home.arpa")) return true
    if (!host.contains('.') && !host.contains(':')) return true
    val parts = host.split('.')
    if (parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.all { it.isDigit() } && p.toIntOrNull()?.let { it in 0..255 } == true }) {
        val a = parts[0].toInt()
        val b = parts[1].toInt()
        return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) ||
            (a == 169 && b == 254) || (a == 100 && b in 64..127)
    }
    if (host.contains(':')) return host == "::1" || host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80")
    return false
}
