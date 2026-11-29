package com.onyxmind.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.modelSelectionDataStore by preferencesDataStore(name = "model_selection")

class ModelSelectionStore(private val context: Context) {
    private val activeModelIdKey = stringPreferencesKey("active_model_id")

    val activeModelId: Flow<String?> = context.modelSelectionDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences -> preferences[activeModelIdKey] }

    suspend fun setActiveModelId(modelId: String) {
        context.modelSelectionDataStore.edit { preferences ->
            preferences[activeModelIdKey] = modelId
        }
    }

    suspend fun clearActiveModelId() {
        context.modelSelectionDataStore.edit { preferences ->
            preferences.remove(activeModelIdKey)
        }
    }
}
