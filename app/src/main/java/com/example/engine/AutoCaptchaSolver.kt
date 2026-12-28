package com.example.engine

import android.util.Base64
import android.util.Log
import com.example.ai.AiApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val CAPTCHA_TAG = "BeeSurfAutoCaptcha"
private const val GEMINI_MODELS_BASE = "https://generativelanguage.googleapis.com/v1beta/models"

/**
 * Built-in Auto-Captcha Solver for BeeSurf WebView:
 * - Detects image/text captchas, math captchas, reCAPTCHA, hCaptcha, and Cloudflare Turnstile widgets
 * - Uses the user's configured Gemini AI Key & dynamic Model ID to solve image/text/math captchas
 * - Optionally routes reCAPTCHA / hCaptcha / Turnstile token challenges through CapSolver, 2Captcha, or NopeCHA
 *   when the user configures an optional single API key in Settings.
 */
object AutoCaptchaSolver {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Lightweight WebView content script injected on page load when Auto-Captcha Solver is enabled.
     * Observes both initial DOM and dynamic widgets via MutationObserver.
     */
    val DETECTION_CONTENT_SCRIPT_JS: String = """
        (function() {
          try {
            if (window.__beesurfCaptchaScannerInstalled) {
              if (typeof window.__beesurfScanCaptchas === 'function') {
                window.__beesurfScanCaptchas();
              }
              return;
            }
            window.__beesurfCaptchaScannerInstalled = true;

            var pendingTargets = {};
            var seq = 0;

            function setNativeValue(input, value) {
              try {
                var proto = Object.getPrototypeOf(input);
                var desc = Object.getOwnPropertyDescriptor(proto, 'value');
                if (desc && typeof desc.set === 'function') {
                  desc.set.call(input, value);
                } else {
                  input.value = value;
                }
                input.dispatchEvent(new Event('input', { bubbles: true }));
                input.dispatchEvent(new Event('change', { bubbles: true }));
                input.dispatchEvent(new KeyboardEvent('keyup', { bubbles: true, key: 'Enter' }));
              } catch (e) {}
            }

            window.__beesurfApplyCaptchaSolution = function(reqId, solution, errMsg) {
              var entry = pendingTargets[reqId];
              if (!entry) return;
              delete pendingTargets[reqId];
              if (errMsg || !solution) return;

              try {
                if (entry.kind === 'input' && entry.inputEl) {
                  setNativeValue(entry.inputEl, String(solution).trim());
                  entry.inputEl.setAttribute('data-beesurf-captcha-solved', '1');
                } else if (entry.kind === 'token') {
                  var selectors = [];
                  if (entry.provider === 'recaptcha') {
                    selectors = ['textarea[name="g-recaptcha-response"]', '#g-recaptcha-response'];
                  } else if (entry.provider === 'hcaptcha') {
                    selectors = ['textarea[name="h-captcha-response"]', 'textarea[name="g-recaptcha-response"]'];
                  } else if (entry.provider === 'turnstile') {
                    selectors = ['input[name="cf-turnstile-response"]', 'textarea[name="cf-turnstile-response"]'];
                  }
                  for (var i = 0; i < selectors.length; i++) {
                    var fields = document.querySelectorAll(selectors[i]);
                    for (var j = 0; j < fields.length; j++) {
                      setNativeValue(fields[j], String(solution).trim());
                    }
                  }
                  if (entry.widgetEl) {
                    var cbName = entry.widgetEl.getAttribute('data-callback');
                    if (cbName && typeof window[cbName] === 'function') {
                      window[cbName](String(solution).trim());
                    }
                  }
                }
              } catch (e) {}
            };

            function isVisible(el) {
              if (!el || !el.getBoundingClientRect) return false;
              var r = el.getBoundingClientRect();
              if (r.width < 12 || r.height < 12) return false;
              var cs = window.getComputedStyle(el);
              return cs && cs.display !== 'none' && cs.visibility !== 'hidden' && cs.opacity !== '0';
            }

            function looksLikeCaptchaText(str) {
              if (!str) return false;
              var s = String(str).toLowerCase();
              return s.indexOf('captcha') !== -1 ||
                     s.indexOf('securimage') !== -1 ||
                     s.indexOf('verify') !== -1 ||
                     s.indexOf('verification') !== -1 ||
                     s.indexOf('human') !== -1 ||
                     s.indexOf('security_code') !== -1 ||
                     s.indexOf('securitycode') !== -1 ||
                     s.indexOf('vcode') !== -1;
            }

            function findNearbyCaptchaInput(anchorEl) {
              var container = anchorEl.closest('form') || anchorEl.parentElement || document;
              var inputs = container.querySelectorAll('input[type="text"], input:not([type]), input[type="number"], input[type="tel"]');
              var best = null;
              for (var i = 0; i < inputs.length; i++) {
                var inp = inputs[i];
                if (!isVisible(inp) || inp.disabled || inp.readOnly) continue;
                if (inp.value && inp.value.trim().length > 0) continue;
                var meta = (inp.id || '') + ' ' + (inp.name || '') + ' ' + (inp.className || '') + ' ' + (inp.placeholder || '') + ' ' + (inp.getAttribute('aria-label') || '');
                if (looksLikeCaptchaText(meta)) return inp;
                if (!best) best = inp;
              }
              return best;
            }

            function extractImagePayload(el) {
              try {
                if (el.tagName === 'CANVAS') {
                  var dataUrl = el.toDataURL('image/png');
                  if (dataUrl && dataUrl.indexOf('data:image') === 0) return dataUrl;
                } else if (el.tagName === 'IMG' && el.complete && el.naturalWidth > 16 && el.naturalHeight > 12) {
                  try {
                    var c = document.createElement('canvas');
                    c.width = el.naturalWidth;
                    c.height = el.naturalHeight;
                    var ctx = c.getContext('2d');
                    if (ctx) {
                      ctx.drawImage(el, 0, 0);
                      var url = c.toDataURL('image/png');
                      if (url && url.indexOf('data:image') === 0) return url;
                    }
                  } catch (corsErr) {
                    // Tainted cross-origin canvas fallback: return image src URL for native OkHttp fetch
                  }
                  if (el.currentSrc || el.src) return el.currentSrc || el.src;
                }
              } catch (e) {}
              return '';
            }

            function scanMathCaptchas() {
              if (!window.BeeSurfCaptcha) return;
              var mathRegex = /(\d{1,3})\s*([+\-×xX*÷\/])\s*(\d{1,3})\s*=?\s*\??/;
              var inputs = document.querySelectorAll('input[type="text"], input:not([type]), input[type="number"]');
              for (var i = 0; i < inputs.length; i++) {
                var inp = inputs[i];
                if (!isVisible(inp) || inp.getAttribute('data-beesurf-captcha-handled') === '1') continue;
                if (inp.value && inp.value.trim().length > 0) continue;

                var labelText = '';
                if (inp.id) {
                  var lbl = document.querySelector('label[for="' + CSS.escape(inp.id) + '"]');
                  if (lbl) labelText += ' ' + (lbl.innerText || lbl.textContent || '');
                }
                if (inp.parentElement) {
                  labelText += ' ' + (inp.parentElement.innerText || '').slice(0, 160);
                }
                var meta = (inp.id || '') + ' ' + (inp.name || '') + ' ' + (inp.placeholder || '') + ' ' + labelText;
                var m = labelText.match(mathRegex) || (inp.placeholder || '').match(mathRegex);
                if (m && (looksLikeCaptchaText(meta) || labelText.indexOf('=') !== -1 || labelText.indexOf('?') !== -1)) {
                  inp.setAttribute('data-beesurf-captcha-handled', '1');
                  var reqId = 'cap_math_' + (++seq);
                  pendingTargets[reqId] = { kind: 'input', inputEl: inp };
                  window.BeeSurfCaptcha.solveMathCaptcha(reqId, m[0]);
                }
              }
            }

            function scanImageCaptchas() {
              if (!window.BeeSurfCaptcha) return;
              var mediaEls = document.querySelectorAll('img, canvas');
              for (var i = 0; i < mediaEls.length; i++) {
                var el = mediaEls[i];
                if (!isVisible(el) || el.getAttribute('data-beesurf-captcha-handled') === '1') continue;
                var meta = (el.id || '') + ' ' + (el.className || '') + ' ' + (el.getAttribute('alt') || '') + ' ' + (el.getAttribute('src') || '');
                if (!looksLikeCaptchaText(meta)) continue;

                var inputEl = findNearbyCaptchaInput(el);
                if (!inputEl) continue;

                var payload = extractImagePayload(el);
                if (!payload) continue;

                el.setAttribute('data-beesurf-captcha-handled', '1');
                inputEl.setAttribute('data-beesurf-captcha-handled', '1');
                var reqId = 'cap_img_' + (++seq);
                pendingTargets[reqId] = { kind: 'input', inputEl: inputEl };
                window.BeeSurfCaptcha.solveImageCaptcha(reqId, payload, document.title || '');
              }
            }

            function scanTokenWidgets() {
              if (!window.BeeSurfCaptcha) return;

              // 1. Google reCAPTCHA
              var recaps = document.querySelectorAll('.g-recaptcha[data-sitekey], [data-sitekey][class*="recaptcha"]');
              for (var r = 0; r < recaps.length; r++) {
                var el = recaps[r];
                if (el.getAttribute('data-beesurf-captcha-handled') === '1') continue;
                var siteKey = el.getAttribute('data-sitekey') || '';
                if (!siteKey) continue;
                el.setAttribute('data-beesurf-captcha-handled', '1');
                var reqId = 'cap_rc_' + (++seq);
                pendingTargets[reqId] = { kind: 'token', provider: 'recaptcha', widgetEl: el };
                window.BeeSurfCaptcha.solveTokenCaptcha(reqId, 'recaptcha', siteKey, window.location.href);
              }

              // 2. hCaptcha
              var hcaps = document.querySelectorAll('.h-captcha[data-sitekey], [data-hcaptcha-widget-id], iframe[src*="hcaptcha.com"]');
              for (var h = 0; h < hcaps.length; h++) {
                var hel = hcaps[h];
                if (hel.getAttribute('data-beesurf-captcha-handled') === '1') continue;
                var hKey = hel.getAttribute('data-sitekey') || '';
                if (!hKey && hel.tagName === 'IFRAME') {
                  var hm = (hel.src || '').match(/[?&]sitekey=([^&]+)/i);
                  if (hm) hKey = decodeURIComponent(hm[1]);
                }
                if (!hKey) continue;
                hel.setAttribute('data-beesurf-captcha-handled', '1');
                var hReqId = 'cap_hc_' + (++seq);
                pendingTargets[hReqId] = { kind: 'token', provider: 'hcaptcha', widgetEl: hel };
                window.BeeSurfCaptcha.solveTokenCaptcha(hReqId, 'hcaptcha', hKey, window.location.href);
              }

              // 3. Cloudflare Turnstile
              var turns = document.querySelectorAll('.cf-turnstile[data-sitekey], iframe[src*="challenges.cloudflare.com"]');
              for (var t = 0; t < turns.length; t++) {
                var tel = turns[t];
                if (tel.getAttribute('data-beesurf-captcha-handled') === '1') continue;
                var tKey = tel.getAttribute('data-sitekey') || '';
                if (!tKey && tel.tagName === 'IFRAME') {
                  var tm = (tel.src || '').match(/\/0x[0-9a-zA-Z_-]+/);
                  if (tm) tKey = tm[0].slice(1);
                }
                if (!tKey) continue;
                tel.setAttribute('data-beesurf-captcha-handled', '1');
                var tReqId = 'cap_cf_' + (++seq);
                pendingTargets[tReqId] = { kind: 'token', provider: 'turnstile', widgetEl: tel };
                window.BeeSurfCaptcha.solveTokenCaptcha(tReqId, 'turnstile', tKey, window.location.href);
              }
            }

            window.__beesurfScanCaptchas = function() {
              try {
                scanMathCaptchas();
                scanImageCaptchas();
                scanTokenWidgets();
              } catch (e) {}
            };

            window.__beesurfScanCaptchas();
            setTimeout(window.__beesurfScanCaptchas, 900);

            if (typeof MutationObserver !== 'undefined' && document.body) {
              var timer = null;
              var observer = new MutationObserver(function() {
                if (timer) clearTimeout(timer);
                timer = setTimeout(window.__beesurfScanCaptchas, 500);
              });
              observer.observe(document.body, { childList: true, subtree: true });
            }
          } catch (e) {}
        })();
    """.trimIndent()

