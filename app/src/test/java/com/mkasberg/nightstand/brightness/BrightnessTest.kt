package com.mkasberg.nightstand.brightness

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.night.NightMode
import org.junit.Test
import java.time.Instant

class BrightnessTest {
    private val start = Instant.parse("2026-11-25T13:30:00Z")

    @Test fun overlayStartsAtNinetyPercent() {
        assertThat(SunriseRamp(start, 10).overlayAlpha(start)).isWithin(1e-6f).of(0.9f)
    }
    @Test fun overlayBeforeStartStaysAtStart() {
        assertThat(SunriseRamp(start, 10).overlayAlpha(start.minusSeconds(60))).isWithin(1e-6f).of(0.9f)
    }
    @Test fun overlayLinearHalfway() {
        assertThat(SunriseRamp(start, 10).overlayAlpha(start.plusSeconds(300))).isWithin(1e-5f).of(0.45f)
    }
    @Test fun overlayZeroAtAndAfterEnd() {
        val r = SunriseRamp(start, 5)
        assertThat(r.overlayAlpha(start.plusSeconds(300))).isEqualTo(0f)
        assertThat(r.overlayAlpha(start.plusSeconds(3000))).isEqualTo(0f)
    }
    @Test fun finishedAfterTheHoldAndFade() {
        val r = SunriseRamp(start, 15)
        val finish = 900L + 61 * 60 // ramp, 60 min hold in a dark room, 1 min fade
        assertThat(r.isFinished(start.plusSeconds(900))).isFalse()
        assertThat(r.isFinished(start.plusSeconds(finish - 1))).isFalse()
        assertThat(r.isFinished(start.plusSeconds(finish))).isTrue()
        assertThat(r.isFinished(start.minusSeconds(1))).isFalse()
        assertThat(r.finishAt).isEqualTo(start.plusSeconds(finish))
    }
    @Test fun backlightRisesFromMinimumToFull() {
        val r = SunriseRamp(start, 10)
        assertThat(r.backlight(start, 0.1f)).isWithin(1e-6f).of(MIN_BACKLIGHT)
        assertThat(r.backlight(start.plusSeconds(300), 0.1f)).isWithin(1e-5f).of((MIN_BACKLIGHT + 1f) / 2)
        assertThat(r.backlight(start.plusSeconds(600), 0.1f)).isEqualTo(1f)
    }
    @Test fun backlightHoldsFullForUpToAnHourInADarkRoom() {
        val r = SunriseRamp(start, 10)
        assertThat(r.backlight(start.plusSeconds(600 + 150), 0.1f)).isEqualTo(1f)
        assertThat(r.backlight(start.plusSeconds(600 + 3599), 0.1f)).isEqualTo(1f)
        assertThat(r.holdEndAt).isEqualTo(start.plusSeconds(600 + 3600))
    }
    @Test fun lightComingOnEndsTheHold() {
        val bright = start.plusSeconds(600 + 1200)
        assertThat(SunriseRamp(start, 10, bright).holdEndAt).isEqualTo(bright)
        // Bright already during the ramp: no hold after the alarm time.
        assertThat(SunriseRamp(start, 10, start.plusSeconds(60)).holdEndAt).isEqualTo(start.plusSeconds(600))
        // Bright after the longest hold changes nothing.
        assertThat(SunriseRamp(start, 10, start.plusSeconds(600 + 7200)).holdEndAt).isEqualTo(start.plusSeconds(600 + 3600))
    }
    @Test fun backlightFadesToTheHandbackLevelOverAMinute() {
        val r = SunriseRamp(start, 10, start.plusSeconds(900))
        val fadeStart = 600L + 300
        assertThat(r.backlight(start.plusSeconds(fadeStart), 0.2f)).isEqualTo(1f)
        assertThat(r.backlight(start.plusSeconds(fadeStart + 30), 0.2f)).isWithin(1e-5f).of(0.6f)
        assertThat(r.backlight(start.plusSeconds(fadeStart + 60), 0.2f)).isWithin(1e-6f).of(0.2f)
        assertThat(r.backlight(start.plusSeconds(fadeStart + 60), 0f)).isWithin(1e-6f).of(MIN_BACKLIGHT)
    }
    @Test fun rampMinutesClamped() {
        assertThat(SunriseRamp(start, 1).rampMinutes).isEqualTo(5)
        assertThat(SunriseRamp(start, 99).rampMinutes).isEqualTo(15)
    }
    @Test fun handbackTargetUsesEstimateOrFallback() {
        assertThat(SunriseRamp.handbackTarget(0.4f, 0.8f)).isEqualTo(0.4f)
        assertThat(SunriseRamp.handbackTarget(null, 0.8f)).isEqualTo(0.8f)
        assertThat(SunriseRamp.handbackTarget(0f, 0.8f)).isEqualTo(MIN_BACKLIGHT)
        assertThat(SunriseRamp.handbackTarget(2f, 0.8f)).isEqualTo(1f)
    }

    @Test fun nightIsMinimum() {
        assertThat(BacklightPolicy.brightness(NightMode.NIGHT, true, 0.7f)).isEqualTo(MIN_BACKLIGHT)
        assertThat(BacklightPolicy.brightness(NightMode.NIGHT, false, 0.7f)).isEqualTo(MIN_BACKLIGHT)
        assertThat(MIN_BACKLIGHT).isWithin(1e-9f).of(1f / 254f)
    }
    @Test fun dayWithSensorFollowsSystem() {
        assertThat(BacklightPolicy.brightness(NightMode.DAY, true, 0.7f)).isEqualTo(-1f)
    }
    @Test fun dayWithoutSensorUsesFixed() {
        assertThat(BacklightPolicy.brightness(NightMode.DAY, false, 0.7f)).isEqualTo(0.7f)
        assertThat(BacklightPolicy.brightness(NightMode.DAY, false, 0f)).isEqualTo(MIN_BACKLIGHT)
    }
    @Test fun sunriseRampOverridesEverything() {
        assertThat(BacklightPolicy.brightness(NightMode.DAY, true, 0.7f, 0.2f)).isEqualTo(0.2f)
        assertThat(BacklightPolicy.brightness(NightMode.NIGHT, true, 0.7f, 0.2f)).isEqualTo(0.2f)
    }
}
