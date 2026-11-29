package com.onyxmind.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.onyxmind.app.domain.resources.DeviceResourceReader
import com.onyxmind.app.domain.resources.DeviceResources
import com.onyxmind.app.domain.settings.AppSettings
import com.onyxmind.app.domain.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class SettingsUiState(
    val systemPromptOverride: String? = null,
    val temperature: Float = AppSettings.DEFAULT_TEMPERATURE,
    val topP: Float = AppSettings.DEFAULT_TOP_P,
    val maxTokens: Int = AppSettings.DEFAULT_MAX_TOKENS,
    val contextLength: Int = AppSettings.DEFAULT_CONTEXT_LENGTH,
    val autoLoad: Boolean = AppSettings.DEFAULT_AUTO_LOAD,
    val hasUnsavedChanges: Boolean = false,
    val settingsLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val resources: DeviceResources? = null,
    val resourcesMeasured: Boolean = false,
)

enum class SettingsEvent {
    Saved,
    SaveFailed,
    ReadFailed,
}

class SettingsViewModel(
    private val resourceReader: DeviceResourceReader,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val eventChannel = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()
    private var editRevision = 0L

    init {
        viewModelScope.launch {
            try {
                settingsRepository.settings.collect { saved ->
                    _uiState.update { current ->
                        if (current.hasUnsavedChanges) {
                            current.copy(settingsLoaded = true)
                        } else {
                            current.applySaved(saved)
                        }
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update { it.copy(settingsLoaded = true) }
                eventChannel.trySend(SettingsEvent.ReadFailed)
            }
        }
    }

    fun updateSystemPrompt(value: String) = mutate { copy(systemPromptOverride = value) }

    fun updateTemperature(value: Float) = mutate {
        copy(temperature = (value.coerceIn(0f, 1.5f) * 20).roundToInt() / 20f)
    }

    fun updateTopP(value: Float) = mutate {
        copy(topP = (value.coerceIn(0.1f, 1f) * 20).roundToInt() / 20f)
    }

    fun updateMaxTokens(value: Int) {
        if (value in AppSettings.MAX_TOKEN_OPTIONS) mutate { copy(maxTokens = value) }
    }

    fun updateContextLength(value: Int) {
        if (value in AppSettings.CONTEXT_LENGTH_OPTIONS) mutate { copy(contextLength = value) }
    }

    fun updateAutoLoad(value: Boolean) = mutate { copy(autoLoad = value) }

    fun saveSettings() {
        val current = _uiState.value
        if (!current.settingsLoaded || current.isSaving) return
        val draft = current.toAppSettings()
        val savedRevision = editRevision
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                settingsRepository.save(draft)
                _uiState.update {
                    it.copy(hasUnsavedChanges = editRevision != savedRevision)
                }
                eventChannel.trySend(SettingsEvent.Saved)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                eventChannel.trySend(SettingsEvent.SaveFailed)
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    fun resetSettings() {
        if (_uiState.value.isSaving) return
        editRevision++
        _uiState.update { current ->
            current.copy(
                systemPromptOverride = null,
                temperature = AppSettings.DEFAULT_TEMPERATURE,
                topP = AppSettings.DEFAULT_TOP_P,
                maxTokens = AppSettings.DEFAULT_MAX_TOKENS,
                contextLength = AppSettings.DEFAULT_CONTEXT_LENGTH,
                autoLoad = AppSettings.DEFAULT_AUTO_LOAD,
                hasUnsavedChanges = true,
            )
        }
    }

    suspend fun refreshResources() {
        val resources = withContext(Dispatchers.IO) { resourceReader.read() }
        _uiState.update {
            it.copy(resources = resources, resourcesMeasured = true)
        }
    }

    private inline fun mutate(change: SettingsUiState.() -> SettingsUiState) {
        editRevision++
        _uiState.update { it.change().copy(hasUnsavedChanges = true) }
    }

    private fun SettingsUiState.toAppSettings() = AppSettings(
        systemPromptOverride = systemPromptOverride,
        temperature = temperature,
        topP = topP,
        maxTokens = maxTokens,
        contextLength = contextLength,
        autoLoad = autoLoad,
    )

    private fun SettingsUiState.applySaved(saved: AppSettings) = copy(
        systemPromptOverride = saved.systemPromptOverride,
        temperature = saved.temperature,
        topP = saved.topP,
        maxTokens = saved.maxTokens,
        contextLength = saved.contextLength,
        autoLoad = saved.autoLoad,
        hasUnsavedChanges = false,
        settingsLoaded = true,
    )
}
