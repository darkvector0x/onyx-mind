package com.onyxmind.app.data.download

import android.content.Context
import android.os.StatFs
import com.onyxmind.app.domain.model.StorageCheckResult
import java.io.IOException

object DownloadStoragePolicy {
    const val MINIMUM_RESERVE_BYTES = 256L * 1024L * 1024L
    const val RESERVE_DIVISOR = 20L

    fun reserveBytes(expectedBytes: Long): Long {
        require(expectedBytes >= 0L)
        return maxOf(MINIMUM_RESERVE_BYTES, expectedBytes / RESERVE_DIVISOR)
    }

    fun requiredBytes(expectedBytes: Long, downloadedBytes: Long = 0L): Long {
        require(expectedBytes >= 0L && downloadedBytes in 0L..expectedBytes)
        val remainingBytes = expectedBytes - downloadedBytes
        val reserve = reserveBytes(expectedBytes)
        require(remainingBytes <= Long.MAX_VALUE - reserve) { "Storage requirement overflow" }
        return remainingBytes + reserve
    }
}

data class StorageSnapshot(
    val requiredBytes: Long,
    val availableBytes: Long,
) {
    val hasEnoughSpace: Boolean get() = availableBytes >= requiredBytes
}

class DownloadStorageChecker(context: Context) {
    private val storageRoot = context.applicationContext.filesDir

    fun snapshot(expectedBytes: Long, downloadedBytes: Long = 0L): StorageSnapshot = StorageSnapshot(
        requiredBytes = DownloadStoragePolicy.requiredBytes(expectedBytes, downloadedBytes),
        availableBytes = StatFs(storageRoot.absolutePath).availableBytes,
    )

    fun resultForSource(expectedBytes: Long?): StorageCheckResult {
        if (expectedBytes == null) return StorageCheckResult(sourceAvailable = false)
        return try {
            val snapshot = snapshot(expectedBytes)
            StorageCheckResult(
                sourceAvailable = true,
                expectedBytes = expectedBytes,
                requiredBytes = snapshot.requiredBytes,
                availableBytes = snapshot.availableBytes,
            )
        } catch (_: RuntimeException) {
            StorageCheckResult(sourceAvailable = true, checkFailed = true)
        }
    }

    fun requireSpace(expectedBytes: Long, downloadedBytes: Long = 0L): StorageSnapshot {
        val snapshot = snapshot(expectedBytes, downloadedBytes)
        if (!snapshot.hasEnoughSpace) throw InsufficientStorageException(snapshot)
        return snapshot
    }
}

class InsufficientStorageException(
    val snapshot: StorageSnapshot,
) : IOException("Not enough internal storage")
