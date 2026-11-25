package com.mkasberg.nightstand.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.mkasberg.nightstand.model.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

/** Persists [Settings]. */
class SettingsRepository(dataStore: DataStore<Preferences>, json: Json = NightstandJson) {
    private val store = JsonStore(dataStore, "settings_json", Settings.serializer(), Settings(), json)

    val settings: Flow<Settings> = store.flow

    suspend fun get(): Settings = store.get()

    /** Atomically transforms the settings; returns the new value. */
    suspend fun update(transform: (Settings) -> Settings): Settings = store.update(transform)
}
