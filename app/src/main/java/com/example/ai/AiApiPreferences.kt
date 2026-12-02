package com.example.ai

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AiApiConfig(
    val geminiApiKey: String = "",
    val geminiModelName: String = DEFAULT_GEMINI_MODEL,
    val museApiKey: String = "",
    val museModelName: String = DEFAULT_MUSE_MODEL
) {
    val hasGeminiKey: Boolean get() = geminiApiKey.isNotBlank()
    val hasMuseKey: Boolean get() = museApiKey.isNotBlank()

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_MUSE_MODEL = "meta-llama/llama-3.3-70b-instruct"

        val GEMINI_MODEL_PRESETS = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.5-flash",
            "gemini-3.5-pro"
        )

        /**
         * Trims whitespace and strips any leading "models/" prefix(es) if pasted from docs/URLs,
         * falling back to [DEFAULT_GEMINI_MODEL] when blank.
         */
        fun normalizeGeminiModelId(raw: String): String {
            var cleaned = raw.trim().trimStart('/')
            while (cleaned.startsWith("models/", ignoreCase = true)) {
                cleaned = cleaned.substring("models/".length).trimStart('/')
            }
            return cleaned.ifBlank { DEFAULT_GEMINI_MODEL }
        }
    }
}

/**
 * Stores user-entered manual API keys & dynamic model IDs for Gemini AI and Muse/Meta AI (OpenRouter)
 * locally in private SharedPreferences. No keys are ever hardcoded.
 */
class AiApiPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<AiApiConfig> = _config.asStateFlow()

    fun saveConfig(
        geminiApiKey: String,
        geminiModelName: String,
        museApiKey: String,
        museModelName: String
    ) {
        val cleanGeminiKey = geminiApiKey.trim()
        val cleanGeminiModel = AiApiConfig.normalizeGeminiModelId(geminiModelName)
        val cleanMuseKey = museApiKey.trim()
        val cleanMuseModel = museModelName.trim().ifBlank { AiApiConfig.DEFAULT_MUSE_MODEL }
        prefs.edit()
            .putString(KEY_GEMINI, cleanGeminiKey)
            .putString(KEY_GEMINI_MODEL, cleanGeminiModel)
            .putString(KEY_MUSE, cleanMuseKey)
            .putString(KEY_MUSE_MODEL, cleanMuseModel)
            .apply()
        _config.value = AiApiConfig(
            geminiApiKey = cleanGeminiKey,
            geminiModelName = cleanGeminiModel,
            museApiKey = cleanMuseKey,
            museModelName = cleanMuseModel
        )
    }

    private fun readConfig(): AiApiConfig {
        val savedGeminiModel = prefs.getString(KEY_GEMINI_MODEL, AiApiConfig.DEFAULT_GEMINI_MODEL).orEmpty()
        return AiApiConfig(
            geminiApiKey = prefs.getString(KEY_GEMINI, "").orEmpty(),
            geminiModelName = AiApiConfig.normalizeGeminiModelId(savedGeminiModel),
            museApiKey = prefs.getString(KEY_MUSE, "").orEmpty(),
            museModelName = prefs.getString(KEY_MUSE_MODEL, AiApiConfig.DEFAULT_MUSE_MODEL)
                .orEmpty()
                .ifBlank { AiApiConfig.DEFAULT_MUSE_MODEL }
        )
    }

    companion object {
        private const val PREFS_NAME = "beesurf_ai_keys"
        private const val KEY_GEMINI = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model_name"
        private const val KEY_MUSE = "muse_api_key"
        private const val KEY_MUSE_MODEL = "muse_model_name"
    }
}
