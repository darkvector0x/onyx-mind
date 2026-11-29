package com.onyxmind.app

import com.onyxmind.app.domain.resources.DeviceResources
import com.onyxmind.app.domain.resources.RamPreflightPolicy
import com.onyxmind.app.domain.resources.RamPreflightStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class RamPreflightPolicyTest {
    @Test
    fun missingMeasurementIsReportedWithoutGuessing() {
        val result = RamPreflightPolicy.evaluate(null, "model", 100L)

        assertEquals(RamPreflightStatus.MeasurementUnavailable, result.status)
        assertEquals(null, result.resources)
    }

    @Test
    fun noModelAndUnavailableModelAreDistinct() {
        val noModel = RamPreflightPolicy.evaluate(resources(), null, null)
        val unavailable = RamPreflightPolicy.evaluate(resources(), "model", null)

        assertEquals(RamPreflightStatus.NoModelSelected, noModel.status)
        assertEquals(RamPreflightStatus.ModelUnavailable, unavailable.status)
    }

    @Test
    fun systemAndThresholdLowMemoryTakePrecedence() {
        val systemLowMemory = RamPreflightPolicy.evaluate(
            resources(systemLowMemory = true),
            null,
            null,
        )
        val thresholdLowMemory = RamPreflightPolicy.evaluate(
            resources(availableRamBytes = 500L, lowMemoryThresholdBytes = 500L),
            "model",
            100L,
        )

        assertEquals(RamPreflightStatus.LowMemory, systemLowMemory.status)
        assertEquals(RamPreflightStatus.LowMemory, thresholdLowMemory.status)
    }

    @Test
    fun availableRamBelowTheFileSizeProducesAConservativeWarning() {
        val result = RamPreflightPolicy.evaluate(
            resources(availableRamBytes = 999L),
            "model",
            1_000L,
        )

        assertEquals(RamPreflightStatus.BelowModelFileSize, result.status)
        assertEquals(1_000L, result.modelFileBytes)
    }

    @Test
    fun sufficientFileSizeComparisonIsStillUnverified() {
        val result = RamPreflightPolicy.evaluate(
            resources(availableRamBytes = 4_000L),
            "model",
            1_000L,
        )

        assertEquals(RamPreflightStatus.Unverified, result.status)
        assertEquals(4_000L, result.resources?.availableRamBytes)
    }

    private fun resources(
        availableRamBytes: Long = 4_000L,
        lowMemoryThresholdBytes: Long = 500L,
        systemLowMemory: Boolean = false,
    ) = DeviceResources(
        availableRamBytes = availableRamBytes,
        totalRamBytes = 8_000L,
        lowMemoryThresholdBytes = lowMemoryThresholdBytes,
        systemLowMemory = systemLowMemory,
        availableStorageBytes = 20_000L,
        totalStorageBytes = 100_000L,
        appHeapUsedBytes = 100L,
        appNativeHeapUsedBytes = 50L,
    )
}
