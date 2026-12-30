package com.example.engine

import android.content.Context

/**
 * Remembers which rendering engine the user picked. Stored synchronously in SharedPreferences
 * because the ViewModel builds its engine during construction, before DataStore is readable.
 * A change takes effect the next time the app starts.
 */
object BrowserEngineSelector {
    const val WEBVIEW = "webview"
    const val GECKO = "gecko"

    private const val PREFS = "beesurf_engine"
    private const val KEY = "engine_id"

    fun read(context: Context): String {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, GECKO)
        return if (saved == WEBVIEW) WEBVIEW else GECKO
    }

    fun write(context: Context, engineId: String) {
        val safe = if (engineId == GECKO) GECKO else WEBVIEW
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, safe).apply()
    }
}
