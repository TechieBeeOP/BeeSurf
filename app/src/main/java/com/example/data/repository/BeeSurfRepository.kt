package com.example.data.repository

import com.example.data.db.BeeSurfDatabase
import com.example.data.db.BookmarkEntity
import com.example.data.db.ClosedTabEntity
import com.example.data.db.DownloadEntity
import com.example.data.db.ExtensionEntity
import com.example.data.db.FilterRuleEntity
import com.example.data.db.HistoryEntity
import com.example.data.db.SitePermissionEntity
import com.example.data.db.SpeedDialEntity
import com.example.data.db.TabEntity
import com.example.data.prefs.UserPreferences
import com.example.data.prefs.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

class BeeSurfRepository(
    private val db: BeeSurfDatabase,
    val preferences: UserPreferencesRepository
) {
    val tabs: Flow<List<TabEntity>> = db.tabDao().observeAllTabs()
    val closedTabs: Flow<List<ClosedTabEntity>> = db.tabDao().observeClosedTabs()
    val speedDial: Flow<List<SpeedDialEntity>> = db.speedDialDao().observeSpeedDial()
    val bookmarks: Flow<List<BookmarkEntity>> = db.bookmarkDao().observeBookmarks()
    val history: Flow<List<HistoryEntity>> = db.historyDao().observeHistory()
    val downloads: Flow<List<DownloadEntity>> = db.downloadDao().observeDownloads()
    val extensions: Flow<List<ExtensionEntity>> = db.extensionDao().observeExtensions()
    val filterRules: Flow<List<FilterRuleEntity>> = db.filterRuleDao().observeRules()
    val sitePermissions: Flow<List<SitePermissionEntity>> = db.sitePermissionDao().observePermissions()

    suspend fun seedDefaultsIfEmpty() {
        // Default Speed Dial shortcuts permanently removed so fresh installs start clean.
        if (db.filterRuleDao().count() == 0) {
            db.filterRuleDao().insertAll(defaultAdFilterRules())
        }
    }

    // Tabs
    suspend fun getAllTabsOnce(): List<TabEntity> = db.tabDao().getAllTabsOnce()
    suspend fun upsertTab(tab: TabEntity) = db.tabDao().upsertTab(tab)
    suspend fun upsertTabs(tabs: List<TabEntity>) = db.tabDao().upsertTabs(tabs)
    suspend fun deleteTab(tabId: String) = db.tabDao().deleteTab(tabId)
    suspend fun deleteAllPrivateTabs() = db.tabDao().deleteAllPrivateTabs()
    suspend fun recordClosedTab(url: String, title: String) {
        if (url.isNotBlank() && url != "about:blank") {
            db.tabDao().insertClosedTab(ClosedTabEntity(url = url, title = title.ifBlank { url }))
        }
    }
    suspend fun consumeClosedTab(id: Long) = db.tabDao().deleteClosedTab(id)
    suspend fun clearClosedTabs() = db.tabDao().clearClosedTabs()

    // Speed Dial
    suspend fun addSpeedDial(title: String, url: String, iconKey: String, sortOrder: Int) {
        db.speedDialDao().insert(SpeedDialEntity(title = title, url = url, iconKey = iconKey, sortOrder = sortOrder))
    }
    suspend fun updateSpeedDial(item: SpeedDialEntity) = db.speedDialDao().update(item)
    suspend fun deleteSpeedDial(id: Long) = db.speedDialDao().deleteById(id)

    // Bookmarks
    suspend fun toggleBookmark(title: String, url: String): Boolean {
        val existing = db.bookmarkDao().findByUrl(url)
        return if (existing != null) {
            db.bookmarkDao().deleteById(existing.id)
            false
        } else {
            db.bookmarkDao().insert(BookmarkEntity(title = title.ifBlank { url }, url = url))
            true
        }
    }
    suspend fun addBookmark(title: String, url: String, folder: String = "General") {
        db.bookmarkDao().insert(BookmarkEntity(title = title, url = url, folder = folder))
    }
    suspend fun deleteBookmark(id: Long) = db.bookmarkDao().deleteById(id)

    // History
    suspend fun recordHistory(title: String, url: String) {
        if (url.startsWith("http://") || url.startsWith("https://")) {
            db.historyDao().insert(HistoryEntity(title = title.ifBlank { url }, url = url))
        }
    }
    suspend fun deleteHistoryItem(id: Long) = db.historyDao().deleteById(id)
    suspend fun clearHistory() = db.historyDao().clearAll()

    // Downloads
    suspend fun upsertDownload(download: DownloadEntity) = db.downloadDao().upsert(download)
    suspend fun getDownload(id: String): DownloadEntity? = db.downloadDao().getById(id)
    suspend fun deleteDownload(id: String) = db.downloadDao().deleteById(id)

    // Extensions
    suspend fun upsertExtension(extension: ExtensionEntity) = db.extensionDao().upsert(extension)
    suspend fun setExtensionEnabled(id: String, enabled: Boolean) = db.extensionDao().setEnabled(id, enabled)
    suspend fun setExtensionPinned(id: String, pinned: Boolean) = db.extensionDao().setPinned(id, pinned)
    suspend fun deleteExtension(id: String) = db.extensionDao().deleteById(id)

    // Filter rules & Site permissions
    suspend fun addFilterRule(pattern: String, category: String) {
        val cleaned = pattern.trim().lowercase()
        if (cleaned.isNotEmpty()) {
            db.filterRuleDao().insert(FilterRuleEntity(pattern = cleaned, category = category))
        }
    }
    suspend fun setFilterRuleEnabled(id: Long, enabled: Boolean) = db.filterRuleDao().setEnabled(id, enabled)
    suspend fun incrementFilterHit(id: Long) = db.filterRuleDao().incrementHit(id)
    suspend fun deleteFilterRule(id: Long) = db.filterRuleDao().deleteById(id)

    suspend fun getSitePermission(host: String): SitePermissionEntity? = db.sitePermissionDao().getForHost(host)
    suspend fun upsertSitePermission(permission: SitePermissionEntity) = db.sitePermissionDao().upsert(permission)
    suspend fun deleteSitePermission(host: String) = db.sitePermissionDao().deleteByHost(host)

    data class BackupImportSummary(
        val bookmarksRestored: Int,
        val speedDialRestored: Int,
        val historyRestored: Int,
        val tabsRestored: Int,
        val avatarRestored: Boolean,
        val wallpaperRestored: Boolean,
        val cookies: JSONArray?
    )

    private fun encodeUriImageToBase64(context: android.content.Context, uriStr: String, maxDim: Int, quality: Int): String? {
        if (uriStr.isBlank()) return null
        return try {
            val uri = android.net.Uri.parse(uriStr)
            val stream = if (uri.scheme == "file" && uri.path != null) {
                java.io.FileInputStream(uri.path!!)
            } else {
                context.contentResolver.openInputStream(uri)
            } ?: return null
            val rawBmp = stream.use { android.graphics.BitmapFactory.decodeStream(it) } ?: return null
            val maxSide = maxOf(rawBmp.width, rawBmp.height).coerceAtLeast(1)
            val scale = if (maxSide > maxDim) maxDim.toFloat() / maxSide.toFloat() else 1f
            val bmp = if (scale < 1f) {
                android.graphics.Bitmap.createScaledBitmap(
                    rawBmp,
                    (rawBmp.width * scale).toInt().coerceAtLeast(1),
                    (rawBmp.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else rawBmp
            val baos = java.io.ByteArrayOutputStream()
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, baos)
            if (bmp !== rawBmp) rawBmp.recycle()
            bmp.recycle()
            android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeBase64ToFileUri(context: android.content.Context, base64: String, fileName: String): String? {
        if (base64.isBlank()) return null
        return try {
            val bytes = android.util.Base64.decode(base64, android.util.Base64.NO_WRAP)
            val outFile = java.io.File(context.filesDir, fileName)
            outFile.writeBytes(bytes)
            android.net.Uri.fromFile(outFile).toString()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Exports full browser backup: all settings, avatar photo, custom wallpaper, bookmarks,
     * speed dial, history (last 500), open non-private tabs, and optional encrypted login cookies.
     * Strictly excludes Web3 wallet keys and PINs.
     */
    suspend fun exportLocalBackupJson(
        cookies: JSONArray? = null,
        passphrase: String? = null,
        context: android.content.Context? = null
    ): String {
        val prefs: UserPreferences = preferences.preferencesFlow.first()
        val dialItems = speedDial.first()
        val bookmarkItems = bookmarks.first()
        val historyItems = history.first().take(500)
        val tabItems = getAllTabsOnce().filterNot { it.isPrivate }

        val avatarB64 = if (context != null) encodeUriImageToBase64(context, prefs.profileAvatarUri, 512, 85) else null
        val wallpaperB64 = if (context != null) encodeUriImageToBase64(context, prefs.customWallpaperUri, 1600, 82) else null

        val root = JSONObject().apply {
            put("app", "BeeSurf")
            put("schemaVersion", 3)
            put("exportedAt", System.currentTimeMillis())
            put("profile", JSONObject().apply {
                put("profileName", prefs.profileName)
                put("glassTranslucency", prefs.glassTranslucency.toDouble())
                put("glassBlurDp", prefs.glassBlurDp.toDouble())
                put("glassReflection", prefs.glassReflection.toDouble())
                put("themeModeId", prefs.themeModeId)
                put("accentColorId", prefs.accentColorId)
                put("wallpaperId", prefs.wallpaperId)
                put("searchEngineId", prefs.searchEngineId)
                put("speedDialLayout", prefs.speedDialLayout)
                put("showGreetingWidget", prefs.showGreetingWidget)
                put("showSpeedDialWidget", prefs.showSpeedDialWidget)
                put("adBlockerEnabled", prefs.adBlockerEnabled)
                put("httpsOnlyEnabled", prefs.httpsOnlyEnabled)
                put("doNotTrackEnabled", prefs.doNotTrackEnabled)
                put("blockThirdPartyCookies", prefs.blockThirdPartyCookies)
                put("dohProviderId", prefs.dohProviderId)
                put("wifiOnlyDownloads", prefs.wifiOnlyDownloads)
                put("autoDetectMedia", prefs.autoDetectMedia)
                put("desktopModeEnabled", prefs.desktopModeEnabled)
                put("maxConcurrentDownloads", prefs.maxConcurrentDownloads)
                put("downloadPartsPerFile", prefs.downloadPartsPerFile)
                put("speedLimitEnabled", prefs.speedLimitEnabled)
                put("speedLimitKbPerSec", prefs.speedLimitKbPerSec)
                put("applySpeedLimitToAll", prefs.applySpeedLimitToAll)
                put("autoCaptchaEnabled", prefs.autoCaptchaEnabled)
                put("browserMenuOrderCsv", prefs.browserMenuOrderCsv)
                put("browserMenuHiddenCsv", prefs.browserMenuHiddenCsv)
                if (!avatarB64.isNullOrBlank()) put("avatarBase64", avatarB64)
                if (!wallpaperB64.isNullOrBlank()) put("customWallpaperBase64", wallpaperB64)
            })
            put("speedDial", JSONArray().apply {
                dialItems.forEach { item ->
                    put(JSONObject().apply {
                        put("title", item.title)
                        put("url", item.url)
                        put("iconKey", item.iconKey)
                        put("sortOrder", item.sortOrder)
                    })
                }
            })
            put("bookmarks", JSONArray().apply {
                bookmarkItems.forEach { bm ->
                    put(JSONObject().apply {
                        put("title", bm.title)
                        put("url", bm.url)
                        put("folder", bm.folder)
                    })
                }
            })
            put("history", JSONArray().apply {
                historyItems.forEach { h ->
                    put(JSONObject().apply {
                        put("title", h.title)
                        put("url", h.url)
                    })
                }
            })
            put("tabs", JSONArray().apply {
                tabItems.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("url", t.url)
                        put("sortOrder", t.sortOrder)
                    })
                }
            })
            if (cookies != null) {
                put("cookies", cookies)
            }
        }
        val plain = root.toString(2)
        return if (!passphrase.isNullOrBlank()) {
            BackupCrypto.encryptJson(plain, passphrase)
        } else {
            plain
        }
    }

    suspend fun importLocalBackupJson(
        rawJson: String,
        passphrase: String? = null,
        context: android.content.Context? = null
    ): BackupImportSummary {
        val decodedJson = if (BackupCrypto.isEncryptedEnvelope(rawJson)) {
            if (passphrase.isNullOrBlank()) {
                throw IllegalArgumentException("Passphrase required for encrypted backup")
            }
            try {
                BackupCrypto.decryptEnvelope(rawJson, passphrase)
            } catch (_: Exception) {
                throw IllegalArgumentException("Wrong passphrase or corrupted backup file")
            }
        } else {
            rawJson
        }

        val root = JSONObject(decodedJson)
        if (root.optString("app") != "BeeSurf") {
            throw IllegalArgumentException("File is not a valid BeeSurf backup")
        }
        var bookmarksRestored = 0
        var speedDialRestored = 0
        var historyRestored = 0
        var tabsRestored = 0
        var avatarRestored = false
        var wallpaperRestored = false

        root.optJSONObject("profile")?.let { profile ->
            profile.optString("profileName").takeIf { it.isNotBlank() }?.let { preferences.updateProfileName(it) }
            if (profile.has("glassTranslucency")) preferences.updateGlassTranslucency(profile.optDouble("glassTranslucency", 0.42).toFloat())
            if (profile.has("glassBlurDp")) preferences.updateGlassBlurDp(profile.optDouble("glassBlurDp", 20.0).toFloat())
            if (profile.has("glassReflection")) preferences.updateGlassReflection(profile.optDouble("glassReflection", 0.22).toFloat())
            profile.optString("themeModeId").takeIf { it.isNotBlank() }?.let { preferences.updateThemeMode(it) }
            profile.optString("accentColorId").takeIf { it.isNotBlank() }?.let { preferences.updateAccentColor(it) }
            profile.optString("searchEngineId").takeIf { it.isNotBlank() }?.let { preferences.updateSearchEngine(it) }
            profile.optString("speedDialLayout").takeIf { it.isNotBlank() }?.let { preferences.updateSpeedDialLayout(it) }
            if (profile.has("showGreetingWidget")) preferences.updateShowGreetingWidget(profile.optBoolean("showGreetingWidget", true))
            if (profile.has("showSpeedDialWidget")) preferences.updateShowSpeedDialWidget(profile.optBoolean("showSpeedDialWidget", true))
            if (profile.has("adBlockerEnabled")) preferences.updateAdBlockerEnabled(profile.optBoolean("adBlockerEnabled", true))
            if (profile.has("httpsOnlyEnabled")) preferences.updateHttpsOnlyEnabled(profile.optBoolean("httpsOnlyEnabled", true))
            if (profile.has("doNotTrackEnabled")) preferences.updateDoNotTrackEnabled(profile.optBoolean("doNotTrackEnabled", true))
            if (profile.has("blockThirdPartyCookies")) preferences.updateBlockThirdPartyCookies(profile.optBoolean("blockThirdPartyCookies", false))
            profile.optString("dohProviderId").takeIf { it.isNotBlank() }?.let { preferences.updateDohProvider(it) }
            if (profile.has("wifiOnlyDownloads")) preferences.updateWifiOnlyDownloads(profile.optBoolean("wifiOnlyDownloads", false))
            if (profile.has("autoDetectMedia")) preferences.updateAutoDetectMedia(profile.optBoolean("autoDetectMedia", true))
            if (profile.has("desktopModeEnabled")) preferences.updateDesktopModeEnabled(profile.optBoolean("desktopModeEnabled", false))
            if (profile.has("maxConcurrentDownloads")) preferences.updateMaxConcurrentDownloads(profile.optInt("maxConcurrentDownloads", 2))
            if (profile.has("downloadPartsPerFile")) preferences.updateDownloadPartsPerFile(profile.optInt("downloadPartsPerFile", 8))
            if (profile.has("speedLimitEnabled")) preferences.updateSpeedLimitEnabled(profile.optBoolean("speedLimitEnabled", false))
            if (profile.has("speedLimitKbPerSec")) preferences.updateSpeedLimitKbPerSec(profile.optInt("speedLimitKbPerSec", 512))
            if (profile.has("applySpeedLimitToAll")) preferences.updateApplySpeedLimitToAll(profile.optBoolean("applySpeedLimitToAll", true))
            if (profile.has("autoCaptchaEnabled")) preferences.updateAutoCaptchaEnabled(profile.optBoolean("autoCaptchaEnabled", true))
            if (profile.has("browserMenuOrderCsv")) preferences.updateBrowserMenuOrderCsv(profile.optString("browserMenuOrderCsv"))
            if (profile.has("browserMenuHiddenCsv")) preferences.updateBrowserMenuHiddenCsv(profile.optString("browserMenuHiddenCsv"))

            if (context != null) {
                val avatarB64 = profile.optString("avatarBase64")
                if (avatarB64.isNotBlank()) {
                    decodeBase64ToFileUri(context, avatarB64, "restored_avatar.jpg")?.let {
                        preferences.updateProfileAvatarUri(it)
                        avatarRestored = true
                    }
                }
                val wpId = profile.optString("wallpaperId")
                val wpB64 = profile.optString("customWallpaperBase64")
                if (wpB64.isNotBlank()) {
                    decodeBase64ToFileUri(context, wpB64, "restored_wallpaper.jpg")?.let {
                        preferences.updateWallpaper(wpId.ifBlank { "CUSTOM_URI" }, it)
                        wallpaperRestored = true
                    }
                } else if (wpId.isNotBlank()) {
                    preferences.updateWallpaper(wpId)
                }
            } else if (profile.optString("wallpaperId").isNotBlank()) {
                preferences.updateWallpaper(profile.optString("wallpaperId"))
            }
        }

        val existingDialUrls = speedDial.first().map { it.url.trim().lowercase() }.toMutableSet()
        root.optJSONArray("speedDial")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                if ((url.startsWith("http://") || url.startsWith("https://")) && existingDialUrls.add(url.lowercase())) {
                    addSpeedDial(
                        title = obj.optString("title").ifBlank { url },
                        url = url,
                        iconKey = obj.optString("iconKey").ifBlank { "globe" },
                        sortOrder = obj.optInt("sortOrder", i)
                    )
                    speedDialRestored++
                }
            }
        }

        val existingBookmarkUrls = bookmarks.first().map { it.url.trim().lowercase() }.toMutableSet()
        root.optJSONArray("bookmarks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                if ((url.startsWith("http://") || url.startsWith("https://")) && existingBookmarkUrls.add(url.lowercase())) {
                    addBookmark(
                        title = obj.optString("title").ifBlank { url },
                        url = url,
                        folder = obj.optString("folder").ifBlank { "Imported" }
                    )
                    bookmarksRestored++
                }
            }
        }

        val existingHistoryUrls = history.first().map { it.url.trim().lowercase() }.toMutableSet()
        root.optJSONArray("history")?.let { arr ->
            for (i in arr.length() - 1 downTo 0) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                if ((url.startsWith("http://") || url.startsWith("https://")) && existingHistoryUrls.add(url.lowercase())) {
                    recordHistory(
                        title = obj.optString("title").ifBlank { url },
                        url = url
                    )
                    historyRestored++
                }
            }
        }

        root.optJSONArray("tabs")?.let { arr ->
            val existingTabIds = getAllTabsOnce().map { it.id }.toSet()
            val toInsert = mutableListOf<TabEntity>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                val id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() }
                if (url.isNotBlank() && id !in existingTabIds) {
                    toInsert.add(
                        TabEntity(
                            id = id,
                            url = url,
                            title = obj.optString("title").ifBlank { url },
                            isPrivate = false,
                            sortOrder = obj.optInt("sortOrder", i)
                        )
                    )
                    tabsRestored++
                }
            }
            if (toInsert.isNotEmpty()) {
                upsertTabs(toInsert)
            }
        }

        return BackupImportSummary(
            bookmarksRestored = bookmarksRestored,
            speedDialRestored = speedDialRestored,
            historyRestored = historyRestored,
            tabsRestored = tabsRestored,
            avatarRestored = avatarRestored,
            wallpaperRestored = wallpaperRestored,
            cookies = root.optJSONArray("cookies")
        )
    }

    private fun defaultAdFilterRules(): List<FilterRuleEntity> = listOf(
        FilterRuleEntity(pattern = "doubleclick.net", category = "AD"),
        FilterRuleEntity(pattern = "googlesyndication.com", category = "AD"),
        FilterRuleEntity(pattern = "googleadservices.com", category = "AD"),
        FilterRuleEntity(pattern = "adservice.google.com", category = "AD"),
        FilterRuleEntity(pattern = "pagead2.googlesyndication.com", category = "AD"),
        FilterRuleEntity(pattern = "amazon-adsystem.com", category = "AD"),
        FilterRuleEntity(pattern = "adnxs.com", category = "AD"),
        FilterRuleEntity(pattern = "pubmatic.com", category = "AD"),
        FilterRuleEntity(pattern = "rubiconproject.com", category = "AD"),
        FilterRuleEntity(pattern = "taboola.com", category = "AD"),
        FilterRuleEntity(pattern = "outbrain.com", category = "AD"),
        FilterRuleEntity(pattern = "criteo.com", category = "AD"),
        FilterRuleEntity(pattern = "ads.twitter.com", category = "AD"),
        FilterRuleEntity(pattern = "google-analytics.com", category = "TRACKER"),
        FilterRuleEntity(pattern = "googletagmanager.com", category = "TRACKER"),
        FilterRuleEntity(pattern = "connect.facebook.net", category = "TRACKER"),
        FilterRuleEntity(pattern = "scorecardresearch.com", category = "TRACKER"),
        FilterRuleEntity(pattern = "hotjar.com", category = "TRACKER"),
        FilterRuleEntity(pattern = "mixpanel.com", category = "TRACKER"),
        FilterRuleEntity(pattern = "analytics.tiktok.com", category = "TRACKER"),
        FilterRuleEntity(pattern = "segment.io", category = "TRACKER"),
        FilterRuleEntity(pattern = "coinhive.com", category = "CRYPTO"),
        FilterRuleEntity(pattern = "coin-hive.com", category = "CRYPTO"),
        FilterRuleEntity(pattern = "cryptoloot.pro", category = "CRYPTO")
    )
}
