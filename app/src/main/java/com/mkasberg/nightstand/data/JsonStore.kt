package com.mkasberg.nightstand.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** JSON configuration shared by all persisted data. Unknown keys are ignored so downgrades don't crash. */
val NightstandJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * One value stored as a JSON string under [keyName] in a preferences [DataStore]. Corrupt or missing
 * data decodes to [default].
 */
internal class JsonStore<T>(
    private val dataStore: DataStore<Preferences>,
    keyName: String,
    private val serializer: KSerializer<T>,
    private val default: T,
    private val json: Json,
) {
    private val key = stringPreferencesKey(keyName)

    val flow: Flow<T> = dataStore.data.map { decode(it[key]) }.distinctUntilChanged()

    suspend fun get(): T = flow.first()

    /** Atomically reads, transforms and writes the value; returns the new value. */
    suspend fun update(transform: (T) -> T): T {
        var result = default
        dataStore.edit { prefs ->
            result = transform(decode(prefs[key]))
            prefs[key] = json.encodeToString(serializer, result)
        }
        return result
    }

    private fun decode(text: String?): T =
        if (text == null) default else runCatching { json.decodeFromString(serializer, text) }.getOrDefault(default)
}
