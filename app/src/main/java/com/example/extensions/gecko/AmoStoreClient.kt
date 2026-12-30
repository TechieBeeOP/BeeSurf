package com.example.extensions.gecko

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Lightweight client for the official Mozilla Firefox Add-ons (AMO) API v5.
 * Fetches Android-compatible signed WebExtensions directly from addons.mozilla.org.
 */
object AmoStoreClient {

    const val OFFICIAL_AMO_ANDROID_STORE_URL = "https://addons.mozilla.org/en-US/android/extensions/"
    private const val API_BASE = "https://addons.mozilla.org/api/v5/addons/search/"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun fetchPopularAndroidAddons(
        page: Int = 1,
        pageSize: Int = 25
    ): Result<List<AmoAddonCatalogItem>> {
        val url = "$API_BASE?app=android&type=extension&sort=users&page=$page&page_size=$pageSize&lang=en-US"
        return fetchCatalog(url)
    }

    suspend fun fetchRecommendedAndroidAddons(
        page: Int = 1,
        pageSize: Int = 25
    ): Result<List<AmoAddonCatalogItem>> {
        val url = "$API_BASE?app=android&type=extension&promoted=recommended&sort=users&page=$page&page_size=$pageSize&lang=en-US"
        return fetchCatalog(url)
    }

    suspend fun searchAndroidAddons(
        query: String,
        page: Int = 1,
        pageSize: Int = 25
    ): Result<List<AmoAddonCatalogItem>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return fetchPopularAndroidAddons(page, pageSize)
        val encoded = withContext(Dispatchers.IO) {
            URLEncoder.encode(trimmed, "UTF-8")
        }
        val url = "$API_BASE?app=android&type=extension&q=$encoded&sort=relevance&page=$page&page_size=$pageSize&lang=en-US"
        return fetchCatalog(url)
    }

    private suspend fun fetchCatalog(url: String): Result<List<AmoAddonCatalogItem>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "BeeSurf-Android/1.1 (GeckoView)")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("AMO API returned HTTP ${response.code}")
                    )
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Empty response from AMO API"))
                }
                Result.success(parseSearchResponse(body))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseSearchResponse(jsonStr: String): List<AmoAddonCatalogItem> {
        val root = JSONObject(jsonStr)
        val results = root.optJSONArray("results") ?: return emptyList()
        val items = mutableListOf<AmoAddonCatalogItem>()

        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            val currentVersion = obj.optJSONObject("current_version") ?: continue
            val fileObj = currentVersion.optJSONObject("file") ?: continue
            val xpiUrl = fileObj.optString("url").trim()
            if (xpiUrl.isBlank() || !xpiUrl.startsWith("https://")) continue

            val id = obj.optLong("id", 0L)
            val slug = obj.optString("slug").ifBlank { continue }
            val guid = obj.optString("guid").ifBlank { slug }
            val name = extractLocalizedString(obj.opt("name"), slug)
            val summary = extractLocalizedString(obj.opt("summary"), "")
            val version = currentVersion.optString("version", "1.0")
            val authorName = extractFirstAuthor(obj.optJSONArray("authors"))
            val avgDailyUsers = obj.optLong("average_daily_users", 0L)

            val ratings = obj.optJSONObject("ratings")
            val avgRating = ratings?.optDouble("average", 0.0) ?: 0.0
            val reviewCount = ratings?.optInt("count", 0) ?: 0

            val iconUrl = obj.optString("icon_url").takeIf { it.startsWith("http") }
                ?: obj.optJSONObject("icons")?.let { icons ->
                    icons.optString("64").takeIf { it.startsWith("http") }
                        ?: icons.optString("128").takeIf { it.startsWith("http") }
                        ?: icons.optString("32").takeIf { it.startsWith("http") }
                }

            val amoPageUrl = obj.optString("url").takeIf { it.startsWith("https://") }
                ?: "https://addons.mozilla.org/en-US/android/addon/$slug/"

            val promoted = obj.optJSONObject("promoted")
            val isRecommended = promoted?.optString("category") == "recommended" ||
                (obj.optJSONArray("promoted")?.let { arr ->
                    (0 until arr.length()).any { idx ->
                        arr.optJSONObject(idx)?.optString("category") == "recommended"
                    }
                } ?: false)

            val lastUpdated = obj.optString("last_updated").take(10)

            items.add(
                AmoAddonCatalogItem(
                    id = id,
                    slug = slug,
                    guid = guid,
                    name = name,
                    summary = summary,
                    version = version,
                    authorName = authorName,
                    averageDailyUsers = avgDailyUsers,
                    averageRating = avgRating,
                    reviewCount = reviewCount,
                    iconUrl = iconUrl,
                    xpiDownloadUrl = xpiUrl,
                    amoPageUrl = amoPageUrl,
                    isRecommended = isRecommended,
                    lastUpdated = lastUpdated
                )
            )
        }
        return items
    }

    private fun extractLocalizedString(raw: Any?, fallback: String): String {
        return when (raw) {
            is String -> raw.trim().ifBlank { fallback }
            is JSONObject -> {
                raw.optString("en-US").takeIf { it.isNotBlank() }
                    ?: raw.optString("en-GB").takeIf { it.isNotBlank() }
                    ?: raw.keys().asSequence()
                        .mapNotNull { key -> raw.optString(key).takeIf { it.isNotBlank() } }
                        .firstOrNull()
                    ?: fallback
            }
            else -> fallback
        }
    }

    private fun extractFirstAuthor(authors: JSONArray?): String {
        if (authors == null || authors.length() == 0) return "Mozilla Add-ons"
        val first = authors.optJSONObject(0) ?: return "Mozilla Add-ons"
        return first.optString("name").ifBlank {
            first.optString("username").ifBlank { "Mozilla Add-ons" }
        }
    }
}
