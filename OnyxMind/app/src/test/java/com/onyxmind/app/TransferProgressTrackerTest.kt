package com.onyxmind.app

import com.onyxmind.app.domain.model.TransferProgressTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TransferProgressTrackerTest {
    @Test
    fun speedAndEtaUseRealByteAndTimeSamples() {
        val tracker = TransferProgressTracker(totalBytes = 10_000L)
        assertNull(tracker.record(0L, 1_000_000_000L, force = true)?.bytesPerSecond)
        assertNull(tracker.record(2_000L, 1_100_000_000L))

        val measurement = tracker.record(4_000L, 2_000_000_000L, force = true)
        assertNotNull(measurement)
        assertEquals(4_000L, measurement?.bytesPerSecond)
        // 6,000 remaining bytes at 4,000 bytes/second require two whole seconds.
        assertEquals(2L, measurement?.estimatedRemainingSeconds)
    }

    @Test
    fun unknownSpeedDoesNotProduceAnEta() {
        val tracker = TransferProgressTracker(totalBytes = 10_000L)
        val measurement = tracker.record(1_000L, 1_000_000_000L, force = true)
        assertNull(measurement?.bytesPerSecond)
        assertNull(measurement?.estimatedRemainingSeconds)
    }

    @Test
    fun completedTransferHasZeroEtaWhenSpeedExists() {
        val tracker = TransferProgressTracker(totalBytes = 2_000L)
        tracker.record(0L, 1_000_000_000L, force = true)
        val measurement = tracker.record(2_000L, 2_000_000_000L, force = true)
        assertEquals(2_000L, measurement?.bytesPerSecond)
        assertEquals(0L, measurement?.estimatedRemainingSeconds)
    }
}
