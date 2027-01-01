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
        val cookies: JSONArray?
    )

    /**
     * Exports local profile settings, privacy toggles, speed dial, bookmarks, and optional
     * encrypted login cookies as JSON (strictly excludes private wallet keys).
     */
    suspend fun exportLocalBackupJson(
        cookies: JSONArray? = null,
        passphrase: String? = null
    ): String {
        val prefs: UserPreferences = preferences.preferencesFlow.first()
        val dialItems = speedDial.first()
        val bookmarkItems = bookmarks.first()

        val root = JSONObject().apply {
            put("app", "BeeSurf")
            put("schemaVersion", if (cookies != null) 2 else 1)
            put("exportedAt", System.currentTimeMillis())
            put("profile", JSONObject().apply {
                put("profileName", prefs.profileName)
                put("glassTranslucency", prefs.glassTranslucency.toDouble())
                put("glassBlurDp", prefs.glassBlurDp.toDouble())
                put("themeModeId", prefs.themeModeId)
                put("accentColorId", prefs.accentColorId)
                put("searchEngineId", prefs.searchEngineId)
                put("speedDialLayout", prefs.speedDialLayout)
                put("adBlockerEnabled", prefs.adBlockerEnabled)
                put("httpsOnlyEnabled", prefs.httpsOnlyEnabled)
                put("doNotTrackEnabled", prefs.doNotTrackEnabled)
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

    suspend fun importLocalBackupJson(rawJson: String, passphrase: String? = null): BackupImportSummary {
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

        root.optJSONObject("profile")?.let { profile ->
            profile.optString("profileName").takeIf { it.isNotBlank() }?.let { preferences.updateProfileName(it) }
            if (profile.has("glassTranslucency")) preferences.updateGlassTranslucency(profile.optDouble("glassTranslucency", 0.62).toFloat())
            if (profile.has("glassBlurDp")) preferences.updateGlassBlurDp(profile.optDouble("glassBlurDp", 14.0).toFloat())
            profile.optString("themeModeId").takeIf { it.isNotBlank() }?.let { preferences.updateThemeMode(it) }
            profile.optString("accentColorId").takeIf { it.isNotBlank() }?.let { preferences.updateAccentColor(it) }
            profile.optString("searchEngineId").takeIf { it.isNotBlank() }?.let { preferences.updateSearchEngine(it) }
            profile.optString("speedDialLayout").takeIf { it.isNotBlank() }?.let { preferences.updateSpeedDialLayout(it) }
            if (profile.has("adBlockerEnabled")) preferences.updateAdBlockerEnabled(profile.optBoolean("adBlockerEnabled", true))
            if (profile.has("httpsOnlyEnabled")) preferences.updateHttpsOnlyEnabled(profile.optBoolean("httpsOnlyEnabled", true))
            if (profile.has("doNotTrackEnabled")) preferences.updateDoNotTrackEnabled(profile.optBoolean("doNotTrackEnabled", true))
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

        root.optJSONArray("bookmarks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url")
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    addBookmark(
                        title = obj.optString("title").ifBlank { url },
                        url = url,
                        folder = obj.optString("folder").ifBlank { "Imported" }
                    )
                    bookmarksRestored++
                }
            }
        }

        return BackupImportSummary(
            bookmarksRestored = bookmarksRestored,
            speedDialRestored = speedDialRestored,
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
