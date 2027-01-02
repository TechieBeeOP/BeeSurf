package com.example.engine

import android.net.Uri
import android.webkit.URLUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

data class MediaRequestHeaders(
    val referer: String = "",
    val userAgent: String = "",
    val cookie: String = ""
)

data class HlsEncryptionInfo(
    val method: String,
    val keyUri: String?,
    val ivHex: String?
)

data class HlsSegmentEntry(
    val url: String,
    val durationSeconds: Double,
    val sequenceNumber: Long,
    val encryption: HlsEncryptionInfo? = null
)

data class HlsParsedMediaPlaylist(
    val playlistUrl: String,
    val segments: List<HlsSegmentEntry>,
    val initMapUrl: String? = null,
    val totalDurationSeconds: Double = 0.0,
    val isFmp4: Boolean = false
)

/**
 * Live network inspector that probes candidate media URLs with real WebView session headers:
 * - Expands HLS (.m3u8) Master playlists into selectable quality variants with Resolution, Duration, Part count & ~Size.
 * - Parses HLS Media playlists for segment count, duration, AES-128 key metadata, and fMP4 init maps.
 * - Probes direct MP4/WebM/Audio streams via HEAD / Range GET for exact Content-Length.
 * - Flags clips strictly smaller than 1 MB as small previews (e.g. hover thumbnails) while ignoring raw .ts chunk spam.
 */
object MediaStreamInspector {

    const val SMALL_PREVIEW_THRESHOLD_BYTES: Long = 1_048_576L // 1 MB

    private val probeClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val ignoredExtensions = setOf(
        ".ts", ".m4s", ".cmfv", ".cmfa", ".vtt", ".srt", ".ass", ".ttml",
        ".jpg", ".jpeg", ".png", ".webp", ".gif", ".svg", ".ico",
        ".css", ".js", ".mjs", ".woff", ".woff2", ".ttf", ".json", ".xml", ".html", ".htm"
    )

    private val resolutionRegex = Regex("(\\d{3,4})\\s*[xX]\\s*(\\d{3,4})")
    private val heightHintRegex = Regex("(?:^|[^0-9])(2160|1440|1080|720|540|480|360|240)p(?:[^a-zA-Z0-9]|$)", RegexOption.IGNORE_CASE)

    enum class CandidateKind {
        HLS,
        DIRECT_VIDEO,
        DIRECT_AUDIO,
        IGNORE
    }

    fun classifyUrl(url: String): CandidateKind {
        val trimmed = url.trim()
        if (!UrlResolver.isSafeBrowsableUrl(trimmed)) return CandidateKind.IGNORE
        val lower = trimmed.lowercase()
        val path = try {
            Uri.parse(trimmed).path?.lowercase().orEmpty()
        } catch (_: Exception) {
            lower.substringBefore('?')
        }

        if (ignoredExtensions.any { path.endsWith(it) }) return CandidateKind.IGNORE
        if (lower.contains(".ts?") || lower.contains(".m4s?") || lower.contains("/seg-") && path.endsWith(".ts")) {
            return CandidateKind.IGNORE
        }

        return when {
            path.endsWith(".m3u8") || path.endsWith(".m3u") ||
                lower.contains(".m3u8?") || lower.contains("format=m3u8") ||
                (lower.contains("/hls/") && lower.contains("m3u8")) -> CandidateKind.HLS

            (lower.contains("googlevideo.com/videoplayback") &&
                (lower.contains("mime=audio") || lower.contains("mime%3daudio"))) ||
                path.endsWith(".mp3") || path.endsWith(".m4a") || path.endsWith(".aac") ||
                path.endsWith(".ogg") || path.endsWith(".flac") ||
                lower.contains(".mp3?") || lower.contains(".m4a?") ||
                lower.contains("mime=audio") || lower.contains("mime%3daudio") -> CandidateKind.DIRECT_AUDIO

            lower.contains("googlevideo.com/videoplayback") ||
                path.endsWith(".mp4") || path.endsWith(".m4v") || path.endsWith(".webm") ||
                path.endsWith(".mkv") || path.endsWith(".mov") ||
                lower.contains(".mp4?") || lower.contains(".webm?") ||
                lower.contains("mime=video") || lower.contains("mime%3dvideo") -> CandidateKind.DIRECT_VIDEO

            else -> CandidateKind.IGNORE
        }
    }

