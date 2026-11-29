package com.onyxmind.app.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.onyxmind.app.R
import com.onyxmind.app.domain.model.DownloadStatus
import com.onyxmind.app.domain.model.ModelCatalog
import com.onyxmind.app.domain.model.ModelDownload

class DownloadNotifications(context: Context) {
    private val applicationContext = context.applicationContext
    private val notificationManager = applicationContext.getSystemService(NotificationManager::class.java)

    init {
        createChannel()
    }

    fun build(modelId: String, download: ModelDownload? = null): Notification {
        val modelName = ModelCatalog.findById(modelId)?.name ?: modelId
        val status = download?.status ?: DownloadStatus.Queued
        val percent = download
            ?.takeIf { it.expectedBytes > 0L }
            ?.let { (it.downloadedBytes * 100L / it.expectedBytes).toInt().coerceIn(0, 100) }
            ?: 0
        val text = when (status) {
            DownloadStatus.Verifying -> applicationContext.getString(R.string.notification_verifying)
            DownloadStatus.Downloading -> applicationContext.getString(
                R.string.notification_download_progress,
                percent,
            )
            else -> applicationContext.getString(R.string.notification_waiting)
        }
        val cancelIntent = Intent(applicationContext, CancelDownloadReceiver::class.java)
            .putExtra(ModelDownloadScheduler.KEY_MODEL_ID, modelId)
        val cancelPendingIntent = PendingIntent.getBroadcast(
            applicationContext,
            modelId.hashCode(),
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(applicationContext.getString(R.string.notification_download_title, modelName))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, percent, status != DownloadStatus.Downloading)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                applicationContext.getString(R.string.action_cancel_download),
                cancelPendingIntent,
            )
            .build()
    }

    fun foregroundInfo(modelId: String, download: ModelDownload? = null): ForegroundInfo =
        ForegroundInfo(
            NOTIFICATION_ID,
            build(modelId, download),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )

    fun update(modelId: String, download: ModelDownload?) {
        try {
            notificationManager?.notify(NOTIFICATION_ID, build(modelId, download))
        } catch (_: SecurityException) {
            // In-app progress remains available when notification permission is denied.
        }
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            applicationContext.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = applicationContext.getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        notificationManager?.createNotificationChannel(channel)
    }

    companion object {
        const val NOTIFICATION_ID = 41002
        const val CHANNEL_ID = "model_downloads"
    }
}
