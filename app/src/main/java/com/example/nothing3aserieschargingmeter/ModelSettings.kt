package com.example.nothing3aserieschargingmeter

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nothing.ketchum.Glyph
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

object ModelSettings {
    private val SELECTED_MODEL_KEY = stringPreferencesKey("selected_model")

    val models = listOf(
        "Phone (1)" to Glyph.DEVICE_20111,
        "Phone (2)" to Glyph.DEVICE_22111,
        "Phone (2a) / 2a Plus" to Glyph.DEVICE_23111,
        "Phone (3a) / 3a Pro" to Glyph.DEVICE_24111,
        "Phone (4a)" to Glyph.DEVICE_25111
    )

    fun getSelectedModel(context: Context): Flow<String> {
        return context.dataStore.data.map { preferences ->
            preferences[SELECTED_MODEL_KEY] ?: Glyph.DEVICE_23111 // Default to 2a
        }
    }

    suspend fun saveSelectedModel(context: Context, model: String) {
        context.dataStore.edit { preferences ->
            preferences[SELECTED_MODEL_KEY] = model
        }
    }
}
