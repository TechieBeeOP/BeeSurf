package com.example.downloads

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.engine.HlsEncryptionInfo
import com.example.engine.HlsParsedMediaPlaylist
import com.example.engine.HlsSegmentEntry
import com.example.engine.MediaRequestHeaders
import com.example.engine.MediaStreamInspector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class HlsProgressUpdate(
    val completedParts: Int,
    val totalParts: Int,
    val downloadedBytes: Long,
    val estimatedTotalBytes: Long,
    val speedBytesPerSec: Long,
    val statusNote: String? = null
)

data class HlsDownloadResult(
    val finalFile: File,
    val finalMimeType: String,
    val finalFileName: String,
    val totalBytes: Long,
    val convertedToMp4: Boolean
)

/**
 * Production multi-part HLS (.m3u8) downloader, AES-128 segment decryptor,
 * lossless Android MediaExtractor/MediaMuxer TS-to-MP4 remuxer, and scoped MediaStore publisher.
 */
object HlsDownloadProcessor {

    private const val MAX_CONCURRENT_SEGMENTS = 4
    private const val MAX_SEGMENT_RETRIES = 3

    suspend fun downloadHlsStream(
        playlistUrl: String,
        audioPlaylistUrl: String?,
        headers: MediaRequestHeaders,
        httpClient: OkHttpClient,
        stagingRootDir: File,
        outputDir: File,
        requestedFileName: String,
        convertTsToMp4: Boolean,
        onProgress: suspend (HlsProgressUpdate) -> Unit
    ): HlsDownloadResult = withContext(Dispatchers.IO) {
        val parsed = MediaStreamInspector.fetchAndParseMediaPlaylist(playlistUrl, headers, httpClient)
            ?: throw IllegalStateException("Could not parse HLS playlist (expired link or blocked)")

        if (parsed.segments.isEmpty()) {
            throw IllegalStateException("HLS playlist contains no downloadable segments")
        }

        val audioParsed = if (!audioPlaylistUrl.isNullOrBlank()) {
            MediaStreamInspector.fetchAndParseMediaPlaylist(audioPlaylistUrl, headers, httpClient)
        } else {
            null
        }

        val workDir = File(stagingRootDir, "hls_${System.currentTimeMillis()}_${playlistUrl.hashCode() and 0x7FFF}")
        workDir.mkdirs()

        try {
            val totalParts = parsed.segments.size + (audioParsed?.segments?.size ?: 0)
            val completedParts = AtomicInteger(0)
            val downloadedBytes = AtomicLong(0L)
            val startTimeMs = System.currentTimeMillis()
            val lastEmitMs = AtomicLong(startTimeMs)
            val keyCache = ConcurrentHashMap<String, ByteArray>()

            suspend fun emitProgress(force: Boolean = false, note: String? = null) {
                val now = System.currentTimeMillis()
                val prev = lastEmitMs.get()
                if (!force && now - prev < 400L) return
                lastEmitMs.set(now)
                val done = completedParts.get()
                val bytes = downloadedBytes.get()
                val elapsedSec = ((now - startTimeMs).coerceAtLeast(250L)) / 1000.0
                val speed = (bytes / elapsedSec).toLong()
                val estTotal = if (done > 0 && totalParts > 0) {
                    (bytes.toDouble() / done.toDouble() * totalParts.toDouble()).toLong().coerceAtLeast(bytes)
                } else {
                    -1L
                }
                onProgress(
                    HlsProgressUpdate(
                        completedParts = done,
                        totalParts = totalParts,
                        downloadedBytes = bytes,
                        estimatedTotalBytes = estTotal,
                        speedBytesPerSec = speed,
                        statusNote = note ?: "Part $done/$totalParts"
                    )
                )
            }

            emitProgress(force = true, note = "Starting $totalParts parts...")

            // 1. Download main video/muxed playlist segments concurrently
            val videoMergedFile = downloadAndMergePlaylist(
                parsed = parsed,
                prefix = "v",
                workDir = workDir,
                headers = headers,
                httpClient = httpClient,
                keyCache = keyCache,
                onSegmentFinished = { segBytes ->
                    completedParts.incrementAndGet()
                    downloadedBytes.addAndGet(segBytes)
                    emitProgress(force = false)
                }
            )

            // 2. Download optional split audio playlist if present
            val audioMergedFile = if (audioParsed != null && audioParsed.segments.isNotEmpty()) {
                downloadAndMergePlaylist(
                    parsed = audioParsed,
                    prefix = "a",
                    workDir = workDir,
                    headers = headers,
                    httpClient = httpClient,
                    keyCache = keyCache,
                    onSegmentFinished = { segBytes ->
                        completedParts.incrementAndGet()
                        downloadedBytes.addAndGet(segBytes)
                        emitProgress(force = false)
                    }
                )
            } else {
                null
            }

            val stem = requestedFileName.substringBeforeLast('.', requestedFileName)
                .ifBlank { "beesurf_video_${System.currentTimeMillis()}" }

            // Case A: fMP4 segments (#EXT-X-MAP + .m4s) are already MP4 box streams
            if (parsed.isFmp4 && audioMergedFile == null) {
                val targetName = "$stem.mp4"
                val outFile = uniqueFile(outputDir, targetName)
                videoMergedFile.copyTo(outFile, overwrite = true)
                return@withContext HlsDownloadResult(
                    finalFile = outFile,
                    finalMimeType = "video/mp4",
                    finalFileName = outFile.name,
                    totalBytes = outFile.length(),
                    convertedToMp4 = true
                )
            }

            // Case B: User enabled "Convert ts files to mp4 (video) and aac (audio)" (or split audio needs muxing)
            if (convertTsToMp4 || audioMergedFile != null) {
                emitProgress(force = true, note = "Converting TS to MP4...")
                val targetName = "$stem.mp4"
                val mp4Out = uniqueFile(outputDir, targetName)
                val remuxSuccess = remuxToMp4(
                    primaryInput = videoMergedFile,
                    secondaryAudioInput = audioMergedFile,
                    outputMp4 = mp4Out
                )
                if (remuxSuccess && mp4Out.exists() && mp4Out.length() > 1024L) {
                    return@withContext HlsDownloadResult(
                        finalFile = mp4Out,
                        finalMimeType = "video/mp4",
                        finalFileName = mp4Out.name,
                        totalBytes = mp4Out.length(),
                        convertedToMp4 = true
                    )
                } else {
                    mp4Out.delete()
                }
            }

            // Case C: Fallback or TS conversion disabled -> save merged playable .ts stream
            val tsTargetName = "$stem.ts"
            val tsOut = uniqueFile(outputDir, tsTargetName)
            videoMergedFile.copyTo(tsOut, overwrite = true)
            HlsDownloadResult(
                finalFile = tsOut,
                finalMimeType = "video/mp2t",
                finalFileName = tsOut.name,
                totalBytes = tsOut.length(),
                convertedToMp4 = false
            )
        } finally {
            workDir.deleteRecursively()
        }
    }

