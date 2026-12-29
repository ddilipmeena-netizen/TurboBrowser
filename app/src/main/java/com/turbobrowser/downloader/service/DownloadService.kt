package com.turbobrowser.downloader.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.turbobrowser.downloader.MainActivity
import com.turbobrowser.downloader.R
import com.turbobrowser.downloader.TurboBrowserApp
import com.turbobrowser.downloader.engine.CoordinatorEvent
import com.turbobrowser.downloader.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class DownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private var eventsJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels(this)
        acquireLocks()
        startForegroundCompat(buildSummaryNotification("Preparing downloads...", "0 B/s", 0, 0, true))

        val coordinator = (application as TurboBrowserApp).coordinator

        eventsJob = serviceScope.launch {
            coordinator.events.collectLatest { event ->
                when (event) {
                    is CoordinatorEvent.DownloadExpired -> {
                        postAlertNotification(
                            id = 2000 + event.taskId.toInt(),
                            title = "Link expired: ${event.fileName}",
                            text = "${event.reason}. Tap to refresh link & resume."
                        )
                    }
                    is CoordinatorEvent.DownloadCompleted -> {
                        postAlertNotification(
                            id = 3000 + event.taskId.toInt(),
                            title = "Download complete",
                            text = event.fileName
                        )
                    }
                    is CoordinatorEvent.Toast -> Unit
                }
            }
        }

        monitorJob = serviceScope.launch {
            var emptyTicks = 0
            while (true) {
                val items = coordinator.downloadsFlow.first()
                val active = items.filter { it.task.status.isActive }
                if (active.isEmpty() && !coordinator.hasActiveDownloads()) {
                    emptyTicks++
                    if (emptyTicks >= 3) {
                        releaseLocks()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        break
                    }
                    delay(1000L)
                    continue
                }
                emptyTicks = 0

                val totalSpeed = active.sumOf { it.progress?.speedBytesPerSec ?: 0L }
                val totalConnections = active.sumOf { it.progress?.activeConnections ?: 0 }
                val totalBytes = active.sumOf { it.totalBytes.coerceAtLeast(0L) }
                val downloadedBytes = active.sumOf { it.downloadedBytes }
                val percent = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0

                val title = if (active.size == 1) {
                    active[0].task.fileName
                } else {
                    "${active.size} active downloads"
                }
                val content = "${Formatters.formatSpeed(totalSpeed)} • $totalConnections conn • $percent%"

                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(
                    FOREGROUND_NOTIF_ID,
                    buildSummaryNotification(title, content, percent, 100, totalBytes <= 0L)
                )
                delay(1000L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        acquireLocks()
        val coordinator = (application as TurboBrowserApp).coordinator
        when (intent?.action) {
            ACTION_PAUSE_ALL -> coordinator.pauseAll()
            ACTION_RESUME_ALL -> coordinator.resumeAll()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        eventsJob?.cancel()
        serviceScope.cancel()
        releaseLocks()
        super.onDestroy()
    }

    private fun acquireLocks() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TurboBrowser::DownloadWakeLock").apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(4 * 60 * 60 * 1000L) // up to 4 hours per session, released when done
            }
        }
        runCatching {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "TurboBrowser::DownloadWifiLock").apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                FOREGROUND_NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(FOREGROUND_NOTIF_ID, notification)
        }
    }

    private fun buildSummaryNotification(
        title: String,
        content: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                putExtra(EXTRA_OPEN_TAB, "downloads")
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val pauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadService::class.java).apply { action = ACTION_PAUSE_ALL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ACTIVE)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setProgress(max, progress, indeterminate)
            .addAction(android.R.drawable.ic_media_pause, "Pause All", pauseIntent)
            .build()
    }

    private fun postAlertNotification(id: Int, title: String, text: String) {
        val openIntent = PendingIntent.getActivity(
            this,
            id,
            Intent(this, MainActivity::class.java).apply {
                putExtra(EXTRA_OPEN_TAB, "downloads")
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(id, notification) }
    }

    companion object {
        const val CHANNEL_ACTIVE = "turbo_downloads_active"
        const val CHANNEL_ALERTS = "turbo_downloads_alerts"
        const val FOREGROUND_NOTIF_ID = 1001
        const val ACTION_PAUSE_ALL = "com.turbobrowser.downloader.PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.turbobrowser.downloader.RESUME_ALL"
        const val EXTRA_OPEN_TAB = "open_tab"

        fun createNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val activeChannel = NotificationChannel(
                    CHANNEL_ACTIVE,
                    context.getString(R.string.notif_channel_downloads),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notif_channel_downloads_desc)
                }
                val alertChannel = NotificationChannel(
                    CHANNEL_ALERTS,
                    context.getString(R.string.notif_channel_alerts),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = context.getString(R.string.notif_channel_alerts_desc)
                }
                nm.createNotificationChannel(activeChannel)
                nm.createNotificationChannel(alertChannel)
            }
        }
    }
}
