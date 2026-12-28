package com.example.downloads

import android.app.Notification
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the process, CPU and Wi-Fi awake while downloads are running.
 * The transfers themselves stay in [DownloadManagerEngine]; this service stops itself when
 * the engine reports that none are active.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watcher: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private val engine: DownloadManagerEngine
        get() = (application as BeeSurfApplication).downloadManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must be called before anything that could stop the service.
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(engine.activeCount.value),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
        acquireLocks()
        watcher?.cancel()
        watcher = scope.launch {
            engine.activeCount.collect { count ->
                if (count == 0) {
                    ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    getSystemService(android.app.NotificationManager::class.java)
                        ?.notify(NOTIFICATION_ID, buildNotification(count))
                }
            }
        }
        return START_NOT_STICKY
    }

    // Android 15+ limits dataSync services to about 6 hours per day.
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

    private fun buildNotification(count: Int): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, DownloadManagerEngine.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("BeeSurf")
            .setContentText(if (count == 1) "1 download running" else "$count downloads running")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private companion object {
        const val NOTIFICATION_ID = 4201
        const val MAX_LOCK_MS = 6L * 60 * 60 * 1000
    }
}
