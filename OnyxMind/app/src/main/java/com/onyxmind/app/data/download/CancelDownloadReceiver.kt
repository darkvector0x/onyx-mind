package com.onyxmind.app.data.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.onyxmind.app.OnyxMindApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CancelDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val modelId = intent.getStringExtra(ModelDownloadScheduler.KEY_MODEL_ID) ?: return
        val pendingResult = goAsync()
        val application = context.applicationContext as OnyxMindApplication
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                application.services.downloadRepository.cancelDownload(modelId)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
