package com.example.ai

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "BeeSurfAiController"
private const val GEMINI_BASE_URL =
    "https://generativelanguage.googleapis.com/v1beta/models"
private const val OPENROUTER_ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"

enum class AiAssistantMode(
    val title: String,
    val subtitle: String,
    val systemPrompt: String
) {
    GEMINI(
        title = "Gemini AI",
        subtitle = "Google AI",
        systemPrompt = "You are Gemini AI inside the BeeSurf mobile browser. Give concise, accurate, helpful answers formatted cleanly for mobile reading. When given a webpage title and URL, focus on summarizing, explaining, or answering questions directly relevant to that page."
    ),
    MUSE(
        title = "Muse AI",
        subtitle = "Meta Agent",
        systemPrompt = "You are Muse AI (Meta Llama Agent) inside the BeeSurf mobile browser. Break complex questions into clear action points, comparisons, creative ideas, or structured steps tailored for mobile reading."
    )
}

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val mode: AiAssistantMode,
    val timestamp: Long = System.currentTimeMillis()
)

sealed interface AiGenerationState {
    data object Idle : AiGenerationState
    data object Loading : AiGenerationState
    data class Streaming(val partialText: String) : AiGenerationState
    data class Error(val message: String) : AiGenerationState
}

data class AiAssistantUiState(
    val mode: AiAssistantMode = AiAssistantMode.GEMINI,
    val messages: List<AiChatMessage> = emptyList(),
    val generationState: AiGenerationState = AiGenerationState.Idle,
    val apiConfig: AiApiConfig = AiApiConfig(),
    val missingKeyPromptMode: AiAssistantMode? = null
)

/**
 * Direct BYOK HTTPS controller for Gemini AI (Google AI Studio REST API)
 * and Muse AI / Meta AI (OpenRouter Chat Completions API) with zero Firebase AI or App Check dependencies.
 */
