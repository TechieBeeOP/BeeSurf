package com.example.extensions.gecko

import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension

/**
 * UI-friendly snapshot of a real GeckoView [WebExtension] installed in [org.mozilla.geckoview.GeckoRuntime].
 */
data class GeckoAddonItem(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val creatorName: String = "",
    val homepageUrl: String? = null,
    val amoListingUrl: String? = null,
    val optionsPageUrl: String? = null,
    val baseUrl: String? = null,
    val isEnabled: Boolean = true,
    val allowedInPrivateBrowsing: Boolean = false,
    val requiredPermissions: List<String> = emptyList(),
    val requiredOrigins: List<String> = emptyList(),
    val isRecommended: Boolean = false,
    val averageRating: Double = 0.0,
    val reviewCount: Int = 0,
    val isBuiltIn: Boolean = false,
    val hasAction: Boolean = false,
    val updateDate: String? = null,
    val extensionRef: WebExtension? = null
)

/**
 * Metadata item returned from the official Mozilla Add-ons (AMO) API v5.
 */
data class AmoAddonCatalogItem(
    val id: Long,
    val slug: String,
    val guid: String,
    val name: String,
    val summary: String,
    val version: String,
    val authorName: String,
    val averageDailyUsers: Long,
    val averageRating: Double,
    val reviewCount: Int,
    val iconUrl: String?,
    val xpiDownloadUrl: String,
    val amoPageUrl: String,
    val isRecommended: Boolean,
    val lastUpdated: String
)

/**
 * Represents a live permission confirmation prompt requested by GeckoView's
 * [org.mozilla.geckoview.WebExtensionController.PromptDelegate] before installing an add-on.
 */
data class PendingAddonInstallPrompt(
    val addonId: String,
    val name: String,
    val version: String,
    val creatorName: String,
    val permissions: List<String>,
    val origins: List<String>,
    val dataCollectionPermissions: List<String>,
    val defaultAllowPrivateBrowsing: Boolean = false
)

/**
 * Active WebExtension popup window (e.g. MetaMask wallet popup or uBlock Origin dashboard)
 * backed by a live GeckoSession created by [WebExtension.ActionDelegate.onOpenPopup].
 */
data class GeckoAddonPopupState(
    val addonId: String,
    val name: String,
    val session: GeckoSession,
    val popupUrl: String? = null
)
