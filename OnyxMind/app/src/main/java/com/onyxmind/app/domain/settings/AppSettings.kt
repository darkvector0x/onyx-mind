package com.onyxmind.app.domain.settings

import kotlinx.coroutines.flow.Flow

data class AppSettings(
    val systemPromptOverride: String? = null,
    val temperature: Float = DEFAULT_TEMPERATURE,
    val topP: Float = DEFAULT_TOP_P,
    val maxTokens: Int = DEFAULT_MAX_TOKENS,
    val contextLength: Int = DEFAULT_CONTEXT_LENGTH,
    val autoLoad: Boolean = DEFAULT_AUTO_LOAD,
) {
    init {
        require(temperature.isFinite() && temperature in MIN_TEMPERATURE..MAX_TEMPERATURE) {
            "Invalid temperature"
        }
        require(topP.isFinite() && topP in MIN_TOP_P..MAX_TOP_P) {
            "Invalid top-p value"
        }
        require(maxTokens in MAX_TOKEN_OPTIONS) { "Unsupported maximum token count" }
        require(contextLength in CONTEXT_LENGTH_OPTIONS) { "Unsupported context length" }
    }

    companion object {
        const val DEFAULT_TEMPERATURE = 0.7f
        const val DEFAULT_TOP_P = 0.9f
        const val DEFAULT_MAX_TOKENS = 1024
        const val DEFAULT_CONTEXT_LENGTH = 4096
        const val DEFAULT_AUTO_LOAD = true

        const val MIN_TEMPERATURE = 0f
        const val MAX_TEMPERATURE = 1.5f
        const val MIN_TOP_P = 0.1f
        const val MAX_TOP_P = 1f

        val MAX_TOKEN_OPTIONS = setOf(512, 1024, 2048, 4096)
        val CONTEXT_LENGTH_OPTIONS = setOf(2048, 4096, 8192)

        const val DEFAULT_SYSTEM_PROMPT =
            "Du bist Onyx Mind, ein hilfreicher, präziser und lokaler KI-Assistent. Antworte auf Deutsch."
    }
}

interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun save(settings: AppSettings)
}