class GeminiAssistantController(
    private val scope: CoroutineScope,
    private val apiPreferences: AiApiPreferences
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val _state = MutableStateFlow(
        AiAssistantUiState(apiConfig = apiPreferences.config.value)
    )
    val state: StateFlow<AiAssistantUiState> = _state.asStateFlow()

    private var activeJob: Job? = null

    init {
        scope.launch {
            apiPreferences.config.collect { config ->
                _state.update { it.copy(apiConfig = config) }
            }
        }
    }

    fun setMode(mode: AiAssistantMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun saveApiConfig(
        geminiApiKey: String,
        geminiModelName: String,
        museApiKey: String,
        museModelName: String
    ) {
        apiPreferences.saveConfig(geminiApiKey, geminiModelName, museApiKey, museModelName)
        _state.update {
            it.copy(
                apiConfig = apiPreferences.config.value,
                missingKeyPromptMode = null,
                generationState = if (it.generationState is AiGenerationState.Error) {
                    AiGenerationState.Idle
                } else {
                    it.generationState
                }
            )
        }
    }

    fun dismissMissingKeyPrompt() {
        _state.update { it.copy(missingKeyPromptMode = null) }
    }

    fun clearConversation() {
        activeJob?.cancel()
        _state.update {
            it.copy(
                messages = emptyList(),
                generationState = AiGenerationState.Idle
            )
        }
    }

    fun sendPrompt(
        rawPrompt: String,
        pageTitle: String? = null,
        pageUrl: String? = null
    ) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return

        val currentMode = _state.value.mode
        val config = apiPreferences.config.value

        // Check required manual API key first; prompt settings immediately if missing
        val activeKey = when (currentMode) {
            AiAssistantMode.GEMINI -> config.geminiApiKey
            AiAssistantMode.MUSE -> config.museApiKey
        }
        if (activeKey.isBlank()) {
            _state.update {
                it.copy(
                    missingKeyPromptMode = currentMode,
                    generationState = AiGenerationState.Error(
                        if (currentMode == AiAssistantMode.GEMINI) {
                            "Please enter your Gemini AI API Key in AI Settings (gear icon) first."
                        } else {
                            "Please enter your Muse / OpenRouter API Key in AI Settings (gear icon) first."
                        }
                    )
                )
            }
            return
        }

        activeJob?.cancel()
        val priorMessages = _state.value.messages.filter { it.mode == currentMode }.takeLast(10)

        val userMsg = AiChatMessage(
            isUser = true,
            text = prompt,
            mode = currentMode
        )

        _state.update {
            it.copy(
                messages = it.messages + userMsg,
                generationState = AiGenerationState.Loading,
                missingKeyPromptMode = null
            )
        }

        val pageContextHeader = buildString {
            if (!pageUrl.isNullOrBlank() && pageUrl.startsWith("http")) {
                append("[Active Browser Page Context]\n")
                if (!pageTitle.isNullOrBlank()) append("Title: ").append(pageTitle).append('\n')
                append("URL: ").append(pageUrl)
            }
        }

        activeJob = scope.launch {
            try {
                val replyText = withTimeout(60_000L) {
                    when (currentMode) {
                        AiAssistantMode.GEMINI -> requestGeminiDirect(
                            apiKey = config.geminiApiKey,
                            modelName = config.geminiModelName,
                            systemPrompt = currentMode.systemPrompt,
                            pageContext = pageContextHeader,
                            priorMessages = priorMessages,
                            userPrompt = prompt
                        )

                        AiAssistantMode.MUSE -> requestOpenRouterDirect(
                            apiKey = config.museApiKey,
                            modelName = config.museModelName,
                            systemPrompt = currentMode.systemPrompt,
                            pageContext = pageContextHeader,
                            priorMessages = priorMessages,
                            userPrompt = prompt
                        )
                    }
                }

                val cleaned = replyText.trim()
                if (cleaned.isNotEmpty()) {
                    val reply = AiChatMessage(
                        isUser = false,
                        text = cleaned,
                        mode = currentMode
                    )
                    _state.update {
                        it.copy(
                            messages = it.messages + reply,
                            generationState = AiGenerationState.Idle
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            generationState = AiGenerationState.Error(
                                "The model returned an empty response. Please try again."
                            )
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI HTTPS request timed out", e)
                _state.update {
                    it.copy(
                        generationState = AiGenerationState.Error(
                            "Request timed out after 60 seconds. Check your connection and try again."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Direct AI request failed", e)
                _state.update {
                    it.copy(
                        generationState = AiGenerationState.Error(
                            e.localizedMessage ?: "AI request failed. Please verify your API key."
                        )
                    )
                }
            }
        }
    }

    private suspend fun requestGeminiDirect(
        apiKey: String,
        modelName: String,
        systemPrompt: String,
        pageContext: String,
        priorMessages: List<AiChatMessage>,
        userPrompt: String
    ): String = withContext(Dispatchers.IO) {
        val contents = JSONArray()
        priorMessages.forEach { msg ->
            contents.put(
                JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", msg.text.take(1200))))
                }
            )
        }
        val finalPrompt = if (pageContext.isNotBlank()) {
            "$pageContext\n\n$userPrompt"
        } else {
            userPrompt
        }
        contents.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", finalPrompt)))
            }
        )

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemPrompt))
                )
            )
            put("contents", contents)
        }

        val cleanModel = AiApiConfig.normalizeGeminiModelId(modelName)
        val encodedModel = URLEncoder.encode(cleanModel, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val request = Request.Builder()
            .url("$GEMINI_BASE_URL/$encodedModel:generateContent?key=$encodedKey")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiError = runCatching {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message")
                }.getOrNull()
                throw IllegalStateException(
                    apiError?.takeIf { it.isNotBlank() }
                        ?: "Gemini API error (HTTP ${response.code}). Check your Gemini API key."
                )
            }
            val root = JSONObject(rawBody)
            val candidates = root.optJSONArray("candidates")
                ?: throw IllegalStateException("Gemini returned no candidates.")
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IllegalStateException("Gemini returned empty content.")
            buildString {
                for (i in 0 until parts.length()) {
                    append(parts.optJSONObject(i)?.optString("text").orEmpty())
                }
            }
        }
    }

    private suspend fun requestOpenRouterDirect(
        apiKey: String,
        modelName: String,
        systemPrompt: String,
        pageContext: String,
        priorMessages: List<AiChatMessage>,
        userPrompt: String
    ): String = withContext(Dispatchers.IO) {
        val messages = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                }
            )
            priorMessages.forEach { msg ->
                put(
                    JSONObject().apply {
                        put("role", if (msg.isUser) "user" else "assistant")
                        put("content", msg.text.take(1200))
                    }
                )
            }
            val finalPrompt = if (pageContext.isNotBlank()) {
                "$pageContext\n\n$userPrompt"
            } else {
                userPrompt
            }
            put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", finalPrompt)
                }
            )
        }

        val payload = JSONObject().apply {
            put("model", modelName.ifBlank { AiApiConfig.DEFAULT_MUSE_MODEL })
            put("messages", messages)
        }

        val request = Request.Builder()
            .url(OPENROUTER_ENDPOINT)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("HTTP-Referer", "https://beesurf.app")
            .addHeader("X-Title", "BeeSurf Browser")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiError = runCatching {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message")
                }.getOrNull()
                throw IllegalStateException(
                    apiError?.takeIf { it.isNotBlank() }
                        ?: "Muse/OpenRouter API error (HTTP ${response.code}). Check your key and model."
                )
            }
            val root = JSONObject(rawBody)
            val choices = root.optJSONArray("choices")
                ?: throw IllegalStateException("OpenRouter returned no choices.")
            choices.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
        }
    }
}
