package com.onyxmind.app

import com.onyxmind.app.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppSettingsTest {
    @Test
    fun approvedDefaultsMatchTheGenerationContract() {
        val settings = AppSettings()

        assertEquals(null, settings.systemPromptOverride)
        assertEquals(0.7f, settings.temperature)
        assertEquals(0.9f, settings.topP)
        assertEquals(1024, settings.maxTokens)
        assertEquals(4096, settings.contextLength)
        assertEquals(true, settings.autoLoad)
    }

    @Test
    fun invalidValuesAndUnsupportedTokenOptionsAreRejected() {
        val invalidSettings = listOf<() -> AppSettings>(
            { AppSettings(temperature = Float.NaN) },
            { AppSettings(temperature = 1.51f) },
            { AppSettings(topP = 0f) },
            { AppSettings(topP = 1.01f) },
            { AppSettings(maxTokens = 1000) },
            { AppSettings(contextLength = 3000) },
        )

        invalidSettings.forEach { factory ->
            assertThrows(IllegalArgumentException::class.java) { factory() }
        }
    }
}
