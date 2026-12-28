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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private data class DownloadTransferMeta(
    val headers: MediaRequestHeaders = MediaRequestHeaders(),
    val isHls: Boolean = false,
    val convertTsToMp4: Boolean = true,
    val audioTrackUrl: String? = null
)

/**
 * Streaming OkHttp & Multi-Part HLS Download Manager supporting:
 * - Direct authenticated downloads with Cookie/Referer/User-Agent headers & HTTP Range pause/resume
 * - Multi-part HLS (.m3u8) concurrent downloading + AES-128 decryption + lossless TS-to-MP4 remuxing
 * - Automatic export to public Downloads/BeeSurf via Android MediaStore so Gallery & Files see videos
 * - Live speed/part telemetry, Android notifications, and FileProvider/MediaStore open & share.
 */
class DownloadManagerEngine(
    private val context: Context,
    private val repository: BeeSurfRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val transferMetaById = ConcurrentHashMap<String, DownloadTransferMeta>()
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

    /**
     * Saves an image from WebView long-press ("Save image"):
     * - Handles `data:image/...;base64,...` inline images via MediaStore into Pictures/BeeSurf
     * - Handles `http://` / `https://` image URLs via Android DownloadManager into Pictures/BeeSurf
     */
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
        activeJobs.keys.toList().forEach { pauseDownload(it) }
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

    fun deleteDownloadRecord(id: String) {
        stopJob(id)
        transferMetaById.remove(id)
        scope.launch {
            val item = repository.getDownload(id)
            if (item != null && item.localPath.isNotBlank()) {
                deleteStoredTarget(item.localPath)
            }
            repository.deleteDownload(id)
        }
    }

    private fun startTransfer(entity: DownloadEntity, resumeExisting: Boolean) {
        activeJobs.remove(entity.id)?.cancel()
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
                // Remove only this job: a resumed transfer may already have replaced it.
                coroutineContext[Job]?.let { activeJobs.remove(entity.id, it) }
                publishActiveCount()
            }
        }
        activeJobs[entity.id] = job
        publishActiveCount()
        startForegroundDownloadService()
        job.start()
    }

    private fun stopJob(id: String) {
        activeJobs.remove(id)?.cancel()
        publishActiveCount()
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(id.hashCode())
    }

    @Synchronized
    private fun publishActiveCount() {
        _activeCount.value = activeJobs.size
    }

    private fun startForegroundDownloadService() {
        // Android can refuse this if the app is in the background; the download still runs then.
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }
    }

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

        val savedNote = if (exportedUri != null) "Saved to Downloads/BeeSurf" else null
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

        // Verify path remains confined inside downloadsDir
        if (!file.canonicalPath.startsWith(downloadsDir.canonicalPath + File.separator)) {
            repository.upsertDownload(entity.copy(status = DownloadStatus.FAILED, errorMessage = "Invalid file path"))
            return
        }

        val existingBytes = if (resumeExisting && file.exists()) file.length() else 0L
        val reqBuilder = MediaStreamInspector.buildRequest(entity.sourceUrl, headers)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        repository.upsertDownload(entity.copy(status = DownloadStatus.DOWNLOADING, errorMessage = null))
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

            var downloaded = if (isResumed) existingBytes else 0L
            var lastEmitTime = System.currentTimeMillis()
            var bytesSinceEmit = 0L
            val buffer = ByteArray(32 * 1024)

            body.byteStream().use { input ->
                FileOutputStream(file, isResumed).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        bytesSinceEmit += read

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
                                    errorMessage = null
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
            val savedNote = if (exportedUri != null) "Saved to Downloads/BeeSurf" else null

            repository.upsertDownload(
                entity.copy(
                    localPath = storedPath,
                    totalBytes = if (totalBytes > 0) totalBytes else downloaded,
                    downloadedBytes = downloaded,
                    speedBytesPerSec = 0L,
                    status = DownloadStatus.COMPLETED,
                    supportsResume = acceptsRanges,
                    errorMessage = savedNote
                )
            )
            postProgressNotification(entity.id.hashCode(), entity.fileName, downloaded, downloaded, true, savedNote)
        }
    }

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

    fun openDownloadedFile(entity: DownloadEntity): Boolean {
        return try {
            val uri = resolveShareableUri(entity) ?: return false
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, entity.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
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

    private fun sanitizeFileName(name: String): String {
        val cleaned = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^\p{L}\p{M}\p{N}._\- ]"), "_")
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
