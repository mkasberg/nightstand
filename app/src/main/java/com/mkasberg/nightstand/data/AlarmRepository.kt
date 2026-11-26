package com.mkasberg.nightstand.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.mkasberg.nightstand.model.Alarm
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Persists the list of alarms (insertion order preserved).
 *
 * @param firstInstallAlarms the alarms shown before any alarm has ever been saved (a fresh install). The
 *   first change saves them, after which they are ordinary alarms: edits and deletes stick.
 */
class AlarmRepository(
    dataStore: DataStore<Preferences>,
    json: Json = NightstandJson,
    firstInstallAlarms: List<Alarm> = emptyList(),
) {
    private val store =
        JsonStore(dataStore, "alarms_json", ListSerializer(Alarm.serializer()), emptyList(), json, firstInstallAlarms)

    /** All alarms; emits on every change. */
    val alarms: Flow<List<Alarm>> = store.flow

    suspend fun getAll(): List<Alarm> = store.get()

    /** Adds [alarm]; if one with the same id exists it is replaced. */
    suspend fun add(alarm: Alarm) {
        store.update { list -> if (list.any { it.id == alarm.id }) list.map { if (it.id == alarm.id) alarm else it } else list + alarm }
    }

    /** Replaces the alarm with the same id; no-op if absent. */
    suspend fun update(alarm: Alarm) {
        store.update { list -> list.map { if (it.id == alarm.id) alarm else it } }
    }

    suspend fun delete(id: String) {
        store.update { list -> list.filterNot { it.id == id } }
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        store.update { list -> list.map { if (it.id == id) it.copy(enabled = enabled) else it } }
    }

    /** Applies [transform] to one alarm; no-op if absent. */
    suspend fun updateAlarm(id: String, transform: (Alarm) -> Alarm) {
        store.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }
}
