package com.onyxmind.app.domain.resources

data class DeviceResources(
    val availableRamBytes: Long,
    val totalRamBytes: Long,
    val lowMemoryThresholdBytes: Long,
    val systemLowMemory: Boolean,
    val availableStorageBytes: Long,
    val totalStorageBytes: Long,
    val appHeapUsedBytes: Long,
    val appNativeHeapUsedBytes: Long,
) {
    val hasLowAvailableRam: Boolean
        get() = systemLowMemory || availableRamBytes <= lowMemoryThresholdBytes
}

interface DeviceResourceReader {
    fun read(): DeviceResources?
}

enum class RamPreflightStatus {
    MeasurementUnavailable,
    NoModelSelected,
    ModelUnavailable,
    LowMemory,
    BelowModelFileSize,
    Unverified,
}

data class RamPreflightResult(
    val status: RamPreflightStatus,
    val resources: DeviceResources? = null,
    val modelFileBytes: Long? = null,
)

interface RamPreflight {
    suspend fun check(modelId: String? = null): RamPreflightResult
}

object RamPreflightPolicy {
    fun evaluate(
        resources: DeviceResources?,
        modelId: String?,
        modelFileBytes: Long?,
    ): RamPreflightResult {
        if (resources == null) {
            return RamPreflightResult(RamPreflightStatus.MeasurementUnavailable)
        }
        val status = when {
            resources.hasLowAvailableRam -> RamPreflightStatus.LowMemory
            modelId == null -> RamPreflightStatus.NoModelSelected
            modelFileBytes == null -> RamPreflightStatus.ModelUnavailable
            resources.availableRamBytes < modelFileBytes -> RamPreflightStatus.BelowModelFileSize
            else -> RamPreflightStatus.Unverified
        }
        return RamPreflightResult(status, resources, modelFileBytes)
    }
}
