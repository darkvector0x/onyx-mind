package com.onyxmind.app.domain.settings

import com.onyxmind.app.domain.inference.ModelRuntime
import com.onyxmind.app.domain.inference.ModelRuntimeResult
import com.onyxmind.app.domain.inference.ModelRuntimeStatus
import com.onyxmind.app.domain.model.ModelRepository
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.first

class AutoLoadController(
    private val settingsRepository: SettingsRepository,
    private val modelRepository: ModelRepository,
    private val modelRuntime: ModelRuntime,
) {
    private val attempted = AtomicBoolean(false)

    suspend fun loadOnVisibleStart(): ModelRuntimeResult? {
        if (!attempted.compareAndSet(false, true)) return null
        if (!settingsRepository.settings.first().autoLoad) return null

        modelRepository.refresh()
        val modelId = modelRepository.state.value.activeModelId ?: return null
        if (modelRuntime.state.value.status != ModelRuntimeStatus.NotLoaded) return null

        // ModelRuntime.load() performs the same availability and RAM preflight as manual loading.
        return modelRuntime.load(modelId)
    }
}
