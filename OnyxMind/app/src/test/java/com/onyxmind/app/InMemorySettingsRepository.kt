package com.onyxmind.app

import com.onyxmind.app.domain.settings.AppSettings
import com.onyxmind.app.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class InMemorySettingsRepository(
    initialSettings: AppSettings = AppSettings(),
) : SettingsRepository {
    private val mutableSettings = MutableStateFlow(initialSettings)
    override val settings: StateFlow<AppSettings> = mutableSettings.asStateFlow()

    val savedSettings = mutableListOf<AppSettings>()
    var failOnSave = false

    override suspend fun save(settings: AppSettings) {
        if (failOnSave) throw IllegalStateException("Test save failure")
        savedSettings += settings
        mutableSettings.value = settings
    }
}
