package com.example.extensions

import android.content.Context
import android.net.Uri
import com.example.data.db.ExtensionCompat
import com.example.data.db.ExtensionEntity
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Chrome Extension (.zip / .crx) manifest inspector & content-script extractor.
 * - Parses `_locales/en/messages.json` (and default_locale fallbacks) so `__MSG_appName__`
 *   and `__MSG_appDesc__` placeholders resolve to real human-readable names & descriptions.
 * - Unblocks content-script extensions on Android WebView by extracting JS + CSS content scripts
 *   and marking them ready to run alongside BeeSurf's lightweight `window.chrome` polyfill shim
 *   (`chrome.runtime`, `chrome.storage.local`, `chrome.i18n`).
 */
object ExtensionPackageInspector {

    private val msgTokenRegex = Regex("""__MSG_([a-zA-Z0-9_@]+)__""")

    fun inspectFromUri(context: Context, uri: Uri): Result<ExtensionEntity> {
        return try {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return Result.failure(IllegalArgumentException("Could not read selected file"))

            val zipOffset = findZipHeaderOffset(rawBytes)
            if (zipOffset < 0) {
                return Result.failure(IllegalArgumentException("File is not a valid Chrome .zip or .crx extension archive"))
            }

            val entries = mutableMapOf<String, String>()
            ZipInputStream(ByteArrayInputStream(rawBytes, zipOffset, rawBytes.size - zipOffset)).use { zis ->
                var entry = zis.nextEntry
                var count = 0
                while (entry != null && count < 1000) {
                    if (!entry.isDirectory && entry.name.length < 256) {
                        val normalized = entry.name.trimStart('/')
                        val isManifest = normalized.equals("manifest.json", ignoreCase = true)
                        val isLocaleJson = normalized.startsWith("_locales/", ignoreCase = true) &&
                            normalized.endsWith("messages.json", ignoreCase = true)
                        val isCodeAsset = normalized.endsWith(".js", ignoreCase = true) ||
                            normalized.endsWith(".css", ignoreCase = true)

                        if (isManifest || isLocaleJson || isCodeAsset) {
                            val bytes = zis.readBytes()
                            val maxSize = if (isLocaleJson || isManifest) 512 * 1024 else 512 * 1024
                            if (bytes.size <= maxSize) {
                                entries[normalized] = String(bytes, Charsets.UTF_8)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                    count++
                }
            }

            val manifestRaw = entries.entries.firstOrNull { it.key.equals("manifest.json", ignoreCase = true) }?.value
                ?: return Result.failure(IllegalArgumentException("Archive is missing manifest.json"))

            val manifest = JSONObject(manifestRaw)
            val defaultLocale = manifest.optString("default_locale", "en").trim().ifBlank { "en" }
            val localeMessages = loadLocaleMessages(entries, defaultLocale)

            val rawName = manifest.optString("name", "Unnamed Extension")
            val rawDescription = manifest.optString("description", "Chrome extension package")
            val name = resolveI18nPlaceholders(rawName, localeMessages).ifBlank { "Unnamed Extension" }
            val description = resolveI18nPlaceholders(rawDescription, localeMessages)
                .ifBlank { "Chrome extension running with BeeSurf polyfill" }
            val version = manifest.optString("version", "1.0.0")
            val manifestVersion = manifest.optInt("manifest_version", 3)

            val permissions = mutableListOf<String>()
            manifest.optJSONArray("permissions")?.let { arr ->
                for (i in 0 until arr.length()) permissions.add(arr.optString(i))
            }
            val hostMatches = mutableListOf<String>()
            manifest.optJSONArray("host_permissions")?.let { arr ->
                for (i in 0 until arr.length()) hostMatches.add(arr.optString(i))
            }

            val contentScripts = manifest.optJSONArray("content_scripts")
            val combinedJs = StringBuilder()

            // Inject extension-specific i18n messages into the chrome.i18n shim before executing content scripts
            if (localeMessages.isNotEmpty()) {
                val i18nMapObj = JSONObject()
                localeMessages.entries.take(150).forEach { (k, v) ->
                    i18nMapObj.put(k, v)
                }
                combinedJs.append(
                    "window.__beesurfRegisterExtMessages && window.__beesurfRegisterExtMessages(${i18nMapObj});\n"
                )
            }

            if (contentScripts != null) {
                for (i in 0 until contentScripts.length()) {
                    val cs = contentScripts.optJSONObject(i) ?: continue
                    cs.optJSONArray("matches")?.let { mArr ->
                        for (m in 0 until mArr.length()) hostMatches.add(mArr.optString(m))
                    }
                    cs.optJSONArray("css")?.let { cssArr ->
                        for (c in 0 until cssArr.length()) {
                            val cssPath = cssArr.optString(c).trimStart('/')
                            findEntryIgnoreCase(entries, cssPath)?.let { cssCode ->
                                val quotedCss = JSONObject.quote(cssCode)
                                combinedJs.append(
                                    "\n// $cssPath\n(function(){var s=document.createElement('style');s.textContent=$quotedCss;(document.head||document.documentElement).appendChild(s);})();\n"
                                )
                            }
                        }
                    }
                    cs.optJSONArray("js")?.let { jsArr ->
                        for (j in 0 until jsArr.length()) {
                            val scriptPath = jsArr.optString(j).trimStart('/')
                            findEntryIgnoreCase(entries, scriptPath)?.let { code ->
                                combinedJs.append("\n// $scriptPath\n").append(code).append("\n")
                            }
                        }
                    }
                }
            }

            val hasContentScript = contentScripts != null && contentScripts.length() > 0 && combinedJs.isNotBlank()
            val compatNote = if (hasContentScript) {
                "Active with BeeSurf Chrome API polyfill (chrome.runtime, storage.local, i18n)."
            } else {
                "Manifest loaded with Chrome API polyfill. Toggle ON/OFF anytime."
            }

            Result.success(
                ExtensionEntity(
                    id = "ext_${UUID.randomUUID().toString().take(8)}",
                    name = name,
                    version = version,
                    description = description,
                    manifestVersion = manifestVersion,
                    permissionsCsv = permissions.distinct().joinToString(", ").ifBlank { "None declared" },
                    hostMatchesCsv = hostMatches.distinct().joinToString(", ").ifBlank { "<all_urls>" },
                    compatibilityStatus = ExtensionCompat.CONTENT_SCRIPT_READY,
                    compatibilityNote = compatNote,
                    isEnabled = true,
                    pinnedToToolbar = hasContentScript,
                    contentScriptCode = combinedJs.toString()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun loadLocaleMessages(entries: Map<String, String>, defaultLocale: String): Map<String, String> {
        val candidatePaths = listOf(
            "_locales/en/messages.json",
            "_locales/$defaultLocale/messages.json",
            "_locales/en_US/messages.json",
            "_locales/en_GB/messages.json"
        )
        val rawJson = candidatePaths.firstNotNullOfOrNull { path -> findEntryIgnoreCase(entries, path) }
            ?: entries.entries.firstOrNull { (k, _) ->
                k.startsWith("_locales/", ignoreCase = true) && k.endsWith("messages.json", ignoreCase = true)
            }?.value
            ?: return emptyMap()

        val result = linkedMapOf<String, String>()
        runCatching {
            val cleaned = rawJson.removePrefix("\uFEFF")
            val root = JSONObject(cleaned)
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key)
                val msg = obj?.optString("message").orEmpty()
                if (msg.isNotBlank()) {
                    result[key.lowercase()] = msg
                }
            }
        }
        return result
    }

    private fun resolveI18nPlaceholders(raw: String, localeMessages: Map<String, String>): String {
        if (!raw.contains("__MSG_") || localeMessages.isEmpty()) return raw
        return msgTokenRegex.replace(raw) { match ->
            val key = match.groupValues[1].lowercase()
            localeMessages[key] ?: match.value
        }.trim()
    }

    private fun findEntryIgnoreCase(entries: Map<String, String>, path: String): String? {
        entries[path]?.let { return it }
        return entries.entries.firstOrNull { it.key.equals(path, ignoreCase = true) }?.value
    }

    /**
     * Locates the PK\x03\x04 ZIP local file header, transparently skipping CRX2 / CRX3 binary preambles.
     */
    private fun findZipHeaderOffset(bytes: ByteArray): Int {
        val limit = minOf(bytes.size - 4, 64 * 1024)
        for (i in 0..limit) {
            if (bytes[i] == 0x50.toByte() &&
                bytes[i + 1] == 0x4B.toByte() &&
                bytes[i + 2] == 0x03.toByte() &&
                bytes[i + 3] == 0x04.toByte()
            ) {
                return i
            }
        }
        return -1
    }

    fun createUserContentScriptExtension(
        name: String,
        hostPattern: String,
        jsCode: String
    ): ExtensionEntity {
        return ExtensionEntity(
            id = "ext_user_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifBlank { "Custom Page Script" },
            version = "1.0.0",
            description = "User-authored DOM content script running locally in BeeSurf.",
            manifestVersion = 3,
            permissionsCsv = "DOM content script injection",
            hostMatchesCsv = hostPattern.trim().ifBlank { "<all_urls>" },
            compatibilityStatus = ExtensionCompat.CONTENT_SCRIPT_READY,
            compatibilityNote = "Active with BeeSurf Chrome API polyfill (chrome.runtime, storage.local, i18n).",
            isEnabled = true,
            pinnedToToolbar = true,
            contentScriptCode = jsCode
        )
    }
}
