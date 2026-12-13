package com.example.swara_editor.videoeditor.services

import android.R
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import com.example.swara_editor.videoeditor.utils.ExportStatus
import com.example.swara_editor.videoeditor.utils.VideoExportManager
import kotlinx.coroutines.*

@UnstableApi
class VideoExportService : Service() {
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var observeJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val channelId = "video_export_channel"
    private val notificationId = 1001

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_CANCEL_EXPORT) {
            VideoExportManager.cancelExport(this)
            stopForegroundService()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        startForegroundWithNotification()
        observeExportState()

        return START_STICKY
    }

    private fun observeExportState() {
        observeJob?.cancel()
        observeJob = serviceScope.launch {
            VideoExportManager.exportState.collect { state ->
                updateNotification(state.statusMessage, state.progressPercentage, state.status, state.outputUri)
                if (state.status == ExportStatus.COMPLETED || state.status == ExportStatus.FAILED || state.status == ExportStatus.CANCELLED) {
                    delay(2000)
                    stopForegroundService()
                }
            }
        }
    }

    private fun acquireWakeLock() {
        try {
            val powerManager = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SwaraEditor:ExportWakeLock").apply {
                acquire(30 * 60 * 1000L) // 30 minutes max timeout
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            wakeLock = null
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Video Export Engine",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows video rendering progress"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun startForegroundWithNotification() {
        val notification = buildNotification("Preparing export...", 0, ExportStatus.PREPARING, null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
            startForeground(notificationId, notification, type)
        } else {
            startForeground(notificationId, notification)
        }
    }

    private fun updateNotification(message: String, progress: Int, status: ExportStatus, outputUri: Uri?) {
        val notification = buildNotification(message, progress, status, outputUri)
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notificationId, notification)
    }

    private fun buildNotification(message: String, progress: Int, status: ExportStatus, outputUri: Uri?): Notification {
        val cancelIntent = Intent(this, VideoExportService::class.java).apply {
            action = ACTION_CANCEL_EXPORT
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            0,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Swara Editor")
            .setContentText(message)
            .setSmallIcon(R.drawable.stat_sys_download)
            .setOngoing(status == ExportStatus.PREPARING || status == ExportStatus.RENDERING || status == ExportStatus.FINALIZING)
            .setAutoCancel(status == ExportStatus.COMPLETED || status == ExportStatus.FAILED)

        if (status == ExportStatus.RENDERING) {
            builder.setProgress(100, progress, false)
        } else if (status == ExportStatus.PREPARING || status == ExportStatus.FINALIZING) {
            builder.setProgress(100, 0, true)
        }

        if (status == ExportStatus.PREPARING || status == ExportStatus.RENDERING) {
            builder.addAction(R.drawable.ic_menu_close_clear_cancel, "Cancel Export", cancelPendingIntent)
        }

        if (status == ExportStatus.COMPLETED && outputUri != null) {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(outputUri, "video/mp4")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val viewPendingIntent = PendingIntent.getActivity(
                this,
                1,
                viewIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_media_play, "View Video", viewPendingIntent)
        }

        return builder.build()
    }

    private fun stopForegroundService() {
        releaseWakeLock()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        observeJob?.cancel()
        releaseWakeLock()
    }

    companion object {
        const val ACTION_CANCEL_EXPORT = "com.example.swara_editor.CANCEL_EXPORT"
    }
}
