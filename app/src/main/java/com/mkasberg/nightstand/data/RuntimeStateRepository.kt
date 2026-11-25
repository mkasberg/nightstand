package com.mkasberg.nightstand.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.mkasberg.nightstand.model.RuntimeState
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

/** Persists [RuntimeState] (skips, snoozes, night/day override). */
class RuntimeStateRepository(dataStore: DataStore<Preferences>, json: Json = NightstandJson) {
    private val store = JsonStore(dataStore, "runtime_json", RuntimeState.serializer(), RuntimeState(), json)

    val state: Flow<RuntimeState> = store.flow

    suspend fun get(): RuntimeState = store.get()

    /** Atomically transforms the state; returns the new value. */
    suspend fun update(transform: (RuntimeState) -> RuntimeState): RuntimeState = store.update(transform)
}
