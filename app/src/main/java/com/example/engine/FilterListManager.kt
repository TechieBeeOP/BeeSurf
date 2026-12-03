package com.example.engine

import android.content.Context
import com.example.data.db.FilterRuleEntity
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object FilterListManager {

    private const val EASYLIST_URL = "https://easylist.to/easylist/easylist.txt"
    private const val EASYPRIVACY_URL = "https://easylist.to/easylist/easyprivacy.txt"
    private const val CACHE_FILE_NAME = "adblock_filters.txt"
    private const val MAX_AGE_MS = 24L * 60 * 60 * 1000

    /** Downloads the lists if the cache is missing or older than 24 hours. */
    fun refreshIfNeeded(context: Context, force: Boolean = false): Boolean {
        val file = cacheFile(context)
        val expired = !file.exists() || System.currentTimeMillis() - file.lastModified() > MAX_AGE_MS
        if (!force && !expired) return true
        return runCatching {
            val combined = buildString {
                append(download(EASYLIST_URL))
                append('\n')
                append(download(EASYPRIVACY_URL))
            }
            file.writeText(combined)
            true
        }.getOrElse {
            // Download failed: keep the previous cache if it exists
            file.exists()
        }
    }

    /** Parses the cached lists into block rules that AdFilterEngine understands. */
    fun loadRules(context: Context): List<FilterRuleEntity> {
        val file = cacheFile(context)
        if (!file.exists()) return emptyList()
        val rules = ArrayList<FilterRuleEntity>()
        var id = 1L
        file.useLines { lines ->
            lines.forEach { raw ->
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) return@forEach
                if (line.contains("##") || line.contains("#@#") || line.contains("#?#")) return@forEach
                val isAllow = line.startsWith("@@")
                val body = if (isAllow) line.removePrefix("@@") else line
                if (!body.startsWith("||")) return@forEach
                val domain = body.removePrefix("||")
                    .substringBefore('^')
                    .substringBefore('/')
                    .substringBefore('$')
                    .lowercase()
                    .trim()
                if (domain.isBlank() || !domain.contains('.')) return@forEach
                rules.add(
                    FilterRuleEntity(
                        id = id++,
                        pattern = domain,
                        category = if (isAllow) "ALLOWLIST" else "ADS",
                        isEnabled = true
                    )
                )
            }
        }
        return rules
    }

    private fun cacheFile(context: Context): File = File(context.cacheDir, CACHE_FILE_NAME)

    private fun download(urlString: String): String {
        val conn = URL(urlString).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.requestMethod = "GET"
        return try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
