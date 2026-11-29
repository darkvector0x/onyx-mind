package com.onyxmind.app

import com.onyxmind.app.domain.resources.DeviceResourceReader
import com.onyxmind.app.domain.resources.DeviceResources
import com.onyxmind.app.domain.settings.AppSettings
import com.onyxmind.app.ui.settings.SettingsEvent
import com.onyxmind.app.ui.settings.SettingsViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun changesAreValidatedAndPersistedLocally() = runTest {
        val repository = InMemorySettingsRepository()
        val viewModel = SettingsViewModel(FakeDeviceResourceReader(), repository)
        advanceUntilIdle()

        viewModel.updateSystemPrompt("Custom system prompt")
        viewModel.updateTemperature(0.73f)
        viewModel.updateTopP(0.82f)
        viewModel.updateMaxTokens(2048)
        viewModel.updateContextLength(8192)
        viewModel.updateAutoLoad(false)

        assertEquals(0.75f, viewModel.uiState.value.temperature)
        assertEquals(0.8f, viewModel.uiState.value.topP)
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        val savedEvent = async { viewModel.events.first() }
        viewModel.saveSettings()
        advanceUntilIdle()

        assertEquals(SettingsEvent.Saved, savedEvent.await())
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
        assertEquals(
            AppSettings(
                systemPromptOverride = "Custom system prompt",
                temperature = 0.75f,
                topP = 0.8f,
                maxTokens = 2048,
                contextLength = 8192,
                autoLoad = false,
            ),
            repository.savedSettings.single(),
        )
    }

    @Test
    fun savedValuesAreRestoredByANewViewModel() = runTest {
        val repository = InMemorySettingsRepository()
        val first = SettingsViewModel(FakeDeviceResourceReader(), repository)
        advanceUntilIdle()
        first.updateSystemPrompt("Persistent prompt")
        first.updateTemperature(1.25f)
        first.updateTopP(0.65f)
        first.updateMaxTokens(512)
        first.updateContextLength(2048)
        first.updateAutoLoad(false)
        first.saveSettings()
        advanceUntilIdle()

        val restored = SettingsViewModel(FakeDeviceResourceReader(), repository)
        advanceUntilIdle()

        assertTrue(restored.uiState.value.settingsLoaded)
        assertEquals("Persistent prompt", restored.uiState.value.systemPromptOverride)
        assertEquals(1.25f, restored.uiState.value.temperature)
        assertEquals(0.65f, restored.uiState.value.topP)
        assertEquals(512, restored.uiState.value.maxTokens)
        assertEquals(2048, restored.uiState.value.contextLength)
        assertFalse(restored.uiState.value.autoLoad)
        assertFalse(restored.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun resetRestoresApprovedDefaultsAndKeepsMeasurements() = runTest {
        val resources = deviceResources()
        val viewModel = SettingsViewModel(
            FakeDeviceResourceReader(resources),
            InMemorySettingsRepository(),
        )
        advanceUntilIdle()
        viewModel.refreshResources()
        viewModel.updateSystemPrompt("Changed")
        viewModel.updateTemperature(1.5f)
        viewModel.updateAutoLoad(false)

        viewModel.resetSettings()

        assertNull(viewModel.uiState.value.systemPromptOverride)
        assertEquals(0.7f, viewModel.uiState.value.temperature)
        assertEquals(0.9f, viewModel.uiState.value.topP)
        assertEquals(1024, viewModel.uiState.value.maxTokens)
        assertEquals(4096, viewModel.uiState.value.contextLength)
        assertTrue(viewModel.uiState.value.autoLoad)
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        assertEquals(resources, viewModel.uiState.value.resources)
        assertTrue(viewModel.uiState.value.resourcesMeasured)
    }

    @Test
    fun saveFailureKeepsTheDraftAndReportsFailure() = runTest {
        val repository = InMemorySettingsRepository().apply { failOnSave = true }
        val viewModel = SettingsViewModel(FakeDeviceResourceReader(), repository)
        advanceUntilIdle()
        viewModel.updateTemperature(1.1f)
        val failedEvent = async { viewModel.events.first() }

        viewModel.saveSettings()
        advanceUntilIdle()

        assertEquals(SettingsEvent.SaveFailed, failedEvent.await())
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        assertFalse(viewModel.uiState.value.isSaving)
        assertEquals(1.1f, viewModel.uiState.value.temperature)
        assertTrue(repository.savedSettings.isEmpty())
    }

    @Test
    fun unsupportedTokenOptionsAreIgnored() = runTest {
        val viewModel = SettingsViewModel(FakeDeviceResourceReader(), InMemorySettingsRepository())
        advanceUntilIdle()

        viewModel.updateMaxTokens(1000)
        viewModel.updateContextLength(3000)

        assertEquals(1024, viewModel.uiState.value.maxTokens)
        assertEquals(4096, viewModel.uiState.value.contextLength)
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun unavailableMeasurementIsDistinguishedFromAnInitialValue() = runTest {
        val viewModel = SettingsViewModel(
            FakeDeviceResourceReader(null),
            InMemorySettingsRepository(),
        )
        assertFalse(viewModel.uiState.value.resourcesMeasured)

        viewModel.refreshResources()

        assertTrue(viewModel.uiState.value.resourcesMeasured)
        assertNull(viewModel.uiState.value.resources)
    }

    private class FakeDeviceResourceReader(
        private val resources: DeviceResources? = null,
    ) : DeviceResourceReader {
        override fun read(): DeviceResources? = resources
    }

    private fun deviceResources() = DeviceResources(
        availableRamBytes = 3_000_000_000L,
        totalRamBytes = 8_000_000_000L,
        lowMemoryThresholdBytes = 500_000_000L,
        systemLowMemory = false,
        availableStorageBytes = 40_000_000_000L,
        totalStorageBytes = 128_000_000_000L,
        appHeapUsedBytes = 20_000_000L,
        appNativeHeapUsedBytes = 10_000_000L,
    )
}
