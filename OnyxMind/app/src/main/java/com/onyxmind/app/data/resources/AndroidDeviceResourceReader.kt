package com.onyxmind.app.data.resources

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.StatFs
import com.onyxmind.app.domain.resources.DeviceResourceReader
import com.onyxmind.app.domain.resources.DeviceResources

class AndroidDeviceResourceReader(context: Context) : DeviceResourceReader {
    private val applicationContext = context.applicationContext

    override fun read(): DeviceResources? {
        return try {
            val activityManager = applicationContext.getSystemService(ActivityManager::class.java)
                ?: return null
            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(memoryInfo)
            val storage = StatFs(applicationContext.filesDir.absolutePath)
            val runtime = Runtime.getRuntime()
            DeviceResources(
                availableRamBytes = memoryInfo.availMem,
                totalRamBytes = memoryInfo.totalMem,
                lowMemoryThresholdBytes = memoryInfo.threshold,
                systemLowMemory = memoryInfo.lowMemory,
                availableStorageBytes = storage.availableBytes,
                totalStorageBytes = storage.totalBytes,
                appHeapUsedBytes = runtime.totalMemory() - runtime.freeMemory(),
                appNativeHeapUsedBytes = Debug.getNativeHeapAllocatedSize(),
            )
        } catch (_: RuntimeException) {
            null
        }
    }
}