    /**
     * Solves simple math captcha expressions locally with instant accuracy, falling back to Gemini AI
     * for non-trivial expressions when a Gemini API key is configured.
     */
    suspend fun solveMathCaptcha(
        expression: String,
        geminiApiKey: String,
        geminiModelName: String
    ): Result<String> {
        val localMatch = Regex("""(\d{1,4})\s*([+\-×xX*÷/])\s*(\d{1,4})""").find(expression)
        if (localMatch != null) {
            val a = localMatch.groupValues[1].toLongOrNull()
            val op = localMatch.groupValues[2]
            val b = localMatch.groupValues[3].toLongOrNull()
            if (a != null && b != null) {
                val ans: Long? = when (op) {
                    "+" -> a + b
                    "-" -> a - b
                    "*", "x", "X", "×" -> a * b
                    "/", "÷" -> if (b != 0L) a / b else null
                    else -> null
                }
                if (ans != null) return Result.success(ans.toString())
            }
        }
        if (geminiApiKey.isBlank()) {
            return Result.failure(IllegalStateException("Gemini API key not configured"))
        }
        return solveTextWithGemini(
            apiKey = geminiApiKey,
            modelName = geminiModelName,
            prompt = "Solve this math captcha and reply ONLY with the final number, nothing else: $expression"
        )
    }