    suspend fun inspectCandidate(
        url: String,
        pageTitle: String,
        sourcePageHost: String,
        headers: MediaRequestHeaders,
        hintQuality: String? = null,
        hintDurationSec: Double = 0.0,
        isDrm: Boolean = false
    ): List<DetectedMediaResource> = withContext(Dispatchers.IO) {
        when (classifyUrl(url)) {
            CandidateKind.IGNORE -> emptyList()
            CandidateKind.HLS -> inspectHlsPlaylist(
                playlistUrl = url,
                pageTitle = pageTitle,
                sourcePageHost = sourcePageHost,
                headers = headers,
                isDrm = isDrm
            )
            CandidateKind.DIRECT_VIDEO -> {
                inspectDirectMedia(
                    url = url,
                    isAudio = false,
                    pageTitle = pageTitle,
                    sourcePageHost = sourcePageHost,
                    headers = headers,
                    hintQuality = hintQuality,
                    hintDurationSec = hintDurationSec,
                    isDrm = isDrm
                )?.let { listOf(it) } ?: emptyList()
            }
            CandidateKind.DIRECT_AUDIO -> {
                inspectDirectMedia(
                    url = url,
                    isAudio = true,
                    pageTitle = pageTitle,
                    sourcePageHost = sourcePageHost,
                    headers = headers,
                    hintQuality = hintQuality,
                    hintDurationSec = hintDurationSec,
                    isDrm = isDrm
                )?.let { listOf(it) } ?: emptyList()
            }
        }
    }

    private suspend fun inspectHlsPlaylist(
        playlistUrl: String,
        pageTitle: String,
        sourcePageHost: String,
        headers: MediaRequestHeaders,
        isDrm: Boolean
    ): List<DetectedMediaResource> {
        val content = fetchText(playlistUrl, headers) ?: return emptyList()
        if (!content.contains("#EXTM3U", ignoreCase = true)) {
            return emptyList()
        }

        val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }

        // Master Playlist with #EXT-X-STREAM-INF quality variants
        if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            val audioGroups = parseAudioGroups(lines, playlistUrl)
            val variants = parseMasterVariants(lines, playlistUrl, audioGroups)
                .distinctBy { it.url }
                .take(8)

            if (variants.isEmpty()) return emptyList()

