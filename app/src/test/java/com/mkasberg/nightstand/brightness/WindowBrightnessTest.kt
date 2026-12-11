package com.mkasberg.nightstand.brightness

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class WindowBrightnessTest {
    private val start = Instant.parse("2026-11-25T14:00:00Z")
    private val ramp = SunriseRamp(start, 10, brightAt = start.plusSeconds(900)) // lights on 5 min after the alarm

    private fun value(
        onClock: Boolean = true, night: Boolean = false, sensor: Boolean = true, ramp: SunriseRamp? = null,
        now: Instant = start, estimate: Float? = 0.5f, ringing: Boolean = false,
    ) = WindowBrightness.value(onClock, night, sensor, 0.6f, ramp, now, estimate, ringing)

    @Test fun nightOnTheClockIsTheMinimum() = assertThat(value(night = true)).isEqualTo(MIN_BACKLIGHT)

    @Test fun nightIgnoredOnOtherScreens() = assertThat(value(onClock = false, night = true)).isEqualTo(BacklightPolicy.BRIGHTNESS_OVERRIDE_NONE)

    @Test fun dayFollowsTheSystemWithASensorAndTheFixedValueWithout() {
        assertThat(value()).isEqualTo(BacklightPolicy.BRIGHTNESS_OVERRIDE_NONE)
        assertThat(value(sensor = false)).isEqualTo(0.6f)
    }

    @Test fun rampOverridesAutoBrightnessUpToFull() {
        assertThat(value(ramp = ramp, estimate = 0.05f)).isEqualTo(MIN_BACKLIGHT)
        val mid = value(ramp = ramp, now = start.plusSeconds(300), estimate = 0.05f)
        assertThat(mid).isWithin(0.01f).of(0.5f)
        assertThat(value(ramp = ramp, now = start.plusSeconds(600), estimate = 0.05f)).isEqualTo(1f)
    }

    @Test fun holdsFullThenFadesToTheEstimate() {
        assertThat(value(ramp = ramp, now = start.plusSeconds(600 + 299), estimate = 0.05f)).isEqualTo(1f)
        assertThat(value(ramp = ramp, now = start.plusSeconds(900 + 59), estimate = 0.05f)).isWithin(0.02f).of(0.05f)
    }

    @Test fun finishedSunriseHandsBackToAuto() =
        assertThat(value(ramp = ramp, now = start.plusSeconds(960))).isEqualTo(BacklightPolicy.BRIGHTNESS_OVERRIDE_NONE)

    @Test fun fadeUsesTheFixedLevelWhenTheEstimateIsUnknown() =
        assertThat(value(ramp = ramp, now = start.plusSeconds(959), estimate = null, sensor = false)).isWithin(0.01f).of(0.6f)

    @Test fun rampOnlyAppliesToTheClockScreen() =
        assertThat(value(onClock = false, ramp = ramp)).isEqualTo(BacklightPolicy.BRIGHTNESS_OVERRIDE_NONE)

    @Test fun aSoundAlarmsSunriseKeepsTheRingingScreenAtFullBrightness() {
        val beforeSound = SunriseRamp(start, 10) // no brightAt: held until the ringing ends
        assertThat(value(onClock = false, ringing = true, ramp = beforeSound, now = start.plusSeconds(600), estimate = 0.05f)).isEqualTo(1f)
        assertThat(value(onClock = false, ringing = true, ramp = beforeSound, now = start.plusSeconds(840), estimate = 0.05f)).isEqualTo(1f)
        // Dismissed: the sunrise is cleared and the ringing screen gives way to normal day brightness.
        assertThat(value(onClock = true, ramp = null, now = start.plusSeconds(840))).isEqualTo(BacklightPolicy.BRIGHTNESS_OVERRIDE_NONE)
    }
}
