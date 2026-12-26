package com.musicbox.app.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.musicbox.app.MainActivity
import com.musicbox.app.MusicBoxApplication
import com.musicbox.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Keeps the process awake while [DownloadManager] works and shows its progress. It downloads nothing itself. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val downloads by lazy { (application as MusicBoxApplication).container.downloads }
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Descargas", NotificationManager.IMPORTANCE_LOW),
        )
        val shown = downloads.state.value
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification(shown),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "musicbox:downloads")
            .apply { acquire(MAX_RUN_MS) }
        scope.launch {
            downloads.state
                .distinctUntilChanged { old, new ->
                    old.isDownloading == new.isDownloading && old.finishedCount == new.finishedCount &&
                        old.totalCount == new.totalCount && old.queue.running?.title == new.queue.running?.title
                }
                .collect { state ->
                    if (state.isDownloading) notifications.notify(NOTIFICATION_ID, notification(state)) else stopSelf()
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> downloads.pauseByUser()
            ACTION_CANCEL -> downloads.cancelAll()
        }
        return START_NOT_STICKY
    }

    /** Android 15 and later limit how long this kind of service may run each day. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        downloads.pause("Android ha detenido la descarga por tiempo. Seguirá al volver a abrir MusicBox")
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun notification(state: DownloadState): Notification {
        val finished = state.finishedCount
        val total = state.totalCount
        val remaining = state.remainingMs()?.let { " · ${formatRemainingTime(it)}" }.orEmpty()
        val openApp = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PENDING_INTENT_FLAGS)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_notification)
            .setContentTitle(state.queue.running?.title?.ifEmpty { null } ?: "Descargando música")
            .setContentText(if (total > 0) "$finished de $total canciones$remaining" else "Preparando la lista…")
            .setProgress(total, finished, total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)
            .addAction(0, "Pausar", serviceAction(ACTION_PAUSE))
            .addAction(0, "Cancelar", serviceAction(ACTION_CANCEL))
            .build()
    }

    private fun serviceAction(action: String) =
        PendingIntent.getService(this, 0, Intent(this, DownloadService::class.java).setAction(action), PENDING_INTENT_FLAGS)

    companion object {
        private const val TAG = "DownloadService"
        private const val CHANNEL_ID = "downloads"
        private const val NOTIFICATION_ID = 2001
        private const val ACTION_PAUSE = "com.musicbox.app.action.PAUSE_DOWNLOAD"
        private const val ACTION_CANCEL = "com.musicbox.app.action.CANCEL_DOWNLOAD"
        private const val MAX_RUN_MS = 6 * 60 * 60 * 1000L
        private const val PENDING_INTENT_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        fun start(context: Context) {
            // Refused if the app is not on screen: the download still runs, without this protection.
            runCatching { ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java)) }
                .onFailure { Log.w(TAG, "Could not start the download service", it) }
        }
    }
}
