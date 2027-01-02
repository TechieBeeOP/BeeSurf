package com.example.downloads

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.BeeSurfApplication
import com.example.MainActivity
import com.example.data.db.DownloadEntity
import com.example.data.db.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the process, CPU and Wi-Fi awake while downloads are running,
 * and shows a rich 1DM+-style notification with %, total size, live speed, elapsed/ETA, and
 * direct Pause / Resume / Stop / Start All / Stop All / Exit actions.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watcher: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val app: BeeSurfApplication
        get() = application as BeeSurfApplication

    private val engine: DownloadManagerEngine
        get() = app.downloadManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                intent.getStringExtra(EXTRA_DOWNLOAD_ID)?.let { engine.pauseDownload(it) }
            }
            ACTION_RESUME -> {
                intent.getStringExtra(EXTRA_DOWNLOAD_ID)?.let { engine.resumeDownload(it) }
            }
            ACTION_STOP -> {
                intent.getStringExtra(EXTRA_DOWNLOAD_ID)?.let { engine.cancelDownload(it) }
            }
            ACTION_STOP_ALL -> {
                engine.pauseAllActive()
            }
            ACTION_START_ALL -> {
                scope.launch {
                    app.repository.downloads.collect { list ->
                        list.filter { it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED }
                            .forEach { engine.resumeDownload(it.id) }
                        return@collect
                    }
                }
            }
            ACTION_EXIT -> {
                engine.pauseAllActive()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildIdleNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
        acquireLocks()

        if (watcher == null) {
            watcher = scope.launch {
                var latestList: List<DownloadEntity> = emptyList()
                var hasLoadedFromDb = false
                var emptyGraceTicks = 0
                val collector = launch {
                    app.repository.downloads.collect {
                        latestList = it
                        hasLoadedFromDb = true
                    }
                }
                while (true) {
                    if (!hasLoadedFromDb) {
                        delay(200L)
                        continue
                    }
                    val active = latestList.filter {
                        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
                    }
                    val nm = getSystemService(NotificationManager::class.java)
                    if (active.isEmpty()) {
                        val hasPaused = latestList.any { it.status == DownloadStatus.PAUSED }
                        if (hasPaused) {
                            emptyGraceTicks = 0
                            nm?.notify(NOTIFICATION_ID, buildIdleNotification())
                            delay(2500L)
                        } else if (emptyGraceTicks < 5) {
                            // Brief grace window so freshly-enqueued downloads are never cut off
                            emptyGraceTicks += 1
                            delay(500L)
                        } else {
                            collector.cancel()
                            ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                            stopSelf()
                            break
                        }
                    } else {
                        emptyGraceTicks = 0
                        nm?.notify(NOTIFICATION_ID, buildActiveNotification(active.first(), active.size))
                        delay(1000L)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        engine.pauseAllActive()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        super.onDestroy()
    }

    private fun acquireLocks() {
        if (wakeLock == null) {
            wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BeeSurf:downloads")
                .apply {
                    setReferenceCounted(false)
                    acquire(MAX_LOCK_MS)
                }
        }
        if (wifiLock == null) {
            @Suppress("DEPRECATION")
            wifiLock = (applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "BeeSurf:downloads")
                ?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
        }
    }

    private fun servicePendingIntent(action: String, reqCode: Int, downloadId: String? = null): PendingIntent {
        val intent = Intent(this, DownloadService::class.java).apply {
            this.action = action
            if (downloadId != null) putExtra(EXTRA_DOWNLOAD_ID, downloadId)
        }
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun buildActiveNotification(item: DownloadEntity, totalActive: Int): Notification {
        val pct = if (item.totalBytes > 0) {
            ((item.downloadedBytes * 100L) / item.totalBytes).toInt().coerceIn(0, 100)
        } else 0
        val sizeStr = if (item.totalBytes > 0) formatBytes(item.totalBytes) else formatBytes(item.downloadedBytes)
        val speedStr = if (item.speedBytesPerSec > 0) "${formatBytes(item.speedBytesPerSec)}/s" else "..."
        val elapsedSec = ((System.currentTimeMillis() - item.createdAt) / 1000L).coerceAtLeast(0L)
        val etaSec = if (item.speedBytesPerSec > 0 && item.totalBytes > item.downloadedBytes) {
            (item.totalBytes - item.downloadedBytes) / item.speedBytesPerSec
        } else -1L
        val timeStr = if (etaSec >= 0L) {
            "${formatDuration(elapsedSec)}/${formatDuration(etaSec)}"
        } else {
            formatDuration(elapsedSec)
        }
        val infoLine = if (totalActive > 1) {
            "$pct% | $sizeStr | $speedStr | $timeStr (+${totalActive - 1})"
        } else {
            "$pct% | $sizeStr | $speedStr | $timeStr"
        }

        val builder = NotificationCompat.Builder(this, DownloadManagerEngine.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(item.fileName)
            .setContentText(infoLine)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "PAUSE", servicePendingIntent(ACTION_PAUSE, 101, item.id))
            .addAction(0, "STOP", servicePendingIntent(ACTION_STOP, 102, item.id))

        if (item.totalBytes > 0) {
            builder.setProgress(100, pct, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun buildIdleNotification(): Notification {
        return NotificationCompat.Builder(this, DownloadManagerEngine.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("BeeSurf Downloads")
            .setContentText("Idle")
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "EXIT", servicePendingIntent(ACTION_EXIT, 201))
            .addAction(0, "START ALL", servicePendingIntent(ACTION_START_ALL, 202))
            .addAction(0, "STOP ALL", servicePendingIntent(ACTION_STOP_ALL, 203))
            .build()
    }

    private fun formatDuration(totalSec: Long): String {
        val s = totalSec.coerceAtLeast(0L)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return when {
            h > 0 -> "${h}h${m}m"
            m > 0 -> "${m}m${sec.toString().padStart(2, '0')}s"
            else -> "${sec}s"
        }
    }

    companion object {
        const val NOTIFICATION_ID = 4201
        const val MAX_LOCK_MS = 6L * 60 * 60 * 1000
        const val ACTION_PAUSE = "com.bee.surf.download.PAUSE"
        const val ACTION_RESUME = "com.bee.surf.download.RESUME"
        const val ACTION_STOP = "com.bee.surf.download.STOP"
        const val ACTION_START_ALL = "com.bee.surf.download.START_ALL"
        const val ACTION_STOP_ALL = "com.bee.surf.download.STOP_ALL"
        const val ACTION_EXIT = "com.bee.surf.download.EXIT"
        const val EXTRA_DOWNLOAD_ID = "download_id"
    }
}
