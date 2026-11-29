package com.onyxmind.app.data.download

import android.app.job.JobParameters
import android.app.job.JobService
import android.os.Build
import androidx.annotation.RequiresApi
import com.onyxmind.app.OnyxMindApplication
import com.onyxmind.app.domain.model.DownloadStatus
import com.onyxmind.app.domain.model.ModelDownload
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class ModelDownloadJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runningJobs = ConcurrentHashMap<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        val modelId = params.extras.getString(ModelDownloadScheduler.KEY_MODEL_ID) ?: return false
        val application = application as OnyxMindApplication
        val notifications = DownloadNotifications(applicationContext)
        postNotification(params, notifications, notifications.build(modelId))

        val job = serviceScope.launch(start = CoroutineStart.LAZY) {
            try {
                application.services.downloadExecutor.execute(
                    modelId = modelId,
                    onProgress = { measurement ->
                        val download = ModelDownload(
                            modelId = modelId,
                            status = DownloadStatus.Downloading,
                            expectedBytes = measurement.totalBytes,
                            downloadedBytes = measurement.downloadedBytes,
                            bytesPerSecond = measurement.bytesPerSecond,
                            estimatedRemainingSeconds = measurement.estimatedRemainingSeconds,
                            updatedAtEpochMillis = System.currentTimeMillis(),
                        )
                        postNotification(params, notifications, notifications.build(modelId, download))
                    },
                    onVerification = {
                        val expectedBytes = application.services.modelManifest
                            .value.sourceFor(modelId)?.expectedBytes ?: 0L
                        val download = ModelDownload(
                            modelId = modelId,
                            status = DownloadStatus.Verifying,
                            expectedBytes = expectedBytes,
                            downloadedBytes = expectedBytes,
                            updatedAtEpochMillis = System.currentTimeMillis(),
                        )
                        postNotification(params, notifications, notifications.build(modelId, download))
                    },
                )
            } finally {
                runningJobs.remove(params.jobId)
                jobFinished(params, false)
            }
        }
        runningJobs[params.jobId] = job
        job.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        runningJobs.remove(params.jobId)?.cancel()
        return false
    }

    override fun onDestroy() {
        runningJobs.values.forEach(Job::cancel)
        runningJobs.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun postNotification(
        params: JobParameters,
        notifications: DownloadNotifications,
        notification: android.app.Notification,
    ) {
        try {
            setNotification(
                params,
                DownloadNotifications.NOTIFICATION_ID,
                notification,
                JobService.JOB_END_NOTIFICATION_POLICY_REMOVE,
            )
        } catch (_: SecurityException) {
            // The system still manages the UIDT job; in-app progress remains available.
        }
    }
}
