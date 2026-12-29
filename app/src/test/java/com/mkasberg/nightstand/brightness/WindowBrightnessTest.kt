package com.mkasberg.nightstand.brightness

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class WindowBrightnessTest {
    private val start = Instant.parse("2026-11-25T14:00:00Z")
    private val ramp = SunriseRamp(start, 10)

    private fun value(
        onClock: Boolean = true, night: Boolean = false, sensor: Boolean = true, ramp: SunriseRamp? = null,
        now: Instant = start, estimate: Float? = 0.5f,
    ) = WindowBrightness.value(onClock, night, sensor, 0.6f, ramp, now, estimate)

    @Test fun nightOnTheClockIsTheMinimum() = assertThat(value(night = true)).isEqualTo(MIN_BACKLIGHT)

    @Test fun nightIgnoredOnOtherScreens() = assertThat(value(onClock = false, night = true)).isEqualTo(BacklightPolicy.BRIGHTNESS_OVERRIDE_NONE)

    @Test fun dayFollowsTheSystemWithASensorAndTheFixedValueWithout() {
        assertThat(value()).isEqualTo(BacklightPolicy.BRIGHTNESS_OVERRIDE_NONE)
        assertThat(value(sensor = false)).isEqualTo(0.6f)
    }

    @Test fun rampStartsAtTheMinimumAndEndsAtTheEstimate() {
        assertThat(value(ramp = ramp)).isEqualTo(MIN_BACKLIGHT)
        val mid = value(ramp = ramp, now = start.plusSeconds(300))
        assertThat(mid).isGreaterThan(MIN_BACKLIGHT)
        assertThat(mid).isLessThan(0.5f)
        assertThat(value(ramp = ramp, now = start.plusSeconds(599), estimate = 0.5f)).isWithin(0.01f).of(0.5f)
    }

    @Test fun finishedRampHandsBackToAuto() =
        assertThat(value(ramp = ramp, now = start.plusSeconds(601))).isEqualTo(BacklightPolicy.BRIGHTNESS_OVERRIDE_NONE)

    @Test fun rampUsesTheFixedLevelWhenTheEstimateIsUnknown() =
        assertThat(value(ramp = ramp, now = start.plusSeconds(599), estimate = null, sensor = false)).isWithin(0.01f).of(0.6f)

    @Test fun rampOnlyAppliesToTheClockScreen() =
        assertThat(value(onClock = false, ramp = ramp)).isEqualTo(BacklightPolicy.BRIGHTNESS_OVERRIDE_NONE)
}
