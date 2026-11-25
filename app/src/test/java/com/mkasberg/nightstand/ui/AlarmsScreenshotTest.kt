package com.mkasberg.nightstand.ui

import androidx.compose.runtime.Composable
import com.mkasberg.nightstand.model.AlarmSound
import com.mkasberg.nightstand.model.MenuAccent
import com.mkasberg.nightstand.testing.Fixtures
import com.mkasberg.nightstand.testing.echoShow5Paparazzi
import com.mkasberg.nightstand.ui.alarms.AlarmEditorScreen
import com.mkasberg.nightstand.ui.alarms.AlarmEditorUiState
import com.mkasberg.nightstand.ui.alarms.AlarmsScreen
import com.mkasberg.nightstand.ui.alarms.AlarmsUiState
import com.mkasberg.nightstand.ui.alarms.alarmRows
import com.mkasberg.nightstand.ui.settings.SettingsNav
import com.mkasberg.nightstand.ui.theme.NightstandTheme
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class AlarmsScreenshotTest {
    @get:Rule
    val paparazzi = echoShow5Paparazzi()

    private fun list(accent: MenuAccent, use24: Boolean = false, rows: AlarmsUiState = AlarmsUiState(alarmRows(Fixtures.alarms, use24))) =
        paparazzi.snapshot {
            NightstandTheme(accent) { AlarmsScreen(rows, SettingsNav(), {}, {}, { _, _ -> }, {}) }
        }

    @Test
    fun alarmsAmber() = list(MenuAccent.AMBER)

    @Test
    fun alarmsBlue() = list(MenuAccent.BLUE)

    @Test
    fun alarmsPurple() = list(MenuAccent.PURPLE)

    @Test
    fun alarms24Hour() = list(MenuAccent.AMBER, use24 = true)

    @Test
    fun alarmsEmpty() = list(MenuAccent.AMBER, rows = AlarmsUiState(emptyList()))

    private fun editor(state: AlarmEditorUiState, accent: MenuAccent = MenuAccent.AMBER) = paparazzi.snapshot {
        NightstandTheme(accent) { EditorHost(state) }
    }

    @Composable
    private fun EditorHost(state: AlarmEditorUiState) {
        AlarmEditorScreen(state, {}, SettingsNav(), {}, {}, {}, {})
    }

    private fun state(index: Int, isNew: Boolean = false, use24: Boolean = false) =
        AlarmEditorUiState.from(Fixtures.alarms[index], isNew, use24, Fixtures.today, fadeInSeconds = 60, snoozeMinutes = 9)

    @Test
    fun editorRepeatSound() = editor(state(0))

    @Test
    fun editorOneTimeSunrise() = editor(state(1).copy(repeat = false, date = LocalDate.of(2026, 11, 25), sunrise = true, rampMinutes = 12))

    @Test
    fun editorNewBlue() = editor(state(0, isNew = true).copy(label = ""), MenuAccent.BLUE)

    @Test
    fun editor24Hour() = editor(state(0, use24 = true).copy(hour = 18, minute = 5, repeat = false))

    @Test
    fun editorSoundPicker() = editor(state(0).copy(soundPickerOpen = true))

    @Test
    fun editorDatePicker() = editor(state(2).copy(datePickerOpen = true), MenuAccent.PURPLE)

    @Test
    fun editorDeviceFileSound() = editor(state(0).copy(sound = AlarmSound.DeviceFile("content://x/y")))
}