    /**
     * Solves image/text captchas using the user's configured Gemini API Key and dynamic Gemini Model ID.
     * Supports both `data:image/...;base64,...` strings and remote `https://` image URLs.
     */
    suspend fun solveImageCaptchaWithGemini(
        apiKey: String,
        modelName: String,
        imageDataOrUrl: String,
        pageUrl: String,
        cookieHeader: String,
        userAgent: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key required for Auto-Captcha"))
        }
        runCatching {
            val (mimeType, base64Data) = if (imageDataOrUrl.startsWith("data:image", ignoreCase = true)) {
                val commaIdx = imageDataOrUrl.indexOf(',')
                if (commaIdx <= 0) error("Invalid captcha data URL")
                val header = imageDataOrUrl.substring(5, commaIdx)
                val mime = header.substringBefore(';').ifBlank { "image/png" }
                mime to imageDataOrUrl.substring(commaIdx + 1)
            } else if (imageDataOrUrl.startsWith("http://") || imageDataOrUrl.startsWith("https://")) {
                downloadCaptchaImage(imageDataOrUrl, pageUrl, cookieHeader, userAgent)
            } else {
                error("Unsupported captcha image format")
            }

            val parts = JSONArray().apply {
                put(
                    JSONObject().put(
                        "text",
                        "Read the text characters or solve the math equation shown in this captcha image. Reply ONLY with the exact answer string, with no explanation, quotes, or extra whitespace."
                    )
                )
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().apply {
                            put("mime_type", mimeType)
                            put("data", base64Data)
                        }
                    )
                )
            }
            val payload = JSONObject().put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", parts)
                    }
                )
            )

            callGeminiRest(apiKey, modelName, payload)
                .trim()
                .removeSurrounding("\"")
                .removeSurrounding("'")
                .lines()
                .firstOrNull()
                .orEmpty()
                .trim()
                .ifBlank { error("Empty Gemini captcha answer") }
        }.onFailure {
            Log.w(CAPTCHA_TAG, "Gemini image captcha solve failed: ${it.message}")
        }
    }

    /**
     * Downloads a captcha image. The image URL comes from page JavaScript (including ad iframes),
     * so the page's cookies are sent only to the page's own origin, also after redirects.
     */
    private fun downloadCaptchaImage(
        imageUrl: String,
        pageUrl: String,
        cookieHeader: String,
        userAgent: String
    ): Pair<String, String> {
        val client = httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        val page = pageUrl.toHttpUrlOrNull()
        var url = imageUrl.toHttpUrlOrNull() ?: error("Invalid captcha image URL")

        repeat(5) {
            val sameOrigin = page != null &&
                page.scheme == url.scheme && page.host == url.host && page.port == url.port
            val request = Request.Builder()
                .url(url)
                .apply {
                    if (page != null) {
                        val referer = if (sameOrigin) pageUrl else "${page.scheme}://${page.host}/"
                        addHeader("Referer", referer)
                    }
                    if (sameOrigin && cookieHeader.isNotBlank()) addHeader("Cookie", cookieHeader)
                    if (userAgent.isNotBlank()) addHeader("User-Agent", userAgent)
                }
                .build()
            client.newCall(request).execute().use { resp ->
                if (resp.isRedirect) {
                    url = resp.header("Location")?.let { url.resolve(it) }
                        ?: error("Invalid captcha redirect")
                } else {
                    if (!resp.isSuccessful) error("Could not download captcha image (HTTP ${resp.code})")
                    val mime = resp.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
                    if (!mime.startsWith("image/", ignoreCase = true)) error("Captcha URL is not an image")
                    val bytes = resp.body?.bytes() ?: error("Empty captcha image")
                    return mime to Base64.encodeToString(bytes, Base64.NO_WRAP)
                }
            }
        }
        error("Too many captcha redirects")
    }

    /**
     * Solves reCAPTCHA / hCaptcha / Cloudflare Turnstile token widgets using the optional single
     * third-party solver API key configured in Settings (CapSolver, 2Captcha, or NopeCHA).
     */
    suspend fun solveTokenCaptchaWithProvider(
        apiKey: String,
        provider: String,
        siteKey: String,
        pageUrl: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No external captcha solver key configured"))
        }
        runCatching {
            when {
                cleanKey.startsWith("CAP-", ignoreCase = true) -> {
                    solveViaCapSolver(cleanKey, provider, siteKey, pageUrl)
                }
                cleanKey.matches(Regex("^[0-9a-fA-F]{32}$")) -> {
                    solveVia2Captcha(cleanKey, provider, siteKey, pageUrl)
                }
                else -> {
                    solveViaNopeCha(cleanKey, provider, siteKey, pageUrl)
                }
            }
        }.onFailure {
            Log.w(CAPTCHA_TAG, "Token captcha solve failed ($provider): ${it.message}")
        }
    }

    private suspend fun solveTextWithGemini(
        apiKey: String,
        modelName: String,
        prompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    }
                )
            )
            callGeminiRest(apiKey, modelName, payload).trim()
        }
    }

    private fun callGeminiRest(apiKey: String, modelName: String, payload: JSONObject): String {
        val cleanModel = AiApiConfig.normalizeGeminiModelId(modelName)
        val encodedModel = URLEncoder.encode(cleanModel, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
        val request = Request.Builder()
            .url("$GEMINI_MODELS_BASE/$encodedModel:generateContent?key=$encodedKey")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val msg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                }.getOrNull()
                error(msg?.takeIf { it.isNotBlank() } ?: "Gemini HTTP ${response.code}")
            }
            val root = JSONObject(raw)
            val parts = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: error("No Gemini response parts")
            return buildString {
                for (i in 0 until parts.length()) {
                    append(parts.optJSONObject(i)?.optString("text").orEmpty())
                }
            }
        }
    }

    private suspend fun solveViaCapSolver(
        apiKey: String,
        provider: String,
        siteKey: String,
        pageUrl: String
    ): String {
        val taskType = when (provider.lowercase()) {
            "hcaptcha" -> "HCaptchaTaskProxyLess"
            "turnstile" -> "AntiTurnstileTaskProxyLess"
            else -> "ReCaptchaV2TaskProxyLess"
        }
        val createPayload = JSONObject().apply {
            put("clientKey", apiKey)
            put(
                "task",
                JSONObject().apply {
                    put("type", taskType)
                    put("websiteURL", pageUrl)
                    put("websiteKey", siteKey)
                }
            )
        }
        val createReq = Request.Builder()
            .url("https://api.capsolver.com/createTask")
            .post(createPayload.toString().toRequestBody(jsonMediaType))
            .build()

        val taskId = httpClient.newCall(createReq).execute().use { resp ->
            val json = JSONObject(resp.body?.string().orEmpty())
            if (json.optInt("errorId", 1) != 0) {
                error(json.optString("errorDescription", "CapSolver createTask failed"))
            }
            json.optString("taskId").ifBlank { error("CapSolver returned empty taskId") }
        }

        repeat(20) {
            delay(2500L)
            val pollPayload = JSONObject().apply {
                put("clientKey", apiKey)
                put("taskId", taskId)
            }
            val pollReq = Request.Builder()
                .url("https://api.capsolver.com/getTaskResult")
                .post(pollPayload.toString().toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(pollReq).execute().use { resp ->
                val json = JSONObject(resp.body?.string().orEmpty())
                if (json.optString("status") == "ready") {
                    val sol = json.optJSONObject("solution")
                    val token = sol?.optString("gRecaptchaResponse")
                        ?.ifBlank { sol.optString("token") }
                        .orEmpty()
                    if (token.isNotBlank()) return token
                }
            }
        }
        error("CapSolver timed out")
    }

    private suspend fun solveVia2Captcha(
        apiKey: String,
        provider: String,
        siteKey: String,
        pageUrl: String
    ): String {
        val taskType = when (provider.lowercase()) {
            "hcaptcha" -> "HCaptchaTaskProxyless"
            "turnstile" -> "TurnstileTaskProxyless"
            else -> "RecaptchaV2TaskProxyless"
        }
        val createPayload = JSONObject().apply {
            put("clientKey", apiKey)
            put(
                "task",
                JSONObject().apply {
                    put("type", taskType)
                    put("websiteURL", pageUrl)
                    put("websiteKey", siteKey)
                }
            )
        }
        val createReq = Request.Builder()
            .url("https://api.2captcha.com/createTask")
            .post(createPayload.toString().toRequestBody(jsonMediaType))
            .build()
        val taskId = httpClient.newCall(createReq).execute().use { resp ->
            val json = JSONObject(resp.body?.string().orEmpty())
            if (json.optInt("errorId", 1) != 0) {
                error(json.optString("errorDescription", "2Captcha createTask failed"))
            }
            json.opt("taskId")?.toString()?.ifBlank { error("2Captcha returned empty taskId") }
                ?: error("2Captcha returned empty taskId")
        }

        repeat(24) {
            delay(3000L)
            val pollPayload = JSONObject().apply {
                put("clientKey", apiKey)
                put("taskId", taskId)
            }
            val pollReq = Request.Builder()
                .url("https://api.2captcha.com/getTaskResult")
                .post(pollPayload.toString().toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(pollReq).execute().use { resp ->
                val json = JSONObject(resp.body?.string().orEmpty())
                if (json.optString("status") == "ready") {
                    val sol = json.optJSONObject("solution")
                    val token = sol?.optString("gRecaptchaResponse")
                        ?.ifBlank { sol.optString("token") }
                        .orEmpty()
                    if (token.isNotBlank()) return token
                }
            }
        }
        error("2Captcha timed out")
    }

    private suspend fun solveViaNopeCha(
        apiKey: String,
        provider: String,
        siteKey: String,
        pageUrl: String
    ): String {
        val nopeType = when (provider.lowercase()) {
            "hcaptcha" -> "hcaptcha"
            "turnstile" -> "turnstile"
            else -> "recaptcha2"
        }
        val createPayload = JSONObject().apply {
            put("key", apiKey)
            put("type", nopeType)
            put("sitekey", siteKey)
            put("url", pageUrl)
        }
        val createReq = Request.Builder()
            .url("https://api.nopecha.com/token/")
            .post(createPayload.toString().toRequestBody(jsonMediaType))
            .build()
        val jobId = httpClient.newCall(createReq).execute().use { resp ->
            val json = JSONObject(resp.body?.string().orEmpty())
            json.optString("data").ifBlank { error(json.optString("message", "NopeCHA create failed")) }
        }

        repeat(20) {
            delay(2500L)
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val encodedId = URLEncoder.encode(jobId, "UTF-8")
            val pollReq = Request.Builder()
                .url("https://api.nopecha.com/token/?key=$encodedKey&id=$encodedId")
                .get()
                .build()
            httpClient.newCall(pollReq).execute().use { resp ->
                val json = JSONObject(resp.body?.string().orEmpty())
                val data = json.optString("data")
                if (data.isNotBlank() && !json.has("error")) {
                    return data
                }
            }
        }
        error("NopeCHA timed out")
    }
}
