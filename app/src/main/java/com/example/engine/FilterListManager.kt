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
    private const val MAX_COSMETIC_SELECTORS = 3000
    private val PROTECTED_MEDIA_WORDS = listOf(
        "img", "picture", "image", "thumb", "photo", "gallery", "poster", "video", "canvas", "svg", "figure"
    )

    /** Generic element-hiding selectors (##selector) parsed from the last loaded list. */
    @Volatile
    private var cosmeticSelectors: List<String> = emptyList()

    /** Result of a refresh attempt, used to show a status message to the user. */
    data class RefreshStatus(val ok: Boolean, val message: String)

    fun refreshIfNeeded(context: Context, force: Boolean = false): RefreshStatus {
        val file = cacheFile(context)
        val expired = !file.exists() || System.currentTimeMillis() - file.lastModified() > MAX_AGE_MS
        if (!force && !expired) {
            return RefreshStatus(true, "ক্যাশ ব্যবহার হচ্ছে (আপডেট লাগবে না)")
        }
        return try {
            val combined = buildString {
                append(download(EASYLIST_URL))
                append('\n')
                append(download(EASYPRIVACY_URL))
            }
            file.writeText(combined)
            RefreshStatus(true, "ফিল্টার তালিকা ডাউনলোড সফল")
        } catch (e: Exception) {
            if (file.exists()) {
                RefreshStatus(true, "ডাউনলোড ব্যর্থ, পুরোনো তালিকা ব্যবহার: ${e.javaClass.simpleName}")
            } else {
                RefreshStatus(false, "ডাউনলোড ব্যর্থ ও কোনো ক্যাশ নেই: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    /**
     * Parses the cached list into:
     *  - domain block rules (||domain^), returned to the caller
     *  - generic element-hiding selectors (##.selector), kept for cosmetic CSS injection
     * Domain-specific cosmetic rules (example.com##.ad) and scriptlet (+js) rules are skipped,
     * because they need per-site matching the WebView layer does not do yet.
     */
    fun loadRules(context: Context): List<FilterRuleEntity> {
        val file = cacheFile(context)
        if (!file.exists()) {
            cosmeticSelectors = emptyList()
            return emptyList()
        }
        val rules = ArrayList<FilterRuleEntity>()
        val selectors = LinkedHashSet<String>()
        var id = 1L
        file.useLines { lines ->
            lines.forEach { raw ->
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) return@forEach

                if (line.startsWith("##")) {
                    if (selectors.size < MAX_COSMETIC_SELECTORS) {
                        parseCosmeticSelector(line.removePrefix("##"))?.let { selectors.add(it) }
                    }
                    return@forEach
                }
                if (line.contains("##") || line.contains("#@#") || line.contains("#?#")) return@forEach

                val isAllow = line.startsWith("@@")
                // Skip path/option-scoped @@ exception rules so they don't accidentally disable the entire blocker on a site
                if (isAllow && (line.contains("$") || line.contains("/") && line.indexOf('/') < line.length - 1)) return@forEach
                val body = if (isAllow) line.removePrefix("@@") else line
                if (!body.startsWith("||")) return@forEach
                val domain = body.removePrefix("||")
                    .substringBefore('^')
                    .substringBefore('/')
                    .substringBefore('$')
                    .lowercase()
                    .trim()
                if (domain.isBlank() || !domain.contains('.') || domain.contains('*')) return@forEach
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
        cosmeticSelectors = selectors.toList()
        return rules
    }

    /**
     * JavaScript to run on a page: injects one style block that hides every generic
     * EasyList element-hiding selector. Returns a no-op script when no list is loaded.
     */
    fun cosmeticCssJs(): String {
        val selectors = cosmeticSelectors
        if (selectors.isEmpty()) return "void 0;"
        val css = selectors.joinToString(",\n") + " { display: none !important; }"
        return """
            (function() {
              try {
                var id = 'beesurf-easylist-cosmetic';
                var el = document.getElementById(id);
                if (!el) {
                  el = document.createElement('style');
                  el.id = id;
                  (document.head || document.documentElement).appendChild(el);
                }
                el.textContent = ${jsString(css)};
              } catch (e) {}
            })();
        """.trimIndent()
    }

    private fun parseCosmeticSelector(selector: String): String? {
        val s = selector.trim()
        if (s.isEmpty()) return null
        // Extended/scriptlet syntaxes are not plain CSS
        val lower = s.lowercase()
        // Picture, gallery and thumbnail containers must never be hidden by generic rules
        if (PROTECTED_MEDIA_WORDS.any { lower.contains(it) }) return null
        if (s.contains("+js") || s.contains(":-abp") || s.contains(":style(") ||
            s.contains(":remove(") || s.contains(":upward(") || s.contains("{") || s.contains("}") ||
            s.contains("\n") || s.contains("\r")
        ) return null
        return s
    }

    private fun jsString(value: String): String {
        val escaped = value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
            .replace("</", "<\\/")
        return "\"$escaped\""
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
