package com.mkasberg.nightstand.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.NightOverride
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class RepositoriesTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var scope: CoroutineScope
    private lateinit var file: File
    private lateinit var store: DataStore<Preferences>

    private fun newStore() = PreferenceDataStoreFactory.create(scope = scope) { file }

    @Before fun setUp() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        file = File(tmp.root, "test.preferences_pb")
        store = newStore()
    }

    @After fun tearDown() { scope.cancel() }

    @Test fun emptyAlarmsInitially() = runBlocking<Unit> {
        assertThat(AlarmRepository(store).alarms.first()).isEmpty()
    }

    @Test fun firstInstallAlarmsShownWhenNothingSaved() = runBlocking<Unit> {
        val seed = Alarm(id = "seed", hour = 8)
        assertThat(AlarmRepository(store, firstInstallAlarms = listOf(seed)).getAll()).containsExactly(seed)
    }

    @Test fun firstInstallAlarmsAreEditableAndDeletionSticks() = runBlocking<Unit> {
        val seed = Alarm(id = "seed", hour = 8)
        val repo = AlarmRepository(store, firstInstallAlarms = listOf(seed))
        repo.updateAlarm("seed") { it.copy(hour = 6) }
        assertThat(repo.getAll().map { it.hour }).containsExactly(6)
        repo.delete("seed")
        assertThat(repo.getAll()).isEmpty()
        assertThat(AlarmRepository(store, firstInstallAlarms = listOf(seed)).getAll()).isEmpty()
    }

    @Test fun firstInstallAlarmsNotAddedToExistingAlarms() = runBlocking<Unit> {
        AlarmRepository(store).add(Alarm(id = "mine"))
        val seed = Alarm(id = "seed")
        assertThat(AlarmRepository(store, firstInstallAlarms = listOf(seed)).getAll().map { it.id }).containsExactly("mine")
    }

    @Test fun corruptAlarmsDoNotBringBackFirstInstallAlarms() = runBlocking<Unit> {
        store.edit { it[stringPreferencesKey("alarms_json")] = "garbage" }
        assertThat(AlarmRepository(store, firstInstallAlarms = listOf(Alarm(id = "seed"))).getAll()).isEmpty()
    }

    @Test fun firstInstallSunriseIsSilentDailyAtEight() {
        val a = Alarm.FIRST_INSTALL_SUNRISE
        assertThat(a.time).isEqualTo(java.time.LocalTime.of(8, 0))
        assertThat(a.enabled).isTrue()
        assertThat(a.wake).isInstanceOf(com.mkasberg.nightstand.model.WakeMethod.Sunrise::class.java)
        assertThat(a.schedule).isEqualTo(com.mkasberg.nightstand.model.AlarmSchedule.Repeating())
    }

    @Test fun addUpdateToggleDeleteAlarm() = runBlocking<Unit> {
        val repo = AlarmRepository(store)
        val a = Alarm(id = "a", hour = 6, label = "x")
        val b = Alarm(id = "b", hour = 8)
        repo.add(a); repo.add(b)
        assertThat(repo.getAll()).containsExactly(a, b).inOrder()
        repo.update(a.copy(label = "y"))
        assertThat(repo.getAll().first().label).isEqualTo("y")
        repo.setEnabled("b", false)
        assertThat(repo.getAll()[1].enabled).isFalse()
        repo.updateAlarm("a") { it.copy(minute = 5) }
        assertThat(repo.getAll()[0].minute).isEqualTo(5)
        repo.delete("a")
        assertThat(repo.getAll().map { it.id }).containsExactly("b")
    }

    @Test fun addWithExistingIdReplaces() = runBlocking<Unit> {
        val repo = AlarmRepository(store)
        repo.add(Alarm(id = "a", hour = 1)); repo.add(Alarm(id = "a", hour = 2))
        assertThat(repo.getAll().map { it.hour }).containsExactly(2)
    }

    @Test fun updateOfMissingAlarmIsNoOp() = runBlocking<Unit> {
        val repo = AlarmRepository(store)
        repo.update(Alarm(id = "zz")); repo.setEnabled("zz", true); repo.delete("zz")
        assertThat(repo.getAll()).isEmpty()
    }

    @Test fun settingsDefaultThenUpdate() = runBlocking<Unit> {
        val repo = SettingsRepository(store)
        assertThat(repo.settings.first()).isEqualTo(Settings())
        val updated = repo.update { it.copy(use24Hour = true, snoozeMinutes = 5) }
        assertThat(updated.snoozeMinutes).isEqualTo(5)
        assertThat(repo.settings.first().use24Hour).isTrue()
        repo.update { it.copy(snoozeMinutes = it.snoozeMinutes + 1) }
        assertThat(repo.get().snoozeMinutes).isEqualTo(6)
    }

    @Test fun runtimeStatePersists() = runBlocking<Unit> {
        val repo = RuntimeStateRepository(store)
        assertThat(repo.get()).isEqualTo(RuntimeState())
        val now = Instant.parse("2026-11-24T10:00:00Z")
        repo.update { it.copy(snoozedUntil = mapOf("a" to now), nightOverride = NightOverride.forceDay(now)) }
        assertThat(repo.state.first().snoozedUntil["a"]).isEqualTo(now)
        assertThat(repo.get().nightOverride).isEqualTo(NightOverride.forceDay(now))
    }

    @Test fun dataSurvivesNewDataStoreOverSameFile() = runBlocking<Unit> {
        AlarmRepository(store).add(Alarm(id = "p"))
        // Wait for the old store to release the file: opening it twice at once throws.
        scope.coroutineContext.job.cancelAndJoin()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        assertThat(AlarmRepository(newStore()).getAll().map { it.id }).containsExactly("p")
    }

    @Test fun corruptJsonFallsBackToDefaults() = runBlocking<Unit> {
        store.edit { it[stringPreferencesKey("settings_json")] = "{not json" }
        assertThat(SettingsRepository(store).get()).isEqualTo(Settings())
        store.edit { it[stringPreferencesKey("alarms_json")] = "garbage" }
        assertThat(AlarmRepository(store).getAll()).isEmpty()
    }

    @Test fun repositoriesDoNotClobberEachOther() = runBlocking<Unit> {
        AlarmRepository(store).add(Alarm(id = "a"))
        SettingsRepository(store).update { it.copy(use24Hour = true) }
        RuntimeStateRepository(store).update { it.copy(snoozedUntil = mapOf("a" to Instant.EPOCH)) }
        assertThat(AlarmRepository(store).getAll()).hasSize(1)
        assertThat(SettingsRepository(store).get().use24Hour).isTrue()
    }
}
