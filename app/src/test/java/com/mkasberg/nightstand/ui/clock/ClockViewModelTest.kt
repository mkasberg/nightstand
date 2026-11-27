package com.mkasberg.nightstand.ui.clock

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.background.BUNDLED_BACKGROUNDS
import com.mkasberg.nightstand.background.BackgroundChoice
import com.mkasberg.nightstand.background.DefaultBackgroundResolver
import com.mkasberg.nightstand.model.BackgroundRotation
import com.mkasberg.nightstand.model.BackgroundSource
import com.mkasberg.nightstand.brightness.SunriseRamp
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.NightOverrideMode
import com.mkasberg.nightstand.model.SunriseRampState
import com.mkasberg.nightstand.model.WakeMethod
import com.mkasberg.nightstand.night.NightMode
import com.mkasberg.nightstand.night.NightModePolicy
import com.mkasberg.nightstand.system.EventLog
import com.mkasberg.nightstand.testing.ViewModelTestEnv
import com.mkasberg.nightstand.testing.VirtualClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ClockViewModelTest {
    @get:Rule val env = ViewModelTestEnv()

    /** Event log lines written by the view model, without the timestamp. */
    private val logged = mutableListOf<String>()
    private val eventLog = object : EventLog {
        override fun log(category: String, message: String) { logged += "$category $message" }
    }

    private fun vm(start: String): ClockViewModel {
        val clock: Clock = env.clock(start)
        return env.track(
            ClockViewModel(
                env.settings, env.alarms, env.runtime, env.weather, NightModePolicy(), DefaultBackgroundResolver(), clock,
                env.scheduler, eventLog,
            ),
        )
    }

    private val daily730 = Alarm(id = "a", hour = 7, minute = 30, schedule = AlarmSchedule.Repeating())

    @Test fun millisUntilNextMinuteIsAlignedToTheBoundary() {
        fun at(s: String) = Clock.fixed(Instant.parse(s), ZoneOffset.UTC)
        assertThat(ClockTicker.millisUntilNextMinute(at("2026-11-24T07:00:25Z"))).isEqualTo(35_000)
        assertThat(ClockTicker.millisUntilNextMinute(at("2026-11-24T07:00:59.900Z"))).isEqualTo(100)
        assertThat(ClockTicker.millisUntilNextMinute(at("2026-11-24T07:01:00Z"))).isEqualTo(60_000)
    }

    @Test fun ticksOnTheMinuteBoundary() = env.test {
        val vm = vm("2026-11-24T12:00:25Z")
        runCurrent()
        assertThat(vm.uiState.value!!.time.time).isEqualTo("12:00")
        advanceTimeBy(34_000)
        runCurrent()
        assertThat(vm.uiState.value!!.time.time).isEqualTo("12:00")
        advanceTimeBy(1_100)
        runCurrent()
        assertThat(vm.uiState.value!!.time.time).isEqualTo("12:01")
        advanceTimeBy(60_000)
        runCurrent()
        assertThat(vm.uiState.value!!.time.time).isEqualTo("12:02")
    }

    @Test fun driftMovesOnlyOnTheMinuteTickWithTheRangeForTheMode() = env.test {
        env.alarms.add(daily730) // without an alarm, last night has not ended
        val vm = vm("2026-11-24T12:00:25Z")
        runCurrent()
        val noon = Instant.parse("2026-11-24T12:00:00Z")
        assertThat(vm.uiState.value!!.drift).isEqualTo(PixelShift.offset(noon, PixelShift.DAY))
        // A sunrise ramp updates every second; the drift still waits for the minute.
        vm.onSunriseRamp(SunriseRamp(noon, 10))
        advanceTimeBy(30_000)
        runCurrent()
        assertThat(vm.uiState.value!!.drift).isEqualTo(PixelShift.offset(noon, PixelShift.DAY))
        advanceTimeBy(5_000)
        runCurrent()
        assertThat(vm.uiState.value!!.drift).isEqualTo(PixelShift.offset(noon.plusSeconds(60), PixelShift.DAY))
        vm.onSunriseRamp(null)
        vm.toggleNightMode()
        runCurrent()
        assertThat(vm.uiState.value!!.night).isTrue()
        assertThat(vm.uiState.value!!.drift).isEqualTo(PixelShift.offset(noon.plusSeconds(60), PixelShift.NIGHT))
    }

    @Test fun showsDateAmPmAndNextAlarm() = env.test {
        env.alarms.add(daily730)
        val vm = vm("2026-11-24T12:15:00Z")
        runCurrent()
        val ui = vm.uiState.value!!
        assertThat(ui.time.time).isEqualTo("12:15")
        assertThat(ui.time.amPm).isEqualTo("PM")
        assertThat(ui.date).isEqualTo("Tuesday, November 24")
        assertThat(ui.nextAlarm).isEqualTo("Wed 7:30 AM")
        assertThat(ui.nextAlarmSunrise).isFalse()
        assertThat(ui.night).isFalse()
    }

    @Test fun nextAlarmFlagsSunrise() = env.test {
        env.alarms.add(daily730.copy(wake = WakeMethod.Sunrise(10)))
        val vm = vm("2026-11-24T12:15:00Z")
        runCurrent()
        assertThat(vm.uiState.value!!.nextAlarm).isEqualTo("Wed 7:30 AM")
        assertThat(vm.uiState.value!!.nextAlarmSunrise).isTrue()
    }

    @Test fun nextAlarmHiddenBySettingButStillInMenu() = env.test {
        env.alarms.add(daily730)
        env.settings.update { it.copy(showNextAlarm = false) }
        val vm = vm("2026-11-24T07:15:00Z")
        runCurrent()
        assertThat(vm.uiState.value!!.nextAlarm).isNull()
        vm.openMenu()
        runCurrent()
        assertThat(vm.menu.value!!.dismissNextLabel).isEqualTo("Tue 7:30 AM")
    }

    @Test fun menuClosesItselfAfterTenSeconds() = env.test {
        val vm = vm("2026-11-24T12:00:00Z")
        runCurrent()
        assertThat(vm.menu.value).isNull()
        vm.openMenu()
        runCurrent()
        assertThat(vm.menu.value!!.closesInSeconds).isEqualTo(10)
        advanceTimeBy(9_100)
        runCurrent()
        assertThat(vm.menu.value!!.closesInSeconds).isEqualTo(1)
        advanceTimeBy(1_000)
        runCurrent()
        assertThat(vm.menu.value).isNull()
    }

    @Test fun interactionRestartsTheCountdown() = env.test {
        val vm = vm("2026-11-24T12:00:00Z")
        vm.openMenu()
        advanceTimeBy(6_100)
        runCurrent()
        assertThat(vm.menu.value!!.closesInSeconds).isEqualTo(4)
        vm.onMenuInteraction()
        runCurrent()
        assertThat(vm.menu.value!!.closesInSeconds).isEqualTo(10)
        advanceTimeBy(9_100)
        runCurrent()
        assertThat(vm.menu.value).isNotNull()
        advanceTimeBy(1_000)
        runCurrent()
        assertThat(vm.menu.value).isNull()
    }

    @Test fun closeMenuStopsTheTimer() = env.test {
        val vm = vm("2026-11-24T12:00:00Z")
        vm.openMenu()
        runCurrent()
        vm.closeMenu()
        runCurrent()
        assertThat(vm.menu.value).isNull()
        vm.onMenuInteraction() // must not reopen
        advanceTimeBy(20_000)
        runCurrent()
        assertThat(vm.menu.value).isNull()
    }

    @Test fun dismissNextSkipsTheOccurrenceForcesDayAndReschedules() = env.test {
        env.alarms.add(daily730)
        val vm = vm("2026-11-24T07:00:00Z")
        runCurrent()
        vm.openMenu()
        vm.dismissNext()
        runCurrent()
        val state = env.runtime.get()
        assertThat(state.skippedOccurrences["a"]).isEqualTo(Instant.parse("2026-11-24T07:30:00Z"))
        assertThat(state.nightOverride!!.mode).isEqualTo(NightOverrideMode.FORCED_DAY)
        assertThat(env.scheduler.calls).isEqualTo(1)
        assertThat(vm.menu.value).isNull()
        assertThat(vm.uiState.value!!.nextAlarm).isEqualTo("Wed 7:30 AM")
    }

    @Test fun dismissNextWithoutAlarmChangesNothing() = env.test {
        val vm = vm("2026-11-24T07:00:00Z")
        runCurrent()
        vm.dismissNext()
        runCurrent()
        assertThat(env.runtime.get().skippedOccurrences).isEmpty()
        assertThat(env.runtime.get().nightOverride).isNull()
    }

    @Test fun nightModeFollowsTheSchedule() = env.test {
        val night = vm("2026-11-24T23:00:00Z")
        runCurrent()
        assertThat(night.uiState.value!!.night).isTrue()
    }

    @Test fun nightModeNowAndDayModeNowTogglePersistedOverrides() = env.test {
        env.alarms.add(daily730) // without an alarm, last night has not ended
        val vm = vm("2026-11-24T12:00:00Z")
        runCurrent()
        assertThat(vm.uiState.value!!.night).isFalse()
        vm.toggleNightMode()
        runCurrent()
        assertThat(env.runtime.get().nightOverride!!.mode).isEqualTo(NightOverrideMode.FORCED_NIGHT)
        assertThat(vm.uiState.value!!.night).isTrue()
        vm.toggleNightMode()
        runCurrent()
        assertThat(env.runtime.get().nightOverride!!.mode).isEqualTo(NightOverrideMode.FORCED_DAY)
        assertThat(vm.uiState.value!!.night).isFalse()
    }

    @Test fun menuIsNightVariantAtNight() = env.test {
        val vm = vm("2026-11-24T23:00:00Z")
        vm.openMenu()
        runCurrent()
        assertThat(vm.menu.value!!.night).isTrue()
    }

    @Test fun logsTheModeAtStartAndEveryChangeWithItsCause() = env.test {
        env.alarms.add(daily730)
        val vm = vm("2026-11-24T20:59:00Z")
        runCurrent()
        vm.onLux(12f)
        advanceTimeBy(60_000)
        runCurrent()
        vm.toggleNightMode() // Day mode now
        runCurrent()
        assertThat(logged).containsExactly(
            "mode start DAY (schedule: alarm or before night start) lux=-",
            "mode DAY -> NIGHT (schedule: night starts 21:00) lux=12",
            "mode NIGHT -> DAY (override: Day mode now) lux=12",
        ).inOrder()
    }

    @Test fun logsTheSunriseAsItsOwnMode() = env.test {
        val vm = vm("2026-11-24T23:00:00Z")
        runCurrent()
        vm.onSunriseRamp(SunriseRamp(Instant.parse("2026-11-24T23:00:00Z"), 10))
        runCurrent()
        assertThat(logged.last()).isEqualTo("mode NIGHT -> SUNRISE (sunrise alarm) lux=-")
    }

    @Test fun sunriseRampDarkensTheDayScreenAndFadesOut() = env.test {
        val vm = vm("2026-11-24T23:00:00Z") // would be night by schedule; the ramp forces the day screen
        runCurrent()
        vm.onSunriseRamp(SunriseRamp(Instant.parse("2026-11-24T23:00:00Z"), 10))
        runCurrent()
        assertThat(vm.uiState.value!!.night).isFalse()
        assertThat(vm.uiState.value!!.sunriseOverlayAlpha).isWithin(0.001f).of(0.9f)
        advanceTimeBy(5 * 60_000L + 500)
        runCurrent()
        assertThat(vm.uiState.value!!.sunriseOverlayAlpha).isWithin(0.01f).of(0.45f)
    }


    @Test fun nightModeDuringASunriseCancelsItUntilTheNextAlarm() = env.test {
        env.alarms.add(Alarm(id = "s", hour = 7, minute = 0, wake = WakeMethod.Sunrise(10)))
        val vm = vm("2026-11-24T06:52:00Z")
        runCurrent()
        env.runtime.update { it.copy(sunrise = SunriseRampState(Instant.parse("2026-11-24T06:50:00Z"), 10)) }
        vm.onSunriseRamp(SunriseRamp(Instant.parse("2026-11-24T06:50:00Z"), 10))
        runCurrent()
        assertThat(vm.uiState.value!!.night).isFalse()
        vm.toggleNightMode()
        runCurrent()
        val state = env.runtime.get()
        assertThat(state.sunrise).isNull()
        assertThat(state.nightOverride!!.mode).isEqualTo(NightOverrideMode.FORCED_NIGHT)
        // This sunrise has started, so the next alarm is tomorrow's sunrise (its ramp starts at 06:50).
        assertThat(state.nightOverride!!.until).isEqualTo(Instant.parse("2026-11-25T06:50:00Z"))
        assertThat(vm.uiState.value!!.night).isTrue()
        assertThat(vm.uiState.value!!.sunriseOverlayAlpha).isEqualTo(0f)
    }

    @Test fun endSunriseStopsItAndKeepsTheDayScreen() = env.test {
        env.alarms.add(Alarm(id = "s", hour = 7, minute = 0, wake = WakeMethod.Sunrise(10)))
        val vm = vm("2026-11-24T06:52:00Z")
        runCurrent()
        env.runtime.update { it.copy(sunrise = SunriseRampState(Instant.parse("2026-11-24T06:50:00Z"), 10)) }
        vm.onSunriseRamp(SunriseRamp(Instant.parse("2026-11-24T06:50:00Z"), 10))
        runCurrent()
        assertThat(vm.uiState.value!!.sunriseActive).isTrue()
        vm.endSunrise()
        runCurrent()
        assertThat(env.runtime.get().sunrise).isNull()
        assertThat(vm.uiState.value!!.sunriseActive).isFalse()
        assertThat(vm.uiState.value!!.sunriseOverlayAlpha).isEqualTo(0f)
    }

    @Test fun sunriseStaysActiveThroughTheHoldAndFade() = env.test {
        val vm = vm("2026-11-24T07:05:30Z") // alarm at 07:00, hold until 07:05, fade until 07:06
        runCurrent()
        vm.onSunriseRamp(SunriseRamp(Instant.parse("2026-11-24T06:50:00Z"), 10))
        runCurrent()
        assertThat(vm.uiState.value!!.sunriseActive).isTrue()
        assertThat(vm.uiState.value!!.sunriseOverlayAlpha).isEqualTo(0f)
        advanceTimeBy(31_000)
        runCurrent()
        assertThat(vm.uiState.value!!.sunriseActive).isFalse()
    }

    @Test fun nightModeDuringASunriseLastsUntilAnEarlierSoundAlarm() = env.test {
        env.alarms.add(daily730)
        env.alarms.add(Alarm(id = "s", hour = 7, minute = 0, wake = WakeMethod.Sunrise(10)))
        val vm = vm("2026-11-24T06:52:00Z")
        runCurrent()
        vm.onSunriseRamp(SunriseRamp(Instant.parse("2026-11-24T06:50:00Z"), 10))
        runCurrent()
        vm.toggleNightMode()
        runCurrent()
        assertThat(env.runtime.get().nightOverride!!.until).isEqualTo(Instant.parse("2026-11-24T07:30:00Z"))
    }

    @Test fun swipeSavesTheNextSingleBundledPicture() = env.test {
        env.settings.update { it.copy(background = BackgroundSource.Bundled("maldives-beach"), rotation = BackgroundRotation.NEVER) }
        val vm = vm("2026-11-24T12:00:00Z")
        runCurrent()
        vm.cycleBackground(1)
        runCurrent()
        assertThat(env.settings.get().background).isEqualTo(BackgroundSource.Bundled("milky-way-reflection-lake"))
        assertThat(vm.background.value).isEqualTo(BackgroundChoice.Bundled("milky-way-reflection-lake"))
        vm.cycleBackground(-2)
        runCurrent()
        assertThat(vm.background.value).isEqualTo(BackgroundChoice.Bundled("magic-island-waves"))
    }

    @Test fun swipeWithDailyRotationShiftsUntilTheNextDay() = env.test {
        env.settings.update { it.copy(rotation = BackgroundRotation.DAILY) }
        val vm = vm("2026-11-24T23:58:00Z")
        runCurrent()
        val today = (vm.background.value as BackgroundChoice.Bundled).name
        vm.cycleBackground(1)
        vm.cycleBackground(1)
        runCurrent()
        val i = BUNDLED_BACKGROUNDS.indexOf(today)
        assertThat(vm.background.value).isEqualTo(BackgroundChoice.Bundled(BUNDLED_BACKGROUNDS[(i + 2) % BUNDLED_BACKGROUNDS.size]))
        assertThat(env.settings.get().rotation).isEqualTo(BackgroundRotation.DAILY)
        // Midnight: the daily pick advances and the swipes are dropped.
        advanceTimeBy(3 * 60_000)
        runCurrent()
        assertThat(vm.background.value).isEqualTo(BackgroundChoice.Bundled(BUNDLED_BACKGROUNDS[(i + 1) % BUNDLED_BACKGROUNDS.size]))
    }

    @Test fun hourlyRotationAdvancesOnTheHourAndDropsSwipes() = env.test {
        env.settings.update { it.copy(rotation = BackgroundRotation.HOURLY) }
        val vm = vm("2026-11-24T12:58:00Z")
        runCurrent()
        val now = (vm.background.value as BackgroundChoice.Bundled).name
        val i = BUNDLED_BACKGROUNDS.indexOf(now)
        vm.cycleBackground(3)
        runCurrent()
        assertThat(vm.background.value).isEqualTo(BackgroundChoice.Bundled(BUNDLED_BACKGROUNDS[(i + 3) % BUNDLED_BACKGROUNDS.size]))
        // 13:00: the hourly pick advances by one and the swipes are dropped.
        advanceTimeBy(3 * 60_000)
        runCurrent()
        assertThat(vm.background.value).isEqualTo(BackgroundChoice.Bundled(BUNDLED_BACKGROUNDS[(i + 1) % BUNDLED_BACKGROUNDS.size]))
        advanceTimeBy(60 * 60_000)
        runCurrent()
        assertThat(vm.background.value).isEqualTo(BackgroundChoice.Bundled(BUNDLED_BACKGROUNDS[(i + 2) % BUNDLED_BACKGROUNDS.size]))
    }

    @Test fun dailyRotationSwipeSurvivesTheHour() = env.test {
        env.settings.update { it.copy(rotation = BackgroundRotation.DAILY) }
        val vm = vm("2026-11-24T12:58:00Z")
        runCurrent()
        val i = BUNDLED_BACKGROUNDS.indexOf((vm.background.value as BackgroundChoice.Bundled).name)
        vm.cycleBackground(2)
        advanceTimeBy(3 * 60_000)
        runCurrent()
        assertThat(vm.background.value).isEqualTo(BackgroundChoice.Bundled(BUNDLED_BACKGROUNDS[(i + 2) % BUNDLED_BACKGROUNDS.size]))
    }
}
