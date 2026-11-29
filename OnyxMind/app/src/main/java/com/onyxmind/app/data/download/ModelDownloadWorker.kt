package com.onyxmind.app.data.download

import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.onyxmind.app.OnyxMindApplication
import com.onyxmind.app.domain.model.DownloadErrorCode
import com.onyxmind.app.domain.model.DownloadStatus
import com.onyxmind.app.domain.model.ModelDownload

class ModelDownloadWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val modelId = inputData.getString(ModelDownloadScheduler.KEY_MODEL_ID)
            ?: return Result.failure()
        val application = applicationContext as OnyxMindApplication
        val notifications = DownloadNotifications(applicationContext)
        try {
            setForeground(notifications.foregroundInfo(modelId))
        } catch (_: SecurityException) {
            application.services.downloadRepository.failBeforeExecution(
                modelId,
                DownloadErrorCode.Scheduling,
            )
            return Result.failure()
        } catch (_: ForegroundServiceStartNotAllowedException) {
            application.services.downloadRepository.failBeforeExecution(
                modelId,
                DownloadErrorCode.Scheduling,
            )
            return Result.failure()
        } catch (_: IllegalStateException) {
            application.services.downloadRepository.failBeforeExecution(
                modelId,
                DownloadErrorCode.Scheduling,
            )
            return Result.failure()
        }

        return when (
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
                    updateForeground(notifications, modelId, download)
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
                    updateForeground(notifications, modelId, download)
                },
            )
        ) {
            DownloadExecutionResult.Completed -> Result.success()
            DownloadExecutionResult.Cancelled,
            DownloadExecutionResult.Failed -> Result.failure()
        }
    }

    private suspend fun updateForeground(
        notifications: DownloadNotifications,
        modelId: String,
        download: ModelDownload,
    ) {
        try {
            setForeground(notifications.foregroundInfo(modelId, download))
        } catch (_: SecurityException) {
            // A notification update failure must not invalidate downloaded bytes.
        } catch (_: ForegroundServiceStartNotAllowedException) {
            // The initial foreground start already succeeded; in-app state remains authoritative.
        } catch (_: IllegalStateException) {
            // WorkManager may already be stopping; cancellation is handled by the executor.
        }
    }
}
