package com.example.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

data class ExternalAppResolution(
    val appLabel: String,
    val launchIntent: Intent
)

sealed interface CustomSchemeResult {
    data class Launched(val label: String) : CustomSchemeResult
    data class FallbackWebUrl(val url: String) : CustomSchemeResult
    data class NotInstalled(val scheme: String) : CustomSchemeResult
    data object BlockedUnsafe : CustomSchemeResult
}

/**
 * Chrome-grade Android Deep Linking & App Link resolver.
 * - Handles custom URI schemes (tg://, market://, intent://, whatsapp://, mailto:, tel:, upi://, etc.)
 *   with intent:// browser_fallback_url fallback support.
 * - Detects installed native Android app handlers for universal web links (t.me, Play Store, YouTube, wa.me, etc.)
 *   filtering out web browsers so BeeSurf can show a clean confirmation prompt before switching apps.
 */
object ExternalAppLinkHelper {

    private val UNSAFE_SCHEMES = setOf("javascript", "file", "content", "data", "blob", "about")

    private val KNOWN_EXTERNAL_WEB_HOSTS = setOf(
        "t.me", "telegram.me", "telegram.dog",
        "play.google.com",
        "youtube.com", "m.youtube.com", "youtu.be", "music.youtube.com",
        "wa.me", "api.whatsapp.com", "chat.whatsapp.com",
        "open.spotify.com",
        "instagram.com", "www.instagram.com",
        "x.com", "twitter.com", "mobile.twitter.com",
        "reddit.com", "www.reddit.com",
        "maps.google.com", "goo.gl"
    )

    fun isCustomExternalScheme(url: String): Boolean {
        val scheme = runCatching { Uri.parse(url).scheme?.lowercase() }.getOrNull() ?: return false
        return scheme != "http" && scheme != "https" && scheme !in UNSAFE_SCHEMES
    }

    fun isUnsafeScheme(url: String): Boolean {
        val scheme = runCatching { Uri.parse(url).scheme?.lowercase() }.getOrNull() ?: return false
        return scheme in UNSAFE_SCHEMES
    }

    /**
     * Handles custom URI schemes (tg://, market://, intent://, whatsapp://, mailto:, tel:, upi://).
     */
    fun handleCustomScheme(context: Context, url: String): CustomSchemeResult {
        if (isUnsafeScheme(url)) return CustomSchemeResult.BlockedUnsafe
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return CustomSchemeResult.BlockedUnsafe
        val scheme = uri.scheme?.lowercase().orEmpty()

        return if (scheme == "intent") {
            handleIntentUri(context, url)
        } else {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val resolved = queryNonBrowserHandler(context, intent)
            if (resolved != null) {
                runCatching {
                    context.startActivity(intent)
                    CustomSchemeResult.Launched(resolved.appLabel)
                }.getOrElse {
                    CustomSchemeResult.NotInstalled(scheme)
                }
            } else {
                // Direct try for system handlers like mailto:, tel:, market: that may resolve without filter match
                val canLaunch = runCatching {
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (canLaunch) CustomSchemeResult.Launched(scheme) else CustomSchemeResult.NotInstalled(scheme)
            }
        }
    }

    private fun handleIntentUri(context: Context, intentUrl: String): CustomSchemeResult {
        val parsed = runCatching {
            Intent.parseUri(intentUrl, Intent.URI_INTENT_SCHEME)
        }.getOrNull() ?: return CustomSchemeResult.BlockedUnsafe

        // Security hardening: strip selector & non-browsable categories per Chromium best practices
        parsed.addCategory(Intent.CATEGORY_BROWSABLE)
        parsed.component = null
        parsed.selector = null
        parsed.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val fallbackUrl = parsed.getStringExtra("browser_fallback_url")

        val canLaunch = runCatching {
            val pm = context.packageManager
            val resolveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(parsed, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(parsed, PackageManager.MATCH_DEFAULT_ONLY)
            }
            if (resolveInfo != null && resolveInfo.activityInfo?.packageName != context.packageName) {
                context.startActivity(parsed)
                resolveInfo.loadLabel(pm)?.toString().orEmpty().ifBlank { "External App" }
            } else {
                null
            }
        }.getOrNull()

        if (canLaunch != null) {
            return CustomSchemeResult.Launched(canLaunch)
        }
        if (!fallbackUrl.isNullOrBlank() && UrlResolver.isSafeBrowsableUrl(fallbackUrl)) {
            return CustomSchemeResult.FallbackWebUrl(fallbackUrl)
        }
        val pkg = parsed.`package`
        if (!pkg.isNullOrBlank()) {
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val openedStore = runCatching {
                context.startActivity(marketIntent)
                true
            }.getOrDefault(false)
            if (openedStore) return CustomSchemeResult.Launched("Play Store")
        }
        return CustomSchemeResult.NotInstalled("intent")
    }

    /**
     * Checks whether an https:// URL belongs to a known native-app host (e.g., t.me, Play Store,
     * YouTube, WhatsApp) AND has a dedicated non-browser Android app installed on the device.
     */
    fun resolveExternalAppForWebUrl(context: Context, url: String): ExternalAppResolution? {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        val path = uri.path.orEmpty().lowercase()

        val isEligibleHost = when {
            host == "play.google.com" -> path.startsWith("/store/apps")
            host in KNOWN_EXTERNAL_WEB_HOSTS -> true
            else -> false
        }
        if (!isEligibleHost) return null

        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return queryNonBrowserHandler(context, viewIntent)
    }

    /**
     * Explicitly attempts to open any URL (web or custom scheme) in an installed native app
     * when the user taps "Open in App" in the long-press context menu.
     */
    fun openUrlInExternalApp(context: Context, url: String): Boolean {
        if (isCustomExternalScheme(url)) {
            return handleCustomScheme(context, url) is CustomSchemeResult.Launched
        }
        if (!UrlResolver.isSafeBrowsableUrl(url)) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val nativeApp = queryNonBrowserHandler(context, viewIntent)
        return if (nativeApp != null) {
            runCatching {
                context.startActivity(nativeApp.launchIntent)
                true
            }.getOrDefault(false)
        } else {
            runCatching {
                val chooser = Intent.createChooser(viewIntent, "Open with").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
    }

    private fun queryNonBrowserHandler(context: Context, targetIntent: Intent): ExternalAppResolution? {
        val pm = context.packageManager
        val genericBrowserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val browserPackages = queryActivitiesCompat(pm, genericBrowserIntent)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()

        val handlers = queryActivitiesCompat(pm, targetIntent)
        val nonBrowser = handlers.firstOrNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@firstOrNull false
            pkg != context.packageName && pkg !in browserPackages && pkg != "android"
        } ?: return null

        val pkg = nonBrowser.activityInfo.packageName
        val label = runCatching { nonBrowser.loadLabel(pm)?.toString() }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: pkg
        val explicitIntent = Intent(targetIntent).apply {
            `package` = pkg
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return ExternalAppResolution(appLabel = label, launchIntent = explicitIntent)
    }

    private fun queryActivitiesCompat(
        pm: PackageManager,
        intent: Intent
    ) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(
            intent,
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
        )
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
    }
}
