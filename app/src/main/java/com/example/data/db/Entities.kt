package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "browser_tabs")
data class TabEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val isPrivate: Boolean = false,
    val sortOrder: Int = 0,
    val lastAccessedAt: Long = System.currentTimeMillis(),
    val thumbnailPath: String? = null
)

@Entity(tableName = "closed_tabs")
data class ClosedTabEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val closedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "speed_dial_items")
data class SpeedDialEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val iconKey: String,
    val sortOrder: Int
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val folder: String = "General",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history_items")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val sourceUrl: String,
    val pageUrl: String = "",
    val mimeType: String,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: String = DownloadStatus.QUEUED,
    val localPath: String = "",
    val supportsResume: Boolean = false,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

object DownloadStatus {
    const val QUEUED = "QUEUED"
    const val DOWNLOADING = "DOWNLOADING"
    const val PAUSED = "PAUSED"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
    const val CANCELED = "CANCELED"
}

@Entity(tableName = "extensions")
data class ExtensionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val version: String,
    val description: String,
    val manifestVersion: Int,
    val permissionsCsv: String,
    val hostMatchesCsv: String,
    val compatibilityStatus: String,
    val compatibilityNote: String,
    val isEnabled: Boolean = false,
    val pinnedToToolbar: Boolean = false,
    val contentScriptCode: String = "",
    val installedAt: Long = System.currentTimeMillis()
)

object ExtensionCompat {
    const val CONTENT_SCRIPT_READY = "CONTENT_SCRIPT_READY"
    const val REQUIRES_MISES_CHROMIUM = "REQUIRES_MISES_CHROMIUM"
}

@Entity(tableName = "filter_rules")
data class FilterRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val category: String, // AD, TRACKER, CRYPTO, ALLOWLIST
    val isEnabled: Boolean = true,
    val hitCount: Long = 0L
)

@Entity(tableName = "site_permissions")
data class SitePermissionEntity(
    @PrimaryKey val host: String,
    val javascriptAllowed: Boolean = true,
    val cookiesAllowed: Boolean = true,
    val adBlockerEnabled: Boolean = true,
    val dappConnected: Boolean = false
)
