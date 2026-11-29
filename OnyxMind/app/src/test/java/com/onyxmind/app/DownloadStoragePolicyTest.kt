package com.onyxmind.app

import com.onyxmind.app.data.download.DownloadStoragePolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadStoragePolicyTest {
    @Test
    fun reserveIsAtLeast256MiB() {
        val fileBytes = 986_049_088L
        assertEquals(256L * 1024L * 1024L, DownloadStoragePolicy.reserveBytes(fileBytes))
        assertEquals(
            fileBytes + 256L * 1024L * 1024L,
            DownloadStoragePolicy.requiredBytes(fileBytes),
        )
    }

    @Test
    fun fivePercentReserveWinsForVeryLargeFiles() {
        val fileBytes = 10_000_000_000L
        assertEquals(500_000_000L, DownloadStoragePolicy.reserveBytes(fileBytes))
    }

    @Test
    fun remainingRequirementDoesNotCountAlreadyWrittenBytes() {
        val fileBytes = 2_000_000_000L
        val downloadedBytes = 1_000_000_000L
        assertEquals(
            fileBytes - downloadedBytes + DownloadStoragePolicy.reserveBytes(fileBytes),
            DownloadStoragePolicy.requiredBytes(fileBytes, downloadedBytes),
        )
    }
}
