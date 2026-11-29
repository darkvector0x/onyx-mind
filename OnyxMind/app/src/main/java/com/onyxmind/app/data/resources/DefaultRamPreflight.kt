package com.onyxmind.app.data.resources

import com.onyxmind.app.data.models.ModelFileStorage
import com.onyxmind.app.domain.resources.DeviceResourceReader
import com.onyxmind.app.domain.resources.RamPreflight
import com.onyxmind.app.domain.resources.RamPreflightPolicy
import com.onyxmind.app.domain.resources.RamPreflightResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DefaultRamPreflight(
    private val resourceReader: DeviceResourceReader,
    private val fileStorage: ModelFileStorage,
) : RamPreflight {
    override suspend fun check(modelId: String?): RamPreflightResult = withContext(Dispatchers.IO) {
        val resources = resourceReader.read()
        val modelFileBytes = modelId?.let(fileStorage::availableModelFileSize)
        RamPreflightPolicy.evaluate(resources, modelId, modelFileBytes)
    }
}
