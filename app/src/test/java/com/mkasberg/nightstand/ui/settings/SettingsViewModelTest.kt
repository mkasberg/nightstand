package com.mkasberg.nightstand.ui.settings

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.BackgroundSource
import com.mkasberg.nightstand.model.TemperatureUnit
import com.mkasberg.nightstand.testing.ViewModelTestEnv
import com.mkasberg.nightstand.testing.testHttpClient
import com.mkasberg.nightstand.weather.GeocodingClient
import com.mkasberg.nightstand.weather.Place
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule val env = ViewModelTestEnv()

    private val previewing = MutableStateFlow<String?>(null)

    private fun vm() = env.track(
        SettingsViewModel(
            env.settings, GeocodingClient(testHttpClient()), previewing,
            togglePreview = { previewing.value = if (previewing.value == it) null else it },
        ),
    )

    @Test fun updatesAreStoredAndPublished() = env.test {
        val vm = vm()
        runCurrent()
        vm.onSettings { it.copy(temperatureUnit = TemperatureUnit.C, snoozeMinutes = 12) }
        runCurrent()
        assertThat(env.settings.get().snoozeMinutes).isEqualTo(12)
        assertThat(vm.uiState.value.settings.temperatureUnit).isEqualTo(TemperatureUnit.C)
    }

    @Test fun selectingAndClearingAPlace() = env.test {
        val vm = vm()
        vm.onSelectPlace(Place("Denver", "Colorado", 39.74, -104.98))
        runCurrent()
        assertThat(env.settings.get().weatherLocation!!.displayName).isEqualTo("Denver, Colorado")
        vm.onClearLocation()
        runCurrent()
        assertThat(env.settings.get().weatherLocation).isNull()
    }

    @Test fun aSettingChangeKeepsALocationTheUiHasNotSeenYet() = env.test {
        val vm = vm()
        vm.onSelectPlace(Place("Denver", "Colorado", 39.74, -104.98))
        // Same tick: the UI still renders the old snapshot without the location.
        vm.onSettings { it.copy(snoozeMinutes = 12) }
        runCurrent()
        assertThat(env.settings.get().weatherLocation!!.displayName).isEqualTo("Denver, Colorado")
        assertThat(env.settings.get().snoozeMinutes).isEqualTo(12)
    }

    @Test fun folderPickedStoresTheTree() = env.test {
        val vm = vm()
        vm.onFolderPicked("content://tree/x")
        runCurrent()
        assertThat(env.settings.get().background).isEqualTo(BackgroundSource.DeviceFolder("content://tree/x"))
    }

    @Test fun previewTogglesPerSound() = env.test {
        val vm = vm()
        vm.onPreviewSound("marimba")
        runCurrent()
        assertThat(vm.uiState.value.previewingSoundId).isEqualTo("marimba")
        vm.onPreviewSound("marimba")
        runCurrent()
        assertThat(vm.uiState.value.previewingSoundId).isNull()
    }

    @Test fun blankQueryStaysIdle() = env.test {
        val vm = vm()
        vm.onQuery("   ")
        advanceTimeByAndRun()
        assertThat(vm.uiState.value.search.status).isEqualTo(SearchStatus.IDLE)
    }

    private fun kotlinx.coroutines.test.TestScope.advanceTimeByAndRun() {
        testScheduler.advanceTimeBy(1_000)
        testScheduler.runCurrent()
    }
}