    private suspend fun downloadAndMergePlaylist(
        parsed: HlsParsedMediaPlaylist,
        prefix: String,
        workDir: File,
        headers: MediaRequestHeaders,
        httpClient: OkHttpClient,
        keyCache: ConcurrentHashMap<String, ByteArray>,
        onSegmentFinished: suspend (Long) -> Unit
    ): File {
        val semaphore = Semaphore(MAX_CONCURRENT_SEGMENTS)

        val initBytes: ByteArray? = parsed.initMapUrl?.let { mapUrl ->
            downloadBytesWithRetry(mapUrl, headers, httpClient)
        }

        val segmentFiles = coroutineScope {
            parsed.segments.mapIndexed { index, segment ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val segFile = File(workDir, "${prefix}_seg_${index.toString().padStart(6, '0')}.bin")
                        val rawBytes = downloadBytesWithRetry(segment.url, headers, httpClient)
                        val finalBytes = decryptSegmentIfNeeded(
                            rawBytes = rawBytes,
                            segment = segment,
                            headers = headers,
                            httpClient = httpClient,
                            keyCache = keyCache
                        )
                        FileOutputStream(segFile).use { it.write(finalBytes) }
                        onSegmentFinished(finalBytes.size.toLong())
                        segFile
                    }
                }
            }.awaitAll()
        }

        val merged = File(workDir, "${prefix}_merged.${if (parsed.isFmp4) "mp4" else "ts"}")
        FileOutputStream(merged).use { out ->
            if (initBytes != null) {
                out.write(initBytes)
            }
            val copyBuf = ByteArray(64 * 1024)
            for (segFile in segmentFiles) {
                FileInputStream(segFile).use { input ->
                    while (true) {
                        val n = input.read(copyBuf)
                        if (n <= 0) break
                        out.write(copyBuf, 0, n)
                    }
                }
                segFile.delete()
            }
            out.flush()
        }
        return merged
    }

    private fun downloadBytesWithRetry(
        url: String,
        headers: MediaRequestHeaders,
        httpClient: OkHttpClient
    ): ByteArray {
        var lastError: Exception? = null
        repeat(MAX_SEGMENT_RETRIES) { attempt ->
            try {
                val req = MediaStreamInspector.buildRequest(url, headers).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code} on segment")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty segment body")
                    return body.bytes()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt < MAX_SEGMENT_RETRIES - 1) {
                    Thread.sleep(350L * (attempt + 1))
                }
            }
        }
        throw lastError ?: IllegalStateException("Segment download failed")
    }

    private fun decryptSegmentIfNeeded(
        rawBytes: ByteArray,
        segment: HlsSegmentEntry,
        headers: MediaRequestHeaders,
        httpClient: OkHttpClient,
        keyCache: ConcurrentHashMap<String, ByteArray>
    ): ByteArray {
        val enc: HlsEncryptionInfo = segment.encryption ?: return rawBytes
        if (!enc.method.equals("AES-128", ignoreCase = true) || enc.keyUri.isNullOrBlank()) {
            return rawBytes
        }
        val keyBytes = keyCache.getOrPut(enc.keyUri) {
            downloadBytesWithRetry(enc.keyUri, headers, httpClient)
        }
        if (keyBytes.size != 16) return rawBytes

        val ivBytes = parseHlsIv(enc.ivHex, segment.sequenceNumber)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
        return cipher.doFinal(rawBytes)
    }

    private fun parseHlsIv(ivHex: String?, sequenceNumber: Long): ByteArray {
        if (!ivHex.isNullOrBlank()) {
            val clean = ivHex.removePrefix("0x").removePrefix("0X").padStart(32, '0').takeLast(32)
            return ByteArray(16) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }
        // Standard HLS RFC 8216 default IV: 128-bit big-endian media sequence number
        val iv = ByteArray(16)
        var seq = sequenceNumber
        for (i in 15 downTo 8) {
            iv[i] = (seq and 0xFF).toByte()
            seq = seq ushr 8
        }
        return iv
    }

    /**
     * Losslessly remuxes MPEG-TS (or fMP4 + split audio) into a standard seekable MP4 file
     * using Android's native MediaExtractor + MediaMuxer (zero re-encoding, fast & Play-compliant).
     */
    private fun remuxToMp4(
        primaryInput: File,
        secondaryAudioInput: File?,
        outputMp4: File
    ): Boolean {
        var primaryExtractor: MediaExtractor? = null
        var audioExtractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        return try {
            primaryExtractor = MediaExtractor().apply { setDataSource(primaryInput.absolutePath) }
            muxer = MediaMuxer(outputMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val primaryTrackMap = HashMap<Int, Int>()
            var hasVideoTrack = false
            var hasAudioTrack = false
            var maxBufferSize = 2 * 1024 * 1024

            for (i in 0 until primaryExtractor.trackCount) {
                val format = primaryExtractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                val isVideo = mime.startsWith("video/")
                val isAudio = mime.startsWith("audio/") && secondaryAudioInput == null
                if (isVideo || isAudio) {
                    val muxTrack = muxer.addTrack(format)
                    primaryTrackMap[i] = muxTrack
                    primaryExtractor.selectTrack(i)
                    if (isVideo) hasVideoTrack = true
                    if (isAudio) hasAudioTrack = true
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val size = runCatching { format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }.getOrDefault(0)
                        if (size > maxBufferSize) maxBufferSize = size
                    }
                }
            }

            val secondaryTrackMap = HashMap<Int, Int>()
            if (secondaryAudioInput != null && secondaryAudioInput.exists()) {
                audioExtractor = MediaExtractor().apply { setDataSource(secondaryAudioInput.absolutePath) }
                for (i in 0 until audioExtractor.trackCount) {
                    val format = audioExtractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        val muxTrack = muxer.addTrack(format)
                        secondaryTrackMap[i] = muxTrack
                        audioExtractor.selectTrack(i)
                        hasAudioTrack = true
                        break
                    }
                }
            }

            if (!hasVideoTrack && !hasAudioTrack) {
                return false
            }

            muxer.start()
            muxerStarted = true

            val buffer = ByteBuffer.allocate(maxBufferSize.coerceAtMost(4 * 1024 * 1024))
            val info = MediaCodec.BufferInfo()

            copySelectedTracks(primaryExtractor, primaryTrackMap, muxer, buffer, info)
            if (audioExtractor != null && secondaryTrackMap.isNotEmpty()) {
                copySelectedTracks(audioExtractor, secondaryTrackMap, muxer, buffer, info)
            }

            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching {
                if (muxerStarted) muxer?.stop()
            }
            runCatching { muxer?.release() }
            runCatching { primaryExtractor?.release() }
            runCatching { audioExtractor?.release() }
        }
    }

    private fun copySelectedTracks(
        extractor: MediaExtractor,
        trackMap: Map<Int, Int>,
        muxer: MediaMuxer,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo
    ) {
        val lastPtsByTrack = HashMap<Int, Long>()
        while (true) {
            val srcTrack = extractor.sampleTrackIndex
            if (srcTrack < 0) break
            val dstTrack = trackMap[srcTrack]
            if (dstTrack == null) {
                extractor.advance()
                continue
            }

            buffer.clear()
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break

            val rawPts = extractor.sampleTime.coerceAtLeast(0L)
            val prevPts = lastPtsByTrack[dstTrack]
            val safePts = if (prevPts != null && rawPts < prevPts) prevPts else rawPts
            lastPtsByTrack[dstTrack] = safePts

            info.offset = 0
            info.size = sampleSize
            info.presentationTimeUs = safePts
            info.flags = mapExtractorFlagsToCodecFlags(extractor.sampleFlags)

            muxer.writeSampleData(dstTrack, buffer, info)
            extractor.advance()
        }
    }

    private fun mapExtractorFlagsToCodecFlags(sampleFlags: Int): Int {
        var flags = 0
        if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            flags = flags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return flags
    }

    /**
     * Publishes a completed file into public Downloads/BeeSurf using scoped MediaStore on Android 10+
     * (zero storage permissions required, Google Play Policy compliant) so Gallery & Files immediately index it.
     */
    private fun resolveCategorySubfolder(fileName: String, mimeType: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = mimeType.lowercase()
        return when {
            ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "heic", "avif") || mime.startsWith("image/") -> "Images"
            ext in setOf("mp4", "mkv", "avi", "mov", "webm", "flv", "3gp", "ts", "m3u8", "wmv") || mime.startsWith("video/") -> "Videos"
            ext in setOf("mp3", "m4a", "wav", "flac", "aac", "ogg", "opus", "wma") || mime.startsWith("audio/") -> "Audio"
            ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz") || mime.contains("zip") || mime.contains("rar") || mime.contains("compressed") -> "Compressed"
            ext in setOf("apk", "xapk", "apkm", "apks", "exe", "msi", "dmg") || mime.contains("android.package-archive") -> "Programs"
            ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub", "rtf") || mime.startsWith("text/") || mime == "application/pdf" -> "Documents"
            else -> "Others"
        }
    }

    fun exportToPublicDownloads(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String
    ): Uri? {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/BeeSurf/${resolveCategorySubfolder(displayName, mimeType)}")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val itemUri = resolver.insert(collection, values) ?: return null
            return try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                    out.flush()
                }
                val completedValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(itemUri, completedValues, null, null)
                itemUri
            } catch (_: Exception) {
                runCatching { resolver.delete(itemUri, null, null) }
                null
            }
        }

        // API 24-28 fallback: external app-specific Downloads/BeeSurf directory (zero broad storage permissions)
        return try {
            val extDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "BeeSurf").apply { mkdirs() }
            val dest = uniqueFile(extDir, displayName)
            sourceFile.copyTo(dest, overwrite = true)
            Uri.fromFile(dest)
        } catch (_: Exception) {
            null
        }
    }

    private fun uniqueFile(dir: File, baseName: String): File {
        var candidate = File(dir, baseName)
        if (!candidate.exists()) return candidate
        val dot = baseName.lastIndexOf('.')
        val stem = if (dot > 0) baseName.substring(0, dot) else baseName
        val ext = if (dot > 0) baseName.substring(dot) else ""
        var counter = 1
        while (candidate.exists() && counter < 999) {
            candidate = File(dir, "${stem}_($counter)$ext")
            counter++
        }
        return candidate
    }
}
