package com.onyxmind.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.onyxmind.app.data.download.DownloadEntity
import com.onyxmind.app.data.download.OnyxMindDatabase
import com.onyxmind.app.domain.model.DownloadStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DownloadDatabaseTest {
    private lateinit var database: OnyxMindDatabase

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, OnyxMindDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun cancellationPreventsVerificationAndActivation() = runBlocking {
        val dao = database.downloadDao()
        dao.insert(record())
        assertEquals(1, dao.markDownloading(MODEL_ID, 2L))
        assertEquals(1, dao.requestCancellation(MODEL_ID, 3L))

        assertEquals(0, dao.markVerifying(MODEL_ID, 1_000L, 4L))
        assertEquals(DownloadStatus.Downloading.name, dao.get(MODEL_ID)?.status)
        assertEquals(true, dao.get(MODEL_ID)?.cancellationRequested)

        assertEquals(1, dao.finishCancellation(MODEL_ID, 5L))
        assertEquals(DownloadStatus.Cancelled.name, dao.get(MODEL_ID)?.status)
    }

    @Test
    fun completedDownloadCannotBeChangedBackToCancelled() = runBlocking {
        val dao = database.downloadDao()
        dao.insert(record())
        assertEquals(1, dao.markDownloading(MODEL_ID, 2L))
        assertEquals(1, dao.markVerifying(MODEL_ID, 1_000L, 3L))
        dao.markAvailable(MODEL_ID, 4L)

        assertEquals(0, dao.requestCancellation(MODEL_ID, 5L))
        assertEquals(0, dao.finishCancellation(MODEL_ID, 6L))
        assertEquals(DownloadStatus.Available.name, dao.get(MODEL_ID)?.status)
    }

    @Test
    fun validCompletionReachesAvailableOnlyAfterVerifying() = runBlocking {
        val dao = database.downloadDao()
        dao.insert(record())
        assertEquals(1, dao.markDownloading(MODEL_ID, 2L))
        assertEquals(1, dao.markVerifying(MODEL_ID, 1_000L, 3L))
        dao.markAvailable(MODEL_ID, 4L)

        val result = requireNotNull(dao.get(MODEL_ID))
        assertEquals(DownloadStatus.Available.name, result.status)
        assertEquals(1_000L, result.downloadedBytes)
        assertNull(result.temporaryFilePath)
        assertNull(result.errorCode)
    }

    private fun record() = DownloadEntity(
        modelId = MODEL_ID,
        status = DownloadStatus.Queued.name,
        temporaryFilePath = "/internal/model-transfers/test.part",
        expectedBytes = 1_000L,
        downloadedBytes = 0L,
        bytesPerSecond = null,
        estimatedRemainingSeconds = null,
        cancellationRequested = false,
        errorCode = null,
        requiredStorageBytes = 1_256L,
        availableStorageBytes = 10_000L,
        createdAtEpochMillis = 1L,
        updatedAtEpochMillis = 1L,
    )

    private companion object {
        const val MODEL_ID = "qwen25_15b_q4km"
    }
}
