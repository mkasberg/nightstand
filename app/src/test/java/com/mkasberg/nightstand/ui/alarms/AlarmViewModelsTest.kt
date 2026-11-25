package com.mkasberg.nightstand.ui.alarms

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.AlarmSound
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.WakeMethod
import com.mkasberg.nightstand.testing.ViewModelTestEnv
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Rule
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class AlarmViewModelsTest {
    @get:Rule val env = ViewModelTestEnv()

    private val today = LocalDate.of(2026, 11, 24)
    private fun editorState(alarm: Alarm, use24: Boolean = false) =
        AlarmEditorUiState.from(alarm, isNew = false, use24Hour = use24, today = today, fadeInSeconds = 60, snoozeMinutes = 9)

    @Test fun hourSteppingWrapsWithinTwelveHoursKeepingAmPm() {
        assertThat(editorState(Alarm(hour = 11)).stepHour(1).hour).isEqualTo(0)
        assertThat(editorState(Alarm(hour = 0)).stepHour(-1).hour).isEqualTo(11)
        assertThat(editorState(Alarm(hour = 23)).stepHour(1).hour).isEqualTo(12)
        assertThat(editorState(Alarm(hour = 12)).stepHour(-1).hour).isEqualTo(23)
        assertThat(editorState(Alarm(hour = 6)).stepHour(1).hour).isEqualTo(7)
    }

    @Test fun twentyFourHourSteppingWraps() {
        assertThat(editorState(Alarm(hour = 23), use24 = true).stepHour(1).hour).isEqualTo(0)
        assertThat(editorState(Alarm(hour = 0), use24 = true).stepHour(-1).hour).isEqualTo(23)
    }

    @Test fun minuteSteppingWrapsWithoutTouchingTheHour() {
        val s = editorState(Alarm(hour = 7, minute = 59)).stepMinute(1)
        assertThat(s.minute).isEqualTo(0)
        assertThat(s.hour).isEqualTo(7)
        assertThat(editorState(Alarm(hour = 7, minute = 0)).stepMinute(-1).minute).isEqualTo(59)
    }

    @Test fun amPmToggleMovesTwelveHours() {
        val s = editorState(Alarm(hour = 6))
        assertThat(s.withPm(true).hour).isEqualTo(18)
        assertThat(s.withPm(true).withPm(false).hour).isEqualTo(6)
        assertThat(editorState(Alarm(hour = 12)).withPm(false).hour).isEqualTo(0)
    }

    @Test fun toAlarmBuildsRepeatSoundAndOneTimeSunrise() {
        val repeat = editorState(Alarm(id = "x", hour = 6, minute = 30, label = "Work")).copy(label = "  Work days ")
            .toggleDay(DayOfWeek.SATURDAY).toAlarm()
        assertThat(repeat.label).isEqualTo("Work days")
        assertThat((repeat.schedule as AlarmSchedule.Repeating).days).doesNotContain(DayOfWeek.SATURDAY)
        assertThat(repeat.wake).isInstanceOf(WakeMethod.Sound::class.java)

        val once = editorState(Alarm(id = "x")).copy(repeat = false, date = today.plusDays(3), sunrise = true, rampMinutes = 12).toAlarm()
        assertThat(once.schedule).isEqualTo(AlarmSchedule.OneTime(today.plusDays(3)))
        assertThat(once.wake).isEqualTo(WakeMethod.Sunrise(12))
    }

    @Test fun listRowsDescribeScheduleAndWake() {
        val rows = alarmRows(
            listOf(
                Alarm("a", 6, 30, "W", true, AlarmSchedule.OneTime(LocalDate.of(2026, 11, 27)), WakeMethod.Sunrise(12)),
                Alarm("b", 18, 5, "", false, AlarmSchedule.Repeating(setOf(DayOfWeek.MONDAY)), WakeMethod.Sound(AlarmSound.Bundled("classic-beep"))),
            ),
            use24Hour = false,
        )
        assertThat(rows[0].onceDate).isEqualTo("Friday, November 27")
        assertThat(rows[0].days).isNull()
        assertThat(rows[0].wakeSummary).isEqualTo("Sunrise · 12 min")
        assertThat(rows[1].time.amPm).isEqualTo("PM")
        assertThat(rows[1].wakeSummary).isEqualTo("Classic Beep")
        assertThat(rows[1].enabled).isFalse()
    }

    private fun alarmsVm() = env.track(AlarmsViewModel(env.alarms, env.settings, env.runtime, env.scheduler))

    @Test fun switchingOffClearsSkipAndSnoozeAndReschedules() = env.test {
        env.alarms.add(Alarm(id = "a"))
        env.runtime.update {
            RuntimeState(
                skippedOccurrences = mapOf("a" to Instant.parse("2026-11-24T07:00:00Z")),
                snoozedUntil = mapOf("a" to Instant.parse("2026-11-24T07:09:00Z")),
            )
        }
        val vm = alarmsVm()
        runCurrent()
        assertThat(vm.uiState.value.rows).hasSize(1)
        vm.setEnabled("a", false)
        runCurrent()
        assertThat(env.alarms.getAll().single().enabled).isFalse()
        assertThat(env.runtime.get().skippedOccurrences).isEmpty()
        assertThat(env.runtime.get().snoozedUntil).isEmpty()
        assertThat(env.scheduler.calls).isEqualTo(1)
        assertThat(vm.uiState.value.rows.single().enabled).isFalse()
    }

    @Test fun switchingOnKeepsRuntimeState() = env.test {
        env.alarms.add(Alarm(id = "a", enabled = false))
        env.runtime.update { it.copy(skippedOccurrences = mapOf("a" to Instant.parse("2026-11-24T07:00:00Z"))) }
        val vm = alarmsVm()
        vm.setEnabled("a", true)
        runCurrent()
        assertThat(env.alarms.getAll().single().enabled).isTrue()
        assertThat(env.runtime.get().skippedOccurrences).hasSize(1)
    }

    private fun editorVm(id: String?) =
        env.track(AlarmEditorViewModel(id, env.alarms, env.settings, env.runtime, env.scheduler, env.clock("2026-11-24T12:00:00Z")))

    @Test fun newAlarmSavesWithDefaultsAndReschedules() = env.test {
        val vm = editorVm(null)
        runCurrent()
        assertThat(vm.state.value!!.isNew).isTrue()
        assertThat(vm.state.value!!.today).isEqualTo(today)
        vm.onChange(vm.state.value!!.copy(label = "Gym", hour = 5, minute = 45))
        var done = false
        vm.save { done = true }
        runCurrent()
        assertThat(done).isTrue()
        val saved = env.alarms.getAll().single()
        assertThat(saved.label).isEqualTo("Gym")
        assertThat(saved.hour).isEqualTo(5)
        assertThat(env.scheduler.calls).isEqualTo(1)
    }

    @Test fun editingForgetsOldSkipAndDeleteRemoves() = env.test {
        env.alarms.add(Alarm(id = "a", hour = 6))
        env.runtime.update { it.copy(skippedOccurrences = mapOf("a" to Instant.parse("2026-11-25T06:00:00Z"))) }
        val vm = editorVm("a")
        runCurrent()
        assertThat(vm.state.value!!.isNew).isFalse()
        vm.onChange(vm.state.value!!.stepHour(1))
        vm.save {}
        runCurrent()
        assertThat(env.alarms.getAll().single().hour).isEqualTo(7)
        assertThat(env.runtime.get().skippedOccurrences).isEmpty()
        vm.delete {}
        runCurrent()
        assertThat(env.alarms.getAll()).isEmpty()
        assertThat(env.scheduler.calls).isEqualTo(2)
    }

    @Test fun deviceFilePickedSetsTheSound() = env.test {
        val vm = editorVm(null)
        runCurrent()
        vm.onDeviceFilePicked("content://media/1")
        assertThat(vm.state.value!!.sound).isEqualTo(AlarmSound.DeviceFile("content://media/1"))
    }
}
