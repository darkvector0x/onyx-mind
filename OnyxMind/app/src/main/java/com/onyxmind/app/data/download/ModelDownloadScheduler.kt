package com.onyxmind.app.data.download

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.PersistableBundle
import androidx.annotation.RequiresApi
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf

interface ModelDownloadScheduler {
    suspend fun schedule(modelId: String, expectedBytes: Long): Boolean
    suspend fun cancel()
    suspend fun isScheduled(): Boolean
}

class SystemModelDownloadScheduler(context: Context) : ModelDownloadScheduler {
    private val applicationContext = context.applicationContext
    private val workManager = WorkManager.getInstance(applicationContext)

    override suspend fun schedule(modelId: String, expectedBytes: Long): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            scheduleUserInitiatedJob(modelId, expectedBytes)
        } else {
            scheduleForegroundWorker(modelId)
        }
    }

    override suspend fun cancel() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                applicationContext.getSystemService(JobScheduler::class.java)?.cancel(DOWNLOAD_JOB_ID)
            } else {
                workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            }
        } catch (_: RuntimeException) {
            // The database cancellation flag still prevents verification and activation.
        }
    }

    override suspend fun isScheduled(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                applicationContext.getSystemService(JobScheduler::class.java)
                    ?.getPendingJob(DOWNLOAD_JOB_ID) != null
            } else {
                workManager.getWorkInfosForUniqueWork(UNIQUE_WORK_NAME).get().any { work ->
                    work.state == WorkInfo.State.ENQUEUED || work.state == WorkInfo.State.RUNNING
                }
            }
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            true
        } catch (_: Exception) {
            // Unknown scheduler state must not trigger destructive reconciliation.
            true
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun scheduleUserInitiatedJob(modelId: String, expectedBytes: Long): Boolean {
        val network = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val extras = PersistableBundle().apply { putString(KEY_MODEL_ID, modelId) }
        val job = JobInfo.Builder(
            DOWNLOAD_JOB_ID,
            ComponentName(applicationContext, ModelDownloadJobService::class.java),
        )
            .setUserInitiated(true)
            .setRequiredNetwork(network)
            .setEstimatedNetworkBytes(expectedBytes, expectedBytes)
            .setRequiresStorageNotLow(true)
            .setExtras(extras)
            .build()
        return try {
            applicationContext.getSystemService(JobScheduler::class.java)?.schedule(job) ==
                JobScheduler.RESULT_SUCCESS
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun scheduleForegroundWorker(modelId: String): Boolean {
        val request = OneTimeWorkRequest.Builder(ModelDownloadWorker::class.java)
            .setInputData(workDataOf(KEY_MODEL_ID to modelId))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresStorageNotLow(true)
                    .build(),
            )
            .build()
        return try {
            workManager.enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
            true
        } catch (_: IllegalStateException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    companion object {
        const val KEY_MODEL_ID = "modelId"
        const val DOWNLOAD_JOB_ID = 41001
        const val UNIQUE_WORK_NAME = "catalog-model-download"
    }
}
