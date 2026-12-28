package com.example.engine

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import android.webkit.WebChromeClient

/**
 * Connects a WebView `<input type="file">` request to the Activity that can open the system picker.
 * The WebViews are built with the application context, so they cannot start the picker themselves.
 * All calls happen on the main thread.
 */
object FileUploadBridge {

    var launcher: ((Intent) -> Unit)? = null

    private var pending: ValueCallback<Array<Uri>>? = null

    fun open(
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams?
    ): Boolean {
        cancel()
        val launch = launcher ?: return false
        pending = callback
        return try {
            launch(buildIntent(params))
            true
        } catch (_: Exception) {
            pending = null
            false
        }
    }

    fun onResult(resultCode: Int, data: Intent?) {
        val callback = pending ?: return
        pending = null
        val uris = mutableListOf<Uri>()
        if (resultCode == Activity.RESULT_OK && data != null) {
            val clip = data.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris.add(it) }
            } else {
                data.data?.let { uris.add(it) }
            }
        }
        // WebView keeps the input blocked until the callback is answered, so always answer it.
        callback.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
    }

    fun cancel() {
        pending?.onReceiveValue(null)
        pending = null
    }

    private fun buildIntent(params: WebChromeClient.FileChooserParams?): Intent {
        val accepted = params?.acceptTypes.orEmpty()
            .flatMap { it.split(",") }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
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
            if (params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
        return Intent.createChooser(intent, "ফাইল বাছাই করুন")
    }
}