            return coroutineScope {
                variants.map { variant ->
                    async(Dispatchers.IO) {
                        val mediaPlaylist = fetchAndParseMediaPlaylist(variant.url, headers)
                        val durationSec = mediaPlaylist?.totalDurationSeconds ?: 0.0
                        val partCount = mediaPlaylist?.segments?.size ?: 0

                        val estimatedBytes = estimateHlsSizeBytes(
                            bandwidth = variant.bandwidth,
                            durationSec = durationSec,
                            partCount = partCount,
                            firstSegmentUrl = mediaPlaylist?.segments?.firstOrNull()?.url,
                            headers = headers
                        )

                        val height = variant.height.takeIf { it > 0 } ?: extractHeightFromText(variant.url)
                        val resLabel = variant.resolutionLabel ?: inferResolutionLabel(height)
                        val quality = when {
                            height > 0 -> "${height}p"
                            !variant.name.isNullOrBlank() -> variant.name
                            else -> "HLS"
                        }
                        val fileName = buildCleanHlsFileName(
                            variantUrl = variant.url,
                            pageTitle = pageTitle,
                            qualityTag = quality
                        )

                        DetectedMediaResource(
                            id = UUID.randomUUID().toString(),
                            url = variant.url,
                            title = fileName,
                            format = "HLS",
                            qualityLabel = quality,
                            mimeType = "video/mp4",
                            isDrmProtected = isDrm,
                            sourcePageHost = sourcePageHost,
                            sizeBytes = estimatedBytes,
                            isEstimatedSize = estimatedBytes > 0L,
                            resolutionLabel = resLabel,
                            videoHeight = height,
                            durationSeconds = durationSec,
                            segmentCount = partCount,
                            isHlsPlaylist = true,
                            isSmallPreview = estimatedBytes in 1L until SMALL_PREVIEW_THRESHOLD_BYTES && durationSec in 0.1..15.0,
                            refererUrl = headers.referer,
                            userAgent = headers.userAgent,
                            cookieHeader = headers.cookie,
                            audioTrackUrl = variant.audioTrackUrl
                        )
                    }
                }.awaitAll()
            }
        }

        // Single Media Playlist with #EXTINF segments
        val parsed = parseMediaPlaylistText(playlistUrl, content)
        if (parsed.segments.isEmpty()) return emptyList()

        val estimatedBytes = estimateHlsSizeBytes(
            bandwidth = 0L,
            durationSec = parsed.totalDurationSeconds,
            partCount = parsed.segments.size,
            firstSegmentUrl = parsed.segments.firstOrNull()?.url,
            headers = headers
        )
        val height = extractHeightFromText(playlistUrl)
        val resLabel = inferResolutionLabel(height)
        val quality = if (height > 0) "${height}p" else "HLS"
        val fileName = buildCleanHlsFileName(
            variantUrl = playlistUrl,
            pageTitle = pageTitle,
            qualityTag = quality
        )

        return listOf(
            DetectedMediaResource(
                id = UUID.randomUUID().toString(),
                url = playlistUrl,
                title = fileName,
                format = "HLS",
                qualityLabel = quality,
                mimeType = "video/mp4",
                isDrmProtected = isDrm,
                sourcePageHost = sourcePageHost,
                sizeBytes = estimatedBytes,
                isEstimatedSize = estimatedBytes > 0L,
                resolutionLabel = resLabel,
                videoHeight = height,
                durationSeconds = parsed.totalDurationSeconds,
                segmentCount = parsed.segments.size,
                isHlsPlaylist = true,
                isSmallPreview = estimatedBytes in 1L until SMALL_PREVIEW_THRESHOLD_BYTES && parsed.totalDurationSeconds in 0.1..15.0,
                refererUrl = headers.referer,
                userAgent = headers.userAgent,
                cookieHeader = headers.cookie
            )
        )
    }

    private fun inspectDirectMedia(
        url: String,
        isAudio: Boolean,
        pageTitle: String,
        sourcePageHost: String,
        headers: MediaRequestHeaders,
        hintQuality: String?,
        hintDurationSec: Double,
        isDrm: Boolean
    ): DetectedMediaResource? {
        val probe = probeDirectContentMeta(url, headers)
        val contentType = probe.contentType.lowercase()

        // Ignore HTML error pages or invalid non-media redirects
        if (contentType.startsWith("text/html") || contentType.startsWith("application/json")) {
            return null
        }

        val cleanPath = try {
            Uri.parse(url).path?.lowercase().orEmpty()
        } catch (_: Exception) {
            ""
        }
        val (format, mime) = when {
            isAudio && (cleanPath.endsWith(".m4a") || contentType.contains("mp4")) -> "M4A" to "audio/mp4"
            isAudio && (cleanPath.endsWith(".aac") || contentType.contains("aac")) -> "AAC" to "audio/aac"
            isAudio -> "MP3" to "audio/mpeg"
            cleanPath.endsWith(".webm") || contentType.contains("webm") -> "WEBM" to "video/webm"
            cleanPath.endsWith(".mkv") || contentType.contains("matroska") -> "MKV" to "video/x-matroska"
            else -> "MP4" to "video/mp4"
        }

        val guessedName = URLUtil.guessFileName(url, probe.contentDisposition, mime)
            .takeIf { it.isNotBlank() && it != "downloadfile.bin" }
            ?: run {
                val stem = sanitizeStem(pageTitle).ifBlank { "video_${System.currentTimeMillis() % 100000}" }
                "$stem.${format.lowercase()}"
            }

        val heightFromHint = hintQuality?.let { extractHeightFromText(it) } ?: 0
        val height = heightFromHint.takeIf { it > 0 } ?: extractHeightFromText("$url $guessedName")
        val resLabel = inferResolutionLabel(height)
        val quality = when {
            height > 0 -> "${height}p"
            !hintQuality.isNullOrBlank() && hintQuality != "Auto" -> hintQuality
            isAudio -> "Audio"
            else -> format
        }

        val sizeBytes = probe.contentLength
        val isPreviewByName = guessedName.lowercase().contains("preview") ||
            url.lowercase().contains("thumb-") || url.lowercase().contains("/preview/")
        val isSmall = (sizeBytes in 1L until SMALL_PREVIEW_THRESHOLD_BYTES) ||
            (isPreviewByName && (sizeBytes <= 0L || sizeBytes < SMALL_PREVIEW_THRESHOLD_BYTES * 2))

        return DetectedMediaResource(
            id = UUID.randomUUID().toString(),
            url = url,
            title = guessedName,
            format = format,
            qualityLabel = quality,
            mimeType = mime,
            isDrmProtected = isDrm,
            sourcePageHost = sourcePageHost,
            sizeBytes = sizeBytes,
            isEstimatedSize = false,
            resolutionLabel = resLabel,
            videoHeight = height,
            durationSeconds = hintDurationSec,
            segmentCount = 0,
            isHlsPlaylist = false,
            isSmallPreview = isSmall,
            refererUrl = headers.referer,
            userAgent = headers.userAgent,
            cookieHeader = headers.cookie
        )
    }

    fun fetchAndParseMediaPlaylist(
        playlistUrl: String,
        headers: MediaRequestHeaders,
        client: OkHttpClient = probeClient
    ): HlsParsedMediaPlaylist? {
        val text = fetchText(playlistUrl, headers, client) ?: return null
        if (!text.contains("#EXTM3U", ignoreCase = true)) return null
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

        // If caller passed a Master playlist directly to downloader, pick highest-bandwidth variant
        if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            val audioGroups = parseAudioGroups(lines, playlistUrl)
            val best = parseMasterVariants(lines, playlistUrl, audioGroups)
                .maxByOrNull { it.height * 1_000_000L + it.bandwidth }
                ?: return null
            val variantText = fetchText(best.url, headers, client) ?: return null
            return parseMediaPlaylistText(best.url, variantText)
        }
        return parseMediaPlaylistText(playlistUrl, text)
    }

    fun parseMediaPlaylistText(playlistUrl: String, content: String): HlsParsedMediaPlaylist {
        val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var mediaSequence = 0L
        var currentEncryption: HlsEncryptionInfo? = null
        var initMapUrl: String? = null
        var pendingDuration = 0.0
        var totalDuration = 0.0
        val segments = mutableListOf<HlsSegmentEntry>()
        var isFmp4 = false

        for (line in lines) {
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    mediaSequence = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-KEY:") -> {
                    val attrs = parseAttributeList(line.substringAfter(':'))
                    val method = attrs["METHOD"]?.uppercase().orEmpty()
                    currentEncryption = if (method == "NONE" || method.isBlank()) {
                        null
                    } else {
                        val rawUri = attrs["URI"]?.trim('"')
                        HlsEncryptionInfo(
                            method = method,
                            keyUri = rawUri?.let { resolveRelativeUrl(playlistUrl, it) },
                            ivHex = attrs["IV"]
                        )
                    }
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val attrs = parseAttributeList(line.substringAfter(':'))
                    val rawUri = attrs["URI"]?.trim('"')
                    if (!rawUri.isNullOrBlank()) {
                        initMapUrl = resolveRelativeUrl(playlistUrl, rawUri)
                        isFmp4 = true
                    }
                }
                line.startsWith("#EXTINF:") -> {
                    val durStr = line.substringAfter(':').substringBefore(',').trim()
                    pendingDuration = durStr.toDoubleOrNull() ?: 0.0
                }
                line.startsWith("#") -> {
                    // Other HLS tags
                }
                else -> {
                    val segUrl = resolveRelativeUrl(playlistUrl, line)
                    if (segUrl.lowercase().contains(".m4s") || segUrl.lowercase().contains(".mp4")) {
                        isFmp4 = true
                    }
                    val seq = mediaSequence + segments.size
                    segments.add(
                        HlsSegmentEntry(
                            url = segUrl,
                            durationSeconds = pendingDuration,
                            sequenceNumber = seq,
                            encryption = currentEncryption
                        )
                    )
                    totalDuration += pendingDuration
                    pendingDuration = 0.0
                }
            }
        }

        return HlsParsedMediaPlaylist(
            playlistUrl = playlistUrl,
            segments = segments,
            initMapUrl = initMapUrl,
            totalDurationSeconds = totalDuration,
            isFmp4 = isFmp4
        )
    }

    private data class MasterVariant(
        val url: String,
        val bandwidth: Long,
        val resolutionLabel: String?,
        val height: Int,
        val name: String?,
        val audioTrackUrl: String?
    )

    private fun parseAudioGroups(lines: List<String>, baseUrl: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (line in lines) {
            if (!line.startsWith("#EXT-X-MEDIA:")) continue
            val attrs = parseAttributeList(line.substringAfter(':'))
            if (attrs["TYPE"].equals("AUDIO", ignoreCase = true)) {
                val groupId = attrs["GROUP-ID"]?.trim('"')
                val uri = attrs["URI"]?.trim('"')
                if (!groupId.isNullOrBlank() && !uri.isNullOrBlank()) {
                    val isDefault = attrs["DEFAULT"].equals("YES", ignoreCase = true)
                    if (isDefault || !map.containsKey(groupId)) {
                        map[groupId] = resolveRelativeUrl(baseUrl, uri)
                    }
                }
            }
        }
        return map
    }

    private fun parseMasterVariants(
        lines: List<String>,
        baseUrl: String,
        audioGroups: Map<String, String>
    ): List<MasterVariant> {
        val results = mutableListOf<MasterVariant>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val attrs = parseAttributeList(line.substringAfter(':'))
                var j = i + 1
                while (j < lines.size && lines[j].startsWith("#")) {
                    j++
                }
                if (j < lines.size) {
                    val variantUrl = resolveRelativeUrl(baseUrl, lines[j])
                    val bw = attrs["AVERAGE-BANDWIDTH"]?.toLongOrNull()
                        ?: attrs["BANDWIDTH"]?.toLongOrNull()
                        ?: 0L
                    val resRaw = attrs["RESOLUTION"]?.trim('"')
                    val resMatch = resRaw?.let { resolutionRegex.find(it) }
                    val w = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                    val h = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                    val resLabel = if (w > 0 && h > 0) "${w}x${h}" else null
                    val name = attrs["NAME"]?.trim('"')
                    val audioGroup = attrs["AUDIO"]?.trim('"')
                    val audioUrl = audioGroup?.let { audioGroups[it] }

                    results.add(
                        MasterVariant(
                            url = variantUrl,
                            bandwidth = bw,
                            resolutionLabel = resLabel,
                            height = h,
                            name = name,
                            audioTrackUrl = audioUrl
                        )
                    )
                    i = j
                }
            }
            i++
        }
        return results
    }

    private fun estimateHlsSizeBytes(
        bandwidth: Long,
        durationSec: Double,
        partCount: Int,
        firstSegmentUrl: String?,
        headers: MediaRequestHeaders
    ): Long {
        if (bandwidth > 0L && durationSec > 0.0) {
            return ((bandwidth.toDouble() * durationSec) / 8.0).roundToLong()
        }
        if (partCount > 0 && !firstSegmentUrl.isNullOrBlank()) {
            val firstSize = probeDirectContentMeta(firstSegmentUrl, headers).contentLength
            if (firstSize > 0L) {
                return firstSize * partCount.toLong()
            }
        }
        return -1L
    }

    private data class DirectProbeResult(
        val contentLength: Long = -1L,
        val contentType: String = "",
        val contentDisposition: String? = null
    )

    private fun probeDirectContentMeta(url: String, headers: MediaRequestHeaders): DirectProbeResult {
        try {
            val headReq = buildRequest(url, headers).head().build()
            probeClient.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    val type = resp.header("Content-Type").orEmpty()
                    val disp = resp.header("Content-Disposition")
                    if (len > 0L || type.isNotBlank()) {
                        return DirectProbeResult(len, type, disp)
                    }
                }
            }
        } catch (_: Exception) {
            // Fall back to byte-range probe below
        }

        // Fallback for CDNs that reject HEAD with 403/405: issue 1-byte Range GET
        return try {
            val rangeReq = buildRequest(url, headers)
                .header("Range", "bytes=0-0")
                .get()
                .build()
            probeClient.newCall(rangeReq).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) return DirectProbeResult()
                val contentRange = resp.header("Content-Range")
                val totalFromRange = contentRange?.substringAfterLast('/')?.trim()?.toLongOrNull() ?: -1L
                val len = if (totalFromRange > 0L) {
                    totalFromRange
                } else {
                    resp.header("Content-Length")?.toLongOrNull() ?: -1L
                }
                DirectProbeResult(
                    contentLength = len,
                    contentType = resp.header("Content-Type").orEmpty(),
                    contentDisposition = resp.header("Content-Disposition")
                )
            }
        } catch (_: Exception) {
            DirectProbeResult()
        }
    }

    private fun fetchText(
        url: String,
        headers: MediaRequestHeaders,
        client: OkHttpClient = probeClient
    ): String? {
        return try {
            val req = buildRequest(url, headers).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body ?: return null
                // Cap playlist text reads at 2 MB for safety
                val bytes = body.source().let { src ->
                    src.request(2L * 1024L * 1024L)
                    src.buffer.clone().readByteArray(minOf(src.buffer.size, 2L * 1024L * 1024L))
                }
                String(bytes, Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun buildRequest(url: String, headers: MediaRequestHeaders): Request.Builder {
        val builder = Request.Builder().url(url)
        if (headers.userAgent.isNotBlank()) {
            builder.header("User-Agent", headers.userAgent)
        }
        if (headers.referer.isNotBlank()) {
            builder.header("Referer", headers.referer)
            runCatching {
                val uri = Uri.parse(headers.referer)
                val scheme = uri.scheme
                val host = uri.host
                if (!scheme.isNullOrBlank() && !host.isNullOrBlank()) {
                    builder.header("Origin", "$scheme://$host")
                }
            }
        }
        if (headers.cookie.isNotBlank()) {
            builder.header("Cookie", headers.cookie)
        }
        builder.header("Accept", "*/*")
        return builder
    }

    fun resolveRelativeUrl(baseUrl: String, relative: String): String {
        val clean = relative.trim()
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            return clean
        }
        return try {
            val resolved = URI(baseUrl).resolve(clean).toString()
            // Preserve signed CDN query token if base playlist had query params and relative path did not
            val baseQuery = Uri.parse(baseUrl).encodedQuery
            val resUri = Uri.parse(resolved)
            if (!baseQuery.isNullOrBlank() && resUri.encodedQuery.isNullOrBlank() &&
                (baseQuery.contains("token") || baseQuery.contains("sig") || baseQuery.contains("hash") || baseQuery.contains("expires") || baseQuery.contains("e="))
            ) {
                "$resolved?$baseQuery"
            } else {
                resolved
            }
        } catch (_: Exception) {
            clean
        }
    }

    private fun parseAttributeList(raw: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var idx = 0
        val len = raw.length
        while (idx < len) {
            while (idx < len && (raw[idx] == ',' || raw[idx] == ' ')) idx++
            val eq = raw.indexOf('=', idx)
            if (eq == -1) break
            val key = raw.substring(idx, eq).trim().uppercase()
            var valStart = eq + 1
            if (valStart >= len) break
            val value: String
            if (raw[valStart] == '"') {
                valStart++
                val endQuote = raw.indexOf('"', valStart)
                if (endQuote == -1) {
                    value = raw.substring(valStart)
                    idx = len
                } else {
                    value = raw.substring(valStart, endQuote)
                    idx = endQuote + 1
                }
            } else {
                val comma = raw.indexOf(',', valStart)
                if (comma == -1) {
                    value = raw.substring(valStart).trim()
                    idx = len
                } else {
                    value = raw.substring(valStart, comma).trim()
                    idx = comma + 1
                }
            }
            result[key] = value
        }
        return result
    }

    private fun buildCleanHlsFileName(variantUrl: String, pageTitle: String, qualityTag: String): String {
        val fromTitle = sanitizeStem(pageTitle)
        val stem = if (fromTitle.isNotBlank()) {
            fromTitle
        } else {
            val urlStem = try {
                Uri.parse(variantUrl).lastPathSegment.orEmpty().substringBeforeLast('.', "")
            } catch (_: Exception) {
                ""
            }
            sanitizeStem(urlStem).ifBlank { "video" }
        }
        return "$stem.mp4"
    }

    private fun sanitizeStem(raw: String): String {
        return raw.replace(Regex("[^\\p{L}\\p{M}\\p{N}._\\- ]"), "_")
            .replace(Regex("\\s+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '.', ' ')
            .take(80)
    }

    private fun extractHeightFromText(text: String): Int {
        resolutionRegex.find(text)?.groupValues?.getOrNull(2)?.toIntOrNull()?.let { h ->
            if (h in 144..4320) return h
        }
        heightHintRegex.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { h ->
            return h
        }
        return 0
    }

    private fun inferResolutionLabel(height: Int): String? {
        return when (height) {
            2160 -> "3840x2160"
            1440 -> "2560x1440"
            1080 -> "1920x1080"
            720 -> "1280x720"
            540 -> "960x540"
            480 -> "854x480"
            360 -> "640x360"
            240 -> "426x240"
            else -> null
        }
    }
}

fun formatDurationShort(durationSeconds: Double): String {
    val totalSec = durationSeconds.roundToLong()
    if (totalSec <= 0L) return ""
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        hours > 0L -> "${hours}h${mins}m${secs}s"
        mins > 0L -> "${mins}m${secs}s"
        else -> "${secs}s"
    }
}
