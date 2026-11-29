package com.onyxmind.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.onyxmind.app.domain.settings.AppSettings
import com.onyxmind.app.domain.settings.SettingsRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "app_settings")

class DataStoreSettingsRepository(private val context: Context) : SettingsRepository {
    override val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map(Preferences::toAppSettings)

    override suspend fun save(settings: AppSettings) {
        context.settingsDataStore.edit { preferences ->
            val prompt = settings.systemPromptOverride
            if (prompt == null) {
                preferences.remove(SettingsKeys.SYSTEM_PROMPT)
            } else {
                preferences[SettingsKeys.SYSTEM_PROMPT] = prompt
            }
            preferences[SettingsKeys.TEMPERATURE] = settings.temperature
            preferences[SettingsKeys.TOP_P] = settings.topP
            preferences[SettingsKeys.MAX_TOKENS] = settings.maxTokens
            preferences[SettingsKeys.CONTEXT_LENGTH] = settings.contextLength
            preferences[SettingsKeys.AUTO_LOAD] = settings.autoLoad
        }
    }
}

private object SettingsKeys {
    val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
    val TEMPERATURE = floatPreferencesKey("temperature")
    val TOP_P = floatPreferencesKey("top_p")
    val MAX_TOKENS = intPreferencesKey("max_tokens")
    val CONTEXT_LENGTH = intPreferencesKey("context_length")
    val AUTO_LOAD = booleanPreferencesKey("auto_load")
}

private fun Preferences.toAppSettings(): AppSettings = AppSettings(
    systemPromptOverride = this[SettingsKeys.SYSTEM_PROMPT],
    temperature = this[SettingsKeys.TEMPERATURE].validOrDefault(
        default = AppSettings.DEFAULT_TEMPERATURE,
        valid = { it.isFinite() && it in AppSettings.MIN_TEMPERATURE..AppSettings.MAX_TEMPERATURE },
    ),
    topP = this[SettingsKeys.TOP_P].validOrDefault(
        default = AppSettings.DEFAULT_TOP_P,
        valid = { it.isFinite() && it in AppSettings.MIN_TOP_P..AppSettings.MAX_TOP_P },
    ),
    maxTokens = this[SettingsKeys.MAX_TOKENS]
        ?.takeIf { it in AppSettings.MAX_TOKEN_OPTIONS } ?: AppSettings.DEFAULT_MAX_TOKENS,
    contextLength = this[SettingsKeys.CONTEXT_LENGTH]
        ?.takeIf { it in AppSettings.CONTEXT_LENGTH_OPTIONS } ?: AppSettings.DEFAULT_CONTEXT_LENGTH,
    autoLoad = this[SettingsKeys.AUTO_LOAD] ?: AppSettings.DEFAULT_AUTO_LOAD,
)

private fun Float?.validOrDefault(default: Float, valid: (Float) -> Boolean): Float =
    this?.takeIf(valid) ?: default
