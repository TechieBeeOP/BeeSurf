package com.example.downloads

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.URLUtil
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.db.DownloadEntity
import com.example.data.db.DownloadStatus
import com.example.data.prefs.UserPreferences
import com.example.data.repository.BeeSurfRepository
import com.example.engine.DetectedMediaResource
import com.example.engine.MediaRequestHeaders
import com.example.engine.MediaStreamInspector
import com.example.network.SecureDns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

private data class DownloadTransferMeta(
    val headers: MediaRequestHeaders = MediaRequestHeaders(),
    val isHls: Boolean = false,
    val convertTsToMp4: Boolean = true,
    val audioTrackUrl: String? = null
)

private data class PendingStart(
    val entity: DownloadEntity,
    val resumeExisting: Boolean
)

private data class DownloadSegment(
    val index: Int,
    val start: Long,
    val end: Long,
    val file: File
)

/** A part must be at least this big, otherwise splitting is not worth it. */
private const val MIN_SEGMENT_BYTES = 512L * 1024L

class DownloadManagerEngine(
    private val context: Context,
    private val repository: BeeSurfRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val transferMetaById = ConcurrentHashMap<String, DownloadTransferMeta>()

    /** Ids that are actually transferring right now. */
    private val runningIds = ConcurrentHashMap.newKeySet<String>()

    /** Ids waiting for a free slot. Guarded by queueLock. */
    private val waitingQueue = ArrayDeque<PendingStart>()
    private val queueLock = Any()

    /** Latest user settings. Updated live from DataStore. */
    @Volatile
    private var prefs: UserPreferences = UserPreferences()

    private val _activeCount = MutableStateFlow(0)
    val activeCount: StateFlow<Int> = _activeCount.asStateFlow()

    private val httpClient = OkHttpClient.Builder()
        .dns(SecureDns)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val channelId = CHANNEL_ID
    private val downloadsDir: File by lazy {
        File(context.filesDir, "downloads").apply { mkdirs() }
    }
    private val hlsStagingDir: File by lazy {
        File(context.cacheDir, "hls_staging").apply { mkdirs() }
    }

    init {
        ensureNotificationChannel()
        // Keep settings live: when the user changes "Number of downloads", re-check the queue.
        scope.launch {
            repository.preferences.preferencesFlow.collect { latest ->
                prefs = latest
                pump()
            }
        }
    }

    fun enqueueDownload(
        url: String,
        suggestedFileName: String,
        mimeType: String,
        wifiOnly: Boolean,
        headers: MediaRequestHeaders = MediaRequestHeaders(),
        isHls: Boolean = MediaStreamInspector.classifyUrl(url) == MediaStreamInspector.CandidateKind.HLS,
        convertTsToMp4: Boolean = true,
        audioTrackUrl: String? = null,
        startImmediately: Boolean = true
    ): String {
        val id = UUID.randomUUID().toString()
        val effectiveHeaders = if (headers.cookie.isBlank()) {
            val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull().orEmpty()
            headers.copy(cookie = cookie)
        } else {
            headers
        }

        val resolvedMime = when {
            isHls && convertTsToMp4 -> "video/mp4"
            isHls -> "video/mp2t"
            else -> mimeType.ifBlank { "application/octet-stream" }
        }
        val baseName = suggestedFileName.ifBlank { "beesurf_file_${System.currentTimeMillis()}" }
        val adjustedName = when {
            isHls && convertTsToMp4 && !baseName.endsWith(".mp4", ignoreCase = true) ->
                "${baseName.substringBeforeLast('.', baseName)}.mp4"
            isHls && !convertTsToMp4 && !baseName.endsWith(".ts", ignoreCase = true) ->
                "${baseName.substringBeforeLast('.', baseName)}.ts"
            else -> baseName
        }

        val safeName = sanitizeFileName(adjustedName)
        val targetFile = uniqueTargetFile(safeName)

        transferMetaById[id] = DownloadTransferMeta(
            headers = effectiveHeaders,
            isHls = isHls,
            convertTsToMp4 = convertTsToMp4,
            audioTrackUrl = audioTrackUrl
        )

        val initial = DownloadEntity(
            id = id,
            fileName = targetFile.name,
            sourceUrl = url,
            pageUrl = effectiveHeaders.referer,
            mimeType = resolvedMime,
            status = DownloadStatus.QUEUED,
            localPath = targetFile.absolutePath,
            supportsResume = !isHls
        )
        scope.launch {
            repository.upsertDownload(initial)
            if (!startImmediately) {
                repository.upsertDownload(
                    initial.copy(
                        status = DownloadStatus.PAUSED,
                        errorMessage = "Added to queue • Tap Resume to start"
                    )
                )
                return@launch
            }
            if (wifiOnly && !isWifiConnected()) {
                repository.upsertDownload(
                    initial.copy(
                        status = DownloadStatus.PAUSED,
                        errorMessage = "Waiting for Wi-Fi (Wi-Fi Only enabled)"
                    )
                )
                return@launch
            }
            startTransfer(initial, resumeExisting = false)
        }
        return id
    }

    fun enqueueDetectedMedia(
        resource: DetectedMediaResource,
        customFileName: String? = null,
        convertTsToMp4: Boolean = true,
        wifiOnly: Boolean,
        startImmediately: Boolean = true
    ): String {
        val headers = MediaRequestHeaders(
            referer = resource.refererUrl,
            userAgent = resource.userAgent,
            cookie = resource.cookieHeader
        )
        val fileName = customFileName?.trim()?.takeIf { it.isNotBlank() } ?: resource.title
        return enqueueDownload(
            url = resource.url,
            suggestedFileName = fileName,
            mimeType = resource.mimeType,
            wifiOnly = wifiOnly,
            headers = headers,
            isHls = resource.isHlsPlaylist || MediaStreamInspector.classifyUrl(resource.url) == MediaStreamInspector.CandidateKind.HLS,
            convertTsToMp4 = convertTsToMp4,
            audioTrackUrl = resource.audioTrackUrl,
            startImmediately = startImmediately
        )
    }

    fun saveImageFromBrowser(
        imageUrl: String,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val trimmed = imageUrl.trim()
        if (trimmed.isBlank()) {
            onResult(false, "Invalid image URL")
            return
        }

        if (trimmed.startsWith("data:image/", ignoreCase = true)) {
            scope.launch {
                val result = runCatching {
                    val header = trimmed.substringBefore(",")
                    val payload = trimmed.substringAfter(",", "")
                    if (payload.isBlank()) error("Empty image data")
                    val mime = header.removePrefix("data:").substringBefore(";").ifBlank { "image/png" }
                    val ext = when {
                        mime.contains("jpeg", true) || mime.contains("jpg", true) -> "jpg"
                        mime.contains("webp", true) -> "webp"
                        mime.contains("gif", true) -> "gif"
                        else -> "png"
                    }
                    val bytes = Base64.decode(payload, Base64.DEFAULT)
                    val fileName = "beesurf_img_${System.currentTimeMillis()}.$ext"
                    saveImageBytesToPictures(bytes, fileName, mime)
                    fileName
                }
                result.fold(
                    onSuccess = { name -> onResult(true, "Saved $name to Pictures/BeeSurf") },
                    onFailure = { err -> onResult(false, "Could not save image: ${err.message}") }
                )
            }
            return
        }

        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            val guessed = sanitizeFileName(URLUtil.guessFileName(trimmed, null, "image/jpeg"))
            val fileName = if (guessed.contains('.')) guessed else "$guessed.jpg"
            val queuedWithSystemDm = runCatching {
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                    ?: error("DownloadManager unavailable")
                val req = DownloadManager.Request(Uri.parse(trimmed))
                    .setTitle(fileName)
                    .setDescription("Saving image from BeeSurf")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_PICTURES, "BeeSurf/$fileName")
                val cookie = runCatching { CookieManager.getInstance().getCookie(trimmed) }.getOrNull()
                if (!cookie.isNullOrBlank()) {
                    req.addRequestHeader("Cookie", cookie)
                }
                dm.enqueue(req)
                true
            }.getOrDefault(false)

            if (queuedWithSystemDm) {
                onResult(true, "Saving image to Pictures/BeeSurf")
            } else {
                enqueueDownload(
                    url = trimmed,
                    suggestedFileName = fileName,
                    mimeType = "image/*",
                    wifiOnly = false
                )
                onResult(true, "Saving $fileName to Downloads")
            }
            return
        }

        onResult(false, "Unsupported image source")
    }

    private fun saveImageBytesToPictures(bytes: ByteArray, fileName: String, mimeType: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/BeeSurf")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore insert failed")
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Output stream unavailable")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            val target = uniqueTargetFile(fileName)
            FileOutputStream(target).use { out ->
                out.write(bytes)
                out.flush()
            }
        }
    }

    fun pauseAllActive() {
        val queuedIds = synchronized(queueLock) { waitingQueue.map { it.entity.id } }
        (activeJobs.keys.toList() + queuedIds).distinct().forEach { pauseDownload(it) }
    }

    fun pauseDownload(id: String) {
        stopJob(id)
        scope.launch {
            val item = repository.getDownload(id) ?: return@launch
            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED) {
                repository.upsertDownload(item.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L))
            }
        }
    }

    fun resumeDownload(id: String) {
        scope.launch {
            val item = repository.getDownload(id) ?: return@launch
            startTransfer(item, resumeExisting = true)
        }
    }

    fun cancelDownload(id: String) {
        stopJob(id)
        scope.launch {
            val item = repository.getDownload(id) ?: return@launch
            deleteStoredTarget(item.localPath)
            repository.upsertDownload(
                item.copy(
                    status = DownloadStatus.CANCELED,
                    speedBytesPerSec = 0L,
                    downloadedBytes = 0L
                )
            )
        }
    }

    fun deleteDownloadRecord(id: String) = deleteDownloadRecord(id, deleteFile = true)

    fun deleteDownloadRecord(id: String, deleteFile: Boolean) {
        stopJob(id)
        transferMetaById.remove(id)
        scope.launch {
            if (deleteFile) {
                val item = repository.getDownload(id)
                if (item != null && item.localPath.isNotBlank()) {
                    deleteStoredTarget(item.localPath)
                }
            }
            repository.deleteDownload(id)
        }
    }

    // ------------------------------------------------------------------
    // Queue: respects the "Number of downloads" setting.
    // ------------------------------------------------------------------

    /** Adds a download to the waiting queue, then starts as many as the limit allows. */
    private fun startTransfer(entity: DownloadEntity, resumeExisting: Boolean) {
        activeJobs.remove(entity.id)?.cancel()

        val limit = currentLimit()
        val willWait = synchronized(queueLock) {
            waitingQueue.removeAll { it.entity.id == entity.id }
            runningIds.size >= limit
        }
        synchronized(queueLock) {
            waitingQueue.addLast(PendingStart(entity, resumeExisting))
        }
        if (willWait) {
            scope.launch {
                repository.upsertDownload(
                    entity.copy(
                        status = DownloadStatus.QUEUED,
                        speedBytesPerSec = 0L,
                        errorMessage = "Queued • waiting for a free slot"
                    )
                )
            }
        }
        startForegroundDownloadService()
        pump()
    }

    /** Starts queued downloads while there are free slots. */
    private fun pump() {
        val limit = currentLimit()
        while (true) {
            val next = synchronized(queueLock) {
                if (runningIds.size >= limit || waitingQueue.isEmpty()) return
                val pending = waitingQueue.removeFirst()
                runningIds.add(pending.entity.id)
                pending
            }
            launchTransfer(next.entity, next.resumeExisting)
        }
    }

    private fun currentLimit(): Int = prefs.maxConcurrentDownloads.coerceIn(1, 6)

    private fun launchTransfer(entity: DownloadEntity, resumeExisting: Boolean) {
        val meta = transferMetaById[entity.id] ?: DownloadTransferMeta(
            isHls = MediaStreamInspector.classifyUrl(entity.sourceUrl) == MediaStreamInspector.CandidateKind.HLS
        )

        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                if (meta.isHls) {
                    runHlsTransfer(entity, meta)
                } else {
                    runDirectTransfer(entity, meta.headers, resumeExisting)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                repository.upsertDownload(
                    entity.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = e.message ?: "Transfer interrupted"
                    )
                )
            } finally {
                coroutineContext[Job]?.let { activeJobs.remove(entity.id, it) }
                runningIds.remove(entity.id)
                publishActiveCount()
                pump()
            }
        }
        activeJobs[entity.id] = job
        publishActiveCount()
        job.start()
    }

    private fun stopJob(id: String) {
        synchronized(queueLock) {
            waitingQueue.removeAll { it.entity.id == id }
        }
        activeJobs.remove(id)?.cancel()
        publishActiveCount()
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(id.hashCode())
    }

    @Synchronized
    private fun publishActiveCount() {
        _activeCount.value = activeJobs.size
    }

    private fun startForegroundDownloadService() {
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }
    }

    // ------------------------------------------------------------------
    // HLS
    // ------------------------------------------------------------------

    private suspend fun runHlsTransfer(entity: DownloadEntity, meta: DownloadTransferMeta) {
        repository.upsertDownload(
            entity.copy(
                status = DownloadStatus.DOWNLOADING,
                errorMessage = "Fetching HLS segments..."
            )
        )

        val result = HlsDownloadProcessor.downloadHlsStream(
            playlistUrl = entity.sourceUrl,
            audioPlaylistUrl = meta.audioTrackUrl,
            headers = meta.headers,
            httpClient = httpClient,
            stagingRootDir = hlsStagingDir,
            outputDir = downloadsDir,
            requestedFileName = entity.fileName,
            convertTsToMp4 = meta.convertTsToMp4,
            onProgress = { prog ->
                repository.upsertDownload(
                    entity.copy(
                        totalBytes = prog.estimatedTotalBytes,
                        downloadedBytes = prog.downloadedBytes,
                        speedBytesPerSec = prog.speedBytesPerSec,
                        status = DownloadStatus.DOWNLOADING,
                        supportsResume = false,
                        errorMessage = prog.statusNote
                    )
                )
                postProgressNotification(
                    notifId = entity.id.hashCode(),
                    fileName = entity.fileName,
                    downloaded = prog.downloadedBytes,
                    total = prog.estimatedTotalBytes,
                    completed = false,
                    subText = prog.statusNote
                )
            }
        )

        val exportedUri = HlsDownloadProcessor.exportToPublicDownloads(
            context = context,
            sourceFile = result.finalFile,
            displayName = result.finalFileName,
            mimeType = result.finalMimeType
        )

        val storedPath = if (exportedUri != null && exportedUri.scheme == "content") {
            result.finalFile.delete()
            exportedUri.toString()
        } else {
            result.finalFile.absolutePath
        }

        val savedNote = if (exportedUri != null) "Saved to Downloads/BeeSurf/${categorySubfolder(result.finalFileName, result.finalMimeType)}" else null
        repository.upsertDownload(
            entity.copy(
                fileName = result.finalFileName,
                mimeType = result.finalMimeType,
                localPath = storedPath,
                totalBytes = result.totalBytes,
                downloadedBytes = result.totalBytes,
                speedBytesPerSec = 0L,
                status = DownloadStatus.COMPLETED,
                supportsResume = false,
                errorMessage = savedNote
            )
        )
        postProgressNotification(
            notifId = entity.id.hashCode(),
            fileName = result.finalFileName,
            downloaded = result.totalBytes,
            total = result.totalBytes,
            completed = true,
            subText = savedNote
        )
    }

    // ------------------------------------------------------------------
    // Direct files: parts (segmented) when possible, otherwise single stream.
    // ------------------------------------------------------------------

    private suspend fun runDirectTransfer(
        entity: DownloadEntity,
        headers: MediaRequestHeaders,
        resumeExisting: Boolean
    ) {
        val file = if (entity.localPath.startsWith("content://")) {
            uniqueTargetFile(sanitizeFileName(entity.fileName))
        } else {
            File(entity.localPath)
        }

        if (!file.canonicalPath.startsWith(downloadsDir.canonicalPath + File.separator)) {
            repository.upsertDownload(entity.copy(status = DownloadStatus.FAILED, errorMessage = "Invalid file path"))
            return
        }

        val partsWanted = prefs.downloadPartsPerFile.coerceIn(1, 16)
        var note: String? = null

        if (partsWanted > 1) {
            val probe = probeRangeSupport(entity.sourceUrl, headers)
            when {
                probe == null -> note = "Single connection (server has no range support)"
                probe.totalBytes < MIN_SEGMENT_BYTES * 2 -> note = "Single connection (file is small)"
                else -> {
                    runSegmentedTransfer(
                        entity = entity,
                        headers = headers,
                        targetFile = file,
                        totalBytes = probe.totalBytes,
                        partsWanted = partsWanted
                    )
                    return
                }
            }
        }

        runSingleStreamTransfer(entity, headers, file, resumeExisting, note)

        val pairedAudioUrl = transferMetaById[entity.id]?.audioTrackUrl
        if (!pairedAudioUrl.isNullOrBlank() && file.exists() && file.length() > 0L) {
            try {
                repository.upsertDownload(
                    entity.copy(
                        status = DownloadStatus.DOWNLOADING,
                        errorMessage = "Downloading audio track..."
                    )
                )
                val tempAudio = File(hlsStagingDir, "${entity.id}_audio.m4a").apply { parentFile?.mkdirs() }
                val audioReq = MediaStreamInspector.buildRequest(pairedAudioUrl, headers).build()
                httpClient.newCall(audioReq).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("Audio HTTP ${resp.code}")
                    resp.body?.byteStream()?.use { inp ->
                        tempAudio.outputStream().use { out -> inp.copyTo(out) }
                    }
                }
                repository.upsertDownload(
                    entity.copy(
                        status = DownloadStatus.DOWNLOADING,
                        errorMessage = "Merging video & audio..."
                    )
                )
                val mergedTmp = File(hlsStagingDir, "${entity.id}_merged.mp4")
                val muxRes = VideoAudioMuxer.muxToMp4(file, tempAudio, mergedTmp)
                if (muxRes.success && mergedTmp.exists() && mergedTmp.length() > 0L) {
                    if (file.exists()) file.delete()
                    mergedTmp.renameTo(file)
                    repository.upsertDownload(
                        entity.copy(
                            totalBytes = file.length(),
                            downloadedBytes = file.length(),
                            status = DownloadStatus.COMPLETED,
                            localPath = file.absolutePath,
                            errorMessage = null
                        )
                    )
                }
                runCatching { tempAudio.delete() }
                runCatching { mergedTmp.delete() }
            } catch (_: Throwable) {
                // Keep downloaded video file intact if audio muxing fails
            }
        }
    }

    private data class RangeProbe(val totalBytes: Long)

    /** Returns total size if the server supports byte ranges, otherwise null. */
    private fun probeRangeSupport(url: String, headers: MediaRequestHeaders): RangeProbe? {
        val req = MediaStreamInspector.buildRequest(url, headers)
            .header("Range", "bytes=0-0")
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { response ->
                if (response.code != 206) return@use null
                val contentRange = response.header("Content-Range") ?: return@use null
                val total = contentRange.substringAfterLast('/').trim().toLongOrNull() ?: return@use null
                if (total > 0L) RangeProbe(total) else null
            }
        }.getOrNull()
    }

    private suspend fun runSegmentedTransfer(
        entity: DownloadEntity,
        headers: MediaRequestHeaders,
        targetFile: File,
        totalBytes: Long,
        partsWanted: Int
    ) {
        val partCount = minOf(partsWanted.toLong(), totalBytes / MIN_SEGMENT_BYTES)
            .toInt()
            .coerceAtLeast(2)
        val partSize = totalBytes / partCount

        val partsDir = File(context.cacheDir, "dl_parts/${entity.id}").apply { mkdirs() }
        // If the plan (part count / total size) changed, old part files are invalid.
        val plan = File(partsDir, "plan_${partCount}_$totalBytes")
        if (!plan.exists()) {
            partsDir.listFiles()?.forEach { it.delete() }
            plan.createNewFile()
        }

        val segments = (0 until partCount).map { i ->
            val start = i * partSize
            val end = if (i == partCount - 1) totalBytes - 1 else start + partSize - 1
            DownloadSegment(i, start, end, File(partsDir, "part_$i"))
        }

        val alreadyDone = AtomicLong(
            segments.fold(0L) { acc, seg ->
                acc + minOf(if (seg.file.exists()) seg.file.length() else 0L, seg.end - seg.start + 1)
            }
        )
        val statusNote = "Downloading in $partCount parts"

        repository.upsertDownload(
            entity.copy(
                status = DownloadStatus.DOWNLOADING,
                totalBytes = totalBytes,
                downloadedBytes = alreadyDone.get(),
                errorMessage = statusNote,
                supportsResume = true
            )
        )

        coroutineScope {
            val ticker = launch {
                var lastBytes = alreadyDone.get()
                var lastTime = System.currentTimeMillis()
                while (isActive) {
                    delay(450L)
                    val now = System.currentTimeMillis()
                    val done = alreadyDone.get()
                    val elapsed = (now - lastTime).coerceAtLeast(1L)
                    val speed = ((done - lastBytes) * 1000L) / elapsed
                    repository.upsertDownload(
                        entity.copy(
                            totalBytes = totalBytes,
                            downloadedBytes = done,
                            speedBytesPerSec = speed.coerceAtLeast(0L),
                            status = DownloadStatus.DOWNLOADING,
                            supportsResume = true,
                            errorMessage = statusNote
                        )
                    )
                    postProgressNotification(entity.id.hashCode(), entity.fileName, done, totalBytes, false)
                    lastBytes = done
                    lastTime = now
                }
            }
            try {
                segments.map { seg ->
                    async(Dispatchers.IO) {
                        downloadSegment(entity, headers, seg, alreadyDone, partCount)
                    }
                }.awaitAll()
            } finally {
                ticker.cancel()
            }
        }

        // Merge parts in order into the final file.
        targetFile.parentFile?.mkdirs()
        FileOutputStream(targetFile, false).use { out ->
            segments.forEach { seg ->
                val expected = seg.end - seg.start + 1
                seg.file.inputStream().use { input -> copyLimited(input, out, expected) }
            }
            out.flush()
        }
        if (targetFile.length() != totalBytes) {
            error("Merged file size mismatch")
        }
        partsDir.deleteRecursively()

        finalizeCompletedFile(entity, targetFile, totalBytes, supportsResume = true)
    }

    private suspend fun downloadSegment(
        entity: DownloadEntity,
        headers: MediaRequestHeaders,
        seg: DownloadSegment,
        counter: AtomicLong,
        partCount: Int
    ) {
        val expected = seg.end - seg.start + 1
        val existing = if (seg.file.exists()) seg.file.length() else 0L
        if (existing >= expected) return

        val from = seg.start + existing
        val req = MediaStreamInspector.buildRequest(entity.sourceUrl, headers)
            .header("Range", "bytes=$from-${seg.end}")
            .build()

        httpClient.newCall(req).execute().use { response ->
            if (response.code != 206) {
                throw IllegalStateException("Part ${seg.index + 1}: HTTP ${response.code}")
            }
            val body = response.body ?: throw IllegalStateException("Part ${seg.index + 1}: empty body")

            val startedAt = System.currentTimeMillis()
            var written = 0L
            val buffer = ByteArray(32 * 1024)
            body.byteStream().use { input ->
                FileOutputStream(seg.file, existing > 0L).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        written += read
                        counter.addAndGet(read.toLong())
                        throttle(startedAt, written, partCount)
                    }
                    output.flush()
                }
            }
        }
    }

    private suspend fun runSingleStreamTransfer(
        entity: DownloadEntity,
        headers: MediaRequestHeaders,
        file: File,
        resumeExisting: Boolean,
        note: String?
    ) {
        val existingBytes = if (resumeExisting && file.exists()) file.length() else 0L
        val reqBuilder = MediaStreamInspector.buildRequest(entity.sourceUrl, headers)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        repository.upsertDownload(entity.copy(status = DownloadStatus.DOWNLOADING, errorMessage = note))
        httpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful && response.code != 206) {
                repository.upsertDownload(
                    entity.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = "HTTP ${response.code}"
                    )
                )
                return
            }

            val body = response.body ?: throw IllegalStateException("Empty response body")
            val isResumed = response.code == 206 && existingBytes > 0L
            val acceptsRanges = response.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true || isResumed
            val contentLength = body.contentLength()
            val totalBytes = when {
                contentLength <= 0L -> -1L
                isResumed -> existingBytes + contentLength
                else -> contentLength
            }

            val sessionBase = if (isResumed) existingBytes else 0L
            var downloaded = sessionBase
            var lastEmitTime = System.currentTimeMillis()
            var bytesSinceEmit = 0L
            val startedAt = lastEmitTime
            val buffer = ByteArray(32 * 1024)

            body.byteStream().use { input ->
                FileOutputStream(file, isResumed).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        bytesSinceEmit += read

                        throttle(startedAt, downloaded - sessionBase, 1)

                        val now = System.currentTimeMillis()
                        val elapsed = now - lastEmitTime
                        if (elapsed >= 450L) {
                            val speed = (bytesSinceEmit * 1000L) / elapsed.coerceAtLeast(1L)
                            repository.upsertDownload(
                                entity.copy(
                                    totalBytes = totalBytes,
                                    downloadedBytes = downloaded,
                                    speedBytesPerSec = speed,
                                    status = DownloadStatus.DOWNLOADING,
                                    supportsResume = acceptsRanges,
                                    errorMessage = note
                                )
                            )
                            postProgressNotification(entity.id.hashCode(), entity.fileName, downloaded, totalBytes, false)
                            lastEmitTime = now
                            bytesSinceEmit = 0L
                        }
                    }
                    output.flush()
                }
            }

            finalizeCompletedFile(
                entity = entity,
                file = file,
                totalBytes = if (totalBytes > 0) totalBytes else downloaded,
                supportsResume = acceptsRanges
            )
        }
    }

    private suspend fun finalizeCompletedFile(
        entity: DownloadEntity,
        file: File,
        totalBytes: Long,
        supportsResume: Boolean
    ) {
        val exportedUri = HlsDownloadProcessor.exportToPublicDownloads(
            context = context,
            sourceFile = file,
            displayName = entity.fileName,
            mimeType = entity.mimeType
        )
        val storedPath = if (exportedUri != null && exportedUri.scheme == "content") {
            file.delete()
            exportedUri.toString()
        } else {
            file.absolutePath
        }
        val savedNote = if (exportedUri != null) "Saved to Downloads/BeeSurf/${categorySubfolder(entity.fileName, entity.mimeType)}" else null

        repository.upsertDownload(
            entity.copy(
                localPath = storedPath,
                totalBytes = totalBytes,
                downloadedBytes = totalBytes,
                speedBytesPerSec = 0L,
                status = DownloadStatus.COMPLETED,
                supportsResume = supportsResume,
                errorMessage = savedNote
            )
        )
        postProgressNotification(entity.id.hashCode(), entity.fileName, totalBytes, totalBytes, true, savedNote)
    }

    // ------------------------------------------------------------------
    // Speed limit (shared between running downloads when "apply to all" is on)
    // ------------------------------------------------------------------

    private suspend fun throttle(startedAt: Long, bytesSoFar: Long, divisor: Int) {
        val limit = speedLimitBytesPerSec(divisor) ?: return
        val expectedMs = (bytesSoFar * 1000L) / limit
        val elapsed = System.currentTimeMillis() - startedAt
        if (expectedMs > elapsed) {
            delay(expectedMs - elapsed)
        }
    }

    private fun speedLimitBytesPerSec(divisor: Int): Long? {
        val p = prefs
        if (!p.speedLimitEnabled) return null
        val base = p.speedLimitKbPerSec.toLong() * 1024L
        val sharing = if (p.applySpeedLimitToAll) runningIds.size.coerceAtLeast(1) else 1
        return (base / sharing / divisor.coerceAtLeast(1)).coerceAtLeast(1L)
    }

    private fun copyLimited(input: InputStream, out: OutputStream, limit: Long) {
        val buf = ByteArray(64 * 1024)
        var remaining = limit
        while (remaining > 0L) {
            val read = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
            if (read == -1) break
            out.write(buf, 0, read)
            remaining -= read
        }
    }

    // ------------------------------------------------------------------
    // Helpers (unchanged behaviour)
    // ------------------------------------------------------------------

    private fun deleteStoredTarget(localPath: String) {
        if (localPath.isBlank()) return
        if (localPath.startsWith("content://")) {
            runCatching { context.contentResolver.delete(Uri.parse(localPath), null, null) }
        } else {
            runCatching { File(localPath).delete() }
        }
    }

    private fun resolveShareableUri(entity: DownloadEntity): Uri? {
        if (entity.localPath.isBlank()) return null
        if (entity.localPath.startsWith("content://")) {
            return Uri.parse(entity.localPath)
        }
        val file = File(entity.localPath)
        if (!file.exists()) return null
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun resolveOpenMimeType(entity: DownloadEntity): String {
        val ext = entity.fileName.substringAfterLast('.', "").lowercase()
        val fromExt = when (ext) {
            "apk" -> "application/vnd.android.package-archive"
            "xapk" -> "application/octet-stream"
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "rar" -> "application/x-rar-compressed"
            "7z" -> "application/x-7z-compressed"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "txt", "log", "json" -> "text/plain"
            else -> null
        }
        val raw = entity.mimeType.trim()
        return fromExt ?: raw.takeIf { it.isNotBlank() && !it.equals("application/octet-stream", ignoreCase = true) } ?: "*/*"
    }

    fun openDownloadedFile(entity: DownloadEntity): Boolean {
        return try {
            val uri = resolveShareableUri(entity) ?: return false
            val mime = resolveOpenMimeType(entity)
            val isApk = mime == "application/vnd.android.package-archive" || entity.fileName.endsWith(".apk", ignoreCase = true)
            if (isApk && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    val permIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    context.startActivity(permIntent)
                    return true
                }
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (isApk) {
                context.startActivity(intent)
            } else {
                val chooser = Intent.createChooser(intent, "Open ${entity.fileName}").apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareDownloadedFile(entity: DownloadEntity): Boolean {
        return try {
            val uri = resolveShareableUri(entity) ?: return false
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = entity.mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Share ${entity.fileName}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun handoffMediaToExternalPlayer(mediaUrl: String, mimeType: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(mediaUrl), mimeType.ifBlank { "video/*" })
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openSystemCastPicker(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_CAST_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun categorySubfolder(fileName: String, mimeType: String): String {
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

    private fun sanitizeFileName(name: String): String {
        val cleaned = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("""[^\p{L}\p{M}\p{N}._\- ]"""), "_")
            .trim('_')
        return cleaned.ifBlank { "download_${System.currentTimeMillis()}" }.take(90)
    }

    private fun uniqueTargetFile(baseName: String): File {
        var candidate = File(downloadsDir, baseName)
        if (!candidate.exists()) return candidate
        val dot = baseName.lastIndexOf('.')
        val stem = if (dot > 0) baseName.substring(0, dot) else baseName
        val ext = if (dot > 0) baseName.substring(dot) else ""
        var counter = 1
        while (candidate.exists() && counter < 999) {
            candidate = File(downloadsDir, "${stem}_($counter)$ext")
            counter++
        }
        return candidate
    }

    companion object {
        const val CHANNEL_ID = "beesurf_downloads"
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                channelId,
                "BeeSurf Downloads",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
    }

    private fun postProgressNotification(
        notifId: Int,
        fileName: String,
        downloaded: Long,
        total: Long,
        completed: Boolean,
        subText: String? = null
    ) {
        // Active progress notifications are owned by DownloadService (rich % | Size | Speed | ETA + PAUSE/STOP)
        if (!completed) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val progressLabel = when {
            completed -> subText ?: fileName
            !subText.isNullOrBlank() -> "$subText • ${formatBytes(downloaded)}"
            else -> "${formatBytes(downloaded)} / ${if (total > 0) formatBytes(total) else "..."}"
        }
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(if (completed) "Download complete" else "Downloading $fileName")
            .setContentText(progressLabel)
            .setOngoing(!completed)
            .setOnlyAlertOnce(true)
        if (!completed && total > 0) {
            val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
            builder.setProgress(100, pct, false)
        } else if (!completed) {
            builder.setProgress(0, 0, true)
        }
        nm.notify(notifId, builder.build())
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "Unknown"
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}
