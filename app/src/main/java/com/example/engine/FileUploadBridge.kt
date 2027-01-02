package com.example.engine

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import java.io.File
import java.lang.ref.WeakReference

/**
 * Connects both WebView and GeckoView `<input type="file">` requests (plus GeckoView
 * runtime Android permission requests) to the active Activity.
 */
object FileUploadBridge {

    var launcher: ((Intent) -> Unit)? = null
    var runtimePermissionLauncher: ((Array<String>, (Map<String, Boolean>) -> Unit) -> Unit)? = null

    private var pendingWebView: ValueCallback<Array<Uri>>? = null
    private var pendingGecko: ((Array<Uri>?) -> Unit)? = null
    private var geckoContextRef: WeakReference<Context>? = null

    fun requestPermissions(
        permissions: Array<String>,
        onResult: (Map<String, Boolean>) -> Unit
    ): Boolean {
        val req = runtimePermissionLauncher ?: return false
        return try {
            req(permissions, onResult)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun open(
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams?
    ): Boolean {
        cancel()
        val launch = launcher ?: return false
        pendingWebView = callback
        return try {
            val accepted = params?.acceptTypes.orEmpty()
                .flatMap { it.split(",") }
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
            val allowMultiple = params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
            launch(buildIntent(accepted, allowMultiple))
            true
        } catch (_: Exception) {
            pendingWebView = null
            false
        }
    }

    fun openForGecko(
        context: Context,
        acceptTypes: Array<String>?,
        allowMultiple: Boolean,
        onComplete: (Array<Uri>?) -> Unit
    ): Boolean {
        cancel()
        val launch = launcher ?: return false
        geckoContextRef = WeakReference(context.applicationContext)
        pendingGecko = onComplete
        return try {
            val accepted = acceptTypes.orEmpty()
                .flatMap { it.split(",") }
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
            launch(buildIntent(accepted, allowMultiple))
            true
        } catch (_: Exception) {
            pendingGecko = null
            geckoContextRef = null
            false
        }
    }

    fun onResult(resultCode: Int, data: Intent?) {
        val wvCallback = pendingWebView
        val geckoCallback = pendingGecko
        val geckoCtx = geckoContextRef?.get()
        pendingWebView = null
        pendingGecko = null
        geckoContextRef = null
        if (wvCallback == null && geckoCallback == null) return

        val uris = mutableListOf<Uri>()
        if (resultCode == Activity.RESULT_OK && data != null) {
            val clip = data.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris.add(it) }
            } else {
                data.data?.let { uris.add(it) }
            }
        }
        val rawResult = if (uris.isEmpty()) null else uris.toTypedArray()
        wvCallback?.onReceiveValue(rawResult)

        if (geckoCallback != null) {
            if (uris.isEmpty()) {
                geckoCallback.invoke(null)
            } else if (geckoCtx != null) {
                // Copy picked content:// URIs into local cache with original display name so
                // strict web uploaders (like GitHub) always receive valid name, size & read access.
                val resolved = uris.map { uri -> copyToCacheFileUri(geckoCtx, uri) ?: uri }.toTypedArray()
                geckoCallback.invoke(resolved)
            } else {
                geckoCallback.invoke(rawResult)
            }
        }
    }

    private fun copyToCacheFileUri(context: Context, uri: Uri): Uri? {
        return runCatching {
            val resolver = context.contentResolver
            var displayName: String? = null
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = c.getString(idx)
                }
            }
            val safeName = (displayName?.takeIf { it.isNotBlank() } ?: "upload_${System.currentTimeMillis()}")
                .replace(Regex("""[/\\:*?"<>|]"""), "_")
            val finalName = if (safeName.contains(".")) {
                safeName
            } else {
                val ext = resolver.getType(uri)?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
                if (!ext.isNullOrBlank()) "$safeName.$ext" else safeName
            }
            val uploadDir = File(context.cacheDir, "uploads").apply { mkdirs() }
            val outFile = File(uploadDir, finalName)
            resolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (outFile.length() == 0L) return null
            Uri.fromFile(outFile)
        }.getOrNull()
    }

    fun cancel() {
        pendingWebView?.onReceiveValue(null)
        pendingWebView = null
        pendingGecko?.invoke(null)
        pendingGecko = null
        geckoContextRef = null
    }

    private fun buildIntent(accepted: List<String>, allowMultiple: Boolean): Intent {
        val mimeTypes = accepted.map { type ->
            if (type.startsWith(".")) {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(type.removePrefix("."))
            } else {
                type
            }
        }
        // If any accepted extension is unknown to Android, do not filter at all.
        val filter = if (mimeTypes.any { it == null }) emptyList() else mimeTypes.filterNotNull().distinct()

        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            type = filter.singleOrNull() ?: "*/*"
            if (filter.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, filter.toTypedArray())
            if (allowMultiple) {
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
        return Intent.createChooser(intent, "ফাইল বাছাই করুন")
    }
}
