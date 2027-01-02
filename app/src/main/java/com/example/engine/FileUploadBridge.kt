package com.example.engine

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import android.webkit.WebChromeClient

/**
 * Connects both WebView and GeckoView `<input type="file">` requests (plus GeckoView
 * runtime Android permission requests) to the active Activity.
 */
object FileUploadBridge {

    var launcher: ((Intent) -> Unit)? = null
    var runtimePermissionLauncher: ((Array<String>, (Map<String, Boolean>) -> Unit) -> Unit)? = null

    private var pendingWebView: ValueCallback<Array<Uri>>? = null
    private var pendingGecko: ((Array<Uri>?) -> Unit)? = null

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
        acceptTypes: Array<String>?,
        allowMultiple: Boolean,
        onComplete: (Array<Uri>?) -> Unit
    ): Boolean {
        cancel()
        val launch = launcher ?: return false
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
            false
        }
    }

    fun onResult(resultCode: Int, data: Intent?) {
        val wvCallback = pendingWebView
        val geckoCallback = pendingGecko
        pendingWebView = null
        pendingGecko = null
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
        val result = if (uris.isEmpty()) null else uris.toTypedArray()
        wvCallback?.onReceiveValue(result)
        geckoCallback?.invoke(result)
    }

    fun cancel() {
        pendingWebView?.onReceiveValue(null)
        pendingWebView = null
        pendingGecko?.invoke(null)
        pendingGecko = null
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
            type = filter.singleOrNull() ?: "*/*"
            if (filter.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, filter.toTypedArray())
            if (allowMultiple) {
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
        return Intent.createChooser(intent, "ফাইল বাছাই করুন")
    }
}
